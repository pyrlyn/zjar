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

/// Fills in `Access.message` in verified instructions.
pub fn addMessages(
    arena: Allocator,
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    insts: []Inst,
) error{OutOfMemory}!void {
    for (insts) |in| {
        if (accessOf(in.op) != null) break;
    } else return;

    var index_at: std.AutoHashMapUnmanaged(u16, usize) = .empty;
    const entry = try arena.alloc(?State, insts.len);
    @memset(entry, null);
    for (insts, 0..) |in, i| if (in.leader) try index_at.put(arena, in.at, i);

    const seen = try arena.alloc(bool, insts.len);
    @memset(seen, false);
    entry[0] = .{ .stack = &.{}, .written = try .initEmpty(arena, insts[0].locals.len) };
    var stack: std.ArrayList(?usize) = .empty;
    // One pass, and another one for code that only a jump back leads to.
    var again = true;
    while (again) {
        again = false;
        for (insts, 0..) |in, first| {
            if (!in.leader or entry[first] == null) continue;
            if (!seen[first]) again = true;
            try block(arena, cf, method, insts, first, entry, &index_at, &stack, !seen[first]);
            seen[first] = true;
        }
    }
}

/// Goes through the block that starts at `first`. `name` is whether its
/// messages are still missing.
fn block(
    arena: Allocator,
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    insts: []Inst,
    first: usize,
    entry: []?State,
    index_at: *const std.AutoHashMapUnmanaged(u16, usize),
    stack: *std.ArrayList(?usize),
    name: bool,
) error{OutOfMemory}!void {
    stack.clearRetainingCapacity();
    try stack.appendSlice(arena, entry[first].?.stack);
    var written = try entry[first].?.written.clone(arena);
    for (insts[first..], first..) |*in, i| {
        if (i != first and in.leader) {
            try enter(arena, entry, i, stack.items, written);
            break;
        }
        switch (in.op) {
            inline .array_load, .array_store, .array_length => |*access, tag| if (name) {
                const above: usize = switch (tag) {
                    .array_load => 1,
                    .array_store => 1 + @as(usize, access.elem.prim().slots()),
                    else => 0,
                };
                const source = stack.items[stack.items.len - 1 - above];
                access.message = try message(arena, cf, method, @tagName(tag), access.elem, if (source) |s| insts[s] else null, written);
            },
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
            .goto, .@"switch", .ret, .ret_value => break,
            else => {},
        }
    }
}

fn accessOf(op: bytecode.InstOp) ?bytecode.Access {
    return switch (op) {
        .array_load, .array_store, .array_length => |access| access,
        else => null,
    };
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

/// What the instruction does to the stack.
fn step(arena: Allocator, stack: *std.ArrayList(?usize), op: bytecode.InstOp, index: usize) error{OutOfMemory}!void {
    var pops: usize = 0;
    var pushes: usize = 0;
    switch (op) {
        .nop, .iinc, .goto, .ret => {},
        .iconst, .fconst, .null, .push_out => pushes = 1,
        .lconst, .dconst => pushes = 2,
        .load => |v| pushes = v.ty.slots(),
        .store => |v| pops = v.ty.slots(),
        .bin => |b| {
            pops = @as(usize, b.ty.slots()) + (if (b.op.isShift()) 1 else b.ty.slots());
            pushes = b.ty.slots();
        },
        .neg => |ty| {
            pops = ty.slots();
            pushes = pops;
        },
        .conv => |c| {
            pops = c.from().slots();
            pushes = c.to().slots();
        },
        .cmp => |c| {
            pops = 2 * @as(usize, c.operand().slots());
            pushes = 1;
        },
        .narrow, .new_array, .array_length => {
            pops = 1;
            pushes = 1;
        },
        .array_load => |a| {
            pops = 2;
            pushes = a.elem.prim().slots();
        },
        .array_store => |a| pops = 2 + @as(usize, a.elem.prim().slots()),
        .shuffle => |s| {
            // Moves what other instructions pushed.
            const shape = s.shape();
            const rest = stack.items.len - shape.take;
            var taken: [bytecode.Shuffle.max_take]?usize = undefined;
            @memcpy(taken[0..shape.take], stack.items[rest..]);
            stack.shrinkRetainingCapacity(rest);
            for (shape.put) |i| try stack.append(arena, taken[i]);
        },
        .branch => |b| pops = b.cond.pops(),
        .@"switch" => pops = 1,
        .ret_value => |ty| pops = ty.slots(),
        .get_static => |f| pushes = f.prim().slots(),
        .put_static => |f| pops = f.prim().slots(),
        .println => |ty| pops = @as(usize, ty.slots()) + 1,
        .call => |c| {
            for (try bytecode.params(arena, c.descriptor)) |ty| pops += ty.slots();
            if (bytecode.resultOf(c.descriptor)) |ty| pushes = ty.slots();
        },
    }
    stack.shrinkRetainingCapacity(stack.items.len - pops);
    for (0..pushes) |_| try stack.append(arena, index);
}

fn message(
    arena: Allocator,
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    what: []const u8,
    elem: bytecode.Elem,
    source: ?Inst,
    written: std.DynamicBitSetUnmanaged,
) error{OutOfMemory}![]const u8 {
    var out: std.ArrayList(u8) = .empty;
    if (std.mem.eql(u8, what, "array_length")) {
        try out.appendSlice(arena, "Cannot read the array length");
    } else {
        // The same instructions work on bytes and on booleans.
        const name: []const u8 = if (elem == .byte or elem == .boolean) "byte/boolean" else @tagName(elem);
        try out.print(arena, "Cannot {s} {s} array", .{ if (std.mem.eql(u8, what, "array_load")) "load from" else "store to", name });
    }
    const in = source orelse return out.items;
    switch (in.op) {
        .null => try out.appendSlice(arena, " because \"null\" is null"),
        .load => |v| {
            try out.appendSlice(arena, " because \"");
            try appendLocal(arena, &out, cf, method, in.at, v.slot, written.isSet(v.slot));
            try out.appendSlice(arena, "\" is null");
        },
        .get_static => |f| {
            try out.appendSlice(arena, " because \"");
            try appendClass(arena, &out, f.class_name);
            try out.print(arena, ".{s}\" is null", .{f.name});
        },
        .call => |c| {
            try out.appendSlice(arena, " because the return value of \"");
            try appendClass(arena, &out, c.class_name);
            try out.print(arena, ".{s}(", .{c.method_name});
            for (try bytecode.paramDescriptors(arena, c.descriptor), 0..) |param, i| {
                if (i != 0) try out.appendSlice(arena, ", ");
                try appendType(arena, &out, param);
            }
            try out.appendSlice(arena, ")\" is null");
        },
        else => {},
    }
    return out.items;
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
    if (!written) {
        var next: usize = 0;
        for (try bytecode.paramDescriptors(arena, method.descriptor), 1..) |param, number| {
            const wide = std.mem.eql(u8, param, "J") or std.mem.eql(u8, param, "D");
            if (slot == next) return out.print(arena, "<parameter{d}>", .{number});
            next += if (wide) 2 else 1;
        }
    }
    try out.print(arena, "<local{d}>", .{slot});
}

fn appendClass(arena: Allocator, out: *std.ArrayList(u8), name: []const u8) error{OutOfMemory}!void {
    for (name) |c| try out.append(arena, if (c == '/') '.' else c);
}

fn appendType(arena: Allocator, out: *std.ArrayList(u8), desc: []const u8) error{OutOfMemory}!void {
    const dimensions = std.mem.lastIndexOfScalar(u8, desc, '[');
    const elem = if (dimensions) |last| desc[last + 1 ..] else desc;
    try out.appendSlice(arena, switch (elem[0]) {
        'B' => "byte",
        'C' => "char",
        'D' => "double",
        'F' => "float",
        'I' => "int",
        'J' => "long",
        'S' => "short",
        'Z' => "boolean",
        // No other type is in the descriptor of a method that is compiled.
        else => unreachable,
    });
    if (dimensions) |last| for (0..last + 1) |_| try out.appendSlice(arena, "[]");
}
