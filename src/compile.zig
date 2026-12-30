//! `zjar build`: one JAR and its class path, the milestone 1 subset, one arm64 Mach-O.
//!
//! A failure leaves the output path untouched. There is no JVM fallback.

const std = @import("std");
const builtin = @import("builtin");
const Allocator = std.mem.Allocator;
const Io = std.Io;
const classpath = @import("classpath.zig");
const library = @import("library.zig");
const program = @import("program.zig");
const lower = @import("lower.zig");
const llvm_emit = @import("llvm_emit.zig");
const link = @import("link.zig");
const diagnostic = @import("diagnostic.zig");

pub const Diag = struct {
    program: program.Diag = .{},
    /// Toolchain stderr, when the failure is the compiler or the linker.
    detail: std.ArrayList(u8) = .empty,

    pub fn deinit(d: *Diag, gpa: Allocator) void {
        d.program.deinit(gpa);
        d.detail.deinit(gpa);
    }

    pub fn location(d: *const Diag) diagnostic.Location {
        return d.program.location();
    }
};

pub fn compile(
    gpa: Allocator,
    io: Io,
    path: *const classpath.ClassPath,
    main_override: ?[]const u8,
    ownership: ?program.Declarations,
    reflect: ?program.Declarations,
    output_path: []const u8,
    level: link.Level,
    zig_exe: []const u8,
    diag: *Diag,
) !void {
    // Before any work: on another host nothing below can succeed.
    if (!link.hostSupported(builtin.cpu.arch, builtin.os.tag)) return error.WrongHost;
    const main_name = path.start orelse main_override orelse path.mainClass() orelse return error.MainClassMissing;
    var loaded = program.load(gpa, path, main_name, .{ .check_versions = true, .ownership = ownership, .reflect = reflect }, &diag.program) catch |err| return err;
    defer loaded.deinit();
    if (loaded.skipped) return error.UnsupportedClassVersion;

    var arena = std.heap.ArenaAllocator.init(gpa);
    defer arena.deinit();
    const ir = try lower.lower(arena.allocator(), &loaded);
    var text: Io.Writer.Allocating = .init(gpa);
    defer text.deinit();
    llvm_emit.emit(&ir, &text.writer) catch return error.OutOfMemory;
    // Only a program that can ask for a resource has them.
    const resources = if (std.mem.indexOf(u8, text.written(), "@zjar_find_resource") == null) null else try program.resources(gpa, path, std.mem.indexOf(u8, text.written(), "@zjar_next_resource") != null, &diag.program);
    const references = for (ir.classes) |class| {
        if (std.mem.eql(u8, class.name, library.reference)) break true;
    } else false;
    try link.link(gpa, io, zig_exe, text.written(), resources, output_path, level, ir.weak.len != 0, references, &diag.detail);
}
