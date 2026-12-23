//! The classes of the Java library that a program can use as if they were in
//! its JAR: `Object`, strings, the two streams of `System`, what the JVM throws, and what
//! `javac` and small programs need to throw and catch.
//!
//! Each is written here as the class file that would say the same, so the
//! rest of the compiler treats it like any other. Only the methods that are
//! listed exist. A native one is a function in runtime.c or llvm_emit.zig.
//! A name that starts with `-` is no name in Java: Java does the same in
//! another way.

const std = @import("std");
const Allocator = std.mem.Allocator;
const classfile = @import("classfile.zig");
const acc = classfile.acc;

const Entry = struct {
    name: []const u8,
    /// Null only for `Object`.
    super: ?[]const u8 = object,
    fields: []const classfile.Field = &.{},
    constructors: []const Constructor = &.{},
    methods: []const Method = &.{},
    final: bool = false,
};

/// What a constructor of an exception takes. All but those of `Throwable`
/// leave the work to the superclass.
const Constructor = enum {
    nothing,
    message,
    message_and_cause,
    /// The message is what the cause says.
    cause,
    /// The same without a message.
    only_cause,
    /// The message is made from an index.
    int,
    long,
};

const Method = struct {
    flags: u16 = acc.public,
    name: []const u8,
    descriptor: []const u8,
    body: union(enum) {
        native: Native,
        code: []const Op,
    },
    /// Where a branch in the code leads: with the locals of the start and an
    /// empty stack.
    frame: ?u6 = null,
};

const Op = union(enum) {
    /// An instruction without operands.
    byte: u8,
    /// `ldc_w` of a string.
    string: []const u8,
    field: struct { opcode: u8, name: []const u8, descriptor: []const u8 },
    class: struct { opcode: u8, name: []const u8 },
    branch: struct { opcode: u8, offset: u8 },
    /// Of the class with this name, or of this one.
    call: struct { opcode: u8, class: ?[]const u8 = null, name: []const u8, descriptor: []const u8 },
};

/// A method that is no bytecode. It borrows its arguments, and a reference
/// that it returns has a count for the caller.
pub const Native = struct {
    symbol: []const u8,
    /// llvm_emit.zig always defines it.
    in_ir: bool = false,
    /// Before the call, for the same arguments: the function `check` tells
    /// whether to throw what `zjar_throw_<throw>` makes. llvm_emit.zig defines
    /// the one and declares the other.
    fails: ?struct { check: []const u8, throw: []const u8 } = null,
};

pub const object = "java/lang/Object";
pub const string = "java/lang/String";
const print_stream = "java/io/PrintStream";

const two: []const Constructor = &.{ .nothing, .message };
const four: []const Constructor = &.{ .nothing, .message, .message_and_cause, .cause };

const object_methods = [_]Method{
    .{ .name = "equals", .descriptor = "(Ljava/lang/Object;)Z", .body = .{ .code = &.{ aload_0, aload_1, static("-same", "(Ljava/lang/Object;Ljava/lang/Object;)Z"), ireturn } } },
    .{ .name = "hashCode", .descriptor = "()I", .body = .{ .code = &.{ aload_0, static("-hash", "(Ljava/lang/Object;)I"), ireturn } } },
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{
        aload_0,                                                                   aload_0,
        .{ .call = .{ .opcode = 0xb6, .name = "hashCode", .descriptor = "()I" } }, static("-text", "(Ljava/lang/Object;I)Ljava/lang/String;"),
        areturn,
    } } },
    helper("-same", "(Ljava/lang/Object;Ljava/lang/Object;)Z", .{ .symbol = "zjar_same" }),
    helper("-hash", "(Ljava/lang/Object;)I", .{ .symbol = "zjar_identity_hash" }),
    helper("-text", "(Ljava/lang/Object;I)Ljava/lang/String;", .{ .symbol = "zjar_object_text" }),
};

fn helper(name: []const u8, descriptor: []const u8, native_code: Native) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .body = .{ .native = native_code } };
}

/// Calls a method of the same class.
fn static(name: []const u8, descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb8, .name = name, .descriptor = descriptor } };
}

const string_methods = [_]Method{
    .{ .name = "length", .descriptor = "()I", .body = .{ .native = .{ .symbol = "zjar_length", .in_ir = true } } },
    .{ .name = "isEmpty", .descriptor = "()Z", .body = .{ .native = .{ .symbol = "zjar_is_empty", .in_ir = true } } },
    .{ .name = "charAt", .descriptor = "(I)C", .body = .{ .native = .{ .symbol = "zjar_char_at", .in_ir = true, .fails = .{ .check = "zjar_has_no", .throw = "char_at" } } } },
    .{ .name = "equals", .descriptor = "(Ljava/lang/Object;)Z", .body = .{ .code = &.{ aload_0, aload_1, static("-equals", "(Ljava/lang/String;Ljava/lang/Object;)Z"), ireturn } } },
    helper("-equals", "(Ljava/lang/String;Ljava/lang/Object;)Z", .{ .symbol = "zjar_string_equals" }),
    .{ .name = "hashCode", .descriptor = "()I", .body = .{ .code = &.{ aload_0, static("-hash", "(Ljava/lang/String;)I"), ireturn } } },
    helper("-hash", "(Ljava/lang/String;)I", .{ .symbol = "zjar_string_hash" }),
    .{ .name = "compareTo", .descriptor = "(Ljava/lang/String;)I", .body = .{ .native = .{ .symbol = "zjar_string_compare", .fails = .{ .check = "zjar_is_not_there", .throw = "compare" } } } },
    .{ .name = "concat", .descriptor = "(Ljava/lang/String;)Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_string_concat", .fails = .{ .check = "zjar_is_not_there", .throw = "concat" } } } },
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, areturn } } },
    valueOf("I", "int"),
    valueOf("J", "long"),
    valueOf("F", "float"),
    valueOf("D", "double"),
    valueOf("C", "char"),
    valueOf("Z", "boolean"),
    .{ .flags = acc.public | acc.static, .name = "valueOf", .descriptor = "([C)Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_string_of_chars", .fails = .{ .check = "zjar_is_null", .throw = "no_value" } } } },
    .{
        .flags = acc.public | acc.static,
        .name = "valueOf",
        .descriptor = "(Ljava/lang/Object;)Ljava/lang/String;",
        .frame = 8,
        .body = .{
            .code = &.{
                aload_0,               .{ .branch = .{ .opcode = 0xc7, .offset = 7 } }, // ifnonnull
                .{ .string = "null" }, areturn,
                aload_0,               .{ .call = .{ .opcode = 0xb6, .class = object, .name = "toString", .descriptor = "()Ljava/lang/String;" } },
                areturn,
            },
        },
    },
};

fn valueOf(comptime descriptor: []const u8, comptime name: []const u8) Method {
    return .{ .flags = acc.public | acc.static, .name = "valueOf", .descriptor = "(" ++ descriptor ++ ")Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_string_of_" ++ name } } };
}

/// The static methods of `System` and `PrintStream` that give the two streams
/// and write to one. Java has other fields, and a constructor that takes them.
const system_methods = [_]Method{.{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = &.{
    iconst_0,  standard, field(0xb3, system_out),
    iconst_1,  standard, field(0xb3, system_err),
    @"return",
} } }};
const standard: Op = .{ .call = .{ .opcode = 0xb8, .class = print_stream, .name = "-standard", .descriptor = "(Z)Ljava/io/PrintStream;" } };
const system_out = stream("out");
const system_err = stream("err");
const is_error = hidden("-error", "Z");

fn stream(name: []const u8) classfile.Field {
    return .{ .access_flags = acc.public | acc.static | acc.final, .name = name, .descriptor = "L" ++ print_stream ++ ";", .attributes = &.{} };
}

const stream_methods = [_]Method{
    .{ .flags = acc.private, .name = "<init>", .descriptor = "(Z)V", .body = .{ .code = &.{
        aload_0,               .{ .call = .{ .opcode = 0xb7, .class = object, .name = "<init>", .descriptor = "()V" } },
        aload_0,               iload_1,
        field(0xb5, is_error), @"return",
    } } },
    .{ .flags = acc.public | acc.static, .name = "-standard", .descriptor = "(Z)Ljava/io/PrintStream;", .body = .{ .code = &.{
        .{ .class = .{ .opcode = 0xbb, .name = print_stream } },                  dup,     iload_0,
        .{ .call = .{ .opcode = 0xb7, .name = "<init>", .descriptor = "(Z)V" } }, areturn,
    } } },
    // With the end of a line or without.
    .{ .flags = acc.public | acc.static, .name = "-write", .descriptor = "(ZLjava/lang/String;Z)V", .body = .{ .native = .{ .symbol = "zjar_write" } } },
    .{ .name = "flush", .descriptor = "()V", .body = .{ .code = &.{@"return"} } },
    .{ .name = "println", .descriptor = "()V", .body = .{ .code = &.{ aload_0, field(0xb4, is_error), .{ .string = "" }, iconst_1, write, @"return" } } },
} ++ prints("I", iload_1) ++ prints("J", lload_1) ++ prints("F", fload_1) ++ prints("D", dload_1) ++ prints("C", iload_1) ++ prints("Z", iload_1) ++ prints("Ljava/lang/String;", aload_1) ++ prints("Ljava/lang/Object;", aload_1) ++ prints("[C", aload_1) ++ [_]Method{
    helper("-there", "(Ljava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_there", .fails = .{ .check = "zjar_is_null", .throw = "no_text" } }),
    helper("-chars", "([C)Ljava/lang/String;", .{ .symbol = "zjar_string_of_chars", .fails = .{ .check = "zjar_is_null", .throw = "no_buffer" } }),
};
const write: Op = .{ .call = .{ .opcode = 0xb8, .name = "-write", .descriptor = "(ZLjava/lang/String;Z)V" } };

/// `print` and `println` of a value of this type.
fn prints(comptime descriptor: []const u8, comptime load: Op) [2]Method {
    const is_object = std.mem.eql(u8, descriptor, "Ljava/lang/Object;");
    const text: []const Op = if (std.mem.eql(u8, descriptor, "Ljava/lang/String;"))
        &.{load}
    else if (descriptor[0] == '[')
        &.{ load, static("-chars", "([C)Ljava/lang/String;") }
    else
        &.{ load, .{ .call = .{ .opcode = 0xb8, .class = string, .name = "valueOf", .descriptor = "(" ++ descriptor ++ ")Ljava/lang/String;" } } };
    const start: []const Op = [_]Op{ aload_0, field(0xb4, is_error) } ++ text;
    // When `toString` returns null, `print` throws and `println` does not.
    const there: []const Op = if (is_object) &.{static("-there", "(Ljava/lang/String;)Ljava/lang/String;")} else &.{};
    return .{
        .{ .name = "print", .descriptor = "(" ++ descriptor ++ ")V", .body = .{ .code = start ++ there ++ [_]Op{ iconst_0, write, @"return" } } },
        .{ .name = "println", .descriptor = "(" ++ descriptor ++ ")V", .body = .{ .code = start ++ [_]Op{ iconst_1, write, @"return" } } },
    };
}

const throwable_methods = [_]Method{
    .{ .name = "getMessage", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, field(0xb4, message), areturn } } },
    .{ .name = "getLocalizedMessage", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{
        aload_0,
        .{ .call = .{ .opcode = 0xb6, .name = "getMessage", .descriptor = "()Ljava/lang/String;" } },
        areturn,
    } } },
    .{ .name = "getCause", .descriptor = "()Ljava/lang/Throwable;", .body = .{ .code = &.{ aload_0, field(0xb4, cause), areturn } } },
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{
        aload_0,                                                                                               aload_0,
        .{ .call = .{ .opcode = 0xb6, .name = "getLocalizedMessage", .descriptor = "()Ljava/lang/String;" } }, static("-text", "(Ljava/lang/Throwable;Ljava/lang/String;)Ljava/lang/String;"),
        areturn,
    } } },
    helper("-text", "(Ljava/lang/Throwable;Ljava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_throwable_text" }),
    // There is no trace to fill.
    .{ .name = "fillInStackTrace", .descriptor = "()Ljava/lang/Throwable;", .body = .{ .code = &.{ aload_0, areturn } } },
    // Null for null.
    .{
        .flags = acc.private | acc.static,
        .name = "-describe",
        .descriptor = "(Ljava/lang/Throwable;)Ljava/lang/String;",
        .frame = 6,
        .body = .{
            .code = &.{
                aload_0,     .{ .branch = .{ .opcode = 0xc7, .offset = 5 } }, // ifnonnull
                aconst_null, areturn,
                aload_0,     .{ .call = .{ .opcode = 0xb6, .name = "toString", .descriptor = "()Ljava/lang/String;" } },
                areturn,
            },
        },
    },
    // What Java prints when nothing catches the exception, without the traces.
    // `zjar_uncaught` in runtime.c does the same without calls.
    .{ .flags = acc.public | acc.static, .name = report, .descriptor = report_descriptor, .body = .{ .code = &.{
        iconst_1,   .{ .string = "Exception in thread \"main\" " }, iconst_0,                                    write_text,
        iconst_1,   aload_0,                                        text_of,                                     iconst_1,
        write_text, aload_0,                                        static("-seen", "(Ljava/lang/Throwable;)Z"), pop,
        aload_0,    get_cause,                                      static("-cause", report_descriptor),         @"return",
    } } },
    .{
        .flags = acc.private | acc.static,
        .name = "-cause",
        .descriptor = report_descriptor,
        .frame = 5,
        .body = .{
            .code = &.{
                aload_0,                                .{ .branch = .{ .opcode = 0xc7, .offset = 4 } }, // ifnonnull
                @"return",                              aload_0,
                static("-enclosed", report_descriptor), @"return",
            },
        },
    },
    .{
        .flags = acc.private | acc.static,
        .name = "-enclosed",
        .descriptor = report_descriptor,
        .frame = 21,
        .body = .{
            .code = &.{
                aload_0,    static("-seen", "(Ljava/lang/Throwable;)Z"), .{ .branch = .{ .opcode = 0x99, .offset = 17 } }, // ifeq
                iconst_1,   aload_0,                                     text_of,
                iconst_1,   caption,                                     iconst_1,
                write_text, @"return",                                   iconst_1,
                aload_0,    text_of,                                     iconst_0,
                caption,    iconst_1,                                    write_text,
                aload_0,    get_cause,                                   static("-cause", report_descriptor),
                @"return",
            },
        },
    },
    // Whether this was called with the exception before.
    helper("-seen", "(Ljava/lang/Throwable;)Z", .{ .symbol = "zjar_seen" }),
    helper("-caption", "(Ljava/lang/String;Z)Ljava/lang/String;", .{ .symbol = "zjar_caption" }),
};
const write_text: Op = .{ .call = .{ .opcode = 0xb8, .class = print_stream, .name = "-write", .descriptor = "(ZLjava/lang/String;Z)V" } };
const text_of: Op = .{ .call = .{ .opcode = 0xb8, .class = string, .name = "valueOf", .descriptor = "(Ljava/lang/Object;)Ljava/lang/String;" } };
const caption: Op = static("-caption", "(Ljava/lang/String;Z)Ljava/lang/String;");
const get_cause: Op = .{ .call = .{ .opcode = 0xb6, .name = "getCause", .descriptor = "()Ljava/lang/Throwable;" } };
const fill: [3]Op = .{ aload_0, .{ .call = .{ .opcode = 0xb6, .name = "fillInStackTrace", .descriptor = "()Ljava/lang/Throwable;" } }, pop };

/// A method of `Throwable`.
pub const report = "-report";
const report_descriptor = "(Ljava/lang/Throwable;)V";

/// `struct throwable` in runtime.c has them too.
const message = hidden("detailMessage", "Ljava/lang/String;");
const cause = hidden("cause", "Ljava/lang/Throwable;");

const aconst_null: Op = .{ .byte = 0x01 };
const iconst_0: Op = .{ .byte = 0x03 };
const iconst_1: Op = .{ .byte = 0x04 };
const iload_0: Op = .{ .byte = 0x1a };
const iload_1: Op = .{ .byte = 0x1b };
const lload_1: Op = .{ .byte = 0x1f };
const fload_1: Op = .{ .byte = 0x23 };
const dload_1: Op = .{ .byte = 0x27 };
const pop: Op = .{ .byte = 0x57 };
const dup: Op = .{ .byte = 0x59 };
const @"return": Op = .{ .byte = 0xb1 };
const aload_0: Op = .{ .byte = 0x2a };
const aload_1: Op = .{ .byte = 0x2b };
const aload_2: Op = .{ .byte = 0x2c };
const areturn: Op = .{ .byte = 0xb0 };
const ireturn: Op = .{ .byte = 0xac };
const describe: Op = .{ .call = .{ .opcode = 0xb8, .name = "-describe", .descriptor = "(Ljava/lang/Throwable;)Ljava/lang/String;" } };

fn field(opcode: u8, of: classfile.Field) Op {
    return .{ .field = .{ .opcode = opcode, .name = of.name, .descriptor = of.descriptor } };
}

fn indexMessage(descriptor: []const u8, symbol: []const u8) Method {
    return .{ .flags = acc.private | acc.static, .name = "-message", .descriptor = descriptor, .body = .{ .native = .{ .symbol = symbol } } };
}

const entries = [_]Entry{
    .{ .name = object, .super = null, .methods = &object_methods },
    .{ .name = string, .methods = &string_methods, .final = true },
    .{ .name = print_stream, .fields = &.{is_error}, .methods = &stream_methods },
    .{ .name = "java/lang/System", .fields = &.{ system_out, system_err }, .methods = &system_methods, .final = true },
    .{ .name = throwable, .fields = &.{ message, cause }, .constructors = four, .methods = &throwable_methods },
    .{ .name = "java/lang/Exception", .super = "java/lang/Throwable", .constructors = four },
    .{ .name = "java/lang/CloneNotSupportedException", .super = "java/lang/Exception", .constructors = two },
    .{ .name = "java/lang/InterruptedException", .super = "java/lang/Exception", .constructors = two },
    .{ .name = "java/io/IOException", .super = "java/lang/Exception", .constructors = four },
    .{ .name = "java/lang/RuntimeException", .super = "java/lang/Exception", .constructors = four },
    .{ .name = "java/lang/ArithmeticException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/ArrayStoreException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/ClassCastException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/IllegalArgumentException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/lang/NumberFormatException", .super = "java/lang/IllegalArgumentException", .constructors = two },
    .{ .name = "java/lang/IllegalStateException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/lang/IndexOutOfBoundsException", .super = "java/lang/RuntimeException", .constructors = &.{ .nothing, .message, .int, .long }, .methods = &.{ indexMessage("(I)Ljava/lang/String;", "zjar_index_message"), indexMessage("(J)Ljava/lang/String;", "zjar_long_index_message") } },
    .{ .name = "java/lang/ArrayIndexOutOfBoundsException", .super = "java/lang/IndexOutOfBoundsException", .constructors = &.{ .nothing, .message, .int }, .methods = &.{indexMessage("(I)Ljava/lang/String;", "zjar_array_index_message")} },
    .{ .name = "java/lang/StringIndexOutOfBoundsException", .super = "java/lang/IndexOutOfBoundsException", .constructors = &.{ .nothing, .message, .int }, .methods = &.{indexMessage("(I)Ljava/lang/String;", "zjar_string_index_message")} },
    .{ .name = "java/lang/NegativeArraySizeException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/NullPointerException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/UnsupportedOperationException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/util/ConcurrentModificationException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/util/NoSuchElementException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/lang/Error", .super = "java/lang/Throwable", .constructors = four },
    .{ .name = "java/lang/AssertionError", .super = "java/lang/Error", .constructors = &.{ .nothing, .message_and_cause }, .methods = &assertion_methods },
    .{ .name = "java/lang/LinkageError", .super = "java/lang/Error", .constructors = &.{ .nothing, .message, .message_and_cause } },
    .{ .name = "java/lang/ExceptionInInitializerError", .super = "java/lang/LinkageError", .constructors = &.{ .nothing, .message, .only_cause } },
    .{ .name = "java/lang/NoClassDefFoundError", .super = "java/lang/LinkageError", .constructors = two },
};

/// `assert` with a detail. If that is an exception, it is the cause too.
const assertion_methods = [_]Method{
    .{ .name = "<init>", .descriptor = "(Ljava/lang/Object;)V", .body = .{ .code = &.{
        aload_0,
        aload_1,
        .{ .call = .{ .opcode = 0xb8, .class = string, .name = "valueOf", .descriptor = "(Ljava/lang/Object;)Ljava/lang/String;" } },
        aload_1,
        static("-cause", "(Ljava/lang/Object;)Ljava/lang/Throwable;"),
        .{ .call = .{ .opcode = 0xb7, .class = "java/lang/Error", .name = "<init>", .descriptor = "(Ljava/lang/String;Ljava/lang/Throwable;)V" } },
        @"return",
    } } },
    .{
        .flags = acc.private | acc.static,
        .name = "-cause",
        .descriptor = "(Ljava/lang/Object;)Ljava/lang/Throwable;",
        .frame = 12,
        .body = .{
            .code = &.{
                aload_0,     .{ .class = .{ .opcode = 0xc1, .name = throwable } }, .{ .branch = .{ .opcode = 0x99, .offset = 8 } }, // ifeq
                aload_0,     .{ .class = .{ .opcode = 0xc0, .name = throwable } }, areturn,
                aconst_null, areturn,
            },
        },
    },
};

fn hidden(name: []const u8, descriptor: []const u8) classfile.Field {
    return .{ .access_flags = acc.private, .name = name, .descriptor = descriptor, .attributes = &.{} };
}

/// What a method of a class that comes from here is, if it is not bytecode.
pub fn native(class_name: []const u8, name: []const u8, descriptor: []const u8) ?Native {
    for (entries) |entry| {
        if (!std.mem.eql(u8, entry.name, class_name)) continue;
        for (entry.methods) |m| {
            if (m.body == .native and std.mem.eql(u8, m.name, name) and std.mem.eql(u8, m.descriptor, descriptor)) return m.body.native;
        }
    }
    return null;
}

/// What the runtime throws, as `enum thrown` in runtime.c.
pub const Thrown = enum {
    arithmetic,
    null_pointer,
    array_index,
    string_index,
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
            .string_index => "java/lang/StringIndexOutOfBoundsException",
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
        var writer: Writer = .{ .arena = arena, .name = entry.name };
        try writer.constants.append(arena, .unused);
        var methods: std.ArrayList(classfile.Method) = .empty;
        for (entry.constructors) |constructor| try methods.append(arena, try writer.method(try constructorOf(arena, entry, constructor)));
        for (entry.methods) |m| try methods.append(arena, try writer.method(m));
        const this_class = try writer.class(entry.name);
        const super_class = if (entry.super) |super| try writer.class(super) else 0;
        cf.* = .{
            .minor = 0,
            .major = 61,
            .constants = writer.constants.items,
            .access_flags = acc.public | acc.super | (if (entry.final) acc.final else 0),
            .this_class = this_class,
            .super_class = super_class,
            .interfaces = &.{},
            .fields = entry.fields,
            .methods = methods.items,
            .attributes = &.{},
            .bootstrap_methods = &.{},
        };
    }
    return out;
}

const Writer = struct {
    arena: Allocator,
    name: []const u8,
    constants: std.ArrayList(classfile.Constant) = .empty,

    fn method(w: *Writer, m: Method) error{OutOfMemory}!classfile.Method {
        const slots = classfile.methodDescriptorSlots(m.descriptor).? + @intFromBool(m.flags & acc.static == 0);
        return .{
            .access_flags = m.flags | (if (m.body == .native) acc.native else 0),
            .name = m.name,
            .descriptor = m.descriptor,
            .arg_slots = @intCast(slots),
            .attributes = &.{},
            .code = switch (m.body) {
                .native => null,
                .code => |ops| .{
                    .max_stack = 4,
                    .max_locals = @intCast(slots),
                    .code = try w.instructions(ops),
                    .code_offset = 0,
                    .exception_table = &.{},
                    .attributes = &.{},
                    .stack_map_table = if (m.frame) |at| try w.arena.dupe(u8, &.{ 0, 1, at }) else null,
                },
            },
        };
    }

    fn instructions(w: *Writer, ops: []const Op) ![]const u8 {
        var out: std.ArrayList(u8) = .empty;
        for (ops) |op| {
            const opcode, const constant = switch (op) {
                .byte => |byte| {
                    try out.append(w.arena, byte);
                    continue;
                },
                .string => |text| .{ 0x13, classfile.Constant{ .string = try w.add(.{ .utf8 = text }) } },
                .class => |c| .{ c.opcode, classfile.Constant{ .class = try w.add(.{ .utf8 = c.name }) } },
                .branch => |b| {
                    try out.appendSlice(w.arena, &.{ b.opcode, 0, b.offset });
                    continue;
                },
                .field => |f| .{ f.opcode, classfile.Constant{ .fieldref = try w.member(w.name, f.name, f.descriptor) } },
                .call => |c| .{ c.opcode, classfile.Constant{ .methodref = try w.member(c.class orelse w.name, c.name, c.descriptor) } },
            };
            const index = try w.add(constant);
            try out.appendSlice(w.arena, &.{ opcode, @intCast(index >> 8), @truncate(index) });
        }
        return out.items;
    }

    fn member(w: *Writer, class_name: []const u8, name: []const u8, descriptor: []const u8) !classfile.MemberRef {
        const class_index = try w.class(class_name);
        const name_index = try w.add(.{ .utf8 = name });
        const descriptor_index = try w.add(.{ .utf8 = descriptor });
        return .{ .class = class_index, .name_and_type = try w.add(.{ .name_and_type = .{ .name = name_index, .descriptor = descriptor_index } }) };
    }

    fn class(w: *Writer, name: []const u8) !u16 {
        return w.add(.{ .class = try w.add(.{ .utf8 = name }) });
    }

    /// Twice the same constant does no harm.
    fn add(w: *Writer, constant: classfile.Constant) error{OutOfMemory}!u16 {
        try w.constants.append(w.arena, constant);
        return @intCast(w.constants.items.len - 1);
    }
};

/// The bytecode of a constructor.
fn constructorOf(arena: Allocator, entry: Entry, takes: Constructor) error{OutOfMemory}!Method {
    const descriptor = switch (takes) {
        .nothing => "()V",
        .message => "(Ljava/lang/String;)V",
        .message_and_cause => "(Ljava/lang/String;Ljava/lang/Throwable;)V",
        .cause, .only_cause => "(Ljava/lang/Throwable;)V",
        .int => "(I)V",
        .long => "(J)V",
    };
    const above: Op = .{ .call = .{ .opcode = 0xb7, .class = entry.super.?, .name = "<init>", .descriptor = switch (takes) {
        .int, .long => "(Ljava/lang/String;)V",
        .only_cause => "(Ljava/lang/String;Ljava/lang/Throwable;)V",
        else => descriptor,
    } } };
    const made: Op = .{ .call = .{ .opcode = 0xb8, .name = "-message", .descriptor = if (takes == .int) "(I)Ljava/lang/String;" else "(J)Ljava/lang/String;" } };
    const plain: Op = .{ .call = .{ .opcode = 0xb7, .class = entry.super.?, .name = "<init>", .descriptor = "()V" } };
    const ops: []const Op = if (entry.fields.len != 0) switch (takes) {
        .nothing => &([_]Op{ aload_0, plain } ++ fill ++ [_]Op{@"return"}),
        .message => &([_]Op{ aload_0, plain } ++ fill ++ [_]Op{ aload_0, aload_1, field(0xb5, message), @"return" }),
        .message_and_cause => &([_]Op{ aload_0, plain } ++ fill ++ [_]Op{ aload_0, aload_1, field(0xb5, message), aload_0, aload_2, field(0xb5, cause), @"return" }),
        .cause => &([_]Op{ aload_0, plain } ++ fill ++ [_]Op{ aload_0, aload_1, describe, field(0xb5, message), aload_0, aload_1, field(0xb5, cause), @"return" }),
        .only_cause, .int, .long => unreachable,
    } else switch (takes) {
        .nothing => &.{ aload_0, above, @"return" },
        .message, .cause => &.{ aload_0, aload_1, above, @"return" },
        .message_and_cause => &.{ aload_0, aload_1, aload_2, above, @"return" },
        .only_cause => &.{ aload_0, aconst_null, aload_1, above, @"return" },
        .int => &.{ aload_0, iload_1, made, above, @"return" },
        .long => &.{ aload_0, lload_1, made, above, @"return" },
    };
    return .{ .name = "<init>", .descriptor = descriptor, .body = .{ .code = try arena.dupe(Op, ops) } };
}

pub const throwable = "java/lang/Throwable";

/// Whether this method of `Throwable` gives the exception a cause.
pub fn setsCause(name: []const u8, descriptor: []const u8) bool {
    return std.mem.eql(u8, name, "<init>") and std.mem.endsWith(u8, descriptor, "Ljava/lang/Throwable;)V");
}

/// Whether this is a final method of `Throwable`, which has none here.
pub fn isFinal(name: []const u8, descriptor: []const u8) bool {
    return std.mem.eql(u8, name, "addSuppressed") and std.mem.eql(u8, descriptor, "(Ljava/lang/Throwable;)V") or
        std.mem.eql(u8, name, "getSuppressed") and std.mem.eql(u8, descriptor, "()[Ljava/lang/Throwable;");
}

/// Whether this is what Java calls to print an exception that nothing caught.
pub fn isTrace(name: []const u8, descriptor: []const u8) bool {
    return std.mem.eql(u8, name, "printStackTrace") and std.mem.eql(u8, descriptor, "(Ljava/io/PrintStream;)V");
}

/// Whether that calls this method of the exception.
pub fn isInReport(name: []const u8, descriptor: []const u8) bool {
    const methods = [_]struct { []const u8, []const u8 }{
        .{ "getCause", "()Ljava/lang/Throwable;" },
        .{ "getLocalizedMessage", "()Ljava/lang/String;" },
        .{ "getMessage", "()Ljava/lang/String;" },
        .{ "toString", "()Ljava/lang/String;" },
    };
    for (methods) |method| if (std.mem.eql(u8, name, method[0]) and std.mem.eql(u8, descriptor, method[1])) return true;
    return false;
}

test "each superclass comes before the class" {
    for (entries[1..], 1..) |entry, i| {
        for (entries[0..i]) |above| {
            if (std.mem.eql(u8, above.name, entry.super.?)) break;
        } else return error.TestUnexpectedResult;
    }
    for (std.enums.values(Thrown)) |thrown| {
        for (entries) |entry| {
            if (std.mem.eql(u8, entry.name, thrown.className())) break;
        } else return error.TestUnexpectedResult;
    }
}

test "no table of methods holds a native method" {
    // Its function borrows its arguments and never throws, unlike others.
    for (entries) |entry| {
        for (entry.methods) |m| {
            if (m.body != .native or m.flags & (acc.private | acc.static) != 0) continue;
            if (!entry.final) return error.TestUnexpectedResult;
            for (object_methods) |of| if (std.mem.eql(u8, m.name, of.name)) return error.TestUnexpectedResult;
        }
    }
}

test "only what a constructor of Throwable with a cause does can close a cycle" {
    for (entries) |entry| {
        for (entry.fields) |f| {
            if (std.mem.eql(u8, f.descriptor, "Ljava/lang/String;") or f.descriptor[0] != 'L' or f.access_flags & acc.static != 0) continue;
            try std.testing.expectEqualStrings(throwable, entry.name);
            try std.testing.expectEqualStrings(cause.name, f.name);
        }
    }
    try std.testing.expect(setsCause("<init>", "(Ljava/lang/Throwable;)V"));
    try std.testing.expect(setsCause("<init>", "(Ljava/lang/String;Ljava/lang/Throwable;)V"));
    try std.testing.expect(!setsCause("<init>", "(Ljava/lang/String;)V"));
    try std.testing.expect(!setsCause("getCause", "()Ljava/lang/Throwable;"));
}
