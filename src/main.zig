//! zjar command-line entry point.
//!
//! Exit status is provisional: 0 on success, 1 on any failure, until plan.md
//! open question 4 fixes the documented exit codes.

const std = @import("std");
const Io = std.Io;
const zip = @import("zip.zig");
const inspect = @import("inspect.zig");
const compile = @import("compile.zig");
const link = @import("link.zig");
const program = @import("program.zig");
const build_options = @import("build_options");
const safe = @import("text.zig").safe;

pub const version = "0.0.0-dev";

const usage =
    \\usage: zjar inspect <app.jar> [--main-class <name>]
    \\       zjar build <app.jar> -o <output> [--main-class <name>] [--opt none|speed]
    \\       zjar --version
    \\       zjar --help
    \\
    \\`build` writes an arm64 Mach-O for the milestone 1 subset. It does not
    \\fall back to a JVM. `--opt` defaults to none; speed is -O2.
    \\
;

pub fn main(init: std.process.Init) !void {
    const arena = init.arena.allocator();
    const gpa = init.gpa;
    const io = init.io;
    const args = try init.minimal.args.toSlice(arena);

    var stderr_buf: [1024]u8 = undefined;
    var stderr_w: Io.File.Writer = .init(.stderr(), io, &stderr_buf);
    const stderr = &stderr_w.interface;
    var stdout_buf: [4096]u8 = undefined;
    var stdout_w: Io.File.Writer = .init(.stdout(), io, &stdout_buf);
    const stdout = &stdout_w.interface;

    const code = run(gpa, io, args, stdout, stderr) catch |err| blk: {
        stderr.print("zjar: error: {t}\n", .{err}) catch {};
        break :blk 1;
    };
    stdout.flush() catch {};
    stderr.flush() catch {};
    std.process.exit(code);
}

fn run(gpa: std.mem.Allocator, io: Io, args: []const [:0]const u8, stdout: *Io.Writer, stderr: *Io.Writer) !u8 {
    if (args.len == 2 and (std.mem.eql(u8, args[1], "--help") or std.mem.eql(u8, args[1], "-h"))) {
        try stdout.writeAll(usage);
        return 0;
    }
    if (args.len == 2 and std.mem.eql(u8, args[1], "--version")) {
        try stdout.print("zjar {s}\n", .{version});
        return 0;
    }
    if (args.len >= 3 and std.mem.eql(u8, args[1], "build")) {
        return buildCmd(gpa, io, args, stderr);
    }
    if (args.len >= 3 and std.mem.eql(u8, args[1], "inspect")) {
        var opts: inspect.Options = .{};
        if (args.len == 5 and std.mem.eql(u8, args[3], "--main-class")) {
            opts.main_class = args[4];
        } else if (args.len != 3) {
            try stderr.writeAll(usage);
            return 1;
        }
        return inspectCmd(gpa, io, args[2], opts, stdout, stderr);
    }
    try stderr.writeAll(usage);
    return 1;
}

fn buildCmd(gpa: std.mem.Allocator, io: Io, args: []const [:0]const u8, stderr: *Io.Writer) !u8 {
    var jar: ?[]const u8 = null;
    var output: ?[]const u8 = null;
    var main_class: ?[]const u8 = null;
    var level: link.Level = .none;
    var i: usize = 2;
    while (i < args.len) : (i += 1) {
        if (std.mem.eql(u8, args[i], "-o") and i + 1 < args.len) {
            i += 1;
            output = args[i];
        } else if (std.mem.eql(u8, args[i], "--main-class") and i + 1 < args.len) {
            i += 1;
            main_class = args[i];
        } else if (std.mem.eql(u8, args[i], "--opt") and i + 1 < args.len) {
            i += 1;
            if (std.mem.eql(u8, args[i], "none")) {
                level = .none;
            } else if (std.mem.eql(u8, args[i], "speed")) {
                level = .speed;
            } else {
                try stderr.writeAll(usage);
                return 1;
            }
        } else if (jar == null and !std.mem.startsWith(u8, args[i], "-")) {
            jar = args[i];
        } else {
            try stderr.writeAll(usage);
            return 1;
        }
    }
    const jar_path = jar orelse {
        try stderr.writeAll(usage);
        return 1;
    };
    const out_path = output orelse {
        try stderr.writeAll(usage);
        return 1;
    };

    const limits: zip.Limits = .{};
    const bytes = Io.Dir.cwd().readFileAlloc(io, jar_path, gpa, .limited(limits.max_archive_bytes)) catch |err| {
        try stderr.print("zjar: error: {s}: cannot read archive: {t}\n", .{ jar_path, err });
        return 1;
    };
    defer gpa.free(bytes);

    var diag: compile.Diag = .{};
    defer diag.deinit(gpa);
    compile.compile(gpa, io, bytes, main_class, out_path, level, build_options.zig_exe, &diag) catch |err| {
        try stderr.print("zjar: error: {s}", .{jar_path});
        if (diag.program.entry != null or diag.program.class_name != null or diag.program.bytecode_offset != null) {
            try stderr.writeAll(": ");
            if (diag.manifest_line) |l| try stderr.print("line {d}: ", .{l});
            try program.writeError(&diag.program, err, stderr);
        } else {
            try stderr.print(": {t}", .{err});
        }
        if (diag.detail.items.len != 0) {
            try stderr.writeAll("\n");
            try stderr.writeAll(diag.detail.items);
            if (diag.detail.items[diag.detail.items.len - 1] != '\n') try stderr.writeAll("\n");
        } else {
            try stderr.writeAll("\n");
        }
        return 1;
    };
    return 0;
}

fn inspectCmd(gpa: std.mem.Allocator, io: Io, path: []const u8, opts: inspect.Options, stdout: *Io.Writer, stderr: *Io.Writer) !u8 {
    const limits: zip.Limits = .{};
    const bytes = Io.Dir.cwd().readFileAlloc(io, path, gpa, .limited(limits.max_archive_bytes)) catch |err| {
        try stderr.print("zjar: error: {s}: cannot read archive: {t}\n", .{ path, err });
        return 1;
    };
    defer gpa.free(bytes);

    // Buffer the report so nothing reaches stdout when inspection fails.
    var report: Io.Writer.Allocating = .init(gpa);
    defer report.deinit();
    var diag: inspect.Diagnostic = .{};
    inspect.run(gpa, path, bytes, opts, &report.writer, &diag) catch |err| {
        try stderr.print("zjar: error: {s}", .{path});
        if (diag.entry) |e| try stderr.print("!/{f}", .{safe(e)});
        if (diag.line) |l| try stderr.print(":{d}", .{l});
        if (diag.class.member_name) |n| try stderr.print(": {f}{f}", .{ safe(n), safe(diag.class.member_descriptor orelse "") });
        if (diag.class.offset) |o| try stderr.print(": class-file offset {d}", .{o});
        try stderr.print(": {t}\n", .{err});
        return 1;
    };
    try stdout.writeAll(report.written());
    return 0;
}

test {
    _ = @import("zip.zig");
    _ = @import("manifest.zig");
    _ = @import("inspect.zig");
    _ = @import("classfile.zig");
    _ = @import("opcode.zig");
    _ = @import("bytecode.zig");
    _ = @import("program.zig");
    _ = @import("lower.zig");
    _ = @import("text.zig");
}
