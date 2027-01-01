//! Finds which objects can get into each field and array of the program.
//!
//! All code of the program is known, so what a field can hold is what some
//! instruction writes to it, and not all that its type allows: the array in a
//! list of strings has the type `Object[]`, and holds strings.
//!
//! Objects count as one if the same instruction makes them, in methods called
//! for objects that the same instruction makes. So a list of lists is not a
//! list that holds itself: two instructions make the lists, and each has an
//! array of its own although one method makes them all. This is what Milanova,
//! Rountev and Ryder call object sensitivity ("Parameterized object
//! sensitivity for points-to analysis for Java", 2005). What a static method of
//! the library makes counts as made by the instruction that calls it: a list
//! from `List.of` is not the one from another `List.of`. All that the library makes
//! for an object is told apart by where the program made that one: the table of
//! one `HashSet` is not the one of another. An object that can only hold plain
//! ones, like a `BigInteger` with its `int[]`, is not worth it: a program makes
//! them all over, and none of them can be part of a cycle.
//!
//! Each place for a reference is a node: a local variable at the start of a
//! block, the result of an instruction or a method, a field of an object, the
//! elements of an array. A node has the set of the objects that can be there,
//! which flow along its edges to others. Which method a call runs follows from
//! the objects that it can be called for.
//!
//! What an `ObjectInputStream` reads counts as one object for each class. The
//! library fills them, and stops the program where that would close a circle:
//! it gives no object to another one before all in it is there. So what it writes
//! there is not late, and is kept apart from what the program writes later.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const library = @import("library.zig");
const npe = @import("npe.zig");
const program = @import("program.zig");
const serial = @import("serial.zig");
const construction = @import("construction.zig");
const FieldAt = bytecode.FieldAt;

/// The objects or arrays that count as one.
pub const Object = struct {
    /// Of the class, or the type of the arrays.
    name: []const u8,
    /// Index into `Classes.list`: the class of the objects, or the one whose
    /// code makes the arrays. Null for arrays that the runtime makes.
    class: ?usize,
    array: bool = false,
    /// What makes them. The runtime, or code that need not be told apart, if
    /// `inst` is null.
    origin: Origin = .{ .index = 0 },
    /// Whether it is from a stream, or made for one that is.
    streamed: bool = false,

    fn holdsReferences(is: Object) bool {
        return is.array and bytecode.Elem.ofArray(is.name) == .ref;
    }
};

/// An instruction, or a class or type of arrays.
const Origin = struct {
    /// Of a method, or into `Classes.list`, or into `Input.arrays`.
    index: usize,
    inst: ?usize = null,
    /// Which of the arrays that the instruction makes, from the outermost.
    inner: usize = 0,
    array: bool = false,
};

pub const Flow = struct {
    objects: []const Object,
    /// Those that each object can refer to, by a field or as its elements.
    held: []const []const Held,

    pub const Held = struct {
        /// Null for the elements of an array.
        field: ?FieldAt,
        objects: []const usize,
        /// Whether a reference is written there once others know the object.
        late: bool,
    };
};

pub const Input = struct {
    world: *const program.Classes,
    methods: []const program.VerifiedMethod,
    /// The class of each method.
    owners: []const usize,
    called: []const program.Called,
    arrays: []const program.Array,
    statics: []const program.StaticField,
    report: ?usize,
    /// What these methods of `Members` call.
    calls: []const usize = &.{},
    fields: []const usize = &.{},
    proxies: []const usize = &.{},
    changing: *const construction.Changing,
    /// Leaves out what the methods in `calls` and `fields` do, and what this one
    /// stores in arrays.
    without: ?struct { stores: ?usize } = null,
    /// How many nodes there may be. With more, the objects of a class count as
    /// one, as do the arrays of a type that one class makes.
    /// That is reached with about 4 GB.
    max_nodes: usize = 1 << 23,
};

pub fn follow(arena: Allocator, in: Input) error{OutOfMemory}!Flow {
    for ([_]bool{ true, false }) |precise| {
        var scratch: std.heap.ArenaAllocator = .init(std.heap.page_allocator);
        defer scratch.deinit();
        var brief: std.heap.ArenaAllocator = .init(std.heap.page_allocator);
        defer brief.deinit();
        var it: Following = .{ .arena = scratch.allocator(), .brief = &brief, .in = in, .precise = precise };
        defer it.nodes.deinit(large);
        defer it.edges.deinit(large);
        it.run() catch |err| switch (err) {
            error.TooLarge => continue,
            error.OutOfMemory => |e| return e,
        };
        return it.result(arena);
    }
    unreachable; // the second has no limit
}

/// For what grows so large that the arena would keep too many old copies.
const large = std.heap.page_allocator;

const Node = usize;
/// How it is kept, since there are millions.
const Short = u32;
/// Instead of a node.
const no_node = std.math.maxInt(Short);
const Error = error{ OutOfMemory, TooLarge };

/// What a method runs for.
const Context = union(enum) {
    /// Static code that no object calls.
    none,
    object: usize,
    /// A static method of the library: where it is called.
    site: usize,
    /// A method of an object that refers to nothing, like `x -> x`: where it is
    /// called too. There is one such object for all who use it.
    shared: struct { object: usize, site: usize },
    /// Code of the library that fills an object from a stream: a static method, or
    /// one of an object.
    filler,
    filling: usize,

    fn fills(context: Context) bool {
        return context == .filler or context == .filling;
    }
};

/// The origin of what makes the objects from streams.
const from_stream: Origin = .{ .index = std.math.maxInt(usize) };

/// Some of the objects. Most nodes have one or two, and a few have thousands.
const Set = struct {
    /// In the order in which they came.
    list: std.ArrayList(Short) = .empty,
    /// The same, once there are more than `few`.
    bits: std.DynamicBitSetUnmanaged = .{},

    const few = 32;

    /// Most of the time goes here, so it calls nothing.
    inline fn has(set: *const Set, i: usize) bool {
        if (set.list.items.len <= few) {
            for (set.list.items) |one| if (one == i) return true;
            return false;
        }
        return i < set.bits.bit_length and set.bits.masks[i / @bitSizeOf(usize)] >> @truncate(i) & 1 != 0;
    }

    /// One that it does not have.
    fn add(set: *Set, arena: Allocator, i: usize) error{OutOfMemory}!void {
        const count = set.list.items.len;
        if (count == set.list.capacity) try set.list.ensureTotalCapacityPrecise(arena, @max(1, 2 * count));
        set.list.appendAssumeCapacity(@intCast(i));
        if (count < few) return;
        if (i >= set.bits.bit_length) try set.bits.resize(arena, 2 * i, false);
        if (count > few) return set.bits.set(i);
        for (set.list.items) |one| {
            if (one >= set.bits.bit_length) try set.bits.resize(arena, 2 * @as(usize, one), false);
            set.bits.set(one);
        }
    }
};

/// Objects get from one node to another, but only those of the node `only`.
const Edge = struct {
    from: Short,
    to: Short,
    only: Short,

    /// The hash of `std` for any key takes several times as long, and there are
    /// millions of these.
    const Hash = struct {
        pub fn hash(_: Hash, e: Edge) u64 {
            const all = (@as(u64, e.from) << 32 | e.to) *% 0x9e3779b97f4a7c15 ^ (@as(u64, e.only) +% 1) *% 0xc2b2ae3d27d4eb4f;
            return (all ^ all >> 32) *% 0x9e3779b97f4a7c15 ^ all >> 29;
        }

        pub fn eql(_: Hash, a: Edge, b: Edge) bool {
            return a.to == b.to and a.from == b.from and a.only == b.only;
        }
    };
};

/// What tells apart the objects that one instruction makes.
const Parent = struct {
    /// Of the object that the code runs for.
    origin: ?Origin = null,
    /// The site that the code runs for, or that this object stems from.
    site: ?usize = null,
};

/// How many sites may lead to one for an object of the library that refers to
/// nothing. More would take the analysis far longer.
const max_depth = 2;

const Following = struct {
    arena: Allocator,
    /// For what is needed while a method is gone through.
    brief: *std.heap.ArenaAllocator,
    in: Input,
    precise: bool,
    objects: std.ArrayList(Object) = .empty,
    object_at: std.AutoHashMapUnmanaged(struct { Origin, Parent }, usize) = .empty,
    /// Where the program calls a static method of the library or makes an
    /// object, each with what the program runs for there. And where the library
    /// calls a method that only passes its arguments on.
    sites: std.AutoArrayHashMapUnmanaged(struct { Origin, Parent }, void) = .empty,
    array_at: std.StringHashMapUnmanaged(usize) = .empty,
    /// Of each object: the site that it stems from, and the node of its elements.
    stems: std.ArrayList(?usize) = .empty,
    elements: std.ArrayList(Node) = .empty,
    nodes: std.ArrayList(struct {
        objects: Set = .{},
        /// How many of them the uses have seen.
        seen: Short = 0,
        uses: std.ArrayList(Use) = .empty,
    }) = .empty,
    edges: std.HashMapUnmanaged(Edge, void, Edge.Hash, std.hash_map.default_max_load_percentage) = .empty,
    statics: []Node = &.{},
    fields: std.AutoArrayHashMapUnmanaged(struct { usize, FieldAt }, Node) = .empty,
    /// The nodes for all objects of a type.
    types: std.StringArrayHashMapUnmanaged(Node) = .empty,
    /// A method that runs for an object, or without one.
    runs: std.AutoArrayHashMapUnmanaged(struct { usize, Context }, Run) = .empty,
    /// The classes whose objects, or those of a subclass, refer to some that are
    /// worth telling apart, or not.
    carrying: std.AutoHashMapUnmanaged(usize, bool) = .empty,
    /// The methods that only pass their arguments on, or not.
    passing: std.AutoHashMapUnmanaged(usize, bool) = .empty,
    /// How many of them were gone through.
    done: usize = 0,
    /// The arrays of the instructions that store late.
    late: std.ArrayList(Node) = .empty,
    /// The objects from streams, and what is in a field of theirs or, without one,
    /// in the elements: what the library filled in, and what others wrote.
    streamed: std.AutoHashMapUnmanaged(usize, void) = .empty,
    filled: std.AutoArrayHashMapUnmanaged(struct { usize, ?FieldAt }, Node) = .empty,
    written: std.AutoArrayHashMapUnmanaged(struct { usize, ?FieldAt }, Node) = .empty,
    /// The others that such code writes to.
    late_there: std.AutoHashMapUnmanaged(struct { usize, ?FieldAt }, void) = .empty,
    /// The nodes with fresh objects.
    changed: std.ArrayList(Node) = .empty,

    const Run = struct {
        /// For the parameters, each in the slot of its local.
        params: []const ?Node,
        result: ?Node,
    };

    /// What depends on the objects of a node.
    const Use = union(enum) {
        /// They get there too, but only those of the node `only`.
        copy: struct { to: Short, only: Short },
        get: *const Get,
        put: *const Put,
        /// The same for the elements of arrays.
        load: Short,
        store: struct { from: Short, fills: bool },
        /// A method is called for them.
        call: *const Call,
    };

    const Get = struct { field: FieldAt, of: Node, to: Node };
    const Put = struct { field: FieldAt, of: Node, from: Node, fills: bool };

    const Call = struct {
        target: bytecode.Call.Target,
        /// Only for a `Target.method`: the objects of its class.
        of: ?Node,
        args: []const ?Node,
        result: ?Node,
        /// The code that calls, and the instruction.
        key: struct { usize, Context },
        inst: usize,
    };

    fn run(f: *Following) Error!void {
        for (f.in.world.list, 0..) |*class, i| if (class.instantiated) {
            _ = try f.object(.{ .name = class.cf.thisName(), .class = i, .origin = .{ .index = i } }, .{});
        };
        for (f.in.arrays, 0..) |array, i| {
            try f.array_at.put(f.arena, array.name, i);
            const made = try f.object(.{ .name = array.name, .class = null, .array = true, .origin = .{ .index = i, .array = true } }, .{});
            if (bytecode.Elem.ofArray(array.name) == .ref) try f.edge(try f.any(bytecode.componentOf(array.name)), f.elements.items[made], null);
        }
        f.statics = try f.arena.alloc(Node, f.in.statics.len);
        for (f.in.statics, f.statics) |*static, *at| {
            at.* = try f.node();
            if (static.string != null) try f.edge(try f.any(library.string), at.*, null);
        }
        // What the runtime calls: these two, and methods that take nothing.
        try f.enter(0, .none, &.{try f.any("[L" ++ library.string ++ ";")}, null);
        if (f.in.report) |report| try f.enter(report, .none, &.{try f.any(library.throwable)}, null);
        for (f.in.methods, 0..) |*m, i| {
            if (!m.receiver and m.descriptor[1] == ')') try f.enter(i, .none, &.{}, null);
        }
        while (true) {
            if (f.changed.pop()) |at| {
                try f.spread(at);
            } else if (f.done < f.runs.count()) {
                f.done += 1;
                try f.method(f.runs.keys()[f.done - 1], f.runs.values()[f.done - 1]);
            } else break;
        }
    }

    fn result(f: *Following, arena: Allocator) !Flow {
        const objects = try arena.dupe(Object, f.objects.items);
        for (objects, 0..) |*is, i| is.streamed = f.streamed.contains(i);
        const held = try arena.alloc(std.ArrayList(Flow.Held), objects.len);
        @memset(held, .empty);
        for (f.fields.keys(), f.fields.values()) |key, at| {
            const field = key[1];
            const late = f.in.changing.fields.contains(field) or f.late_there.contains(.{ key[0], field });
            if (!f.streamed.contains(key[0])) try held[key[0]].append(arena, .{ .field = field, .objects = try f.list(arena, at), .late = late });
        }
        var late: std.DynamicBitSetUnmanaged = try .initEmpty(f.arena, objects.len);
        for (f.late.items) |at| for (try f.list(f.arena, at)) |array| late.set(array);
        for (f.written.keys(), f.written.values()) |key, at| {
            const is_late = if (key[1]) |field| f.in.changing.fields.contains(field) else late.isSet(key[0]);
            try held[key[0]].append(arena, .{ .field = key[1], .objects = try f.list(arena, at), .late = is_late });
        }
        for (f.filled.keys(), f.filled.values()) |key, at| {
            var parts: [2]std.ArrayList(usize) = .{ .empty, .empty };
            // An object that the program makes for one in the stream can know those that
            // are not done.
            for (try f.list(f.arena, at)) |i| try parts[@intFromBool(f.streamed.contains(i))].append(arena, i);
            for (parts, [_]bool{ true, false }) |part, is_late| if (part.items.len != 0) {
                try held[key[0]].append(arena, .{ .field = key[1], .objects = part.items, .late = is_late });
            };
        }
        const out = try arena.alloc([]const Flow.Held, objects.len);
        for (objects, held, out, 0..) |is, *list_, *to, i| {
            if (is.array and !f.streamed.contains(i)) try list_.append(arena, .{ .field = null, .objects = try f.list(arena, f.elements.items[i]), .late = late.isSet(i) or f.late_there.contains(.{ i, null }) });
            to.* = list_.items;
        }
        return .{ .objects = objects, .held = out };
    }

    /// The objects of a node.
    fn list(f: *const Following, arena: Allocator, at: Node) ![]const usize {
        const there = f.nodes.items[at].objects.list.items;
        const out = try arena.alloc(usize, there.len);
        for (out, there) |*to, i| to.* = i;
        std.mem.sort(usize, out, {}, std.sort.asc(usize));
        return out;
    }

    fn node(f: *Following) Error!Node {
        if (f.precise and f.nodes.items.len >= f.in.max_nodes) return error.TooLarge;
        // They are counted in a `Short`.
        if (f.nodes.items.len == no_node) return error.OutOfMemory;
        try f.nodes.append(large, .{});
        return f.nodes.items.len - 1;
    }

    fn has(f: *const Following, at: Node, i: usize) bool {
        return f.nodes.items[at].objects.has(i);
    }

    fn put(f: *Following, at: Node, i: usize) Error!void {
        if (f.has(at, i)) return;
        const to = &f.nodes.items[at];
        if (to.seen == to.objects.list.items.len) try f.changed.append(f.arena, at);
        try to.objects.add(f.arena, i);
    }

    /// `parent` is what the code runs for that makes the object.
    fn object(f: *Following, is: Object, parent: Parent) Error!usize {
        const known = try f.object_at.getOrPut(f.arena, .{ is.origin, parent });
        if (known.found_existing) return known.value_ptr.*;
        const i = f.objects.items.len;
        known.value_ptr.* = i;
        try f.objects.append(f.arena, is);
        try f.stems.append(f.arena, parent.site);
        try f.elements.append(f.arena, try f.node());
        if (parent.origin) |origin| if (origin.index == from_stream.index) try f.streamed.put(f.arena, i, {});
        for (f.types.keys(), f.types.values()) |name, at| {
            if (try f.fits(is, name)) try f.put(at, i);
        }
        return i;
    }

    fn fits(f: *const Following, is: Object, name: []const u8) !bool {
        return switch (try bytecode.fits(f.in.world, .{ .object = is.name }, .{ .object = name })) {
            .yes => true,
            .no => false,
            // Of an interface the verifier says that.
            .unknown => f.in.world.find(name) == null or (!is.array and (try f.in.world.supersOf(is.class.?)).open),
        };
    }

    /// All objects that can be used as one of this type.
    fn any(f: *Following, name: []const u8) Error!Node {
        if (f.types.get(name)) |at| return at;
        const at = try f.node();
        try f.types.put(f.arena, name, at);
        for (f.objects.items, 0..) |is, i| if (try f.fits(is, name)) try f.put(at, i);
        return at;
    }

    /// The same for a descriptor of a class or an array.
    fn anyOf(f: *Following, descriptor: []const u8) !Node {
        return f.any(if (descriptor[0] == 'L') descriptor[1 .. descriptor.len - 1] else descriptor);
    }

    fn fieldOf(f: *Following, i: usize, field: FieldAt) Error!Node {
        if (f.fields.get(.{ i, field })) |at| return at;
        const at = try f.node();
        try f.fields.put(f.arena, .{ i, field }, at);
        // The runtime writes to the fields of these classes too.
        const class = &f.in.world.list[field.class_index];
        if (class.library and !library.holds(class.cf.thisName())) {
            try f.edge(try f.anyOf(class.cf.fields[field.field_index].descriptor), at, null);
        }
        return at;
    }

    /// Where the code writes that gives something to the object: to the elements
    /// without a field.
    fn placeOf(f: *Following, i: usize, field: ?FieldAt, fills: bool) Error!Node {
        const all = if (field) |at| try f.fieldOf(i, at) else f.elements.items[i];
        if (!f.streamed.contains(i)) {
            if (fills) try f.late_there.put(f.arena, .{ i, field }, {});
            return all;
        }
        const known = try (if (fills) &f.filled else &f.written).getOrPut(f.arena, .{ i, field });
        if (known.found_existing) return known.value_ptr.*;
        const at = try f.node();
        known.value_ptr.* = at;
        try f.edge(at, all, null);
        return at;
    }

    fn edge(f: *Following, from: Node, to: Node, only: ?Node) Error!void {
        if (from == to) return;
        const all: Short = if (only) |at| @intCast(at) else no_node;
        const known = try f.edges.getOrPut(large, .{ .from = @intCast(from), .to = @intCast(to), .only = all });
        if (!known.found_existing) try f.use(from, .{ .copy = .{ .to = @intCast(to), .only = all } });
    }

    fn use(f: *Following, at: Node, what: Use) Error!void {
        const uses = &f.nodes.items[at].uses;
        if (uses.items.len == uses.capacity) try uses.ensureTotalCapacityPrecise(f.arena, @max(1, 2 * uses.items.len));
        uses.appendAssumeCapacity(what);
        // `spread` tells it of the others.
        try f.tell(at, what, 0, f.nodes.items[at].seen);
    }

    /// Tells a use of some of the objects of a node.
    fn tell(f: *Following, at: Node, what: Use, from: usize, to: usize) Error!void {
        const copy = switch (what) {
            .copy => |copy| copy,
            else => {
                for (from..to) |i| try f.reach(what, f.nodes.items[at].objects.list.items[i]);
                return;
            },
        };
        const nodes = f.nodes.items;
        const there = &nodes[copy.to];
        for (nodes[at].objects.list.items[from..to]) |i| {
            if (copy.only != no_node and !nodes[copy.only].objects.has(i)) continue;
            if (!there.objects.has(i)) try f.put(copy.to, i);
        }
    }

    /// Tells the uses of a node of its fresh objects.
    fn spread(f: *Following, at: Node) Error!void {
        const from = f.nodes.items[at].seen;
        const to = f.nodes.items[at].objects.list.items.len;
        f.nodes.items[at].seen = @intCast(to);
        // A use that is added meanwhile knows them.
        const count = f.nodes.items[at].uses.items.len;
        for (0..count) |u| {
            try f.tell(at, f.nodes.items[at].uses.items[u], from, to);
        }
    }

    /// An object gets to where it is used.
    fn reach(f: *Following, what: Use, i: usize) Error!void {
        const is = &f.objects.items[i];
        switch (what) {
            // `tell` does it.
            .copy => unreachable,
            .get => |get| if (f.has(get.of, i)) try f.edge(try f.fieldOf(i, get.field), get.to, null),
            .put => |to| if (f.has(to.of, i)) try f.edge(to.from, try f.placeOf(i, to.field, to.fills), null),
            .load => |to| if (is.holdsReferences()) try f.edge(f.elements.items[i], to, null),
            .store => |to| if (is.holdsReferences()) try f.edge(to.from, try f.placeOf(i, null, to.fills), try f.any(bytecode.componentOf(is.name))),
            .call => |call| switch (call.target) {
                .method => |callee| if (f.has(call.of.?, i)) try f.enter(callee, try f.contextFor(call, i, callee), call.args, call.result),
                .selector => |selector| {
                    const class = if (is.array) null else is.class;
                    for (f.in.called[selector].versions.items) |version| {
                        if (std.meta.eql(version.class, class)) break try f.enter(version.func.?, try f.contextFor(call, i, version.func.?), call.args, call.result);
                    }
                },
            },
        }
    }

    /// Control goes to a method. The first argument is the object for which it
    /// runs, if there is one, and only `context` of all that can be there. A
    /// static method runs for what its caller runs for.
    fn enter(f: *Following, callee: usize, context: Context, args: []const ?Node, to: ?Node) Error!void {
        const m = &f.in.methods[callee];
        if (m.insts.len == 0) {
            if (m.native) |native| if (native.symbol) |symbol| {
                // The copy of an array or an object counts as that itself.
                for ([_][]const u8{ library.clone_symbol, library.clone_object_symbol, library.range_symbol }) |copies| {
                    if (std.mem.eql(u8, symbol, copies)) return f.edge(args[0].?, to.?, null);
                }
                if (std.mem.eql(u8, symbol, library.copy_symbol)) {
                    const between = try f.node();
                    try f.use(args[0].?, .{ .load = @intCast(between) });
                    return f.use(args[2].?, .{ .store = .{ .from = @intCast(between), .fills = context.fills() } });
                }
            };
            if (m.written == .array) {
                // A new one, and only its class says of what type.
                for (f.in.arrays, 0..) |array, i| {
                    const made: Object = .{ .name = array.name, .class = f.in.owners[callee], .array = true, .origin = .{ .index = i, .array = true, .inner = i } };
                    try f.edge(try f.one(made, .{ callee, context }, 0), to.?, null);
                }
                return;
            }
            if (f.in.without != null and (m.written == .call or m.written == .field)) return;
            if (m.written) |written| switch (written) {
                .call => return for (f.in.calls) |used| try f.enter(used, .none, args[2..], to),
                .field => return for (f.in.fields) |used| try f.enter(used, .none, args[2..], to),
                .proxy => return for (f.in.proxies) |used| try f.enter(used, .none, args[1..], to),
                else => {},
            };
            if (to) |at| try f.edge(try f.anyOf(bytecode.resultDescriptor(m.descriptor)), at, null);
            return;
        }
        const known = try f.runs.getOrPut(f.arena, .{ callee, if (f.precise) context else .none });
        if (!known.found_existing) {
            const params = try f.arena.alloc(?Node, args.len);
            for (params, args) |*param, arg| param.* = if (arg != null) try f.node() else null;
            const returns = bytecode.resultOf(m.descriptor) == .ref;
            known.value_ptr.* = .{ .params = params, .result = if (returns) try f.node() else null };
        }
        const there = known.value_ptr.*;
        for (args, there.params, 0..) |arg, param, slot| {
            if (slot == 0 and m.receiver) {
                try f.put(param.?, switch (context) {
                    .object, .filling => |i| i,
                    .shared => |shared| shared.object,
                    .none, .site, .filler => unreachable,
                });
            } else if (arg) |from| try f.edge(from, param.?, null);
        }
        if (to) |at| try f.edge(there.result.?, at, null);
    }

    /// Adds what the instructions of a method do.
    fn method(f: *Following, key: struct { usize, Context }, there: Run) Error!void {
        _ = f.brief.reset(.retain_capacity);
        const brief = f.brief.allocator();
        const index = key[0];
        const m = &f.in.methods[index];
        const depth = m.insts[0].locals.len;
        const at = try brief.create(Blocks);
        at.* = .{ .f = f, .insts = m.insts, .states = try brief.alloc(?[]const ?Node, m.insts.len) };
        @memset(at.states, null);
        for (m.insts, 0..) |in, i| if (in.leader) try at.at.put(brief, in.at, i);
        var state: std.ArrayList(?Node) = .empty;
        try state.appendSlice(brief, there.params);
        try state.appendNTimes(brief, null, depth - there.params.len);
        try at.enter(0, state.items);
        while (at.open.pop()) |first| {
            state.clearRetainingCapacity();
            try state.appendSlice(brief, at.states[first].?);
            // The locals or the handlers are others than those of the last
            // instruction.
            var moved = true;
            for (m.insts[first..], first..) |*in, i| {
                if (i != first and in.leader) {
                    try at.enter(i, state.items);
                    break;
                }
                if (moved or in.handlers.ptr != m.insts[i - 1].handlers.ptr) for (in.handlers) |handler| {
                    try at.enterHandler(handler, state.items[0..depth]);
                };
                moved = false;
                const used = try brief.dupe(?Node, state.items[state.items.len - try npe.pops(brief, in.op) ..]);
                const pushed = try f.instruction(key, i, used);
                try npe.step(brief, &state, in.op, pushed);
                switch (in.op) {
                    .store => |v| {
                        for (0..v.ty.slots()) |half| state.items[v.slot + half] = null;
                        state.items[v.slot] = used[0];
                        moved = true;
                    },
                    .load => |v| if (v.ty == .ref) {
                        state.items[state.items.len - 1] = state.items[v.slot].?;
                    },
                    .check_cast => |cast| {
                        const to = try f.node();
                        try f.edge(state.getLast().?, to, try f.any(cast.class_name));
                        state.items[state.items.len - 1] = to;
                    },
                    // The constructor of a string.
                    .call => |call| if (call.made) |made| {
                        const string = try f.any(library.string);
                        for (made.stack) |slot| state.items[depth + slot] = string;
                        for (made.locals) |slot| state.items[slot] = string;
                        moved = true;
                    },
                    .goto => |target| try at.enterAt(target, state.items),
                    .branch => |b| try at.enterAt(b.target, state.items),
                    .@"switch" => |s| {
                        try at.enterAt(s.default, state.items);
                        for (s.targets) |target| try at.enterAt(target, state.items);
                    },
                    .ret_value => |ty| if (ty == .ref) try f.edge(used[0].?, there.result.?, null),
                    else => {},
                }
                switch (in.op) {
                    .goto, .@"switch", .ret, .ret_value, .throw => break,
                    else => {},
                }
            }
        }
    }

    /// Adds what an instruction does with references. Returns what it pushes.
    fn instruction(f: *Following, key: struct { usize, Context }, i: usize, used: []const ?Node) Error!?Node {
        const op = f.in.methods[key[0]].insts[i].op;
        const fills = key[1].fills();
        if (op == .array_store) if (f.in.without) |it| if (it.stores == key[0]) return null;
        if (!fills and f.in.changing.stores.contains(.{ .method = key[0], .inst = i })) try f.late.append(f.arena, used[if (op == .call) 2 else 0].?);
        switch (op) {
            .null => return try f.node(),
            .new_object => |new| {
                const class = f.in.world.find(new.class_name).?;
                return try f.one(.{ .name = new.class_name, .class = class, .origin = .{ .index = class } }, key, i);
            },
            .new_array => |new| {
                var outer: ?Node = null;
                for (0..new.sizes) |inner| {
                    const name = new.class_name[inner..];
                    const made = try f.one(.{ .name = name, .class = f.in.owners[key[0]], .array = true, .origin = .{ .index = f.array_at.get(name).?, .array = true, .inner = inner } }, key, i);
                    if (outer) |at| try f.use(at, .{ .store = .{ .from = @intCast(made), .fills = fills } });
                    outer = made;
                    if (inner == 0 and new.sizes == 1) return made;
                }
                // The outermost one again.
                return try f.one(.{ .name = new.class_name, .class = f.in.owners[key[0]], .array = true, .origin = .{ .index = f.array_at.get(new.class_name).?, .array = true } }, key, i);
            },
            .string, .text => return try f.any(library.string),
            .class => return try f.any(library.class),
            .get_field => |field| if (field.elem() == .ref) {
                const to = try f.node();
                const get = try f.arena.create(Get);
                get.* = .{ .field = field.declared, .of = try f.classOf(field.declared), .to = to };
                try f.use(used[0].?, .{ .get = get });
                return to;
            },
            .put_field => |field| if (field.elem() == .ref) {
                const to = try f.arena.create(Put);
                to.* = .{ .field = field.declared, .of = try f.classOf(field.declared), .from = used[1].?, .fills = fills };
                try f.use(used[0].?, .{ .put = to });
            },
            .get_static => |field| if (field.prim() == .ref) return f.statics[field.index],
            .put_static => |field| if (field.prim() == .ref) try f.edge(used[0].?, f.statics[field.index], null),
            .array_load => |access| if (access.elem == .ref) {
                const to = try f.node();
                try f.use(used[0].?, .{ .load = @intCast(to) });
                return to;
            },
            .array_store => |access| if (access.elem == .ref) try f.use(used[0].?, .{ .store = .{ .from = @intCast(used[2].?), .fills = fills } }),
            .call => |call| {
                const string = call.made != null;
                const to = if (!string and bytecode.resultOf(call.descriptor) == .ref) try f.node() else null;
                // A static method makes the string.
                if (string or !call.receiver()) {
                    try f.enter(call.target.method, try f.contextOf(key, i, call), used[@intFromBool(string)..], to);
                    return to;
                }
                const made = try f.arena.create(Call);
                made.* = .{ .target = call.target, .of = switch (call.target) {
                    .method => |callee| try f.any(f.in.methods[callee].class_name),
                    .selector => null,
                }, .args = try f.arena.dupe(?Node, used), .result = to, .key = key, .inst = i };
                try f.use(used[0].?, .{ .call = made });
                return to;
            },
            else => {},
        }
        return null;
    }

    /// What a static method runs for that the instruction calls. Only those are
    /// told apart by their calls that can return an object with others. Of those
    /// that the library calls, only the ones that make none.
    fn contextOf(f: *Following, key: struct { usize, Context }, i: usize, call: bytecode.Call) Error!Context {
        if (!f.precise) return key[1];
        if (!f.inLibrary(call.target.method)) return if (key[1].fills()) .none else key[1];
        if (key[1].fills()) return key[1];
        if (std.mem.eql(u8, f.in.methods[call.target.method].class_name, serial.filler)) return .filler;
        const inner = f.inLibrary(key[0]);
        if (inner and !try f.passes(call.target.method)) return key[1];
        const returned = bytecode.resultDescriptor(call.descriptor);
        switch (returned[0]) {
            '[', 'L' => if (!try f.carries(returned)) return key[1],
            else => return key[1],
        }
        if (!inner) return .{ .site = try f.siteOf(key, i) };
        return .{ .site = try f.innerSiteOf(key, i) };
    }

    /// What a method of an object runs for.
    fn contextFor(f: *Following, call: *const Call, i: usize, callee: usize) Error!Context {
        const is = f.objects.items[i];
        const own: Context = .{ .object = i };
        if (f.precise and call.key[1].fills() and f.inLibrary(callee)) {
            if (f.streamed.contains(i) or !is.array and try f.isForm(is.class.?)) return .{ .filling = i };
            return own;
        }
        if (!f.precise or is.array or call.result == null or try f.refers(is.class.?)) return own;
        if (!try f.carries(bytecode.resultDescriptor(f.in.methods[callee].descriptor))) return own;
        // What a method of the library makes stems from the site, and can come to
        // another one from there.
        if (!try f.passes(callee) and (!f.inLibrary(callee) or f.depthOf(f.parentOf(call.key[1]).site) >= max_depth)) return own;
        const site = if (f.inLibrary(call.key[0])) try f.innerSiteOf(call.key, call.inst) else try f.siteOf(call.key, call.inst);
        return .{ .shared = .{ .object = i, .site = site } };
    }

    /// Whether these objects fill others from streams.
    fn isForm(f: *Following, class: usize) !bool {
        const form = f.in.world.find(serial.form) orelse return false;
        return (try f.in.world.supersOf(class)).set.isSet(form);
    }

    /// How many sites led to this one.
    fn depthOf(f: *const Following, site: ?usize) usize {
        var at = site;
        var depth: usize = 0;
        while (at) |i| : (depth += 1) at = f.sites.keys()[i][1].site;
        return depth;
    }

    /// Where the library does something.
    fn innerSiteOf(f: *Following, key: struct { usize, Context }, i: usize) Error!usize {
        return (try f.sites.getOrPut(f.arena, .{ .{ .index = key[0], .inst = i }, f.parentOf(key[1]) })).index;
    }

    /// Where the program does something. A site does not count for the next one,
    /// or there would be no end of them.
    fn siteOf(f: *Following, key: struct { usize, Context }, i: usize) Error!usize {
        return (try f.sites.getOrPut(f.arena, .{ .{ .index = key[0], .inst = i }, .{ .origin = f.parentOf(key[1]).origin } })).index;
    }

    /// Whether a method makes nothing that is told apart, like
    /// `Objects.requireNonNull`: it calls none but the constructors of exceptions
    /// and others of its kind.
    fn passes(f: *Following, of: usize) Error!bool {
        const known = try f.passing.getOrPut(f.arena, of);
        // A method that calls itself is none, and there is an answer meanwhile.
        if (!known.found_existing) {
            known.value_ptr.* = false;
            const answer = try f.onlyPasses(of);
            f.passing.getPtr(of).?.* = answer;
            return answer;
        }
        return known.value_ptr.*;
    }

    fn onlyPasses(f: *Following, of: usize) Error!bool {
        for (f.in.methods[of].insts) |*in| switch (in.op) {
            .new_array => return false,
            .new_object => |new| if (try f.leads(.{ .name = new.class_name, .class = f.in.world.find(new.class_name).? })) return false,
            .call => |call| if (call.how != .constructor) switch (call.target) {
                .method => |callee| if (!try f.passes(callee)) return false,
                .selector => return false,
            },
            else => {},
        };
        return true;
    }

    /// Or it is what reflection.zig writes.
    fn inLibrary(f: *const Following, of: usize) bool {
        return program.isTrusted(f.in.world, f.in.owners[of]);
    }

    fn parentOf(f: *const Following, context: Context) Parent {
        return switch (context) {
            .none => .{},
            .object => |i| .{ .origin = f.objects.items[i].origin, .site = f.stems.items[i] },
            .site => |i| .{ .site = i },
            .shared => |shared| .{ .origin = f.objects.items[shared.object].origin, .site = shared.site },
            .filler, .filling => .{ .origin = from_stream },
        };
    }

    fn classOf(f: *Following, field: FieldAt) !Node {
        return f.any(f.in.world.list[field.class_index].cf.thisName());
    }

    /// A node for the object that an instruction makes. `is.origin` is for all
    /// objects of the class.
    fn one(f: *Following, is: Object, key: struct { usize, Context }, i: usize) Error!Node {
        var made = is;
        var parent: Parent = .{};
        if (key[1].fills() and (try f.leads(is) or try f.fits(is, library.throwable))) {
            parent = f.parentOf(key[1]);
        } else if (f.precise and try f.leads(is)) {
            made.origin = .{ .index = key[0], .inst = i, .inner = is.origin.inner };
            parent = f.parentOf(key[1]);
            // What the library makes for this object stems from here.
            if (!f.inLibrary(key[0])) parent.site = try f.siteOf(key, i);
        } else if (is.array) {
            // The class that makes them tells them apart.
            made.origin.inner = 0;
            parent = .{ .origin = .{ .index = is.class.? } };
        }
        const at = try f.node();
        try f.put(at, try f.object(made, parent));
        return at;
    }

    /// Whether objects are worth telling apart: they refer to others that are, or
    /// to any. A number that holds its digits in an `int[]` is not. Of the
    /// exceptions the runtime makes some, and there they count as one.
    fn leads(f: *Following, is: Object) !bool {
        if (is.array) return f.carries(is.name);
        if (try f.fits(is, library.throwable)) return false;
        return f.fieldsCarry(is.class.?);
    }

    /// The same of what a place with this descriptor can have.
    fn carries(f: *Following, descriptor: []const u8) error{OutOfMemory}!bool {
        const name = switch (descriptor[0]) {
            '[' => bytecode.leafClass(descriptor) orelse return false,
            'L' => descriptor[1 .. descriptor.len - 1],
            else => return false,
        };
        // Those are constants of the program, and lead only to others.
        if (std.mem.eql(u8, name, library.class)) return false;
        const class = f.in.world.find(name) orelse return true;
        const cf = &f.in.world.list[class].cf;
        // An object of these types can be any.
        if (cf.super_class == 0 or cf.access_flags & @import("classfile.zig").acc.interface != 0) return true;
        const known = try f.carrying.getOrPut(f.arena, class);
        if (known.found_existing) return known.value_ptr.*;
        // For one whose objects can refer to others of it.
        known.value_ptr.* = true;
        const answer = for (0..f.in.world.list.len) |i| {
            const supers = try f.in.world.supersOf(i);
            if ((supers.open or supers.set.isSet(class)) and try f.fieldsCarry(i)) break true;
        } else false;
        f.carrying.getPtr(class).?.* = answer;
        return answer;
    }

    fn fieldsCarry(f: *Following, class: usize) error{OutOfMemory}!bool {
        var supers = (try f.in.world.supersOf(class)).set.iterator(.{});
        while (supers.next()) |super| for (f.in.world.list[super].cf.fields) |*field| {
            if (field.access_flags & @import("classfile.zig").acc.static == 0 and try f.carries(field.descriptor)) return true;
        };
        return false;
    }

    /// Whether the class has a field for a reference.
    fn refers(f: *Following, class: usize) !bool {
        var supers = (try f.in.world.supersOf(class)).set.iterator(.{});
        while (supers.next()) |super| for (f.in.world.list[super].cf.fields) |*field| {
            if (field.access_flags & @import("classfile.zig").acc.static != 0) continue;
            if (bytecode.Elem.ofDescriptor(field.descriptor) == .ref) return true;
        };
        return false;
    }
};

const Blocks = struct {
    f: *Following,
    insts: []const bytecode.Inst,
    at: std.AutoHashMapUnmanaged(u16, usize) = .empty,
    /// What the locals and the stack have where a block starts. Null is no
    /// reference.
    states: []?[]const ?Node,
    /// Those to go through, each once.
    open: std.ArrayList(usize) = .empty,

    fn enterAt(b: *Blocks, target: u16, state: []const ?Node) Error!void {
        try b.enter(b.at.get(target).?, state);
    }

    /// The stack has only the exception there.
    fn enterHandler(b: *Blocks, handler: *const bytecode.Handler, locals: []const ?Node) Error!void {
        const state = try b.f.brief.allocator().alloc(?Node, locals.len + 1);
        @memcpy(state[0..locals.len], locals);
        state[locals.len] = try b.f.any(handler.class_name orelse library.throwable);
        try b.enterAt(handler.target, state);
    }

    /// Control reaches a block.
    fn enter(b: *Blocks, first: usize, state: []const ?Node) Error!void {
        const locals = b.insts[first].locals;
        if (b.states[first] == null) {
            const there = try b.f.brief.allocator().alloc(?Node, state.len);
            for (there, state, 0..) |*to, from, i| {
                // Paths that meet need not have the same in a local that is not
                // used again.
                const dead = i < locals.len and locals[i] == .top;
                to.* = if (from != null and !dead) try b.f.node() else null;
            }
            b.states[first] = there;
            try b.open.append(b.f.brief.allocator(), first);
        }
        for (b.states[first].?, state) |to, from| if (to != null) try b.f.edge(from.?, to.?, null);
    }
};

test Set {
    var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
    defer arena.deinit();
    var set: Set = .{};
    // The same with few and with many, and also if a large one comes first.
    for (0..3 * Set.few) |i| {
        const one = 1000 - 7 * i;
        try std.testing.expect(!set.has(one));
        try set.add(arena.allocator(), one);
        for (0..3 * Set.few) |k| try std.testing.expectEqual(k <= i, set.has(1000 - 7 * k));
        try std.testing.expect(!set.has(1001) and !set.has(1 << 20));
    }
}

const TestCase = struct {
    const classfile = @import("classfile.zig");
    const Op = bytecode.InstOp;

    const Code = struct {
        descriptor: []const u8 = "()V",
        receiver: bool = false,
        class: usize = 1,
        native: ?library.Native = null,
        ops: []const Op = &.{},
        /// Those that start blocks.
        leaders: []const usize = &.{},
        /// Covers the instructions from `covered` to the target.
        handler: ?bytecode.Handler = null,
        covered: usize = 0,
    };

    fn new(name: []const u8) Op {
        return .{ .new_object = .{ .class_name = name } };
    }
    fn load(slot: u16) Op {
        return .{ .load = .{ .slot = slot, .ty = .ref } };
    }
    fn set(slot: u16) Op {
        return .{ .store = .{ .slot = slot, .ty = .ref } };
    }
    fn array(name: []const u8, sizes: u8) Op {
        return .{ .new_array = .{ .class_name = name, .sizes = sizes } };
    }
    fn cast(name: []const u8) Op {
        return .{ .check_cast = .{ .class_name = name } };
    }
    /// A static method, or a constructor.
    fn call(how: bytecode.Call.How, method: usize, descriptor: []const u8) Op {
        return .{ .call = .{ .class_name = "A", .method_name = "m", .descriptor = descriptor, .how = how, .target = .{ .method = method } } };
    }
    /// One that `Called` has.
    fn select(descriptor: []const u8) Op {
        return .{ .call = .{ .class_name = "A", .method_name = "m", .descriptor = descriptor, .how = .virtual, .target = .{ .selector = 0 } } };
    }
    const f: FieldAt = .{ .class_index = 1, .field_index = 0 };
    const put: Op = .{ .put_field = .{ .class_name = "A", .name = "f", .descriptor = "LA;", .declared = f } };
    const get: Op = .{ .get_field = .{ .class_name = "A", .name = "f", .descriptor = "LA;", .declared = f } };
    const put_static: Op = .{ .put_static = .{ .class_name = "A", .name = "s", .descriptor = "LA;" } };
    const get_static: Op = .{ .get_static = .{ .class_name = "A", .name = "s", .descriptor = "LA;" } };
    const into: Op = .{ .array_store = .{ .elem = .ref } };
    const from: Op = .{ .array_load = .{ .elem = .ref } };
    const zero: Op = .{ .iconst = 0 };
    const dup: Op = .{ .shuffle = .dup };
    const pop: Op = .{ .shuffle = .pop };
    const objects = "[Ljava/lang/Object;";

    /// What the objects that code makes hold, each named by its class, the
    /// method and the instruction. `B` and `C` extend `A`, which has a field `f`,
    /// and `X` is an exception with one. `D` has none, `P` one for a `D`, and `Q`
    /// one for an `R`, which has none but `S` below it has. The first method is `main`.
    fn expect(wanted: []const u8, codes: []const Code) !void {
        return expectWith(wanted, codes, 1 << 21, &.{});
    }

    fn expectWith(wanted: []const u8, codes: []const Code, max_nodes: usize, late: []const construction.Changing.Store) !void {
        var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
        defer arena.deinit();
        const a = arena.allocator();
        var changing: construction.Changing = .{};
        for (late) |store| try changing.stores.put(a, store, {});
        const names = [_][3][]const u8{ .{ library.object, "", "" }, .{ "A", library.object, "LA;" }, .{ "B", "A", "" }, .{ "C", "A", "" }, .{ library.string, library.object, "" }, .{ library.throwable, library.object, "" }, .{ "X", library.throwable, "LA;" }, .{ library.class, library.object, "" }, .{ "D", library.object, "" }, .{ "P", library.object, "LD;" }, .{ "Q", library.object, "LR;" }, .{ "R", library.object, "" }, .{ "S", "R", "LA;" } };
        var world: program.Classes = .{ .arena = a, .list = try a.alloc(@typeInfo(@FieldType(program.Classes, "list")).pointer.child, names.len) };
        for (world.list, names, 0..) |*class, name, i| {
            const fields = try a.dupe(classfile.Field, &.{.{ .access_flags = 0, .name = "f", .descriptor = name[2], .attributes = &.{} }});
            class.* = .{ .entry_name = "", .instantiated = true, .library = std.mem.startsWith(u8, name[0], "java/"), .cf = .{
                .minor = 0,
                .major = 61,
                .constants = try a.dupe(classfile.Constant, &.{ .unused, .{ .utf8 = name[0] }, .{ .class = 1 }, .{ .utf8 = name[1] }, .{ .class = 3 } }),
                .access_flags = 0,
                .this_class = 2,
                .super_class = if (i == 0) 0 else 4,
                .interfaces = &.{},
                .fields = if (name[2].len != 0) fields else &.{},
                .methods = &.{},
                .attributes = &.{},
                .bootstrap_methods = &.{},
            } };
            try world.by_name.put(a, name[0], i);
        }
        const methods = try a.alloc(program.VerifiedMethod, codes.len);
        const owners = try a.alloc(usize, codes.len);
        for (methods, codes, owners) |*method, code, *owner| {
            owner.* = code.class;
            const insts = try a.alloc(bytecode.Inst, code.ops.len);
            for (insts, code.ops, 0..) |*in, op, i| {
                in.* = .{ .at = @intCast(i), .op = op, .leader = i == 0 or std.mem.indexOfScalar(usize, code.leaders, i) != null };
                if (in.leader) in.locals = &@as([6]bytecode.Ty, @splat(.{ .object = library.object }));
            }
            if (code.handler) |handler| {
                const one = try a.create(bytecode.Handler);
                one.* = handler;
                const all = try a.dupe(*bytecode.Handler, &.{one});
                for (insts[code.covered..handler.target]) |*in| in.handlers = all;
            }
            method.* = .{ .entry_name = "", .class_name = names[code.class][0], .method_name = "m", .descriptor = if (method == &methods[0]) "([Ljava/lang/String;)V" else code.descriptor, .receiver = code.receiver, .insts = insts, .native = code.native };
        }
        // Objects of `B` run the second method, and those of `C` the third.
        var called: program.Called = .{ .key = undefined, .from = undefined, .at = 0 };
        try called.versions.appendSlice(a, &.{ .{ .class = 2, .func = 1 }, .{ .class = 3, .func = 2 }, .{ .class = null, .func = 1 } });
        const flow = try follow(a, .{
            .world = &world,
            .methods = methods,
            .owners = owners,
            .called = &.{called},
            .arrays = &.{ .{ .name = objects, .component = null, .holds = null }, .{ .name = "[" ++ objects, .component = 0, .holds = null }, .{ .name = "[LB;", .component = null, .holds = null } },
            .statics = &.{.{ .class_name = "A", .name = "s", .ty = .ref, .bits = 0 }},
            .report = null,
            .changing = &changing,
            .max_nodes = max_nodes,
        });
        var text: std.Io.Writer.Allocating = .init(a);
        const w = &text.writer;
        for (flow.objects, flow.held) |is, all| {
            if (is.array and is.class == null) continue;
            for (all) |held| {
                if (held.objects.len == 0) continue;
                if (w.end != 0) try w.writeAll(", ");
                try name_(w, is);
                try w.writeAll(if (held.late) " late" else "");
                for (held.objects) |to| {
                    try w.writeByte(' ');
                    try name_(w, flow.objects[to]);
                }
            }
        }
        try std.testing.expectEqualStrings(wanted, text.written());
    }

    fn name_(w: *std.Io.Writer, is: Object) !void {
        const short = if (is.array) "array" else is.name[if (std.mem.lastIndexOfScalar(u8, is.name, '/')) |at| at + 1 else 0..];
        try w.writeAll(short);
        if (is.origin.inst) |inst| try w.print("{d}.{d}", .{ is.origin.index, inst });
        for (0..is.origin.inner) |_| try w.writeByte('\'');
    }
};

test "objects get into fields" {
    const T = TestCase;
    const expect = TestCase.expect;
    // Each instruction makes another object.
    try expect("A0.0 B0.2, B0.2 A0.7", &.{.{ .ops = &.{
        T.new("A"), T.set(0), T.new("B"), T.set(1), T.load(0), T.load(1), T.put, T.new("A"), T.set(2), T.load(1), T.load(2), T.put, .ret,
    } }});
    // Out of a field, through a static one, and into a local that had another.
    try expect("A0.0 B0.2, C0.7 B0.2", &.{.{ .ops = &.{
        T.new("A"), T.set(0),     T.new("B"), T.set(1), T.load(0), T.load(1), T.put, T.new("C"), T.set(1), T.load(0), T.get, T.put_static,
        T.load(1),  T.get_static, T.put,      .ret,
    } }});
    // `null` is no object.
    try expect("", &.{.{ .ops = &.{ T.new("A"), .null, T.put, .ret } }});
    // On one path one, on the other path another, which meet on the stack and in
    // a local. In a loop the object of the last round.
    const if_null: bytecode.InstOp = .{ .branch = .{ .cond = .isnull, .target = 5 } };
    try expect("A0.8 B0.2 C0.6", &.{.{ .ops = &.{
        .null, if_null, T.new("B"), T.set(0), .{ .goto = 8 }, .nop, T.new("C"), T.set(0), T.new("A"), T.load(0), T.put, .ret,
    }, .leaders = &.{ 2, 5, 8 } }});
    try expect("A0.2 A0.2", &.{.{ .ops = &.{ .null, T.set(0), T.new("A"), dup2(), T.load(0), T.put, T.set(0), .{ .goto = 2 } }, .leaders = &.{2} }});
    try expect("A0.0 C0.1, C0.1 A0.0", &.{.{ .ops = &.{
        T.new("A"), T.new("C"), .{ .shuffle = .dup2 }, T.put, .{ .shuffle = .swap }, T.put, .ret,
    } }});
    // A cast lets only its own pass.
    try expect("A0.10 B0.3", &.{.{ .ops = &.{
        .null, if_null, .nop, T.new("B"), .{ .goto = 6 }, T.new("C"), T.set(0), T.load(0), T.cast("B"), T.set(1), T.new("A"), T.load(1), T.put, .ret,
    }, .leaders = &.{ 2, 5, 6 } }});
}

fn dup2() bytecode.InstOp {
    return .{ .shuffle = .dup };
}

test "objects get through calls" {
    const T = TestCase;
    const expect = TestCase.expect;
    // Argument and result of a static method.
    const pass: T.Code = .{ .descriptor = "(LA;LA;)LA;", .ops = &.{ T.load(1), .{ .ret_value = .ref } } };
    try expect("A0.0 C0.2", &.{ .{ .ops = &.{ T.new("A"), T.new("B"), T.new("C"), T.call(.static, 1, "(LA;LA;)LA;"), T.put, .ret } }, pass });
    // A method makes another object for each object that it is called for, and
    // so does a static one that it calls.
    const make: T.Code = .{ .descriptor = "(LA;)V", .receiver = true, .ops = &.{ T.load(0), T.new("B"), T.dup, T.load(1), T.put, T.put, .ret } };
    const two = [_]T.Op{ T.new("A"), T.new("C"), T.call(.special, 1, "(LA;)V"), T.new("A"), T.new("B"), T.call(.special, 1, "(LA;)V"), .ret };
    try expect("A0.0 B1.1, A0.3 B1.1, B1.1 B0.4, B1.1 C0.1", &.{ .{ .ops = &two }, make });
    const ask: T.Code = .{ .descriptor = "(LA;)V", .receiver = true, .ops = &.{ T.load(0), T.load(1), T.call(.static, 2, "(LA;)LA;"), T.put, .ret } };
    const wrap: T.Code = .{ .descriptor = "(LA;)LA;", .ops = &.{ T.new("B"), T.dup, T.load(0), T.put, .{ .ret_value = .ref } } };
    try expect("A0.0 B2.0, A0.3 B2.0, B2.0 B0.4, B2.0 C0.1", &.{ .{ .ops = &two }, ask, wrap });
    // With too many of them, those of a class count as one.
    try T.expectWith("A B, B B C", &.{ .{ .ops = &two }, make }, 20, &.{});
    // The class of the object says which method runs.
    const first: T.Code = .{ .class = 2, .descriptor = "(LA;)V", .receiver = true, .ops = &.{ T.load(0), T.load(1), T.put, .ret } };
    const second: T.Code = .{ .class = 3, .descriptor = "(LA;)V", .receiver = true, .ops = &.{ T.load(1), T.load(0), T.put, .ret } };
    try expect("B0.0 A0.1", &.{ .{ .ops = &.{ T.new("B"), T.new("A"), T.select("(LA;)V"), .ret } }, first, second });
    try expect("A0.1 C0.0", &.{ .{ .ops = &.{ T.new("C"), T.new("A"), T.select("(LA;)V"), .ret } }, first, second });
    // Nothing is known of what the runtime returns.
    const native: T.Code = .{ .descriptor = "()LB;", .native = .{ .symbol = "x" } };
    try expect("A0.0 B B0.1", &.{ .{ .ops = &.{ T.new("A"), T.new("B"), T.pop, T.call(.static, 1, "()LB;"), T.put, .ret } }, native });
}

test "objects of the library are told apart by the calls" {
    const T = TestCase;
    const expect = TestCase.expect;
    // `make` gives an object with its argument, through another static method.
    // What a method of such an object makes is another one for each call too.
    const make: T.Code = .{ .class = 7, .descriptor = "(LA;)LA;", .ops = &.{ T.load(0), T.call(.static, 2, "(LA;)LA;"), .{ .ret_value = .ref } } };
    const inner: T.Code = .{ .class = 7, .descriptor = "(LA;)LA;", .ops = &.{ T.new("A"), T.dup, T.load(0), T.put, .{ .ret_value = .ref } } };
    const wrap: T.Code = .{ .descriptor = "()LA;", .receiver = true, .ops = &.{ T.new("A"), T.dup, T.load(0), T.put, .{ .ret_value = .ref } } };
    const twice = [_]T.Op{ T.new("B"), T.call(.static, 1, make.descriptor), T.call(.special, 3, "()LA;"), T.call(.static, 1, make.descriptor), T.pop, .ret };
    try expect("A2.0 B0.0, A2.0 A3.0, A3.0 A2.0", &.{ .{ .ops = &twice }, make, inner, wrap });
    // The same in a method of the program: its calls are not told apart.
    var own = make;
    own.class = 1;
    var own_inner = inner;
    own_inner.class = 1;
    try expect("A2.0 B0.0 A3.0, A3.0 A2.0", &.{ .{ .ops = &twice }, own, own_inner, wrap });
    // Nor are those of a method whose result refers to nothing.
    var text = inner;
    text.descriptor = "(LA;)Ljava/lang/String;";
    // An object that the library makes for one that the library made.
    const outer: T.Code = .{ .class = 0, .descriptor = "(LA;)V", .receiver = true, .ops = &.{ T.new("A"), T.load(1), T.call(.special, 2, "(LA;)V"), .ret } };
    const held: T.Code = .{ .class = 0, .descriptor = "(LA;)V", .receiver = true, .ops = &.{ T.new("A"), T.load(1), T.put, .ret } };
    const both = [_]T.Op{ T.new("A"), T.new("B"), T.call(.special, 1, outer.descriptor), T.new("A"), T.new("C"), T.call(.special, 1, outer.descriptor), .ret };
    try expect("A2.0 C0.4, A2.0 B0.1", &.{ .{ .ops = &both }, outer, held });
    // Two calls in the library, for one object, of a method that only passes on.
    const pass: T.Code = .{ .class = 0, .descriptor = "(LA;)LA;", .ops = &.{ T.load(0), .{ .ret_value = .ref } } };
    const twice_passed: T.Code = .{ .class = 0, .descriptor = "(LA;LA;)V", .receiver = true, .ops = &.{ T.load(0), T.load(1), T.call(.static, 2, pass.descriptor), T.put, T.load(2), T.call(.static, 2, pass.descriptor), T.pop, .ret } };
    const passed = [_]T.Op{ T.new("A"), T.new("B"), T.new("C"), T.call(.special, 1, twice_passed.descriptor), .ret };
    try expect("A0.0 B0.1", &.{ .{ .ops = &passed }, twice_passed, pass });
    const texts = [_]T.Op{ T.new("B"), T.call(.static, 1, text.descriptor), T.pop, T.new("C"), T.call(.static, 1, text.descriptor), T.pop, .ret };
    try expect("A1.0 B0.0 C0.3", &.{ .{ .ops = &texts }, text });
}

test "an object that refers to nothing is told apart by the calls" {
    const T = TestCase;
    // Like `x -> x`, through a method that has the code.
    const same: T.Code = .{ .class = 0, .descriptor = "(LA;)LA;", .receiver = true, .ops = &.{ T.load(1), T.call(.static, 2, "(LA;)LA;"), .{ .ret_value = .ref } } };
    const body: T.Code = .{ .class = 0, .descriptor = "(LA;)LA;", .ops = &.{ T.load(0), .{ .ret_value = .ref } } };
    const uses = [_]T.Op{
        T.new(library.object), T.set(0),   T.new("A"),                           T.load(0), T.new("B"), T.call(.special, 1, same.descriptor), T.put,
        T.load(0),             T.new("C"), T.call(.special, 1, same.descriptor), T.pop,     .ret,
    };
    try T.expect("A0.2 B0.4", &.{ .{ .ops = &uses }, same, body });
    // One that makes something: in the library each call makes another one, and
    // in the program not.
    const make: T.Code = .{ .class = 0, .descriptor = "(LA;)LA;", .receiver = true, .ops = &.{ T.new("A"), T.dup, T.load(1), T.put, .{ .ret_value = .ref } } };
    const makes = [_]T.Op{
        T.new(library.object), T.set(0),   T.load(0),                            T.new("B"), T.call(.special, 1, make.descriptor), T.pop,
        T.load(0),             T.new("C"), T.call(.special, 1, make.descriptor), T.pop,      .ret,
    };
    try T.expect("A1.0 B0.3, A1.0 C0.7", &.{ .{ .ops = &makes }, make });
    var own = makes;
    own[0] = T.new("D");
    var of_program = make;
    of_program.class = 8;
    try T.expect("A1.0 B0.3 C0.7", &.{ .{ .ops = &own }, of_program });
}

test "objects that hold only plain ones count as one" {
    const T = TestCase;
    for ([_][3][]const u8{
        .{ "P", "D", "P D" },
        // The class of the field has a subclass that can hold any `A`.
        .{ "Q", "R", "Q1.0 R, Q1.0 R" },
    }, [_]usize{ 9, 10 }) |case, class| {
        const field: T.Op = .{ .put_field = .{ .class_name = case[0], .name = "f", .descriptor = "LA;", .declared = .{ .class_index = class, .field_index = 0 } } };
        var name: [16]u8 = undefined;
        const make: T.Code = .{ .class = 7, .descriptor = try std.fmt.bufPrint(&name, "(LA;)L{s};", .{case[0]}), .ops = &.{ T.new(case[0]), T.dup, T.load(0), field, .{ .ret_value = .ref } } };
        const uses = [_]T.Op{ T.new(case[1]), T.call(.static, 1, make.descriptor), T.new(case[1]), T.call(.static, 1, make.descriptor), T.pop, T.pop, .ret };
        try T.expect(case[2], &.{ .{ .ops = &uses }, make });
    }
}

test "objects get into arrays" {
    const T = TestCase;
    const expect = TestCase.expect;
    const zero = T.zero;
    const array = T.array(T.objects, 1);
    // Out of an array and into another one.
    try expect("array0.1 B0.4, array0.7 B0.4", &.{.{ .ops = &.{
        zero, array, T.set(0), T.load(0), T.new("B"), T.set(1), zero, array, T.set(2), T.load(0), zero, T.load(1), T.into, T.load(2), zero, T.load(0), zero, T.from, T.into, .ret,
    } }});
    // An array only gets what it can hold.
    try expect("array0.1 B0.4", &.{.{ .ops = &.{
        zero, T.array("[LB;", 1), T.dup, zero, T.new("B"), T.into, T.dup, zero, T.new("C"), T.into, .ret,
    } }});
    // The arrays in an array.
    try expect("array0.2 array0.2', array0.2' B0.6", &.{.{ .ops = &.{
        zero, zero, T.array("[" ++ T.objects, 2), zero, T.from, zero, T.new("B"), T.into, .ret,
    } }});
    // The runtime copies the elements.
    const copy: T.Code = .{ .descriptor = "(Ljava/lang/Object;ILjava/lang/Object;II)V", .native = .{ .symbol = library.copy_symbol } };
    const copied = [_]T.Op{ zero, array, T.set(0), zero, array, T.set(1), T.load(0), zero, T.new("B"), T.into, T.load(0), zero, T.load(1), zero, zero, T.call(.static, 1, copy.descriptor), .ret };
    try expect("array0.1 B0.8, array0.4 B0.8", &.{ .{ .ops = &copied }, copy });
    for ([_][]const u8{ library.clone_symbol, library.range_symbol }) |symbol| {
        const clone: T.Code = .{ .descriptor = "(Ljava/lang/Object;)Ljava/lang/Object;", .native = .{ .symbol = symbol } };
        try expect("array0.1 B0.6", &.{ .{ .ops = &.{ zero, array, T.call(.static, 1, clone.descriptor), T.set(0), T.load(0), zero, T.new("B"), T.into, .ret } }, clone });
    }
    // The copy of an object holds what the object holds.
    const twin: T.Code = .{ .descriptor = "(Ljava/lang/Object;)Ljava/lang/Object;", .native = .{ .symbol = library.clone_object_symbol } };
    const held: FieldAt = .{ .class_index = 6, .field_index = 0 };
    const store: bytecode.InstOp = .{ .put_field = .{ .class_name = "X", .name = "f", .descriptor = "LA;", .declared = held } };
    try expect("X B0.4", &.{ .{ .ops = &.{ T.new("X"), T.call(.static, 1, twin.descriptor), T.cast("X"), T.set(0), T.new("B"), T.set(1), T.load(0), T.load(1), store, .ret } }, twin });
    // Only the arrays that the late instructions store in.
    try T.expectWith("array0.1 late B0.8, array0.4 B0.8", &.{ .{ .ops = &copied }, copy }, 1 << 21, &.{.{ .method = 0, .inst = 9 }});
    try T.expectWith("array0.1 B0.8, array0.4 late B0.8", &.{ .{ .ops = &copied }, copy }, 1 << 21, &.{.{ .method = 0, .inst = 15 }});
}

test "exceptions carry objects" {
    const T = TestCase;
    const x: FieldAt = .{ .class_index = 6, .field_index = 0 };
    const put: bytecode.InstOp = .{ .put_field = .{ .class_name = "X", .name = "f", .descriptor = "LA;", .declared = x } };
    const get: bytecode.InstOp = .{ .get_field = .{ .class_name = "X", .name = "f", .descriptor = "LA;", .declared = x } };
    // The handler has what local 0 had at any instruction before.
    try T.expect("X C0.4, A0.0 B0.2 C0.4, B0.2 C0.4, C0.4 C0.4", &.{.{ .ops = &.{
        T.new("A"),        T.set(1), T.new("B"), T.set(0),  T.new("C"), T.set(2),  T.new("X"), T.dup, T.load(2), put,  T.load(2), T.set(0),
        .{ .throw = .{} }, T.set(3), T.load(1),  T.load(0), T.put,      T.load(0), T.load(3),  get,   T.put,     .ret,
    }, .leaders = &.{13}, .handler = .{ .class_name = "X", .target = 13 }, .covered = 6 }});
}
