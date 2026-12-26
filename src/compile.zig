//! `zjar build`: one JAR, the milestone 1 subset, one arm64 Mach-O.
//!
//! A failure leaves the output path untouched. There is no JVM fallback.

const std = @import("std");
const builtin = @import("builtin");
const Allocator = std.mem.Allocator;
const Io = std.Io;
const zip = @import("zip.zig");
const manifest = @import("manifest.zig");
const program = @import("program.zig");
const lower = @import("lower.zig");
const llvm_emit = @import("llvm_emit.zig");
const link = @import("link.zig");
const diagnostic = @import("diagnostic.zig");

pub const Diag = struct {
    program: program.Diag = .{},
    /// 1-based line, when the manifest cannot be parsed.
    manifest_line: ?usize = null,
    /// Toolchain stderr, when the failure is the compiler or the linker.
    detail: std.ArrayList(u8) = .empty,

    pub fn deinit(d: *Diag, gpa: Allocator) void {
        d.program.deinit(gpa);
        d.detail.deinit(gpa);
    }

    pub fn location(d: *const Diag) diagnostic.Location {
        var at = d.program.location();
        if (d.manifest_line) |line| at.line = line;
        return at;
    }
};

pub fn compile(
    gpa: Allocator,
    io: Io,
    bytes: []const u8,
    main_override: ?[]const u8,
    ownership: ?program.Ownership,
    output_path: []const u8,
    level: link.Level,
    zig_exe: []const u8,
    diag: *Diag,
) !void {
    // Before any work: on another host nothing below can succeed.
    if (!link.hostSupported(builtin.cpu.arch, builtin.os.tag)) return error.WrongHost;
    const main_name = try mainClass(gpa, bytes, main_override, diag);
    defer gpa.free(main_name);
    var loaded = program.load(gpa, bytes, main_name, .{ .require_java_17 = true, .ownership = ownership }, &diag.program) catch |err| return err;
    defer loaded.deinit();
    if (loaded.skipped) return error.ClassVersionNotBaseline;

    var arena = std.heap.ArenaAllocator.init(gpa);
    defer arena.deinit();
    const ir = try lower.lower(arena.allocator(), &loaded);
    var text: Io.Writer.Allocating = .init(gpa);
    defer text.deinit();
    llvm_emit.emit(&ir, &text.writer) catch return error.OutOfMemory;
    try link.link(gpa, io, zig_exe, text.written(), output_path, level, ir.weak.len != 0, &diag.detail);
}

fn mainClass(gpa: Allocator, bytes: []const u8, override: ?[]const u8, diag: *Diag) ![]u8 {
    var failed: ?[]const u8 = null;
    var archive = zip.open(gpa, bytes, .{}, &failed) catch |err| {
        if (failed) |name| diag.program.entry = try gpa.dupe(u8, name);
        return err;
    };
    defer archive.deinit(gpa);
    const entry = archive.find("META-INF/MANIFEST.MF") orelse
        return gpa.dupe(u8, override orelse return error.MainClassMissing);
    const data = archive.read(gpa, entry) catch |err| {
        diag.program.entry = try gpa.dupe(u8, entry.name);
        return err;
    };
    defer gpa.free(data);
    var line: usize = 0;
    var mf = manifest.parse(gpa, data, &line) catch |err| {
        diag.program.entry = try gpa.dupe(u8, "META-INF/MANIFEST.MF");
        diag.manifest_line = line;
        return err;
    };
    defer mf.deinit();
    if (mf.get("Multi-Release")) |v| if (std.ascii.eqlIgnoreCase(v, "true")) {
        diag.program.entry = try gpa.dupe(u8, "META-INF/MANIFEST.MF");
        return error.MultiReleaseUnsupported;
    };
    if (mf.get("Class-Path") != null) {
        diag.program.entry = try gpa.dupe(u8, "META-INF/MANIFEST.MF");
        return error.ClassPathUnsupported;
    }
    return gpa.dupe(u8, override orelse mf.mainClass() orelse return error.MainClassMissing);
}

test "a manifest that cannot be read is named" {
    const t = std.testing;
    const bytes = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/MANIFEST.MF", .data = "Main-Class: a.B\n", .crc_override = 1 },
    }, "");
    defer t.allocator.free(bytes);
    var diag: Diag = .{};
    defer diag.deinit(t.allocator);
    try t.expectError(error.CrcMismatch, mainClass(t.allocator, bytes, null, &diag));
    try t.expectEqualStrings("META-INF/MANIFEST.MF", diag.location().entry.?);
}
