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
//!
//! References are counted here. Every local and every stack slot with a
//! reference holds one count of the object, and so does the slot that a phi
//! stands for; an argument and a result hand theirs over. A load only
//! borrows: the slot it pushes has no count while the local still has one.
//! It gets its own when the local changes, when the block ends, or when the
//! reference is stored or passed on. So a loop that reads an array counts
//! nothing. Where a frame drops a reference, the edge to that block
//! releases it.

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
    null,
    /// The argument of `main` and `System.out`. Neither exists in the compiled
    /// program, and no instruction can use one as such. But a frame may call
    /// it an `Object`, which code can compare. So this is an object of its
    /// own, which is never freed.
    stand_in: enum { args, out },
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
    /// `message` is an index into `Func.messages`, when the first argument is
    /// an object that must not be null.
    call: struct { dst: ?Value, target: Target, result: ?Prim, types: []const Prim, args: []const Value, message: ?usize },
    /// Runs `Ir.inits` with this index, unless it has started before.
    init: usize,
    /// `field` is an index into `Ir.fields`.
    get_static: struct { dst: Value, ty: Prim, field: usize },
    put_static: struct { ty: Prim, field: usize, arg: Value },
    println: struct { ty: Prim, arg: Value },
    /// Adds one to the count of an object. Nothing for null.
    retain: Value,
    /// Takes one away, and frees the object after the last. Nothing for null.
    release: Value,
    /// 1 if both are the same reference, else 0. `rhs` is null for null.
    same: struct { dst: Value, lhs: Value, rhs: ?Value },
    /// The new array has a count of one. More than one size makes the arrays
    /// in it too.
    /// `type` is an index into `Ir.arrays`.
    new_array: struct { dst: Value, type: usize, sizes: []const Value },
    /// `message` is an index into `Func.messages`.
    /// A reference in `dst` has no count yet.
    array_load: struct { dst: Value, elem: bytecode.Elem, array: Value, index: Value, message: usize },
    /// The array takes over the count of a reference in `arg`, and `old` gets
    /// what it held before, with its count. With `check` the program ends if
    /// the array cannot hold the object.
    array_store: struct { elem: bytecode.Elem, check: bool = false, array: Value, index: Value, arg: Value, message: usize, old: ?Value = null },
    array_length: struct { dst: Value, array: Value, message: usize },
    /// `class` is an index into `Ir.classes`. The new object has a count of
    /// one, and its fields are 0.
    new_object: struct { dst: Value, class: usize },
    /// Ends the program unless the object passes the test, an index into
    /// `Ir.tests`, or is null.
    check_cast: struct { object: Value, index: usize },
    /// 1 if the object is not null and passes, else 0.
    instance_of: struct { dst: Value, object: Value, index: usize },
    /// As for arrays, but at `offset` bytes in an object.
    field_load: struct { dst: Value, elem: bytecode.Elem, object: Value, offset: u32, message: usize },
    field_store: struct { elem: bytecode.Elem, object: Value, offset: u32, arg: Value, message: usize, old: ?Value = null },
    /// The same for a weak field. `dst` has a count of its own, and the field
    /// takes none from `arg`. `field` is an index into `Ir.weak`.
    weak_load: struct { dst: Value, object: Value, offset: u32, message: usize, field: usize },
    weak_store: struct { object: Value, offset: u32, arg: Value, message: usize },
};

pub const Target = union(enum) {
    /// Index into `Ir.funcs`.
    func: usize,
    /// Index into `Class.table` of the first argument.
    slot: usize,
};

/// A local or a stack slot.
const Slot = struct {
    /// Null for the second slot of a long or a double, for `System.out`, and
    /// for a local that is not in use.
    v: ?Value = null,
    /// `none` for what is not an object.
    count: enum { none, borrowed, own } = .none,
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
    /// Bytecode offset of the first instruction. Also the LLVM label. A block
    /// on an edge has a number that is no offset.
    at: u32,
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
    /// Of `NullPointerException`s.
    messages: []const []const u8 = &.{},
    /// Released before the first block, whose frame drops them.
    unused_params: []const Value = &.{},
};

pub const Ir = struct {
    funcs: []const Func,
    /// Index of `main(String[])`, called from the process entry.
    main_func: usize,
    /// `clinit` in `inits` is an index into `funcs`.
    fields: []const program.StaticField = &.{},
    classes: []const program.Class = &.{},
    arrays: []const program.Array = &.{},
    tests: []const program.Test = &.{},
    /// Names of weak fields.
    weak: []const []const u8 = &.{},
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
        funcs[i] = try lowerFunc(arena, m, loaded.selectors);
    }
    return .{
        .funcs = funcs,
        .main_func = main_func orelse return error.BadIr,
        .fields = loaded.fields,
        .classes = loaded.classes,
        .arrays = loaded.arrays,
        .tests = loaded.tests,
        .weak = loaded.weak,
        .inits = loaded.inits,
        .main_init = loaded.main_init,
    };
}

fn isMain(m: program.VerifiedMethod) bool {
    return std.mem.eql(u8, m.method_name, classfile.main_name) and
        std.mem.eql(u8, m.descriptor, classfile.main_descriptor);
}

fn lowerFunc(arena: Allocator, method: program.VerifiedMethod, selectors: []const program.Selector) LowerError!Func {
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
    const succ_of = try arena.alloc([]usize, blocks_n);
    // For each edge its place in the `preds` of the successor.
    const pred_of = try arena.alloc([]usize, blocks_n);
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
        pred_of[bi] = try arena.alloc(usize, edges.items.len);
        for (edges.items, pred_of[bi]) |s, *place| {
            place.* = preds[s].items.len;
            try preds[s].append(arena, bi);
        }
    }

    var vals: std.ArrayList(Val) = .empty;
    var phis = try arena.alloc(std.ArrayList(Phi), blocks_n);
    var effects = try arena.alloc(std.ArrayList(Effect), blocks_n);
    for (phis) |*p| p.* = .empty;
    for (effects) |*e| e.* = .empty;
    var terms = try arena.alloc(Term, blocks_n);

    // Local and stack values at the end of each block, for phi operands.
    var end_locals = try arena.alloc([]Slot, blocks_n);
    var end_stack = try arena.alloc([]Slot, blocks_n);

    var local_phi = try arena.alloc([]Slot, blocks_n);
    var stack_phi = try arena.alloc([]Slot, blocks_n);
    var messages: std.ArrayList([]const u8) = .empty;
    // Blocks on edges, and the predecessors that they replace.
    var added: std.ArrayList(Block) = .empty;
    var moved: std.ArrayList(struct { block: usize, place: usize, pred: usize }) = .empty;

    for (starts.items, 0..) |start, bi| {
        const entry = insts[start];
        local_phi[bi] = try arena.alloc(Slot, nlocals);
        @memset(local_phi[bi], .{});
        stack_phi[bi] = try arena.alloc(Slot, entry.stack.len);
        @memset(stack_phi[bi], .{});
        for ([_][]const bytecode.Ty{ entry.locals, entry.stack }, [_][]Slot{ local_phi[bi], stack_phi[bi] }) |types, slots| {
            for (types, slots) |ty, *slot| {
                const prim = valueTy(ty) orelse {
                    const is_out = ty == .foreign and std.mem.eql(u8, ty.foreign, "java/io/PrintStream");
                    if (ty == .foreign) slot.v = try addVal(&vals, arena, .{ .stand_in = if (is_out) .out else .args });
                    continue;
                };
                const dst = try addVal(&vals, arena, .inst);
                const incoming = try arena.alloc(?Value, preds[bi].items.len);
                @memset(incoming, null);
                try phis[bi].append(arena, .{ .dst = dst, .ty = prim, .incoming = incoming });
                slot.* = .{ .v = dst, .count = if (prim == .ref) .own else .none };
            }
        }
    }

    const locals = try arena.alloc(Slot, nlocals);
    var stack: std.ArrayList(Slot) = .empty;

    for (starts.items, 0..) |start, bi| {
        const end = if (bi + 1 < starts.items.len) starts.items[bi + 1] else insts.len;
        @memset(locals, .{});
        const counts: Counts = .{ .arena = arena, .effects = &effects[bi], .locals = locals, .stack = &stack };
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
                .null => try push(&stack, arena, try addVal(&vals, arena, .null)),
                .load => |local| {
                    const from = locals[local.slot];
                    if (from.v == null) return error.BadIr;
                    try stack.append(arena, .{ .v = from.v, .count = if (from.count == .none) .none else .borrowed });
                    if (local.ty.slots() == 2) try stack.append(arena, .{});
                },
                .store => |local| {
                    var new: Slot = .{ .v = if (local.ty == .ref) null else try popPrim(&stack, local.ty) };
                    if (local.ty == .ref) {
                        new = try popSlot(&stack);
                        _ = try counts.own(&new);
                    }
                    try counts.overwrite(local.slot);
                    locals[local.slot] = new;
                    if (local.ty.slots() == 2) try counts.overwrite(local.slot + 1);
                },
                .new_array => |new| {
                    const sizes = try arena.alloc(Value, new.sizes);
                    var n = sizes.len;
                    while (n > 0) {
                        n -= 1;
                        sizes[n] = try pop(&stack);
                    }
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .new_array = .{ .dst = dst, .type = new.index, .sizes = sizes } });
                    try stack.append(arena, .{ .v = dst, .count = .own });
                },
                .new_object => |new| {
                    if (new.init) |init| try effects[bi].append(arena, .{ .init = init });
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .new_object = .{ .dst = dst, .class = new.index } });
                    try stack.append(arena, .{ .v = dst, .count = .own });
                },
                .get_field => |field| {
                    const elem = field.elem();
                    const object = try popSlot(&stack);
                    const dst = try addVal(&vals, arena, .inst);
                    if (field.weak) |weak| {
                        try effects[bi].append(arena, .{ .weak_load = .{ .dst = dst, .object = object.v.?, .offset = field.offset, .message = messages.items.len, .field = weak } });
                        try messages.append(arena, field.message);
                        try stack.append(arena, .{ .v = dst, .count = .own });
                        try counts.drop(object);
                        continue;
                    }
                    try effects[bi].append(arena, .{ .field_load = .{ .dst = dst, .elem = elem, .object = object.v.?, .offset = field.offset, .message = messages.items.len } });
                    try messages.append(arena, field.message);
                    try counts.pushLoaded(elem, dst);
                    try counts.drop(object);
                },
                .put_field => |field| {
                    const elem = field.elem();
                    if (field.weak != null) {
                        const held = try popSlot(&stack);
                        const object = try popSlot(&stack);
                        try effects[bi].append(arena, .{ .weak_store = .{ .object = object.v.?, .offset = field.offset, .arg = held.v orelse 0, .message = messages.items.len } });
                        try messages.append(arena, field.message);
                        try counts.drop(held);
                        try counts.drop(object);
                        continue;
                    }
                    const arg = try counts.popStored(&vals, elem);
                    const old: ?Value = if (elem == .ref) try addVal(&vals, arena, .inst) else null;
                    const object = try popSlot(&stack);
                    try effects[bi].append(arena, .{ .field_store = .{ .elem = elem, .object = object.v.?, .offset = field.offset, .arg = arg, .message = messages.items.len, .old = old } });
                    try messages.append(arena, field.message);
                    if (old) |v| try effects[bi].append(arena, .{ .release = v });
                    try counts.drop(object);
                },
                .array_load => |access| {
                    const index = try pop(&stack);
                    const array = try popSlot(&stack);
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .array_load = .{ .dst = dst, .elem = access.elem, .array = array.v.?, .index = index, .message = messages.items.len } });
                    try messages.append(arena, access.message);
                    try counts.pushLoaded(access.elem, dst);
                    try counts.drop(array);
                },
                .array_store => |access| {
                    const arg = try counts.popStored(&vals, access.elem);
                    const old: ?Value = if (access.elem == .ref) try addVal(&vals, arena, .inst) else null;
                    const index = try pop(&stack);
                    const array = try popSlot(&stack);
                    try effects[bi].append(arena, .{ .array_store = .{ .elem = access.elem, .check = access.check, .array = array.v.?, .index = index, .arg = arg, .message = messages.items.len, .old = old } });
                    try messages.append(arena, access.message);
                    if (old) |v| try effects[bi].append(arena, .{ .release = v });
                    try counts.drop(array);
                },
                .check_cast => |cast| {
                    const slot = stack.items[stack.items.len - 1];
                    if (slot.v) |v| try effects[bi].append(arena, .{ .check_cast = .{ .object = v, .index = cast.index } });
                },
                .instance_of => |cast| {
                    const object = try popSlot(&stack);
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .instance_of = .{ .dst = dst, .object = object.v.?, .index = cast.index } });
                    try counts.drop(object);
                    try push(&stack, arena, dst);
                },
                .array_length => |access| {
                    const array = try popSlot(&stack);
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .array_length = .{ .dst = dst, .array = array.v.?, .message = messages.items.len } });
                    try messages.append(arena, access.message);
                    try counts.drop(array);
                    try push(&stack, arena, dst);
                },
                .iinc => |inc| {
                    const cur = locals[inc.local].v orelse return error.BadIr;
                    const k = try addVal(&vals, arena, .{ .iconst = inc.by });
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .bin = .{ .dst = dst, .op = .add, .ty = .int, .lhs = cur, .rhs = k } });
                    locals[inc.local].v = dst;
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
                    var taken: [bytecode.Shuffle.max_take]Slot = undefined;
                    const rest = stack.items.len - shape.take;
                    @memcpy(taken[0..shape.take], stack.items[rest..]);
                    stack.shrinkRetainingCapacity(rest);
                    for (taken[0..shape.take], 0..) |slot, i| {
                        // Each copy needs its own count.
                        const copies = std.mem.count(u8, shape.put, &.{@intCast(i)});
                        if (copies == 0) try counts.drop(slot);
                        if (copies > 1 and slot.count == .own) {
                            for (1..copies) |_| try effects[bi].append(arena, .{ .retain = slot.v.? });
                        }
                    }
                    for (shape.put) |i| try stack.append(arena, taken[i]);
                },
                .narrow => |to| try push(&stack, arena, try narrow(&vals, &effects[bi], arena, try pop(&stack), to)),
                .push_out => try push(&stack, arena, try addVal(&vals, arena, .{ .stand_in = .out })),
                .get_static => |field| {
                    if (field.init) |init| try effects[bi].append(arena, .{ .init = init });
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .get_static = .{ .dst = dst, .ty = field.prim(), .field = field.index } });
                    if (field.prim() == .ref) {
                        try effects[bi].append(arena, .{ .retain = dst });
                        try stack.append(arena, .{ .v = dst, .count = .own });
                    } else try pushPrim(&stack, arena, field.prim(), dst);
                },
                .put_static => |field| {
                    if (field.prim() == .ref) {
                        var new = try popSlot(&stack);
                        const arg = try counts.own(&new);
                        if (field.init) |init| try effects[bi].append(arena, .{ .init = init });
                        const old = try addVal(&vals, arena, .inst);
                        try effects[bi].append(arena, .{ .get_static = .{ .dst = old, .ty = .ref, .field = field.index } });
                        try effects[bi].append(arena, .{ .put_static = .{ .ty = .ref, .field = field.index, .arg = arg } });
                        try effects[bi].append(arena, .{ .release = old });
                        continue;
                    }
                    var arg = try popPrim(&stack, field.prim());
                    if (bytecode.Narrow.ofResult(field.descriptor)) |to| arg = try narrow(&vals, &effects[bi], arena, arg, to);
                    if (field.init) |init| try effects[bi].append(arena, .{ .init = init });
                    try effects[bi].append(arena, .{ .put_static = .{ .ty = field.prim(), .field = field.index, .arg = arg } });
                },
                .println => |ty| {
                    const v = try popPrim(&stack, ty);
                    _ = try pop(&stack);
                    try effects[bi].append(arena, .{ .println = .{ .ty = ty, .arg = v } });
                },
                .call => |c| {
                    const types = try paramsOf(arena, c.receiver(), c.descriptor);
                    const args = try arena.alloc(Value, types.len);
                    var n = types.len;
                    while (n > 0) {
                        n -= 1;
                        if (types[n] == .ref) {
                            var arg = try popSlot(&stack);
                            args[n] = try counts.own(&arg);
                        } else args[n] = try popPrim(&stack, types[n]);
                    }
                    if (c.init) |init| try effects[bi].append(arena, .{ .init = init });
                    const result = bytecode.resultOf(c.descriptor);
                    const dst: ?Value = if (result != null) try addVal(&vals, arena, .inst) else null;
                    const target: Target = switch (c.target) {
                        .method => |func| .{ .func = func },
                        .selector => |i| selectors[i].target,
                    };
                    var message: ?usize = null;
                    if (c.throws()) {
                        message = messages.items.len;
                        try messages.append(arena, c.message);
                    }
                    try effects[bi].append(arena, .{ .call = .{ .dst = dst, .target = target, .result = result, .types = types, .args = args, .message = message } });
                    if (result) |ty| {
                        if (ty == .ref) try stack.append(arena, .{ .v = dst, .count = .own }) else try pushPrim(&stack, arena, ty, dst.?);
                    }
                },
                .branch => |b| {
                    const right: ?Slot = if (b.cond.pops() == 2) try popSlot(&stack) else null;
                    const left = try popSlot(&stack);
                    var lhs = left.v.?;
                    const rhs: ?Value = if (right) |slot| slot.v else null;
                    if (b.cond.ofRefs()) {
                        // Compared before the objects are released.
                        const dst = try addVal(&vals, arena, .inst);
                        try effects[bi].append(arena, .{ .same = .{ .dst = dst, .lhs = lhs, .rhs = rhs } });
                        try counts.drop(left);
                        if (right) |slot| try counts.drop(slot);
                        lhs = dst;
                    }
                    terms[bi] = .{ .branch = .{
                        .cond = switch (b.cond) {
                            .isnull, .acmpeq => .ne,
                            .notnull, .acmpne => .eq,
                            else => b.cond,
                        },
                        .lhs = lhs,
                        .rhs = if (b.cond.ofRefs()) null else rhs,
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
                    try counts.leave();
                    stopped = true;
                },
                .ret_value => |ty| {
                    if (ty == .ref) {
                        var result = try popSlot(&stack);
                        terms[bi] = .{ .ret_value = try counts.own(&result) };
                        try counts.leave();
                        stopped = true;
                        continue;
                    }
                    var result = try popPrim(&stack, ty);
                    if (bytecode.Narrow.ofResult(method.descriptor)) |to| {
                        result = try narrow(&vals, &effects[bi], arena, result, to);
                    }
                    terms[bi] = .{ .ret_value = result };
                    try counts.leave();
                    stopped = true;
                },
            }
        }
        if (!stopped) terms[bi] = .{ .jump = bi + 1 };
        for (stack.items) |*slot| _ = try counts.own(slot);
        end_locals[bi] = try arena.dupe(Slot, locals);
        end_stack[bi] = try arena.dupe(Slot, stack.items);

        const edges = succ_of[bi];
        for (edges, pred_of[bi]) |*succ, place| {
            const to = insts[starts.items[succ.*]];
            var dropped: std.ArrayList(Effect) = .empty;
            for ([_][]const Slot{ locals, stack.items }, [_][]const bytecode.Ty{ to.locals, to.stack }) |slots, types| {
                for (slots, types) |slot, ty| {
                    if (slot.count == .own and valueTy(ty) == null) try dropped.append(arena, .{ .release = slot.v.? });
                }
            }
            if (dropped.items.len == 0) continue;
            if (edges.len == 1) {
                try effects[bi].appendSlice(arena, dropped.items);
                continue;
            }
            const new = blocks_n + added.items.len;
            try added.append(arena, .{
                .at = @intCast(std.math.maxInt(u16) + 1 + added.items.len),
                .preds = try arena.dupe(usize, &.{bi}),
                .phis = &.{},
                .effects = dropped.items,
                .term = .{ .jump = succ.* },
            });
            try moved.append(arena, .{ .block = succ.*, .place = place, .pred = new });
            succ.* = new;
        }
        switch (terms[bi]) {
            .branch => |*b| {
                b.then_block = edges[0];
                b.else_block = edges[1];
            },
            // `blocks` is the rest of `edges`.
            .@"switch" => |*s| s.default = edges[0],
            else => {},
        }
    }

    // Parameters are in consecutive locals. `main` has none: its array
    // is not a value here, and the verifier refuses a load of it.
    const params: []const Prim = if (isMain(method)) &.{} else try paramsOf(arena, method.receiver, method.descriptor);
    const entry_locals = try arena.alloc(Slot, nlocals);
    @memset(entry_locals, .{});
    if (isMain(method)) entry_locals[0].v = try addVal(&vals, arena, .{ .stand_in = .args });
    var unused_params: std.ArrayList(Value) = .empty;
    var param_slot: usize = 0;
    for (params, 0..) |ty, i| {
        const v = try addVal(&vals, arena, .{ .param = @intCast(i) });
        entry_locals[param_slot] = .{ .v = v };
        if (ty == .ref and valueTy(insts[0].locals[param_slot]) == null) try unused_params.append(arena, v);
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
                const v = from[slot].v orelse return error.BadIr;
                phis[bi].items[phi_i].incoming[pi] = v;
                phi_i += 1;
            }
            for (entry.stack, 0..) |ty, slot| {
                if (valueTy(ty) == null) continue;
                if (pred == entry_pred or slot >= end_stack[pred].len) return error.BadIr;
                const v = end_stack[pred][slot].v orelse return error.BadIr;
                phis[bi].items[phi_i].incoming[pi] = v;
                phi_i += 1;
            }
        }
        for (phis[bi].items) |phi| for (phi.incoming) |in| if (in == null) return error.BadIr;
    }

    for (moved.items) |edge| preds[edge.block].items[edge.place] = edge.pred;

    const out_blocks = try arena.alloc(Block, blocks_n + added.items.len);
    @memcpy(out_blocks[blocks_n..], added.items);
    for (out_blocks[0..blocks_n], 0..) |*b, bi| {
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
        .messages = messages.items,
        .unused_params = unused_params.items,
    };
}

/// Keeps the counts right while a block is lowered.
const Counts = struct {
    arena: Allocator,
    effects: *std.ArrayList(Effect),
    locals: []Slot,
    stack: *std.ArrayList(Slot),

    /// Gives the slot a count of its own, if it only borrows.
    fn own(c: Counts, slot: *Slot) LowerError!Value {
        const v = slot.v orelse return 0;
        if (slot.count == .borrowed) {
            try c.effects.append(c.arena, .{ .retain = v });
            slot.count = .own;
        }
        return v;
    }

    /// The slot is gone.
    fn drop(c: Counts, slot: Slot) LowerError!void {
        if (slot.count == .own) try c.effects.append(c.arena, .{ .release = slot.v.? });
    }

    /// Pushes what was read from an array or an object. Called before that may
    /// be freed with what it holds.
    fn pushLoaded(c: Counts, elem: bytecode.Elem, v: Value) LowerError!void {
        if (elem != .ref) return pushPrim(c.stack, c.arena, elem.prim(), v);
        try c.effects.append(c.arena, .{ .retain = v });
        try c.stack.append(c.arena, .{ .v = v, .count = .own });
    }

    /// Pops what an array or an object will hold. It takes over the count.
    fn popStored(c: Counts, vals: *std.ArrayList(Val), elem: bytecode.Elem) LowerError!Value {
        if (elem == .ref) {
            var slot = try popSlot(c.stack);
            return c.own(&slot);
        }
        const v = try popPrim(c.stack, elem.prim());
        // The other narrow types lose their high bits in the store.
        return if (elem == .boolean) narrow(vals, c.effects, c.arena, v, .boolean) else v;
    }

    /// A local is about to change. What borrows from it does so no longer.
    fn overwrite(c: Counts, local: usize) LowerError!void {
        const old = c.locals[local];
        c.locals[local] = .{};
        if (old.count != .own) return;
        for (c.stack.items) |*slot| {
            if (slot.v == old.v) _ = try c.own(slot);
        }
        try c.drop(old);
    }

    /// The method returns.
    fn leave(c: Counts) LowerError!void {
        for (c.locals) |*slot| {
            try c.drop(slot.*);
            slot.* = .{};
        }
        for (c.stack.items) |slot| try c.drop(slot);
        c.stack.clearRetainingCapacity();
    }
};

fn addVal(vals: *std.ArrayList(Val), arena: Allocator, v: Val) LowerError!Value {
    const id: Value = @intCast(vals.items.len);
    try vals.append(arena, v);
    return id;
}

/// For what is not an object.
fn push(stack: *std.ArrayList(Slot), arena: Allocator, v: ?Value) LowerError!void {
    try stack.append(arena, .{ .v = v });
}

fn pop(stack: *std.ArrayList(Slot)) LowerError!Value {
    const slot = try popSlot(stack);
    // The caller would lose a count.
    return if (slot.count == .none) slot.v.? else error.BadIr;
}

fn popSlot(stack: *std.ArrayList(Slot)) LowerError!Slot {
    const slot = stack.pop() orelse return error.BadIr;
    return if (slot.v == null) error.BadIr else slot;
}

/// The type of the value that starts in a slot of this type, if one does.
fn valueTy(ty: bytecode.Ty) ?Prim {
    return switch (ty) {
        .int => .int,
        .long => .long,
        .double => .double,
        .float => .float,
        .null, .object, .uninit_this, .uninit => .ref,
        .top, .long2, .double2, .foreign => null,
    };
}

fn pushPrim(stack: *std.ArrayList(Slot), arena: Allocator, ty: Prim, v: Value) LowerError!void {
    try push(stack, arena, v);
    if (ty.slots() == 2) try push(stack, arena, null);
}

fn popPrim(stack: *std.ArrayList(Slot), ty: Prim) LowerError!Value {
    if (ty.slots() == 2) try popMarker(stack);
    return pop(stack);
}

fn popMarker(stack: *std.ArrayList(Slot)) LowerError!void {
    const slot = stack.pop() orelse return error.BadIr;
    if (slot.v != null) return error.BadIr;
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

/// The parameters of the compiled function, which start with `this`.
fn paramsOf(arena: Allocator, receiver: bool, descriptor: []const u8) LowerError![]const Prim {
    const declared = try bytecode.params(arena, descriptor);
    return if (receiver) std.mem.concat(arena, Prim, &.{ &.{.ref}, declared }) else declared;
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
    const f = try lowerFunc(arena.allocator(), methods[0], &.{});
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
        const f = try lowerFunc(arena.allocator(), methods[0], &.{});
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
        const f = try lowerFunc(arena.allocator(), methods[0], &.{});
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
        const f = try lowerFunc(arena.allocator(), methods[0], &.{});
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
    const f = try lowerFunc(arena, m, &.{});
    const ir = Ir{ .funcs = &.{f}, .main_func = 0 };
    try @import("llvm_emit.zig").emit(&ir, &out.writer);
    return out.written();
}

test "a loop that reads an array counts nothing" {
    // aload_0 iconst_0 iaload pop goto 0, with the frame in front of it
    const ints = [_]bytecode.Ty{.{ .object = "[I" }};
    const insts = [_]bytecode.Inst{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &ints, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .iconst = 0 }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 2, .op = .{ .array_load = .{ .elem = .int } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 3, .op = .{ .shuffle = .pop }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 4, .op = .{ .goto = 0 }, .locals = &.{}, .stack = &.{}, .leader = false },
    };
    try expectCounts("([I)V", &insts, &.{});
}

test "each reference that stays gets a count" {
    const ints = [_]bytecode.Ty{.{ .object = "[I" }};
    // aload_0 areturn: the result needs a count, the local gives its own away.
    try expectCounts("([I)[I", &.{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &ints, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .ret_value = .ref }, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{ .retain, .release });
    // aload_0 aconst_null astore_0 areturn: the store ends what the stack
    // borrows from, so that gets its count first. Null has none.
    try expectCounts("([I)[I", &.{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &ints, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .null, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 2, .op = .{ .store = .{ .slot = 0, .ty = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 3, .op = .{ .ret_value = .ref }, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{ .retain, .release });
    // iconst_1 newarray dup pop areturn: a copy gets a count and loses it.
    try expectCounts("()[I", &.{
        .{ .at = 0, .op = .{ .iconst = 1 }, .locals = &.{}, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .new_array = .{ .class_name = "[I" } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 3, .op = .{ .shuffle = .dup }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 4, .op = .{ .shuffle = .pop }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 5, .op = .{ .ret_value = .ref }, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{ .retain, .release });
}

test "an array of arrays holds a count of each" {
    const rows = [_]bytecode.Ty{.{ .object = "[[I" }};
    // aload_0 iconst_0 aaload areturn: only the element and the parameter.
    try expectCounts("([[I)[I", &.{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &rows, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .iconst = 0 }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 2, .op = .{ .array_load = .{ .elem = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 3, .op = .{ .ret_value = .ref }, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{ .retain, .release });
    // aload_0 iconst_0 aload_1 aastore return: one for the new element, one
    // less for the old one, and the parameters.
    const both = [_]bytecode.Ty{ .{ .object = "[[I" }, .{ .object = "[I" } };
    try expectCounts("([[I[I)V", &.{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &both, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .iconst = 0 }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 2, .op = .{ .load = .{ .slot = 1, .ty = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 3, .op = .{ .array_store = .{ .elem = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 4, .op = .ret, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{ .retain, .release, .release, .release });
}

test "an edge to a frame without a reference releases it" {
    // aload_0 ifnull 5; 4: return; 5: return. Only the frame of 5 has local 0.
    const ints = [_]bytecode.Ty{.{ .object = "[I" }};
    const insts = [_]bytecode.Inst{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &ints, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .branch = .{ .cond = .isnull, .target = 5 } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 4, .op = .ret, .locals = &.{.top}, .stack = &.{}, .leader = true },
        .{ .at = 5, .op = .ret, .locals = &ints, .stack = &.{}, .leader = true },
    };
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const f = try lowerOne(arena.allocator(), "([I)V", &insts);
    // The block on the edge is behind the others.
    try t.expectEqual(@as(usize, 4), f.blocks.len);
    try t.expectEqual(@as(usize, 3), f.blocks[0].term.branch.else_block);
    try t.expectEqual(@as(usize, 1), f.blocks[3].term.jump);
    try t.expect(f.blocks[3].effects.len == 1 and f.blocks[3].effects[0] == .release);
    try t.expectEqual(@as(usize, 3), f.blocks[1].preds[0]);
    try t.expectEqual(@as(usize, 0), f.blocks[1].effects.len);
    try t.expect(f.blocks[2].effects.len == 1 and f.blocks[2].effects[0] == .release);
}

fn lowerOne(arena: Allocator, descriptor: []const u8, insts: []const bytecode.Inst) !Func {
    const m: program.VerifiedMethod = .{
        .entry_name = "T.class",
        .class_name = "T",
        .method_name = "a",
        .descriptor = descriptor,
        .insts = insts,
    };
    return lowerFunc(arena, m, &.{});
}

/// Checks the retains and releases of a method, in the order of its blocks.
fn expectCounts(descriptor: []const u8, insts: []const bytecode.Inst, want: []const std.meta.Tag(Effect)) !void {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const f = try lowerOne(arena.allocator(), descriptor, insts);
    var got: std.ArrayList(std.meta.Tag(Effect)) = .empty;
    for (f.blocks) |b| for (b.effects) |e| switch (e) {
        .retain, .release => try got.append(arena.allocator(), e),
        else => {},
    };
    try t.expectEqualSlices(std.meta.Tag(Effect), want, got.items);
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
