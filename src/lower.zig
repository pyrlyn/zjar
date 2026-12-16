//! Stack bytecode to a small SSA IR.
//!
//! Integer wraparound is the wrapping operator. A Java shift becomes an `and`
//! with 31 and then the shift, so the IR does not hand LLVM an unbounded
//! shift count. `System.out.println(int)` is one effect; the `PrintStream`
//! reference is not a value. A method's parameters enter through a block of
//! their own, because bytecode may branch back to offset 0 and an LLVM entry
//! block must not have predecessors.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const classfile = @import("classfile.zig");
const program = @import("program.zig");

pub const LowerError = error{ BadIr, OutOfMemory };

pub const Value = u32;

/// Stands for the method entry in `Block.preds` of block 0.
pub const entry_pred = std.math.maxInt(usize);

pub const Val = union(enum) {
    param: u16,
    iconst: i32,
    /// Defined by a phi or a body instruction. Printed as `%vN`.
    inst,
};

pub const Phi = struct {
    dst: Value,
    /// Parallel to `Block.preds`. Filled when that predecessor is lowered.
    incoming: []?Value,
};

pub const Effect = union(enum) {
    bin: struct { dst: Value, op: bytecode.Bin, lhs: Value, rhs: Value },
    ineg: struct { dst: Value, arg: Value },
    call: struct { dst: ?Value, func: usize, args: []Value },
    println: Value,
};

pub const Term = union(enum) {
    ret,
    iret: Value,
    jump: usize,
    branch: struct {
        cond: bytecode.Cond,
        lhs: Value,
        rhs: ?Value,
        then_block: usize,
        else_block: usize,
    },
    @"switch": struct {
        value: Value,
        default: usize,
        /// Cases that lead to `default` are left out.
        keys: []const i32,
        /// Parallel to `keys`.
        blocks: []const usize,
    },
};

pub const Block = struct {
    /// Bytecode offset of the first instruction. Also the LLVM label.
    at: u16,
    /// Predecessor blocks; `entry_pred` is the method entry.
    preds: []usize,
    phis: []Phi,
    effects: []Effect,
    term: Term,
};

pub const Func = struct {
    class_name: []const u8,
    method_name: []const u8,
    descriptor: []const u8,
    params: u16,
    returns_int: bool,
    vals: []Val,
    blocks: []Block,
};

pub const Ir = struct {
    funcs: []const Func,
    /// Index of `main(String[])`, called from the process entry.
    main_func: usize,
};

pub fn lower(arena: Allocator, methods: []const program.VerifiedMethod) LowerError!Ir {
    const funcs = try arena.alloc(Func, methods.len);
    var main_func: ?usize = null;
    for (methods, 0..) |m, i| {
        if (isMain(m)) main_func = i;
        funcs[i] = try lowerFunc(arena, m, methods);
    }
    return .{ .funcs = funcs, .main_func = main_func orelse return error.BadIr };
}

fn isMain(m: program.VerifiedMethod) bool {
    return std.mem.eql(u8, m.method_name, classfile.main_name) and
        std.mem.eql(u8, m.descriptor, classfile.main_descriptor);
}

fn lowerFunc(arena: Allocator, method: program.VerifiedMethod, methods: []const program.VerifiedMethod) LowerError!Func {
    const insts = method.insts;
    if (insts.len == 0) return error.BadIr;
    const nlocals = insts[0].locals.len;

    var starts: std.ArrayList(usize) = .empty;
    for (insts, 0..) |in, i| if (i == 0 or in.leader) try starts.append(arena, i);
    const blocks_n = starts.items.len;
    const preds = try arena.alloc(std.ArrayList(usize), blocks_n);
    for (preds) |*p| p.* = .empty;
    try preds[0].append(arena, entry_pred);

    // Successors by edge: a block is listed, here and in `preds`, once for
    // every edge that leads to it, which is what an LLVM phi needs.
    const succ_of = try arena.alloc([]const usize, blocks_n);
    for (starts.items, 0..) |_, bi| {
        const end = if (bi + 1 < starts.items.len) starts.items[bi + 1] else insts.len;
        const last = insts[end - 1];
        var edges: std.ArrayList(usize) = .empty;
        switch (last.op) {
            .ret, .iret => {},
            .goto => |target| try edges.append(arena, try blockStarting(insts, starts.items, target)),
            .branch => |b| {
                if (bi + 1 >= blocks_n) return error.BadIr;
                try edges.append(arena, try blockStarting(insts, starts.items, b.target));
                try edges.append(arena, bi + 1);
            },
            .@"switch" => |s| {
                try edges.append(arena, try blockStarting(insts, starts.items, s.default));
                for (s.targets) |target| {
                    if (target != s.default) try edges.append(arena, try blockStarting(insts, starts.items, target));
                }
            },
            else => {
                if (bi + 1 >= blocks_n) return error.BadIr;
                try edges.append(arena, bi + 1);
            },
        }
        succ_of[bi] = edges.items;
        for (edges.items) |s| try preds[s].append(arena, bi);
    }

    var vals: std.ArrayList(Val) = .empty;
    var phis = try arena.alloc(std.ArrayList(Phi), blocks_n);
    var effects = try arena.alloc(std.ArrayList(Effect), blocks_n);
    for (phis) |*p| p.* = .empty;
    for (effects) |*e| e.* = .empty;
    var terms = try arena.alloc(Term, blocks_n);

    // Local and stack values at the end of each block, for phi operands.
    var end_locals = try arena.alloc([]?Value, blocks_n);
    var end_stack = try arena.alloc([]?Value, blocks_n);

    var local_phi = try arena.alloc([]?Value, blocks_n);
    var stack_phi = try arena.alloc([]?Value, blocks_n);

    for (starts.items, 0..) |start, bi| {
        const entry = insts[start];
        local_phi[bi] = try arena.alloc(?Value, nlocals);
        @memset(local_phi[bi], null);
        stack_phi[bi] = try arena.alloc(?Value, entry.stack.len);
        for (entry.locals, 0..) |ty, slot| {
            if (ty != .int) continue;
            const dst = try addVal(&vals, arena, .inst);
            const incoming = try arena.alloc(?Value, preds[bi].items.len);
            @memset(incoming, null);
            try phis[bi].append(arena, .{ .dst = dst, .incoming = incoming });
            local_phi[bi][slot] = dst;
        }
        for (entry.stack, 0..) |ty, slot| {
            if (ty != .int) {
                stack_phi[bi][slot] = null;
                continue;
            }
            const dst = try addVal(&vals, arena, .inst);
            const incoming = try arena.alloc(?Value, preds[bi].items.len);
            @memset(incoming, null);
            try phis[bi].append(arena, .{ .dst = dst, .incoming = incoming });
            stack_phi[bi][slot] = dst;
        }
    }

    var locals = try arena.alloc(?Value, nlocals);
    var stack: std.ArrayList(?Value) = .empty;

    for (starts.items, 0..) |start, bi| {
        const end = if (bi + 1 < starts.items.len) starts.items[bi + 1] else insts.len;
        @memset(locals, null);
        stack.clearRetainingCapacity();
        for (local_phi[bi], 0..) |phi, slot| locals[slot] = phi;
        for (stack_phi[bi]) |phi| try stack.append(arena, phi);

        var stopped = false;
        for (insts[start..end]) |in| {
            switch (in.op) {
                .nop => {},
                .iconst => |v| try push(&stack, arena, try addVal(&vals, arena, .{ .iconst = v })),
                .iload => |slot| {
                    const v = locals[slot] orelse return error.BadIr;
                    try push(&stack, arena, v);
                },
                .istore => |slot| locals[slot] = try pop(&stack),
                .iinc => |inc| {
                    const cur = locals[inc.local] orelse return error.BadIr;
                    const k = try addVal(&vals, arena, .{ .iconst = inc.by });
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .bin = .{ .dst = dst, .op = .add, .lhs = cur, .rhs = k } });
                    locals[inc.local] = dst;
                },
                .bin => |op| {
                    const rhs = try pop(&stack);
                    const lhs = try pop(&stack);
                    const dst = try addVal(&vals, arena, .inst);
                    if (op == .shl or op == .shr or op == .ushr) {
                        const mask_k = try addVal(&vals, arena, .{ .iconst = 31 });
                        const masked = try addVal(&vals, arena, .inst);
                        try effects[bi].append(arena, .{ .bin = .{ .dst = masked, .op = .@"and", .lhs = rhs, .rhs = mask_k } });
                        try effects[bi].append(arena, .{ .bin = .{ .dst = dst, .op = op, .lhs = lhs, .rhs = masked } });
                    } else {
                        try effects[bi].append(arena, .{ .bin = .{ .dst = dst, .op = op, .lhs = lhs, .rhs = rhs } });
                    }
                    try push(&stack, arena, dst);
                },
                .ineg => {
                    const arg = try pop(&stack);
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .ineg = .{ .dst = dst, .arg = arg } });
                    try push(&stack, arena, dst);
                },
                .shuffle => |op| {
                    const shape = op.shape();
                    if (stack.items.len < shape.take) return error.BadIr;
                    var taken: [bytecode.Shuffle.max_take]?Value = undefined;
                    const rest = stack.items.len - shape.take;
                    @memcpy(taken[0..shape.take], stack.items[rest..]);
                    stack.shrinkRetainingCapacity(rest);
                    for (shape.put) |i| try push(&stack, arena, taken[i]);
                },
                .narrow => |to| try push(&stack, arena, try narrow(&vals, &effects[bi], arena, try pop(&stack), to)),
                .push_out => try push(&stack, arena, null),
                .println => {
                    const v = try pop(&stack);
                    _ = try popMarker(&stack);
                    try effects[bi].append(arena, .{ .println = v });
                },
                .call => |c| {
                    const args = try arena.alloc(Value, c.args);
                    var n: usize = c.args;
                    while (n > 0) {
                        n -= 1;
                        args[n] = try pop(&stack);
                    }
                    const func = try funcIndex(methods, c);
                    if (c.returns_int) {
                        const dst = try addVal(&vals, arena, .inst);
                        try effects[bi].append(arena, .{ .call = .{ .dst = dst, .func = func, .args = args } });
                        try push(&stack, arena, dst);
                    } else {
                        try effects[bi].append(arena, .{ .call = .{ .dst = null, .func = func, .args = args } });
                    }
                },
                .branch => |b| {
                    const rhs: ?Value = if (b.cond.pops() == 2) try pop(&stack) else null;
                    const lhs = try pop(&stack);
                    terms[bi] = .{ .branch = .{
                        .cond = b.cond,
                        .lhs = lhs,
                        .rhs = rhs,
                        .then_block = succ_of[bi][0],
                        .else_block = succ_of[bi][1],
                    } };
                    stopped = true;
                },
                .goto => {
                    terms[bi] = .{ .jump = succ_of[bi][0] };
                    stopped = true;
                },
                .@"switch" => |s| {
                    var keys: std.ArrayList(i32) = .empty;
                    for (s.keys, s.targets) |key, target| if (target != s.default) try keys.append(arena, key);
                    terms[bi] = .{ .@"switch" = .{
                        .value = try pop(&stack),
                        .default = succ_of[bi][0],
                        .keys = keys.items,
                        .blocks = succ_of[bi][1..],
                    } };
                    stopped = true;
                },
                .ret => {
                    terms[bi] = .ret;
                    stopped = true;
                },
                .iret => {
                    var result = try pop(&stack);
                    if (bytecode.Narrow.ofResult(method.descriptor)) |to| {
                        result = try narrow(&vals, &effects[bi], arena, result, to);
                    }
                    terms[bi] = .{ .iret = result };
                    stopped = true;
                },
            }
        }
        if (!stopped) terms[bi] = .{ .jump = bi + 1 };

        end_locals[bi] = try arena.dupe(?Value, locals);
        end_stack[bi] = try arena.dupe(?Value, stack.items);
    }

    // Parameters are ints in consecutive locals. `main` has none: its array
    // is not a value here, and no supported instruction can read it.
    const params: u16 = if (isMain(method)) 0 else bytecode.countArgs(method.descriptor);
    const entry_locals = try arena.alloc(?Value, nlocals);
    @memset(entry_locals, null);
    for (0..params) |i| entry_locals[i] = try addVal(&vals, arena, .{ .param = @intCast(i) });

    // Phi operands are the predecessor's values at the matching local or stack slot.
    for (starts.items, 0..) |start, bi| {
        const entry = insts[start];
        for (preds[bi].items, 0..) |pred, pi| {
            var phi_i: usize = 0;
            for (entry.locals, 0..) |ty, slot| {
                if (ty != .int) continue;
                const from = if (pred == entry_pred) entry_locals else end_locals[pred];
                const v = from[slot] orelse return error.BadIr;
                phis[bi].items[phi_i].incoming[pi] = v;
                phi_i += 1;
            }
            for (entry.stack, 0..) |ty, slot| {
                if (ty != .int) continue;
                if (pred == entry_pred or slot >= end_stack[pred].len) return error.BadIr;
                const v = end_stack[pred][slot] orelse return error.BadIr;
                phis[bi].items[phi_i].incoming[pi] = v;
                phi_i += 1;
            }
        }
        for (phis[bi].items) |phi| for (phi.incoming) |in| if (in == null) return error.BadIr;
    }

    const out_blocks = try arena.alloc(Block, blocks_n);
    for (out_blocks, 0..) |*b, bi| {
        b.* = .{
            .at = insts[starts.items[bi]].at,
            .preds = preds[bi].items,
            .phis = phis[bi].items,
            .effects = effects[bi].items,
            .term = terms[bi],
        };
    }
    const returns_int = !isMain(method) and bytecode.returnsInt(method.descriptor);
    return .{
        .class_name = method.class_name,
        .method_name = method.method_name,
        .descriptor = method.descriptor,
        .params = params,
        .returns_int = returns_int,
        .vals = vals.items,
        .blocks = out_blocks,
    };
}

fn addVal(vals: *std.ArrayList(Val), arena: Allocator, v: Val) LowerError!Value {
    const id: Value = @intCast(vals.items.len);
    try vals.append(arena, v);
    return id;
}

fn push(stack: *std.ArrayList(?Value), arena: Allocator, v: ?Value) LowerError!void {
    try stack.append(arena, v);
}

fn pop(stack: *std.ArrayList(?Value)) LowerError!Value {
    const v = stack.pop() orelse return error.BadIr;
    return v orelse error.BadIr;
}

fn popMarker(stack: *std.ArrayList(?Value)) LowerError!void {
    const v = stack.pop() orelse return error.BadIr;
    if (v != null) return error.BadIr;
}

fn blockStarting(insts: []const bytecode.Inst, starts: []const usize, at: u16) LowerError!usize {
    // Both lists are in bytecode order.
    var low: usize = 0;
    var high: usize = starts.len;
    while (low < high) {
        const mid = low + (high - low) / 2;
        if (insts[starts[mid]].at < at) low = mid + 1 else high = mid;
    }
    return if (low < starts.len and insts[starts[low]].at == at) low else error.BadIr;
}

fn funcIndex(methods: []const program.VerifiedMethod, call: bytecode.Call) LowerError!usize {
    for (methods, 0..) |m, i| {
        if (std.mem.eql(u8, m.class_name, call.class_name) and
            std.mem.eql(u8, m.method_name, call.method_name) and
            std.mem.eql(u8, m.descriptor, call.descriptor)) return i;
    }
    return error.BadIr;
}

/// `byte` and `short` keep the sign of their top bit; `char` and `boolean`
/// are zero-extended.
fn narrow(vals: *std.ArrayList(Val), effects: *std.ArrayList(Effect), arena: Allocator, arg: Value, to: bytecode.Narrow) LowerError!Value {
    const steps: []const struct { bytecode.Bin, i32 } = switch (to) {
        .byte => &.{ .{ .shl, 24 }, .{ .shr, 24 } },
        .short => &.{ .{ .shl, 16 }, .{ .shr, 16 } },
        .char => &.{.{ .@"and", 0xffff }},
        .boolean => &.{.{ .@"and", 1 }},
    };
    var v = arg;
    for (steps) |step| {
        const k = try addVal(vals, arena, .{ .iconst = step[1] });
        const dst = try addVal(vals, arena, .inst);
        try effects.append(arena, .{ .bin = .{ .dst = dst, .op = step[0], .lhs = v, .rhs = k } });
        v = dst;
    }
    return v;
}

const t = std.testing;

test "java shift is masked before it reaches LLVM" {
    const int2 = [_]bytecode.Ty{ .int, .int };
    const insts = [_]bytecode.Inst{
        .{ .at = 0, .op = .{ .iload = 0 }, .locals = &int2, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .iload = 1 }, .locals = &int2, .stack = &.{.int}, .leader = false },
        .{ .at = 2, .op = .{ .bin = .shl }, .locals = &int2, .stack = &.{ .int, .int }, .leader = false },
        .{ .at = 3, .op = .iret, .locals = &int2, .stack = &.{.int}, .leader = false },
    };
    const methods = [_]program.VerifiedMethod{.{
        .entry_name = "T.class",
        .class_name = "T",
        .method_name = "shl",
        .descriptor = "(II)I",
        .insts = &insts,
    }};
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    // No main: lowerFunc is reached through lower, which requires main.
    // Build the function directly.
    const f = try lowerFunc(arena.allocator(), methods[0], &methods);
    const ir = Ir{ .funcs = &.{f}, .main_func = 0 };
    var w: std.Io.Writer.Allocating = .init(t.allocator);
    defer w.deinit();
    try @import("llvm_emit.zig").emit(&ir, &w.writer);
    const text = w.written();
    try t.expect(std.mem.indexOf(u8, text, "and i32") != null);
    try t.expect(std.mem.indexOf(u8, text, ", 31") != null);
    try t.expect(std.mem.indexOf(u8, text, "shl i32") != null);
    try t.expect(std.mem.indexOf(u8, text, "nsw") == null);
    try t.expect(std.mem.indexOf(u8, text, "nuw") == null);
}
