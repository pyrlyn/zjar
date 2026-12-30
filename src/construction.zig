//! Finds the fields and arrays that a program can change once anything but the
//! code that makes the object knows it.
//!
//! What is written before never closes a circle of objects. An object must be
//! known before another one can refer to it, so in a circle each object would
//! have got its reference before the one that refers to it did. program.zig
//! needs no answer from the ownership file for those circles.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const library = @import("library.zig");
const npe = @import("npe.zig");
const program = @import("program.zig");
const serial = @import("serial.zig");
const Inst = bytecode.Inst;

pub const Changing = struct {
    /// The fields of objects that are written late.
    fields: std.AutoHashMapUnmanaged(bytecode.FieldAt, void) = .empty,
    /// The instructions that store references in arrays late.
    stores: std.AutoHashMapUnmanaged(Store, void) = .empty,
    /// Whether `initCause` or `addSuppressed` is called for an exception that others
    /// know. For a new one a cause is as good as one that its constructor takes.
    links: bool = false,

    /// Indices into the methods and the instructions of the method.
    pub const Store = struct { method: usize, inst: usize };
};

/// `called` is for calls in which the class of the object decides.
pub fn changing(arena: Allocator, methods: []const program.VerifiedMethod, called: []const program.Called) error{OutOfMemory}!Changing {
    return changingWithin(arena, methods, called, 1 << 22);
}

/// `max_work` is the largest number of instructions times locals. Of a larger
/// method all writes are late.
fn changingWithin(arena: Allocator, methods: []const program.VerifiedMethod, called: []const program.Called, max_work: usize) error{OutOfMemory}!Changing {
    var found: Changing = .{};
    var it: Following = .{
        .arena = arena,
        .methods = methods,
        .called = called,
        .found = &found,
        .tells = try arena.alloc(bool, methods.len),
        .scratch = .init(arena),
        .max_work = max_work,
    };
    defer it.scratch.deinit();
    @memset(it.tells, false);
    // A method calls others, which mostly come later in the list. What a method
    // writes late only grows with what the others tell.
    var again = true;
    while (again) {
        again = false;
        for (0..methods.len) |back| {
            const i = methods.len - 1 - back;
            const tells = try it.follow(i);
            if (tells and !it.tells[i]) again = true;
            it.tells[i] = tells;
        }
    }
    return found;
}

/// What a slot holds, seen from the running method. The numbers from 4 are two
/// for each object that only this method knows: that object, and one that may
/// be it. An instruction that makes objects stands for the last one it made.
const Value = usize;
/// Not one of those objects.
const other: Value = 0;
/// Anything. Whatever was in the slot, others know it.
const any: Value = 1;
/// The constant `null`. Writing it makes no reference.
const nothing: Value = 2;
/// The object that the method was called for.
const this: Value = 4;

fn made(at: usize) Value {
    return this + 2 * (at + 1);
}

/// The object that the value is or may be.
fn objectOf(value: Value) ?Value {
    return if (value < this) null else value & ~@as(Value, 1);
}

/// What the method has in its locals and on its stack, in this order.
const State = struct {
    slots: std.ArrayList(?usize) = .empty,
    /// Whether `this` was told on the way through the block or at its start.
    told: bool = false,

    /// Now others know the object of the value. Returns whether a slot had it.
    fn tell(state: *State, value: Value) bool {
        const object = objectOf(value) orelse return false;
        if (object == this) state.told = true;
        var had = false;
        for (state.slots.items) |*slot| if (objectOf(slot.*.?) == object) {
            slot.* = any;
            had = true;
        };
        return had;
    }

    /// Takes in what another path has here. Returns whether that is new. A slot
    /// only goes from `nothing` to `other`, from both of them or one object to maybe
    /// that object, and to `any`.
    fn merge(state: *State, from: State) bool {
        var changed = false;
        for (state.slots.items, from.slots.items) |*slot, new| {
            const had = slot.*.?;
            const now = new.?;
            if (had == now) continue;
            const a = objectOf(had);
            const b = objectOf(now);
            if (had != any and now != any and (a == null or b == null or a == b)) {
                slot.* = if (a orelse b) |object| object + 1 else other;
            } else {
                // Also in the slots before this one, which may be done.
                slot.* = any;
                if (state.tell(had)) changed = true;
                if (state.tell(now)) changed = true;
            }
            if (slot.*.? != had) changed = true;
        }
        return changed;
    }
};

const Following = struct {
    arena: Allocator,
    methods: []const program.VerifiedMethod,
    called: []const program.Called,
    found: *Changing,
    /// Whether the methods let others know the object that they are called
    /// for, as far as it is known.
    tells: []bool,
    /// For one method at a time.
    scratch: std.heap.ArenaAllocator,
    max_work: usize,
    /// Whether the method only moves elements, or fills in an object from a
    /// stream, which flow.zig sees to.
    moves: bool = false,
    fills: bool = false,

    /// Goes through a method. Adds what it writes late to `found`. Returns whether
    /// anything else can know its object at the end or when it throws.
    fn follow(f: *Following, method: usize) error{OutOfMemory}!bool {
        const m = &f.methods[method];
        // A native method only looks at it, and so does `getClass`.
        if (m.insts.len == 0 or std.mem.eql(u8, m.class_name, "java/lang/Object") and std.mem.eql(u8, m.method_name, "getClass")) return false;
        f.moves = library.movesElements(m.class_name, m.method_name);
        f.fills = serial.fills(m.class_name, m.method_name, m.descriptor);
        _ = f.scratch.reset(.retain_capacity);
        const arena = f.scratch.allocator();
        // The locals that hold references, each with its place in the state.
        var locals: std.AutoHashMapUnmanaged(u16, usize) = .empty;
        const has_object = m.receiver or library.fillsTrace(m.class_name, m.method_name);
        if (has_object) try locals.put(arena, 0, 0);
        for (m.insts) |in| if (in.op == .store and in.op.store.ty == .ref) {
            const place = locals.count();
            const known = try locals.getOrPut(arena, in.op.store.slot);
            if (!known.found_existing) known.value_ptr.* = place;
        };
        const depth = locals.count();
        if (m.insts.len * depth > f.max_work) {
            for (m.insts, 0..) |in, i| switch (in.op) {
                .put_field => |field| try f.lateField(field),
                .array_store => |access| if (access.elem == .ref) try f.lateStore(.{ .method = method, .inst = i }),
                .call => |call| if (library.copiesArray(call.class_name, call.method_name)) {
                    try f.lateStore(.{ .method = method, .inst = i });
                } else if (library.linksLate(call.method_name)) {
                    f.found.links = true;
                },
                else => {},
            };
            return true;
        }
        var blocks: Blocks = .{ .arena = arena };
        for (m.insts, 0..) |in, i| if (in.leader) try blocks.at.put(arena, in.at, i);
        var state: State = .{};
        try state.slots.appendNTimes(arena, other, depth);
        if (has_object) state.slots.items[0] = this;
        try blocks.enter(0, state);
        var told_ever = false;
        while (blocks.open.pop()) |first| {
            const entry = blocks.states.get(first).?;
            state.slots.clearRetainingCapacity();
            try state.slots.appendSlice(arena, entry.slots.items);
            state.told = entry.told;
            for (m.insts[first..], first..) |*in, i| {
                if (i != first and in.leader) {
                    try blocks.enter(i, state);
                    break;
                }
                const taken = try npe.pops(arena, in.op);
                try f.step(.{ .method = method, .inst = i }, &state, taken);
                var pushed: Value = other;
                const makes = switch (in.op) {
                    .new_object, .new_array => true,
                    .call => |call| call.target == .method and f.methods[call.target.method].written == .array,
                    else => false,
                };
                if (makes) {
                    pushed = made(i);
                    // The one that it made before is another object.
                    for (state.slots.items) |*slot| {
                        if (objectOf(slot.*.?) == pushed) slot.* = any;
                    }
                } else switch (in.op) {
                    .load => |v| if (v.ty == .ref) {
                        if (locals.get(v.slot)) |place| pushed = state.slots.items[place].?;
                    },
                    .store => |v| if (v.ty == .ref) {
                        state.slots.items[locals.get(v.slot).?] = state.slots.getLast();
                    },
                    .null => pushed = nothing,
                    // A method can return the object that it is called for. Text and
                    // the object of a class lead to nothing, so that is no loss.
                    .call => |call| if (call.receiver() and bytecode.resultOf(call.descriptor) == .ref and !std.mem.endsWith(u8, call.descriptor, ")Ljava/lang/String;") and
                        !std.mem.endsWith(u8, call.descriptor, ")Ljava/lang/Class;"))
                    {
                        const receiver = state.slots.items[state.slots.items.len - taken].?;
                        if (objectOf(receiver)) |object| pushed = object + 1;
                    },
                    else => {},
                }
                try npe.step(arena, &state.slots, in.op, pushed);
                // It can throw before it does that too, but then fewer objects are
                // told and the locals are the same.
                for (in.handlers) |handler| try blocks.enterHandler(handler, state, depth);
                switch (in.op) {
                    .goto => |target| try blocks.enter(blocks.at.get(target).?, state),
                    .branch => |b| try blocks.enter(blocks.at.get(b.target).?, state),
                    .@"switch" => |s| {
                        try blocks.enter(blocks.at.get(s.default).?, state);
                        for (s.targets) |target| try blocks.enter(blocks.at.get(target).?, state);
                    },
                    else => {},
                }
                switch (in.op) {
                    .goto, .@"switch", .ret, .ret_value, .throw => break,
                    else => {},
                }
            }
            told_ever = told_ever or state.told;
        }
        return told_ever;
    }

    /// Tells of the objects that the instruction lets others know, and notes what
    /// it writes late. It takes `taken` slots from the stack.
    fn step(f: *Following, at: Changing.Store, state: *State, taken: usize) error{OutOfMemory}!void {
        const method = &f.methods[at.method];
        const op = method.insts[at.inst].op;
        const used = state.slots.items[state.slots.items.len - taken ..];
        const constructs = std.mem.eql(u8, method.method_name, "<init>");
        if (op == .call and library.linksLate(op.call.method_name) and used.len == 2 and used[1].? != nothing and isLate(used[0].?, used[1..], constructs)) f.found.links = true;
        switch (op) {
            // These only look at the object or move it. The caller knows what a
            // method returns, but nothing that this method writes later.
            .shuffle, .branch, .get_field, .instance_of, .monitor, .ret_value, .store, .array_load, .array_length => return,
            .put_field => |field| if (!f.fills and used[1].? != nothing and isLate(used[0].?, used[1..2], constructs)) try f.lateField(field),
            .array_store => |access| if (access.elem == .ref) {
                if (!f.moves and used[2].? != nothing and isLate(used[0].?, used[2..], false)) try f.lateStore(at);
            },
            .call => |call| if (library.copiesArray(call.class_name, call.method_name)) {
                // It keeps neither of them, and others know what is in the first. If
                // both are the same one, elements only move.
                if (isLate(used[2].?, &.{}, false)) try f.lateStore(at);
                return;
            } else if ((call.receiver() or library.fillsTrace(call.class_name, call.method_name)) and objectOf(used[0].?) != null) {
                const object = used[0].?;
                const tells = switch (call.target) {
                    .method => |target| f.tells[target],
                    .selector => |index| for (f.called[index].versions.items) |version| {
                        if (f.tells[version.func.?]) break true;
                    } else false,
                };
                // Telling changes what is in `used`.
                for (used[1..]) |*slot| _ = state.tell(slot.*.?);
                if (tells) _ = state.tell(object);
                return;
            },
            else => {},
        }
        const object: usize = switch (op) {
            .put_field, .array_store => 1,
            else => 0,
        };
        for (used[object..]) |*slot| _ = state.tell(slot.*.?);
    }

    fn lateField(f: *Following, field: bytecode.Field) !void {
        try f.found.fields.put(f.arena, field.declared, {});
    }

    fn lateStore(f: *Following, at: Changing.Store) !void {
        try f.found.stores.put(f.arena, at, {});
    }
};

/// Whether others may know the object that these values are written to, or
/// whether it may be one of them.
fn isLate(object: Value, values: []const ?usize, constructs: bool) bool {
    // Exactly one object. The one of a method that is no constructor is known.
    if (objectOf(object) != object or (object == this and !constructs)) return true;
    for (values) |value| if (objectOf(value.?) == object) return true;
    return false;
}

const Blocks = struct {
    arena: Allocator,
    at: std.AutoHashMapUnmanaged(u16, usize) = .empty,
    states: std.AutoHashMapUnmanaged(usize, State) = .empty,
    /// Those to go through, again if their state changed.
    open: std.ArrayList(usize) = .empty,

    /// Control reaches a block.
    fn enter(b: *Blocks, first: usize, state: State) error{OutOfMemory}!void {
        const known = try b.states.getOrPut(b.arena, first);
        if (!known.found_existing) {
            known.value_ptr.* = .{};
            try known.value_ptr.slots.appendSlice(b.arena, state.slots.items);
        } else if (!known.value_ptr.merge(state)) return;
        try b.open.append(b.arena, first);
    }

    /// The stack has only the exception there.
    fn enterHandler(b: *Blocks, handler: *const bytecode.Handler, state: State, depth: usize) error{OutOfMemory}!void {
        var there: State = .{};
        try there.slots.ensureTotalCapacity(b.arena, depth + 1);
        there.slots.appendSliceAssumeCapacity(state.slots.items[0..depth]);
        there.slots.appendAssumeCapacity(other);
        try b.enter(b.at.get(handler.target).?, there);
    }
};

const TestCase = struct {
    fn load(slot: u16) bytecode.InstOp {
        return .{ .load = .{ .slot = slot, .ty = .ref } };
    }

    /// `Object.<init>`, one that tells others of the object, and one that
    /// calls that one.
    fn construct(target: usize, descriptor: []const u8) bytecode.InstOp {
        return .{ .call = .{ .class_name = "A", .method_name = "<init>", .descriptor = descriptor, .how = .constructor, .target = .{ .method = target } } };
    }

    fn call(target: bytecode.Call.Target) bytecode.InstOp {
        return .{ .call = .{ .class_name = "A", .method_name = "m", .descriptor = "()LA;", .how = .virtual, .target = target } };
    }

    /// One that returns its object, one that tells through another one, and
    /// that one. An object may run the first or the second.
    const me: bytecode.Call.Target = .{ .method = 4 };
    const deep: bytecode.Call.Target = .{ .method = 5 };
    const either: bytecode.Call.Target = .{ .selector = 0 };

    const put: bytecode.InstOp = .{ .put_field = .{ .class_name = "A", .name = "f", .descriptor = "LA;", .declared = .{ .class_index = 1, .field_index = 2 } } };
    /// A write of another field.
    const keep: bytecode.InstOp = .{ .put_field = .{ .class_name = "B", .name = "g", .descriptor = "LA;", .declared = .{ .class_index = 2, .field_index = 0 } } };
    const copy: bytecode.InstOp = .{ .call = .{ .class_name = "java/lang/System", .method_name = "arraycopy", .descriptor = "(Ljava/lang/Object;ILjava/lang/Object;II)V", .how = .static } };
    const tell: bytecode.InstOp = .{ .put_static = .{ .class_name = "A", .name = "all", .descriptor = "LA;" } };

    /// Whether a constructor of these instructions writes the field too late.
    /// Those in `leaders` start blocks, and `handler` covers the first two.
    fn late(name: []const u8, ops: []const bytecode.InstOp, leaders: []const usize, handler: ?u16) !bool {
        return (try lateIn(name, ops, leaders, handler)).field;
    }

    const Late = struct { field: bool, array: bool, links: bool };

    /// The same for the field and for arrays.
    fn lateIn(name: []const u8, ops: []const bytecode.InstOp, leaders: []const usize, handler: ?u16) !Late {
        var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
        defer arena.deinit();
        const a = arena.allocator();
        const insts = try a.alloc(Inst, ops.len);
        for (insts, ops, 0..) |*in, op, i| in.* = .{ .at = @intCast(i), .op = op, .leader = i == 0 or std.mem.indexOfScalar(usize, leaders, i) != null };
        if (handler) |target| {
            const one = try a.create(bytecode.Handler);
            one.* = .{ .target = target, .class_name = null };
            for (insts[0..2]) |*in| in.handlers = try a.dupe(*bytecode.Handler, &.{one});
        }
        const telling = [_]Inst{ .{ .at = 0, .op = load(0), .leader = true }, .{ .at = 1, .op = tell, .leader = false }, .{ .at = 2, .op = .ret, .leader = false } };
        const calling = [_]Inst{ .{ .at = 0, .op = load(0), .leader = true }, .{ .at = 1, .op = construct(1, "()V"), .leader = false }, .{ .at = 2, .op = .ret, .leader = false } };
        const returning = [_]Inst{ .{ .at = 0, .op = load(0), .leader = true }, .{ .at = 1, .op = .{ .ret_value = .ref }, .leader = false } };
        const passing = [_]Inst{ .{ .at = 0, .op = load(0), .leader = true }, .{ .at = 1, .op = call(.{ .method = 6 }), .leader = false }, .{ .at = 2, .op = .{ .ret_value = .ref }, .leader = false } };
        const common: program.VerifiedMethod = .{ .entry_name = "", .class_name = "A", .method_name = "<init>", .descriptor = "()V", .receiver = true, .insts = &.{} };
        var methods: [7]program.VerifiedMethod = @splat(common);
        methods[1].insts = &telling;
        methods[2].insts = &calling;
        methods[3].insts = insts;
        methods[3].method_name = name;
        for (methods[4..], [_][]const Inst{ &returning, &passing, &telling }) |*method, code| {
            method.method_name = "m";
            method.insts = code;
        }
        var called: program.Called = .{ .key = undefined, .from = undefined, .at = 0 };
        try called.versions.appendSlice(a, &.{ .{ .class = 1, .func = 4 }, .{ .class = 2, .func = 5 } });
        const found = try changing(a, &methods, &.{called});
        return .{ .field = found.fields.contains(.{ .class_index = 1, .field_index = 2 }), .array = found.stores.count() != 0, .links = found.links };
    }
};

test "fields that are written before anything knows the object" {
    const load = TestCase.load;
    const construct = TestCase.construct;
    const put = TestCase.put;
    const tell = TestCase.tell;
    const init = "<init>";
    const late = TestCase.late;
    const ref: bytecode.Var = .{ .slot = 1, .ty = .ref };
    const if_null: bytecode.InstOp = .{ .branch = .{ .cond = .isnull, .target = 5 } };
    const expect = std.testing.expect;
    try expect(!try late(init, &.{ load(0), construct(0, "()V"), load(0), load(1), put, .ret }, &.{}, null));
    // In another method, in another object, and the object itself.
    try expect(try late("set", &.{ load(0), load(1), put, .ret }, &.{}, null));
    try expect(try late(init, &.{ load(1), load(2), put, .ret }, &.{}, null));
    try expect(try late(init, &.{ load(0), load(0), put, .ret }, &.{}, null));
    // After it is told and before.
    try expect(try late(init, &.{ load(0), tell, load(0), load(1), put, .ret }, &.{}, null));
    try expect(!try late(init, &.{ load(0), load(1), put, load(0), tell, .ret }, &.{}, null));
    // In a field of another object.
    try expect(try late(init, &.{ load(1), load(0), TestCase.keep, load(0), load(1), put, .ret }, &.{}, null));
    // By a constructor, by one that calls it, and as an argument.
    try expect(try late(init, &.{ load(0), construct(1, "()V"), load(0), load(1), put, .ret }, &.{}, null));
    try expect(try late(init, &.{ load(0), construct(2, "()V"), load(0), load(1), put, .ret }, &.{}, null));
    try expect(try late(init, &.{ load(1), load(0), construct(0, "(LA;)V"), load(0), load(1), put, .ret }, &.{}, null));
    try expect(try late(init, &.{ load(0), load(0), construct(0, "(LA;)V"), load(0), load(1), put, .ret }, &.{}, null));
    // By a method that is called for it, or one of those that may run.
    const pop: bytecode.InstOp = .{ .shuffle = .pop };
    try expect(!try late(init, &.{ load(0), TestCase.call(TestCase.me), pop, load(0), load(1), put, .ret }, &.{}, null));
    try expect(try late(init, &.{ load(0), TestCase.call(TestCase.deep), pop, load(0), load(1), put, .ret }, &.{}, null));
    try expect(try late(init, &.{ load(0), TestCase.call(TestCase.either), pop, load(0), load(1), put, .ret }, &.{}, null));
    // What a method returns may be the object.
    try expect(try late(init, &.{ load(0), load(0), TestCase.call(TestCase.me), put, .ret }, &.{}, null));
    // Unless that is text or the object of a class.
    for ([_][]const u8{ "()Ljava/lang/String;", "()Ljava/lang/Class;" }) |descriptor| {
        const of: bytecode.InstOp = .{ .call = .{ .class_name = "A", .method_name = "m", .descriptor = descriptor, .how = .virtual, .target = TestCase.me } };
        try expect(!try late(init, &.{ load(0), load(0), of, put, .ret }, &.{}, null));
    }
    // For another object the constructor tells nothing of this one.
    try expect(!try late(init, &.{ load(1), construct(1, "()V"), load(0), load(1), put, .ret }, &.{}, null));
    // Through a local, and with something else in the place of `this`.
    try expect(try late(init, &.{ load(0), .{ .store = ref }, load(0), load(1), put, .ret }, &.{}, null));
    try expect(try late(init, &.{ load(1), .{ .store = .{ .slot = 0, .ty = .ref } }, load(0), load(1), put, .ret }, &.{}, null));
    // Looking at the object tells nobody.
    try expect(!try late(init, &.{ load(0), if_null, load(0), load(1), put, .ret }, &.{ 2, 5 }, null));
    // On one of the paths, and later in a loop.
    try expect(try late(init, &.{ load(1), if_null, load(0), tell, .nop, load(0), load(1), put, .ret }, &.{ 2, 5 }, null));
    try expect(try late(init, &.{ load(0), load(1), put, load(0), tell, .{ .goto = 0 } }, &.{}, null));
    // `this` on one path and something else on the other.
    try expect(try late(init, &.{ load(1), if_null, load(1), .{ .goto = 6 }, .nop, load(0), load(1), put, .ret }, &.{ 2, 5, 6 }, null));
    // The instruction that tells may throw.
    try expect(try late(init, &.{ load(0), tell, .ret, load(0), load(1), put, .ret }, &.{3}, 3));
    // The exception is not `this`, though the handler starts with that.
    try expect(!try late(init, &.{ .nop, .nop, .ret, load(0), load(1), put, .ret }, &.{3}, 3));
}

test "objects and arrays that only the running method knows" {
    const load = TestCase.load;
    const put = TestCase.put;
    const tell = TestCase.tell;
    const dup: bytecode.InstOp = .{ .shuffle = .dup };
    const new: bytecode.InstOp = .{ .new_object = .{ .class_name = "A" } };
    const array: bytecode.InstOp = .{ .new_array = .{ .class_name = "[LA;" } };
    const into: bytecode.InstOp = .{ .array_store = .{ .elem = .ref } };
    const zero: bytecode.InstOp = .{ .iconst = 0 };
    const back: bytecode.InstOp = .{ .ret_value = .ref };
    const Set = struct {
        fn set(slot: u16) bytecode.InstOp {
            return .{ .store = .{ .slot = slot, .ty = .ref } };
        }
        fn fields(ops: []const bytecode.InstOp, leaders: []const usize) !bool {
            return (try TestCase.lateIn("m", ops, leaders, null)).field;
        }
        fn arrays(ops: []const bytecode.InstOp, leaders: []const usize) !bool {
            return (try TestCase.lateIn("m", ops, leaders, null)).array;
        }
    };
    const set = Set.set;
    const fields = Set.fields;
    const arrays = Set.arrays;
    const expect = std.testing.expect;
    // A new object, from the stack and through locals, before and after it is told.
    try expect(!try fields(&.{ new, load(1), put, .ret }, &.{}));
    try expect(!try fields(&.{ new, set(2), load(2), set(3), load(3), load(1), put, load(2), back }, &.{}));
    try expect(!try fields(&.{ new, dup, load(1), put, tell, .ret }, &.{}));
    try expect(try fields(&.{ new, dup, tell, load(1), put, .ret }, &.{}));
    try expect(try fields(&.{ new, set(2), load(2), set(3), load(3), tell, load(2), load(1), put, .ret }, &.{}));
    // Itself, and another new one, which is told by that.
    try expect(try fields(&.{ new, dup, put, .ret }, &.{}));
    try expect(!try fields(&.{ new, new, put, .ret }, &.{}));
    try expect(try fields(&.{ new, set(2), new, load(2), put, load(2), load(1), put, .ret }, &.{}));
    // Its constructor tells of it, or not.
    try expect(!try fields(&.{ new, dup, TestCase.construct(0, "()V"), load(1), put, .ret }, &.{}));
    try expect(try fields(&.{ new, dup, TestCase.construct(1, "()V"), load(1), put, .ret }, &.{}));
    try expect(try fields(&.{ new, dup, dup, TestCase.construct(0, "(LA;)V"), load(1), put, .ret }, &.{}));
    // What a method returns may be the object, or the one before in a loop.
    try expect(try fields(&.{ new, TestCase.call(TestCase.me), load(1), put, .ret }, &.{}));
    try expect(try fields(&.{ new, dup, TestCase.call(TestCase.me), tell, load(1), put, .ret }, &.{}));
    // Two rounds: local 2 has the object of the first one.
    try expect(try fields(&.{ zero, .{ .store = .{ .slot = 4, .ty = .int } }, new, load(2), load(1), put, set(2), .{ .goto = 2 } }, &.{2}));
    // Each round makes one of two objects. Local 2 has either, so this must end.
    try expect(try fields(&.{ load(1), .{ .branch = .{ .cond = .isnull, .target = 5 } }, new, set(2), .{ .goto = 7 }, new, set(2), load(2), load(1), put, .{ .goto = 0 } }, &.{ 2, 5, 7 }));
    // On one path the object is new, on the other one it is not.
    const if_null: bytecode.InstOp = .{ .branch = .{ .cond = .isnull, .target = 5 } };
    try expect(try fields(&.{ new, set(2), load(1), if_null, .{ .goto = 7 }, load(1), set(2), load(2), load(1), put, .ret }, &.{ 4, 5, 7 }));
    try expect(try fields(&.{ new, set(2), load(1), if_null, .{ .goto = 7 }, load(2), tell, load(2), load(1), put, .ret }, &.{ 4, 5, 7 }));
    // Local 3 has the object only on one path. The object may be in itself then,
    // and telling of what is in local 3 tells of the object.
    for ([_][2]bytecode.InstOp{ .{ load(2), load(1) }, .{ load(1), load(2) } }) |one| {
        try expect(try fields(&.{ new, set(2), load(1), if_null, .{ .goto = 7 }, one[0], .{ .goto = 8 }, one[1], set(3), load(2), load(3), put, .ret }, &.{ 4, 5, 7, 8 }));
        try expect(try fields(&.{ new, set(2), load(1), if_null, .{ .goto = 7 }, one[0], .{ .goto = 8 }, one[1], set(3), load(3), tell, load(2), load(1), put, .ret }, &.{ 4, 5, 7, 8 }));
    }
    // On the other path it has one that is told, from which nobody goes back.
    for ([_][2]bytecode.InstOp{ .{ load(2), load(4) }, .{ load(4), load(2) } }) |one| {
        try expect(try fields(&.{ new, set(2), load(1), if_null, .{ .goto = 11 }, new, set(4), load(4), tell, one[0], .{ .goto = 16 }, new, set(4), load(4), tell, one[1], set(3), load(3), tell, load(2), load(1), put, .ret }, &.{ 4, 5, 11, 16 }));
    }
    // Of two objects it has one or the other. Nobody follows both.
    try expect(try fields(&.{ new, set(2), load(1), if_null, .{ .goto = 7 }, load(2), .{ .goto = 9 }, new, .nop, set(3), load(2), load(1), put, .ret }, &.{ 4, 5, 7, 9 }));
    try expect(try fields(&.{ new, set(2), load(1), if_null, .{ .goto = 7 }, new, .{ .goto = 9 }, load(2), .nop, set(3), load(2), load(1), put, .ret }, &.{ 4, 5, 7, 9 }));
    // An array, with something, itself, and after it is told.
    try expect(!try arrays(&.{ zero, array, zero, load(1), into, .ret }, &.{}));
    try expect(try arrays(&.{ zero, array, dup, zero, .{ .shuffle = .swap }, into, .ret }, &.{}));
    try expect(try arrays(&.{ zero, array, dup, tell, zero, load(1), into, .ret }, &.{}));
    try expect(try arrays(&.{ load(1), zero, load(1), into, .ret }, &.{}));
    // Storing in the array tells of the element, but not of the array.
    try expect(!try fields(&.{ zero, array, zero, new, dup, load(1), put, into, .ret }, &.{}));
    try expect(try fields(&.{ new, set(2), zero, array, zero, load(2), into, load(2), load(1), put, .ret }, &.{}));
    try expect(!try arrays(&.{ zero, array, set(2), load(2), zero, load(1), into, load(2), zero, load(1), into, .ret }, &.{}));
    // Copying in a new array and in one that is told. It tells of neither.
    const copy = TestCase.copy;
    try expect(!try arrays(&.{ load(1), zero, zero, array, zero, zero, copy, .ret }, &.{}));
    try expect(!try arrays(&.{ zero, array, set(2), load(1), zero, load(2), zero, zero, copy, load(2), zero, load(1), into, .ret }, &.{}));
    try expect(try arrays(&.{ zero, array, dup, tell, set(2), load(1), zero, load(2), zero, zero, copy, .ret }, &.{}));
    // `null` can be written any time, but not what is `null` on one path only.
    try expect(!try fields(&.{ load(1), .null, put, .ret }, &.{}));
    try expect(!try fields(&.{ .null, set(2), load(1), load(2), put, .ret }, &.{}));
    try expect(!try arrays(&.{ load(1), zero, .null, into, .ret }, &.{}));
    for ([_][2]bytecode.InstOp{ .{ .null, load(1) }, .{ load(1), .null } }) |one| {
        try expect(try fields(&.{ load(1), .nop, load(1), if_null, .{ .goto = 7 }, one[0], .{ .goto = 8 }, one[1], put, .ret }, &.{ 4, 5, 7, 8 }));
    }
    for ([_][2]bytecode.InstOp{ .{ .null, load(2) }, .{ load(2), .null } }) |one| {
        try expect(try fields(&.{ new, set(2), load(1), if_null, .{ .goto = 7 }, one[0], .{ .goto = 8 }, one[1], tell, load(2), load(1), put, .ret }, &.{ 4, 5, 7, 8 }));
    }
    // Looking at the array tells nobody.
    try expect(!try arrays(&.{ zero, array, dup, .{ .array_length = .{ .elem = .ref } }, load(1), into, .ret }, &.{}));
    // Casting neither.
    try expect(!try fields(&.{ new, .{ .check_cast = .{ .class_name = "A" } }, load(1), put, .ret }, &.{}));
}

test "causes of new exceptions" {
    const load = TestCase.load;
    const Set = struct {
        fn link(name: []const u8) bytecode.InstOp {
            return .{ .call = .{ .class_name = "A", .method_name = name, .descriptor = "(Ljava/lang/Throwable;)Ljava/lang/Throwable;", .how = .virtual, .target = TestCase.me } };
        }
        fn links(name: []const u8, ops: []const bytecode.InstOp) !bool {
            return (try TestCase.lateIn(name, ops, &.{}, null)).links;
        }
    };
    const links = Set.links;
    const dup: bytecode.InstOp = .{ .shuffle = .dup };
    const new: bytecode.InstOp = .{ .new_object = .{ .class_name = "A" } };
    const back: bytecode.InstOp = .{ .ret_value = .ref };
    const expect = std.testing.expect;
    for ([_][]const u8{ "initCause", "addSuppressed" }) |name| {
        const link = Set.link(name);
        try expect(!try links("m", &.{ new, load(1), link, back }));
        try expect(!try links("m", &.{ new, dup, TestCase.construct(0, "()V"), load(1), link, back }));
        // Its constructor tells of it, something else does, and it is another one.
        try expect(try links("m", &.{ new, dup, TestCase.construct(1, "()V"), load(1), link, back }));
        try expect(try links("m", &.{ new, dup, TestCase.tell, load(1), link, back }));
        try expect(try links("m", &.{ load(1), load(2), link, back }));
        try expect(try links("m", &.{ load(0), load(1), link, back }));
        // The constructor itself does it. `null` is no cause.
        try expect(!try links("<init>", &.{ load(0), load(1), link, .{ .shuffle = .pop }, .ret }));
        try expect(!try links("m", &.{ load(1), .null, link, back }));
    }
}

test "all writes of a very large method are late" {
    var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
    defer arena.deinit();
    const load = TestCase.load;
    const zero: bytecode.InstOp = .{ .iconst = 0 };
    const array: bytecode.InstOp = .{ .new_array = .{ .class_name = "[LA;" } };
    const copy = TestCase.copy;
    const ops = [_]bytecode.InstOp{
        .{ .new_object = .{ .class_name = "A" } }, load(0),                               TestCase.put,
        zero,                                      array,                                 zero,
        load(0),                                   .{ .array_store = .{ .elem = .ref } }, zero,
        .{ .new_array = .{ .class_name = "[I" } }, zero,                                  zero,
        .{ .array_store = .{ .elem = .int } },     load(0),                               zero,
        load(0),                                   zero,                                  zero,
        copy,                                      .ret,
    };
    var insts: [ops.len]Inst = undefined;
    for (&insts, ops, 0..) |*in, op, i| in.* = .{ .at = @intCast(i), .op = op, .leader = i == 0 };
    const method: program.VerifiedMethod = .{ .entry_name = "", .class_name = "A", .method_name = "m", .descriptor = "()V", .receiver = true, .insts = &insts };
    for ([_]usize{ ops.len, ops.len - 1 }, [_]bool{ false, true }) |max_work, late| {
        const found = try changingWithin(arena.allocator(), &.{ method, method }, &.{}, max_work);
        try std.testing.expectEqual(late, found.fields.contains(.{ .class_index = 1, .field_index = 2 }));
        for (0..2) |m| {
            try std.testing.expectEqual(late, found.stores.contains(.{ .method = m, .inst = 7 }));
            try std.testing.expect(found.stores.contains(.{ .method = m, .inst = 18 }));
        }
        try std.testing.expectEqual(@as(usize, if (late) 4 else 2), found.stores.count());
    }
}
