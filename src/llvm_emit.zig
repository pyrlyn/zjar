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
//!
//! An object starts with a pointer to its type and its count, 8 bytes each.
//! In an array the length follows, and the elements start at offset 24. In
//! another object the fields follow (`program.zig` lays them out).
//! `runtime.c` has the same layout as a struct. `@zjar_t` constants are the
//! types of arrays, with the index in `Ir.arrays`, and `@zjar_c` constants the
//! classes, with the index in `Ir.classes`. The functions that count
//! and that check an access are written in LLVM IR next to the program, so
//! that LLVM can put them into the loops that use them.

const std = @import("std");
const lower = @import("lower.zig");
const bytecode = @import("bytecode.zig");
const program = @import("program.zig");
const safe = @import("text.zig").safe;

pub const datalayout = "e-m:o-p270:32:32-p271:32:32-p272:64:64-i64:64-i128:128-n32:64-S128-Fn32";
pub const triple = "arm64-apple-macosx15.0.0";
/// The same target in Zig's spelling, for `zig cc`.
pub const zig_target = "aarch64-macos.15.0";

const object_code =
    \\@zjar_args = internal global { ptr, i64 } { ptr null, i64 4611686018427387904 }
    \\
    \\declare noalias ptr @zjar_new_array(ptr, i32) nounwind
    \\declare noalias ptr @zjar_new_arrays(ptr, i32, ...) nounwind
    \\declare noalias ptr @zjar_new_object(ptr) nounwind
    \\declare void @zjar_free(ptr) nounwind
    \\declare ptr @zjar_load_weak(ptr, ptr) nounwind
    \\declare void @zjar_store_weak(ptr, ptr) nounwind
    \\declare void @zjar_uncaught_null(ptr) noreturn nounwind cold
    \\declare void @zjar_uncaught_index(i32, i32) noreturn nounwind cold
    \\declare void @zjar_uncaught_cast(ptr, ptr) noreturn nounwind cold
    \\declare void @zjar_uncaught_store(ptr) noreturn nounwind cold
    \\
    \\define internal void @zjar_retain(ptr %object) {
    \\  %null = icmp eq ptr %object, null
    \\  br i1 %null, label %done, label %some
    \\some:
    \\  %at = getelementptr i8, ptr %object, i64 8
    \\  %count = load i64, ptr %at
    \\  %more = add i64 %count, 1
    \\  store i64 %more, ptr %at
    \\  br label %done
    \\done:
    \\  ret void
    \\}
    \\
    \\define internal void @zjar_release(ptr %object) {
    \\  %null = icmp eq ptr %object, null
    \\  br i1 %null, label %done, label %some
    \\some:
    \\  %at = getelementptr i8, ptr %object, i64 8
    \\  %count = load i64, ptr %at
    \\  %less = sub i64 %count, 1
    \\  store i64 %less, ptr %at
    \\  %last = icmp eq i64 %less, 0
    \\  br i1 %last, label %free, label %done
    \\free:
    \\  call void @zjar_free(ptr %object)
    \\  br label %done
    \\done:
    \\  ret void
    \\}
    \\
    \\define internal i32 @zjar_length(ptr %array, ptr %message) {
    \\  %null = icmp eq ptr %array, null
    \\  br i1 %null, label %throw, label %some
    \\some:
    \\  %at = getelementptr i8, ptr %array, i64 16
    \\  %length = load i32, ptr %at
    \\  ret i32 %length
    \\throw:
    \\  call void @zjar_uncaught_null(ptr %message)
    \\  unreachable
    \\}
    \\
    \\define internal ptr @zjar_field(ptr %object, i64 %offset, ptr %message) {
    \\  %null = icmp eq ptr %object, null
    \\  br i1 %null, label %throw, label %some
    \\some:
    \\  %at = getelementptr i8, ptr %object, i64 %offset
    \\  ret ptr %at
    \\throw:
    \\  call void @zjar_uncaught_null(ptr %message)
    \\  unreachable
    \\}
    \\
    \\define internal ptr @zjar_element(ptr %array, i32 %index, i64 %size, ptr %message) {
    \\  %length = call i32 @zjar_length(ptr %array, ptr %message)
    \\  %inside = icmp ult i32 %index, %length
    \\  br i1 %inside, label %some, label %throw
    \\some:
    \\  %wide = zext i32 %index to i64
    \\  %offset = mul i64 %wide, %size
    \\  %elements = getelementptr i8, ptr %array, i64 24
    \\  %at = getelementptr i8, ptr %elements, i64 %offset
    \\  ret ptr %at
    \\throw:
    \\  call void @zjar_uncaught_index(i32 %index, i32 %length)
    \\  unreachable
    \\}
    \\
    \\define internal i1 @zjar_is_in(ptr %object, ptr %set) {
    \\  %null = icmp eq ptr %object, null
    \\  br i1 %null, label %no, label %some
    \\no:
    \\  ret i1 false
    \\some:
    \\  %type = load ptr, ptr %object
    \\  %at = getelementptr i8, ptr %type, i64 48
    \\  %number = load i64, ptr %at
    \\  %byte = lshr i64 %number, 3
    \\  %there = getelementptr i8, ptr %set, i64 %byte
    \\  %bits = load i8, ptr %there
    \\  %low = trunc i64 %number to i8
    \\  %bit = and i8 %low, 7
    \\  %moved = lshr i8 %bits, %bit
    \\  %is = trunc i8 %moved to i1
    \\  ret i1 %is
    \\}
    \\
    \\define internal void @zjar_check_store(ptr %array, ptr %object) {
    \\  %type = load ptr, ptr %array
    \\  %at = getelementptr i8, ptr %type, i64 56
    \\  %set = load ptr, ptr %at
    \\  %null = icmp eq ptr %object, null
    \\  %is = call i1 @zjar_is_in(ptr %object, ptr %set)
    \\  %passes = or i1 %null, %is
    \\  br i1 %passes, label %done, label %throw
    \\done:
    \\  ret void
    \\throw:
    \\  call void @zjar_uncaught_store(ptr %object)
    \\  unreachable
    \\}
    \\
    \\
;

pub fn emit(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    try w.print("target datalayout = \"{s}\"\n", .{datalayout});
    try w.print("target triple = \"{s}\"\n", .{triple});
    try w.writeAll("declare void @zjar_println_int(i32)\ndeclare void @zjar_println_long(i64)\ndeclare void @zjar_println_float(float)\ndeclare void @zjar_println_double(double)\n");
    try w.writeAll("declare void @zjar_uncaught_div_by_zero() noreturn nounwind cold\n");
    try w.writeAll("declare i32 @llvm.fptosi.sat.i32.f64(double)\ndeclare i64 @llvm.fptosi.sat.i64.f64(double)\n");
    try w.writeAll("declare i32 @llvm.fptosi.sat.i32.f32(float)\ndeclare i64 @llvm.fptosi.sat.i64.f32(float)\n\n");
    for (ir.fields, 0..) |f, i| {
        try w.print("; {f}.{f}\n@zjar_s{d} = internal global ", .{ safe(f.class_name), safe(f.name), i });
        if (f.ty == .ref) try w.writeAll("ptr null\n") else try w.print("i{d} {d}\n", .{ @as(u32, 32) * f.ty.slots(), f.bits });
    }
    try emitRoots(ir, w);
    try w.writeAll(object_code);
    try emitTypes(ir, w);
    try emitTests(ir, w);
    if (ir.inits.len != 0) try w.writeAll("@zjar_initializing = external global i32\n");
    for (ir.inits, 0..) |init, i| try emitInit(w, i, init);
    for (ir.funcs, 0..) |f, i| try emitFunc(w, i, f);
    // `main` has no parameters here and returns void.
    try w.writeAll("define void @zjar_entry() {\nentry:\n");
    if (ir.main_init) |init| try w.print("  call void @zjar_init{d}()\n", .{init});
    try w.print("  call void @zjar_f{d}()\n  ret void\n}}\n", .{ir.main_func});
}

/// The static fields that hold objects. At `--opt none` the runtime looks
/// from them for objects that were not freed and cannot be reached.
fn emitRoots(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    var n: usize = 0;
    for (ir.fields) |f| n += @intFromBool(f.ty == .ref);
    try w.print("@zjar_root_count = constant i64 {d}\n@zjar_roots = constant [{d} x ptr] [", .{ n, n });
    var first = true;
    for (ir.fields, 0..) |f, i| if (f.ty == .ref) {
        try w.print("{s}ptr @zjar_s{d}", .{ if (first) "" else ", ", i });
        first = false;
    };
    try w.writeAll("]\n\n");
}

/// In a format string.
const type_ty = "{{ ptr, i64, ptr, ptr, i64, ptr, i64, ptr, i64 }}";
/// Its size. The methods of a class follow (`program.Class.table`).
const type_size = 72;

/// The types of the objects that the program makes, as `struct type` in
/// runtime.c, and those that they lead to.
fn emitTypes(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    // Casts see it in an `Object`. It is of no class of the JAR.
    try w.writeAll("@zjar_on = private constant [20 x i8] c\"java/io/PrintStream\\00\"\n");
    try w.print("@zjar_ot = private constant {{ ptr, [{d} x i8] }} {{ ptr @zjar_on, [{d} x i8] zeroinitializer }}, align 8\n", .{ type_size - 8, type_size - 8 });
    try w.writeAll("@zjar_out = internal global { ptr, i64 } { ptr @zjar_ot, i64 4611686018427387904 }\n");
    for (ir.classes, 0..) |class, i| {
        try w.print("@zjar_cn{d} = private constant [{d} x i8] ", .{ i, class.name.len + 1 });
        try writeText(w, class.name);
        try w.print("@zjar_cr{d} = private constant [{d} x i32] [", .{ i, class.references.len + class.weak.len });
        for ([_][]const u32{ class.references, class.weak }, 0..) |offsets, list| for (offsets, 0..) |offset, n| {
            const first = n == 0 and (list == 0 or class.references.len == 0);
            try w.print("{s}i32 {d}", .{ if (first) "" else ", ", offset });
        };
        try w.print("]\n@zjar_c{d} = internal constant {{ " ++ type_ty ++ ", [{d} x ptr] }} {{ " ++ type_ty ++ " {{ ptr @zjar_cn{d}, i64 {d}, ptr null, ptr ", .{ i, class.table.len, i, class.size });
        if (class.super) |super| try w.print("@zjar_c{d}", .{super}) else try w.writeAll("null");
        try w.print(", i64 {d}, ptr @zjar_cr{d}, i64 {d}, ptr null, i64 {d} }}, [{d} x ptr] [", .{ class.references.len, i, i, class.weak.len, class.table.len });
        for (class.table, 0..) |func, n| {
            if (n != 0) try w.writeAll(", ");
            if (func) |at| try w.print("ptr @zjar_f{d}", .{at}) else try w.writeAll("ptr null");
        }
        try w.writeAll("] }\n");
    }
    for (ir.arrays, 0..) |array, i| {
        const elem = bytecode.Elem.ofArray(array.name).?;
        try w.print("@zjar_tn{d} = private constant [{d} x i8] ", .{ i, array.name.len + 1 });
        try writeText(w, array.name);
        try w.print("@zjar_t{d} = internal constant " ++ type_ty ++ " {{ ptr @zjar_tn{d}, i64 {d}, ptr ", .{ i, i, elem.size() });
        if (array.component) |component| try w.print("@zjar_t{d}", .{component}) else try w.writeAll("null");
        try w.print(", ptr null, i64 0, ptr null, i64 {d}, ptr ", .{ir.classes.len + i});
        if (array.holds) |check| try w.print("@zjar_xs{d}", .{check}) else try w.writeAll("null");
        try w.writeAll(", i64 0 }\n");
    }
    for (ir.weak, 0..) |name, i| {
        try w.print("@zjar_w{d} = private constant [{d} x i8] ", .{ i, name.len + 1 });
        try writeText(w, name);
    }
    try w.writeAll("\n");
}

/// The checks of `checkcast` and `instanceof`. The number of a class is its
/// bit in the set of those that pass. An array has the number of
/// `java/lang/Object`, whose bit is never set.
fn emitTests(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    for (ir.tests, 0..) |t, i| {
        try w.print("@zjar_xn{d} = private constant [{d} x i8] ", .{ i, t.name.len + 1 });
        try writeText(w, t.name);
        const bytes = (ir.classes.len + ir.arrays.len + 7) / 8;
        try w.print("@zjar_xs{d} = private constant [{d} x i8] [", .{ i, bytes });
        var rest = t.types;
        for (0..bytes) |byte| {
            var bits: u8 = 0;
            while (rest.len != 0 and rest[0] / 8 == byte) : (rest = rest[1..]) bits |= @as(u8, 1) << @intCast(rest[0] % 8);
            try w.print("{s}i8 {d}", .{ if (byte == 0) "" else ", ", bits });
        }
        try w.print(
            \\]
            \\define internal void @zjar_cast{d}(ptr %object) {{
            \\  %null = icmp eq ptr %object, null
            \\  %is = call i1 @zjar_is_in(ptr %object, ptr @zjar_xs{d})
            \\  %passes = or i1 %null, %is
            \\  br i1 %passes, label %done, label %throw
            \\done:
            \\  ret void
            \\throw:
            \\  call void @zjar_uncaught_cast(ptr %object, ptr @zjar_xn{d})
            \\  unreachable
            \\}}
            \\
            \\
        , .{ i, i, i });
    }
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
        .ref => "ptr",
    };
}

const Layout = struct {
    ty: []const u8,
    /// How an element narrower than an int becomes one.
    widen: ?[]const u8 = null,
};

fn layout(elem: bytecode.Elem) Layout {
    return switch (elem) {
        .boolean, .byte => .{ .ty = "i8", .widen = "sext" },
        .char => .{ .ty = "i16", .widen = "zext" },
        .short => .{ .ty = "i16", .widen = "sext" },
        else => .{ .ty = tyName(elem.prim()) },
    };
}

fn isFloating(ty: bytecode.Prim) bool {
    return ty == .float or ty == .double;
}

fn emitFunc(w: *std.Io.Writer, index: usize, f: lower.Func) std.Io.Writer.Error!void {
    // Escaped: a line break in a name would end the comment.
    try w.print("; {f}.{f}{f}\n", .{ safe(f.class_name), safe(f.method_name), safe(f.descriptor) });
    try w.print("define {s} @zjar_f{d}(", .{ tyName(f.result), index });
    for (f.params, 0..) |ty, p| {
        if (p != 0) try w.writeAll(", ");
        try w.print("{s} %a{d}", .{ tyName(ty), p });
    }
    try w.writeAll(") {\nentry:\n");
    for (f.unused_params) |v| try emitCount(w, f, "release", v);
    try w.print("  br label %b{d}\n", .{f.blocks[0].at});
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
                if (c.message) |message| try emitField(w, f, index, .{ .object = c.args[0], .offset = 0, .message = message });
                if (c.target == .slot) {
                    const n = c.message.?;
                    try w.print("  %e{d}.type = load ptr, ptr %e{d}\n", .{ n, n });
                    try w.print("  %e{d}.at = getelementptr i8, ptr %e{d}.type, i64 {d}\n", .{ n, n, type_size + 8 * c.target.slot });
                    try w.print("  %e{d}.code = load ptr, ptr %e{d}.at\n", .{ n, n });
                }
                try w.writeAll("  ");
                if (c.dst) |dst| try w.print("%v{d} = ", .{dst});
                try w.print("call {s} ", .{tyName(c.result)});
                switch (c.target) {
                    .func => |func| try w.print("@zjar_f{d}(", .{func}),
                    .slot => try w.print("%e{d}.code(", .{c.message.?}),
                }
                for (c.args, c.types, 0..) |arg, ty, ai| {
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
            .retain => |v| try emitCount(w, f, "retain", v),
            .release => |v| try emitCount(w, f, "release", v),
            .same => |s| {
                try w.print("  %v{d}.bit = icmp eq ptr ", .{s.dst});
                try writeVal(w, f, s.lhs);
                try w.writeAll(", ");
                if (s.rhs) |rhs| try writeVal(w, f, rhs) else try w.writeAll("null");
                try w.print("\n  %v{d} = zext i1 %v{d}.bit to i32\n", .{ s.dst, s.dst });
            },
            .new_array => |n| {
                try w.print("  %v{d} = call ptr ", .{n.dst});
                if (n.sizes.len > 1) try w.writeAll("(ptr, i32, ...) @zjar_new_arrays") else try w.writeAll("@zjar_new_array");
                try w.print("(ptr @zjar_t{d}", .{n.type});
                if (n.sizes.len > 1) try w.print(", i32 {d}", .{n.sizes.len});
                for (n.sizes) |size| {
                    try w.writeAll(", i32 ");
                    try writeVal(w, f, size);
                }
                try w.writeAll(")\n");
            },
            .array_length => |a| {
                try w.print("  %v{d} = call i32 @zjar_length(ptr ", .{a.dst});
                try writeVal(w, f, a.array);
                try w.print(", ptr @zjar_m{d}_{d})\n", .{ index, a.message });
            },
            .new_object => |n| try w.print("  %v{d} = call ptr @zjar_new_object(ptr @zjar_c{d})\n", .{ n.dst, n.class }),
            .check_cast => |c| {
                try w.print("  call void @zjar_cast{d}(ptr ", .{c.index});
                try writeVal(w, f, c.object);
                try w.writeAll(")\n");
            },
            .instance_of => |c| {
                try w.print("  %v{d}.bit = call i1 @zjar_is_in(ptr ", .{c.dst});
                try writeVal(w, f, c.object);
                try w.print(", ptr @zjar_xs{d})\n", .{c.index});
                try w.print("  %v{d} = zext i1 %v{d}.bit to i32\n", .{ c.dst, c.dst });
            },
            .array_load => |a| {
                try emitElement(w, f, index, a);
                try emitLoad(w, a);
            },
            .field_load => |a| {
                try emitField(w, f, index, a);
                try emitLoad(w, a);
            },
            .array_store => |a| {
                try emitElement(w, f, index, a);
                if (a.check) {
                    try w.writeAll("  call void @zjar_check_store(ptr ");
                    try writeVal(w, f, a.array);
                    try w.writeAll(", ptr ");
                    try writeVal(w, f, a.arg);
                    try w.writeAll(")\n");
                }
                try emitStore(w, f, a);
            },
            .field_store => |a| {
                try emitField(w, f, index, a);
                try emitStore(w, f, a);
            },
            .weak_load => |a| {
                try emitField(w, f, index, a);
                try w.print("  %v{d} = call ptr @zjar_load_weak(ptr %e{d}, ptr @zjar_w{d})\n", .{ a.dst, a.message, a.field });
            },
            .weak_store => |a| {
                try emitField(w, f, index, a);
                try w.print("  call void @zjar_store_weak(ptr %e{d}, ptr ", .{a.message});
                try writeVal(w, f, a.arg);
                try w.writeAll(")\n");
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
    for (f.messages, 0..) |text, i| {
        try w.print("@zjar_m{d}_{d} = private constant [{d} x i8] ", .{ index, i, text.len + 1 });
        try writeText(w, text);
    }
}

/// A constant with these bytes and a 0, and the end of the line.
fn writeText(w: *std.Io.Writer, text: []const u8) std.Io.Writer.Error!void {
    try w.writeAll("c\"");
    for (text) |c| switch (c) {
        ' ', '!', '#'...'[', ']'...'~' => try w.writeByte(c),
        else => try w.print("\\{X:0>2}", .{c}),
    };
    try w.writeAll("\\00\"\n");
}

fn emitCount(w: *std.Io.Writer, f: lower.Func, what: []const u8, v: lower.Value) std.Io.Writer.Error!void {
    try w.print("  call void @zjar_{s}(ptr ", .{what});
    try writeVal(w, f, v);
    try w.writeAll(")\n");
}

/// The address of an element, `%eN` for the message N.
fn emitElement(w: *std.Io.Writer, f: lower.Func, index: usize, access: anytype) std.Io.Writer.Error!void {
    try w.print("  %e{d} = call ptr @zjar_element(ptr ", .{access.message});
    try writeVal(w, f, access.array);
    try w.writeAll(", i32 ");
    try writeVal(w, f, access.index);
    try w.print(", i64 {d}, ptr @zjar_m{d}_{d})\n", .{ access.elem.size(), index, access.message });
}

/// The same for a field.
fn emitField(w: *std.Io.Writer, f: lower.Func, index: usize, access: anytype) std.Io.Writer.Error!void {
    try w.print("  %e{d} = call ptr @zjar_field(ptr ", .{access.message});
    try writeVal(w, f, access.object);
    try w.print(", i64 {d}, ptr @zjar_m{d}_{d})\n", .{ access.offset, index, access.message });
}

/// Reads what is at `%eN`.
fn emitLoad(w: *std.Io.Writer, a: anytype) std.Io.Writer.Error!void {
    const l = layout(a.elem);
    try w.print("  %v{d}{s} = load {s}, ptr %e{d}\n", .{ a.dst, if (l.widen == null) "" else ".narrow", l.ty, a.message });
    if (l.widen) |widen| try w.print("  %v{d} = {s} {s} %v{d}.narrow to i32\n", .{ a.dst, widen, l.ty, a.dst });
}

fn emitStore(w: *std.Io.Writer, f: lower.Func, a: anytype) std.Io.Writer.Error!void {
    const l = layout(a.elem);
    if (a.old) |old| try w.print("  %v{d} = load {s}, ptr %e{d}\n", .{ old, l.ty, a.message });
    if (l.widen != null) {
        try w.print("  %e{d}.narrow = trunc i32 ", .{a.message});
        try writeVal(w, f, a.arg);
        try w.print(" to {s}\n  store {s} %e{d}.narrow", .{ l.ty, l.ty, a.message });
    } else {
        try w.print("  store {s} ", .{l.ty});
        try writeVal(w, f, a.arg);
    }
    try w.print(", ptr %e{d}\n", .{a.message});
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
        .null => try w.writeAll("null"),
        .stand_in => |what| try w.print("@zjar_{t}", .{what}),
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
        // `lower` compares references before it branches.
        .isnull, .notnull, .acmpeq, .acmpne => unreachable,
    };
}
