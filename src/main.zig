//! zjar command-line entry point.

const std = @import("std");
const Io = std.Io;
const zip = @import("zip.zig");
const inspect = @import("inspect.zig");
const classpath = @import("classpath.zig");
const compile = @import("compile.zig");
const link = @import("link.zig");
const program = @import("program.zig");
const build_options = @import("build_options");
const diagnostic = @import("diagnostic.zig");
const ExitCode = diagnostic.ExitCode;

pub const version = "0.0.0-dev";

const usage =
    \\usage: zjar inspect <app.jar> [--main-class <name>] [--ownership <file>]
    \\                    [--reflect <file>]
    \\                    [--class-path <file>:...] [--module-path <file>:...]
    \\       zjar build <app.jar> -o <output> [--main-class <name>] [--ownership <file>]
    \\                  [--class-path <file>:...] [--module-path <file>:...]
    \\                  [--reflect <file>] [--opt none|speed] [--debug]
    \\       zjar --version
    \\       zjar --help
    \\
    \\`build` writes an arm64 Mach-O for the milestone 1 subset. It does not
    \\fall back to a JVM. `--opt` defaults to none; speed is -O2.
    \\`--debug` also writes <output>.dSYM for debuggers.
    \\
;

pub fn main(init: std.process.Init) void {
    const arena = init.arena.allocator();
    const gpa = init.gpa;
    const io = init.io;
    const args = init.minimal.args.toSlice(arena) catch |err| {
        std.debug.print("zjar: error: {t}\n", .{err});
        std.process.exit(@backingInt(diagnostic.kindOf(err).exitCode()));
    };

    // Streaming, because the default writes a regular file from its start and
    // so over what the caller or the other stream wrote there.
    var stderr_buf: [1024]u8 = undefined;
    var stderr_w: Io.File.Writer = .initStreaming(.stderr(), io, &stderr_buf);
    const stderr = &stderr_w.interface;
    var stdout_buf: [4096]u8 = undefined;
    var stdout_w: Io.File.Writer = .initStreaming(.stdout(), io, &stdout_buf);
    const stdout = &stdout_w.interface;

    var code = run(gpa, io, args, stdout, stderr) catch |err| blk: {
        stderr.print("zjar: error: {t}\n", .{err}) catch {};
        break :blk diagnostic.kindOf(err).exitCode();
    };
    stdout.flush() catch {
        if (code == .success) code = .usage_or_io;
    };
    stderr.flush() catch {};
    std.process.exit(@backingInt(code));
}

fn run(gpa: std.mem.Allocator, io: Io, args: []const [:0]const u8, stdout: *Io.Writer, stderr: *Io.Writer) !ExitCode {
    if (args.len == 2 and (std.mem.eql(u8, args[1], "--help") or std.mem.eql(u8, args[1], "-h"))) {
        try stdout.writeAll(usage);
        return .success;
    }
    if (args.len == 2 and std.mem.eql(u8, args[1], "--version")) {
        try stdout.print("zjar {s}\n", .{version});
        return .success;
    }
    if (args.len >= 3 and std.mem.eql(u8, args[1], "build")) {
        return buildCmd(gpa, io, args, stderr);
    }
    if (args.len >= 3 and std.mem.eql(u8, args[1], "inspect")) {
        var opts: inspect.Options = .{};
        var ownership: ?[]const u8 = null;
        var reflect: ?[]const u8 = null;
        var class_path: ?[]const u8 = null;
        var module_path: ?[]const u8 = null;
        var rest = args[3..];
        while (rest.len >= 2) : (rest = rest[2..]) {
            if (opts.main_class == null and std.mem.eql(u8, rest[0], "--main-class")) {
                opts.main_class = rest[1];
            } else if (ownership == null and std.mem.eql(u8, rest[0], "--ownership")) {
                ownership = rest[1];
            } else if (reflect == null and std.mem.eql(u8, rest[0], "--reflect")) {
                reflect = rest[1];
            } else if (class_path == null and std.mem.eql(u8, rest[0], "--class-path")) {
                class_path = rest[1];
            } else if (module_path == null and std.mem.eql(u8, rest[0], "--module-path")) {
                module_path = rest[1];
            } else break;
        }
        if (rest.len != 0) {
            try stderr.writeAll(usage);
            return .usage_or_io;
        }
        return inspectCmd(gpa, io, args[2], opts, ownership, reflect, class_path, module_path, stdout, stderr);
    }
    try stderr.writeAll(usage);
    return .usage_or_io;
}

fn buildCmd(gpa: std.mem.Allocator, io: Io, args: []const [:0]const u8, stderr: *Io.Writer) !ExitCode {
    var jar: ?[]const u8 = null;
    var output: ?[]const u8 = null;
    var main_class: ?[]const u8 = null;
    var ownership: ?[]const u8 = null;
    var reflect: ?[]const u8 = null;
    var class_path: ?[]const u8 = null;
    var module_path: ?[]const u8 = null;
    var level: link.Level = .none;
    var debug_info = false;
    var i: usize = 2;
    while (i < args.len) : (i += 1) {
        if (std.mem.eql(u8, args[i], "-o") and i + 1 < args.len) {
            i += 1;
            output = args[i];
        } else if (std.mem.eql(u8, args[i], "--main-class") and i + 1 < args.len) {
            i += 1;
            main_class = args[i];
        } else if (std.mem.eql(u8, args[i], "--ownership") and i + 1 < args.len) {
            i += 1;
            ownership = args[i];
        } else if (std.mem.eql(u8, args[i], "--reflect") and i + 1 < args.len) {
            i += 1;
            reflect = args[i];
        } else if (std.mem.eql(u8, args[i], "--class-path") and i + 1 < args.len) {
            i += 1;
            class_path = args[i];
        } else if (std.mem.eql(u8, args[i], "--module-path") and i + 1 < args.len) {
            i += 1;
            module_path = args[i];
        } else if (std.mem.eql(u8, args[i], "--opt") and i + 1 < args.len) {
            i += 1;
            if (std.mem.eql(u8, args[i], "none")) {
                level = .none;
            } else if (std.mem.eql(u8, args[i], "speed")) {
                level = .speed;
            } else {
                try stderr.writeAll(usage);
                return .usage_or_io;
            }
        } else if (std.mem.eql(u8, args[i], "--debug")) {
            debug_info = true;
        } else if (jar == null and !std.mem.startsWith(u8, args[i], "-")) {
            jar = args[i];
        } else {
            try stderr.writeAll(usage);
            return .usage_or_io;
        }
    }
    const jar_path = jar orelse {
        try stderr.writeAll(usage);
        return .usage_or_io;
    };
    const out_path = output orelse {
        try stderr.writeAll(usage);
        return .usage_or_io;
    };

    if (sameFile(io, jar_path, out_path)) return reportReplaced(stderr, jar_path);
    if (ownership) |path| if (sameFile(io, path, out_path)) return reportReplaced(stderr, path);
    if (reflect) |path| if (sameFile(io, path, out_path)) return reportReplaced(stderr, path);
    const text = if (ownership) |path| readDeclarations(gpa, io, path) catch |err| return reportDeclarationsError(stderr, "ownership", path, err) else null;
    defer if (text) |t| gpa.free(t);
    const reflect_text = if (reflect) |path| readDeclarations(gpa, io, path) catch |err| return reportDeclarationsError(stderr, "reflection", path, err) else null;
    defer if (reflect_text) |t| gpa.free(t);
    const limits: zip.Limits = .{};
    const bytes = Io.Dir.cwd().readFileAlloc(io, jar_path, gpa, .limited(limits.max_archive_bytes)) catch |err| {
        return reportReadError(stderr, jar_path, err);
    };
    defer gpa.free(bytes);

    var arena: std.heap.ArenaAllocator = .init(gpa);
    defer arena.deinit();
    var pdiag: classpath.Diag = .{};
    const path = classpath.open(arena.allocator(), io, jar_path, bytes, class_path, module_path, main_class, &pdiag) catch |err| return reportError(stderr, jar_path, pdiag.at, err, null);

    for (path.elements[1..]) |*element| {
        if (element.archive != null and sameFile(io, element.label, out_path)) return reportReplaced(stderr, element.label);
    }

    var diag: compile.Diag = .{};
    defer diag.deinit(gpa);
    const declared: ?program.Declarations = if (text) |t| .{ .path = ownership.?, .text = t } else null;
    const reflected: ?program.Declarations = if (reflect_text) |t| .{ .path = reflect.?, .text = t } else null;
    compile.compile(gpa, io, &path, main_class, declared, reflected, out_path, level, debug_info, build_options.zig_exe, &diag) catch |err| {
        const code = try reportError(stderr, jar_path, diag.location(), err, main_class);
        const detail = std.mem.trimEnd(u8, diag.detail.items, "\n");
        if (detail.len != 0) try stderr.print("{s}\n", .{detail});
        return code;
    };
    return .success;
}

fn readDeclarations(gpa: std.mem.Allocator, io: Io, path: []const u8) Io.Dir.ReadFileAllocError![]u8 {
    return Io.Dir.cwd().readFileAlloc(io, path, gpa, .limited(1 << 20));
}

fn reportDeclarationsError(stderr: *Io.Writer, comptime kind: []const u8, path: []const u8, err: Io.Dir.ReadFileAllocError) !ExitCode {
    try stderr.print("zjar: error: {s}: I/O error: cannot read " ++ kind ++ " file: {t}\n", .{ path, err });
    return .usage_or_io;
}

/// Whether both paths lead to one name of one file, through symbolic links and
/// whatever the case of the letters if the file system ignores that. Another
/// hard link is another name, and writing to it keeps this one.
fn sameFile(io: Io, a: []const u8, b: []const u8) bool {
    var buffers: [2][Io.Dir.max_path_bytes]u8 = undefined;
    const cwd = Io.Dir.cwd();
    // An output that is not there yet replaces nothing.
    const first = cwd.realPathFile(io, a, &buffers[0]) catch return false;
    const second = cwd.realPathFile(io, b, &buffers[1]) catch return false;
    return std.mem.eql(u8, buffers[0][0..first], buffers[1][0..second]);
}

fn reportReplaced(stderr: *Io.Writer, input: []const u8) !ExitCode {
    try stderr.print("zjar: error: {s}: I/O error: the output would replace this input\n", .{input});
    return .usage_or_io;
}

fn reportReadError(stderr: *Io.Writer, path: []const u8, err: Io.Dir.ReadFileAllocError) !ExitCode {
    switch (err) {
        error.StreamTooLong => return reportError(stderr, path, .{}, error.ArchiveTooLarge, null),
        error.OutOfMemory => return reportError(stderr, path, .{}, err, null),
        else => {
            try stderr.print("zjar: error: {s}: I/O error: cannot read archive: {t}\n", .{ path, err });
            return .usage_or_io;
        },
    }
}

/// `zjar: error: <jar>[!/<entry>...]: <kind>: <error>`
fn reportError(stderr: *Io.Writer, jar_path: []const u8, at: diagnostic.Location, err: anyerror, main_override: ?[]const u8) !ExitCode {
    try stderr.writeAll("zjar: error: ");
    if (!at.outside and at.container == null) try stderr.print("{s}{s}", .{ jar_path, if (at.entry != null) "!/" else ": " });
    try diagnostic.write(stderr, at, err);
    try stderr.writeAll("\n");
    // The same invalid name can come from the command line or the manifest.
    if (err == error.BadMainClassName and main_override != null) return .usage_or_io;
    return diagnostic.kindOf(err).exitCode();
}

fn inspectCmd(gpa: std.mem.Allocator, io: Io, jar_path: []const u8, options: inspect.Options, ownership: ?[]const u8, reflect: ?[]const u8, class_path: ?[]const u8, module_path: ?[]const u8, stdout: *Io.Writer, stderr: *Io.Writer) !ExitCode {
    var opts = options;
    const text = if (ownership) |file| readDeclarations(gpa, io, file) catch |err| return reportDeclarationsError(stderr, "ownership", file, err) else null;
    defer if (text) |t| gpa.free(t);
    const reflect_text = if (reflect) |file| readDeclarations(gpa, io, file) catch |err| return reportDeclarationsError(stderr, "reflection", file, err) else null;
    defer if (reflect_text) |t| gpa.free(t);
    if (reflect_text) |t| opts.reflect = .{ .path = reflect.?, .text = t };
    if (text) |t| opts.ownership = .{ .path = ownership.?, .text = t };
    const limits: zip.Limits = .{};
    const bytes = Io.Dir.cwd().readFileAlloc(io, jar_path, gpa, .limited(limits.max_archive_bytes)) catch |err| {
        return reportReadError(stderr, jar_path, err);
    };
    defer gpa.free(bytes);

    var arena: std.heap.ArenaAllocator = .init(gpa);
    defer arena.deinit();
    var pdiag: classpath.Diag = .{};
    const path = classpath.open(arena.allocator(), io, jar_path, bytes, class_path, module_path, opts.main_class, &pdiag) catch |err| path: {
        if (diagnostic.kindOf(err) != .unsupported) return reportError(stderr, jar_path, pdiag.at, err, null);
        var why: Io.Writer.Allocating = .init(arena.allocator());
        diagnostic.write(&why.writer, pdiag.at, err) catch return error.OutOfMemory;
        opts.refused = why.written();
        pdiag.at = .{};
        break :path classpath.ClassPath.ofJar(arena.allocator(), bytes, &pdiag) catch |e| return reportError(stderr, jar_path, pdiag.at, e, null);
    };

    // Buffer the report so nothing reaches stdout when inspection fails.
    var report: Io.Writer.Allocating = .init(gpa);
    defer report.deinit();
    var diag: inspect.Diagnostic = .{};
    defer diag.deinit(gpa);
    inspect.run(gpa, jar_path, &path, opts, &report.writer, &diag) catch |err| {
        // The report is still in memory. Only allocation can fail here on write.
        if (err == error.WriteFailed) return reportError(stderr, jar_path, diag.location(), error.OutOfMemory, null);
        return reportError(stderr, jar_path, diag.location(), err, opts.main_class);
    };
    try stdout.writeAll(report.written());
    return .success;
}

test "CLI reports internal errors and archive limits with their own status" {
    const t = std.testing;
    var buffer: [256]u8 = undefined;
    var stderr = Io.Writer.fixed(&buffer);
    try t.expectEqual(ExitCode.internal, try reportError(&stderr, "a.jar", .{}, error.BadIr, null));
    try t.expectEqual(ExitCode.unsupported, try reportReadError(&stderr, "b.jar", error.StreamTooLong));
    try t.expectEqualStrings(
        "zjar: error: a.jar: internal error: BadIr\n" ++
            "zjar: error: b.jar: unsupported input: ArchiveTooLarge\n",
        stderr.buffered(),
    );
}

test {
    _ = @import("zip.zig");
    _ = @import("manifest.zig");
    _ = @import("inspect.zig");
    _ = @import("classfile.zig");
    _ = @import("opcode.zig");
    _ = @import("bytecode.zig");
    _ = @import("subroutines.zig");
    _ = @import("program.zig");
    _ = @import("library.zig");
    _ = @import("dynamic.zig");
    _ = @import("construction.zig");
    _ = @import("flow.zig");
    _ = @import("lower.zig");
    _ = @import("text.zig");
    _ = @import("diagnostic.zig");
    _ = @import("link.zig");
    _ = @import("debug.zig");
    _ = @import("compile.zig");
    _ = @import("classpath.zig");
    _ = @import("modules.zig");
}
