//! The messages of NullPointerExceptions.
//!
//! Java 17 says in the message what was null (JEP 358): it looks for the
//! instruction that pushed the reference and names what that one read. The
//! same is done here when a method is compiled. Nothing is named when paths
//! that push the reference in different places meet before it is used.
//!
//! Java goes through the code from the first instruction to the last, so
//! what a loop does later is not known at its start: a parameter that is
//! only written further down in the loop is still called a parameter there.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const classfile = @import("classfile.zig");
const Inst = bytecode.Inst;

/// For each stack slot the index of the instruction that pushed it, or null
/// where there is more than one.
const State = struct {
    stack: []?usize,
    /// The locals that a store on the way here may have changed.
    written: std.DynamicBitSetUnmanaged,
};

/// An operand of an instruction that reads or writes an object.
const Source = struct {
    /// The instruction that pushed it.
    at: ?usize = null,
    /// Whether the local that this one loads may have changed since the start
    /// of the method.
    written: bool = false,
};

/// `object` is the array for an array instruction.
const Operands = struct { object: Source = .{}, index: Source = .{} };

/// Java builds a message when it is thrown and has no such limits. They keep
/// the text for a method within reason; `javac` does not come near them.
const max_text = 4 * 1024 * 1024;
const max_nesting = 1000;

const Error = error{ OutOfMemory, MethodTooLarge };

/// Fills in `message` in verified instructions.
pub fn addMessages(
    arena: Allocator,
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    insts: []Inst,
) Error!void {
    for (insts) |in| {
        if (try belowObject(arena, in.op) != null) break;
    } else return;

    var index_at: std.AutoHashMapUnmanaged(u16, usize) = .empty;
    const entry = try arena.alloc(?State, insts.len);
    @memset(entry, null);
    for (insts, 0..) |in, i| if (in.leader) try index_at.put(arena, in.at, i);

    const seen = try arena.alloc(bool, insts.len);
    @memset(seen, false);
    const operands = try arena.alloc(Operands, insts.len);
    @memset(operands, .{});
    entry[0] = .{ .stack = &.{}, .written = try .initEmpty(arena, insts[0].locals.len) };
    // Java starts at each handler as if nothing had run before. The exception
    // counts as what the first instruction there pushed.
    for (insts) |in| for (in.handlers) |handler| {
        const at = index_at.get(handler.target).?;
        if (entry[at] == null) entry[at] = .{ .stack = try arena.dupe(?usize, &.{at}), .written = try .initEmpty(arena, insts[0].locals.len) };
    };
    var stack: std.ArrayList(?usize) = .empty;
    // One pass, and another one for code that only a jump back leads to.
    var again = true;
    while (again) {
        again = false;
        for (insts, 0..) |in, first| {
            if (!in.leader or entry[first] == null) continue;
            if (!seen[first]) again = true;
            try block(arena, insts, first, entry, &index_at, &stack, if (seen[first]) null else operands);
            seen[first] = true;
        }
    }

    var namer: Namer = .{ .arena = arena, .cf = cf, .method = method, .insts = insts, .operands = operands };
    for (insts, operands) |*in, op| switch (in.op) {
        inline .array_load, .array_store, .array_length, .get_field, .put_field, .call, .throw, .monitor => |*access, tag| {
            if (tag == .call and !access.throws()) continue;
            namer.out = .empty;
            try namer.message(tag, access.*, op.object);
            namer.left -|= namer.out.items.len;
            access.message = namer.out.items;
        },
        else => {},
    };
}

/// Goes through the block that starts at `first`. The first time it notes
/// where the operands come from.
fn block(
    arena: Allocator,
    insts: []const Inst,
    first: usize,
    entry: []?State,
    index_at: *const std.AutoHashMapUnmanaged(u16, usize),
    stack: *std.ArrayList(?usize),
    operands: ?[]Operands,
) error{OutOfMemory}!void {
    stack.clearRetainingCapacity();
    try stack.appendSlice(arena, entry[first].?.stack);
    var written = try entry[first].?.written.clone(arena);
    for (insts[first..], first..) |*in, i| {
        if (i != first and in.leader) {
            try enter(arena, entry, i, stack.items, written);
            break;
        }
        if (operands) |list| if (try belowObject(arena, in.op)) |above| {
            const at = stack.items.len - 1 - above;
            list[i].object = sourceOf(insts, stack.items[at], written);
            if (above != 0) list[i].index = sourceOf(insts, stack.items[at + 1], written);
        };
        switch (in.op) {
            .store => |v| for (v.slot..v.slot + v.ty.slots()) |slot| written.set(slot),
            else => {},
        }
        try step(arena, stack, in.op, i);
        switch (in.op) {
            .goto => |target| try enter(arena, entry, index_at.get(target).?, stack.items, written),
            .branch => |b| try enter(arena, entry, index_at.get(b.target).?, stack.items, written),
            .@"switch" => |s| {
                try enter(arena, entry, index_at.get(s.default).?, stack.items, written);
                for (s.targets) |target| try enter(arena, entry, index_at.get(target).?, stack.items, written);
            },
            else => {},
        }
        switch (in.op) {
            .goto, .@"switch", .ret, .ret_value, .throw => break,
            else => {},
        }
    }
}

fn sourceOf(insts: []const Inst, at: ?usize, written: std.DynamicBitSetUnmanaged) Source {
    const local = switch (insts[at orelse return .{}].op) {
        .load => |v| v.slot,
        else => return .{ .at = at },
    };
    return .{ .at = at, .written = written.isSet(local) };
}

/// How many slots are above the object that the instruction works on. Null
/// for one that works on none.
fn belowObject(arena: Allocator, op: bytecode.InstOp) error{OutOfMemory}!?usize {
    return switch (op) {
        .array_length, .get_field, .throw, .monitor => 0,
        .array_load => 1,
        .array_store => |access| 1 + @as(usize, access.elem.prim().slots()),
        .put_field => |field| field.elem().prim().slots(),
        .call => |c| if (c.throws()) try argumentSlots(arena, c) - @intFromBool(c.named != null) else null,
        else => null,
    };
}

fn argumentSlots(arena: Allocator, call: bytecode.Call) error{OutOfMemory}!usize {
    var slots: usize = 0;
    for (try bytecode.params(arena, call.descriptor)) |ty| slots += ty.slots();
    return slots;
}

/// Control reaches a block.
fn enter(arena: Allocator, entry: []?State, at: usize, stack: []const ?usize, written: std.DynamicBitSetUnmanaged) error{OutOfMemory}!void {
    if (entry[at]) |*state| {
        for (state.stack, stack) |*had, now| {
            if (had.* != now) had.* = null;
        }
        state.written.setUnion(written);
    } else {
        entry[at] = .{ .stack = try arena.dupe(?usize, stack), .written = try written.clone(arena) };
    }
}

/// What the instruction does to the stack. `index` goes in the slots that it
/// pushes.
pub fn step(arena: Allocator, stack: *std.ArrayList(?usize), op: bytecode.InstOp, index: ?usize) error{OutOfMemory}!void {
    if (op == .shuffle) {
        // Moves what other instructions pushed.
        const shape = op.shuffle.shape();
        const rest = stack.items.len - shape.take;
        var taken: [bytecode.Shuffle.max_take]?usize = undefined;
        @memcpy(taken[0..shape.take], stack.items[rest..]);
        stack.shrinkRetainingCapacity(rest);
        for (shape.put) |i| try stack.append(arena, taken[i]);
        return;
    }
    stack.shrinkRetainingCapacity(stack.items.len - try pops(arena, op));
    for (0..pushes(op)) |_| try stack.append(arena, index);
}

/// How many slots the instruction takes from the stack.
pub fn pops(arena: Allocator, op: bytecode.InstOp) error{OutOfMemory}!usize {
    return switch (op) {
        // Java names what was cast.
        .nop, .iinc, .goto, .ret, .check_cast => 0,
        .iconst, .fconst, .string, .class, .null, .new_object, .lconst, .dconst, .load, .get_static => 0,
        .store => |v| v.ty.slots(),
        .bin => |b| @as(usize, b.ty.slots()) + (if (b.op.isShift()) 1 else b.ty.slots()),
        .neg => |ty| ty.slots(),
        .conv => |c| c.from().slots(),
        .cmp => |c| 2 * @as(usize, c.operand().slots()),
        .new_array => |n| n.sizes,
        .narrow, .array_length, .instance_of, .get_field, .@"switch", .throw, .monitor => 1,
        .array_load => 2,
        .array_store => |a| 2 + @as(usize, a.elem.prim().slots()),
        .put_field => |f| 1 + @as(usize, f.elem().prim().slots()),
        .shuffle => |s| s.shape().take,
        .branch => |b| b.cond.pops(),
        .ret_value => |ty| ty.slots(),
        .put_static => |f| f.prim().slots(),
        .text => |text| text.slots(),
        .call => |c| @intFromBool(c.receiver()) + try argumentSlots(arena, c),
    };
}

fn pushes(op: bytecode.InstOp) usize {
    return switch (op) {
        .iconst, .fconst, .string, .class, .null, .new_object => 1,
        .lconst, .dconst => 2,
        .load => |v| v.ty.slots(),
        .bin => |b| b.ty.slots(),
        .neg => |ty| ty.slots(),
        .conv => |c| c.to().slots(),
        .cmp, .new_array, .narrow, .array_length, .instance_of, .text => 1,
        .array_load => |a| a.elem.prim().slots(),
        .get_field => |f| f.elem().prim().slots(),
        .get_static => |f| f.prim().slots(),
        .call => |c| if (bytecode.resultOf(c.descriptor)) |ty| ty.slots() else 0,
        else => 0,
    };
}

const Namer = struct {
    arena: Allocator,
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    insts: []const Inst,
    operands: []const Operands,
    out: std.ArrayList(u8) = .empty,
    /// How much text the method may still have.
    left: usize = max_text,

    /// `access` is what the instruction has.
    fn message(n: *Namer, comptime what: std.meta.Tag(bytecode.InstOp), access: anytype, object: Source) Error!void {
        switch (what) {
            .array_length => try n.out.appendSlice(n.arena, "Cannot read the array length"),
            .throw => try n.out.appendSlice(n.arena, "Cannot throw exception"),
            .monitor => try n.out.print(n.arena, "Cannot {s} synchronized block", .{if (access.enter) "enter" else "exit"}),
            .get_field => try n.out.print(n.arena, "Cannot read field \"{s}\"", .{access.name}),
            .put_field => try n.out.print(n.arena, "Cannot assign field \"{s}\"", .{access.name}),
            .call => {
                try n.out.appendSlice(n.arena, "Cannot invoke \"");
                try n.called(access);
                try n.out.appendSlice(n.arena, "\"");
            },
            else => {
                const name: []const u8 = switch (access.elem) {
                    // The same instructions work on bytes and on booleans.
                    .byte, .boolean => "byte/boolean",
                    .ref => "object",
                    else => @tagName(access.elem),
                };
                try n.out.print(n.arena, "Cannot {s} {s} array", .{ if (what == .array_load) "load from" else "store to", name });
            },
        }
        const before = n.out.items.len;
        try n.out.appendSlice(n.arena, " because ");
        if (object.at) |at| if (n.insts[at].op == .call) try n.out.appendSlice(n.arena, "the return value of ");
        try n.out.appendSlice(n.arena, "\"");
        // Java names an object in an object, but not deeper than this.
        if (try n.expression(object, 5, 0)) {
            try n.out.appendSlice(n.arena, "\" is null");
        } else n.out.shrinkRetainingCapacity(before);
    }

    /// Writes what the instruction read, or returns false if Java has no name
    /// for it. `depth` is how many objects in objects are still named.
    fn expression(n: *Namer, source: Source, depth: usize, nesting: usize) Error!bool {
        if (n.out.items.len > n.left or nesting > max_nesting) return error.MethodTooLarge;
        if (depth == 0) return false;
        const index = source.at orelse return false;
        const in = n.insts[index];
        switch (in.op) {
            .null => try n.out.appendSlice(n.arena, "null"),
            // The ones that a constant in the constant pool gives have no name.
            .iconst => |v| switch (n.method.code.?.code[in.at]) {
                0x12, 0x13 => return false,
                else => try n.out.print(n.arena, "{d}", .{v}),
            },
            .load => |v| try appendLocal(n.arena, &n.out, n.cf, n.method, in.at, v.slot, source.written),
            .get_static => |f| {
                try appendClass(n.arena, &n.out, f.class_name);
                try n.out.print(n.arena, ".{s}", .{f.name});
            },
            .get_field => |f| {
                if (try n.expression(n.operands[index].object, depth - 1, nesting + 1)) try n.out.append(n.arena, '.');
                try n.out.appendSlice(n.arena, f.name);
            },
            .call => |c| try n.called(c),
            .array_load => |access| {
                if (access.elem != .ref and access.elem != .int) return false;
                const from = n.operands[index];
                if (!try n.expression(from.object, depth - 1, nesting + 1)) try n.out.appendSlice(n.arena, "<array>");
                try n.out.appendSlice(n.arena, "[");
                if (!try n.expression(from.index, depth, nesting + 1)) try n.out.appendSlice(n.arena, "...");
                try n.out.appendSlice(n.arena, "]");
            },
            else => return false,
        }
        return true;
    }

    fn called(n: *Namer, call: bytecode.Call) error{OutOfMemory}!void {
        if (call.named) |named| return appendMethod(n.arena, &n.out, named.class_name, named.method_name, named.descriptor);
        try appendMethod(n.arena, &n.out, call.class_name, call.method_name, call.descriptor);
    }
};

/// Such as `com.example.Main.copy(int[], String)`.
pub fn appendMethod(arena: Allocator, out: *std.ArrayList(u8), class: []const u8, method: []const u8, descriptor: []const u8) error{OutOfMemory}!void {
    try appendClass(arena, out, class);
    try out.print(arena, ".{s}(", .{method});
    for (try bytecode.paramDescriptors(arena, descriptor), 0..) |param, i| {
        if (i != 0) try out.appendSlice(arena, ", ");
        try appendType(arena, out, param);
    }
    try out.appendSlice(arena, ")");
}

/// The name in the LocalVariableTable at the load, else its number: among the
/// parameters while the local still holds one, or among the locals.
fn appendLocal(
    arena: Allocator,
    out: *std.ArrayList(u8),
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    at: u16,
    slot: u16,
    written: bool,
) error{OutOfMemory}!void {
    for (method.code.?.attributes) |a| {
        if (!std.mem.eql(u8, a.name, "LocalVariableTable")) continue;
        // `classfile.parse` has checked the length and the constants.
        var i: usize = 2;
        while (i < a.data.len) : (i += 10) {
            const start = std.mem.readInt(u16, a.data[i..][0..2], .big);
            const length = std.mem.readInt(u16, a.data[i + 2 ..][0..2], .big);
            if (at < start or at - start >= length) continue;
            if (std.mem.readInt(u16, a.data[i + 8 ..][0..2], .big) != slot) continue;
            return out.appendSlice(arena, cf.constants[std.mem.readInt(u16, a.data[i + 4 ..][0..2], .big)].utf8);
        }
    }
    const receiver = method.access_flags & classfile.acc.static == 0;
    if (!written) {
        if (receiver and slot == 0) return out.appendSlice(arena, "this");
        var next: usize = @intFromBool(receiver);
        for (try bytecode.paramDescriptors(arena, method.descriptor), 1..) |param, number| {
            const wide = std.mem.eql(u8, param, "J") or std.mem.eql(u8, param, "D");
            if (slot == next) return out.print(arena, "<parameter{d}>", .{number});
            next += if (wide) 2 else 1;
        }
    }
    try out.print(arena, "<local{d}>", .{slot});
}

fn appendClass(arena: Allocator, out: *std.ArrayList(u8), name: []const u8) error{OutOfMemory}!void {
    if (std.mem.eql(u8, name, "java/lang/Object")) return out.appendSlice(arena, "Object");
    if (std.mem.eql(u8, name, "java/lang/String")) return out.appendSlice(arena, "String");
    for (name) |c| try out.append(arena, if (c == '/') '.' else c);
}

fn appendType(arena: Allocator, out: *std.ArrayList(u8), desc: []const u8) error{OutOfMemory}!void {
    const dimensions = std.mem.lastIndexOfScalar(u8, desc, '[');
    const elem = if (dimensions) |last| desc[last + 1 ..] else desc;
    if (elem[0] == 'L') try appendClass(arena, out, elem[1 .. elem.len - 1]) else try out.appendSlice(arena, switch (elem[0]) {
        'B' => "byte",
        'C' => "char",
        'D' => "double",
        'F' => "float",
        'I' => "int",
        'J' => "long",
        'S' => "short",
        'Z' => "boolean",
        else => unreachable,
    });
    if (dimensions) |last| for (0..last + 1) |_| try out.appendSlice(arena, "[]");
}
