//! The classes of the Java library that a program can use as if they were in
//! its JAR: strings, what the JVM throws, and what `javac` and small programs
//! need to throw and catch.
//!
//! Each is written here as the class file that would say the same, so the
//! rest of the compiler treats it like any other. An exception has a
//! constructor without parameters and no other method, and a message that only
//! the runtime sets and prints. A string has no methods at all yet.

const std = @import("std");
const Allocator = std.mem.Allocator;
const classfile = @import("classfile.zig");

const Entry = struct {
    name: []const u8,
    super: []const u8,
    fields: []const classfile.Field = &.{},
    /// Final, and without the constructor.
    closed: bool = false,
};

pub const string = "java/lang/String";

/// `struct throwable` in runtime.c has the fields too.
const entries = [_]Entry{
    .{ .name = string, .super = "java/lang/Object", .closed = true },
    .{ .name = "java/lang/Throwable", .super = "java/lang/Object", .fields = &.{hidden("detailMessage", "[B")} },
    .{ .name = "java/lang/Exception", .super = "java/lang/Throwable" },
    .{ .name = "java/lang/CloneNotSupportedException", .super = "java/lang/Exception" },
    .{ .name = "java/lang/InterruptedException", .super = "java/lang/Exception" },
    .{ .name = "java/io/IOException", .super = "java/lang/Exception" },
    .{ .name = "java/lang/RuntimeException", .super = "java/lang/Exception" },
    .{ .name = "java/lang/ArithmeticException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/lang/ArrayStoreException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/lang/ClassCastException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/lang/IllegalArgumentException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/lang/NumberFormatException", .super = "java/lang/IllegalArgumentException" },
    .{ .name = "java/lang/IllegalStateException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/lang/IndexOutOfBoundsException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/lang/ArrayIndexOutOfBoundsException", .super = "java/lang/IndexOutOfBoundsException" },
    .{ .name = "java/lang/NegativeArraySizeException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/lang/NullPointerException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/lang/UnsupportedOperationException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/util/ConcurrentModificationException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/util/NoSuchElementException", .super = "java/lang/RuntimeException" },
    .{ .name = "java/lang/Error", .super = "java/lang/Throwable" },
    .{ .name = "java/lang/AssertionError", .super = "java/lang/Error" },
    .{ .name = "java/lang/LinkageError", .super = "java/lang/Error" },
    .{ .name = "java/lang/ExceptionInInitializerError", .super = "java/lang/LinkageError", .fields = &.{hidden("cause", "Ljava/lang/Throwable;")} },
    .{ .name = "java/lang/NoClassDefFoundError", .super = "java/lang/LinkageError", .fields = &.{hidden("cause", "Ljava/lang/Throwable;")} },
};

fn hidden(name: []const u8, descriptor: []const u8) classfile.Field {
    return .{ .access_flags = classfile.acc.private, .name = name, .descriptor = descriptor, .attributes = &.{} };
}

/// What the runtime throws, as `enum thrown` in runtime.c.
pub const Thrown = enum {
    arithmetic,
    null_pointer,
    array_index,
    array_store,
    class_cast,
    negative_size,
    /// The last two only if the program can catch what an initializer throws.
    initializer,
    no_class,

    pub fn className(thrown: Thrown) []const u8 {
        return switch (thrown) {
            .arithmetic => "java/lang/ArithmeticException",
            .null_pointer => "java/lang/NullPointerException",
            .array_index => "java/lang/ArrayIndexOutOfBoundsException",
            .array_store => "java/lang/ArrayStoreException",
            .class_cast => "java/lang/ClassCastException",
            .negative_size => "java/lang/NegativeArraySizeException",
            .initializer => "java/lang/ExceptionInInitializerError",
            .no_class => "java/lang/NoClassDefFoundError",
        };
    }
};

pub fn classes(arena: Allocator) error{OutOfMemory}![]const classfile.ClassFile {
    const out = try arena.alloc(classfile.ClassFile, entries.len);
    for (entries, out) |entry, *cf| {
        cf.* = .{
            .minor = 0,
            .major = 61,
            .constants = try arena.dupe(classfile.Constant, &.{
                .unused,
                .{ .utf8 = entry.name },
                .{ .class = 1 },
                .{ .utf8 = entry.super },
                .{ .class = 3 },
                .{ .utf8 = "<init>" },
                .{ .utf8 = "()V" },
                .{ .name_and_type = .{ .name = 5, .descriptor = 6 } },
                .{ .methodref = .{ .class = 4, .name_and_type = 7 } },
            }),
            .access_flags = classfile.acc.public | classfile.acc.super | (if (entry.closed) classfile.acc.final else 0),
            .this_class = 2,
            .super_class = 4,
            .interfaces = &.{},
            .fields = entry.fields,
            .methods = if (entry.closed) &.{} else &.{.{
                .access_flags = classfile.acc.public,
                .name = "<init>",
                .descriptor = "()V",
                .arg_slots = 1,
                .attributes = &.{},
                .code = .{
                    .max_stack = 1,
                    .max_locals = 1,
                    // aload_0; invokespecial 8; return
                    .code = "\x2a\xb7\x00\x08\xb1",
                    .code_offset = 0,
                    .exception_table = &.{},
                    .attributes = &.{},
                    .stack_map_table = null,
                },
            }},
            .attributes = &.{},
            .bootstrap_methods = &.{},
        };
    }
    return out;
}

pub const throwable = "java/lang/Throwable";

/// Whether this is a final method of `Throwable`, which has none here.
pub fn isFinal(name: []const u8, descriptor: []const u8) bool {
    return std.mem.eql(u8, name, "addSuppressed") and std.mem.eql(u8, descriptor, "(Ljava/lang/Throwable;)V") or
        std.mem.eql(u8, name, "getSuppressed") and std.mem.eql(u8, descriptor, "()[Ljava/lang/Throwable;");
}

/// Whether Java calls this method of an exception itself, when it is made or
/// to print one that nothing caught.
pub fn isCalledByJava(name: []const u8, descriptor: []const u8) bool {
    const methods = [_]struct { []const u8, []const u8 }{
        .{ "fillInStackTrace", "()Ljava/lang/Throwable;" },
        .{ "getCause", "()Ljava/lang/Throwable;" },
        .{ "getLocalizedMessage", "()Ljava/lang/String;" },
        .{ "getMessage", "()Ljava/lang/String;" },
        .{ "printStackTrace", "(Ljava/io/PrintStream;)V" },
        .{ "toString", "()Ljava/lang/String;" },
    };
    for (methods) |method| if (std.mem.eql(u8, name, method[0]) and std.mem.eql(u8, descriptor, method[1])) return true;
    return false;
}

test "each superclass comes before the class" {
    for (entries[1..], 1..) |entry, i| {
        for (entries[0..i]) |above| {
            if (std.mem.eql(u8, above.name, entry.super)) break;
        } else if (!std.mem.eql(u8, entry.super, "java/lang/Object")) return error.TestUnexpectedResult;
    }
    for (std.enums.values(Thrown)) |thrown| {
        for (entries) |entry| {
            if (std.mem.eql(u8, entry.name, thrown.className())) break;
        } else return error.TestUnexpectedResult;
    }
}
