//! Finds the classes of the program that are resource bundles, and writes the
//! class that `java.util.ResourceBundle` asks for them. A program names them
//! only in the text for `getBundle`.

const std = @import("std");
const Allocator = std.mem.Allocator;
const classfile = @import("classfile.zig");
const classpath = @import("classpath.zig");
const library = @import("library.zig");
const acc = classfile.acc;
const Op = library.Op;

pub const bundle = "java/util/ResourceBundle";
pub const control = bundle ++ "$Control";
/// In the library its method finds nothing.
const table = "java/util/BundleTable";
const descriptor = "(Ljava/lang/String;Z)Ljava/lang/Object;";

/// A class with a constructor without parameters.
pub const Found = struct {
    /// As `com/example/Texts`.
    name: []const u8,
    state: enum { open, closed, abstract },
};

/// The classes on the class path that extend a bundle of Java or each other.
pub fn named(gpa: Allocator, arena: Allocator, path: *const classpath.ClassPath, diag: *classpath.Diag) ![]const []const u8 {
    var supers: std.StringArrayHashMapUnmanaged([]const u8) = .empty;
    for (try path.classFiles(diag)) |file| {
        const found = try path.read(file, diag) orelse continue;
        var scratch: std.heap.ArenaAllocator = .init(gpa);
        defer scratch.deinit();
        var cdiag: classfile.Diagnostic = .{};
        // A wrong one matters only when the program uses it.
        const cf = classfile.parse(scratch.allocator(), found.data, &cdiag) catch |err| {
            if (err == error.OutOfMemory) return err;
            continue;
        };
        const name = cf.thisName();
        if (!std.mem.eql(u8, file[0 .. file.len - ".class".len], name)) continue;
        if (cf.superName()) |super| try supers.put(arena, try arena.dupe(u8, name), try arena.dupe(u8, super));
    }
    var out: std.ArrayList([]const u8) = .empty;
    for (supers.keys()) |name| {
        var super = name;
        // Wrong classes can go round in a circle.
        for (0..supers.count()) |_| super = supers.get(super) orelse break;
        for ([_][]const u8{ bundle, "java/util/ListResourceBundle", "java/util/PropertyResourceBundle" }) |own| {
            if (std.mem.eql(u8, super, own)) try out.append(arena, name);
        }
    }
    return out.items;
}

/// `BundleTable` with these. Each of its methods knows one and calls the next
/// one for the others.
pub fn tableClass(arena: Allocator, all: []const Found) !classfile.ClassFile {
    const methods = try arena.alloc(library.Method, all.len);
    for (methods, all, 0..) |*method, found, i| {
        const name = try arena.dupe(u8, found.name);
        std.mem.replaceScalar(u8, name, '/', '.');
        var ops: std.ArrayList(Op) = .empty;
        try ops.appendSlice(arena, &.{
            aload_0,                                                                                                                     .{ .string = name },
            .{ .call = .{ .opcode = invokevirtual, .class = library.string, .name = "equals", .descriptor = "(Ljava/lang/Object;)Z" } }, branch(ifeq, 0),
        });
        if (found.state == .open) try ops.appendSlice(arena, &.{
            iload_1,                                                                                               branch(ifeq, 1),
            .{ .class = .{ .opcode = new, .name = found.name } },                                                  dup,
            .{ .call = .{ .opcode = invokespecial, .class = found.name, .name = "<init>", .descriptor = "()V" } }, areturn,
            .{ .target = 1 },
        });
        try ops.appendSlice(arena, &.{ .{ .string = @tagName(found.state) }, areturn, .{ .target = 0 } });
        if (i + 1 == all.len) try ops.append(arena, aconst_null) else try ops.appendSlice(arena, &.{
            aload_0, iload_1, .{ .call = .{ .opcode = invokestatic, .class = table, .name = try methodName(arena, i + 1), .descriptor = descriptor } },
        });
        try ops.append(arena, areturn);
        method.* = .{ .flags = acc.static, .name = try methodName(arena, i), .descriptor = descriptor, .body = .{ .code = ops.items } };
    }
    return library.classOf(arena, .{ .name = table, .flags = acc.super | acc.final | acc.synthetic, .methods = methods });
}

fn methodName(arena: Allocator, number: usize) ![]const u8 {
    return if (number == 0) "find" else std.fmt.allocPrint(arena, "find{d}", .{number});
}

fn branch(opcode: u8, to: u8) Op {
    return .{ .branch = .{ .opcode = opcode, .to = to } };
}

const ifeq = 0x99;
const invokevirtual = 0xb6;
const invokespecial = 0xb7;
const invokestatic = 0xb8;
const new = 0xbb;

const aconst_null: Op = .{ .byte = 0x01 };
const iload_1: Op = .{ .byte = 0x1b };
const aload_0: Op = .{ .byte = 0x2a };
const dup: Op = .{ .byte = 0x59 };
const areturn: Op = .{ .byte = 0xb0 };
