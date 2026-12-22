//! Stack bytecode to a small SSA IR.
//!
//! Integer wraparound is the wrapping operator. A Java shift becomes an `and`
//! with 31 (63 for a long) and then the shift, so the IR does not hand LLVM
//! an unbounded shift count. Division and remainder stay one `bin` effect;
//! llvm_emit adds the zero-divisor and `MIN_VALUE / -1` checks around
//! them. `System.out.println` is one effect; the
//! `PrintStream` reference is not a value. Locals and the stack are tracked
//! by JVM slot; the second slot of a long or a double holds no value. A method's
//! parameters enter through a block of their own, because bytecode may branch
//! back to offset 0 and an LLVM entry block must not have predecessors.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const classfile = @import("classfile.zig");
const program = @import("program.zig");
const Prim = bytecode.Prim;

pub const LowerError = error{ BadIr, OutOfMemory };

pub const Value = u32;

/// Stands for the method entry in `Block.preds` of block 0.
pub const entry_pred = std.math.maxInt(usize);

pub const Val = union(enum) {
    /// Index into `Func.params`.
    param: u16,
    iconst: i32,
    lconst: i64,
    /// The bits of the double.
    dconst: u64,
    /// The bits of the float.
    fconst: u32,
    /// Defined by a phi or a body instruction. Printed as `%vN`.
    inst,
};

pub const Phi = struct {
    dst: Value,
    ty: Prim,
    /// Parallel to `Block.preds`. Filled when that predecessor is lowered.
    incoming: []?Value,
};

pub const Effect = union(enum) {
    /// Both operands have the type `ty`, also in a shift.
    bin: struct { dst: Value, op: bytecode.Bin, ty: Prim, lhs: Value, rhs: Value },
    neg: struct { dst: Value, ty: Prim, arg: Value },
    /// A JVM conversion.
    conv: struct { dst: Value, op: bytecode.Conv, arg: Value },
    /// A masked shift count, an int, as a long.
    zext: struct { dst: Value, arg: Value },
    /// -1, 0 or 1 as `lhs` is less than, equal to or greater than `rhs`.
    cmp: struct { dst: Value, op: bytecode.Cmp, lhs: Value, rhs: Value },
    call: struct { dst: ?Value, func: usize, args: []Value },
    /// Runs `Ir.inits` with this index, unless it has started before.
    init: usize,
    /// `field` is an index into `Ir.fields`.
    get_static: struct { dst: Value, ty: Prim, field: usize },
    put_static: struct { ty: Prim, field: usize, arg: Value },
    println: struct { ty: Prim, arg: Value },
};

pub const Term = union(enum) {
    ret,
    /// Of the type `Func.result`.
    ret_value: Value,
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
    params: []const Prim,
    result: ?Prim,
    vals: []Val,
    blocks: []Block,
};

pub const Ir = struct {
    funcs: []const Func,
    /// Index of `main(String[])`, called from the process entry.
    main_func: usize,
    /// `clinit` in `inits` is an index into `funcs`.
    fields: []const program.StaticField = &.{},
    inits: []const program.ClassInit = &.{},
    /// Runs before `main_func`.
    main_init: ?usize = null,
};

pub fn lower(arena: Allocator, loaded: *const program.Program) LowerError!Ir {
    const methods = loaded.methods;
    const funcs = try arena.alloc(Func, methods.len);
    var main_func: ?usize = null;
    for (methods, 0..) |m, i| {
        if (isMain(m)) main_func = i;
        funcs[i] = try lowerFunc(arena, m, methods);
    }
    return .{
        .funcs = funcs,
        .main_func = main_func orelse return error.BadIr,
        .fields = loaded.fields,
        .inits = loaded.inits,
        .main_init = loaded.main_init,
    };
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
            .ret, .ret_value => {},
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
        @memset(stack_phi[bi], null);
        for ([_][]const bytecode.Ty{ entry.locals, entry.stack }, [_][]?Value{ local_phi[bi], stack_phi[bi] }) |types, slots| {
            for (types, slots) |ty, *slot| {
                const prim = valueTy(ty) orelse continue;
                const dst = try addVal(&vals, arena, .inst);
                const incoming = try arena.alloc(?Value, preds[bi].items.len);
                @memset(incoming, null);
                try phis[bi].append(arena, .{ .dst = dst, .ty = prim, .incoming = incoming });
                slot.* = dst;
            }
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
                .lconst => |v| try pushPrim(&stack, arena, .long, try addVal(&vals, arena, .{ .lconst = v })),
                .dconst => |bits| try pushPrim(&stack, arena, .double, try addVal(&vals, arena, .{ .dconst = bits })),
                .fconst => |bits| try push(&stack, arena, try addVal(&vals, arena, .{ .fconst = bits })),
                .load => |local| try pushPrim(&stack, arena, local.ty, locals[local.slot] orelse return error.BadIr),
                .store => |local| {
                    locals[local.slot] = try popPrim(&stack, local.ty);
                    if (local.ty.slots() == 2) locals[local.slot + 1] = null;
                },
                .iinc => |inc| {
                    const cur = locals[inc.local] orelse return error.BadIr;
                    const k = try addVal(&vals, arena, .{ .iconst = inc.by });
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .bin = .{ .dst = dst, .op = .add, .ty = .int, .lhs = cur, .rhs = k } });
                    locals[inc.local] = dst;
                },
                .bin => |bin| {
                    var rhs = if (bin.op.isShift()) try pop(&stack) else try popPrim(&stack, bin.ty);
                    const lhs = try popPrim(&stack, bin.ty);
                    if (bin.op.isShift()) {
                        const mask = try addVal(&vals, arena, .{ .iconst = if (bin.ty == .int) 31 else 63 });
                        const masked = try addVal(&vals, arena, .inst);
                        try effects[bi].append(arena, .{ .bin = .{ .dst = masked, .op = .@"and", .ty = .int, .lhs = rhs, .rhs = mask } });
                        rhs = masked;
                        if (bin.ty == .long) {
                            rhs = try addVal(&vals, arena, .inst);
                            try effects[bi].append(arena, .{ .zext = .{ .dst = rhs, .arg = masked } });
                        }
                    }
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .bin = .{ .dst = dst, .op = bin.op, .ty = bin.ty, .lhs = lhs, .rhs = rhs } });
                    try pushPrim(&stack, arena, bin.ty, dst);
                },
                .neg => |ty| {
                    const arg = try popPrim(&stack, ty);
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .neg = .{ .dst = dst, .ty = ty, .arg = arg } });
                    try pushPrim(&stack, arena, ty, dst);
                },
                .conv => |op| {
                    const arg = try popPrim(&stack, op.from());
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .conv = .{ .dst = dst, .op = op, .arg = arg } });
                    try pushPrim(&stack, arena, op.to(), dst);
                },
                .cmp => |op| {
                    const rhs = try popPrim(&stack, op.operand());
                    const lhs = try popPrim(&stack, op.operand());
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .cmp = .{ .dst = dst, .op = op, .lhs = lhs, .rhs = rhs } });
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
                .get_static => |field| {
                    if (field.init) |init| try effects[bi].append(arena, .{ .init = init });
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .get_static = .{ .dst = dst, .ty = field.prim(), .field = field.index } });
                    try pushPrim(&stack, arena, field.prim(), dst);
                },
                .put_static => |field| {
                    var arg = try popPrim(&stack, field.prim());
                    if (bytecode.Narrow.ofResult(field.descriptor)) |to| arg = try narrow(&vals, &effects[bi], arena, arg, to);
                    if (field.init) |init| try effects[bi].append(arena, .{ .init = init });
                    try effects[bi].append(arena, .{ .put_static = .{ .ty = field.prim(), .field = field.index, .arg = arg } });
                },
                .println => |ty| {
                    const v = try popPrim(&stack, ty);
                    try popMarker(&stack);
                    try effects[bi].append(arena, .{ .println = .{ .ty = ty, .arg = v } });
                },
                .call => |c| {
                    const types = try bytecode.params(arena, c.descriptor);
                    const args = try arena.alloc(Value, types.len);
                    var n = types.len;
                    while (n > 0) {
                        n -= 1;
                        args[n] = try popPrim(&stack, types[n]);
                    }
                    if (c.init) |init| try effects[bi].append(arena, .{ .init = init });
                    const result = bytecode.resultOf(c.descriptor);
                    const dst: ?Value = if (result != null) try addVal(&vals, arena, .inst) else null;
                    try effects[bi].append(arena, .{ .call = .{ .dst = dst, .func = try funcIndex(methods, c), .args = args } });
                    if (result) |ty| try pushPrim(&stack, arena, ty, dst.?);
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
                .ret_value => |ty| {
                    var result = try popPrim(&stack, ty);
                    if (bytecode.Narrow.ofResult(method.descriptor)) |to| {
                        result = try narrow(&vals, &effects[bi], arena, result, to);
                    }
                    terms[bi] = .{ .ret_value = result };
                    stopped = true;
                },
            }
        }
        if (!stopped) terms[bi] = .{ .jump = bi + 1 };

        end_locals[bi] = try arena.dupe(?Value, locals);
        end_stack[bi] = try arena.dupe(?Value, stack.items);
    }

    // Parameters are in consecutive locals. `main` has none: its array
    // is not a value here, and no supported instruction can read it.
    const params: []const Prim = if (isMain(method)) &.{} else try bytecode.params(arena, method.descriptor);
    const entry_locals = try arena.alloc(?Value, nlocals);
    @memset(entry_locals, null);
    var param_slot: usize = 0;
    for (params, 0..) |ty, i| {
        entry_locals[param_slot] = try addVal(&vals, arena, .{ .param = @intCast(i) });
        param_slot += ty.slots();
    }

    // Phi operands are the predecessor's values at the matching local or stack slot.
    for (starts.items, 0..) |start, bi| {
        const entry = insts[start];
        for (preds[bi].items, 0..) |pred, pi| {
            var phi_i: usize = 0;
            for (entry.locals, 0..) |ty, slot| {
                if (valueTy(ty) == null) continue;
                const from = if (pred == entry_pred) entry_locals else end_locals[pred];
                const v = from[slot] orelse return error.BadIr;
                phis[bi].items[phi_i].incoming[pi] = v;
                phi_i += 1;
            }
            for (entry.stack, 0..) |ty, slot| {
                if (valueTy(ty) == null) continue;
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
    return .{
        .class_name = method.class_name,
        .method_name = method.method_name,
        .descriptor = method.descriptor,
        .params = params,
        .result = bytecode.resultOf(method.descriptor),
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

/// The type of the value that starts in a slot of this type, if one does.
fn valueTy(ty: bytecode.Ty) ?Prim {
    return switch (ty) {
        .int => .int,
        .long => .long,
        .double => .double,
        .float => .float,
        .top, .long2, .double2, .object, .unsupported => null,
    };
}

fn pushPrim(stack: *std.ArrayList(?Value), arena: Allocator, ty: Prim, v: Value) LowerError!void {
    try push(stack, arena, v);
    if (ty.slots() == 2) try push(stack, arena, null);
}

fn popPrim(stack: *std.ArrayList(?Value), ty: Prim) LowerError!Value {
    if (ty.slots() == 2) try popMarker(stack);
    return pop(stack);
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
        try effects.append(arena, .{ .bin = .{ .dst = dst, .op = step[0], .ty = .int, .lhs = v, .rhs = k } });
        v = dst;
    }
    return v;
}

const t = std.testing;

test "java shift is masked before it reaches LLVM" {
    const int2 = [_]bytecode.Ty{ .int, .int };
    const insts = [_]bytecode.Inst{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .int } }, .locals = &int2, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .load = .{ .slot = 1, .ty = .int } }, .locals = &int2, .stack = &.{.int}, .leader = false },
        .{ .at = 2, .op = .{ .bin = .{ .op = .shl, .ty = .int } }, .locals = &int2, .stack = &.{ .int, .int }, .leader = false },
        .{ .at = 3, .op = .{ .ret_value = .int }, .locals = &int2, .stack = &.{.int}, .leader = false },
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

test "double arithmetic and conversions use the LLVM operations with Java results" {
    const double1 = [_]bytecode.Ty{ .double, .double2 };
    const load: bytecode.InstOp = .{ .load = .{ .slot = 0, .ty = .double } };
    for ([_]struct { []const bytecode.InstOp, []const u8 }{
        // Not `0 - x`, which gives 0.0 for 0.0.
        .{ &.{ load, .{ .neg = .double } }, "= fneg double %v" },
        .{ &.{ load, load, .{ .bin = .{ .op = .add, .ty = .double } } }, "= fadd double %v" },
        .{ &.{ load, load, .{ .bin = .{ .op = .sub, .ty = .double } } }, "= fsub double %v" },
        .{ &.{ load, load, .{ .bin = .{ .op = .mul, .ty = .double } } }, "= fmul double %v" },
        .{ &.{ load, load, .{ .bin = .{ .op = .rem, .ty = .double } } }, "= frem double %v" },
        // Plain `fptosi` has no defined result for NaN or out of range.
        .{ &.{ load, .{ .conv = .d2i }, .{ .conv = .i2d } }, "= call i32 @llvm.fptosi.sat.i32.f64(double %v" },
        .{ &.{ load, .{ .conv = .d2l }, .{ .conv = .l2d } }, "= call i64 @llvm.fptosi.sat.i64.f64(double %v" },
        .{ &.{ load, .{ .conv = .d2l }, .{ .conv = .l2d } }, "= sitofp i64 %v" },
    }) |case| {
        var insts: std.ArrayList(bytecode.Inst) = .empty;
        defer insts.deinit(t.allocator);
        for (case[0], 0..) |op, i| try insts.append(t.allocator, .{ .at = @intCast(i), .op = op, .leader = i == 0, .locals = if (i == 0) &double1 else &.{} });
        try insts.append(t.allocator, .{ .at = @intCast(case[0].len), .op = .{ .ret_value = .double }, .leader = false });
        const methods = [_]program.VerifiedMethod{.{
            .entry_name = "T.class",
            .class_name = "T",
            .method_name = "m",
            .descriptor = "(D)D",
            .insts = insts.items,
        }};
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        const f = try lowerFunc(arena.allocator(), methods[0], &methods);
        const ir = Ir{ .funcs = &.{f}, .main_func = 0 };
        var w: std.Io.Writer.Allocating = .init(t.allocator);
        defer w.deinit();
        try @import("llvm_emit.zig").emit(&ir, &w.writer);
        try t.expect(std.mem.indexOf(u8, w.written(), case[1]) != null);
    }
}

test "float operations stay in single precision with Java results" {
    const float1 = [_]bytecode.Ty{.float};
    const load: bytecode.InstOp = .{ .load = .{ .slot = 0, .ty = .float } };
    // 1.0f, and a NaN that the double spelling of a float constant cannot hold.
    const one: bytecode.InstOp = .{ .fconst = 0x3f800000 };
    const nan: bytecode.InstOp = .{ .fconst = 0x7fa00001 };
    for ([_]struct { []const bytecode.InstOp, []const u8 }{
        .{ &.{ load, .{ .neg = .float } }, "= fneg float %v" },
        .{ &.{ load, one, .{ .bin = .{ .op = .add, .ty = .float } } }, ", bitcast (i32 1065353216 to float)\n" },
        .{ &.{ load, nan, .{ .bin = .{ .op = .sub, .ty = .float } } }, ", bitcast (i32 2141192193 to float)\n" },
        .{ &.{ load, load, .{ .bin = .{ .op = .mul, .ty = .float } } }, "= fmul float %v" },
        .{ &.{ load, load, .{ .bin = .{ .op = .div, .ty = .float } } }, "= fdiv float %v" },
        .{ &.{ load, load, .{ .bin = .{ .op = .rem, .ty = .float } } }, "= frem float %v" },
        .{ &.{ load, .{ .conv = .f2i }, .{ .conv = .i2f } }, "= call i32 @llvm.fptosi.sat.i32.f32(float %v" },
        .{ &.{ load, .{ .conv = .f2i }, .{ .conv = .i2f } }, "= sitofp i32 %v" },
        .{ &.{ load, .{ .conv = .f2l }, .{ .conv = .l2f } }, "= call i64 @llvm.fptosi.sat.i64.f32(float %v" },
        // One rounding, not through a double.
        .{ &.{ load, .{ .conv = .f2l }, .{ .conv = .l2f } }, " to float\n" },
        .{ &.{ load, .{ .conv = .f2d }, .{ .conv = .d2f } }, "= fpext float %v" },
        .{ &.{ load, .{ .conv = .f2d }, .{ .conv = .d2f } }, "= fptrunc double %v" },
        // An unordered pair makes the second comparison true: 0 - 1.
        .{ &.{ load, load, .{ .cmp = .fcmpl }, .{ .conv = .i2f } }, "= fcmp ult float %v" },
        .{ &.{ load, load, .{ .cmp = .fcmpl }, .{ .conv = .i2f } }, "= fcmp ogt float %v" },
        // Here the first one: 1 - 0.
        .{ &.{ load, load, .{ .cmp = .fcmpg }, .{ .conv = .i2f } }, "= fcmp ugt float %v" },
        .{ &.{ load, load, .{ .cmp = .fcmpg }, .{ .conv = .i2f } }, "= fcmp olt float %v" },
    }) |case| {
        var insts: std.ArrayList(bytecode.Inst) = .empty;
        defer insts.deinit(t.allocator);
        for (case[0], 0..) |op, i| try insts.append(t.allocator, .{ .at = @intCast(i), .op = op, .leader = i == 0, .locals = if (i == 0) &float1 else &.{} });
        try insts.append(t.allocator, .{ .at = @intCast(case[0].len), .op = .{ .ret_value = .float }, .leader = false });
        const methods = [_]program.VerifiedMethod{.{
            .entry_name = "T.class",
            .class_name = "T",
            .method_name = "m",
            .descriptor = "(F)F",
            .insts = insts.items,
        }};
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        const f = try lowerFunc(arena.allocator(), methods[0], &methods);
        const ir = Ir{ .funcs = &.{f}, .main_func = 0 };
        var w: std.Io.Writer.Allocating = .init(t.allocator);
        defer w.deinit();
        try @import("llvm_emit.zig").emit(&ir, &w.writer);
        try t.expect(std.mem.indexOf(u8, w.written(), case[1]) != null);
        try t.expect(std.mem.indexOf(u8, w.written(), "define float @zjar_f0(float %a0)") != null);
    }
}

test "double division and comparisons keep the Java results" {
    const double2 = [_]bytecode.Ty{ .double, .double2, .double, .double2 };
    for ([_]struct { bytecode.Cmp, []const u8, []const u8 }{
        // An unordered pair makes the second comparison true: 0 - 1.
        .{ .dcmpl, "fcmp ogt double ", "fcmp ult double " },
        // Here the first one: 1 - 0.
        .{ .dcmpg, "fcmp ugt double ", "fcmp olt double " },
    }) |case| {
        // a / b compared with -0.0
        const insts = [_]bytecode.Inst{
            .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .double } }, .locals = &double2, .stack = &.{}, .leader = true },
            .{ .at = 1, .op = .{ .load = .{ .slot = 2, .ty = .double } }, .leader = false },
            .{ .at = 2, .op = .{ .bin = .{ .op = .div, .ty = .double } }, .leader = false },
            .{ .at = 3, .op = .{ .dconst = @bitCast(@as(f64, -0.0)) }, .leader = false },
            .{ .at = 6, .op = .{ .cmp = case[0] }, .leader = false },
            .{ .at = 7, .op = .{ .ret_value = .int }, .leader = false },
        };
        const methods = [_]program.VerifiedMethod{.{
            .entry_name = "T.class",
            .class_name = "T",
            .method_name = "div",
            .descriptor = "(DD)I",
            .insts = &insts,
        }};
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        const f = try lowerFunc(arena.allocator(), methods[0], &methods);
        const ir = Ir{ .funcs = &.{f}, .main_func = 0 };
        var w: std.Io.Writer.Allocating = .init(t.allocator);
        defer w.deinit();
        try @import("llvm_emit.zig").emit(&ir, &w.writer);
        const text = w.written();
        // The type right after the operation: no fast-math flag in between.
        for ([_][]const u8{ "= fdiv double %v", case[1], case[2], ", 0x8000000000000000\n" }) |part| {
            try t.expect(std.mem.indexOf(u8, text, part) != null);
        }
    }
}
fn emitOne(arena: Allocator, m: program.VerifiedMethod, out: *std.Io.Writer.Allocating) ![]const u8 {
    const methods = [_]program.VerifiedMethod{m};
    const f = try lowerFunc(arena, m, &methods);
    const ir = Ir{ .funcs = &.{f}, .main_func = 0 };
    try @import("llvm_emit.zig").emit(&ir, &out.writer);
    return out.written();
}

test "division never hands LLVM a zero divisor or MIN_VALUE / -1" {
    const long4 = [_]bytecode.Ty{ .long, .long2, .long, .long2 };
    const w = bytecode.Ty.long2;
    for ([_]bytecode.Bin{ .div, .rem }) |op| {
        const insts = [_]bytecode.Inst{
            .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .long } }, .locals = &long4, .stack = &.{}, .leader = true },
            .{ .at = 1, .op = .{ .load = .{ .slot = 2, .ty = .long } }, .locals = &long4, .stack = &.{ .long, w }, .leader = false },
            .{ .at = 2, .op = .{ .bin = .{ .op = op, .ty = .long } }, .locals = &long4, .stack = &.{ .long, w, .long, w }, .leader = false },
            .{ .at = 3, .op = .{ .ret_value = .long }, .locals = &long4, .stack = &.{ .long, w }, .leader = false },
        };
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        var out: std.Io.Writer.Allocating = .init(t.allocator);
        defer out.deinit();
        const text = try emitOne(arena.allocator(), .{
            .entry_name = "T.class",
            .class_name = "T",
            .method_name = "d",
            .descriptor = "(JJ)J",
            .insts = &insts,
        }, &out);
        const name = if (op == .div) "sdiv" else "srem";
        const zero = std.mem.indexOf(u8, text, "icmp eq i64 %v1, 0").?;
        const branch = std.mem.indexOf(u8, text, "label %div0").?;
        const divisor = std.mem.indexOf(u8, text, "select i1 %v2.m1, i64 1, i64 %v1").?;
        const instr = std.mem.indexOf(u8, text, name).?;
        try t.expect(zero < branch and branch < divisor and divisor < instr);
        try t.expect(std.mem.indexOf(u8, text, try std.fmt.allocPrint(arena.allocator(), "{s} i64 %v0, %v2.d", .{name})) != null);
        try t.expect(std.mem.indexOf(u8, text, "div0:\n  call void @zjar_uncaught_div_by_zero()\n  unreachable") != null);
        try t.expect(std.mem.indexOf(u8, text, "noreturn") != null);
    }
}

test "a phi after a division names the block part that branches" {
    // iload_0 iload_1 idiv istore_0 goto 7; 7: iload_0 ireturn. The block
    // that jumps to the join also holds the division.
    const int2 = [_]bytecode.Ty{ .int, .int };
    const insts = [_]bytecode.Inst{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .int } }, .locals = &int2, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .load = .{ .slot = 1, .ty = .int } }, .locals = &int2, .stack = &.{.int}, .leader = false },
        .{ .at = 2, .op = .{ .bin = .{ .op = .div, .ty = .int } }, .locals = &int2, .stack = &.{ .int, .int }, .leader = false },
        .{ .at = 3, .op = .{ .store = .{ .slot = 0, .ty = .int } }, .locals = &int2, .stack = &.{.int}, .leader = false },
        .{ .at = 4, .op = .{ .goto = 7 }, .locals = &int2, .stack = &.{}, .leader = false },
        .{ .at = 7, .op = .{ .load = .{ .slot = 0, .ty = .int } }, .locals = &int2, .stack = &.{}, .leader = true },
        .{ .at = 8, .op = .{ .ret_value = .int }, .locals = &int2, .stack = &.{.int}, .leader = false },
    };
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var out: std.Io.Writer.Allocating = .init(t.allocator);
    defer out.deinit();
    const text = try emitOne(arena.allocator(), .{
        .entry_name = "T.class",
        .class_name = "T",
        .method_name = "d",
        .descriptor = "(II)I",
        .insts = &insts,
    }, &out);
    const join = std.mem.indexOf(u8, text, "b7:\n").?;
    const phi_line = text[join..][0 .. std.mem.indexOfScalar(u8, text[join + 4 ..], '\n').? + 4];
    try t.expect(std.mem.indexOf(u8, phi_line, ".ok ]") != null);
    try t.expect(std.mem.indexOf(u8, phi_line, "%b0 ]") == null);
}
