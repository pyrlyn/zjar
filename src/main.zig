//! zjar command-line entry point.
//!
//! Exit status is provisional: 0 on success, 1 on any failure, until plan.md
//! open question 4 fixes the documented exit codes.

const std = @import("std");
const Io = std.Io;
const zip = @import("zip.zig");
const inspect = @import("inspect.zig");
const safe = @import("text.zig").safe;

pub const version = "0.0.0-dev";

const usage =
    \\usage: zjar inspect <app.jar> [--main-class <name>]
    \\       zjar --version
    \\       zjar --help
    \\
    \\`zjar build` is not implemented yet; see plan.md section 5.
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
    _ = @import("text.zig");
}
