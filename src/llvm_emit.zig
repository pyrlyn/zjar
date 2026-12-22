//! Textual LLVM IR for the supported subset.
//!
//! The triple and data layout match `zig clang` from Zig 0.17.1 for
//! `arm64-apple-macosx15.0.0` (plan.md section 12).
//! Arithmetic wraps without `nsw` or `nuw`. Shifts are already masked
//! in the IR. Floating-point instructions carry no fast-math flags: those
//! let LLVM ignore a NaN or the sign of a zero, which Java programs can see.
//!
//! `sdiv` and `srem` are undefined in LLVM for a zero divisor and for
//! `MIN_VALUE / -1`, so neither reaches them. A zero divisor branches to the
//! function's `div0` block, which ends the program as an uncaught
//! `ArithmeticException` would; the verifier refuses exception handlers, so
//! no Java code could catch it. A divisor of -1 divides by 1 instead, and the
//! result is the wrapping negation of the dividend (for `div`) or 0 (for
//! `rem`). Each check splits the block; the part after the last check holds
//! the block's terminator, so phis name that label.

const std = @import("std");
const lower = @import("lower.zig");
const bytecode = @import("bytecode.zig");
const program = @import("program.zig");
const safe = @import("text.zig").safe;

pub const datalayout = "e-m:o-p270:32:32-p271:32:32-p272:64:64-i64:64-i128:128-n32:64-S128-Fn32";
pub const triple = "arm64-apple-macosx15.0.0";
/// The same target in Zig's spelling, for `zig cc`.
pub const zig_target = "aarch64-macos.15.0";

pub fn emit(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    try w.print("target datalayout = \"{s}\"\n", .{datalayout});
    try w.print("target triple = \"{s}\"\n", .{triple});
    try w.writeAll("declare void @zjar_println_int(i32)\ndeclare void @zjar_println_long(i64)\ndeclare void @zjar_println_float(float)\ndeclare void @zjar_println_double(double)\n");
    try w.writeAll("declare void @zjar_uncaught_div_by_zero() noreturn nounwind cold\n");
    try w.writeAll("declare i32 @llvm.fptosi.sat.i32.f64(double)\ndeclare i64 @llvm.fptosi.sat.i64.f64(double)\n");
    try w.writeAll("declare i32 @llvm.fptosi.sat.i32.f32(float)\ndeclare i64 @llvm.fptosi.sat.i64.f32(float)\n\n");
    for (ir.fields, 0..) |f, i| {
        try w.print("; {f}.{f}\n@zjar_s{d} = internal global i{d} {d}\n", .{ safe(f.class_name), safe(f.name), i, @as(u32, 32) * f.ty.slots(), f.bits });
    }
    if (ir.inits.len != 0) try w.writeAll("@zjar_initializing = external global i32\n");
    for (ir.inits, 0..) |init, i| try emitInit(w, i, init);
    for (ir.funcs, 0..) |f, i| try emitFunc(w, ir, i, f);
    // `main` has no parameters here and returns void.
    try w.writeAll("define void @zjar_entry() {\nentry:\n");
    if (ir.main_init) |init| try w.print("  call void @zjar_init{d}()\n", .{init});
    try w.print("  call void @zjar_f{d}()\n  ret void\n}}\n", .{ir.main_func});
}

/// Initializes a class (JVMS 5.5). The mark is set first, so code that the
/// initializer reaches goes on with the class as it is, as in the JVM when
/// the same thread is already initializing it. There is no failed state: an
/// exception ends the program. The runtime reports one that is thrown while
/// `zjar_initializing` is not 0 as an `ExceptionInInitializerError`.
fn emitInit(w: *std.Io.Writer, index: usize, init: program.ClassInit) std.Io.Writer.Error!void {
    try w.print("; initializes {f}\n@zjar_begun{d} = internal global i1 false\n", .{ safe(init.class_name), index });
    try w.print("define internal void @zjar_init{d}() {{\nentry:\n  %begun = load i1, ptr @zjar_begun{d}\n", .{ index, index });
    try w.print("  br i1 %begun, label %done, label %run\nrun:\n  store i1 true, ptr @zjar_begun{d}\n", .{index});
    for (init.before) |other| try w.print("  call void @zjar_init{d}()\n", .{other});
    if (init.clinit) |func| {
        try w.writeAll("  %depth = load i32, ptr @zjar_initializing\n  %deeper = add i32 %depth, 1\n");
        try w.print("  store i32 %deeper, ptr @zjar_initializing\n  call void @zjar_f{d}()\n  store i32 %depth, ptr @zjar_initializing\n", .{func});
    }
    try w.writeAll("  br label %done\ndone:\n  ret void\n}\n\n");
}

fn tyName(ty: ?bytecode.Prim) []const u8 {
    return switch (ty orelse return "void") {
        .int => "i32",
        .long => "i64",
        .double => "double",
        .float => "float",
    };
}

fn isFloating(ty: bytecode.Prim) bool {
    return ty == .float or ty == .double;
}

fn emitFunc(w: *std.Io.Writer, ir: *const lower.Ir, index: usize, f: lower.Func) std.Io.Writer.Error!void {
    // Escaped: a line break in a name would end the comment.
    try w.print("; {f}.{f}{f}\n", .{ safe(f.class_name), safe(f.method_name), safe(f.descriptor) });
    try w.print("define {s} @zjar_f{d}(", .{ tyName(f.result), index });
    for (f.params, 0..) |ty, p| {
        if (p != 0) try w.writeAll(", ");
        try w.print("{s} %a{d}", .{ tyName(ty), p });
    }
    try w.print(") {{\nentry:\n  br label %b{d}\n", .{f.blocks[0].at});
    for (f.blocks, 0..) |b, bi| {
        try w.print("b{d}:\n", .{b.at});
        for (b.phis) |phi| {
            try w.print("  %v{d} = phi {s}", .{ phi.dst, tyName(phi.ty) });
            for (phi.incoming, b.preds, 0..) |inc, pred, i| {
                if (i != 0) try w.writeAll(",");
                try w.writeAll(" [ ");
                try writeVal(w, f, inc orelse 0);
                if (pred == lower.entry_pred) {
                    try w.writeAll(", %entry ]");
                } else {
                    try w.writeAll(", %");
                    try writeExitLabel(w, f.blocks[pred]);
                    try w.writeAll(" ]");
                }
            }
            try w.writeAll("\n");
        }
        for (b.effects) |e| switch (e) {
            .bin => |bin| if (isDivision(e)) {
                try emitDivision(w, f, bin.dst, bin.op == .rem, tyName(bin.ty), bin.lhs, bin.rhs);
            } else {
                try w.print("  %v{d} = {s} {s} ", .{ bin.dst, binName(bin.op, bin.ty), tyName(bin.ty) });
                try writeVal(w, f, bin.lhs);
                try w.writeAll(", ");
                try writeVal(w, f, bin.rhs);
                try w.writeAll("\n");
            },
            .neg => |n| {
                // `0 - x` would give 0.0 for 0.0, where Java gives -0.0.
                const inst: []const u8 = if (isFloating(n.ty)) "fneg" else "sub";
                try w.print("  %v{d} = {s} {s} ", .{ n.dst, inst, tyName(n.ty) });
                if (!isFloating(n.ty)) try w.writeAll("0, ");
                try writeVal(w, f, n.arg);
                try w.writeAll("\n");
            },
            .conv => |c| {
                const from = tyName(c.op.from());
                const to = tyName(c.op.to());
                const inst: []const u8 = switch (c.op) {
                    .i2l => "sext",
                    .l2i => "trunc",
                    .i2d, .l2d, .i2f, .l2f => "sitofp",
                    .f2d => "fpext",
                    // Rounds to nearest, ties to even, as Java does.
                    .d2f => "fptrunc",
                    // `fptosi` is undefined for NaN and out of range; the
                    // saturating intrinsic gives what JVMS 6.5 asks for.
                    .d2i, .d2l, .f2i, .f2l => {
                        const bits: []const u8 = if (c.op.from() == .float) "f32" else "f64";
                        try w.print("  %v{d} = call {s} @llvm.fptosi.sat.{s}.{s}({s} ", .{ c.dst, to, to, bits, from });
                        try writeVal(w, f, c.arg);
                        try w.writeAll(")\n");
                        continue;
                    },
                };
                try w.print("  %v{d} = {s} {s} ", .{ c.dst, inst, from });
                try writeVal(w, f, c.arg);
                try w.print(" to {s}\n", .{to});
            },
            .zext => |z| {
                try w.print("  %v{d} = zext i32 ", .{z.dst});
                try writeVal(w, f, z.arg);
                try w.writeAll(" to i64\n");
            },
            .cmp => |c| {
                // greater - less. Of the two floating-point conditions, the
                // unordered one (`u`) is the one a NaN makes true.
                const greater: []const u8, const less: []const u8 = switch (c.op) {
                    .lcmp => .{ "icmp sgt", "icmp slt" },
                    .dcmpl, .fcmpl => .{ "fcmp ogt", "fcmp ult" },
                    .dcmpg, .fcmpg => .{ "fcmp ugt", "fcmp olt" },
                };
                for ([_][]const u8{ "gt", "lt" }, [_][]const u8{ greater, less }) |cond, inst| {
                    try w.print("  %v{d}.{s} = {s} {s} ", .{ c.dst, cond, inst, tyName(c.op.operand()) });
                    try writeVal(w, f, c.lhs);
                    try w.writeAll(", ");
                    try writeVal(w, f, c.rhs);
                    try w.print("\n  %v{d}.{s}.i32 = zext i1 %v{d}.{s} to i32\n", .{ c.dst, cond, c.dst, cond });
                }
                try w.print("  %v{d} = sub i32 %v{d}.gt.i32, %v{d}.lt.i32\n", .{ c.dst, c.dst, c.dst });
            },
            .call => |c| {
                try w.writeAll("  ");
                if (c.dst) |dst| try w.print("%v{d} = ", .{dst});
                const callee = ir.funcs[c.func];
                try w.print("call {s} @zjar_f{d}(", .{ tyName(callee.result), c.func });
                for (c.args, callee.params, 0..) |arg, ty, ai| {
                    if (ai != 0) try w.writeAll(", ");
                    try w.print("{s} ", .{tyName(ty)});
                    try writeVal(w, f, arg);
                }
                try w.writeAll(")\n");
            },
            .init => |init| try w.print("  call void @zjar_init{d}()\n", .{init}),
            .get_static => |g| try w.print("  %v{d} = load {s}, ptr @zjar_s{d}\n", .{ g.dst, tyName(g.ty), g.field }),
            .put_static => |p| {
                try w.print("  store {s} ", .{tyName(p.ty)});
                try writeVal(w, f, p.arg);
                try w.print(", ptr @zjar_s{d}\n", .{p.field});
            },
            .println => |p| {
                try w.print("  call void @zjar_println_{s}({s} ", .{ @tagName(p.ty), tyName(p.ty) });
                try writeVal(w, f, p.arg);
                try w.writeAll(")\n");
            },
        };
        switch (b.term) {
            .ret => try w.writeAll("  ret void\n"),
            .ret_value => |v| {
                try w.print("  ret {s} ", .{tyName(f.result)});
                try writeVal(w, f, v);
                try w.writeAll("\n");
            },
            .jump => |t| try w.print("  br label %b{d}\n", .{f.blocks[t].at}),
            .branch => |br| {
                try w.print("  %c{d} = icmp {s} i32 ", .{ bi, icmp(br.cond) });
                try writeVal(w, f, br.lhs);
                try w.writeAll(", ");
                if (br.rhs) |rhs| {
                    try writeVal(w, f, rhs);
                } else {
                    try w.writeAll("0");
                }
                try w.print("\n  br i1 %c{d}, label %b{d}, label %b{d}\n", .{
                    bi, f.blocks[br.then_block].at, f.blocks[br.else_block].at,
                });
            },
            .@"switch" => |s| {
                try w.writeAll("  switch i32 ");
                try writeVal(w, f, s.value);
                try w.print(", label %b{d} [\n", .{f.blocks[s.default].at});
                for (s.keys, s.blocks) |key, block| try w.print("    i32 {d}, label %b{d}\n", .{ key, f.blocks[block].at });
                try w.writeAll("  ]\n");
            },
        }
    }
    if (hasDivision(f)) try w.writeAll("div0:\n  call void @zjar_uncaught_div_by_zero()\n  unreachable\n");
    try w.writeAll("}\n\n");
}

fn emitDivision(w: *std.Io.Writer, f: lower.Func, dst: lower.Value, rem: bool, ty: []const u8, lhs: lower.Value, rhs: lower.Value) std.Io.Writer.Error!void {
    try w.print("  %v{d}.zero = icmp eq {s} ", .{ dst, ty });
    try writeVal(w, f, rhs);
    try w.print(", 0\n  br i1 %v{d}.zero, label %div0, label %v{d}.ok\nv{d}.ok:\n", .{ dst, dst, dst });
    try w.print("  %v{d}.m1 = icmp eq {s} ", .{ dst, ty });
    try writeVal(w, f, rhs);
    try w.print(", -1\n  %v{d}.d = select i1 %v{d}.m1, {s} 1, {s} ", .{ dst, dst, ty, ty });
    try writeVal(w, f, rhs);
    try w.print("\n  %v{d}.q = {s} {s} ", .{ dst, if (rem) "srem" else "sdiv", ty });
    try writeVal(w, f, lhs);
    try w.print(", %v{d}.d\n", .{dst});
    if (rem) {
        try w.print("  %v{d} = select i1 %v{d}.m1, {s} 0, {s} %v{d}.q\n", .{ dst, dst, ty, ty, dst });
    } else {
        try w.print("  %v{d}.n = sub {s} 0, %v{d}.q\n", .{ dst, ty, dst });
        try w.print("  %v{d} = select i1 %v{d}.m1, {s} %v{d}.n, {s} %v{d}.q\n", .{ dst, dst, ty, dst, ty, dst });
    }
}

/// An integer division or remainder. Those of floats and doubles are one
/// instruction, `fdiv` or `frem`: they never trap.
fn isDivision(e: lower.Effect) bool {
    return e == .bin and !isFloating(e.bin.ty) and (e.bin.op == .div or e.bin.op == .rem);
}

fn hasDivision(f: lower.Func) bool {
    for (f.blocks) |b| for (b.effects) |e| if (isDivision(e)) return true;
    return false;
}

/// The label of the part of `b` that holds its terminator.
fn writeExitLabel(w: *std.Io.Writer, b: lower.Block) std.Io.Writer.Error!void {
    var i = b.effects.len;
    while (i > 0) {
        i -= 1;
        if (isDivision(b.effects[i])) return w.print("v{d}.ok", .{b.effects[i].bin.dst});
    }
    try w.print("b{d}", .{b.at});
}

fn writeVal(w: *std.Io.Writer, f: lower.Func, id: lower.Value) std.Io.Writer.Error!void {
    switch (f.vals[id]) {
        .param => |p| try w.print("%a{d}", .{p}),
        .iconst => |n| try w.print("{d}", .{n}),
        .lconst => |n| try w.print("{d}", .{n}),
        // LLVM reads 16 hex digits as the bits of a double. Decimal text must
        // be exact and has no spelling for NaN.
        .dconst => |bits| try w.print("0x{X:0>16}", .{bits}),
        // LLVM spells a float constant as a double, which has no room for
        // every NaN of a float. The bits themselves are exact.
        .fconst => |bits| try w.print("bitcast (i32 {d} to float)", .{bits}),
        .inst => try w.print("%v{d}", .{id}),
    }
}

fn binName(op: bytecode.Bin, ty: bytecode.Prim) []const u8 {
    const floating = isFloating(ty);
    return switch (op) {
        .add => if (floating) "fadd" else "add",
        .sub => if (floating) "fsub" else "sub",
        .mul => if (floating) "fmul" else "mul",
        // Integer `div` and `rem` are written by emitDivision, never as one
        // instruction. LLVM `frem` is C `fmod`, as Java's `%` is; it becomes a
        // call of `fmod` or `fmodf`, from Zig's runtime or libSystem.
        .div => if (floating) "fdiv" else unreachable,
        .rem => if (floating) "frem" else unreachable,
        .@"and" => "and",
        .@"or" => "or",
        .xor => "xor",
        .shl => "shl",
        .shr => "ashr",
        .ushr => "lshr",
    };
}

fn icmp(cond: bytecode.Cond) []const u8 {
    return switch (cond) {
        .eq, .icmpeq => "eq",
        .ne, .icmpne => "ne",
        .lt, .icmplt => "slt",
        .ge, .icmpge => "sge",
        .gt, .icmpgt => "sgt",
        .le, .icmple => "sle",
    };
}
