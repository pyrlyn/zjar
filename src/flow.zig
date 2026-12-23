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
//! sensitivity for points-to analysis for Java", 2005).
//!
//! Each place for a reference is a node: a local variable at the start of a
//! block, the result of an instruction or a method, a field of an object, the
//! elements of an array. A node has the set of the objects that can be there,
//! which flow along its edges to others. Which method a call runs follows from
//! the objects that it can be called for.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const library = @import("library.zig");
const npe = @import("npe.zig");
const program = @import("program.zig");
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
    changing: *const construction.Changing,
    /// How many nodes there may be. With more, the objects of a class count as
    /// one, as do the arrays of a type that one class makes.
    max_nodes: usize = 1 << 21,
};

pub fn follow(arena: Allocator, in: Input) error{OutOfMemory}!Flow {
    for ([_]bool{ true, false }) |precise| {
        var scratch: std.heap.ArenaAllocator = .init(std.heap.page_allocator);
        defer scratch.deinit();
        var it: Following = .{ .arena = scratch.allocator(), .in = in, .precise = precise };
        it.run() catch |err| switch (err) {
            error.TooLarge => continue,
            error.OutOfMemory => |e| return e,
        };
        return it.result(arena);
    }
    unreachable; // the second has no limit
}

const Node = usize;
const Error = error{ OutOfMemory, TooLarge };

const Following = struct {
    arena: Allocator,
    in: Input,
    precise: bool,
    objects: std.ArrayList(Object) = .empty,
    object_at: std.AutoHashMapUnmanaged(struct { Origin, ?Origin }, usize) = .empty,
    array_at: std.StringHashMapUnmanaged(usize) = .empty,
    /// Of each object: the node of its elements.
    elements: std.ArrayList(Node) = .empty,
    nodes: std.ArrayList(struct {
        objects: std.DynamicBitSetUnmanaged = .{},
        /// Those of them that the uses have not seen.
        fresh: std.ArrayList(usize) = .empty,
        uses: std.ArrayList(Use) = .empty,
    }) = .empty,
    edges: std.AutoHashMapUnmanaged([3]Node, void) = .empty,
    statics: []Node = &.{},
    fields: std.AutoArrayHashMapUnmanaged(struct { usize, FieldAt }, Node) = .empty,
    /// The nodes for all objects of a type.
    types: std.StringArrayHashMapUnmanaged(Node) = .empty,
    /// A method that runs for an object, or without one.
    runs: std.AutoArrayHashMapUnmanaged(struct { usize, ?usize }, Run) = .empty,
    /// How many of them were gone through.
    done: usize = 0,
    /// The arrays of the instructions that store late.
    late: std.ArrayList(Node) = .empty,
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
        copy: struct { to: Node, only: ?Node },
        get: struct { field: FieldAt, of: Node, to: Node },
        put: struct { field: FieldAt, of: Node, from: Node },
        /// The same for the elements of arrays.
        load: Node,
        store: Node,
        /// A method is called for them.
        call: *const Call,
    };

    const Call = struct {
        target: bytecode.Call.Target,
        /// Only for a `Target.method`: the objects of its class.
        of: ?Node,
        args: []const ?Node,
        result: ?Node,
    };

    fn run(f: *Following) Error!void {
        for (f.in.world.list, 0..) |*class, i| if (class.instantiated) {
            _ = try f.object(.{ .name = class.cf.thisName(), .class = i, .origin = .{ .index = i } }, null);
        };
        for (f.in.arrays, 0..) |array, i| {
            try f.array_at.put(f.arena, array.name, i);
            const made = try f.object(.{ .name = array.name, .class = null, .array = true, .origin = .{ .index = i, .array = true } }, null);
            if (bytecode.Elem.ofArray(array.name) == .ref) try f.edge(try f.any(bytecode.componentOf(array.name)), f.elements.items[made], null);
        }
        f.statics = try f.arena.alloc(Node, f.in.statics.len);
        for (f.in.statics, f.statics) |*static, *at| {
            at.* = try f.node();
            if (static.string != null) try f.edge(try f.any(library.string), at.*, null);
        }
        // What the runtime calls: these two, and methods that take nothing.
        try f.enter(0, null, &.{try f.any("[L" ++ library.string ++ ";")}, null);
        if (f.in.report) |report| try f.enter(report, null, &.{try f.any(library.throwable)}, null);
        for (f.in.methods, 0..) |*m, i| {
            if (!m.receiver and m.descriptor[1] == ')') try f.enter(i, null, &.{}, null);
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
        const held = try arena.alloc(std.ArrayList(Flow.Held), objects.len);
        @memset(held, .empty);
        for (f.fields.keys(), f.fields.values()) |key, at| {
            const field = key[1];
            try held[key[0]].append(arena, .{ .field = field, .objects = try f.list(arena, at), .late = f.in.changing.fields.contains(field) });
        }
        var late: std.DynamicBitSetUnmanaged = try .initEmpty(f.arena, objects.len);
        for (f.late.items) |at| for (try f.list(f.arena, at)) |array| late.set(array);
        const out = try arena.alloc([]const Flow.Held, objects.len);
        for (objects, held, out, 0..) |is, *list_, *to, i| {
            if (is.array) try list_.append(arena, .{ .field = null, .objects = try f.list(arena, f.elements.items[i]), .late = late.isSet(i) });
            to.* = list_.items;
        }
        return .{ .objects = objects, .held = out };
    }

    /// The objects of a node.
    fn list(f: *const Following, arena: Allocator, at: Node) ![]const usize {
        var out: std.ArrayList(usize) = .empty;
        var it = f.nodes.items[at].objects.iterator(.{});
        while (it.next()) |i| try out.append(arena, i);
        return out.items;
    }

    fn node(f: *Following) Error!Node {
        if (f.precise and f.nodes.items.len >= f.in.max_nodes) return error.TooLarge;
        try f.nodes.append(f.arena, .{});
        return f.nodes.items.len - 1;
    }

    fn has(f: *const Following, at: Node, i: usize) bool {
        const objects = &f.nodes.items[at].objects;
        return i < objects.bit_length and objects.isSet(i);
    }

    fn put(f: *Following, at: Node, i: usize) Error!void {
        if (f.has(at, i)) return;
        const to = &f.nodes.items[at];
        if (i >= to.objects.bit_length) try to.objects.resize(f.arena, @max(64, 2 * i), false);
        to.objects.set(i);
        if (to.fresh.items.len == 0) try f.changed.append(f.arena, at);
        try to.fresh.append(f.arena, i);
    }

    /// `parent` made the object for which the code runs that makes this one.
    fn object(f: *Following, is: Object, parent: ?Origin) Error!usize {
        const known = try f.object_at.getOrPut(f.arena, .{ is.origin, parent });
        if (known.found_existing) return known.value_ptr.*;
        const i = f.objects.items.len;
        known.value_ptr.* = i;
        try f.objects.append(f.arena, is);
        try f.elements.append(f.arena, try f.node());
        for (f.types.keys(), f.types.values()) |name, at| {
            if (try f.fits(is, name)) try f.put(at, i);
        }
        return i;
    }

    fn fits(f: *const Following, is: Object, name: []const u8) !bool {
        return try bytecode.fits(f.in.world, .{ .object = is.name }, .{ .object = name }) != .no;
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

    fn edge(f: *Following, from: Node, to: Node, only: ?Node) Error!void {
        if (from == to) return;
        const known = try f.edges.getOrPut(f.arena, .{ from, to, only orelse std.math.maxInt(usize) });
        if (!known.found_existing) try f.use(from, .{ .copy = .{ .to = to, .only = only } });
    }

    fn use(f: *Following, at: Node, what: Use) Error!void {
        const from = &f.nodes.items[at];
        try from.uses.append(f.arena, what);
        // `spread` tells it of the fresh ones.
        if (from.objects.findFirstSet() == null) return;
        var seen = try from.objects.clone(f.arena);
        defer seen.deinit(f.arena);
        for (from.fresh.items) |i| seen.unset(i);
        var it = seen.iterator(.{});
        while (it.next()) |i| try f.reach(what, i);
    }

    /// Tells the uses of a node of its fresh objects.
    fn spread(f: *Following, at: Node) Error!void {
        const fresh = f.nodes.items[at].fresh;
        f.nodes.items[at].fresh = .empty;
        // A use that is added meanwhile knows them.
        const count = f.nodes.items[at].uses.items.len;
        for (0..count) |u| {
            const what = f.nodes.items[at].uses.items[u];
            for (fresh.items) |i| try f.reach(what, i);
        }
    }

    /// An object gets to where it is used.
    fn reach(f: *Following, what: Use, i: usize) Error!void {
        const is = f.objects.items[i];
        const of_refs = is.array and bytecode.Elem.ofArray(is.name) == .ref;
        switch (what) {
            .copy => |copy| if (copy.only == null or f.has(copy.only.?, i)) try f.put(copy.to, i),
            .get => |get| if (f.has(get.of, i)) try f.edge(try f.fieldOf(i, get.field), get.to, null),
            .put => |to| if (f.has(to.of, i)) try f.edge(to.from, try f.fieldOf(i, to.field), null),
            .load => |to| if (of_refs) try f.edge(f.elements.items[i], to, null),
            .store => |from| if (of_refs) try f.edge(from, f.elements.items[i], try f.any(bytecode.componentOf(is.name))),
            .call => |call| switch (call.target) {
                .method => |callee| if (f.has(call.of.?, i)) try f.enter(callee, i, call.args, call.result),
                .selector => |selector| {
                    const class = if (is.array) null else is.class;
                    for (f.in.called[selector].versions.items) |version| {
                        if (std.meta.eql(version.class, class)) break try f.enter(version.func.?, i, call.args, call.result);
                    }
                },
            },
        }
    }

    /// Control goes to a method. The first argument is the object for which it
    /// runs, if there is one, and only `context` of all that can be there. A
    /// static method runs for the object of its caller.
    fn enter(f: *Following, callee: usize, context: ?usize, args: []const ?Node, to: ?Node) Error!void {
        const m = &f.in.methods[callee];
        if (m.insts.len == 0) {
            if (m.native) |native| if (native.symbol) |symbol| {
                if (std.mem.eql(u8, symbol, library.clone_symbol)) return f.edge(args[0].?, to.?, null);
                if (std.mem.eql(u8, symbol, library.copy_symbol)) {
                    const between = try f.node();
                    try f.use(args[0].?, .{ .load = between });
                    return f.use(args[2].?, .{ .store = between });
                }
            };
            if (to) |at| try f.edge(try f.anyOf(bytecode.resultDescriptor(m.descriptor)), at, null);
            return;
        }
        const known = try f.runs.getOrPut(f.arena, .{ callee, if (f.precise) context else null });
        if (!known.found_existing) {
            const params = try f.arena.alloc(?Node, args.len);
            for (params, args) |*param, arg| param.* = if (arg != null) try f.node() else null;
            const returns = bytecode.resultOf(m.descriptor) == .ref;
            known.value_ptr.* = .{ .params = params, .result = if (returns) try f.node() else null };
        }
        const there = known.value_ptr.*;
        for (args, there.params, 0..) |arg, param, slot| {
            if (slot == 0 and m.receiver) {
                try f.put(param.?, context.?);
            } else if (arg) |from| try f.edge(from, param.?, null);
        }
        if (to) |at| try f.edge(there.result.?, at, null);
    }

    /// Adds what the instructions of a method do.
    fn method(f: *Following, key: struct { usize, ?usize }, there: Run) Error!void {
        const index = key[0];
        const m = &f.in.methods[index];
        const depth = m.insts[0].locals.len;
        const at = try f.arena.create(Blocks);
        at.* = .{ .f = f, .insts = m.insts, .states = try f.arena.alloc(?[]const ?Node, m.insts.len) };
        @memset(at.states, null);
        for (m.insts, 0..) |in, i| if (in.leader) try at.at.put(f.arena, in.at, i);
        var state: std.ArrayList(?Node) = .empty;
        try state.appendSlice(f.arena, there.params);
        try state.appendNTimes(f.arena, null, depth - there.params.len);
        try at.enter(0, state.items);
        while (at.open.pop()) |first| {
            state.clearRetainingCapacity();
            try state.appendSlice(f.arena, at.states[first].?);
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
                const used = try f.arena.dupe(?Node, state.items[state.items.len - try npe.pops(f.arena, in.op) ..]);
                const pushed = try f.instruction(key, i, used);
                try npe.step(f.arena, &state, in.op, pushed);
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
    fn instruction(f: *Following, key: struct { usize, ?usize }, i: usize, used: []const ?Node) Error!?Node {
        const context = key[1];
        const op = f.in.methods[key[0]].insts[i].op;
        if (f.in.changing.stores.contains(.{ .method = key[0], .inst = i })) try f.late.append(f.arena, used[if (op == .call) 2 else 0].?);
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
                    if (outer) |at| try f.use(at, .{ .store = made });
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
                try f.use(used[0].?, .{ .get = .{ .field = field.declared, .of = try f.classOf(field.declared), .to = to } });
                return to;
            },
            .put_field => |field| if (field.elem() == .ref) {
                try f.use(used[0].?, .{ .put = .{ .field = field.declared, .of = try f.classOf(field.declared), .from = used[1].? } });
            },
            .get_static => |field| if (field.prim() == .ref) return f.statics[field.index],
            .put_static => |field| if (field.prim() == .ref) try f.edge(used[0].?, f.statics[field.index], null),
            .array_load => |access| if (access.elem == .ref) {
                const to = try f.node();
                try f.use(used[0].?, .{ .load = to });
                return to;
            },
            .array_store => |access| if (access.elem == .ref) try f.use(used[0].?, .{ .store = used[2].? }),
            .call => |call| {
                const string = call.made != null;
                const to = if (!string and bytecode.resultOf(call.descriptor) == .ref) try f.node() else null;
                // A static method makes the string.
                if (string or !call.receiver()) {
                    try f.enter(call.target.method, context, used[@intFromBool(string)..], to);
                    return to;
                }
                const made = try f.arena.create(Call);
                made.* = .{ .target = call.target, .of = switch (call.target) {
                    .method => |callee| try f.any(f.in.methods[callee].class_name),
                    .selector => null,
                }, .args = used, .result = to };
                try f.use(used[0].?, .{ .call = made });
                return to;
            },
            else => {},
        }
        return null;
    }

    fn classOf(f: *Following, field: FieldAt) !Node {
        return f.any(f.in.world.list[field.class_index].cf.thisName());
    }

    /// A node for the object that an instruction makes. `is.origin` is for all
    /// objects of the class.
    fn one(f: *Following, is: Object, key: struct { usize, ?usize }, i: usize) Error!Node {
        var made = is;
        var parent: ?Origin = null;
        if (f.precise and try f.leads(is)) {
            made.origin = .{ .index = key[0], .inst = i, .inner = is.origin.inner };
            if (key[1]) |context| parent = f.objects.items[context].origin;
        } else if (is.array) {
            // The class that makes them tells them apart.
            made.origin.inner = 0;
            parent = .{ .index = is.class.? };
        }
        const at = try f.node();
        try f.put(at, try f.object(made, parent));
        return at;
    }

    /// Whether objects are worth telling apart: they refer to others. Of the
    /// exceptions the runtime makes some, and there they count as one.
    fn leads(f: *Following, is: Object) !bool {
        if (is.array) return bytecode.leafClass(is.name) != null;
        if (try f.fits(is, library.throwable)) return false;
        var supers = (try f.in.world.supersOf(is.class.?)).set.iterator(.{});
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
        const state = try b.f.arena.alloc(?Node, locals.len + 1);
        @memcpy(state[0..locals.len], locals);
        state[locals.len] = try b.f.any(handler.class_name orelse library.throwable);
        try b.enterAt(handler.target, state);
    }

    /// Control reaches a block.
    fn enter(b: *Blocks, first: usize, state: []const ?Node) Error!void {
        const locals = b.insts[first].locals;
        if (b.states[first] == null) {
            const there = try b.f.arena.alloc(?Node, state.len);
            for (there, state, 0..) |*to, from, i| {
                // Paths that meet need not have the same in a local that is not
                // used again.
                const dead = i < locals.len and locals[i] == .top;
                to.* = if (from != null and !dead) try b.f.node() else null;
            }
            b.states[first] = there;
            try b.open.append(b.f.arena, first);
        }
        for (b.states[first].?, state) |to, from| if (to != null) try b.f.edge(from.?, to.?, null);
    }
};
