//! `zjar build --debug`: the LLVM metadata from which LLVM writes the files,
//! the lines and the methods of Java into the debug information (DWARF).
//!
//! llvm_emit.zig marks where a line begins. Here each instruction of a function
//! gets its place, and the marks go.
//!
//! The language is C++ because debuggers find methods of that by their short
//! and by their whole name, and have no support for Java.

const std = @import("std");
const Allocator = std.mem.Allocator;
const Writer = std.Io.Writer;
const lower = @import("lower.zig");
const npe = @import("npe.zig");

/// The first byte of a line that is a mark. It cannot be in LLVM IR.
const mark = 1;
/// The number of the unit, after those of the nodes that llvm_emit.zig writes.
/// The functions follow.
const unit = 100;

/// A `line` below 1 is one that is not known.
pub fn markLine(w: *Writer, line: i32) Writer.Error!void {
    try w.print("{c}{d}\n", .{ mark, @max(line, 0) });
}

/// Writes `text`, which has marks, as LLVM IR with debug information.
pub fn annotate(arena: Allocator, ir: *const lower.Ir, text: []const u8, w: *Writer) (Allocator.Error || Writer.Error)!void {
    var functions: std.ArrayList([]const u8) = .empty;
    var inside = false;
    var line: []const u8 = "0";
    // The cases of a switch are lines of one instruction.
    var in_switch = false;
    var rows = std.mem.splitScalar(u8, std.mem.trimEnd(u8, text, "\n"), '\n');
    while (rows.next()) |row| {
        if (row.len != 0 and row[0] == mark) {
            line = row[1..];
            continue;
        }
        // The others are helpers, which a debugger should not show. These can
        // have calls of methods: LLVM drops the places of a method that it puts
        // into a function without any.
        if (std.mem.startsWith(u8, row, "define ") and std.mem.endsWith(u8, row, " #0 {")) {
            const name = row[std.mem.indexOfScalar(u8, row, '@').? + 1 ..];
            try functions.append(arena, name[0..std.mem.indexOfScalar(u8, name, '(').?]);
            try w.print("{s}!dbg !{d} {{\n", .{ row[0 .. row.len - 1], unit + functions.items.len });
            inside = true;
            line = "0";
            continue;
        }
        try w.writeAll(row);
        if (std.mem.eql(u8, row, "}")) inside = false;
        if (inside and std.mem.startsWith(u8, row, "  ")) {
            if (std.mem.endsWith(u8, row, " [")) in_switch = true;
            if (std.mem.eql(u8, row, "  ]")) in_switch = false;
            if (!in_switch) try w.print(", !dbg !DILocation(line: {s}, scope: !{d})", .{ line, unit + functions.items.len });
        }
        try w.writeAll("\n");
    }

    try w.print(
        \\
        \\!llvm.dbg.cu = !{{!{0d}}}
        \\!llvm.module.flags = !{{!{1d}, !{2d}}}
        \\!{1d} = !{{i32 7, !"Dwarf Version", i32 4}}
        \\!{2d} = !{{i32 2, !"Debug Info Version", i32 3}}
        \\!{0d} = distinct !DICompileUnit(language: DW_LANG_C_plus_plus, file: !DIFile(filename: "zjar", directory: "."), producer: "zjar", isOptimized: false, runtimeVersion: 0, emissionKind: FullDebug)
        \\
    , .{ unit, unit - 1, unit - 2 });
    for (functions.items, unit + 1..) |symbol, node| {
        try w.print("!{d} = distinct !DISubprogram(scope: !{d}, unit: !{d}, spFlags: DISPFlagDefinition, type: !DISubroutineType(types: !{{null}}), ", .{ node, unit, unit });
        const f = methodOf(ir, symbol) orelse {
            try w.print("name: \"{s}\", file: !DIFile(filename: \"zjar\", directory: \".\"), flags: DIFlagArtificial)\n", .{symbol});
            continue;
        };
        var name: std.ArrayList(u8) = .empty;
        try npe.appendMethod(arena, &name, f.class_name, f.method_name, f.descriptor);
        try w.print("name: \"{f}\", linkageName: \"{f}\", ", .{ Text{ .bytes = f.method_name }, Text{ .bytes = name.items } });
        const trace = f.trace orelse {
            try w.writeAll("file: !DIFile(filename: \"zjar\", directory: \".\"), flags: DIFlagArtificial)\n");
            continue;
        };
        const package = if (std.mem.lastIndexOfScalar(u8, f.class_name, '/')) |slash| f.class_name[0 .. slash + 1] else "";
        const first = if (f.blocks.len == 0) 0 else @max(f.blocks[0].line(0), 0);
        try w.print("file: !DIFile(filename: \"{f}{f}\", directory: \".\"), line: {d}, scopeLine: {d})\n", .{
            Text{ .bytes = package }, Text{ .bytes = trace.file orelse "Unknown Source" }, first, first,
        });
    }
}

/// The method with the code of this function. One that only locks for another
/// function is none, so a method is there once.
fn methodOf(ir: *const lower.Ir, symbol: []const u8) ?lower.Func {
    const prefix = "zjar_f";
    if (!std.mem.startsWith(u8, symbol, prefix)) return null;
    const locked = std.mem.endsWith(u8, symbol, "_locked");
    const number = symbol[prefix.len .. symbol.len - if (locked) "_locked".len else 0];
    const f = ir.funcs[std.fmt.parseInt(usize, number, 10) catch return null];
    return if (ir.threads != null and f.locks != .nothing and !locked) null else f;
}

/// The inside of a string of LLVM IR.
const Text = struct {
    bytes: []const u8,

    pub fn format(text: Text, w: *Writer) Writer.Error!void {
        for (text.bytes) |c| switch (c) {
            ' '...'!', '#'...'[', ']'...'~' => try w.writeByte(c),
            else => try w.print("\\{X:0>2}", .{c}),
        };
    }
};

const t = std.testing;

test "instructions get the line before them, a switch gets one, helpers get none" {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var out: Writer.Allocating = .init(arena.allocator());
    const f: lower.Func = .{ .class_name = "a/Main", .method_name = "run", .descriptor = "([ILjava/lang/String;)V", .params = &.{ .ref, .ref }, .result = null, .vals = &.{}, .blocks = &.{}, .trace = .{ .code = undefined, .file = "M \".java" } };
    const ir: lower.Ir = .{ .funcs = &.{f} };
    try annotate(arena.allocator(), &ir,
        \\define internal i1 @zjar_helper() {
        \\  ret i1 true
        \\}
        \\
        \\define internal void @zjar_f0(ptr %a0, ptr %a1) #0 {
        \\entry:
        \\  br label %b0
        \\b0:
    ++ "\n\x017\n" ++
        \\  switch i32 %v1, label %b1 [
        \\    i32 1, label %b2
        \\  ]
        \\}
        \\
        \\define void @zjar_entry() #0 {
        \\  ret void
        \\}
        \\
    , &out.writer);
    const text = out.written();
    try t.expect(std.mem.startsWith(u8, text,
        \\define internal i1 @zjar_helper() {
        \\  ret i1 true
        \\}
        \\
        \\define internal void @zjar_f0(ptr %a0, ptr %a1) #0 !dbg !101 {
        \\entry:
        \\  br label %b0, !dbg !DILocation(line: 0, scope: !101)
        \\b0:
        \\  switch i32 %v1, label %b1 [
        \\    i32 1, label %b2
        \\  ], !dbg !DILocation(line: 7, scope: !101)
        \\}
        \\
        \\define void @zjar_entry() #0 !dbg !102 {
        \\  ret void, !dbg !DILocation(line: 0, scope: !102)
        \\}
        \\
    ));
    for ([_][]const u8{
        "name: \"run\", linkageName: \"a.Main.run(int[], String)\", file: !DIFile(filename: \"a/M \\22.java\"",
        "name: \"zjar_entry\", file: !DIFile(filename: \"zjar\"",
    }) |part| try t.expect(std.mem.indexOf(u8, text, part) != null);
}
