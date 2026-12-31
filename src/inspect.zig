//! `zjar inspect`: reports what a JAR contains without executing bytecode,
//! invoking a linker or writing anything (plan.md section 2, task 7).
//!
//! It covers the archive, the manifest, a full format check of every class
//! file (the same parser `build` uses), entry-point selection and the methods
//! reachable from that entry. A method the milestone 1 subset cannot compile
//! is a note here; `build` will refuse it.

const std = @import("std");
const zip = @import("zip.zig");
const classpath = @import("classpath.zig");
const classfile = @import("classfile.zig");
const program = @import("program.zig");
const diagnostic = @import("diagnostic.zig");
const safe = @import("text.zig").safe;

pub const Diagnostic = struct {
    /// The file that the error concerns, if any.
    at: diagnostic.Location = .{},
    /// Where in the class file, if the error concerns a class file. The
    /// member's name and descriptor are owned; the caller calls `deinit`.
    class: classfile.Diagnostic = .{},

    pub fn deinit(d: *Diagnostic, gpa: std.mem.Allocator) void {
        if (d.class.member_name) |s| gpa.free(s);
        if (d.class.member_descriptor) |s| gpa.free(s);
        d.* = .{};
    }

    pub fn location(d: *const Diagnostic) diagnostic.Location {
        var at = d.at;
        at.member_name = d.class.member_name;
        at.member_descriptor = d.class.member_descriptor;
        at.class_file_offset = d.class.offset;
        return at;
    }
};

pub const Options = struct {
    /// Entry class given on the command line (`--main-class`); overrides
    /// the manifest's `Main-Class`.
    main_class: ?[]const u8 = null,
    ownership: ?program.Declarations = null,
    reflect: ?program.Declarations = null,
    /// Why `build` refuses the class path. The report is then on the JAR only.
    refused: ?[]const u8 = null,
};

/// Writes the inspection report for the first archive of `path` (named `label`) to `out`.
pub fn run(
    gpa: std.mem.Allocator,
    label: []const u8,
    path: *const classpath.ClassPath,
    opts: Options,
    out: *std.Io.Writer,
    diag: *Diagnostic,
) !void {
    const archive = &path.elements[0].archive.?;

    var notes: std.ArrayList([]const u8) = .empty;
    defer {
        for (notes.items) |n| gpa.free(n);
        notes.deinit(gpa);
    }

    // Parsed classes live in this arena only while their entry is examined.
    var arena_state = std.heap.ArenaAllocator.init(gpa);
    defer arena_state.deinit();
    const arena = arena_state.allocator();

    var n_class: usize = 0;
    var n_dir: usize = 0;
    var n_other: usize = 0;
    // Classes that Java 17 does not take from a multi-release JAR.
    var n_hidden: usize = 0;
    var n_methods: usize = 0;
    var n_code_bytes: usize = 0;
    // Class-file versions seen, keyed by (major << 16 | minor).
    var versions: std.AutoArrayHashMapUnmanaged(u32, usize) = .empty;
    defer versions.deinit(gpa);

    for (archive.entries) |*e| {
        if (e.isDirectory()) {
            n_dir += 1;
        } else if (std.mem.endsWith(u8, e.name, ".class")) {
            n_class += 1;
            // Those of the launcher are no part of the program.
            if (path.start != null) continue;
            const file = path.elements[0].nameOf(e) orelse {
                n_hidden += 1;
                continue;
            };
            _ = arena_state.reset(.retain_capacity);
            diag.at = .{ .entry = e.name };
            const data = try archive.read(gpa, e);
            defer gpa.free(data);
            const cf = try parseEntry(gpa, arena, data, diag);
            const gop = try versions.getOrPut(gpa, (@as(u32, cf.major) << 16) | cf.minor);
            if (!gop.found_existing) gop.value_ptr.* = 0;
            gop.value_ptr.* += 1;
            n_methods += cf.methods.len;
            for (cf.methods) |meth| {
                if (meth.code) |c| n_code_bytes += c.code.len;
            }
            if (!std.mem.eql(u8, cf.thisName(), file[0 .. file.len - ".class".len]))
                try notes.append(gpa, try std.fmt.allocPrint(gpa, "{f} declares class {f}; it cannot be loaded under this name", .{ safe(e.name), safe(cf.thisName()) }));
        } else {
            n_other += 1;
        }
    }
    diag.at = .{};

    try out.print("archive: {s}\n", .{label});
    try out.print("entries: {d} (classes {d}, directories {d}, other {d})\n", .{ archive.entries.len, n_class, n_dir, n_other });

    if (n_hidden != 0) try out.print("for other versions of Java: {d} class(es)\n", .{n_hidden});

    if (path.graph) |g| {
        try out.writeAll("modules:\n");
        for (g.modules) |m| {
            const e = path.elements[m.element];
            try out.print("  {f}{s}{f}{s} {f}{s}\n", .{ safe(m.name), if (m.version == null) "" else "@", safe(m.version orelse ""), if (m.automatic) " (automatic)" else "", safe(if (m.element == 0) label else e.label), if (e.archive == null) "/" else "" });
        }
    }
    const others = path.elements[if (path.graph == null) 1 else path.first..];
    if (others.len + path.missing.len != 0) {
        try out.writeAll("class path:\n");
        for (others) |e| try out.print("  {f}{s}\n", .{ safe(e.label), if (e.archive == null) "/" else "" });
        for (path.missing) |file| try out.print("  {f} (not found)\n", .{safe(file)});
    }
    if (opts.refused) |why| try notes.append(gpa, try gpa.dupe(u8, why));

    const main_class = path.mainClass();
    var entry_name: ?[]const u8 = null;
    if (path.start) |name| {
        try out.print("main-class: {f} (from Start-Class)\n", .{safe(name)});
        try entryPoint(gpa, arena, path, name, "Start-Class", out, &notes, diag);
        entry_name = name;
    } else if (opts.main_class) |name| {
        try out.print("main-class: {f} (from --main-class)\n", .{safe(name)});
        try entryPoint(gpa, arena, path, name, "--main-class", out, &notes, diag);
        entry_name = name;
    } else if (main_class) |name| {
        try out.print("main-class: {f}\n", .{safe(name)});
        try entryPoint(gpa, arena, path, name, "Main-Class", out, &notes, diag);
        entry_name = name;
    } else {
        try out.print("main-class: none ({s}; pass --main-class)\n", .{if (path.graph != null) "the module does not name it" else if (path.elements[0].manifest == null) "no META-INF/MANIFEST.MF" else "no Main-Class in the manifest"});
        try out.writeAll("entry-point: none\n");
    }

    var reachable: std.ArrayList([]const u8) = .empty;
    defer {
        for (reachable.items) |line| gpa.free(line);
        reachable.deinit(gpa);
    }
    if (entry_name != null and opts.refused == null) {
        const name = entry_name.?;
        var vdiag: program.Diag = .{};
        defer vdiag.deinit(gpa);
        if (program.load(gpa, path, name, .{ .ownership = opts.ownership, .reflect = opts.reflect }, &vdiag)) |loaded| {
            var prog = loaded;
            defer prog.deinit();
            if (prog.skipped or prog.methods.len == 0) {
                try reachable.append(gpa, try gpa.dupe(u8, "none"));
            } else {
                for (prog.methods) |meth| {
                    try reachable.append(gpa, try std.fmt.allocPrint(gpa, "{f}.{f}{f}", .{ safe(meth.class_name), safe(meth.method_name), safe(meth.descriptor) }));
                }
            }
        } else |err| switch (err) {
            error.OutOfMemory => return error.OutOfMemory,
            error.EntryNotFound, error.MainMethodNotFound, error.MainMethodNotPublicStatic, error.BadMainClassName => {
                try reachable.append(gpa, try gpa.dupe(u8, "none"));
            },
            else => {
                // The line `build` would fail with.
                var msg: std.Io.Writer.Allocating = .init(gpa);
                defer msg.deinit();
                try diagnostic.write(&msg.writer, vdiag.location(), err);
                try notes.append(gpa, try gpa.dupe(u8, msg.written()));
                try reachable.append(gpa, try gpa.dupe(u8, "none"));
            },
        }
    } else {
        try reachable.append(gpa, try gpa.dupe(u8, "none"));
    }
    try out.writeAll("reachable:\n");
    for (reachable.items) |line| try out.print("  {s}\n", .{line});

    try out.print("methods: {d} (bytecode {d} bytes)\n", .{ n_methods, n_code_bytes });

    try out.writeAll("class-file versions:\n");
    if (versions.count() == 0) try out.writeAll("  none\n");
    for (versions.keys(), versions.values()) |key, count| {
        const major: u16 = @intCast(key >> 16);
        const minor: u16 = @truncate(key);
        try out.print("  {d}.{d}: {d} class(es)\n", .{ major, minor, count });
        if (minor == 0xffff)
            try notes.append(gpa, try std.fmt.allocPrint(gpa, "preview class files (major {d}, minor 65535) are refused", .{major}))
        else if (major >= 56 and minor != 0)
            // JVMS 4.1: from major 56 on, only 0 and 65535 are defined.
            try notes.append(gpa, try std.fmt.allocPrint(gpa, "class-file version {d}.{d} is not valid (minor must be 0 or 65535)", .{ major, minor }))
        else if (major < program.min_major or major > program.max_major)
            try notes.append(gpa, try std.fmt.allocPrint(gpa, "class-file version {d}.{d} (build accepts {d}.0 to {d}.0)", .{ major, minor, program.min_major, program.max_major }));
    }

    try out.writeAll("notes:\n");
    if (notes.items.len == 0) try out.writeAll("  none\n");
    for (notes.items) |n| try out.print("  - {s}\n", .{n});
}

fn parseEntry(
    gpa: std.mem.Allocator,
    arena: std.mem.Allocator,
    data: []const u8,
    diag: *Diagnostic,
) !classfile.ClassFile {
    // The parsed class points into its bytes, so they live in the arena too.
    const owned = try arena.dupe(u8, data);
    var class: classfile.Diagnostic = .{};
    return classfile.parse(arena, owned, &class) catch |err| {
        // The names point into `arena`, which does not outlive `run`.
        const name = class.member_name;
        const descriptor = class.member_descriptor;
        class.member_name = null;
        class.member_descriptor = null;
        diag.class = class;
        if (name) |s| diag.class.member_name = try gpa.dupe(u8, s);
        if (descriptor) |s| diag.class.member_descriptor = try gpa.dupe(u8, s);
        return err;
    };
}

/// Reads a class from the class path and names it in `diag`.
fn read(path: *const classpath.ClassPath, name: []const u8, diag: *Diagnostic) !?classpath.ClassPath.Found {
    var pdiag: classpath.Diag = .{};
    const found = path.read(name, &pdiag) catch |err| {
        diag.at = pdiag.at;
        return err;
    } orelse return null;
    diag.at = path.location(found.element, found.name);
    return found;
}

/// Reports the entry point for class `name` (from `source`): the class must
/// exist and declare or inherit `public static void main(String[])`.
fn entryPoint(
    gpa: std.mem.Allocator,
    arena: std.mem.Allocator,
    path: *const classpath.ClassPath,
    name: []const u8,
    source: []const u8,
    out: *std.Io.Writer,
    notes: *std.ArrayList([]const u8),
    diag: *Diagnostic,
) !void {
    const file = classfile.entryForBinaryName(gpa, name) catch |err| switch (err) {
        error.OutOfMemory => return error.OutOfMemory,
        error.BadMainClassName => {
            // A bad command-line value is an error; a bad manifest value is reported.
            if (std.mem.eql(u8, source, "--main-class")) return error.BadMainClassName;
            try out.writeAll("entry-point: none\n");
            try notes.append(gpa, try std.fmt.allocPrint(gpa, "{s} {f} is not a valid class name", .{ source, safe(name) }));
            return;
        },
    };
    defer gpa.free(file);
    var found = try read(path, file, diag) orelse {
        try out.writeAll("entry-point: none\n");
        try notes.append(gpa, try std.fmt.allocPrint(gpa, "{s} {f} has no entry {f}", .{ source, safe(name), safe(file) }));
        return;
    };
    var cf = try parseEntry(gpa, arena, found.data, diag);
    var result: classfile.MainError = error.MainMethodNotFound;
    // Superclasses form a chain unless the JAR is forged.
    for (0..1 << 16) |_| {
        if (classfile.findMain(&cf)) |main| {
            diag.at = .{};
            return out.print("entry-point: {f}.{s}{s}\n", .{ safe(cf.thisName()), main.name, main.descriptor });
        } else |err| if (result == error.MainMethodNotFound) {
            result = err;
        }
        if (!classfile.inheritsMain(&cf)) break;
        const super = cf.superName() orelse break;
        found = try read(path, try std.mem.concat(arena, u8, &.{ super, ".class" }), diag) orelse break;
        cf = try parseEntry(gpa, arena, found.data, diag);
        if (!std.mem.eql(u8, cf.thisName(), super)) break;
    }
    diag.at = .{};
    try out.writeAll("entry-point: none\n");
    const why = switch (result) {
        error.MainMethodNotFound => "has no main([Ljava/lang/String;)V",
        error.MainMethodNotPublicStatic => "has main([Ljava/lang/String;)V, but not public static",
    };
    try notes.append(gpa, try std.fmt.allocPrint(gpa, "{s} {f} {s}", .{ source, safe(name), why }));
}

const t = std.testing;
const CT = classfile.testing;

var entry_buffer: [64]u8 = undefined;

/// Reports on a JAR in memory. The entry in `diag` is good until the next call.
fn runJar(label: []const u8, bytes: []const u8, opts: Options, out: *std.Io.Writer, diag: *Diagnostic) !void {
    var arena: std.heap.ArenaAllocator = .init(t.allocator);
    defer arena.deinit();
    var pdiag: classpath.Diag = .{};
    const path = classpath.ClassPath.ofJar(arena.allocator(), bytes, &pdiag) catch |err| {
        diag.at = pdiag.at;
        keepEntry(diag);
        return err;
    };
    errdefer keepEntry(diag);
    return run(t.allocator, label, &path, opts, out, diag);
}

fn keepEntry(diag: *Diagnostic) void {
    const entry = diag.at.entry orelse return;
    const n = @min(entry.len, entry_buffer.len);
    @memcpy(entry_buffer[0..n], entry[0..n]);
    diag.at = .{ .entry = entry_buffer[0..n], .line = diag.at.line };
}

fn inspectToString(bytes: []const u8, opts: Options, diag: *Diagnostic) ![]u8 {
    var w: std.Io.Writer.Allocating = .init(t.allocator);
    defer w.deinit();
    try runJar("t.jar", bytes, opts, &w.writer, diag);
    return w.toOwnedSlice();
}

/// A minimal class `name`; with `main_flags`, it declares
/// `main(String[])` with those access flags and a `return` body.
fn testClass(comptime name: []const u8, major: u16, minor: u16, main_flags: ?u16) ![]u8 {
    return testSubclass(name, "java/lang/Object", major, minor, main_flags);
}

fn testSubclass(comptime name: []const u8, comptime super: []const u8, major: u16, minor: u16, main_flags: ?u16) ![]u8 {
    const cp = [_][]const u8{
        CT.utf8(name), // 1
        CT.class(1), // 2
        CT.utf8(super), // 3
        CT.class(3), // 4
        CT.utf8("main"), // 5
        CT.utf8(classfile.main_descriptor), // 6
        CT.utf8("Code"), // 7
    };
    const body = try CT.code(t.allocator, 0, 2, "\xb1", &.{}, &.{});
    defer t.allocator.free(body);
    const attrs = [_]CT.AttrSpec{.{ .name = 7, .data = body }};
    const methods = [_]CT.MemberSpec{.{ .access = main_flags orelse 0, .name = 5, .descriptor = 6, .attributes = &attrs }};
    return CT.build(t.allocator, .{
        .major = major,
        .minor = minor,
        .constants = &cp,
        .this_class = 2,
        .super_class = 4,
        .methods = if (main_flags != null) &methods else &.{},
    });
}

const public_static = classfile.acc.public | classfile.acc.static;

test "report for a minimal executable JAR" {
    const main = try testClass("com/example/Main", 61, 0, public_static);
    defer t.allocator.free(main);
    const util = try testClass("com/example/Util", 61, 0, null);
    defer t.allocator.free(util);
    const bytes = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/", .data = "" },
        .{ .name = "META-INF/MANIFEST.MF", .data = "Manifest-Version: 1.0\r\nMain-Class: com.example.Main\r\n\r\n" },
        .{ .name = "com/example/Main.class", .data = main },
        .{ .name = "com/example/Util.class", .data = util },
    }, "");
    defer t.allocator.free(bytes);
    var diag: Diagnostic = .{};
    const report = try inspectToString(bytes, .{}, &diag);
    defer t.allocator.free(report);
    try t.expectEqualStrings(
        \\archive: t.jar
        \\entries: 4 (classes 2, directories 1, other 1)
        \\main-class: com.example.Main
        \\entry-point: com/example/Main.main([Ljava/lang/String;)V
        \\reachable:
        \\  com/example/Main.main([Ljava/lang/String;)V
        \\methods: 1 (bytecode 1 bytes)
        \\class-file versions:
        \\  61.0: 2 class(es)
        \\notes:
        \\  none
        \\
    , report);
}

test "--main-class overrides the manifest" {
    const main = try testClass("com/example/Main", 61, 0, public_static);
    defer t.allocator.free(main);
    const other = try testClass("com/example/Other", 61, 0, public_static);
    defer t.allocator.free(other);
    const bytes = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/MANIFEST.MF", .data = "Main-Class: com.example.Main\n" },
        .{ .name = "com/example/Main.class", .data = main },
        .{ .name = "com/example/Other.class", .data = other },
    }, "");
    defer t.allocator.free(bytes);
    var diag: Diagnostic = .{};
    const report = try inspectToString(bytes, .{ .main_class = "com.example.Other" }, &diag);
    defer t.allocator.free(report);
    try t.expect(std.mem.indexOf(u8, report, "main-class: com.example.Other (from --main-class)\n") != null);
    try t.expect(std.mem.indexOf(u8, report, "entry-point: com/example/Other.main([Ljava/lang/String;)V\n") != null);

    try t.expectError(error.BadMainClassName, inspectToString(bytes, .{ .main_class = "com..example.Other" }, &diag));
}

test "whitespace around the manifest's Main-Class is ignored" {
    const main = try testClass("com/example/Main", 61, 0, public_static);
    defer t.allocator.free(main);
    const bytes = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/MANIFEST.MF", .data = "Main-Class:  com.example.Main \r\n" },
        .{ .name = "com/example/Main.class", .data = main },
    }, "");
    defer t.allocator.free(bytes);
    var diag: Diagnostic = .{};
    const report = try inspectToString(bytes, .{}, &diag);
    defer t.allocator.free(report);
    try t.expect(std.mem.indexOf(u8, report, "main-class: com.example.Main\n") != null);
    try t.expect(std.mem.indexOf(u8, report, "entry-point: com/example/Main.main([Ljava/lang/String;)V\n") != null);
    try t.expect(std.mem.indexOf(u8, report, "notes:\n  none\n") != null);
}

test "main is looked up as Class.getMethod does" {
    const pub_static = classfile.acc.public | classfile.acc.static;
    const Case = struct { flags: ?u16, base: ?u16, line: []const u8 };
    for ([_]Case{
        .{ .flags = null, .base = pub_static, .line = "entry-point: a/Base.main([Ljava/lang/String;)V\n" },
        // A method that is not public does not hide the inherited one.
        .{ .flags = classfile.acc.static, .base = pub_static, .line = "entry-point: a/Base.main([Ljava/lang/String;)V\n" },
        .{ .flags = classfile.acc.public, .base = pub_static, .line = "entry-point: none\n" },
        .{ .flags = pub_static, .base = null, .line = "entry-point: a/Main.main([Ljava/lang/String;)V\n" },
        .{ .flags = null, .base = classfile.acc.static, .line = "entry-point: none\n" },
    }) |c| {
        const main = try testSubclass("a/Main", "a/Base", 61, 0, c.flags);
        defer t.allocator.free(main);
        const base = try testClass("a/Base", 61, 0, c.base);
        defer t.allocator.free(base);
        const bytes = try zip.testing.build(t.allocator, &.{
            .{ .name = "a/Main.class", .data = main },
            .{ .name = "a/Base.class", .data = base },
        }, "");
        defer t.allocator.free(bytes);
        var diag: Diagnostic = .{};
        const report = try inspectToString(bytes, .{ .main_class = "a.Main" }, &diag);
        defer t.allocator.free(report);
        try t.expect(std.mem.indexOf(u8, report, c.line) != null);
        // `build` starts from the same method.
        var pdiag: program.Diag = .{};
        defer pdiag.deinit(t.allocator);
        if (program.loadJar(bytes, "a.Main", .{}, &pdiag)) |loaded| {
            var prog = loaded;
            defer prog.deinit();
            try t.expect(std.mem.indexOf(u8, c.line, prog.methods[0].class_name) != null);
        } else |_| try t.expectEqualStrings("entry-point: none\n", c.line);
    }

    // A class that is its own superclass ends the search.
    const loop = try testSubclass("a/Main", "a/Main", 61, 0, null);
    defer t.allocator.free(loop);
    const bytes = try zip.testing.build(t.allocator, &.{.{ .name = "a/Main.class", .data = loop }}, "");
    defer t.allocator.free(bytes);
    var diag: Diagnostic = .{};
    const report = try inspectToString(bytes, .{ .main_class = "a.Main" }, &diag);
    defer t.allocator.free(report);
    try t.expect(std.mem.indexOf(u8, report, "entry-point: none\n") != null);
}

test "entry-point problems are reported as notes" {
    const not_static = try testClass("a/NotStatic", 61, 0, classfile.acc.public);
    defer t.allocator.free(not_static);
    const no_main = try testClass("a/NoMain", 61, 0, null);
    defer t.allocator.free(no_main);
    const bytes = try zip.testing.build(t.allocator, &.{
        .{ .name = "a/NotStatic.class", .data = not_static },
        .{ .name = "a/NoMain.class", .data = no_main },
    }, "");
    defer t.allocator.free(bytes);
    const Case = struct { main: []const u8, note: []const u8 };
    const cases = [_]Case{
        .{ .main = "a.NotStatic", .note = "--main-class a.NotStatic has main([Ljava/lang/String;)V, but not public static" },
        .{ .main = "a.NoMain", .note = "--main-class a.NoMain has no main([Ljava/lang/String;)V" },
        .{ .main = "a.Gone", .note = "--main-class a.Gone has no entry a/Gone.class" },
    };
    for (cases) |c| {
        var diag: Diagnostic = .{};
        const report = try inspectToString(bytes, .{ .main_class = c.main }, &diag);
        defer t.allocator.free(report);
        try t.expect(std.mem.indexOf(u8, report, "entry-point: none\n") != null);
        try t.expect(std.mem.indexOf(u8, report, c.note) != null);
    }
}

test "milestone 1 refusals are reported as notes" {
    const new = try testClass("a/New", 62, 0, null);
    defer t.allocator.free(new);
    const preview = try testClass("a/Preview", 61, 0xffff, null);
    defer t.allocator.free(preview);
    const misnamed = try testClass("a/Other", 61, 0, null);
    defer t.allocator.free(misnamed);
    const bytes = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/MANIFEST.MF", .data = "Main-Class: a.Missing\n" },
        .{ .name = "a/New.class", .data = new },
        .{ .name = "a/Preview.class", .data = preview },
        .{ .name = "a/Misnamed.class", .data = misnamed },
    }, "");
    defer t.allocator.free(bytes);
    var diag: Diagnostic = .{};
    const report = try inspectToString(bytes, .{}, &diag);
    defer t.allocator.free(report);
    try t.expect(std.mem.indexOf(u8, report, "Main-Class a.Missing has no entry a/Missing.class") != null);
    try t.expect(std.mem.indexOf(u8, report, "  - class-file version 62.0 (build accepts 45.0 to 61.0)\n") != null);
    try t.expect(std.mem.indexOf(u8, report, "preview class files") != null);
    try t.expect(std.mem.indexOf(u8, report, "a/Misnamed.class declares class a/Other") != null);
}

test "names from the JAR cannot forge report lines" {
    const cls = try testClass("a/X\nentry-point: forged\x1bc", 61, 0, null);
    defer t.allocator.free(cls);
    const bytes = try zip.testing.build(t.allocator, &.{.{ .name = "a/X.class", .data = cls }}, "");
    defer t.allocator.free(bytes);
    var diag: Diagnostic = .{};
    const report = try inspectToString(bytes, .{}, &diag);
    defer t.allocator.free(report);
    try t.expect(std.mem.indexOf(u8, report, "\nentry-point: forged") == null);
    try t.expect(std.mem.indexOfScalar(u8, report, 0x1b) == null);
    try t.expect(std.mem.indexOf(u8, report, "declares class a/X\\x0aentry-point: forged\\x1bc") != null);
}

test "a minor version Java 17 does not define is noted" {
    const odd = try testClass("a/Odd", 61, 3, null);
    defer t.allocator.free(odd);
    const bytes = try zip.testing.build(t.allocator, &.{.{ .name = "a/Odd.class", .data = odd }}, "");
    defer t.allocator.free(bytes);
    var diag: Diagnostic = .{};
    const report = try inspectToString(bytes, .{}, &diag);
    defer t.allocator.free(report);
    try t.expect(std.mem.indexOf(u8, report, "  - class-file version 61.3 is not valid") != null);
}

test "errors name the offending entry, class-file offset and manifest line" {
    var diag: Diagnostic = .{};
    const bad_class = try zip.testing.build(t.allocator, &.{.{ .name = "x/Y.class", .data = "\xca\xfe\xba\xbe\x00" }}, "");
    defer t.allocator.free(bad_class);
    try t.expectError(error.TruncatedClassFile, inspectToString(bad_class, .{}, &diag));
    try t.expectEqualStrings("x/Y.class", diag.at.entry.?);
    try t.expectEqual(@as(?usize, 0), diag.class.offset);

    // A class with a version older than the format this reader handles.
    diag = .{};
    const ancient = try testClass("x/Old", 44, 0, null);
    defer t.allocator.free(ancient);
    const bad_version = try zip.testing.build(t.allocator, &.{.{ .name = "x/Old.class", .data = ancient }}, "");
    defer t.allocator.free(bad_version);
    try t.expectError(error.UnsupportedClassVersion, inspectToString(bad_version, .{}, &diag));
    try t.expectEqualStrings("x/Old.class", diag.at.entry.?);

    diag = .{};
    const bad_mf = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/MANIFEST.MF", .data = "Manifest-Version: 1.0\nbroken\n" },
    }, "");
    defer t.allocator.free(bad_mf);
    try t.expectError(error.InvalidHeader, inspectToString(bad_mf, .{}, &diag));
    try t.expectEqualStrings("META-INF/MANIFEST.MF", diag.at.entry.?);
    try t.expectEqual(@as(?usize, 2), diag.at.line);

    // The member's name outlives the class it was read from.
    diag = .{};
    defer diag.deinit(t.allocator);
    const bad_flags = try testClass("x/Flags", 61, 0, classfile.acc.public | classfile.acc.private);
    defer t.allocator.free(bad_flags);
    const bad_member = try zip.testing.build(t.allocator, &.{.{ .name = "x/Flags.class", .data = bad_flags }}, "");
    defer t.allocator.free(bad_member);
    try t.expectError(error.BadAccessFlags, inspectToString(bad_member, .{}, &diag));
    try t.expectEqualStrings("main", diag.class.member_name.?);
    try t.expectEqualStrings(classfile.main_descriptor, diag.class.member_descriptor.?);
}

// Coverage-guided fuzzing of the whole inspect path (ZIP, deflate, manifest,
// class files): `zig build test --fuzz`. A plain `zig build test` runs it
// once on a single input as a smoke test.
test "fuzz inspect" {
    try std.testing.fuzz({}, fuzzInspect, .{});
}

fn fuzzInspect(_: void, smith: *std.testing.Smith) !void {
    // A valid JAR with a damaged class and manifest (their CRCs match, so the
    // damage reaches the parsers), then damage to the archive itself.
    const class = try testClass("a/Main", 61, 0, public_static);
    defer t.allocator.free(class);
    var mf = "Manifest-Version: 1.0\r\nMain-Class: a.M\r\n ain\r\n\r\n".*;
    const jar = try zip.testing.build(t.allocator, &.{
        .{ .name = "META-INF/MANIFEST.MF", .data = CT.mutate(smith, &mf) },
        .{ .name = "a/Main.class", .data = CT.mutate(smith, class) },
    }, "");
    defer t.allocator.free(jar);
    const input = CT.mutate(smith, jar);
    var w: std.Io.Writer.Allocating = .init(t.allocator);
    defer w.deinit();
    var diag: Diagnostic = .{};
    defer diag.deinit(t.allocator);
    runJar("fuzz.jar", input, .{}, &w.writer, &diag) catch |err| switch (err) {
        error.OutOfMemory, error.WriteFailed => return err,
        else => {},
    };
}
