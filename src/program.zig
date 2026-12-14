//! Loads one JAR and verifies the methods reachable from `main`.
//!
//! The class-file parser is unchanged: this layer only reads `ClassFile`.
//! A malformed method and a valid method outside the milestone 1 subset are
//! different errors. Either one names the JAR entry, the class, the method
//! and the bytecode offset. Nothing here writes an executable.

const std = @import("std");
const Allocator = std.mem.Allocator;
const classfile = @import("classfile.zig");
const zip = @import("zip.zig");
const bytecode = @import("bytecode.zig");

pub const java_17_major: u16 = 61;

pub const Policy = struct {
    /// `build` refuses every class that is not Java 17 (major 61, minor 0).
    /// `inspect` leaves this false and keeps reporting other versions as notes.
    require_java_17: bool = false,
};

pub const Diag = struct {
    entry: ?[]u8 = null,
    class_name: ?[]u8 = null,
    method_name: ?[]u8 = null,
    method_descriptor: ?[]u8 = null,
    bytecode_offset: ?u16 = null,
    class_file_offset: ?usize = null,
    /// Opcode mnemonic. A string literal, not owned.
    opcode_name: ?[]const u8 = null,

    pub fn deinit(d: *Diag, gpa: Allocator) void {
        if (d.entry) |s| gpa.free(s);
        if (d.class_name) |s| gpa.free(s);
        if (d.method_name) |s| gpa.free(s);
        if (d.method_descriptor) |s| gpa.free(s);
        d.* = .{};
    }
};

pub const VerifiedMethod = struct {
    entry_name: []const u8,
    class_name: []const u8,
    method_name: []const u8,
    descriptor: []const u8,
    insts: []const bytecode.Inst,
};

pub const Program = struct {
    arena: std.heap.ArenaAllocator,
    methods: []VerifiedMethod,
    /// The entry class is not major 61.0, so the subset was not checked.
    skipped: bool = false,

    pub fn deinit(p: *Program) void {
        p.arena.deinit();
    }
};

pub fn failureKind(err: anyerror) ?bytecode.Failure {
    if (bytecode.failureKind(err)) |k| return k;
    return switch (err) {
        error.UnresolvedMethod,
        error.MissingCode,
        error.UnsupportedClassInitializer,
        error.ClassVersionNotBaseline,
        => .unsupported,
        error.IllegalAccess,
        error.BadMethodRef,
        error.DuplicateClass,
        => .malformed,
        else => null,
    };
}

pub fn writeError(diag: *const Diag, err: anyerror, w: *std.Io.Writer) std.Io.Writer.Error!void {
    if (diag.entry) |e| try w.print("{s}", .{e});
    if (diag.class_name) |c| {
        if (diag.entry != null) try w.writeAll(": ");
        try w.writeAll(c);
        if (diag.method_name) |m| try w.print(".{s}{s}", .{ m, diag.method_descriptor orelse "" });
    }
    if (diag.bytecode_offset) |o| {
        try w.print(": bytecode offset {d}", .{o});
    } else if (diag.class_file_offset) |o| {
        try w.print(": class-file offset {d}", .{o});
    }
    try w.print(": {t}", .{err});
    if (diag.opcode_name) |n| if (n.len != 0 and !std.mem.eql(u8, n, "unknown")) try w.print(" {s}", .{n});
}

const Loaded = struct {
    entry_name: []const u8,
    cf: classfile.ClassFile,
};

const Job = struct { class_index: usize, method_index: usize };

const Loc = struct {
    entry: []const u8,
    class_name: []const u8 = "",
    method_name: ?[]const u8 = null,
    method_descriptor: ?[]const u8 = null,
    bytecode_offset: ?u16 = null,
    class_file_offset: ?usize = null,
    opcode_name: ?[]const u8 = null,
};

pub fn load(
    gpa: Allocator,
    bytes: []const u8,
    main_binary_name: []const u8,
    policy: Policy,
    diag: *Diag,
) !Program {
    var arena = std.heap.ArenaAllocator.init(gpa);
    if (loadInner(gpa, &arena, bytes, main_binary_name, policy, diag)) |result| {
        return .{
            .arena = arena,
            .methods = result.methods,
            .skipped = result.skipped,
        };
    } else |err| {
        arena.deinit();
        return err;
    }
}

const Inner = struct { methods: []VerifiedMethod, skipped: bool };

fn loadInner(
    gpa: Allocator,
    arena_state: *std.heap.ArenaAllocator,
    bytes: []const u8,
    main_binary_name: []const u8,
    policy: Policy,
    diag: *Diag,
) !Inner {
    const arena = arena_state.allocator();
    var failed: ?[]const u8 = null;
    var archive = zip.open(gpa, bytes, .{}, &failed) catch |err| {
        if (failed) |name| diag.entry = try gpa.dupe(u8, name);
        return err;
    };
    defer archive.deinit(gpa);

    var classes: std.ArrayList(Loaded) = .empty;
    for (archive.entries) |*e| {
        if (e.isDirectory() or !std.mem.endsWith(u8, e.name, ".class")) continue;
        const data = try archive.read(gpa, e);
        defer gpa.free(data);
        const owned = try arena.dupe(u8, data);
        var cdiag: classfile.Diagnostic = .{};
        const cf = classfile.parse(arena, owned, &cdiag) catch |err| {
            try publish(gpa, diag, .{
                .entry = e.name,
                .method_name = cdiag.member_name,
                .method_descriptor = cdiag.member_descriptor,
                .class_file_offset = cdiag.offset,
            });
            return err;
        };
        const entry_name = try arena.dupe(u8, e.name);
        for (classes.items) |prev| {
            if (std.mem.eql(u8, prev.cf.thisName(), cf.thisName())) {
                try publish(gpa, diag, .{ .entry = entry_name, .class_name = cf.thisName() });
                return error.DuplicateClass;
            }
        }
        try classes.append(arena, .{ .entry_name = entry_name, .cf = cf });
    }
    const loaded = classes.items;

    if (policy.require_java_17) {
        for (loaded) |c| {
            if (!isBaseline(&c.cf)) {
                try publish(gpa, diag, .{
                    .entry = c.entry_name,
                    .class_name = c.cf.thisName(),
                    .class_file_offset = 6,
                });
                return error.ClassVersionNotBaseline;
            }
        }
    }

    const path = classfile.entryForBinaryName(gpa, main_binary_name) catch |err| switch (err) {
        error.OutOfMemory => return error.OutOfMemory,
        error.BadMainClassName => return error.BadMainClassName,
    };
    defer gpa.free(path);
    const entry_index: usize = find: {
        for (loaded, 0..) |c, i| if (std.mem.eql(u8, c.entry_name, path)) break :find i;
        try publish(gpa, diag, .{ .entry = path, .class_name = main_binary_name });
        return error.EntryNotFound;
    };
    if (!isBaseline(&loaded[entry_index].cf)) {
        return .{ .methods = &.{}, .skipped = true };
    }

    const main_method = classfile.findMain(&loaded[entry_index].cf) catch |err| {
        try publish(gpa, diag, .{
            .entry = loaded[entry_index].entry_name,
            .class_name = loaded[entry_index].cf.thisName(),
            .method_name = classfile.main_name,
            .method_descriptor = classfile.main_descriptor,
        });
        return err;
    };
    const main_index = methodIndex(&loaded[entry_index].cf, main_method.name, main_method.descriptor).?;

    const clinit_done = try arena.alloc(bool, loaded.len);
    @memset(clinit_done, false);
    var jobs: std.ArrayList(Job) = .empty;
    try jobs.append(arena, .{ .class_index = entry_index, .method_index = main_index });
    var methods: std.ArrayList(VerifiedMethod) = .empty;
    var ji: usize = 0;
    while (ji < jobs.items.len) : (ji += 1) {
        const job = jobs.items[ji];
        const class = &loaded[job.class_index];
        const method = &class.cf.methods[job.method_index];
        try touchClass(gpa, diag, loaded, clinit_done, job.class_index);
        var spot: bytecode.Spot = .{};
        const insts = bytecode.verify(arena, &class.cf, method, &spot) catch |err| {
            try publish(gpa, diag, .{
                .entry = class.entry_name,
                .class_name = class.cf.thisName(),
                .method_name = method.name,
                .method_descriptor = method.descriptor,
                .bytecode_offset = spot.bytecode_offset,
                .class_file_offset = spot.class_file_offset,
                .opcode_name = spot.opcode_name,
            });
            return err;
        };
        try methods.append(arena, .{
            .entry_name = class.entry_name,
            .class_name = class.cf.thisName(),
            .method_name = method.name,
            .descriptor = method.descriptor,
            .insts = insts,
        });
        for (insts) |in| {
            const call = switch (in.op) {
                .call => |c| c,
                else => continue,
            };
            const target = resolve(loaded, class.cf.thisName(), call) catch |err| {
                try publish(gpa, diag, .{
                    .entry = class.entry_name,
                    .class_name = class.cf.thisName(),
                    .method_name = method.name,
                    .method_descriptor = method.descriptor,
                    .bytecode_offset = in.at,
                    .class_file_offset = if (method.code) |code| code.code_offset + in.at else null,
                    .opcode_name = "invokestatic",
                });
                return err;
            };
            var known = false;
            for (jobs.items) |prev| {
                if (prev.class_index == target.class_index and prev.method_index == target.method_index) {
                    known = true;
                    break;
                }
            }
            if (!known) try jobs.append(arena, target);
        }
    }
    return .{ .methods = methods.items, .skipped = false };
}

fn touchClass(
    gpa: Allocator,
    diag: *Diag,
    loaded: []const Loaded,
    done: []bool,
    index: usize,
) !void {
    if (done[index]) return;
    done[index] = true;
    const class = &loaded[index];
    if (!isBaseline(&class.cf)) {
        try publish(gpa, diag, .{
            .entry = class.entry_name,
            .class_name = class.cf.thisName(),
            .class_file_offset = 6,
        });
        return error.ClassVersionNotBaseline;
    }
    const clinit = class.cf.findMethod("<clinit>", "()V") orelse return;
    const code = clinit.code orelse {
        try publish(gpa, diag, .{
            .entry = class.entry_name,
            .class_name = class.cf.thisName(),
            .method_name = clinit.name,
            .method_descriptor = clinit.descriptor,
        });
        return error.UnsupportedClassInitializer;
    };
    if (code.exception_table.len != 0 or !std.mem.eql(u8, code.code, "\xb1")) {
        try publish(gpa, diag, .{
            .entry = class.entry_name,
            .class_name = class.cf.thisName(),
            .method_name = clinit.name,
            .method_descriptor = clinit.descriptor,
            .bytecode_offset = 0,
            .class_file_offset = code.code_offset,
        });
        return error.UnsupportedClassInitializer;
    }
}

fn resolve(loaded: []const Loaded, caller: []const u8, call: bytecode.Call) !Job {
    const class_index: usize = find: {
        for (loaded, 0..) |c, i| if (std.mem.eql(u8, c.cf.thisName(), call.class_name)) break :find i;
        return error.UnresolvedMethod;
    };
    const method_index = methodIndex(&loaded[class_index].cf, call.method_name, call.descriptor) orelse {
        return error.UnresolvedMethod;
    };
    const method = &loaded[class_index].cf.methods[method_index];
    if (method.access_flags & classfile.acc.static == 0) return error.BadMethodRef;
    if (!canAccess(caller, call.class_name, method.access_flags)) return error.IllegalAccess;
    if (method.access_flags & (classfile.acc.native | classfile.acc.abstract) != 0 or method.code == null) {
        return error.MissingCode;
    }
    return .{ .class_index = class_index, .method_index = method_index };
}

fn canAccess(from: []const u8, to: []const u8, flags: u16) bool {
    if (flags & classfile.acc.public != 0) return true;
    if (flags & classfile.acc.private != 0) return std.mem.eql(u8, from, to);
    return std.mem.eql(u8, packageOf(from), packageOf(to));
}

fn packageOf(internal: []const u8) []const u8 {
    const slash = std.mem.lastIndexOfScalar(u8, internal, '/') orelse return "";
    return internal[0..slash];
}

fn methodIndex(cf: *const classfile.ClassFile, name: []const u8, descriptor: []const u8) ?usize {
    for (cf.methods, 0..) |m, i| {
        if (std.mem.eql(u8, m.name, name) and std.mem.eql(u8, m.descriptor, descriptor)) return i;
    }
    return null;
}

fn isBaseline(cf: *const classfile.ClassFile) bool {
    return cf.major == java_17_major and cf.minor == 0;
}

fn publish(gpa: Allocator, diag: *Diag, loc: Loc) !void {
    errdefer diag.deinit(gpa);
    diag.entry = try gpa.dupe(u8, loc.entry);
    if (loc.class_name.len != 0) diag.class_name = try gpa.dupe(u8, loc.class_name);
    if (loc.method_name) |m| diag.method_name = try gpa.dupe(u8, m);
    if (loc.method_descriptor) |d| diag.method_descriptor = try gpa.dupe(u8, d);
    diag.bytecode_offset = loc.bytecode_offset;
    diag.class_file_offset = loc.class_file_offset;
    diag.opcode_name = loc.opcode_name;
}

const t = std.testing;
const CT = classfile.testing;

test "idiv in main names the method and the bytecode offset" {
    const bytes = try jarWithMain(t.allocator, "\x04\x05\x6c\xb1", 2, 1, null);
    defer t.allocator.free(bytes);
    var diag: Diag = .{};
    defer diag.deinit(t.allocator);
    try t.expectError(error.UnsupportedOpcode, load(t.allocator, bytes, "com.example.Main", .{}, &diag));
    try t.expectEqual(@as(?u16, 2), diag.bytecode_offset);
    try t.expectEqualStrings("idiv", diag.opcode_name.?);
    try t.expectEqual(.unsupported, failureKind(error.UnsupportedOpcode).?);
    try t.expect(std.mem.indexOf(u8, diag.entry.?, "com/example/Main.class") != null);
    try t.expectEqualStrings("main", diag.method_name.?);
}

fn jarWithMain(
    gpa: Allocator,
    code_bytes: []const u8,
    max_stack: u16,
    max_locals: u16,
    smt: ?[]const u8,
) ![]u8 {
    var arena = std.heap.ArenaAllocator.init(gpa);
    defer arena.deinit();
    const a = arena.allocator();
    const cp = [_][]const u8{
        CT.utf8("com/example/Main"),
        CT.class(1),
        CT.utf8("java/lang/Object"),
        CT.class(3),
        CT.utf8("main"),
        CT.utf8(classfile.main_descriptor),
        CT.utf8("Code"),
        CT.utf8("StackMapTable"),
    };
    var code_attrs: [1]CT.AttrSpec = undefined;
    var n: usize = 0;
    if (smt) |s| {
        code_attrs[0] = .{ .name = 8, .data = s };
        n = 1;
    }
    const body = try CT.code(a, max_stack, max_locals, code_bytes, &.{}, code_attrs[0..n]);
    const attrs = [_]CT.AttrSpec{.{ .name = 7, .data = body }};
    const methods = [_]CT.MemberSpec{.{
        .access = classfile.acc.public | classfile.acc.static,
        .name = 5,
        .descriptor = 6,
        .attributes = &attrs,
    }};
    const class_bytes = try CT.build(a, .{
        .constants = &cp,
        .this_class = 2,
        .super_class = 4,
        .methods = &methods,
    });
    return zip.testing.build(gpa, &.{
        .{ .name = "com/example/Main.class", .data = class_bytes },
    }, "");
}
