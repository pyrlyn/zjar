//! `zjar inspect`: reports what a JAR contains without executing bytecode,
//! invoking a linker or writing anything (plan.md section 2, task 7).
//!
//! This first version covers the archive, the manifest and class-file
//! headers. CFG, verifier and reachability output land with those stages.

const std = @import("std");
const zip = @import("zip.zig");
const manifest = @import("manifest.zig");

/// Milestone 1 baseline: Java 17 class files (plan.md section 2). Whether
/// other major versions are accepted is open question 3; inspect only reports.
pub const baseline_major: u16 = 61;

pub const Diagnostic = struct {
    /// JAR entry the error concerns, if any.
    entry: ?[]const u8 = null,
    /// 1-based manifest line, if the error concerns the manifest.
    line: ?usize = null,
};

pub const ClassHeader = struct { minor: u16, major: u16 };

pub const ClassHeaderError = error{ TruncatedClassHeader, BadClassMagic };

pub fn classHeader(bytes: []const u8) ClassHeaderError!ClassHeader {
    if (bytes.len < 8) return error.TruncatedClassHeader;
    if (std.mem.readInt(u32, bytes[0..4], .big) != 0xCAFEBABE) return error.BadClassMagic;
    return .{
        .minor = std.mem.readInt(u16, bytes[4..6], .big),
        .major = std.mem.readInt(u16, bytes[6..8], .big),
    };
}

pub const Error = zip.Error || manifest.Error || ClassHeaderError || std.Io.Writer.Error;

/// Writes the inspection report for the archive `bytes` (named `label`) to `out`.
pub fn run(
    gpa: std.mem.Allocator,
    label: []const u8,
    bytes: []const u8,
    out: *std.Io.Writer,
    diag: *Diagnostic,
) Error!void {
    var failed: ?[]const u8 = null;
    var archive = zip.open(gpa, bytes, .{}, &failed) catch |err| {
        diag.entry = failed;
        return err;
    };
    defer archive.deinit(gpa);

    var n_class: usize = 0;
    var n_dir: usize = 0;
    var n_other: usize = 0;
    // Class-file versions seen, keyed by (major << 16 | minor).
    var versions: std.AutoArrayHashMapUnmanaged(u32, usize) = .empty;
    defer versions.deinit(gpa);

    for (archive.entries) |*e| {
        if (e.isDirectory()) {
            n_dir += 1;
        } else if (std.mem.endsWith(u8, e.name, ".class")) {
            n_class += 1;
            diag.entry = e.name;
            const data = try archive.read(gpa, e);
            defer gpa.free(data);
            const h = try classHeader(data);
            const gop = try versions.getOrPut(gpa, (@as(u32, h.major) << 16) | h.minor);
            if (!gop.found_existing) gop.value_ptr.* = 0;
            gop.value_ptr.* += 1;
        } else {
            n_other += 1;
        }
    }
    diag.entry = null;

    try out.print("archive: {s}\n", .{label});
    try out.print("entries: {d} (classes {d}, directories {d}, other {d})\n", .{ archive.entries.len, n_class, n_dir, n_other });

    var notes: std.ArrayList([]const u8) = .empty;
    defer {
        for (notes.items) |n| gpa.free(n);
        notes.deinit(gpa);
    }

    const mf_name = "META-INF/MANIFEST.MF";
    if (archive.find(mf_name)) |e| {
        diag.entry = mf_name;
        const data = try archive.read(gpa, e);
        defer gpa.free(data);
        var line: usize = 0;
        var m = manifest.parse(gpa, data, &line) catch |err| {
            diag.line = line;
            return err;
        };
        defer m.deinit();
        diag.entry = null;

        if (m.get("Main-Class")) |main_class| {
            try out.print("main-class: {s}\n", .{main_class});
            const path = try std.mem.concat(gpa, u8, &.{ main_class, ".class" });
            defer gpa.free(path);
            std.mem.replaceScalar(u8, path[0..main_class.len], '.', '/');
            if (archive.find(path) == null)
                try notes.append(gpa, try std.fmt.allocPrint(gpa, "Main-Class {s} has no entry {s}", .{ main_class, path }));
        } else {
            try out.writeAll("main-class: none (pass --main-class once build exists)\n");
        }
        if (m.get("Multi-Release")) |v| if (std.ascii.eqlIgnoreCase(v, "true"))
            try notes.append(gpa, try gpa.dupe(u8, "Multi-Release: true (multi-release JARs are refused in milestone 1)"));
        if (m.get("Class-Path")) |v|
            try notes.append(gpa, try std.fmt.allocPrint(gpa, "Class-Path: {s} (external classpath is refused in milestone 1)", .{v}));
    } else {
        try out.writeAll("main-class: none (no META-INF/MANIFEST.MF)\n");
    }

    try out.writeAll("class-file versions:\n");
    if (versions.count() == 0) try out.writeAll("  none\n");
    for (versions.keys(), versions.values()) |key, count| {
        const major: u16 = @intCast(key >> 16);
        const minor: u16 = @truncate(key);
        try out.print("  {d}.{d}: {d} class(es)\n", .{ major, minor, count });
        if (minor == 0xffff)
            try notes.append(gpa, try std.fmt.allocPrint(gpa, "preview class files (major {d}, minor 65535) are refused", .{major}))
        else if (major != baseline_major)
            try notes.append(gpa, try std.fmt.allocPrint(gpa, "major version {d} differs from the milestone 1 baseline {d} (accepted set: plan.md open question 3)", .{ major, baseline_major }));
    }

    try out.writeAll("notes:\n");
    if (notes.items.len == 0) try out.writeAll("  none\n");
    for (notes.items) |n| try out.print("  - {s}\n", .{n});
}

const t = std.testing;

fn inspectToString(bytes: []const u8, diag: *Diagnostic) ![]u8 {
    var w: std.Io.Writer.Allocating = .init(t.allocator);
    defer w.deinit();
    try run(t.allocator, "t.jar", bytes, &w.writer, diag);
    return w.toOwnedSlice();
}

const class61 = "\xca\xfe\xba\xbe\x00\x00\x00\x3d";

test "report for a minimal executable JAR" {
    const bytes = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/", .data = "" },
        .{ .name = "META-INF/MANIFEST.MF", .data = "Manifest-Version: 1.0\r\nMain-Class: com.example.Main\r\n\r\n" },
        .{ .name = "com/example/Main.class", .data = class61 },
        .{ .name = "com/example/Util.class", .data = class61 },
    }, "");
    defer t.allocator.free(bytes);
    var diag: Diagnostic = .{};
    const report = try inspectToString(bytes, &diag);
    defer t.allocator.free(report);
    try t.expectEqualStrings(
        \\archive: t.jar
        \\entries: 4 (classes 2, directories 1, other 1)
        \\main-class: com.example.Main
        \\class-file versions:
        \\  61.0: 2 class(es)
        \\notes:
        \\  none
        \\
    , report);
}

test "milestone 1 refusals are reported as notes" {
    const bytes = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/MANIFEST.MF", .data = "Main-Class: a.Missing\nMulti-Release: true\nClass-Path: lib.jar\n" },
        .{ .name = "a/Old.class", .data = "\xca\xfe\xba\xbe\x00\x00\x00\x34" },
        .{ .name = "a/Preview.class", .data = "\xca\xfe\xba\xbe\xff\xff\x00\x3d" },
    }, "");
    defer t.allocator.free(bytes);
    var diag: Diagnostic = .{};
    const report = try inspectToString(bytes, &diag);
    defer t.allocator.free(report);
    try t.expect(std.mem.indexOf(u8, report, "Main-Class a.Missing has no entry a/Missing.class") != null);
    try t.expect(std.mem.indexOf(u8, report, "Multi-Release: true") != null);
    try t.expect(std.mem.indexOf(u8, report, "Class-Path: lib.jar") != null);
    try t.expect(std.mem.indexOf(u8, report, "major version 52 differs") != null);
    try t.expect(std.mem.indexOf(u8, report, "preview class files") != null);
}

test "errors name the offending entry and manifest line" {
    var diag: Diagnostic = .{};
    const bad_class = try zip.testing.build(t.allocator, &.{.{ .name = "x/Y.class", .data = "nope" }}, "");
    defer t.allocator.free(bad_class);
    try t.expectError(error.TruncatedClassHeader, inspectToString(bad_class, &diag));
    try t.expectEqualStrings("x/Y.class", diag.entry.?);

    diag = .{};
    const bad_mf = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/MANIFEST.MF", .data = "Manifest-Version: 1.0\nbroken\n" },
    }, "");
    defer t.allocator.free(bad_mf);
    try t.expectError(error.InvalidHeader, inspectToString(bad_mf, &diag));
    try t.expectEqualStrings("META-INF/MANIFEST.MF", diag.entry.?);
    try t.expectEqual(@as(?usize, 2), diag.line);
}

// Coverage-guided fuzzing of the whole inspect path (ZIP, deflate, manifest,
// class headers): `zig build test --fuzz`. A plain `zig build test` runs it
// once on a single input as a smoke test.
test "fuzz inspect" {
    try std.testing.fuzz({}, fuzzInspect, .{});
}

fn fuzzInspect(_: void, smith: *std.testing.Smith) !void {
    var buf: [4096]u8 = undefined;
    const n = smith.slice(&buf);
    var w: std.Io.Writer.Allocating = .init(t.allocator);
    defer w.deinit();
    var diag: Diagnostic = .{};
    run(t.allocator, "fuzz.jar", buf[0..n], &w.writer, &diag) catch {};
}
