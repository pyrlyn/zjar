//! Stack bytecode to a small SSA IR.
//!
//! Integer wraparound is the wrapping operator. A Java shift becomes an `and`
//! with 31 (63 for a long) and then the shift, so the IR does not hand LLVM
//! an unbounded shift count. Division and remainder stay one `bin` effect;
//! llvm_emit adds the zero-divisor and `MIN_VALUE / -1` checks around
//! them. Locals and the stack are tracked
//! by JVM slot; the second slot of a long or a double holds no value. A method's
//! parameters enter through a block of their own, because bytecode may branch
//! back to offset 0 and an LLVM entry block must not have predecessors.
//!
//! References are counted here. Every local and every stack slot with a
//! reference holds one count of the object, and so does the slot that a phi
//! stands for; a result hands its count over. An argument does not: the caller
//! keeps its count until the method returns, so a parameter that the method
//! never changes needs none, and the others get theirs at the entry. A load
//! only borrows: the slot it pushes has no count while the local has a value.
//! It gets its own when the local changes, when the block ends, or when the
//! reference is stored or passed on. So a loop that reads an array counts
//! nothing. What was read from a field or an array has no count either, until
//! something could free the object that it came from (`Counts.settle`).
//! Where a frame drops a reference, the edge to that block
//! releases it.
//!
//! An instruction that can throw has an exit to a block that is not in the
//! bytecode. That one gets the exception, releases what the stack held, looks
//! for the handler that takes it, and else releases the locals and returns
//! the exception to the caller. So a handler is a block like any other, with
//! an edge from each place that can throw into it. If no reachable method has
//! a handler, nothing can see what happens after a throw: then each exit
//! leads to one block that ends the program.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const classfile = @import("classfile.zig");
const library = @import("library.zig");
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
    /// Index into `Ir.strings`. The object is there from the start and is never
    /// freed, so nothing has to count it.
    string: usize,
    /// The same for `Ir.class_objects`.
    class: usize,
    /// Defined by a phi or a body instruction. Printed as `%vN`.
    inst,
};

pub const Phi = struct {
    dst: Value,
    ty: Prim,
    /// Parallel to `Block.preds`. Filled when that predecessor is lowered.
    incoming: []?Value,
};

pub const TextPart = struct { kind: bytecode.Text.Kind, arg: Value };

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
    /// Throws if the object is null. `message` is an index into
    /// `Func.messages`.
    check_null: struct { object: Value, message: usize },
    /// The number of the module that calls the next function.
    caller: u32,
    call: struct { dst: ?Value, target: Target, result: ?Prim, types: []const Prim, args: []const Value },
    /// A function that is not in `Ir.funcs`. It takes no counts away. Throws
    /// if `native.fails` says so.
    native: struct { dst: ?Value, native: library.Native, result: ?Prim, types: []const Prim, args: []const Value },
    /// Runs `Ir.inits` with this index, unless it has started before.
    init: usize,
    /// `field` is an index into `Ir.fields`.
    get_static: struct { dst: Value, ty: Prim, field: usize },
    put_static: struct { ty: Prim, field: usize, arg: Value },
    /// `ref` prints a string, or null.
    text: struct { dst: Value, parts: []const TextPart },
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
    /// what it held before, with its count. With `check` it throws if the
    /// array cannot hold the object.
    array_store: struct { elem: bytecode.Elem, check: bool = false, array: Value, index: Value, arg: Value, message: usize, old: ?Value = null },
    array_length: struct { dst: Value, array: Value, message: usize },
    /// `class` is an index into `Ir.classes`. The new object has a count of
    /// one, and its fields are 0.
    new_object: struct { dst: Value, class: usize },
    /// Throws unless the object passes the test, an index into
    /// `Ir.tests`, or is null.
    check_cast: struct { object: Value, index: usize },
    /// 1 if the object is not null and passes, else 0.
    instance_of: struct { dst: Value, object: Value, index: usize },
    /// As for arrays, but at `offset` bytes in an object.
    field_load: struct { dst: Value, elem: bytecode.Elem, object: Value, offset: u32, message: usize },
    field_store: struct { elem: bytecode.Elem, object: Value, offset: u32, arg: Value, message: usize, old: ?Value = null },
    /// The same for a weak field. `dst` has a count of its own, and the field
    /// takes none from `arg`. `field` is an index into `Ir.weak`, or
    /// `library.referent`.
    weak_load: struct { dst: Value, object: Value, offset: u32, message: usize, field: usize },
    weak_store: struct { object: Value, offset: u32, arg: Value, message: usize, field: usize },
    /// Stops the program if the first object is in what `arg` leads to.
    no_circle: struct { object: Value, arg: Value },

    /// In how many places it checks for something to throw.
    pub fn checks(e: Effect) usize {
        return switch (e) {
            .bin, .check_null, .call, .init, .array_load, .array_length, .check_cast, .field_load, .field_store, .weak_load, .weak_store => 1,
            .array_store => |a| if (a.check) 2 else 1,
            .native => |n| @intFromBool(n.native.fails != null),
            .new_array => |n| n.sizes.len,
            else => 0,
        };
    }
};

pub const Target = union(enum) {
    /// Index into `Ir.funcs`.
    func: usize,
    /// Index into `Class.table` of the first argument.
    slot: usize,
    /// The same, but there are only these two functions in that place.
    /// `selector` is an index into `Ir.selectors`.
    either: struct { selector: usize, slot: usize, funcs: [2]usize },
};

/// A local or a stack slot.
const Slot = struct {
    /// Null for the second slot of a long or a double, and
    /// for a local that is not in use.
    v: ?Value = null,
    /// `none` for what is not an object. `borrowed` has the count of a local,
    /// and `loaded` that of the field or the element that it was read from.
    count: enum { none, borrowed, loaded, own } = .none,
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
    /// Throws the object, or a `NullPointerException` if it is null.
    throw: struct { object: Value, message: usize },
    /// Returns to the caller with this exception.
    unwind: Value,
    /// Ends the program with this exception.
    uncaught: Value,
};

/// Where to go when an effect throws.
pub const Exit = struct {
    /// Index into `Block.effects`, or its length for the terminator.
    effect: usize,
    block: usize,
};

/// Where an exception comes from.
pub const Source = struct {
    block: usize,
    /// Of the checks in the block.
    check: usize,
    /// The object that the terminator throws, if it is not null.
    object: ?Value = null,
};

pub const Block = struct {
    /// Bytecode offset of the first instruction. Also the LLVM label. A block
    /// on an edge has a number that is no offset.
    at: u32,
    /// Predecessor blocks; `entry_pred` is the method entry.
    preds: []usize,
    phis: []Phi,
    effects: []Effect,
    /// The line of each effect, and of `term` after them, or -1. Empty if
    /// stack traces leave the block out.
    lines: []const i32 = &.{},
    term: Term,
    /// In the order of `effects`. One that has none cannot throw.
    exits: []const Exit = &.{},
    /// The exception, in a block that exits lead to.
    exception: ?struct { dst: Value, from: []const Source } = null,
    /// Runs only after something was thrown.
    cold: bool = false,

    /// Of effect `i`, or of the terminator if there are not as many.
    pub fn line(b: Block, i: usize) i32 {
        if (b.lines.len == 0) return -1;
        return b.lines[@min(i, b.lines.len - 1)];
    }

    /// The checks before the end of the block.
    pub fn checks(b: Block) usize {
        var n: usize = @intFromBool(b.term == .throw);
        for (b.exits) |exit| {
            if (exit.effect < b.effects.len) n += b.effects[exit.effect].checks();
        }
        return n;
    }
};

pub const Func = struct {
    class_name: []const u8,
    method_name: []const u8,
    descriptor: []const u8,
    params: []const Prim,
    result: ?Prim,
    vals: []Val,
    /// None if nothing calls it like this, because it is `native`.
    blocks: []Block,
    native: ?library.Native = null,
    /// llvm_emit.zig writes it, and it has no blocks.
    written: ?library.Written = null,
    /// Of `NullPointerException`s.
    messages: []const []const u8 = &.{},
    /// Those that the method changes. They get a count at the entry.
    changed_params: []const Value = &.{},
    /// The first parameter is the object, and not null.
    receiver: bool = false,
    trace: ?program.VerifiedMethod.Trace = null,
    /// What it locks while it runs, if there are threads.
    locks: @FieldType(program.VerifiedMethod, "locks") = .nothing,
    locks_field: ?u32 = null,
};

pub const Ir = struct {
    /// The process entry calls the first one, which is `main`.
    funcs: []const Func,
    selectors: []const program.Selector = &.{},
    /// `clinit` in `inits` is an index into `funcs`.
    fields: []const program.StaticField = &.{},
    classes: []const program.Class = &.{},
    arrays: []const program.Array = &.{},
    array_table: []const ?usize = &.{},
    tests: []const program.Test = &.{},
    strings: []const []const u8 = &.{},
    class_objects: []const program.ClassObject = &.{},
    packages: []const program.Package = &.{},
    args: ?program.Args = null,
    /// Names of weak fields.
    weak: []const []const u8 = &.{},
    inits: []const program.ClassInit = &.{},
    /// Runs before `main`.
    main_init: ?usize = null,
    thrown: program.Thrown = @splat(null),
    /// Functions return an exception next to their result.
    catches: bool = false,
    report: ?usize = null,
    threads: ?program.Threads = null,
    /// Whether llvm_emit.zig marks functions and lines for debug.zig.
    debug: bool = false,
};

/// What `lowerFunc` needs to know about the rest of the program.
const Context = struct {
    selectors: []const program.Selector = &.{},
    methods: []const program.VerifiedMethod = &.{},
    catches: bool = false,
    /// Whether each method and each of `Program.inits` can throw.
    throwing: []const bool = &.{},
    inits: []const bool = &.{},
    threads: bool = false,
    circles: *const @FieldType(program.Program, "circles") = &.{},
    /// Index into `methods` of the one that is lowered.
    method: usize = 0,

    /// Whether the initialization still has to run or may have failed.
    fn needs(c: Context, init: ?bytecode.Init) ?usize {
        const it = init orelse return null;
        return if (it.started and !(c.catches and c.inits[it.index])) null else it.index;
    }

    fn callThrows(c: Context, target: Target) bool {
        return switch (target) {
            .func => |func| c.throwing[func],
            .slot => true,
            .either => |two| c.throwing[two.funcs[0]] or c.throwing[two.funcs[1]],
        };
    }

    fn targetOf(c: Context, call: bytecode.Call) Target {
        return switch (call.target) {
            .method => |func| .{ .func = func },
            .selector => |i| c.selectors[i].target,
        };
    }

    fn throws(c: Context, insts: []const bytecode.Inst, i: usize) bool {
        return switch (insts[i].op) {
            .bin => |bin| divides(bin) and !(i != 0 and !insts[i].leader and switch (insts[i - 1].op) {
                .iconst => |v| v != 0,
                .lconst => |v| v != 0,
                else => false,
            }),
            .new_array, .get_field, .put_field, .array_load, .array_store, .array_length, .check_cast, .throw, .monitor => true,
            .new_object => |new| c.initThrows(new.init),
            .get_static, .put_static => |field| c.initThrows(field.init),
            .call => |call| call.throws() or c.initThrows(call.init) or c.callThrows(c.targetOf(call)),
            else => false,
        };
    }

    fn initThrows(c: Context, init: ?bytecode.Init) bool {
        return if (init) |it| c.inits[it.index] else false;
    }
};

fn divides(bin: anytype) bool {
    return (bin.op == .div or bin.op == .rem) and (bin.ty == .int or bin.ty == .long);
}

fn contextOf(arena: Allocator, loaded: *const program.Program) LowerError!Context {
    if (!loaded.catches) return .{ .selectors = loaded.selectors, .methods = loaded.methods, .circles = &loaded.circles };
    const methods = try arena.alloc(bool, loaded.methods.len);
    const inits = try arena.alloc(bool, loaded.inits.len);
    for (loaded.methods, methods) |m, *throws| throws.* = if (m.native) |native| native.fails != null else m.written != null or m.recursive;
    @memset(inits, false);
    const context: Context = .{ .selectors = loaded.selectors, .methods = loaded.methods, .catches = true, .throwing = methods, .inits = inits, .threads = loaded.threads != null, .circles = &loaded.circles };
    var changed = true;
    while (changed) {
        changed = false;
        // A method is found after the first one that calls it.
        var n = methods.len;
        while (n > 0) {
            n -= 1;
            if (methods[n]) continue;
            const insts = loaded.methods[n].insts;
            for (0..insts.len) |i| {
                if (context.throws(insts, i)) break;
            } else continue;
            methods[n] = true;
            changed = true;
        }
        for (loaded.inits, inits) |init, *throws| {
            if (throws.*) continue;
            if (init.clinit) |clinit| throws.* = methods[clinit];
            for (init.before) |other| throws.* = throws.* or inits[other];
            if (throws.*) changed = true;
        }
    }
    return context;
}

pub fn lower(arena: Allocator, loaded: *const program.Program) LowerError!Ir {
    const methods = loaded.methods;
    const funcs = try arena.alloc(Func, methods.len);
    var context = try contextOf(arena, loaded);
    for (methods, funcs, 0..) |m, *func, i| {
        context.method = i;
        func.* = try lowerFunc(arena, m, context);
    }
    return .{
        .funcs = funcs,
        .selectors = loaded.selectors,
        .fields = loaded.fields,
        .classes = loaded.classes,
        .arrays = loaded.arrays,
        .array_table = loaded.array_table,
        .tests = loaded.tests,
        .strings = loaded.strings,
        .class_objects = loaded.class_objects,
        .packages = loaded.packages,
        .args = loaded.args,
        .weak = loaded.weak,
        .inits = loaded.inits,
        .main_init = loaded.main_init,
        .thrown = loaded.thrown,
        .catches = loaded.catches,
        .report = loaded.report,
        .threads = loaded.threads,
    };
}

fn lowerFunc(arena: Allocator, method: program.VerifiedMethod, context: Context) LowerError!Func {
    const insts = method.insts;
    if (method.native != null or method.written != null) return .{
        .class_name = method.class_name,
        .method_name = method.method_name,
        .descriptor = method.descriptor,
        .params = try paramsOf(arena, method.receiver, method.descriptor),
        .result = bytecode.resultOf(method.descriptor),
        .vals = &.{},
        .blocks = &.{},
        .native = method.native,
        .written = method.written,
    };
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
            .ret, .ret_value, .throw => {},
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

    // Those that a later block, or the block itself, goes back to.
    const looping = try arena.alloc(bool, blocks_n);
    for (preds, looping, 0..) |from, *is, bi| {
        is.* = for (from.items) |pred| {
            if (pred != entry_pred and pred >= bi) break true;
        } else false;
    }
    for (insts) |in| for (in.handlers) |handler| {
        if (handler.target <= in.at) looping[try blockStarting(insts, starts.items, handler.target)] = true;
    };

    var vals: std.ArrayList(Val) = .empty;
    // Parameters are in consecutive locals.
    const params = try paramsOf(arena, method.receiver, method.descriptor);
    const entry_locals = try arena.alloc(Slot, nlocals);
    @memset(entry_locals, .{});
    var changed_params: std.ArrayList(Value) = .empty;
    // The locals that hold a parameter in the whole method.
    const fixed = try arena.alloc(bool, nlocals);
    @memset(fixed, false);
    var param_slot: usize = 0;
    for (params, 0..) |ty, i| {
        const v = try addVal(&vals, arena, .{ .param = @intCast(i) });
        entry_locals[param_slot] = .{ .v = v, .count = if (ty == .ref) .borrowed else .none };
        if (ty == .ref) {
            fixed[param_slot] = !changes(insts, param_slot);
            if (!fixed[param_slot] and valueTy(insts[0].locals[param_slot]) != null) try changed_params.append(arena, v);
        }
        param_slot += ty.slots();
    }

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
    const exits = try arena.alloc([]const Exit, blocks_n);
    const lines = try arena.alloc([]const i32, blocks_n);

    for (starts.items, 0..) |start, bi| {
        const entry = insts[start];
        local_phi[bi] = try arena.alloc(Slot, nlocals);
        @memset(local_phi[bi], .{});
        stack_phi[bi] = try arena.alloc(Slot, entry.stack.len);
        @memset(stack_phi[bi], .{});
        for ([_][]const bytecode.Ty{ entry.locals, entry.stack }, [_][]Slot{ local_phi[bi], stack_phi[bi] }) |types, slots| {
            for (types, slots, 0..) |ty, *slot, at| {
                const prim = valueTy(ty) orelse continue;
                if (slots.ptr == local_phi[bi].ptr and fixed[at]) {
                    slot.* = entry_locals[at];
                    continue;
                }
                const dst = try addVal(&vals, arena, .inst);
                try phis[bi].append(arena, .{ .dst = dst, .ty = prim, .incoming = &.{} });
                slot.* = .{ .v = dst, .count = if (prim == .ref) .own else .none };
            }
        }
    }

    const locals = try arena.alloc(Slot, nlocals);
    var stack: std.ArrayList(Slot) = .empty;
    var ways: Ways = .{
        .arena = arena,
        .catches = context.catches,
        .insts = insts,
        .starts = starts.items,
        .vals = &vals,
        .preds = preds,
        .added = &added,
        .locals = locals,
        .stack = &stack,
    };

    for (starts.items, 0..) |start, bi| {
        const end = if (bi + 1 < starts.items.len) starts.items[bi + 1] else insts.len;
        @memset(locals, .{});
        const counts: Counts = .{ .arena = arena, .effects = &effects[bi], .locals = locals, .stack = &stack };
        stack.clearRetainingCapacity();
        for (local_phi[bi], 0..) |phi, slot| locals[slot] = phi;
        for (stack_phi[bi]) |phi| try stack.append(arena, phi);

        ways.enter(bi, &effects[bi]);
        // No handler of the method covers this.
        if (bi == 0 and method.recursive) {
            try effects[bi].append(arena, .{ .native = .{ .dst = null, .native = library.check_stack, .result = null, .types = &.{}, .args = &.{} } });
            try ways.exit(&.{});
        }
        // Where another thread can have its turn: in each round of a loop, and
        // in each call of a method by itself.
        if (context.threads and !library.isAtomic(method.class_name) and
            ((bi == 0 and method.recursive) or looping[bi]))
            try effects[bi].append(arena, .{ .native = .{ .dst = null, .native = library.poll, .result = null, .types = &.{}, .args = &.{} } });
        var stopped = false;
        var line: i32 = -1;
        var numbers: std.ArrayList(i32) = .empty;
        for (insts[start..end], start..) |in, at| {
            if (method.trace) |trace| {
                try numbers.appendNTimes(arena, line, effects[bi].items.len - numbers.items.len);
                line = trace.code.line(in.at) orelse -1;
            }
            ways.handlers = in.handlers;
            if (mayFree(context, in.op)) try counts.settle();
            switch (in.op) {
                .nop => {},
                .iconst => |v| try push(&stack, arena, try addVal(&vals, arena, .{ .iconst = v })),
                .lconst => |v| try pushPrim(&stack, arena, .long, try addVal(&vals, arena, .{ .lconst = v })),
                .dconst => |bits| try pushPrim(&stack, arena, .double, try addVal(&vals, arena, .{ .dconst = bits })),
                .fconst => |bits| try push(&stack, arena, try addVal(&vals, arena, .{ .fconst = bits })),
                .null => try push(&stack, arena, try addVal(&vals, arena, .null)),
                .string => |string| try push(&stack, arena, try addVal(&vals, arena, .{ .string = string.index })),
                .class => |class| try push(&stack, arena, try addVal(&vals, arena, .{ .class = class.index })),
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
                    try ways.exit(&.{});
                    try stack.append(arena, .{ .v = dst, .count = .own });
                },
                .new_object => |new| {
                    if (context.needs(new.init)) |init| try ways.init(context, init, &.{});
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
                        try ways.exit(&.{object});
                        try messages.append(arena, field.message);
                        try stack.append(arena, .{ .v = dst, .count = .own });
                        try counts.drop(object);
                        continue;
                    }
                    try effects[bi].append(arena, .{ .field_load = .{ .dst = dst, .elem = elem, .object = object.v.?, .offset = field.offset, .message = messages.items.len } });
                    try ways.exit(&.{object});
                    try messages.append(arena, field.message);
                    try counts.pushLoaded(elem, dst);
                    try counts.drop(object);
                },
                .put_field => |field| {
                    const elem = field.elem();
                    if (field.weak != null) {
                        const held = try popSlot(&stack);
                        const object = try popSlot(&stack);
                        try effects[bi].append(arena, .{ .weak_store = .{ .object = object.v.?, .offset = field.offset, .arg = held.v orelse 0, .message = messages.items.len, .field = field.weak.? } });
                        try ways.exit(&.{ held, object });
                        try messages.append(arena, field.message);
                        try counts.drop(held);
                        try counts.drop(object);
                        continue;
                    }
                    const arg = try counts.popStored(&vals, elem);
                    const old: ?Value = if (elem == .ref) try addVal(&vals, arena, .inst) else null;
                    const object = try popSlot(&stack);
                    if (elem == .ref and context.circles.fields.contains(field.declared)) try effects[bi].append(arena, .{ .no_circle = .{ .object = object.v.?, .arg = arg } });
                    try effects[bi].append(arena, .{ .field_store = .{ .elem = elem, .object = object.v.?, .offset = field.offset, .arg = arg, .message = messages.items.len, .old = old } });
                    try ways.exit(&.{ .{ .v = arg, .count = if (elem == .ref) .own else .none }, object });
                    try messages.append(arena, field.message);
                    if (old) |v| {
                        try counts.settle();
                        try effects[bi].append(arena, .{ .release = v });
                    }
                    try counts.drop(object);
                },
                .array_load => |access| {
                    const index = try pop(&stack);
                    const array = try popSlot(&stack);
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .array_load = .{ .dst = dst, .elem = access.elem, .array = array.v.?, .index = index, .message = messages.items.len } });
                    try ways.exit(&.{array});
                    try messages.append(arena, access.message);
                    try counts.pushLoaded(access.elem, dst);
                    try counts.drop(array);
                },
                .array_store => |access| {
                    const arg = try counts.popStored(&vals, access.elem);
                    const old: ?Value = if (access.elem == .ref) try addVal(&vals, arena, .inst) else null;
                    const index = try pop(&stack);
                    const array = try popSlot(&stack);
                    if (access.elem == .ref and context.circles.stores.contains(.{ .method = context.method, .inst = at })) try effects[bi].append(arena, .{ .no_circle = .{ .object = array.v.?, .arg = arg } });
                    try effects[bi].append(arena, .{ .array_store = .{ .elem = access.elem, .check = access.check, .array = array.v.?, .index = index, .arg = arg, .message = messages.items.len, .old = old } });
                    try ways.exit(&.{ .{ .v = arg, .count = if (access.elem == .ref) .own else .none }, array });
                    try messages.append(arena, access.message);
                    if (old) |v| {
                        try counts.settle();
                        try effects[bi].append(arena, .{ .release = v });
                    }
                    try counts.drop(array);
                },
                .check_cast => |cast| {
                    const slot = stack.items[stack.items.len - 1];
                    if (slot.v) |v| {
                        try effects[bi].append(arena, .{ .check_cast = .{ .object = v, .index = cast.index } });
                        try ways.exit(&.{});
                    }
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
                    try ways.exit(&.{array});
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
                    if (context.throws(insts, at)) try ways.exit(&.{});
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
                .get_static => |field| {
                    if (context.needs(field.init)) |init| try ways.init(context, init, &.{});
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .get_static = .{ .dst = dst, .ty = field.prim(), .field = field.index } });
                    if (field.prim() == .ref) {
                        try stack.append(arena, .{ .v = dst, .count = .loaded });
                    } else try pushPrim(&stack, arena, field.prim(), dst);
                },
                .put_static => |field| {
                    if (field.prim() == .ref) {
                        var new = try popSlot(&stack);
                        const arg = try counts.own(&new);
                        if (context.needs(field.init)) |init| try ways.init(context, init, &.{new});
                        const old = try addVal(&vals, arena, .inst);
                        try effects[bi].append(arena, .{ .get_static = .{ .dst = old, .ty = .ref, .field = field.index } });
                        try effects[bi].append(arena, .{ .put_static = .{ .ty = .ref, .field = field.index, .arg = arg } });
                        try effects[bi].append(arena, .{ .release = old });
                        continue;
                    }
                    var arg = try popPrim(&stack, field.prim());
                    if (bytecode.Narrow.ofResult(field.descriptor)) |to| arg = try narrow(&vals, &effects[bi], arena, arg, to);
                    if (context.needs(field.init)) |init| try ways.init(context, init, &.{});
                    try effects[bi].append(arena, .{ .put_static = .{ .ty = field.prim(), .field = field.index, .arg = arg } });
                },
                .text => |text| {
                    const popped = try arena.alloc(Slot, text.args.len);
                    var n = popped.len;
                    while (n > 0) {
                        n -= 1;
                        const ty = text.args[n].prim();
                        popped[n] = if (ty == .ref) try popSlot(&stack) else .{ .v = try popPrim(&stack, ty) };
                    }
                    const parts = try arena.alloc(TextPart, text.parts.len);
                    for (text.parts, parts) |part, *out| out.* = switch (part) {
                        .arg => |arg| .{ .kind = text.args[arg], .arg = popped[arg].v.? },
                        .constant => |constant| .{ .kind = .string, .arg = try addVal(&vals, arena, .{ .string = constant.index }) },
                    };
                    const dst = try addVal(&vals, arena, .inst);
                    try effects[bi].append(arena, .{ .text = .{ .dst = dst, .parts = parts } });
                    for (popped, text.args) |slot, kind| if (kind.prim() == .ref) try counts.drop(slot);
                    try stack.append(arena, .{ .v = dst, .count = .own });
                },
                .call => |c| {
                    const types = try paramsOf(arena, c.receiver() and c.made == null, c.descriptor);
                    const target = context.targetOf(c);
                    const native = if (target == .func) context.methods[target.func].direct else null;
                    const args = try arena.alloc(Value, types.len);
                    const popped = try arena.alloc(Slot, types.len);
                    var n = types.len;
                    while (n > 0) {
                        n -= 1;
                        if (types[n] == .ref) {
                            popped[n] = try popSlot(&stack);
                            args[n] = popped[n].v.?;
                        } else {
                            args[n] = try popPrim(&stack, types[n]);
                            popped[n] = .{};
                        }
                    }
                    if (c.made != null) _ = try popSlot(&stack); // null
                    if (context.needs(c.init)) |init| try ways.init(context, init, popped);
                    const result = if (c.made != null) .ref else bytecode.resultOf(c.descriptor);
                    const dst: ?Value = if (result != null) try addVal(&vals, arena, .inst) else null;
                    if (c.throws()) {
                        try effects[bi].append(arena, .{ .check_null = .{ .object = args[0], .message = messages.items.len } });
                        try ways.exit(popped);
                        try messages.append(arena, c.message);
                    }
                    if (c.caller) |caller| try effects[bi].append(arena, .{ .caller = caller });
                    if (native) |it| {
                        if (context.threads and context.methods[target.func].locks == .this)
                            try effects[bi].append(arena, .{ .native = .{ .dst = null, .native = library.await_unlocked, .result = null, .types = types[0..1], .args = args[0..1] } });
                        try effects[bi].append(arena, .{ .native = .{ .dst = dst, .native = it, .result = result, .types = types, .args = args } });
                        if (it.fails != null) try ways.exit(popped);
                    } else {
                        try effects[bi].append(arena, .{ .call = .{ .dst = dst, .target = target, .result = result, .types = types, .args = args } });
                        if (context.catches and context.callThrows(target)) try ways.exit(popped);
                    }
                    for (popped) |slot| try counts.drop(slot);
                    if (c.made) |made| {
                        var string: Slot = .{ .v = dst, .count = .own };
                        for ([_][]Slot{ locals, stack.items }, [_][]const usize{ made.locals, made.stack }) |all, slots| for (slots) |slot| {
                            all[slot] = .{ .v = try counts.own(&string), .count = .own };
                            // The next one needs a count of its own.
                            string.count = .borrowed;
                        };
                        try counts.drop(string);
                    } else if (result) |ty| {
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
                .monitor => |monitor| {
                    const object = try popSlot(&stack);
                    try effects[bi].append(arena, .{ .check_null = .{ .object = object.v.?, .message = messages.items.len } });
                    try ways.exit(&.{});
                    try messages.append(arena, monitor.message);
                    // The library has its locks only for other threads.
                    if (method.library and !context.threads) {
                        try counts.drop(object);
                        continue;
                    }
                    const native = if (monitor.enter) library.lock else library.unlock;
                    try effects[bi].append(arena, .{ .native = .{ .dst = null, .native = native, .result = null, .types = &.{.ref}, .args = try arena.dupe(Value, &.{object.v.?}) } });
                    if (native.fails != null) try ways.exit(&.{object});
                    try counts.drop(object);
                },
                .throw => |throw| {
                    var object = try popSlot(&stack);
                    terms[bi] = .{ .throw = .{ .object = try counts.own(&object), .message = messages.items.len } };
                    try messages.append(arena, throw.message);
                    try ways.throw(object.v.?);
                    // The way out releases the rest.
                    stack.clearRetainingCapacity();
                    @memset(locals, .{});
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
        if (method.trace != null) try numbers.appendNTimes(arena, line, effects[bi].items.len + 1 - numbers.items.len);
        lines[bi] = numbers.items;
        exits[bi] = ways.exits.items;
        ways.exits = .empty;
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
                .at = labelOfAdded(added.items.len),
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

    // Phi operands are the predecessor's values at the matching local or stack slot.
    for (starts.items, 0..) |start, bi| {
        const entry = insts[start];
        for (phis[bi].items) |*phi| {
            phi.incoming = try arena.alloc(?Value, preds[bi].items.len);
            @memset(phi.incoming, null);
        }
        for (preds[bi].items, 0..) |pred, pi| {
            // From the exit of an instruction that a handler covers.
            const caught = if (pred != entry_pred and pred >= blocks_n) ways.states.get(pred) orelse return error.BadIr else null;
            var phi_i: usize = 0;
            for (entry.locals, 0..) |ty, slot| {
                if (valueTy(ty) == null or fixed[slot]) continue;
                const from = if (pred == entry_pred) entry_locals else if (caught) |state| state.locals else end_locals[pred];
                const v = from[slot].v orelse return error.BadIr;
                phis[bi].items[phi_i].incoming[pi] = v;
                phi_i += 1;
            }
            for (entry.stack, 0..) |ty, slot| {
                if (valueTy(ty) == null) continue;
                if (pred == entry_pred) return error.BadIr;
                const from = if (caught) |state| state.stack else end_stack[pred];
                if (slot >= from.len) return error.BadIr;
                const v = from[slot].v orelse return error.BadIr;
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
            .lines = lines[bi],
            .term = terms[bi],
            .exits = exits[bi],
        };
    }
    for (ways.sources.items) |source| out_blocks[source.block].exception.?.from = source.from.items;
    return .{
        .class_name = method.class_name,
        .method_name = method.method_name,
        .descriptor = method.descriptor,
        .params = params,
        .result = bytecode.resultOf(method.descriptor),
        .vals = vals.items,
        .blocks = out_blocks,
        .messages = messages.items,
        .changed_params = changed_params.items,
        .receiver = method.receiver,
        .trace = method.trace,
        .locks = method.locks,
        .locks_field = method.locks_field,
    };
}

/// If the method puts something else into the local.
fn changes(insts: []const bytecode.Inst, local: usize) bool {
    for (insts) |in| switch (in.op) {
        .store => |store| if (local >= store.slot and local < store.slot + store.ty.slots()) return true,
        else => {},
    };
    return false;
}

/// The label of the block with this index among those that are not in the
/// bytecode.
fn labelOfAdded(index: usize) u32 {
    return @intCast(std.math.maxInt(u16) + 1 + index);
}

/// The ways that exceptions take out of the instructions.
const Ways = struct {
    arena: Allocator,
    catches: bool,
    insts: []const bytecode.Inst,
    starts: []const usize,
    vals: *std.ArrayList(Val),
    preds: []std.ArrayList(usize),
    added: *std.ArrayList(Block),
    locals: []const Slot,
    stack: *const std.ArrayList(Slot),
    /// Where the values of the phis in a handler come from, by the block that
    /// leads to it.
    states: std.AutoHashMapUnmanaged(usize, struct { locals: []const Slot, stack: []const Slot }) = .empty,
    sources: std.ArrayList(struct { block: usize, from: std.ArrayList(Source) }) = .empty,
    /// The one that ends the program: an index into `sources`.
    uncaught: ?usize = null,

    /// Of the instruction.
    handlers: []const *bytecode.Handler = &.{},
    /// Of the block in the bytecode.
    block: usize = 0,
    effects: *std.ArrayList(Effect) = undefined,
    exits: std.ArrayList(Exit) = .empty,
    checks: usize = 0,
    known: std.ArrayList(Way) = .empty,

    const Way = struct { source: usize, handlers: []const *bytecode.Handler, locals: []const Slot, owned: []const Value };

    fn enter(w: *Ways, block: usize, effects: *std.ArrayList(Effect)) void {
        w.block = block;
        w.effects = effects;
        w.checks = 0;
        w.known.clearRetainingCapacity();
    }

    fn init(w: *Ways, context: Context, index: usize, popped: []const Slot) LowerError!void {
        try w.effects.append(w.arena, .{ .init = index });
        if (context.catches and context.inits[index]) try w.exit(popped);
    }

    /// The last effect can throw. `popped` are the slots that it has taken from
    /// the stack.
    fn exit(w: *Ways, popped: []const Slot) LowerError!void {
        const effect = w.effects.items.len - 1;
        const source = &w.sources.items[try w.find(popped)];
        for (0..w.effects.items[effect].checks()) |_| {
            try source.from.append(w.arena, .{ .block = w.block, .check = w.checks });
            w.checks += 1;
        }
        try w.exits.append(w.arena, .{ .effect = effect, .block = source.block });
    }

    /// The terminator throws this object.
    fn throw(w: *Ways, object: Value) LowerError!void {
        const source = &w.sources.items[try w.find(&.{})];
        try source.from.append(w.arena, .{ .block = w.block, .check = w.checks });
        try source.from.append(w.arena, .{ .block = w.block, .check = w.checks, .object = object });
        try w.exits.append(w.arena, .{ .effect = w.effects.items.len, .block = source.block });
    }

    /// The block for an exception here, as an index into `sources`.
    fn find(w: *Ways, popped: []const Slot) LowerError!usize {
        if (!w.catches) {
            if (w.uncaught) |known| return known;
            const exception = try addVal(w.vals, w.arena, .inst);
            const block = try w.add(.{ .uncaught = exception });
            w.uncaught = try w.addSource(block, exception);
            return w.uncaught.?;
        }
        var owned: std.ArrayList(Value) = .empty;
        for ([_][]const Slot{ w.stack.items, popped }) |slots| {
            for (slots) |slot| if (slot.count == .own) try owned.append(w.arena, slot.v.?);
        }
        // Most differ from the one before only in the stack, if at all.
        const recent = w.known.items[w.known.items.len -| 4..];
        for (recent) |way| {
            if (way.handlers.ptr == w.handlers.ptr and way.handlers.len == w.handlers.len and
                std.mem.eql(Value, way.owned, owned.items) and sameSlots(way.locals, w.locals)) return way.source;
        }
        const locals = if (recent.len != 0 and sameSlots(recent[recent.len - 1].locals, w.locals))
            recent[recent.len - 1].locals
        else
            try w.arena.dupe(Slot, w.locals);
        const source = try w.build(owned.items, locals);
        try w.known.append(w.arena, .{ .source = source, .handlers = w.handlers, .locals = locals, .owned = owned.items });
        return source;
    }

    fn build(w: *Ways, owned: []const Value, locals: []const Slot) LowerError!usize {
        const exception = try addVal(w.vals, w.arena, .inst);
        var at = try w.add(undefined);
        const source = try w.addSource(at, exception);
        var effects: std.ArrayList(Effect) = .empty;
        for (owned) |v| try effects.append(w.arena, .{ .release = v });
        for (w.handlers) |handler| {
            // One that catches everything.
            const index = handler.index orelse {
                try w.take(at, &effects, handler, locals, exception);
                return source;
            };
            const is = try addVal(w.vals, w.arena, .inst);
            try effects.append(w.arena, .{ .instance_of = .{ .dst = is, .object = exception, .index = index } });
            const taken = try w.add(undefined);
            const next = try w.add(undefined);
            const tests = w.blockAt(at);
            tests.effects = effects.items;
            tests.term = .{ .branch = .{ .cond = .ne, .lhs = is, .rhs = null, .then_block = taken, .else_block = next } };
            effects = .empty;
            try w.take(taken, &effects, handler, locals, exception);
            effects = .empty;
            at = next;
        }
        for (locals) |slot| if (slot.count == .own) try effects.append(w.arena, .{ .release = slot.v.? });
        w.blockAt(at).effects = effects.items;
        w.blockAt(at).term = .{ .unwind = exception };
        return source;
    }

    /// Goes from block `at` to the handler. Its frame may drop locals.
    fn take(w: *Ways, at: usize, effects: *std.ArrayList(Effect), handler: *const bytecode.Handler, locals: []const Slot, exception: Value) LowerError!void {
        const to = try blockStarting(w.insts, w.starts, handler.target);
        const entry = w.insts[w.starts[to]];
        for (locals, entry.locals) |slot, ty| {
            if (slot.count == .own and valueTy(ty) == null) try effects.append(w.arena, .{ .release = slot.v.? });
        }
        w.blockAt(at).effects = effects.items;
        w.blockAt(at).term = .{ .jump = to };
        try w.preds[to].append(w.arena, at);
        try w.states.put(w.arena, at, .{ .locals = locals, .stack = try w.arena.dupe(Slot, &.{.{ .v = exception, .count = .own }}) });
    }

    fn add(w: *Ways, term: Term) LowerError!usize {
        const index = w.added.items.len;
        try w.added.append(w.arena, .{ .at = labelOfAdded(index), .preds = &.{}, .phis = &.{}, .effects = &.{}, .term = term, .cold = true });
        return w.starts.len + index;
    }

    fn blockAt(w: *Ways, index: usize) *Block {
        return &w.added.items[index - w.starts.len];
    }

    fn addSource(w: *Ways, block: usize, exception: Value) LowerError!usize {
        w.blockAt(block).exception = .{ .dst = exception, .from = &.{} };
        try w.sources.append(w.arena, .{ .block = block, .from = .empty });
        return w.sources.items.len - 1;
    }
};

fn sameSlots(a: []const Slot, b: []const Slot) bool {
    for (a, b) |x, y| if (x.v != y.v or x.count != y.count) return false;
    return true;
}

/// Whether the instruction can free an object before it drops its operands:
/// it runs other code, or lets another thread run. What it drops itself and
/// what it overwrites is seen to in `lower`.
fn mayFree(context: Context, op: bytecode.InstOp) bool {
    return switch (op) {
        .nop, .iconst, .lconst, .dconst, .fconst, .null, .string, .class, .load, .store, .iinc => false,
        .bin, .neg, .conv, .cmp, .shuffle, .narrow, .text, .new_array => false,
        .array_load, .array_store, .array_length, .check_cast, .instance_of => false,
        .branch, .goto, .@"switch", .throw, .ret, .ret_value => false,
        .get_field, .put_field => |field| field.weak != null,
        .new_object => |new| context.needs(new.init) != null,
        .get_static => |field| context.needs(field.init) != null,
        .put_static, .call, .monitor => true,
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
        if (slot.count == .borrowed or slot.count == .loaded) {
            try c.effects.append(c.arena, .{ .retain = v });
            slot.count = .own;
        }
        return v;
    }

    /// The next effect may free any object that nothing here counts.
    fn settle(c: Counts) LowerError!void {
        for (c.stack.items) |*slot| {
            if (slot.count == .loaded) _ = try c.own(slot);
        }
    }

    /// The slot is gone.
    fn drop(c: Counts, slot: Slot) LowerError!void {
        if (slot.count != .own) return;
        try c.settle();
        try c.effects.append(c.arena, .{ .release = slot.v.? });
    }

    /// Pushes what was read from an array or an object. Called before that is
    /// dropped.
    fn pushLoaded(c: Counts, elem: bytecode.Elem, v: Value) LowerError!void {
        if (elem != .ref) return pushPrim(c.stack, c.arena, elem.prim(), v);
        try c.stack.append(c.arena, .{ .v = v, .count = .loaded });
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
        for (c.stack.items) |*slot| {
            if (slot.count == .loaded) slot.count = .none;
        }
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
        .null, .object, .either, .address, .uninit_this, .uninit => .ref,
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
    const f = try lowerFunc(arena.allocator(), methods[0], .{});
    const ir = Ir{ .funcs = &.{f} };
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
        const f = try lowerFunc(arena.allocator(), methods[0], .{});
        const ir = Ir{ .funcs = &.{f} };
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
        const f = try lowerFunc(arena.allocator(), methods[0], .{});
        const ir = Ir{ .funcs = &.{f} };
        var w: std.Io.Writer.Allocating = .init(t.allocator);
        defer w.deinit();
        try @import("llvm_emit.zig").emit(&ir, &w.writer);
        try t.expect(std.mem.indexOf(u8, w.written(), case[1]) != null);
        try t.expect(std.mem.indexOf(u8, w.written(), "define internal float @zjar_f0(float %a0)") != null);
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
        const f = try lowerFunc(arena.allocator(), methods[0], .{});
        const ir = Ir{ .funcs = &.{f} };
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
    const f = try lowerFunc(arena, m, .{});
    const ir = Ir{ .funcs = &.{f} };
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
    // aload_0 areturn: the result needs a count, the parameter has none.
    try expectCounts("([I)[I", &.{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &ints, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .ret_value = .ref }, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{.retain});
    // aload_0 aconst_null astore_0 areturn: a parameter that changes has a
    // count from the entry on. The store ends what the stack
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
    // aload_0 iconst_0 aaload areturn: only the element.
    try expectCounts("([[I)[I", &.{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &rows, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .iconst = 0 }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 2, .op = .{ .array_load = .{ .elem = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 3, .op = .{ .ret_value = .ref }, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{.retain});
    // aload_0 iconst_0 aload_1 aastore return: one for the new element, one
    // less for the old one.
    const both = [_]bytecode.Ty{ .{ .object = "[[I" }, .{ .object = "[I" } };
    try expectCounts("([[I[I)V", &.{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &both, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .iconst = 0 }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 2, .op = .{ .load = .{ .slot = 1, .ty = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 3, .op = .{ .array_store = .{ .elem = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 4, .op = .ret, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{ .retain, .release });
}

test "what was read gets a count before something can free it" {
    const rows = [_]bytecode.Ty{.{ .object = "[[I" }};
    // aload_0 iconst_0 aaload arraylength ireturn: nothing can free the element.
    try expectCounts("([[I)I", &.{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &rows, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .iconst = 0 }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 2, .op = .{ .array_load = .{ .elem = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 3, .op = .{ .array_length = .{ .elem = .int } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 4, .op = .{ .ret_value = .int }, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{});
    // aload_0 iconst_0 aaload aload_0 iconst_0 aconst_null aastore
    // arraylength ireturn: the store takes the count of the array from it.
    try expectCounts("([[I)I", &.{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &rows, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .iconst = 0 }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 2, .op = .{ .array_load = .{ .elem = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 3, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 4, .op = .{ .iconst = 0 }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 5, .op = .null, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 6, .op = .{ .array_store = .{ .elem = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 7, .op = .{ .array_length = .{ .elem = .int } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 8, .op = .{ .ret_value = .int }, .locals = &.{}, .stack = &.{}, .leader = false },
    }, &.{ .retain, .release, .release });
}

test "an edge to a frame without a reference releases it" {
    // aload_0 ifnull 5; 4: return; 5: aconst_null astore_0 return. Only the
    // frame of 5 has local 0.
    const ints = [_]bytecode.Ty{.{ .object = "[I" }};
    const insts = [_]bytecode.Inst{
        .{ .at = 0, .op = .{ .load = .{ .slot = 0, .ty = .ref } }, .locals = &ints, .stack = &.{}, .leader = true },
        .{ .at = 1, .op = .{ .branch = .{ .cond = .isnull, .target = 5 } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 4, .op = .ret, .locals = &.{.top}, .stack = &.{}, .leader = true },
        .{ .at = 5, .op = .null, .locals = &ints, .stack = &.{}, .leader = true },
        .{ .at = 6, .op = .{ .store = .{ .slot = 0, .ty = .ref } }, .locals = &.{}, .stack = &.{}, .leader = false },
        .{ .at = 7, .op = .ret, .locals = &.{}, .stack = &.{}, .leader = false },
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
    return lowerFunc(arena, m, .{});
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
    const code: classfile.Code = .{ .max_stack = 4, .max_locals = 4, .code = "", .code_offset = 0, .exception_table = &.{}, .stack_map_table = null, .attributes = &.{
        .{ .name = "LineNumberTable", .data = "\x00\x03\x00\x00\x00\x07\x00\x02\x00\x09\x00\x03\x00\x0a", .offset = 0 },
    } };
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
            .trace = .{ .code = &code, .file = "T.java" },
        }, &out);
        const name = if (op == .div) "sdiv" else "srem";
        const zero = std.mem.indexOf(u8, text, "icmp eq i64 %v3, 0").?;
        const branch = std.mem.indexOf(u8, text, "br i1 %b0.c0, label %b0.f0, label %b0.k0\n").?;
        const divisor = std.mem.indexOf(u8, text, "select i1 %v4.m1, i64 1, i64 %v3").?;
        const instr = std.mem.indexOf(u8, text, name).?;
        try t.expect(zero < branch and branch < divisor and divisor < instr);
        try t.expect(std.mem.indexOf(u8, text, try std.fmt.allocPrint(arena.allocator(), "{s} i64 %v2, %v4.d", .{name})) != null);
        try t.expect(std.mem.indexOf(u8, text, "b0.f0:\n  %b0.x0 = call ptr @zjar_throw_div_by_zero() [ \"deopt\"(i32 0, i32 9) ]\n  br label %b65536\nb0.k0:\n") != null);
        try t.expect(std.mem.indexOf(u8, text, "b65536:\n  %v5 = phi ptr [ %b0.x0, %b0.f0 ]\n  call void @zjar_uncaught(ptr %v5) [ \"deopt\"(i32 0, i32 -1) ]\n  unreachable\n") != null);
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
    try t.expect(std.mem.indexOf(u8, phi_line, "%b0.k0 ]") != null);
    try t.expect(std.mem.indexOf(u8, phi_line, "%b0 ]") == null);
}

test "a native method is declared unless the IR defines it" {
    for ([_]struct { []const u8, []const u8, []const u8, usize }{
        .{ "-length", "(Ljava/lang/String;)I", "define internal i32 @zjar_length(ptr ", 1 },
        .{ "-length", "(Ljava/lang/String;)I", "declare i32 @zjar_length(", 0 },
        .{ "concat", "(Ljava/lang/String;)Ljava/lang/String;", "declare ptr @zjar_string_concat(ptr, ptr) nounwind\n", 1 },
    }) |case| {
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        var out: std.Io.Writer.Allocating = .init(t.allocator);
        defer out.deinit();
        const text = try emitOne(arena.allocator(), .{
            .entry_name = "String.class",
            .class_name = library.string,
            .method_name = case[0],
            .descriptor = case[1],
            .receiver = case[0][0] != '-',
            .insts = &.{},
            .native = library.native(library.string, case[0], case[1]).?,
        }, &out);
        try t.expectEqual(case[3], std.mem.count(u8, text, case[2]));
        // No function of its own.
        try t.expect(std.mem.indexOf(u8, text, "@zjar_f0(ptr %a0") == null);
    }
}
