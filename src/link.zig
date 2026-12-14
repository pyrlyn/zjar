//! Link textual LLVM IR to an arm64 Mach-O with the Zig 0.17.1 clang.
//!
//! The compiler and the linker are `zig clang` and `zig cc` from the Zig
//! binary that built zjar. Work happens in a scratch directory. The output
//! path is replaced only after the file is a 64-bit arm64 executable.

const std = @import("std");
const builtin = @import("builtin");
const Allocator = std.mem.Allocator;
const Io = std.Io;

pub const Level = enum { none, speed };

pub const LinkError = error{
    WrongHost,
    ToolchainFailed,
    BadMachO,
    OutOfMemory,
} || std.process.RunError || Io.Dir.WriteFileError || Io.Dir.ReadFileAllocError ||
    Io.Dir.DeleteTreeError || Io.Dir.CreateDirPathError || Io.Dir.RenameError ||
    Io.Cancelable || Io.UnexpectedError;

const shim =
    \\#include <stdio.h>
    \\#include <stdint.h>
    \\void zjar_println_int(int32_t v) {
    \\    printf("%d\n", (int)v);
    \\    fflush(stdout);
    \\}
    \\extern void zjar_entry(void);
    \\int main(void) {
    \\    zjar_entry();
    \\    return 0;
    \\}
;

pub fn link(
    gpa: Allocator,
    io: Io,
    zig_exe: []const u8,
    ir: []const u8,
    output_path: []const u8,
    level: Level,
    detail: *std.ArrayList(u8),
) LinkError!void {
    if (builtin.cpu.arch != .aarch64 or builtin.os.tag != .macos) return error.WrongHost;
    const opt: []const u8 = if (level == .speed) "-O2" else "-O0";
    const scratch = try std.fmt.allocPrint(gpa, "{s}.zjar-tmp", .{output_path});
    defer gpa.free(scratch);
    const cwd = Io.Dir.cwd();
    cwd.deleteTree(io, scratch) catch {};
    try cwd.createDirPath(io, scratch);
    defer cwd.deleteTree(io, scratch) catch {};

    const ll = try std.fmt.allocPrint(gpa, "{s}/program.ll", .{scratch});
    defer gpa.free(ll);
    const cc = try std.fmt.allocPrint(gpa, "{s}/shim.c", .{scratch});
    defer gpa.free(cc);
    const bin = try std.fmt.allocPrint(gpa, "{s}/linked", .{scratch});
    defer gpa.free(bin);
    try cwd.writeFile(io, .{ .sub_path = ll, .data = ir });
    try cwd.writeFile(io, .{ .sub_path = cc, .data = shim });

    try runTool(gpa, io, scratch, detail, &.{
        zig_exe, "clang", "-target", "arm64-apple-macosx15.0.0", opt, "-c", "-x", "ir", "program.ll", "-o", "program.o",
    });
    try runTool(gpa, io, scratch, detail, &.{
        zig_exe, "cc", "-target", "aarch64-macos", opt, "shim.c", "program.o", "-o", "linked",
    });

    const bytes = try cwd.readFileAlloc(io, bin, gpa, .limited(64 * 1024 * 1024));
    defer gpa.free(bytes);
    if (!isArm64Executable(bytes)) return error.BadMachO;
    try cwd.rename(bin, cwd, output_path, io);
}

fn runTool(
    gpa: Allocator,
    io: Io,
    cwd_path: []const u8,
    detail: *std.ArrayList(u8),
    argv: []const []const u8,
) !void {
    const result = try std.process.run(gpa, io, .{
        .argv = argv,
        .cwd = .{ .path = cwd_path },
        .timeout = .{ .duration = .{ .raw = .fromSeconds(60), .clock = .awake } },
        .stdout_limit = .limited(1 << 20),
        .stderr_limit = .limited(1 << 20),
    });
    defer gpa.free(result.stdout);
    defer gpa.free(result.stderr);
    if (result.term.success()) return;
    detail.clearRetainingCapacity();
    try detail.appendSlice(gpa, result.stderr);
    return error.ToolchainFailed;
}

fn isArm64Executable(bytes: []const u8) bool {
    if (bytes.len < 16) return false;
    const magic = std.mem.readInt(u32, bytes[0..4], .little);
    const cpu = std.mem.readInt(u32, bytes[4..8], .little);
    const filetype = std.mem.readInt(u32, bytes[12..16], .little);
    // MH_MAGIC_64, CPU_TYPE_ARM64, MH_EXECUTE.
    return magic == 0xfeedfacf and cpu == 0x0100000c and filetype == 2;
}
