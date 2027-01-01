//! Build an arm64 Mach-O using the Zig 0.17.1 executable that built zjar.
//!
//! `zig clang` compiles LLVM IR into an object. `zig cc` compiles runtime.c,
//! and fdlibm.c and characters.c if the program needs them, and links the
//! executable. If the program can ask for resources, runtime.c includes them.
//! Work happens in a new scratch directory next to the output. The output path is replaced, by a rename, only after the file
//! is a 64-bit arm64 executable. `-g0` keeps paths and timestamps of the
//! build machine out of it, so the same input gives the same bytes.

const std = @import("std");
const Allocator = std.mem.Allocator;
const Io = std.Io;
const llvm_emit = @import("llvm_emit.zig");

pub const Level = enum { none, speed };

pub const LinkError = error{
    ToolchainMissing,
    ToolchainFailed,
    OutputDirMissing,
    BadMachO,
    OutOfMemory,
} || Io.Dir.WriteFileError || Io.Dir.ReadFileAllocError ||
    Io.Dir.DeleteTreeError || Io.Dir.CreateDirError || Io.Dir.CreateDirPathError || Io.Dir.RenameError ||
    Io.Cancelable || Io.UnexpectedError;

const runtime = @embedFile("runtime.c");
const fdlibm = @embedFile("fdlibm.c");
// Only a program that asks for the class or the case of a character gets
// these, which runtime.c includes.
const characters = [_]struct { []const u8, []const u8 }{
    .{ "characters.c", @embedFile("characters.c") },
    .{ "character_tables.h", @embedFile("character_tables.h") },
};

/// M1 builds target the macOS arm64 host. The CLI has no target selector,
/// so a different host results in WrongHost.
pub fn hostSupported(arch: std.Target.Cpu.Arch, os: std.Target.Os.Tag) bool {
    return arch == .aarch64 and os == .macos;
}

pub fn link(
    gpa: Allocator,
    io: Io,
    zig_exe: []const u8,
    ir: []const u8,
    resources: ?[]const u8,
    output_path: []const u8,
    level: Level,
    debug_info: bool,
    weak_fields: bool,
    references: bool,
    detail: *std.ArrayList(u8),
) LinkError!void {
    const opt: []const u8 = if (level == .speed) "-O2" else "-O0";
    // A random name, created exclusively: whatever is already there is not ours.
    var nonce: u64 = undefined;
    io.random(std.mem.asBytes(&nonce));
    const scratch = try std.fmt.allocPrint(gpa, "{s}.zjar-{x:0>16}", .{ output_path, nonce });
    defer gpa.free(scratch);
    const cwd = Io.Dir.cwd();
    cwd.createDir(io, scratch, .default_dir) catch |err| return switch (err) {
        error.FileNotFound => error.OutputDirMissing,
        else => err,
    };
    defer cwd.deleteTree(io, scratch) catch {};

    const ll = try std.fmt.allocPrint(gpa, "{s}/program.ll", .{scratch});
    defer gpa.free(ll);
    const cc = try std.fmt.allocPrint(gpa, "{s}/runtime.c", .{scratch});
    defer gpa.free(cc);
    const bin = try std.fmt.allocPrint(gpa, "{s}/linked", .{scratch});
    defer gpa.free(bin);
    try cwd.writeFile(io, .{ .sub_path = ll, .data = ir });
    try cwd.writeFile(io, .{ .sub_path = cc, .data = runtime });

    try runTool(gpa, io, scratch, detail, &.{
        zig_exe,  "clang",            "-target",    llvm_emit.triple,     opt,
        // At -O0 LLVM would take the selectors that write no records for stack
        // traces.
        "-mllvm", "-fast-isel=false", "-mllvm",     "-global-isel=false", "-c",
        "-x",     "ir",               "program.ll", "-o",                 "program.o",
    });
    // Rule 5 of docs/arc-weak-policy.md: only debug builds report leaks.
    const leaks: []const u8 = if (level == .speed) "-UZJAR_REPORT_LEAKS" else "-DZJAR_REPORT_LEAKS";
    const weak: []const u8 = if (weak_fields) "-DZJAR_WEAK_FIELDS" else "-UZJAR_WEAK_FIELDS";
    const refers: []const u8 = if (references) "-DZJAR_REFERENCES" else "-UZJAR_REFERENCES";
    const has_characters = std.mem.indexOf(u8, ir, "@zjar_character_") != null;
    if (has_characters) for (characters) |file| {
        const path = try std.fmt.allocPrint(gpa, "{s}/{s}", .{ scratch, file[0] });
        defer gpa.free(path);
        try cwd.writeFile(io, .{ .sub_path = path, .data = file[1] });
    };
    const classes: []const u8 = if (has_characters) "-DZJAR_CHARACTERS" else "-UZJAR_CHARACTERS";
    if (resources) |bytes| {
        const path = try std.fmt.allocPrint(gpa, "{s}/resources", .{scratch});
        defer gpa.free(path);
        try cwd.writeFile(io, .{ .sub_path = path, .data = bytes });
    }
    const with_resources: []const u8 = if (resources != null) "-DZJAR_RESOURCES" else "-UZJAR_RESOURCES";
    // Something has to look for circles through objects from streams.
    const circles: []const u8 = if (std.mem.indexOf(u8, ir, "call void @zjar_no_circle(") != null) "-DZJAR_CIRCLES" else "-UZJAR_CIRCLES";
    // `Thread` has reached the program.
    const threads: []const u8 = if (std.mem.indexOf(u8, ir, "@zjar_thread_enter") != null) "-DZJAR_THREADS" else "-UZJAR_THREADS";
    if (std.mem.eql(u8, threads, "-DZJAR_THREADS")) {
        const path = try std.fmt.allocPrint(gpa, "{s}/threads.c", .{scratch});
        defer gpa.free(path);
        try cwd.writeFile(io, .{ .sub_path = path, .data = @embedFile("threads.c") });
    }
    const tls: []const u8 = if (std.mem.indexOf(u8, ir, "@zjar_tls_") != null) "-DZJAR_TLS" else "-UZJAR_TLS";
    if (std.mem.eql(u8, tls, "-DZJAR_TLS")) {
        const path = try std.fmt.allocPrint(gpa, "{s}/tls.c", .{scratch});
        defer gpa.free(path);
        try cwd.writeFile(io, .{ .sub_path = path, .data = @embedFile("tls.c") });
    }
    const compile = [_][]const u8{
        zig_exe, "cc", "-target", llvm_emit.zig_target, opt, "-g0", "-fno-omit-frame-pointer", leaks, weak, refers, classes, with_resources, circles, threads, tls, "runtime.c", "program.o", "-o", "linked",
    };
    // Only a program that uses one of its functions gets fdlibm.
    if (std.mem.indexOf(u8, ir, "@fdlibm_") != null) {
        const math = try std.fmt.allocPrint(gpa, "{s}/fdlibm.c", .{scratch});
        defer gpa.free(math);
        try cwd.writeFile(io, .{ .sub_path = math, .data = fdlibm });
        try runTool(gpa, io, scratch, detail, &(compile ++ .{"fdlibm.c"}));
    } else {
        try runTool(gpa, io, scratch, detail, &compile);
    }

    var header: [16]u8 = undefined;
    const start = cwd.readFile(io, bin, &header) catch |err| switch (err) {
        // A successful linker must have produced an executable.
        error.FileNotFound => return error.BadMachO,
        else => return err,
    };
    if (!isArm64Executable(start)) return error.BadMachO;
    if (debug_info) try writeSymbols(gpa, io, scratch, output_path, ir, opt, detail);
    try cwd.rename(bin, cwd, output_path, io);
}

/// Moves the debug information to `<output>.dSYM`, where debuggers look for
/// it. What the linker wrote only names object files that are about to go.
fn writeSymbols(gpa: Allocator, io: Io, scratch: []const u8, output_path: []const u8, ir: []const u8, opt: []const u8, detail: *std.ArrayList(u8)) LinkError!void {
    try runTool(gpa, io, scratch, detail, &.{ "/usr/bin/dsymutil", "linked", "-o", "symbols" });
    const cwd = Io.Dir.cwd();
    // A debugger takes the file with the identifier of the program. The linker
    // made it from the path and the time of the object files too, and the same
    // input has to give the same executable.
    var hash: std.crypto.hash.sha2.Sha256 = .init(.{});
    for ([_][]const u8{ ir, runtime, opt }) |bytes| hash.update(bytes);
    const digest = hash.finalResult();
    for ([_][]const u8{ "linked", "symbols/Contents/Resources/DWARF/linked" }) |name| {
        const path = try std.fmt.allocPrint(gpa, "{s}/{s}", .{ scratch, name });
        defer gpa.free(path);
        const bytes = try cwd.readFileAlloc(io, path, gpa, .unlimited);
        defer gpa.free(bytes);
        const id = identifier(bytes) orelse return error.BadMachO;
        @memcpy(id, digest[0..16]);
        // The bits that say that it was made from a hash.
        id[6] = id[6] & 0x0f | 0x80;
        id[8] = id[8] & 0x3f | 0x80;
        // Into the same file, which can be executed.
        try cwd.writeFile(io, .{ .sub_path = path, .data = bytes, .flags = .{ .truncate = false } });
    }
    // This signs the program again too.
    try runTool(gpa, io, scratch, detail, &.{ "/usr/bin/strip", "-S", "linked" });
    const folder = try std.fmt.allocPrint(gpa, "{s}.dSYM/Contents/Resources/DWARF", .{output_path});
    defer gpa.free(folder);
    try cwd.createDirPath(io, folder);
    // The file has the name of the program.
    for ([_][]const u8{ "Resources/DWARF/linked", "Info.plist" }, [_][]const u8{ "Resources/DWARF/", "Info.plist" }, [_][]const u8{ std.fs.path.basename(output_path), "" }) |from, to, name| {
        const source = try std.fmt.allocPrint(gpa, "{s}/symbols/Contents/{s}", .{ scratch, from });
        defer gpa.free(source);
        const target = try std.fmt.allocPrint(gpa, "{s}.dSYM/Contents/{s}{s}", .{ output_path, to, name });
        defer gpa.free(target);
        try cwd.rename(source, cwd, target, io);
    }
}

/// The UUID in a Mach-O file.
fn identifier(bytes: []u8) ?*[16]u8 {
    const header = 32;
    const uuid = 0x1b;
    if (bytes.len < header) return null;
    var at: usize = header;
    for (0..std.mem.readInt(u32, bytes[16..20], .little)) |_| {
        if (bytes.len - at < 8) return null;
        const size = std.mem.readInt(u32, bytes[at + 4 ..][0..4], .little);
        if (size < 8 or size > bytes.len - at) return null;
        if (std.mem.readInt(u32, bytes[at..][0..4], .little) == uuid) return if (size < 24) null else bytes[at + 8 ..][0..16];
        at += size;
    }
    return null;
}

fn runTool(
    gpa: Allocator,
    io: Io,
    cwd_path: []const u8,
    detail: *std.ArrayList(u8),
    argv: []const []const u8,
) !void {
    const result = std.process.run(gpa, io, .{
        .argv = argv,
        .cwd = .{ .path = cwd_path },
        .timeout = .{ .duration = .{ .raw = .fromSeconds(60), .clock = .awake } },
        .stdout_limit = .limited(1 << 20),
        .stderr_limit = .limited(1 << 20),
    }) catch |err| switch (err) {
        error.FileNotFound => {
            detail.clearRetainingCapacity();
            try detail.print(gpa, "cannot run {s}", .{argv[0]});
            return error.ToolchainMissing;
        },
        error.OutOfMemory => return error.OutOfMemory,
        else => {
            try detail.print(gpa, "cannot run {s} {s}: {t}", .{ argv[0], argv[1], err });
            return error.ToolchainFailed;
        },
    };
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

const t = std.testing;

test "only macOS arm64 is a supported host" {
    try t.expect(hostSupported(.aarch64, .macos));
    try t.expect(!hostSupported(.x86_64, .macos));
    try t.expect(!hostSupported(.aarch64, .linux));
}

test "a toolchain failure keeps the existing output and leaves no scratch files" {
    var tmp = t.tmpDir(.{ .iterate = true });
    defer tmp.cleanup();
    try tmp.dir.writeFile(t.io, .{ .sub_path = "app", .data = "previous" });
    const output = try std.fmt.allocPrint(t.allocator, ".zig-cache/tmp/{s}/app", .{tmp.sub_path});
    defer t.allocator.free(output);

    const Case = struct { tool: []const u8, err: anyerror };
    for ([_]Case{
        .{ .tool = "/nonexistent/zig", .err = error.ToolchainMissing },
        .{ .tool = "/", .err = error.ToolchainFailed },
        .{ .tool = "/usr/bin/false", .err = error.ToolchainFailed },
        // Claims success without producing anything.
        .{ .tool = "/usr/bin/true", .err = error.BadMachO },
    }) |c| {
        var detail: std.ArrayList(u8) = .empty;
        defer detail.deinit(t.allocator);
        try t.expectError(c.err, link(t.allocator, t.io, c.tool, "", null, output, .none, false, false, false, &detail));
    }

    const kept = try tmp.dir.readFileAlloc(t.io, "app", t.allocator, .limited(64));
    defer t.allocator.free(kept);
    try t.expectEqualStrings("previous", kept);
    var it = tmp.dir.iterate();
    var files: usize = 0;
    while (try it.next(t.io)) |_| files += 1;
    try t.expectEqual(@as(usize, 1), files);
}

test "the identifier is found in a Mach-O file and in no other bytes" {
    var file: [72]u8 = @splat(0);
    std.mem.writeInt(u32, file[16..20], 2, .little);
    // A command of 16 bytes, then the UUID.
    std.mem.writeInt(u32, file[36..40], 16, .little);
    std.mem.writeInt(u32, file[48..52], 0x1b, .little);
    std.mem.writeInt(u32, file[52..56], 24, .little);
    try t.expectEqual(file[56..72], identifier(&file).?);
    try t.expectEqual(null, identifier(file[0..71]));
    try t.expectEqual(null, identifier(file[0..20]));
    std.mem.writeInt(u32, file[52..56], 16, .little);
    try t.expectEqual(null, identifier(&file));
    // A command without a length would be read for ever.
    std.mem.writeInt(u32, file[36..40], 0, .little);
    try t.expectEqual(null, identifier(&file));
}
