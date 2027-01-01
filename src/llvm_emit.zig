//! Textual LLVM IR for the supported subset.
//!
//! The triple and data layout match `zig clang` from Zig 0.17.1 for
//! `arm64-apple-macosx15.0.0` (plan.md section 12).
//! Arithmetic wraps without `nsw` or `nuw`. Shifts are already masked
//! in the IR. Floating-point instructions carry no fast-math flags: those
//! let LLVM ignore a NaN or the sign of a zero, which Java programs can see.
//!
//! `sdiv` and `srem` are undefined in LLVM for a zero divisor and for
//! `MIN_VALUE / -1`, so neither reaches them. A zero divisor throws. A divisor
//! of -1 divides by 1 instead, and the result is the wrapping negation of the
//! dividend (for `div`) or 0 (for `rem`).
//!
//! Each check for something to throw splits its block. A failed check N of the
//! block `bM` goes to `bM.fN`, which makes the exception `%bM.xN` and jumps to
//! the block that `lower` chose for it. The code goes on in `bM.kN`, and the
//! last of these holds the block's terminator, so phis name that label.
//!
//! No landing pads: if the program can catch an exception, each function
//! returns one, or null, next to its result, and the caller checks it. Else a
//! function returns only its result, and an exception ends the program.
//!
//! Each call that can lead to a new exception has an operand bundle that names
//! the method and the line, or an empty one in code that stack traces leave out.
//! It adds no instructions. LLVM joins the bundles of calls that it inlines,
//! but only if the inner one has one too, and writes them all, by return
//! address, into the section `__llvm_stackmaps`, which runtime.c reads. The
//! functions keep frame pointers for that.
//!
//! An object starts with a pointer to its type and its count, 8 bytes each.
//! In an array the length follows, and the elements start at offset 24. In
//! another object the fields follow (`program.zig` lays them out).
//! `runtime.c` has the same layout as a struct. Loads and stores say with `!tbaa`
//! which of these they are for: what is in one of them never changes one of the
//! others, such as a count the length of an array. Those without it can be any. `@zjar_t` constants are the
//! types of arrays, with the index in `Ir.arrays`, and `@zjar_c` constants the
//! classes, with the index in `Ir.classes`. The functions that count
//! and that check an access are written in LLVM IR next to the program, so
//! that LLVM can put them into the loops that use them.

const std = @import("std");
const lower = @import("lower.zig");
const classfile = @import("classfile.zig");
const bytecode = @import("bytecode.zig");
const program = @import("program.zig");
const library = @import("library.zig");
const debug = @import("debug.zig");
const safe = @import("text.zig").safe;

pub const datalayout = "e-m:o-p270:32:32-p271:32:32-p272:64:64-i64:64-i128:128-n32:64-S128-Fn32";
pub const triple = "arm64-apple-macosx15.0.0";
/// The same target in Zig's spelling, for `zig cc`.
pub const zig_target = "aarch64-macos.15.0";

/// What memory is for (`!tbaa`), by the name of the type node. A field is known
/// by its offset, as no two fields of an object have the same.
const Memory = union(enum) {
    element: []const u8,
    static: []const u8,
    field: struct { u32, []const u8 },

    pub fn format(m: Memory, w: *std.Io.Writer) std.Io.Writer.Error!void {
        try w.writeAll(", !tbaa !{");
        for (0..2) |_| {
            try w.print("!{{!\"{t}", .{m});
            switch (m) {
                .element, .static => |ty| try w.print(" {s}", .{ty}),
                .field => |f| try w.print(" {d} {s}", .{ f[0], f[1] }),
            }
            try w.writeAll("\", !2}, ");
        }
        try w.writeAll("i64 0}");
    }
};

const object_code =
    \\
    \\declare noalias nonnull ptr @zjar_new_array(ptr, i32) #1
    \\declare noalias nonnull ptr @zjar_new_arrays(ptr, i32, ...) nounwind
    \\declare noalias nonnull ptr @zjar_new_object(ptr) #1
    \\declare noalias nonnull ptr @zjar_arguments(ptr) nounwind
    \\declare void @zjar_free(ptr) nounwind
    \\declare void @zjar_no_circle(ptr, ptr) nounwind
    \\declare void @zjar_reflects() nounwind
    \\declare ptr @zjar_load_weak(ptr, ptr) nounwind
    \\declare void @zjar_store_weak(ptr, ptr) nounwind
    \\declare ptr @zjar_load_referent(ptr) nounwind
    \\declare void @zjar_store_referent(ptr, ptr) nounwind
    \\declare void @zjar_uncaught(ptr) noreturn nounwind cold
    \\declare void @zjar_reported(ptr) noreturn nounwind cold
    \\declare ptr @zjar_throw_div_by_zero() nounwind cold
    \\declare ptr @zjar_throw_null(ptr) nounwind cold
    \\declare ptr @zjar_throw_element(ptr, i32, ptr) nounwind cold
    \\declare ptr @zjar_throw_size(i32) nounwind cold
    \\declare ptr @zjar_throw_cast(ptr, ptr) nounwind cold
    \\declare ptr @zjar_throw_store(ptr) nounwind cold
    \\declare ptr @zjar_throw_char_at(ptr, i32) nounwind cold
    \\declare ptr @zjar_throw_compare(ptr, ptr) nounwind cold
    \\declare ptr @zjar_throw_concat(ptr, ptr) nounwind cold
    \\declare ptr @zjar_throw_no_value(ptr) nounwind cold
    \\declare ptr @zjar_throw_no_buffer(ptr) nounwind cold
    \\declare ptr @zjar_throw_no_text(ptr) nounwind cold
    \\declare ptr @zjar_throw_missing(ptr, ptr) nounwind cold
    \\declare ptr @zjar_throw_range(i32, i32, i32) nounwind cold
    \\declare ptr @zjar_throw_part(i32, i32, i32) nounwind cold
    \\declare ptr @zjar_throw_join(ptr, ptr) nounwind cold
    \\declare ptr @zjar_throw_start(i32, i32, i32) nounwind cold
    \\declare ptr @zjar_throw_place(i32, i32) nounwind cold
    \\declare ptr @zjar_throw_at(i32, i32) nounwind cold
    \\declare ptr @zjar_throw_index(ptr, i32) nounwind cold
    \\declare ptr @zjar_throw_not_locked(ptr) nounwind cold
    \\declare ptr @zjar_throw_too_deep() nounwind cold
    \\@zjar_stack_limit = external global i64
    \\declare i64 @llvm.read_register.i64(metadata)
    \\!0 = !{!"sp"}
    \\; Of the kinds of memory (`Memory`): all, and the count, the type, the length
    \\; and the characters of an object.
    \\!2 = !{!"zjar"}
    \\!3 = !{!{!"count", !2}, !{!"count", !2}, i64 0}
    \\!4 = !{!{!"type", !2}, !{!"type", !2}, i64 0}
    \\!5 = !{!{!"length", !2}, !{!"length", !2}, i64 0}
    \\!6 = !{!{!"element i16", !2}, !{!"element i16", !2}, i64 0}
    \\; An object keeps its type (`!invariant.group`).
    \\!7 = !{}
    \\define internal i1 @zjar_is_deep() {
    \\  %pointer = call i64 @llvm.read_register.i64(metadata !0)
    \\  %limit = load i64, ptr @zjar_stack_limit
    \\  %is = icmp ult i64 %pointer, %limit
    \\  ret i1 %is
    \\}
    \\declare ptr @zjar_throw_slice(i32, i32, i32) nounwind cold
    \\declare ptr @zjar_throw_copy(ptr, i32, ptr, i32, i32) nounwind cold
    \\declare ptr @zjar_throw_copy_start(ptr, i32, i32) nounwind cold
    \\declare zeroext i1 @zjar_cannot_copy(ptr, i32, ptr, i32, i32) nounwind
    \\declare zeroext i1 @zjar_has_no_start(ptr, i32, i32) nounwind
    \\declare zeroext i1 @zjar_is_not_locked(ptr) nounwind
    \\declare void @zjar_lock(ptr) nounwind
    \\declare void @zjar_unlock(ptr) nounwind
    \\declare zeroext i1 @zjar_joins_null(ptr, ptr) nounwind
    \\declare zeroext i1 @zjar_is_no_index(i32, i32) nounwind
    \\
    \\; What these write is there already. It tells LLVM the type, so that it knows
    \\; which methods calls find, and the count. All else is 0, says `zeroed`.
    \\define internal noalias nonnull ptr @zjar_make_object(ptr %type) {
    \\  %object = call ptr @zjar_new_object(ptr %type)
    \\  store ptr %type, ptr %object, !tbaa !4, !invariant.group !7
    \\  %at = getelementptr i8, ptr %object, i64 8
    \\  store i64 1, ptr %at, !tbaa !3
    \\  ret ptr %object
    \\}
    \\
    \\define internal noalias nonnull ptr @zjar_make_array(ptr %type, i32 %length) {
    \\  %array = call ptr @zjar_new_array(ptr %type, i32 %length)
    \\  store ptr %type, ptr %array, !tbaa !4, !invariant.group !7
    \\  %at = getelementptr i8, ptr %array, i64 8
    \\  store i64 1, ptr %at, !tbaa !3
    \\  %size = getelementptr i8, ptr %array, i64 16
    \\  store i32 %length, ptr %size, !tbaa !5
    \\  ret ptr %array
    \\}
    \\
    \\define internal void @zjar_retain(ptr %object) {
    \\  %null = icmp eq ptr %object, null
    \\  br i1 %null, label %done, label %some
    \\some:
    \\  %at = getelementptr i8, ptr %object, i64 8
    \\  %count = load i64, ptr %at, !tbaa !3
    \\  %more = add i64 %count, 1
    \\  store i64 %more, ptr %at, !tbaa !3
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
    \\  %count = load i64, ptr %at, !tbaa !3
    \\  %less = sub i64 %count, 1
    \\  store i64 %less, ptr %at, !tbaa !3
    \\  %last = icmp eq i64 %less, 0
    \\  br i1 %last, label %free, label %done
    \\free:
    \\  call void @zjar_free(ptr %object)
    \\  br label %done
    \\done:
    \\  ret void
    \\}
    \\
    \\; Never negative: that lets LLVM drop a check of an index that a loop has tested.
    \\define internal i32 @zjar_length(ptr %array) {
    \\  %at = getelementptr i8, ptr %array, i64 16
    \\  %length = load i32, ptr %at, !range !{i32 0, i32 -2147483648}, !tbaa !5
    \\  ret i32 %length
    \\}
    \\
    \\; Two comparisons: LLVM makes one of them if it needs both, and drops more of
    \\; them than of one without a sign, such as those of a loop that counts down.
    \\define internal i1 @zjar_has_no(ptr %array, i32 %index) {
    \\  %null = icmp eq ptr %array, null
    \\  br i1 %null, label %none, label %some
    \\some:
    \\  %length = call i32 @zjar_length(ptr %array)
    \\  %below = icmp slt i32 %index, 0
    \\  %above = icmp sge i32 %index, %length
    \\  %outside = select i1 %below, i1 true, i1 %above
    \\  ret i1 %outside
    \\none:
    \\  ret i1 true
    \\}
    \\
    \\define internal ptr @zjar_element(ptr %array, i32 %index, i64 %size) {
    \\  %wide = zext i32 %index to i64
    \\  %offset = mul i64 %wide, %size
    \\  %elements = getelementptr i8, ptr %array, i64 24
    \\  %at = getelementptr i8, ptr %elements, i64 %offset
    \\  ret ptr %at
    \\}
    \\
    \\define internal i32 @zjar_is_empty(ptr %string) {
    \\  %length = call i32 @zjar_length(ptr %string)
    \\  %is = icmp eq i32 %length, 0
    \\  %result = zext i1 %is to i32
    \\  ret i32 %result
    \\}
    \\
    \\define internal i32 @zjar_char_at(ptr %string, i32 %index) {
    \\  %at = call ptr @zjar_element(ptr %string, i32 %index, i64 2)
    \\  %unit = load i16, ptr %at, !tbaa !6
    \\  %result = zext i16 %unit to i32
    \\  ret i32 %result
    \\}
    \\
    \\define internal i1 @zjar_is_null(ptr %argument) {
    \\  %null = icmp eq ptr %argument, null
    \\  ret i1 %null
    \\}
    \\
    \\define internal i1 @zjar_is_nothing(ptr %argument, ptr %text) {
    \\  %null = icmp eq ptr %argument, null
    \\  ret i1 %null
    \\}
    \\
    \\define internal i1 @zjar_is_no_range(i32 %begin, i32 %end, i32 %length) {
    \\  %late = icmp ugt i32 %begin, %end
    \\  %long = icmp ugt i32 %end, %length
    \\  %no = or i1 %late, %long
    \\  ret i1 %no
    \\}
    \\
    \\define internal i1 @zjar_is_no_part(i32 %offset, i32 %count, i32 %length) {
    \\  %most = sub i32 %length, %count
    \\  %long = icmp ugt i32 %count, %length
    \\  %late = icmp ugt i32 %offset, %most
    \\  %no = or i1 %long, %late
    \\  ret i1 %no
    \\}
    \\
    \\define internal i1 @zjar_is_negative(i32 %size) {
    \\  %is = icmp slt i32 %size, 0
    \\  ret i1 %is
    \\}
    \\
    \\define internal i1 @zjar_is_no_place(i32 %offset, i32 %length) {
    \\  %late = icmp ugt i32 %offset, %length
    \\  ret i1 %late
    \\}
    \\
    \\; `struct builder` of runtime.c.
    \\define internal i32 @zjar_builder_length(ptr %builder) {
    \\  %at = getelementptr i8, ptr %builder, i64 24
    \\  %count = load i32, ptr %at, !range !{i32 0, i32 -2147483648}
    \\  ret i32 %count
    \\}
    \\
    \\define internal i1 @zjar_builder_has_no(ptr %builder, i32 %index) {
    \\  %count = call i32 @zjar_builder_length(ptr %builder)
    \\  %outside = icmp uge i32 %index, %count
    \\  ret i1 %outside
    \\}
    \\
    \\define internal i32 @zjar_builder_char_at(ptr %builder, i32 %index) {
    \\  %at = getelementptr i8, ptr %builder, i64 16
    \\  %units = load ptr, ptr %at
    \\  %unit = call i32 @zjar_char_at(ptr %units, i32 %index)
    \\  ret i32 %unit
    \\}
    \\
    \\define internal void @zjar_builder_set(ptr %builder, i32 %index, i32 %character) {
    \\  %from = getelementptr i8, ptr %builder, i64 16
    \\  %units = load ptr, ptr %from
    \\  %at = call ptr @zjar_element(ptr %units, i32 %index, i64 2)
    \\  %unit = trunc i32 %character to i16
    \\  store i16 %unit, ptr %at, !tbaa !6
    \\  ret void
    \\}
    \\
    \\define internal i1 @zjar_is_not_there(ptr %this, ptr %argument) {
    \\  %null = icmp eq ptr %argument, null
    \\  ret i1 %null
    \\}
    \\
    \\define internal i1 @zjar_is_in(ptr %object, ptr %set) {
    \\  %null = icmp eq ptr %object, null
    \\  br i1 %null, label %no, label %some
    \\no:
    \\  ret i1 false
    \\some:
    \\  %type = load ptr, ptr %object, !tbaa !4, !invariant.group !7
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
    \\define internal ptr @zjar_class_of(ptr %object) {
    \\  %type = load ptr, ptr %object, !tbaa !4, !invariant.group !7
    \\  %at = getelementptr i8, ptr %type, i64 72
    \\  %class = load ptr, ptr %at
    \\  call void @zjar_retain(ptr %class)
    \\  ret ptr %class
    \\}
    \\
    \\define internal i32 @zjar_is_instance(ptr %class, ptr %object) {
    \\  %at = getelementptr i8, ptr %class, i64 72
    \\  %set = load ptr, ptr %at
    \\  %primitive = icmp eq ptr %set, null
    \\  br i1 %primitive, label %no, label %look
    \\no:
    \\  ret i32 0
    \\look:
    \\  %is = call i1 @zjar_is_in(ptr %object, ptr %set)
    \\  %result = zext i1 %is to i32
    \\  ret i32 %result
    \\}
    \\
    \\define internal i1 @zjar_cannot_cast(ptr %object, ptr %set) {
    \\  %null = icmp eq ptr %object, null
    \\  %is = call i1 @zjar_is_in(ptr %object, ptr %set)
    \\  %passes = or i1 %null, %is
    \\  %fails = xor i1 %passes, true
    \\  ret i1 %fails
    \\}
    \\
    \\define internal i1 @zjar_cannot_store(ptr %array, ptr %object) {
    \\  %type = load ptr, ptr %array, !tbaa !4, !invariant.group !7
    \\  %at = getelementptr i8, ptr %type, i64 56
    \\  %set = load ptr, ptr %at
    \\  %fails = call i1 @zjar_cannot_cast(ptr %object, ptr %set)
    \\  ret i1 %fails
    \\}
    \\
    \\
;

pub fn emit(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    try w.print("target datalayout = \"{s}\"\n", .{datalayout});
    try w.print("target triple = \"{s}\"\n", .{triple});
    // Where LLVM puts the section of the records. Its name has no underscore
    // before it, and the linker keeps the section only if something uses it.
    try w.writeAll("@\"\\01__LLVM_StackMaps\" = external hidden global i8\n@zjar_maps = constant ptr @\"\\01__LLVM_StackMaps\"\n");
    for (std.enums.values(bytecode.Text.Kind)) |kind| try w.print("declare void @zjar_text_{s}({s}) nounwind\n", .{ @tagName(kind), tyName(kind.prim()) });
    try w.writeAll("declare noalias nonnull ptr @zjar_text_end() nounwind\n");
    for ([_][]const u8{ "add", "sub", "mul" }) |op| for ([_][]const u8{ "i32", "i64" }, [_][]const u8{ "integer", "long" }) |ty, kind| try w.print(
        \\declare {{{1s}, i1}} @llvm.s{0s}.with.overflow.{1s}({1s}, {1s})
        \\define internal i32 @zjar_{0s}_overflows_{2s}({1s} %a, {1s} %b) {{
        \\  %both = call {{{1s}, i1}} @llvm.s{0s}.with.overflow.{1s}({1s} %a, {1s} %b)
        \\  %over = extractvalue {{{1s}, i1}} %both, 1
        \\  %result = zext i1 %over to i32
        \\  ret i32 %result
        \\}}
        \\
    , .{ op, ty, kind });
    try w.writeAll("declare i32 @llvm.fptosi.sat.i32.f64(double)\ndeclare i64 @llvm.fptosi.sat.i64.f64(double)\n");
    try w.writeAll("declare i32 @llvm.fptosi.sat.i32.f32(float)\ndeclare i64 @llvm.fptosi.sat.i64.f32(float)\n\n");
    for (ir.fields, 0..) |f, i| {
        try w.print("; {f}.{f}\n@zjar_s{d} = internal global ", .{ safe(f.class_name), safe(f.name), i });
        if (f.string) |string| try w.print("ptr @zjar_l{d}\n", .{string}) else if (f.ty == .ref) try w.writeAll("ptr null\n") else try w.print("i{d} {d}\n", .{ @as(u32, 32) * f.ty.slots(), f.bits });
    }
    if (ir.threads) |threads| {
        try w.writeAll(poll_code);
        try w.print("define ptr @zjar_thread_enter(ptr %thread) #0 {{\n  %thrown = call ptr @zjar_f{d}(ptr %thread) [ \"deopt\"() ]\n  ret ptr %thrown\n}}\n\n", .{threads.enter});
    }
    try emitRoots(ir, w);
    try w.writeAll(object_code);
    try emitTypes(ir, w);
    try emitStrings(ir, w);
    try emitClassObjects(ir, w);
    try emitPackages(ir, w);
    try emitTests(ir, w);
    try w.print("@zjar_thrown_types = constant [{d} x ptr] [", .{ir.thrown.len});
    for (ir.thrown, 0..) |class, i| {
        if (i != 0) try w.writeAll(", ");
        if (class) |at| try w.print("ptr @zjar_c{d}", .{at}) else try w.writeAll("ptr null");
    }
    try w.writeAll("]\n@zjar_string_type = constant ptr ");
    if (ir.args) |args| try w.print("@zjar_c{d}\n\n", .{args.string}) else try w.writeAll("null\n\n");
    if (ir.inits.len != 0) {
        if (ir.catches) {
            try w.writeAll("declare ptr @zjar_failed(ptr, ptr) nounwind cold\ndeclare ptr @zjar_throw_no_class(ptr, ptr) nounwind cold\n");
        } else try w.writeAll("@zjar_initializing = external global i32\n");
    }
    for (ir.inits, 0..) |init, i| if (ir.threads != null) try emitSharedInit(w, i, init) else if (ir.catches) try emitCatchingInit(w, i, init) else try emitInit(w, i, init);
    try emitFrames(ir, w);
    var frames: usize = 0;
    for (ir.funcs, 0..) |f, i| if (f.written) |written| try emitWritten(ir, w, i, written) else {
        try emitFunc(w, ir, i, if (f.trace == null) null else frames);
        frames += @intFromBool(f.trace != null);
    };
    for (ir.selectors) |selector| if (selector.target == .either) try emitEither(w, ir, selector.target.either);
    // `main` has no result.
    try w.writeAll("define void @zjar_entry() #0 {\nentry:\n");
    if (ir.args) |args| try w.print("  %args = call ptr @zjar_arguments(ptr @zjar_t{d}) [ \"deopt\"() ]\n", .{args.array});
    const args = if (ir.args != null) "ptr %args" else "";
    if (ir.catches) {
        if (ir.main_init) |init| try w.print("  %failed = call ptr @zjar_init{d}() [ \"deopt\"() ]\n  %fails = icmp ne ptr %failed, null\n  br i1 %fails, label %uncaught, label %run\nrun:\n", .{init});
        try w.print("  %thrown = call ptr @zjar_f0({s}) [ \"deopt\"() ]\n  %throws = icmp ne ptr %thrown, null\n  br i1 %throws, label %uncaught, label %done\nuncaught:\n  %exception = phi ptr ", .{args});
        if (ir.main_init != null) try w.writeAll("[ %failed, %entry ], [ %thrown, %run ]") else try w.writeAll("[ %thrown, %entry ]");
        if (ir.report) |func|
            try w.print("\n  %failure = call ptr @zjar_f{d}(ptr %exception) [ \"deopt\"() ]\n  call void @zjar_reported(ptr %failure)", .{func})
        else
            try w.writeAll("\n  call void @zjar_uncaught(ptr %exception)");
        try w.writeAll("\n  unreachable\ndone:\n");
        if (ir.threads) |threads| try w.print("  %ending = call ptr @zjar_f{d}() [ \"deopt\"() ]\n  %broken = icmp ne ptr %ending, null\n  br i1 %broken, label %late, label %ended\nlate:\n  call void @zjar_uncaught(ptr %ending)\n  unreachable\nended:\n", .{threads.finish});
        if (ir.args != null) try w.writeAll("  call void @zjar_release(ptr %args)\n");
        return w.writeAll("  ret void\n}\n");
    }
    if (ir.main_init) |init| try w.print("  call void @zjar_init{d}() [ \"deopt\"() ]\n", .{init});
    try w.print("  call void @zjar_f0({s}) [ \"deopt\"() ]\n", .{args});
    if (ir.args != null) try w.writeAll("  call void @zjar_release(ptr %args)\n");
    try w.writeAll("  ret void\n}\n");
}

const poll_code =
    \\declare i32 @zjar_init_begin(ptr) nounwind
    \\declare void @zjar_init_end(ptr) nounwind
    \\declare void @zjar_switch() nounwind cold
    \\declare void @zjar_await_unlocked(ptr) nounwind
    \\@zjar_yield = external global i32
    \\define internal void @zjar_poll() {
    \\  %wanted = load atomic i32, ptr @zjar_yield monotonic, align 4
    \\  %is = icmp ne i32 %wanted, 0
    \\  br i1 %is, label %switch, label %on, !prof !1
    \\switch:
    \\  call void @zjar_switch()
    \\  br label %on
    \\on:
    \\  ret void
    \\}
    \\!1 = !{!"branch_weights", i32 1, i32 100000}
    \\
    \\
;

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
const type_ty = "{{ ptr, i64, ptr, ptr, i64, ptr, i64, ptr, i64, ptr, i64 }}";
/// Its size. The methods follow (`program.Class.table`, `Program.array_table`).
const type_size = 88;

/// The types of the objects that the program makes, as `struct type` in
/// runtime.c, and those that they lead to.
fn emitTypes(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    for (ir.classes, 0..) |class, i| {
        try w.print("@zjar_cn{d} = private constant [{d} x i8] ", .{ i, class.name.len + 1 });
        try writeText(w, class.name);
        // With those of the classes above.
        var references: usize = 0;
        var weak: usize = 0;
        var refers = false;
        var above: ?usize = i;
        while (above) |at| : (above = ir.classes[at].super) {
            refers = refers or std.mem.eql(u8, ir.classes[at].name, library.reference);
            references += ir.classes[at].references.len;
            weak += ir.classes[at].weak.len;
        }
        try w.print("@zjar_cr{d} = private constant [{d} x i32] [", .{ i, references + weak });
        var n: usize = 0;
        for ([_]bool{ false, true }) |is_weak| {
            above = i;
            while (above) |at| : (above = ir.classes[at].super) {
                for (if (is_weak) ir.classes[at].weak else ir.classes[at].references) |offset| {
                    try w.print("{s}i32 {d}", .{ if (n == 0) "" else ", ", offset });
                    n += 1;
                }
            }
        }
        try w.print("]\n@zjar_c{d} = internal constant {{ " ++ type_ty ++ ", [{d} x ptr] }} {{ " ++ type_ty ++ " {{ ptr @zjar_cn{d}, i64 {d}, ptr null, ptr ", .{ i, class.table.len, i, class.size });
        if (class.super) |super| try w.print("@zjar_c{d}", .{super}) else try w.writeAll("null");
        try w.print(", i64 {d}, ptr @zjar_cr{d}, i64 {d}, ptr null, i64 {d}, ptr ", .{ references, i, i, weak });
        try writeClassObject(w, class.object);
        try w.print(", i64 {d}", .{@intFromBool(refers)});
        try w.print(" }}, [{d} x ptr] [", .{class.table.len});
        try writeTable(w, class.table);
    }
    for (ir.arrays, 0..) |array, i| {
        const elem = bytecode.Elem.ofArray(array.name).?;
        try w.print("@zjar_tn{d} = private constant [{d} x i8] ", .{ i, array.name.len + 1 });
        try writeText(w, array.name);
        try w.print("@zjar_t{d} = internal constant {{ " ++ type_ty ++ ", [{d} x ptr] }} {{ " ++ type_ty ++ " {{ ptr @zjar_tn{d}, i64 {d}, ptr ", .{ i, ir.array_table.len, i, elem.size() });
        if (array.component) |component| try w.print("@zjar_t{d}", .{component}) else try w.writeAll("null");
        try w.print(", ptr null, i64 0, ptr null, i64 {d}, ptr ", .{ir.classes.len + i});
        if (array.holds) |check| try w.print("@zjar_xs{d}", .{check}) else try w.writeAll("null");
        try w.writeAll(", i64 0, ptr ");
        try writeClassObject(w, array.object);
        try w.writeAll(", i64 0");
        try w.print(" }}, [{d} x ptr] [", .{ir.array_table.len});
        try writeTable(w, ir.array_table);
    }
    for (ir.weak, 0..) |name, i| {
        try w.print("@zjar_w{d} = private constant [{d} x i8] ", .{ i, name.len + 1 });
        try writeText(w, name);
    }
    try w.writeAll("\n");
}

fn writeTable(w: *std.Io.Writer, table: []const ?usize) std.Io.Writer.Error!void {
    for (table, 0..) |func, n| {
        if (n != 0) try w.writeAll(", ");
        if (func) |at| try w.print("ptr @zjar_f{d}", .{at}) else try w.writeAll("ptr null");
    }
    try w.writeAll("] }\n");
}

/// The string constants, as `struct array` in runtime.c with the characters in
/// UTF-16. Each has more counts than a program can take away.
fn emitStrings(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    for (ir.strings, 0..) |text, i| {
        var units: usize = 0;
        for (text) |byte| units += @intFromBool(byte & 0xc0 != 0x80);
        try w.print("@zjar_l{d} = internal global {{ ptr, i64, i32, i32, [{d} x i8] }} {{ ptr @zjar_c{d}, i64 {d}, i32 {d}, i32 0, [{d} x i8] c\"", .{ i, 2 * units, ir.args.?.string, constant_count, units, 2 * units });
        var at: usize = 0;
        while (at < text.len) {
            const unit = classfile.nextUnit(text, &at);
            try w.print("\\{X:0>2}\\{X:0>2}", .{ unit & 0xff, unit >> 8 });
        }
        try w.writeAll("\" }\n");
    }
    try w.print("@zjar_constant_strings = constant i64 {d}\n@zjar_constants = constant [{d} x ptr] [", .{ ir.strings.len, ir.strings.len });
    for (0..ir.strings.len) |i| try w.print("{s}ptr @zjar_l{d}", .{ if (i == 0) "" else ", ", i });
    try w.writeAll("]\n");
}

/// `struct frame` in runtime.c for each method that has lines in stack traces.
/// The linker keeps one copy of each name.
fn emitFrames(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    try w.writeAll("attributes #0 = { \"frame-pointer\"=\"non-leaf\" }\nattributes #1 = { nounwind allockind(\"alloc,zeroed\") \"alloc-family\"=\"zjar\" memory(argmem: read, inaccessiblemem: readwrite) }\n");
    var n: usize = 0;
    for (ir.funcs) |f| {
        const trace = f.trace orelse continue;
        for ([_]?[]const u8{ f.class_name, f.method_name, trace.file }, "cmf") |name, kind| {
            const text = name orelse continue;
            try w.print("@zjar_f{c}{d} = private unnamed_addr constant [{d} x i8] ", .{ kind, n, text.len + 1 });
            try writeText(w, text);
        }
        n += 1;
    }
    try w.print("@zjar_frames = constant [{d} x {{ ptr, ptr, ptr }}] [", .{n});
    n = 0;
    for (ir.funcs) |f| {
        const trace = f.trace orelse continue;
        try w.print("{s}{{ ptr, ptr, ptr }} {{ ptr @zjar_fc{d}, ptr @zjar_fm{d}, ptr ", .{ if (n == 0) "" else ", ", n, n });
        if (trace.file == null) try w.writeAll("null }") else try w.print("@zjar_ff{d} }}", .{n});
        n += 1;
    }
    try w.writeAll("]\n\n");
}

fn writeClassObject(w: *std.Io.Writer, index: ?usize) std.Io.Writer.Error!void {
    if (index) |at| try w.print("@zjar_k{d}", .{at}) else try w.writeAll("null");
}

/// Which module each package is in, for the texts of exceptions.
fn emitPackages(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    for (ir.packages, 0..) |package, i| for ([_][]const u8{ package.name, package.module }, "nm") |text, kind| {
        try w.print("@zjar_package_{c}{d} = private constant [{d} x i8] c\"", .{ kind, i, text.len + 1 });
        for (text) |byte| try w.print("\\{X:0>2}", .{byte});
        try w.writeAll("\\00\"\n");
    };
    try w.print("@zjar_package_count = constant i64 {d}\n@zjar_packages = constant [{d} x {{ ptr, ptr }}] [", .{ ir.packages.len, ir.packages.len });
    for (0..ir.packages.len) |i| try w.print("{s}{{ ptr, ptr }} {{ ptr @zjar_package_n{d}, ptr @zjar_package_m{d} }}", .{ if (i == 0) "" else ", ", i, i });
    try w.writeAll("]\n@zjar_caller = global i32 0\n");
}

/// The objects of `java/lang/Class`, which are constants like strings. The
/// fields are those that library.zig declares, in the same order.
fn emitClassObjects(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    for (ir.class_objects, 0..) |object, i| {
        try w.print("; {f}\n@zjar_k{d} = internal global {{ ptr, i64, ptr, ptr, ptr, ptr, ptr, ptr, ptr, ptr, ptr, i32, i32 }} {{ ptr @zjar_c{d}, i64 {d}", .{ safe(object.name), i, object.type, constant_count });
        for (object.texts) |text| {
            try w.writeAll(", ptr ");
            if (text) |at| try w.print("@zjar_l{d}", .{at}) else try w.writeAll("null");
        }
        for ([_]?usize{ object.super, object.component }) |other| {
            try w.writeAll(", ptr ");
            try writeClassObject(w, other);
        }
        try w.writeAll(", ptr ");
        if (object.instances) |check| try w.print("@zjar_xs{d}", .{check}) else try w.writeAll("null");
        try w.writeAll(", ptr ");
        if (object.links != null) try w.print("@zjar_kl{d}", .{i}) else try w.writeAll("null");
        try w.print(", i32 {d}, i32 {d} }}\n", .{ object.flags, i });
        const links = object.links orelse continue;
        try w.print("@zjar_kl{d} = private constant {{ i64, [{d} x ptr] }} {{ i64 {d}, [{d} x ptr] [", .{ i, links.interfaces.len + 3, links.modifiers, links.interfaces.len + 3 });
        for ([_]?program.ClassLinks.Outer{ links.declaring, links.enclosing }) |outer| {
            try w.writeAll("ptr ");
            if (outer) |it| switch (it) {
                .class => |index| try writeClassObject(w, index),
                .missing => |text| try w.print("@zjar_l{d}", .{text}),
            } else try w.writeAll("null");
            try w.writeAll(", ");
        }
        for (links.interfaces) |index| {
            try w.writeAll("ptr ");
            try writeClassObject(w, index);
            try w.writeAll(", ");
        }
        try w.writeAll("ptr null] }\n");
    }
}

/// The start of a function of `library.Written` that is different for each class.
fn emitSwitch(w: *std.Io.Writer, index: usize, result: []const u8, params: []const u8) std.Io.Writer.Error!void {
    try w.print("define internal {s} @zjar_f{d}({s}) #0 {{\nentry:\n  %at = getelementptr i8, ptr %class, i64 {d}\n  %number = load i32, ptr %at\n  switch i32 %number, label %none [", .{ result, index, params, program.class_number_offset });
}

fn emitWritten(ir: *const lower.Ir, w: *std.Io.Writer, index: usize, written: library.Written) std.Io.Writer.Error!void {
    switch (written) {
        .constants => try emitConstants(ir, w, index),
        .fields, .methods, .constructors => {
            const kind = @backingInt(written) - @backingInt(library.Written.fields);
            try emitSwitch(w, index, "{ ptr, ptr }", "ptr %class");
            for (ir.class_objects, 0..) |object, i| if (object.members) |m| if (m.lists[kind] != null) try w.print(" i32 {d}, label %k{d}", .{ i, i });
            try w.writeAll(" ]\nnone:\n  ret { ptr, ptr } zeroinitializer\n");
            for (ir.class_objects, 0..) |object, i| if (object.members) |m| if (m.lists[kind]) |func|
                try w.print("k{0d}:\n  %r{0d} = call {{ ptr, ptr }} @zjar_f{1d}() [ \"deopt\"() ]\n  ret {{ ptr, ptr }} %r{0d}\n", .{ i, func });
            try w.writeAll("}\n\n");
        },
        .initialize => {
            try emitSwitch(w, index, "ptr", "ptr %class");
            for (ir.class_objects, 0..) |object, i| if (object.init != null) try w.print(" i32 {d}, label %k{d}", .{ i, i });
            try w.writeAll(" ]\nnone:\n  ret ptr null\n");
            for (ir.class_objects, 0..) |object, i| if (object.init) |init|
                try w.print("k{0d}:\n  %x{0d} = call ptr @zjar_init{1d}() [ \"deopt\"() ]\n  ret ptr %x{0d}\n", .{ i, init });
            try w.writeAll("}\n\n");
        },
        .call, .field => {
            const of_fields = written == .field;
            try emitSwitch(w, index, "{ ptr, ptr }", "ptr %class, i32 %member, ptr %target, ptr %args");
            for (ir.class_objects, 0..) |object, i| if (object.members) |m| if (m.accesses.len != 0) try w.print(" i32 {d}, label %k{d}", .{ i, i });
            try w.writeAll(" ]\nnone:\n  unreachable\n");
            for (ir.class_objects, 0..) |object, i| if (object.members) |m| if (m.accesses.len != 0) {
                try w.print("k{d}:\n  call void @zjar_reflects()\n  switch i32 %member, label %none [", .{i});
                for (m.accesses, 0..) |access, n| if ((access.number < 0) == of_fields) try w.print(" i32 {d}, label %k{d}.{d}", .{ access.number, i, n });
                try w.writeAll(" ]\n");
                for (m.accesses, 0..) |access, n| if ((access.number < 0) == of_fields)
                    try w.print("k{0d}.{1d}:\n  %r{0d}.{1d} = call {{ ptr, ptr }} @zjar_f{2d}(ptr %target, ptr %args) [ \"deopt\"() ]\n  ret {{ ptr, ptr }} %r{0d}.{1d}\n", .{ i, n, access.method });
            };
            try w.writeAll("}\n\n");
        },
        .proxy => {
            try emitSwitch(w, index, "{ ptr, ptr }", "ptr %class, ptr %interfaces, ptr %handler");
            for (ir.class_objects, 0..) |object, i| if (object.members) |m| if (m.makes_proxy != null) try w.print(" i32 {d}, label %k{d}", .{ i, i });
            try w.writeAll(" ]\nnone:\n  ret { ptr, ptr } zeroinitializer\n");
            for (ir.class_objects, 0..) |object, i| if (object.members) |m| if (m.makes_proxy) |func|
                try w.print("k{0d}:\n  %r{0d} = call {{ ptr, ptr }} @zjar_f{1d}(ptr %interfaces, ptr %handler) [ \"deopt\"() ]\n  ret {{ ptr, ptr }} %r{0d}\n", .{ i, func });
            try w.writeAll("}\n\n");
        },
        .annotations, .signature, .nested => {
            const kind = @backingInt(written) - @backingInt(library.Written.annotations);
            try emitSwitch(w, index, "{ ptr, ptr }", "ptr %class, i32 %of");
            for (ir.class_objects, 0..) |object, i| if (object.members) |m| if (m.answers[kind].len != 0) try w.print(" i32 {d}, label %k{d}", .{ i, i });
            try w.writeAll(" ]\nnone:\n  ret { ptr, ptr } zeroinitializer\n");
            for (ir.class_objects, 0..) |object, i| if (object.members) |m| if (m.answers[kind].len != 0) {
                try w.print("k{d}:\n  switch i32 %of, label %none [", .{i});
                for (m.answers[kind], 0..) |answer, n| try w.print(" i32 {d}, label %k{d}.{d}", .{ answer.number, i, n });
                try w.writeAll(" ]\n");
                for (m.answers[kind], 0..) |answer, n|
                    try w.print("k{0d}.{1d}:\n  %r{0d}.{1d} = call {{ ptr, ptr }} @zjar_f{2d}() [ \"deopt\"() ]\n  ret {{ ptr, ptr }} %r{0d}.{1d}\n", .{ i, n, answer.method });
            };
            try w.writeAll("}\n\n");
        },
        .array => {
            try emitSwitch(w, index, "{ ptr, ptr }", "ptr %class, i32 %length");
            for (ir.class_objects, 0..) |object, i| if (object.array != null) try w.print(" i32 {d}, label %k{d}", .{ i, i });
            try w.writeAll(" ]\nnone:\n  ret { ptr, ptr } zeroinitializer\n");
            for (ir.class_objects, 0..) |object, i| if (object.array) |array|
                try w.print("k{0d}:\n  %a{0d} = call ptr @zjar_make_array(ptr @zjar_t{1d}, i32 %length)\n  %r{0d} = insertvalue {{ ptr, ptr }} zeroinitializer, ptr %a{0d}, 0\n  ret {{ ptr, ptr }} %r{0d}\n", .{ i, array });
            try w.writeAll("}\n\n");
        },
        .form => {
            try emitSwitch(w, index, "{ ptr, ptr }", "ptr %class");
            for (ir.class_objects, 0..) |object, i| if (object.form != null) try w.print(" i32 {d}, label %k{d}", .{ i, i });
            try w.writeAll(" ]\nnone:\n  ret { ptr, ptr } zeroinitializer\n");
            for (ir.class_objects, 0..) |object, i| if (object.form) |func|
                try w.print("k{0d}:\n  %r{0d} = call {{ ptr, ptr }} @zjar_f{1d}() [ \"deopt\"() ]\n  ret {{ ptr, ptr }} %r{0d}\n", .{ i, func });
            try w.writeAll("}\n\n");
        },
        .known => {
            try w.print("@zjar_known = private constant [{d} x ptr] [", .{ir.class_objects.len + 1});
            for (0..ir.class_objects.len) |i| try w.print("ptr @zjar_k{d}, ", .{i});
            try w.print("ptr null]\ndefine internal {{ ptr, ptr }} @zjar_f{d}(i32 %at) #0 {{\n", .{index});
            try w.writeAll("  %place = getelementptr ptr, ptr @zjar_known, i32 %at\n  %class = load ptr, ptr %place\n  %both = insertvalue { ptr, ptr } zeroinitializer, ptr %class, 0\n  ret { ptr, ptr } %both\n}\n\n");
        },
        .nest => {
            try w.print("@zjar_nests = private constant [{d} x i32] [", .{ir.class_objects.len});
            for (ir.class_objects, 0..) |object, i| try w.print("{s}i32 {d}", .{ if (i == 0) "" else ", ", object.nest });
            try w.print("]\ndefine internal {{ i32, ptr }} @zjar_f{d}(ptr %class) #0 {{\n  %at = getelementptr i8, ptr %class, i64 {d}\n  %number = load i32, ptr %at\n", .{ index, program.class_number_offset });
            try w.writeAll("  %place = getelementptr i32, ptr @zjar_nests, i32 %number\n  %nest = load i32, ptr %place\n  %both = insertvalue { i32, ptr } zeroinitializer, i32 %nest, 0\n  ret { i32, ptr } %both\n}\n\n");
        },
        .caller => {
            try w.print("@zjar_callers = private constant [{d} x ptr] [", .{ir.class_objects.len});
            for (0..ir.class_objects.len) |i| try w.print("{s}ptr @zjar_k{d}", .{ if (i == 0) "" else ", ", i });
            try w.print("]\ndefine internal {{ ptr, ptr }} @zjar_f{d}() #0 {{\n", .{index});
            try w.writeAll("  %number = load i32, ptr @zjar_caller\n  %place = getelementptr ptr, ptr @zjar_callers, i32 %number\n  %class = load ptr, ptr %place\n  %both = insertvalue { ptr, ptr } zeroinitializer, ptr %class, 0\n  ret { ptr, ptr } %both\n}\n\n");
        },
    }
}

/// `library.constants_of`: calls `values` of the enum class that the object is
/// of. As in Java, the result is null for another class, and also if `values`
/// throws. What the initialization of the class throws goes on.
fn emitConstants(ir: *const lower.Ir, w: *std.Io.Writer, index: usize) std.Io.Writer.Error!void {
    try w.print("define internal {{ ptr, ptr }} @zjar_f{d}(ptr %class) #0 {{\nentry:\n  %at = getelementptr i8, ptr %class, i64 {d}\n  %number = load i32, ptr %at\n  switch i32 %number, label %none [", .{ index, program.class_number_offset });
    for (ir.class_objects, 0..) |object, i| if (object.constants != null) try w.print(" i32 {d}, label %k{d}", .{ i, i });
    try w.writeAll(" ]\nnone:\n  ret { ptr, ptr } zeroinitializer\n");
    for (ir.class_objects, 0..) |object, i| {
        const constants = object.constants orelse continue;
        try w.print("k{d}:\n", .{i});
        if (constants.init) |init| try w.print(
            \\  %x{0d} = call ptr @zjar_init{1d}() [ "deopt"() ]
            \\  %fails{0d} = icmp ne ptr %x{0d}, null
            \\  br i1 %fails{0d}, label %failed{0d}, label %call{0d}
            \\failed{0d}:
            \\  %with{0d} = insertvalue {{ ptr, ptr }} zeroinitializer, ptr %x{0d}, 1
            \\  ret {{ ptr, ptr }} %with{0d}
            \\call{0d}:
            \\
        , .{ i, init });
        try w.print(
            \\  %both{0d} = call {{ ptr, ptr }} @zjar_f{1d}() [ "deopt"() ]
            \\  %thrown{0d} = extractvalue {{ ptr, ptr }} %both{0d}, 1
            \\  %throws{0d} = icmp ne ptr %thrown{0d}, null
            \\  br i1 %throws{0d}, label %drop{0d}, label %return{0d}
            \\drop{0d}:
            \\  call void @zjar_release(ptr %thrown{0d})
            \\  ret {{ ptr, ptr }} zeroinitializer
            \\return{0d}:
            \\  ret {{ ptr, ptr }} %both{0d}
            \\
        , .{ i, constants.values });
    }
    try w.writeAll("}\n\n");
}

/// `constant_count` in runtime.c.
const constant_count = 1 << 62;

/// The checks of `checkcast` and `instanceof`. The number of a class is its
/// bit in the set of those that pass. Those of the arrays follow.
fn emitTests(ir: *const lower.Ir, w: *std.Io.Writer) std.Io.Writer.Error!void {
    try w.print("@zjar_type_count = constant i64 {d}\n", .{ir.classes.len + ir.arrays.len});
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
        try w.writeAll("]\n\n");
    }
}

/// Initializes a class (JVMS 5.5). The mark is set first, so code that the
/// initializer reaches goes on with the class as it is, as in the JVM when
/// the same thread is already initializing it. If nothing can catch it, an
/// exception ends the program. The runtime reports one that is thrown while
/// `zjar_initializing` is not 0 as an `ExceptionInInitializerError`.
fn emitInit(w: *std.Io.Writer, index: usize, init: program.ClassInit) std.Io.Writer.Error!void {
    try w.print("; initializes {f}\n@zjar_begun{d} = internal global i1 false\n", .{ safe(init.class_name), index });
    try w.print("define internal void @zjar_init{d}() #0 {{\nentry:\n  %begun = load i1, ptr @zjar_begun{d}\n", .{ index, index });
    try w.print("  br i1 %begun, label %done, label %run\nrun:\n  store i1 true, ptr @zjar_begun{d}\n", .{index});
    for (init.before) |other| try w.print("  call void @zjar_init{d}() [ \"deopt\"() ]\n", .{other});
    if (init.clinit) |func| {
        try w.writeAll("  %depth = load i32, ptr @zjar_initializing\n  %deeper = add i32 %depth, 1\n");
        try w.print("  store i32 %deeper, ptr @zjar_initializing\n  call void @zjar_f{d}() [ \"deopt\"() ]\n  store i32 %depth, ptr @zjar_initializing\n", .{func});
    }
    try w.writeAll("  br label %done\ndone:\n  ret void\n}\n\n");
}

/// The same if the program can catch what this throws. After that the class is
/// not ready any more, and `@zjar_failureN` tells why. Each later use throws a
/// `NoClassDefFoundError` (step 5).
fn emitCatchingInit(w: *std.Io.Writer, index: usize, init: program.ClassInit) std.Io.Writer.Error!void {
    try w.print("; initializes {f}\n@zjar_in{d} = private constant [{d} x i8] ", .{ safe(init.class_name), index, init.class_name.len + 1 });
    try writeText(w, init.class_name);
    try w.print("@zjar_ready{d} = internal global i1 false\n@zjar_failure{d} = internal global ptr null\n", .{ index, index });
    try w.print(
        \\define internal ptr @zjar_start{d}() cold #0 {{
        \\entry:
        \\  %ready = load i1, ptr @zjar_ready{d}
        \\  br i1 %ready, label %done, label %first
        \\first:
        \\  %failure = load ptr, ptr @zjar_failure{d}
        \\  %again = icmp ne ptr %failure, null
        \\  br i1 %again, label %refuse, label %run
        \\refuse:
        \\  %refused = call ptr @zjar_throw_no_class(ptr @zjar_in{d}, ptr %failure) [ "deopt"() ]
        \\  ret ptr %refused
        \\run:
        \\  store i1 true, ptr @zjar_ready{d}
        \\  br label %r0
        \\
    , .{ index, index, index, index, index });
    const steps = init.before.len + @intFromBool(init.clinit != null);
    try emitSteps(w, init, steps);
    try w.print("r{d}:\n  br label %done\nfailed:\n", .{steps});
    try emitFailure(w, steps);
    try w.print(
        \\  store i1 false, ptr @zjar_ready{d}
        \\  %thrown = call ptr @zjar_failed(ptr %x, ptr @zjar_failure{d}) [ "deopt"() ]
        \\  ret ptr %thrown
        \\done:
        \\  ret ptr null
        \\}}
        \\
        \\
    , .{ index, index });
    try emitReady(w, index);
}

/// What calls it finds in most cases that the class is ready. That is all that
/// LLVM puts in the place of the call.
fn emitReady(w: *std.Io.Writer, index: usize) std.Io.Writer.Error!void {
    try w.print(
        \\define internal ptr @zjar_init{0d}() inlinehint #0 {{
        \\  %ready = load i1, ptr @zjar_ready{0d}
        \\  br i1 %ready, label %done, label %start
        \\start:
        \\  %thrown = call ptr @zjar_start{0d}() [ "deopt"() ]
        \\  ret ptr %thrown
        \\done:
        \\  ret ptr null
        \\}}
        \\
        \\
    , .{index});
}

/// The same if there are threads. The class is ready only after all of it, and
/// other threads wait for that. Until then `@zjar_ownerN` is the thread that
/// initializes it, for which the class is as good as ready.
fn emitSharedInit(w: *std.Io.Writer, index: usize, init: program.ClassInit) std.Io.Writer.Error!void {
    try w.print("; initializes {f}\n@zjar_in{d} = private constant [{d} x i8] ", .{ safe(init.class_name), index, init.class_name.len + 1 });
    try writeText(w, init.class_name);
    try w.print(
        \\@zjar_ready{0d} = internal global i1 false
        \\@zjar_failure{0d} = internal global ptr null
        \\@zjar_owner{0d} = internal global ptr null
        \\define internal ptr @zjar_start{0d}() cold #0 {{
        \\entry:
        \\  br label %look
        \\look:
        \\  %ready = load i1, ptr @zjar_ready{0d}
        \\  br i1 %ready, label %done, label %first
        \\first:
        \\  %failure = load ptr, ptr @zjar_failure{0d}
        \\  %again = icmp ne ptr %failure, null
        \\  br i1 %again, label %refuse, label %begin
        \\refuse:
        \\  %refused = call ptr @zjar_throw_no_class(ptr @zjar_in{0d}, ptr %failure) [ "deopt"() ]
        \\  ret ptr %refused
        \\begin:
        \\  %state = call i32 @zjar_init_begin(ptr @zjar_owner{0d})
        \\  switch i32 %state, label %look [ i32 0, label %r0 i32 1, label %done ]
        \\
    , .{index});
    const steps = init.before.len + @intFromBool(init.clinit != null);
    try emitSteps(w, init, steps);
    try w.print(
        \\r{1d}:
        \\  store i1 true, ptr @zjar_ready{0d}
        \\  call void @zjar_init_end(ptr @zjar_owner{0d})
        \\  br label %done
        \\
    , .{ index, steps });
    if (steps != 0) {
        try w.writeAll("failed:\n");
        try emitFailure(w, steps);
        try w.print(
            \\  %thrown = call ptr @zjar_failed(ptr %x, ptr @zjar_failure{0d}) [ "deopt"() ]
            \\  call void @zjar_init_end(ptr @zjar_owner{0d})
            \\  ret ptr %thrown
            \\
        , .{index});
    }
    try w.writeAll("done:\n  ret ptr null\n}\n\n");
    try emitReady(w, index);
}

/// Initializes the classes before this one and runs its `<clinit>`, in the
/// blocks from `r0` on.
fn emitSteps(w: *std.Io.Writer, init: program.ClassInit, steps: usize) std.Io.Writer.Error!void {
    for (0..steps) |i| {
        try w.print("r{d}:\n  %x{d} = call ptr @zjar_", .{ i, i });
        if (i < init.before.len) try w.print("init{d}", .{init.before[i]}) else try w.print("f{d}", .{init.clinit.?});
        try w.print("() [ \"deopt\"() ]\n  %fails{d} = icmp ne ptr %x{d}, null\n  br i1 %fails{d}, label %failed, label %r{d}\n", .{ i, i, i, i + 1 });
    }
}

/// What one of them threw.
fn emitFailure(w: *std.Io.Writer, steps: usize) std.Io.Writer.Error!void {
    try w.writeAll("  %x = phi ptr");
    for (0..steps) |i| try w.print("{s} [ %x{d}, %r{d} ]", .{ if (i == 0) "" else ",", i, i });
    try w.writeAll("\n");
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

/// The place of a call, for stack traces. Goes after its arguments.
const Record = struct {
    /// Index into `@zjar_frames`. Null in code that traces leave out.
    frame: ?usize = null,
    line: i32 = -1,

    pub fn format(r: Record, w: *std.Io.Writer) std.Io.Writer.Error!void {
        const frame = r.frame orelse return w.writeAll(" [ \"deopt\"() ]");
        try w.print(" [ \"deopt\"(i32 {d}, i32 {d}) ]", .{ frame, r.line });
    }
};

/// The type that a function returns: with `catches`, a result and an
/// exception, or only an exception if there is no result.
const Returns = struct {
    result: ?bytecode.Prim,
    catches: bool,

    pub fn format(r: Returns, w: *std.Io.Writer) std.Io.Writer.Error!void {
        if (!r.catches) return w.writeAll(tyName(r.result));
        if (r.result == null) return w.writeAll("ptr");
        try w.print("{{ {s}, ptr }}", .{tyName(r.result)});
    }
};

/// The checks of a block, in the order of `Block.exits`.
const Checks = struct {
    w: *std.Io.Writer,
    f: lower.Func,
    b: lower.Block,
    n: usize = 0,
    exit: usize = 0,
    record: Record = .{},

    /// Where effect `i` goes when it throws. Null if it cannot.
    fn of(c: *Checks, i: usize) ?lower.Block {
        if (c.exit == c.b.exits.len or c.b.exits[c.exit].effect != i) return null;
        c.exit += 1;
        return c.f.blocks[c.b.exits[c.exit - 1].block];
    }

    /// The next thing to write is a condition to fail on, for `br i1`.
    fn begin(c: *Checks) std.Io.Writer.Error!void {
        try c.w.print("  %b{d}.c{d} = ", .{ c.b.at, c.n });
    }

    /// The next thing to write is the call that makes the exception.
    fn fail(c: *Checks) std.Io.Writer.Error!void {
        const at = c.b.at;
        try c.w.print("  br i1 %b{d}.c{d}, label %b{d}.f{d}, label %b{d}.k{d}\nb{d}.f{d}:\n  %b{d}.x{d} = call ptr @zjar_throw_", .{ at, c.n, at, c.n, at, c.n, at, c.n, at, c.n });
    }

    /// Goes on with the code after the check.
    fn pass(c: *Checks, to: lower.Block) std.Io.Writer.Error!void {
        try c.w.print("  br label %b{d}\nb{d}.k{d}:\n", .{ to.at, c.b.at, c.n });
        c.n += 1;
    }

    /// The whole check for what a call returned as `%bN.xM`.
    fn returned(c: *Checks, to: lower.Block) std.Io.Writer.Error!void {
        const at = c.b.at;
        try c.begin();
        try c.w.print("icmp ne ptr %b{d}.x{d}, null\n  br i1 %b{d}.c{d}, label %b{d}.f{d}, label %b{d}.k{d}\nb{d}.f{d}:\n", .{ at, c.n, at, c.n, at, c.n, at, c.n, at, c.n });
        try c.pass(to);
    }

    fn notNull(c: *Checks, to: ?lower.Block, index: usize, object: lower.Value, message: usize) std.Io.Writer.Error!void {
        try c.begin();
        try c.w.writeAll("icmp eq ptr ");
        try writeVal(c.w, c.f, object);
        try c.w.writeAll(", null\n");
        try c.fail();
        try c.w.print("null(ptr @zjar_m{d}_{d}){f}\n", .{ index, message, c.record });
        try c.pass(to.?);
    }

    /// The address of a field, `%eN` for the message N.
    fn field(c: *Checks, to: ?lower.Block, index: usize, a: anytype) std.Io.Writer.Error!void {
        try c.notNull(to, index, a.object, a.message);
        try c.w.print("  %e{d} = getelementptr i8, ptr ", .{a.message});
        try writeVal(c.w, c.f, a.object);
        try c.w.print(", i64 {d}\n", .{a.offset});
    }

    /// The same for an element.
    fn element(c: *Checks, to: ?lower.Block, index: usize, a: anytype) std.Io.Writer.Error!void {
        try c.begin();
        try c.w.writeAll("call i1 @zjar_has_no(ptr ");
        try writeVal(c.w, c.f, a.array);
        try c.w.writeAll(", i32 ");
        try writeVal(c.w, c.f, a.index);
        try c.w.writeAll(")\n");
        try c.fail();
        try c.w.writeAll("element(ptr ");
        try writeVal(c.w, c.f, a.array);
        try c.w.writeAll(", i32 ");
        try writeVal(c.w, c.f, a.index);
        try c.w.print(", ptr @zjar_m{d}_{d}){f}\n", .{ index, a.message, c.record });
        try c.pass(to.?);
        try c.w.print("  %e{d} = call ptr @zjar_element(ptr ", .{a.message});
        try writeVal(c.w, c.f, a.array);
        try c.w.writeAll(", i32 ");
        try writeVal(c.w, c.f, a.index);
        try c.w.print(", i64 {d})\n", .{a.elem.size()});
    }
};

/// A `synchronized` method: locks the object or the class, runs the method and
/// unlocks (JVMS 2.11.10).
fn emitLocking(w: *std.Io.Writer, ir: *const lower.Ir, index: usize, returns: Returns) std.Io.Writer.Error!void {
    const f = ir.funcs[index];
    try w.print("define internal {f} @zjar_f{d}(", .{ returns, index });
    for (f.params, 0..) |ty, p| try w.print("{s}{s} %a{d}", .{ if (p == 0) "" else ", ", tyName(ty), p });
    try w.writeAll(") #0 {\n");
    var buffer: [32]u8 = undefined;
    if (f.locks_field) |offset| try w.print(
        \\  %at = getelementptr i8, ptr %a0, i64 {d}
        \\  %given = load ptr, ptr %at
        \\  %none = icmp eq ptr %given, null
        \\  %lock = select i1 %none, ptr %a0, ptr %given
        \\
    , .{offset});
    const locked = if (f.locks_field != null) "%lock" else if (f.locks == .this) "%a0" else for (ir.class_objects, 0..) |object, i| {
        if (std.mem.eql(u8, object.name, f.class_name)) break std.fmt.bufPrint(&buffer, "@zjar_k{d}", .{i}) catch unreachable;
    } else unreachable;
    try w.print("  call void @zjar_lock(ptr {s})\n  ", .{locked});
    const nothing = !returns.catches and returns.result == null;
    if (!nothing) try w.writeAll("%result = ");
    try w.print("call {f} @zjar_f{d}_locked(", .{ returns, index });
    for (f.params, 0..) |ty, p| try w.print("{s}{s} %a{d}", .{ if (p == 0) "" else ", ", tyName(ty), p });
    try w.print(") [ \"deopt\"() ]\n  call void @zjar_unlock(ptr {s})\n", .{locked});
    if (nothing) return w.writeAll("  ret void\n}\n");
    try w.print("  ret {f} %result\n}}\n", .{returns});
}

/// Looks which of two methods an object has and calls it. LLVM puts this in the
/// place of the call, and often the methods too, which it cannot do with a
/// function from a table.
fn emitEither(w: *std.Io.Writer, ir: *const lower.Ir, two: @FieldType(lower.Target, "either")) std.Io.Writer.Error!void {
    const f = ir.funcs[two.funcs[0]];
    const returns: Returns = .{ .result = f.result, .catches = ir.catches };
    const nothing = !returns.catches and returns.result == null;
    try w.print("define internal {f} @zjar_e{d}(", .{ returns, two.selector });
    for (f.params, 0..) |ty, p| try w.print("{s}{s} %a{d}", .{ if (p == 0) "" else ", ", tyName(ty), p });
    try w.print(
        \\) inlinehint #0 {{
        \\  %type = load ptr, ptr %a0, !tbaa !4, !invariant.group !7
        \\  %place = getelementptr i8, ptr %type, i64 {d}
        \\  %method = load ptr, ptr %place, !invariant.load !7
        \\  %is = icmp eq ptr %method, @zjar_f{d}
        \\  br i1 %is, label %m0, label %m1
        \\
    , .{ type_size + 8 * two.slot, two.funcs[0] });
    for (two.funcs, 0..) |func, i| {
        try w.print("m{d}:\n  ", .{i});
        if (!nothing) try w.print("%r{d} = ", .{i});
        try w.print("call {f} @zjar_f{d}(", .{ returns, func });
        for (f.params, 0..) |ty, p| try w.print("{s}{s} %a{d}", .{ if (p == 0) "" else ", ", tyName(ty), p });
        if (nothing) try w.writeAll(") [ \"deopt\"() ]\n  ret void\n") else try w.print(") [ \"deopt\"() ]\n  ret {f} %r{d}\n", .{ returns, i });
    }
    try w.writeAll("}\n\n");
}

fn emitFunc(w: *std.Io.Writer, ir: *const lower.Ir, index: usize, frame: ?usize) std.Io.Writer.Error!void {
    const funcs = ir.funcs;
    const catches = ir.catches;
    const f = funcs[index];
    // Escaped: a line break in a name would end the comment.
    try w.print("; {f}.{f}{f}\n", .{ safe(f.class_name), safe(f.method_name), safe(f.descriptor) });
    if (f.native) |native| {
        // Two methods can have one function.
        const declared = for (funcs[0..index]) |other| {
            const it = other.native orelse continue;
            if (std.mem.eql(u8, it.symbol orelse continue, native.symbol orelse break true)) break true;
        } else native.in_ir or native.symbol == null;
        if (declared) return w.writeAll("\n");
        try w.print("declare {s} @{s}(", .{ tyName(f.result), native.symbol.? });
        for (f.params, 0..) |ty, p| try w.print("{s}{s}", .{ if (p == 0) "" else ", ", tyName(ty) });
        return w.writeAll(") nounwind\n\n");
    }
    const returns: Returns = .{ .result = f.result, .catches = catches };
    const locks = ir.threads != null and f.locks != .nothing;
    if (locks) try emitLocking(w, ir, index, returns);
    const places = ir.debug and f.trace != null;
    try w.print("define internal {f} @zjar_f{d}{s}(", .{ returns, index, if (locks) "_locked" else "" });
    for (f.params, 0..) |ty, p| {
        if (p != 0) try w.writeAll(", ");
        try w.print("{s} {s}%a{d}", .{ tyName(ty), if (p == 0 and f.receiver) "nonnull " else "", p });
    }
    try w.writeAll(") #0 {\nentry:\n");
    for (f.changed_params) |v| try emitCount(w, f, "retain", v, false);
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
        if (b.exception) |exception| {
            try w.print("  %v{d} = phi ptr", .{exception.dst});
            for (exception.from, 0..) |from, i| {
                try w.writeAll(if (i == 0) " [ " else ", [ ");
                const at = f.blocks[from.block].at;
                if (from.object) |object| {
                    try writeVal(w, f, object);
                    try w.print(", %b{d}.k{d} ]", .{ at, from.check });
                } else try w.print("%b{d}.x{d}, %b{d}.f{d} ]", .{ at, from.check, at, from.check });
            }
            try w.writeAll("\n");
        }
        var checks: Checks = .{ .w = w, .f = f, .b = b };
        for (b.effects, 0..) |e, ei| {
            checks.record = .{ .frame = frame, .line = b.line(ei) };
            if (places) try debug.markLine(w, b.line(ei));
            switch (e) {
                .bin => |bin| if (isDivision(e)) {
                    if (checks.of(ei)) |to| {
                        try checks.begin();
                        try w.print("icmp eq {s} ", .{tyName(bin.ty)});
                        try writeVal(w, f, bin.rhs);
                        try w.writeAll(", 0\n");
                        try checks.fail();
                        try w.print("div_by_zero(){f}\n", .{checks.record});
                        try checks.pass(to);
                    }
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
                .check_null => |c| try checks.notNull(checks.of(ei), index, c.object, c.message),
                .caller => |module| try w.print("  store i32 {d}, ptr @zjar_caller\n", .{module}),
                .call => |c| {
                    if (c.target == .slot) {
                        try w.print("  %b{d}.t{d} = load ptr, ptr ", .{ b.at, ei });
                        try writeVal(w, f, c.args[0]);
                        try w.print(", !tbaa !4, !invariant.group !7\n  %b{d}.a{d} = getelementptr i8, ptr %b{d}.t{d}, i64 {d}\n", .{ b.at, ei, b.at, ei, type_size + 8 * c.target.slot });
                        try w.print("  %b{d}.m{d} = load ptr, ptr %b{d}.a{d}, !invariant.load !7\n", .{ b.at, ei, b.at, ei });
                    }
                    const to = checks.of(ei);
                    const both = catches and c.result != null;
                    if (both) {
                        try w.print("  %b{d}.r{d} = ", .{ b.at, ei });
                    } else if (to != null) {
                        try w.print("  %b{d}.x{d} = ", .{ b.at, checks.n });
                    } else if (c.dst != null and !catches) {
                        try w.print("  %v{d} = ", .{c.dst.?});
                    } else try w.writeAll("  ");
                    try w.print("call {f} ", .{Returns{ .result = c.result, .catches = catches }});
                    switch (c.target) {
                        .func => |func| try w.print("@zjar_f{d}(", .{func}),
                        .slot => try w.print("%b{d}.m{d}(", .{ b.at, ei }),
                        .either => |two| try w.print("@zjar_e{d}(", .{two.selector}),
                    }
                    try writeArgs(w, f, c.args, c.types, checks.record);
                    if (both) {
                        const pair: Returns = .{ .result = c.result, .catches = true };
                        try w.print("  %v{d} = extractvalue {f} %b{d}.r{d}, 0\n", .{ c.dst.?, pair, b.at, ei });
                        if (to != null) try w.print("  %b{d}.x{d} = extractvalue {f} %b{d}.r{d}, 1\n", .{ b.at, checks.n, pair, b.at, ei });
                    }
                    if (to) |block| try checks.returned(block);
                },
                .native => |n| {
                    if (n.native.fails) |fails| {
                        try checks.begin();
                        try w.print("call i1 @{s}(", .{fails.check});
                        try writeArgs(w, f, n.args, n.types, null);
                        try checks.fail();
                        try w.print("{s}(", .{fails.throw});
                        try writeArgs(w, f, n.args, n.types, if (n.native.outside) .{} else checks.record);
                        try checks.pass(checks.of(ei).?);
                    }
                    const symbol = n.native.symbol orelse continue;
                    try w.writeAll("  ");
                    if (n.dst) |dst| try w.print("%v{d} = ", .{dst});
                    try w.print("call {s} @{s}(", .{ tyName(n.result), symbol });
                    try writeArgs(w, f, n.args, n.types, checks.record);
                },
                .init => |init| if (checks.of(ei)) |to| {
                    try w.print("  %b{d}.x{d} = call ptr @zjar_init{d}(){f}\n", .{ b.at, checks.n, init, checks.record });
                    try checks.returned(to);
                } else try w.print("  call {s} @zjar_init{d}(){f}\n", .{ if (catches) "ptr" else "void", init, checks.record }),
                .get_static => |g| try w.print("  %v{d} = load {s}, ptr @zjar_s{d}{f}\n", .{ g.dst, tyName(g.ty), g.field, Memory{ .static = tyName(g.ty) } }),
                .put_static => |p| {
                    try w.print("  store {s} ", .{tyName(p.ty)});
                    try writeVal(w, f, p.arg);
                    try w.print(", ptr @zjar_s{d}{f}\n", .{ p.field, Memory{ .static = tyName(p.ty) } });
                },
                .retain => |v| try emitCount(w, f, "retain", v, b.cold),
                .release => |v| try emitCount(w, f, "release", v, b.cold),
                .same => |s| {
                    try w.print("  %v{d}.bit = icmp eq ptr ", .{s.dst});
                    try writeVal(w, f, s.lhs);
                    try w.writeAll(", ");
                    if (s.rhs) |rhs| try writeVal(w, f, rhs) else try w.writeAll("null");
                    try w.print("\n  %v{d} = zext i1 %v{d}.bit to i32\n", .{ s.dst, s.dst });
                },
                .new_array => |n| {
                    const to = checks.of(ei).?;
                    for (n.sizes) |size| {
                        try checks.begin();
                        try w.writeAll("icmp slt i32 ");
                        try writeVal(w, f, size);
                        try w.writeAll(", 0\n");
                        try checks.fail();
                        try w.writeAll("size(i32 ");
                        try writeVal(w, f, size);
                        try w.print("){f}\n", .{checks.record});
                        try checks.pass(to);
                    }
                    try w.print("  %v{d} = call ptr ", .{n.dst});
                    if (n.sizes.len > 1) try w.writeAll("(ptr, i32, ...) @zjar_new_arrays") else try w.writeAll("@zjar_make_array");
                    try w.print("(ptr @zjar_t{d}", .{n.type});
                    if (n.sizes.len > 1) try w.print(", i32 {d}", .{n.sizes.len});
                    for (n.sizes) |size| {
                        try w.writeAll(", i32 ");
                        try writeVal(w, f, size);
                    }
                    try w.writeAll(")\n");
                },
                .array_length => |a| {
                    try checks.notNull(checks.of(ei), index, a.array, a.message);
                    try w.print("  %v{d} = call i32 @zjar_length(ptr ", .{a.dst});
                    try writeVal(w, f, a.array);
                    try w.writeAll(")\n");
                },
                .new_object => |n| try w.print("  %v{d} = call ptr @zjar_make_object(ptr @zjar_c{d})\n", .{ n.dst, n.class }),
                .check_cast => |c| {
                    try checks.begin();
                    try w.writeAll("call i1 @zjar_cannot_cast(ptr ");
                    try writeVal(w, f, c.object);
                    try w.print(", ptr @zjar_xs{d})\n", .{c.index});
                    try checks.fail();
                    try w.writeAll("cast(ptr ");
                    try writeVal(w, f, c.object);
                    try w.print(", ptr @zjar_xn{d}){f}\n", .{ c.index, checks.record });
                    try checks.pass(checks.of(ei).?);
                },
                .instance_of => |c| {
                    try w.print("  %v{d}.bit = call i1 @zjar_is_in(ptr ", .{c.dst});
                    try writeVal(w, f, c.object);
                    try w.print(", ptr @zjar_xs{d})\n", .{c.index});
                    try w.print("  %v{d} = zext i1 %v{d}.bit to i32\n", .{ c.dst, c.dst });
                },
                .array_load => |a| {
                    try checks.element(checks.of(ei), index, a);
                    try emitLoad(w, a);
                },
                .field_load => |a| {
                    try checks.field(checks.of(ei), index, a);
                    try emitLoad(w, a);
                },
                .array_store => |a| {
                    const to = checks.of(ei).?;
                    try checks.element(to, index, a);
                    if (a.check) {
                        try checks.begin();
                        try w.writeAll("call i1 @zjar_cannot_store(ptr ");
                        try writeVal(w, f, a.array);
                        try w.writeAll(", ptr ");
                        try writeVal(w, f, a.arg);
                        try w.writeAll(")\n");
                        try checks.fail();
                        try w.writeAll("store(ptr ");
                        try writeVal(w, f, a.arg);
                        try w.print("){f}\n", .{checks.record});
                        try checks.pass(to);
                    }
                    try emitStore(w, f, a);
                },
                .field_store => |a| {
                    try checks.field(checks.of(ei), index, a);
                    try emitStore(w, f, a);
                },
                .no_circle => |a| {
                    try w.writeAll("  call void @zjar_no_circle(ptr ");
                    try writeVal(w, f, a.object);
                    try w.writeAll(", ptr ");
                    try writeVal(w, f, a.arg);
                    try w.writeAll(")\n");
                },
                .weak_load => |a| {
                    try checks.field(checks.of(ei), index, a);
                    if (a.field == library.referent)
                        try w.print("  %v{d} = call ptr @zjar_load_referent(ptr %e{d})\n", .{ a.dst, a.message })
                    else
                        try w.print("  %v{d} = call ptr @zjar_load_weak(ptr %e{d}, ptr @zjar_w{d})\n", .{ a.dst, a.message, a.field });
                },
                .weak_store => |a| {
                    try checks.field(checks.of(ei), index, a);
                    try w.print("  call void @zjar_store_{s}(ptr %e{d}, ptr ", .{ if (a.field == library.referent) "referent" else "weak", a.message });
                    try writeVal(w, f, a.arg);
                    try w.writeAll(")\n");
                },
                .text => |text| {
                    for (text.parts) |part| {
                        try w.print("  call void @zjar_text_{s}(", .{@tagName(part.kind)});
                        try writeArgs(w, f, &.{part.arg}, &.{part.kind.prim()}, null);
                    }
                    try w.print("  %v{d} = call ptr @zjar_text_end()\n", .{text.dst});
                },
            }
        }
        checks.record = .{ .frame = frame, .line = b.line(b.effects.len) };
        if (places) try debug.markLine(w, b.line(b.effects.len));
        switch (b.term) {
            .ret => try w.writeAll(if (catches) "  ret ptr null\n" else "  ret void\n"),
            .unwind => |v| if (f.result == null) {
                try w.print("  ret ptr %v{d}\n", .{v});
            } else {
                try w.print("  %b{d}.r = insertvalue {f} zeroinitializer, ptr %v{d}, 1\n  ret {f} %b{d}.r\n", .{ b.at, returns, v, returns, b.at });
            },
            .uncaught => |v| try w.print("  call void @zjar_uncaught(ptr %v{d}){f}\n  unreachable\n", .{ v, checks.record }),
            .throw => |throw| {
                const to = checks.of(b.effects.len).?;
                try checks.notNull(to, index, throw.object, throw.message);
                try w.print("  br label %b{d}\n", .{to.at});
            },
            .ret_value => |v| if (catches) {
                try w.print("  %b{d}.r = insertvalue {f} zeroinitializer, {s} ", .{ b.at, returns, tyName(f.result) });
                try writeVal(w, f, v);
                try w.print(", 0\n  ret {f} %b{d}.r\n", .{ returns, b.at });
            } else {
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

/// The arguments of a call, and the end of the line.
fn writeArgs(w: *std.Io.Writer, f: lower.Func, args: []const lower.Value, types: []const bytecode.Prim, record: ?Record) std.Io.Writer.Error!void {
    for (args, types, 0..) |arg, ty, i| {
        try w.print("{s}{s} ", .{ if (i == 0) "" else ", ", tyName(ty) });
        try writeVal(w, f, arg);
    }
    try w.writeAll(")");
    if (record) |place| try place.format(w);
    try w.writeAll("\n");
}

/// `cold` keeps the code small where exceptions leave.
fn emitCount(w: *std.Io.Writer, f: lower.Func, what: []const u8, v: lower.Value, cold: bool) std.Io.Writer.Error!void {
    try w.print("  call void @zjar_{s}(ptr ", .{what});
    try writeVal(w, f, v);
    try w.writeAll(if (cold) ") noinline cold\n" else ")\n");
}

/// Reads what is at `%eN`.
fn emitLoad(w: *std.Io.Writer, a: anytype) std.Io.Writer.Error!void {
    const l = layout(a.elem);
    try w.print("  %v{d}{s} = load {s}, ptr %e{d}{f}\n", .{ a.dst, if (l.widen == null) "" else ".narrow", l.ty, a.message, memoryOf(a) });
    if (l.widen) |widen| try w.print("  %v{d} = {s} {s} %v{d}.narrow to i32\n", .{ a.dst, widen, l.ty, a.dst });
}

fn emitStore(w: *std.Io.Writer, f: lower.Func, a: anytype) std.Io.Writer.Error!void {
    const l = layout(a.elem);
    if (a.old) |old| try w.print("  %v{d} = load {s}, ptr %e{d}{f}\n", .{ old, l.ty, a.message, memoryOf(a) });
    if (l.widen != null) {
        try w.print("  %e{d}.narrow = trunc i32 ", .{a.message});
        try writeVal(w, f, a.arg);
        try w.print(" to {s}\n  store {s} %e{d}.narrow", .{ l.ty, l.ty, a.message });
    } else {
        try w.print("  store {s} ", .{l.ty});
        try writeVal(w, f, a.arg);
    }
    try w.print(", ptr %e{d}{f}\n", .{ a.message, memoryOf(a) });
}

/// Of the element or field that is read or written.
fn memoryOf(a: anytype) Memory {
    const ty = layout(a.elem).ty;
    return if (@hasField(@TypeOf(a), "offset")) .{ .field = .{ a.offset, ty } } else .{ .element = ty };
}

fn emitDivision(w: *std.Io.Writer, f: lower.Func, dst: lower.Value, rem: bool, ty: []const u8, lhs: lower.Value, rhs: lower.Value) std.Io.Writer.Error!void {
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

/// The label of the part of `b` that holds its terminator.
fn writeExitLabel(w: *std.Io.Writer, b: lower.Block) std.Io.Writer.Error!void {
    const checks = b.checks();
    if (checks != 0) try w.print("b{d}.k{d}", .{ b.at, checks - 1 }) else try w.print("b{d}", .{b.at});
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
        .string => |index| try w.print("@zjar_l{d}", .{index}),
        .class => |index| try w.print("@zjar_k{d}", .{index}),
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
