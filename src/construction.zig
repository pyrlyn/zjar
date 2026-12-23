//! Finds the fields that a program only writes while nothing but the running
//! constructor knows the object.
//!
//! Such fields never close a circle of objects. An object that a field refers
//! to was known elsewhere when the field was written, so in a circle each
//! object would have got its field before the one that refers to it did.
//! program.zig needs no answer from the ownership file for those circles.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const npe = @import("npe.zig");
const program = @import("program.zig");
const Inst = bytecode.Inst;

/// The fields of objects that the methods write at any other time.
pub const Changing = std.AutoHashMapUnmanaged(bytecode.FieldAt, void);

/// `called` is for calls in which the class of the object decides.
pub fn changing(arena: Allocator, methods: []const program.VerifiedMethod, called: []const program.Called) error{OutOfMemory}!Changing {
    var found: Changing = .empty;
    var it: Following = .{ .arena = arena, .methods = methods, .called = called };
    var constructors: std.ArrayList(usize) = .empty;
    for (methods, 0..) |method, i| {
        if (std.mem.eql(u8, method.method_name, "<init>") and !storesFirst(method.insts)) {
            try constructors.append(arena, i);
            _ = try it.tells(i);
        } else for (method.insts) |in| if (in.op == .put_field) try found.put(arena, in.op.put_field.declared, {});
    }
    // A method calls others, which mostly come later in the list.
    var again = true;
    while (again) {
        const known = it.told.count();
        again = false;
        for (0..known) |back| {
            const i = known - 1 - back;
            if (it.told.values()[i]) continue;
            const tells = try it.follow(it.told.keys()[i], null);
            it.told.values()[i] = tells;
            again = again or tells;
        }
        again = again or it.told.count() != known;
    }
    for (constructors.items) |i| _ = try it.follow(i, &found);
    return found;
}

/// Whether the constructor puts anything in the place of `this`. `javac` never
/// does. Then its fields could be those of another object.
fn storesFirst(insts: []const Inst) bool {
    for (insts) |in| if (in.op == .store and in.op.store.slot == 0) return true;
    return false;
}

/// What a stack slot has. Null where it depends on the path.
const this: usize = 1;
const other: usize = 0;

const State = struct { stack: []?usize, told: bool };

const Following = struct {
    arena: Allocator,
    methods: []const program.VerifiedMethod,
    called: []const program.Called,
    /// Whether these methods let others know the object that they are called
    /// for, as far as it is known.
    told: std.AutoArrayHashMapUnmanaged(usize, bool) = .empty,

    fn tells(f: *Following, method: usize) error{OutOfMemory}!bool {
        const known = try f.told.getOrPut(f.arena, method);
        if (!known.found_existing) known.value_ptr.* = false;
        return known.value_ptr.*;
    }

    /// Follows `this` through a method. Returns whether anything else can know the
    /// object at its end or when it throws. Adds the fields that it writes too
    /// late, or in other objects, to `found`.
    fn follow(f: *Following, method: usize, found: ?*Changing) error{OutOfMemory}!bool {
        const arena = f.arena;
        const insts = f.methods[method].insts;
        // A native method only looks at it.
        if (insts.len == 0) return false;
        var blocks: Blocks = .{ .arena = arena };
        for (insts, 0..) |in, i| if (in.leader) try blocks.at.put(arena, in.at, i);
        try blocks.enter(0, &.{}, false);
        var stack: std.ArrayList(?usize) = .empty;
        var told_ever = false;
        while (blocks.open.pop()) |first| {
            const state = blocks.states.get(first).?;
            stack.clearRetainingCapacity();
            try stack.appendSlice(arena, state.stack);
            var told = state.told;
            for (insts[first..], first..) |*in, i| {
                if (i != first and in.leader) {
                    try blocks.enter(i, stack.items, told);
                    break;
                }
                // It can throw before or after what it does.
                for (in.handlers) |handler| try blocks.enter(blocks.at.get(handler.target).?, &.{other}, told);
                // Also when it is told already: that finds the late writes.
                if (try f.step(in.op, stack.items, told, found)) told = true;
                for (in.handlers) |handler| try blocks.enter(blocks.at.get(handler.target).?, &.{other}, told);
                const pushed: ?usize = switch (in.op) {
                    .load => |v| if (v.slot == 0) this else other,
                    // A method can return the object that it is called for.
                    .call => |call| if (call.receiver() and stack.items[stack.items.len - try npe.pops(arena, in.op)] != other) null else other,
                    else => other,
                };
                try npe.step(arena, &stack, in.op, pushed);
                switch (in.op) {
                    .goto => |target| try blocks.enter(blocks.at.get(target).?, stack.items, told),
                    .branch => |b| try blocks.enter(blocks.at.get(b.target).?, stack.items, told),
                    .@"switch" => |s| {
                        try blocks.enter(blocks.at.get(s.default).?, stack.items, told);
                        for (s.targets) |target| try blocks.enter(blocks.at.get(target).?, stack.items, told);
                    },
                    else => {},
                }
                switch (in.op) {
                    .goto, .@"switch", .ret, .ret_value, .throw => break,
                    else => {},
                }
            }
            told_ever = told_ever or told;
        }
        return told_ever;
    }

    /// Whether the instruction lets others know the object. `told` is whether they
    /// may already.
    fn step(f: *Following, op: bytecode.InstOp, stack: []const ?usize, told: bool, found: ?*Changing) error{OutOfMemory}!bool {
        const used = stack[stack.len - try npe.pops(f.arena, op) ..];
        switch (op) {
            // These only look at the object or move it. The caller knows it.
            .shuffle, .branch, .get_field, .instance_of, .monitor, .ret_value => return false,
            .put_field => |field| {
                const tell = mayHave(used[1..]);
                if (told or tell or used[0] != this) if (found) |all| try all.put(f.arena, field.declared, {});
                return tell;
            },
            .call => |call| if (call.receiver() and used[0] == this) {
                if (mayHave(used[1..])) return true;
                switch (call.target) {
                    .method => |target| return f.tells(target),
                    .selector => |index| for (f.called[index].versions.items) |version| {
                        if (try f.tells(version.func.?)) return true;
                    },
                }
                return false;
            },
            else => {},
        }
        return mayHave(used);
    }
};

fn mayHave(slots: []const ?usize) bool {
    for (slots) |slot| if (slot != other) return true;
    return false;
}

const Blocks = struct {
    arena: Allocator,
    at: std.AutoHashMapUnmanaged(u16, usize) = .empty,
    states: std.AutoHashMapUnmanaged(usize, State) = .empty,
    /// Those to go through, again if their state changed.
    open: std.ArrayList(usize) = .empty,

    /// Control reaches a block.
    fn enter(b: *Blocks, first: usize, stack: []const ?usize, told: bool) error{OutOfMemory}!void {
        const known = try b.states.getOrPut(b.arena, first);
        if (!known.found_existing) {
            known.value_ptr.* = .{ .stack = try b.arena.dupe(?usize, stack), .told = told };
            return b.open.append(b.arena, first);
        }
        const state = known.value_ptr;
        var changed = told and !state.told;
        state.told = state.told or told;
        for (state.stack, stack) |*had, now| if (had.* != null and had.* != now) {
            had.* = null;
            changed = true;
        };
        if (changed) try b.open.append(b.arena, first);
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
    const tell: bytecode.InstOp = .{ .put_static = .{ .class_name = "A", .name = "all", .descriptor = "LA;" } };

    /// Whether a constructor of these instructions writes the field too late.
    /// Those in `leaders` start blocks, and `handler` covers the first two.
    fn late(name: []const u8, ops: []const bytecode.InstOp, leaders: []const usize, handler: ?u16) !bool {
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
        return found.contains(.{ .class_index = 1, .field_index = 2 });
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
