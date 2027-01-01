//! `java/util/Arrays`. What needs no method of an element is C, in runtime.c.
//! The rest is bytecode, whose loops keep their variables in more parameters
//! of a hidden method, since library.zig has no other locals.

const acc = @import("classfile.zig").acc;
const library = @import("library.zig");
const Entry = library.Entry;
const Method = library.Method;
const Native = library.Native;
const Op = library.Op;

const O = "Ljava/lang/Object;";
const S = "Ljava/lang/String;";
const B = "Ljava/lang/StringBuilder;";
const C = "Ljava/util/Comparator;";
const objects = "[" ++ O;
const comparables = "[Ljava/lang/Comparable;";
const class_name = "java/util/Arrays";
const builder = "java/lang/StringBuilder";
/// Written in Java, in library/java/util/ArrayParts.java.
const in_java = [_]Method{
    code("compare", "([Ljava/lang/Comparable;[Ljava/lang/Comparable;)I", &.{ a(0), a(1), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "compare", .descriptor = "([Ljava/lang/Comparable;[Ljava/lang/Comparable;)I" } }, ireturn }),
    code("compare", "([Ljava/lang/Comparable;II[Ljava/lang/Comparable;II)I", &.{ a(0), i(1), i(2), a(3), i(4), i(5), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "compare", .descriptor = "([Ljava/lang/Comparable;II[Ljava/lang/Comparable;II)I" } }, ireturn }),
    code("mismatch", "(" ++ objects ++ objects ++ ")I", &.{ a(0), a(1), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "mismatch", .descriptor = "(" ++ objects ++ objects ++ ")I" } }, ireturn }),
    code("mismatch", "(" ++ objects ++ "II" ++ objects ++ "II)I", &.{ a(0), i(1), i(2), a(3), i(4), i(5), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "mismatch", .descriptor = "(" ++ objects ++ "II" ++ objects ++ "II)I" } }, ireturn }),
    code("compare", "(" ++ objects ++ objects ++ C ++ ")I", &.{ a(0), a(1), a(2), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "compare", .descriptor = "(" ++ objects ++ objects ++ C ++ ")I" } }, ireturn }),
    code("compare", "(" ++ objects ++ "II" ++ objects ++ "II" ++ C ++ ")I", &.{ a(0), i(1), i(2), a(3), i(4), i(5), a(6), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "compare", .descriptor = "(" ++ objects ++ "II" ++ objects ++ "II" ++ C ++ ")I" } }, ireturn }),
    code("mismatch", "(" ++ objects ++ objects ++ C ++ ")I", &.{ a(0), a(1), a(2), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "mismatch", .descriptor = "(" ++ objects ++ objects ++ C ++ ")I" } }, ireturn }),
    code("mismatch", "(" ++ objects ++ "II" ++ objects ++ "II" ++ C ++ ")I", &.{ a(0), i(1), i(2), a(3), i(4), i(5), a(6), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "mismatch", .descriptor = "(" ++ objects ++ "II" ++ objects ++ "II" ++ C ++ ")I" } }, ireturn }),
    code("equals", "(" ++ objects ++ objects ++ C ++ ")Z", &.{ a(0), a(1), a(2), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "equals", .descriptor = "(" ++ objects ++ objects ++ C ++ ")Z" } }, ireturn }),
    code("equals", "(" ++ objects ++ "II" ++ objects ++ "II" ++ C ++ ")Z", &.{ a(0), i(1), i(2), a(3), i(4), i(5), a(6), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "equals", .descriptor = "(" ++ objects ++ "II" ++ objects ++ "II" ++ C ++ ")Z" } }, ireturn }),
    code("parallelPrefix", "(" ++ objects ++ "Ljava/util/function/BinaryOperator;)V", &.{ a(0), a(1), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "parallelPrefix", .descriptor = "(" ++ objects ++ "Ljava/util/function/BinaryOperator;)V" } }, @"return" }),
    code("parallelPrefix", "(" ++ objects ++ "IILjava/util/function/BinaryOperator;)V", &.{ a(0), i(1), i(2), a(3), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "parallelPrefix", .descriptor = "(" ++ objects ++ "IILjava/util/function/BinaryOperator;)V" } }, @"return" }),
    code("parallelPrefix", "([ILjava/util/function/IntBinaryOperator;)V", &.{ a(0), a(1), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "parallelPrefix", .descriptor = "([ILjava/util/function/IntBinaryOperator;)V" } }, @"return" }),
    code("parallelPrefix", "([IIILjava/util/function/IntBinaryOperator;)V", &.{ a(0), i(1), i(2), a(3), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "parallelPrefix", .descriptor = "([IIILjava/util/function/IntBinaryOperator;)V" } }, @"return" }),
    code("parallelPrefix", "([JLjava/util/function/LongBinaryOperator;)V", &.{ a(0), a(1), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "parallelPrefix", .descriptor = "([JLjava/util/function/LongBinaryOperator;)V" } }, @"return" }),
    code("parallelPrefix", "([JIILjava/util/function/LongBinaryOperator;)V", &.{ a(0), i(1), i(2), a(3), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "parallelPrefix", .descriptor = "([JIILjava/util/function/LongBinaryOperator;)V" } }, @"return" }),
    code("parallelPrefix", "([DLjava/util/function/DoubleBinaryOperator;)V", &.{ a(0), a(1), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "parallelPrefix", .descriptor = "([DLjava/util/function/DoubleBinaryOperator;)V" } }, @"return" }),
    code("parallelPrefix", "([DIILjava/util/function/DoubleBinaryOperator;)V", &.{ a(0), i(1), i(2), a(3), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "parallelPrefix", .descriptor = "([DIILjava/util/function/DoubleBinaryOperator;)V" } }, @"return" }),
    code("copyOf", "(" ++ objects ++ "ILjava/lang/Class;)" ++ objects, &.{ a(0), i(1), a(2), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "copyOf", .descriptor = "(" ++ objects ++ "ILjava/lang/Class;)" ++ objects } }, areturn }),
    code("copyOfRange", "(" ++ objects ++ "IILjava/lang/Class;)" ++ objects, &.{ a(0), i(1), i(2), a(3), .{ .call = .{ .opcode = 0xb8, .class = parts, .name = "copyOfRange", .descriptor = "(" ++ objects ++ "IILjava/lang/Class;)" ++ objects } }, areturn }),
};
const parts = "java/util/ArrayParts";
const comparator = "java/util/Comparator";
/// The order that `parallelSort` uses if it gets none. It is not the one of
/// `Comparator.naturalOrder`: it calls its variables otherwise.
const natural = "java/util/Arrays$NaturalOrder";
/// The arrays that `deepToString` is in, from the inside to the outside. Java
/// has a `HashSet` of them.
const path = "java/util/Arrays$-path";
const P = "L" ++ path ++ ";";

pub const entries = [_]Entry{
    .{ .name = class_name, .methods = methods, .max_stack = 12 },
    .{
        .name = natural,
        .interfaces = &.{comparator},
        .methods = &.{
            .{ .flags = 0, .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{ a(0), make_object, @"return" } } },
            .{ .name = "compare", .descriptor = "(" ++ O ++ O ++ ")I", .body = .{ .code = &.{ a(1), a(2), aconst_null, nullIn("first"), compare, ireturn } } },
        },
        .flags = acc.super | acc.final,
    },
    .{
        .name = path,
        .fields = &.{
            .{ .access_flags = acc.private | acc.final, .name = "array", .descriptor = objects, .attributes = &.{} },
            .{ .access_flags = acc.private | acc.final, .name = "outer", .descriptor = P, .attributes = &.{} },
        },
        .methods = &.{
            .{ .flags = 0, .name = "<init>", .descriptor = "(" ++ objects ++ P ++ ")V", .body = .{ .code = &.{
                a(0),        make_object,
                a(0),        a(1),
                array(0xb5), a(0),
                a(2),        outer(0xb5),
                @"return",
            } } },
            .{ .flags = acc.static, .name = "-has", .descriptor = "(" ++ P ++ O ++ ")Z", .body = .{ .code = &.{
                target(0), a(0),            branch(ifnonnull, 1), iconst_0, ireturn,
                target(1), a(0),            array(0xb4),          a(1),     branch(if_acmpne, 2),
                iconst_1,  ireturn,         target(2),            a(0),     outer(0xb4),
                astore(0), branch(goto, 0),
            } } },
        },
        .flags = acc.super | acc.final,
    },
};

const make_object: Op = .{ .call = .{ .opcode = 0xb7, .class = library.object, .name = "<init>", .descriptor = "()V" } };

fn array(opcode: u8) Op {
    return .{ .field = .{ .opcode = opcode, .class = path, .name = "array", .descriptor = objects } };
}

fn outer(opcode: u8) Op {
    return .{ .field = .{ .opcode = opcode, .class = path, .name = "outer", .descriptor = P } };
}

const methods = methods: {
    @setEvalBranchQuota(100_000);
    var all: []const Method = &(general ++ in_java ++ of_objects ++ sorting ++ deep);
    for ("ZBCSIJFD") |of| all = all ++ primitive(of);
    all = all ++ streams(objects, "java/util/Spliterator", "java/util/stream/Stream");
    for ("IJD", [_][]const u8{ "Int", "Long", "Double" }) |of, name| all = all ++ streams("[" ++ .{of}, "java/util/Spliterator$Of" ++ name, "java/util/stream/" ++ name ++ "Stream");
    break :methods all;
};

const no_array = "Cannot read the array length because \"a\" is null";
const no_other = "Cannot read the array length because \"b\" is null";
const no_original = "Cannot read the array length because \"original\" is null";

const general = [_]Method{
    // Throws a NullPointerException with the text if the object is null.
    helper("-need", "(" ++ O ++ S ++ ")V", .{ .fails = .{ .check = "zjar_is_nothing", .throw = "missing" } }),
    // Checks the range, from here to there, of an array of this length.
    hidden("-slice", "(III)V", &([_]Op{ i(0), i(1), branch(if_icmpgt, 0), i(0), i(1), i(2), static("-within", "(III)V"), @"return", target(0) } ++
        illegal("fromIndex(\x01) > toIndex(\x01)"))),
    helper("-within", "(III)V", .{ .fails = .{ .check = "zjar_is_no_range", .throw = "slice" } }),
    helper("-size", "(I)V", .{ .fails = .{ .check = "zjar_is_negative", .throw = "size" } }),
    // The difference can be too large for an `int`, which then is negative.
    hidden("-span", "(II)V", &([_]Op{ i(1), i(0), isub, branch(ifge, 0) } ++ illegal("\x01 > \x01") ++ [_]Op{ target(0), @"return" })),
    // 0 for what is no array, 1 for an array of a primitive type, else 2.
    helper("-kind", "(" ++ O ++ ")I", .{ .symbol = "zjar_array_kind" }),
    helper("-text", "(" ++ O ++ ")" ++ S, .{ .symbol = "zjar_array_text" }),
    helper("-hash", "(" ++ O ++ ")I", .{ .symbol = "zjar_array_hash" }),
    helper("-equal", "(" ++ O ++ O ++ ")Z", .{ .symbol = "zjar_arrays_equal" }),
};

/// Throws an exception whose message has the first two parameters, `int`s.
fn illegal(comptime recipe: []const u8) [7]Op {
    const name = "java/lang/IllegalArgumentException";
    return .{
        .{ .class = .{ .opcode = 0xbb, .name = name } },
        dup,
        i(0),
        i(1),
        .{ .text = .{ .recipe = recipe, .takes = "(II" } },
        .{ .call = .{ .opcode = 0xb7, .class = name, .name = "<init>", .descriptor = "(" ++ S ++ ")V" } },
        .{ .byte = 0xbf },
    };
}

/// Checks the range in these two parameters as Java does.
fn slice(comptime load: Op, comptime from: u8, comptime message: []const u8) []const Op {
    return &([_]Op{ i(from), i(from + 1) } ++ need(load, message) ++ [_]Op{ arraylength, static("-slice", "(III)V") });
}

/// Written in Java, in library/java/util/ArrayStreams.java.
fn streams(comptime of: []const u8, comptime spliterator: []const u8, comptime stream: []const u8) []const Method {
    var out: []const Method = &.{};
    for ([_][]const u8{ "spliterator", "stream" }, [_][]const u8{ spliterator, stream }) |name, result| {
        for ([_][]const u8{ "", "II" }, [_][]const Op{ &.{a(0)}, &.{ a(0), i(1), i(2) } }) |range, load| {
            const descriptor = "(" ++ of ++ range ++ ")L" ++ result ++ ";";
            out = out ++ [_]Method{code(name, descriptor, load ++ [_]Op{ .{ .call = .{ .opcode = 0xb8, .class = "java/util/ArrayStreams", .name = name, .descriptor = descriptor } }, areturn })};
        }
    }
    return out;
}

fn primitive(comptime of: u8) []const Method {
    const T = [_]u8{of};
    const A = "[" ++ T;
    const kind = switch (of) {
        'J' => "long",
        'F' => "float",
        'D' => "double",
        else => "int",
    };
    const both = slice(a(0), 1, no_array) ++ slice(a(3), 4, no_other) ++ [_]Op{ a(0), i(1), i(2), a(3), i(4), i(5) };
    // An array of `boolean` keeps the lowest bit (JVMS 6.5, bastore).
    const stored = if (of == 'Z') [_]Op{ iconst_1, iand } else [_]Op{};
    const fill = static("-fill", "(" ++ A ++ "II" ++ T ++ ")V");
    const copy = static("-copy", "(" ++ A ++ "II)" ++ A);
    var out: []const Method = &.{
        function("toString", "(" ++ A ++ ")" ++ S, "zjar_array_text"),
        function("hashCode", "(" ++ A ++ ")I", "zjar_array_hash"),
        function("equals", "(" ++ A ++ A ++ ")Z", "zjar_arrays_equal"),
        code("equals", "(" ++ A ++ "II" ++ A ++ "II)Z", both ++ [_]Op{ static("-compare", "(" ++ A ++ "II" ++ A ++ "II)I"), branch(ifne, 0), iconst_1, ireturn, target(0), iconst_0, ireturn }),
        code("mismatch", "(" ++ A ++ A ++ ")I", &(need(a(0), no_array) ++ need(a(1), no_other) ++ [_]Op{ pop, pop, a(0), iconst_0, a(0), arraylength, a(1), iconst_0, a(1), arraylength, static("-mismatch", "(" ++ A ++ "II" ++ A ++ "II)I"), ireturn })),
        code("mismatch", "(" ++ A ++ "II" ++ A ++ "II)I", both ++ [_]Op{ static("-mismatch", "(" ++ A ++ "II" ++ A ++ "II)I"), ireturn }),
        helper("-mismatch", "(" ++ A ++ "II" ++ A ++ "II)I", .{ .symbol = "zjar_slices_mismatch" }),
        function("compare", "(" ++ A ++ A ++ ")I", "zjar_arrays_compare"),
        code("compare", "(" ++ A ++ "II" ++ A ++ "II)I", both ++ [_]Op{ static("-compare", "(" ++ A ++ "II" ++ A ++ "II)I"), ireturn }),
        helper("-compare", "(" ++ A ++ "II" ++ A ++ "II)I", .{ .symbol = "zjar_slices_compare" }),
        code("fill", "(" ++ A ++ T ++ ")V", &(need(a(0), no_array) ++ [_]Op{ iconst_0, a(0), arraylength, get(of, 1) } ++ stored ++ [_]Op{ fill, @"return" })),
        code("fill", "(" ++ A ++ "II" ++ T ++ ")V", slice(a(0), 1, no_array) ++ [_]Op{ a(0), i(1), i(2), get(of, 3) } ++ stored ++ [_]Op{ fill, @"return" }),
        helper("-fill", "(" ++ A ++ "II" ++ T ++ ")V", .{ .symbol = "zjar_fill_" ++ kind }),
        code("copyOf", "(" ++ A ++ "I)" ++ A, &([_]Op{ i(1), static("-size", "(I)V") } ++ need(a(0), no_original) ++ [_]Op{ iconst_0, i(1), copy, areturn })),
        code("copyOfRange", "(" ++ A ++ "II)" ++ A, &([_]Op{ i(1), i(2), static("-span", "(II)V") } ++ need(a(0), no_original) ++ [_]Op{ i(1), i(2), copy, areturn })),
        helper("-copy", "(" ++ A ++ "II)" ++ A, copy_range),
    };
    if (of == 'B' or of == 'S' or of == 'I' or of == 'J') out = out ++ [_]Method{
        function("compareUnsigned", "(" ++ A ++ A ++ ")I", "zjar_arrays_compare_unsigned"),
        code("compareUnsigned", "(" ++ A ++ "II" ++ A ++ "II)I", both ++ [_]Op{ static("-unsigned", "(" ++ A ++ "II" ++ A ++ "II)I"), ireturn }),
        helper("-unsigned", "(" ++ A ++ "II" ++ A ++ "II)I", .{ .symbol = "zjar_slices_compare_unsigned" }),
    };
    if (of != 'Z') {
        const find = static("-search", "(" ++ A ++ "II" ++ T ++ ")I");
        for ([_][]const u8{ "sort", "parallelSort" }) |name| out = out ++ [_]Method{
            code(name, "(" ++ A ++ ")V", &(need(a(0), no_array) ++ [_]Op{ iconst_0, a(0), arraylength, static("-sort", "(" ++ A ++ "II)V"), @"return" })),
            code(name, "(" ++ A ++ "II)V", slice(a(0), 1, no_array) ++ [_]Op{ a(0), i(1), i(2), static("-sort", "(" ++ A ++ "II)V"), @"return" }),
        };
        out = out ++ [_]Method{
            helper("-sort", "(" ++ A ++ "II)V", .{ .symbol = "zjar_array_sort" }),
            code("binarySearch", "(" ++ A ++ T ++ ")I", &(need(a(0), no_array) ++ [_]Op{ iconst_0, a(0), arraylength, get(of, 1), find, ireturn })),
            code("binarySearch", "(" ++ A ++ "II" ++ T ++ ")I", slice(a(0), 1, no_array) ++ [_]Op{ a(0), i(1), i(2), get(of, 3), find, ireturn }),
            helper("-search", "(" ++ A ++ "II" ++ T ++ ")I", .{ .symbol = "zjar_search_" ++ kind }),
        };
    }
    return out ++ switch (of) {
        'I' => setAll(A, "java/util/function/IntUnaryOperator", "applyAsInt", "(I)I", 0x4f),
        'J' => setAll(A, "java/util/function/IntToLongFunction", "applyAsLong", "(I)J", 0x50),
        'D' => setAll(A, "java/util/function/IntToDoubleFunction", "applyAsDouble", "(I)D", 0x52),
        else => [_]Method{},
    };
}

/// With these arguments, the call also tells whether the start is wrong.
const copy_range: Native = .{ .symbol = library.range_symbol, .fails = .{ .check = "zjar_has_no_start", .throw = "copy_start" } };

fn setAll(comptime A: []const u8, comptime of: []const u8, comptime name: []const u8, comptime descriptor: []const u8, comptime store: u8) [3]Method {
    const start = [_]Op{ a(1), required, pop } ++ need(a(0), "Cannot read the array length because \"array\" is null") ++ [_]Op{ a(1), iconst_0, static("-set", "(" ++ A ++ "L" ++ of ++ ";I)V"), @"return" };
    return .{
        code("setAll", "(" ++ A ++ "L" ++ of ++ ";)V", &start),
        // In one thread, which Java allows.
        code("parallelSetAll", "(" ++ A ++ "L" ++ of ++ ";)V", &start),
        hidden("-set", "(" ++ A ++ "L" ++ of ++ ";I)V", &.{
            target(0),          i(2), a(0),    arraylength, branch(if_icmplt, 1), @"return",
            target(1),          a(0), i(2),    a(1),        i(2),                 .{ .interface = .{ .class = of, .name = name, .descriptor = descriptor } },
            .{ .byte = store }, iinc, slot(2), by_1,        branch(goto, 0),
        }),
    };
}

const required: Op = .{ .call = .{ .opcode = 0xb8, .class = "java/util/Objects", .name = "requireNonNull", .descriptor = "(" ++ O ++ ")" ++ O } };
const same: Op = .{ .call = .{ .opcode = 0xb8, .class = "java/util/Objects", .name = "equals", .descriptor = "(" ++ O ++ O ++ ")Z" } };
const hash_of: Op = .{ .call = .{ .opcode = 0xb8, .class = "java/util/Objects", .name = "hashCode", .descriptor = "(" ++ O ++ ")I" } };
const text_of: Op = .{ .call = .{ .opcode = 0xb8, .class = library.string, .name = "valueOf", .descriptor = "(" ++ O ++ ")" ++ S } };
const append: Op = .{ .call = .{ .opcode = 0xb6, .class = builder, .name = "append", .descriptor = "(" ++ S ++ ")" ++ B } };
const text: Op = .{ .call = .{ .opcode = 0xb6, .class = builder, .name = "toString", .descriptor = "()" ++ S } };
const new_builder = [_]Op{ .{ .class = .{ .opcode = 0xbb, .name = builder } }, dup, .{ .call = .{ .opcode = 0xb7, .class = builder, .name = "<init>", .descriptor = "()V" } } };

const no_class = "Cannot invoke \"Object.getClass()\" because \"original\" is null";

const of_objects = [_]Method{
    code("toString", "(" ++ objects ++ ")" ++ S, &([_]Op{ a(0), branch(ifnonnull, 0), .{ .string = "null" }, areturn, target(0), a(0) } ++ new_builder ++
        [_]Op{ .{ .string = "[" }, append, iconst_0, static("-text", "(" ++ objects ++ B ++ "I)" ++ S), areturn })),
    // The elements from this index on.
    hidden("-text", "(" ++ objects ++ B ++ "I)" ++ S, &.{
        target(0), i(2),   a(0),            arraylength, branch(if_icmplt, 1), a(1),   .{ .string = "]" }, append,    text,            areturn,
        target(1), i(2),   branch(ifeq, 2), a(1),        .{ .string = ", " },  append, pop,                target(2), a(1),            a(0),
        i(2),      aaload, text_of,         append,      pop,                  iinc,   slot(2),            by_1,      branch(goto, 0),
    }),
    code("hashCode", "(" ++ objects ++ ")I", &.{ a(0), .{ .call = .{ .opcode = 0xb8, .class = "java/util/Objects", .name = "hash", .descriptor = "(" ++ objects ++ ")I" } }, ireturn }),
    code("equals", "(" ++ objects ++ objects ++ ")Z", &.{
        a(0),        a(1),                                                         branch(if_acmpne, 0), iconst_1,    ireturn,
        target(0),   a(0),                                                         branch(ifnull, 1),    a(1),        branch(ifnull, 1),
        a(0),        arraylength,                                                  a(1),                 arraylength, branch(if_icmpne, 1),
        a(0),        iconst_0,                                                     a(1),                 iconst_0,    a(0),
        arraylength, static("-equal", "(" ++ objects ++ "I" ++ objects ++ "II)Z"), ireturn,              target(1),   iconst_0,
        ireturn,
    }),
    code("equals", "(" ++ objects ++ "II" ++ objects ++ "II)Z", slice(a(0), 1, no_array) ++ slice(a(3), 4, no_other) ++ [_]Op{
        i(2),                                                         i(1),    isub,      i(5),     i(4),    isub, branch(if_icmpne, 0),
        a(0),                                                         i(1),    a(3),      i(4),     i(2),    i(1), isub,
        static("-equal", "(" ++ objects ++ "I" ++ objects ++ "II)Z"), ireturn, target(0), iconst_0, ireturn,
    }),
    // So many elements from these indices on.
    hidden("-equal", "(" ++ objects ++ "I" ++ objects ++ "II)Z", &.{
        target(0), i(4),            branch(ifne, 1), iconst_1, ireturn, target(1), a(0),    i(1), aaload, a(2),    i(3),   aaload,
        same,      branch(ifeq, 2), iinc,            slot(1),  by_1,    iinc,      slot(3), by_1, iinc,   slot(4), less_1, branch(goto, 0),
        target(2), iconst_0,        ireturn,
    }),
    code("fill", "(" ++ objects ++ O ++ ")V", &(need(a(0), no_array) ++ [_]Op{ iconst_0, a(0), arraylength, a(1), static("-fill", "(" ++ objects ++ "II" ++ O ++ ")V"), @"return" })),
    code("fill", "(" ++ objects ++ "II" ++ O ++ ")V", slice(a(0), 1, no_array) ++ [_]Op{ a(0), i(1), i(2), a(3), static("-fill", "(" ++ objects ++ "II" ++ O ++ ")V"), @"return" }),
    // The list is written in Java, in library/java/util/Arrays.java.
    .{ .flags = acc.public | acc.static | acc.varargs, .name = "asList", .descriptor = "(" ++ objects ++ ")Ljava/util/List;", .body = .{ .code = &.{
        .{ .class = .{ .opcode = 0xbb, .name = class_name ++ "$ArrayList" } }, dup, a(0), .{ .call = .{ .opcode = 0xb7, .class = class_name ++ "$ArrayList", .name = "<init>", .descriptor = "(" ++ objects ++ ")V" } }, areturn,
    } } },
    hidden("-fill", "(" ++ objects ++ "II" ++ O ++ ")V", &.{
        target(0), i(1), i(2), branch(if_icmplt, 1), @"return", target(1), a(0), i(1), a(3), aastore, iinc, slot(1), by_1, branch(goto, 0),
    }),
    code("copyOf", "(" ++ objects ++ "I)" ++ objects, &(need(a(0), no_class) ++ [_]Op{ i(1), static("-size", "(I)V"), iconst_0, i(1), copy_objects, areturn })),
    code("copyOfRange", "(" ++ objects ++ "II)" ++ objects, &(need(a(0), no_class) ++ [_]Op{ i(1), i(2), static("-span", "(II)V"), i(1), i(2), copy_objects, areturn })),
    helper("-copy", "(" ++ objects ++ "II)" ++ objects, copy_range),
} ++ setAll(objects, "java/util/function/IntFunction", "apply", "(I)" ++ O, 0x53);
const copy_objects: Op = static("-copy", "(" ++ objects ++ "II)" ++ objects);

const compare: Op = static("-compare", "(" ++ O ++ O ++ C ++ S ++ ")I");
const sort: Op = static("-sort", "(" ++ objects ++ "II" ++ C ++ "I)V");

/// What Java says about a null that it would compare: these are its variables.
fn nullIn(comptime variable: []const u8) Op {
    return .{ .string = "Cannot invoke \"java.lang.Comparable.compareTo(Object)\" because \"" ++ variable ++ "\" is null" };
}
const in_run = nullIn("a[runHi]");
const in_pivot = nullIn("pivot");
const in_middle = nullIn("midVal");

/// Stable, as Java requires. Up to 31 elements are compared in the order in
/// which Java compares them: a comparator can print, and which exception
/// comes first depends on it. With more, Java merges in another order, and can
/// find out that a comparator contradicts itself.
const sorting = sorts("sort", objects, &.{aconst_null}) ++ sorts("parallelSort", comparables, &new_order) ++ [_]Method{
    code("sort", "(" ++ objects ++ C ++ ")V", &(need(a(0), no_array) ++ [_]Op{ iconst_0, a(0), arraylength, a(1), iconst_0, sort, @"return" })),
    code("sort", "(" ++ objects ++ "II" ++ C ++ ")V", slice(a(0), 1, no_array) ++ [_]Op{ a(0), i(1), i(2), a(3), iconst_0, sort, @"return" }),
    code("parallelSort", "(" ++ objects ++ C ++ ")V", &([_]Op{ a(1), branch(ifnonnull, 0) } ++ new_order ++ [_]Op{ astore(1), target(0) } ++ need(a(0), no_array) ++ [_]Op{ iconst_0, a(0), arraylength, a(1), iconst_0, sort, @"return" })),
    code("parallelSort", "(" ++ objects ++ "II" ++ C ++ ")V", slice(a(0), 1, no_array) ++ [_]Op{ a(3), branch(ifnonnull, 0) } ++ new_order ++ [_]Op{ astore(3), target(0), a(0), i(1), i(2), a(3), iconst_0, sort, @"return" }),
    // With the comparator, or as `Comparable` if it is null.
    shared("-compare", "(" ++ O ++ O ++ C ++ S ++ ")I", &.{
        a(2),                                                                                                        branch(ifnull, 0),                      a(2),      a(0),                       a(1),
        .{ .interface = .{ .class = comparator, .name = "compare", .descriptor = "(" ++ O ++ O ++ ")I" } },          ireturn,                                target(0), a(0),                       as("java/lang/Comparable"),
        a(3),                                                                                                        static("-need", "(" ++ O ++ S ++ ")V"), a(0),      as("java/lang/Comparable"), a(1),
        .{ .interface = .{ .class = "java/lang/Comparable", .name = "compareTo", .descriptor = "(" ++ O ++ ")I" } }, ireturn,
    }),
    // From here to there. The last parameter is the middle.
    hidden("-sort", "(" ++ objects ++ "II" ++ C ++ "I)V", &.{
        i(2),                                                    i(1),                                                         isub,            bipush,    .{ .byte = 32 }, branch(if_icmpge, 0),
        a(0),                                                    i(1),                                                         i(2),            a(3),      iconst_0,        iconst_0,
        static("-short", "(" ++ objects ++ "II" ++ C ++ "II)V"), @"return",                                                    target(0),       i(1),      i(2),            iadd,
        iconst_1,                                                iushr,                                                        istore(4),       a(0),      i(1),            i(4),
        a(3),                                                    iconst_0,                                                     sort,            a(0),      i(4),            i(2),
        a(3),                                                    iconst_0,                                                     sort,            a(0),      i(4),            aaload,
        a(0),                                                    i(4),                                                         iconst_1,        isub,      aaload,          a(3),
        in_run,                                                  compare,                                                      branch(ifge, 1), a(0),      a(0),            i(1),
        i(4),                                                    copy_objects,                                                 a(3),            iconst_0,  i(4),            i(2),
        i(1),                                                    static("-merge", "(" ++ objects ++ objects ++ C ++ "IIII)V"), target(1),       @"return",
    }),
    // The left part, from this index on, and the right part, from here to
    // there, to this index.
    hidden("-merge", "(" ++ objects ++ objects ++ C ++ "IIII)V", &.{
        target(0), i(3),            a(1),            arraylength,          branch(if_icmpne, 1), @"return",
        target(1), i(4),            i(5),            branch(if_icmpeq, 2), a(0),                 i(4),
        aaload,    a(1),            i(3),            aaload,               a(2),                 in_run,
        compare,   branch(ifge, 2), a(0),            i(6),                 a(0),                 i(4),
        aaload,    aastore,         iinc,            slot(4),              by_1,                 iinc,
        slot(6),   by_1,            branch(goto, 0), target(2),            a(0),                 i(6),
        a(1),      i(3),            aaload,          aastore,              iinc,                 slot(3),
        by_1,      iinc,            slot(6),         by_1,                 branch(goto, 0),
    }),
    // Finds how far the elements rise, or fall without equal ones, and puts
    // each of the others where it belongs. The last two parameters are whether
    // they fall and where the others start.
    hidden("-short", "(" ++ objects ++ "II" ++ C ++ "II)V", &.{
        i(2),                 i(1),            isub,                                         iconst_2,        branch(if_icmpge, 0), @"return",
        target(0),            a(0),            i(1),                                         iconst_1,        iadd,                 aaload,
        a(0),                 i(1),            aaload,                                       a(3),            in_run,               compare,
        bipush,               .{ .byte = 31 }, iushr,                                        istore(4),       a(0),                 i(1),
        iconst_2,             iadd,            i(2),                                         a(3),            i(4),                 static("-run", "(" ++ objects ++ "II" ++ C ++ "I)I"),
        istore(5),            i(4),            branch(ifeq, 1),                              a(0),            i(1),                 i(5),
        iconst_1,             isub,            static("-reverse", "(" ++ objects ++ "II)V"), target(1),       i(5),                 i(2),
        branch(if_icmplt, 2), @"return",       target(2),                                    a(0),            i(1),                 i(5),
        i(5),                 a(0),            i(5),                                         aaload,          a(3),                 static("-insert", "(" ++ objects ++ "III" ++ O ++ C ++ ")V"),
        iinc,                 slot(5),         by_1,                                         branch(goto, 1),
    }),
    // Where the run ends that goes on at this index.
    hidden("-run", "(" ++ objects ++ "II" ++ C ++ "I)I", &.{
        target(0), i(1),            i(2),      branch(if_icmpge, 1), a(0),    i(1),            aaload, a(0), i(1),                 iconst_1, isub,
        aaload,    a(3),            in_run,    compare,              bipush,  .{ .byte = 31 }, iushr,  i(4), branch(if_icmpne, 1), iinc,     slot(1),
        by_1,      branch(goto, 0), target(1), i(1),                 ireturn,
    }),
    // From here to there, both included.
    hidden("-reverse", "(" ++ objects ++ "II)V", &.{
        target(0), i(1),    i(2),    branch(if_icmplt, 1), @"return",
        target(1), a(0),    i(1),    a(0),                 i(2),
        aaload,    a(0),    i(2),    a(0),                 i(1),
        aaload,    aastore, aastore, iinc,                 slot(1),
        by_1,      iinc,    slot(2), less_1,               branch(goto, 0),
    }),
    // Puts the element, which is at the third index, somewhere from the first
    // index to the second one.
    hidden("-insert", "(" ++ objects ++ "III" ++ O ++ C ++ ")V", &([_]Op{ target(0), i(1), i(2), branch(if_icmpge, 1), a(4), a(0) } ++ middle ++ [_]Op{
        aaload, a(5), in_pivot, compare, branch(ifge, 2),
    } ++ middle ++ [_]Op{ istore(2), branch(goto, 0), target(2) } ++ middle ++ [_]Op{
        iconst_1,  iadd,     istore(1),                                                   branch(goto, 0),
        target(1), a(0),     i(1),                                                        a(0),
        i(1),      iconst_1, iadd,                                                        i(3),
        i(1),      isub,     static("-move", "(" ++ objects ++ "I" ++ objects ++ "II)V"), a(0),
        i(1),      a(4),     aastore,                                                     @"return",
    })),
    helper("-move", "(" ++ objects ++ "I" ++ objects ++ "II)V", .{ .symbol = library.copy_symbol }),

    code("binarySearch", "(" ++ objects ++ O ++ ")I", &(need(a(0), no_array) ++ [_]Op{ iconst_0, a(0), arraylength, a(1), aconst_null, iconst_0, search, ireturn })),
    code("binarySearch", "(" ++ objects ++ "II" ++ O ++ ")I", slice(a(0), 1, no_array) ++ [_]Op{ a(0), i(1), i(2), a(3), aconst_null, iconst_0, search, ireturn }),
    code("binarySearch", "(" ++ objects ++ O ++ C ++ ")I", &(need(a(0), no_array) ++ [_]Op{ iconst_0, a(0), arraylength, a(1), a(2), iconst_0, search, ireturn })),
    code("binarySearch", "(" ++ objects ++ "II" ++ O ++ C ++ ")I", slice(a(0), 1, no_array) ++ [_]Op{ a(0), i(1), i(2), a(3), a(4), iconst_0, search, ireturn }),
    // The last parameter is the result of a comparison.
    hidden("-search", "(" ++ objects ++ "II" ++ O ++ C ++ "I)I", &([_]Op{ target(0), i(1), i(2), branch(if_icmplt, 1), iconst_m1, i(1), isub, ireturn, target(1), a(0) } ++ middle_below ++ [_]Op{
        aaload, a(3), a(4), in_middle, compare, istore(5), i(5), branch(ifge, 2),
    } ++ middle_below ++ [_]Op{ iconst_1, iadd, istore(1), branch(goto, 0), target(2), i(5), branch(ifeq, 3) } ++ middle_below ++ [_]Op{ istore(2), branch(goto, 0), target(3) } ++ middle_below ++ [_]Op{ireturn})),
};
const search: Op = static("-search", "(" ++ objects ++ "II" ++ O ++ C ++ "I)I");
const new_order = [_]Op{ .{ .class = .{ .opcode = 0xbb, .name = natural } }, dup, .{ .call = .{ .opcode = 0xb7, .class = natural, .name = "<init>", .descriptor = "()V" } } };
const middle = [_]Op{ i(1), i(2), iadd, iconst_1, iushr };
/// Between the first index and the last one, which is below the second.
const middle_below = [_]Op{ i(1), i(2), iadd, iconst_1, isub, iconst_1, iushr };

/// Those that take no comparator.
fn sorts(comptime name: []const u8, comptime A: []const u8, comptime order: []const Op) [2]Method {
    return .{
        code(name, "(" ++ A ++ ")V", &(need(a(0), no_array) ++ [_]Op{ iconst_0, a(0), arraylength } ++ order[0..order.len].* ++ [_]Op{ iconst_0, sort, @"return" })),
        code(name, "(" ++ A ++ "II)V", slice(a(0), 1, no_array) ++ [_]Op{ a(0), i(1), i(2) } ++ order[0..order.len].* ++ [_]Op{ iconst_0, sort, @"return" }),
    };
}

/// For this array in those of that path.
fn newPath(comptime inner: []const Op, comptime rest: Op) [inner.len + 4]Op {
    return [_]Op{ .{ .class = .{ .opcode = 0xbb, .name = path } }, dup } ++ inner[0..inner.len].* ++
        [_]Op{ rest, .{ .call = .{ .opcode = 0xb7, .class = path, .name = "<init>", .descriptor = "(" ++ objects ++ P ++ ")V" } } };
}

const kind_of: Op = static("-kind", "(" ++ O ++ ")I");
const deep_text: Op = static("-deep-text", "(" ++ objects ++ B ++ P ++ "I)V");

const deep = [_]Method{
    code("deepToString", "(" ++ objects ++ ")" ++ S, &([_]Op{ a(0), branch(ifnonnull, 0), .{ .string = "null" }, areturn, target(0) } ++ new_builder ++ [_]Op{ dup, a(0), swap } ++ newPath(&.{a(0)}, aconst_null) ++ [_]Op{ iconst_0, deep_text, text, areturn })),
    // The elements from this index on.
    hidden("-deep-text", "(" ++ objects ++ B ++ P ++ "I)V", &.{
        i(3),               branch(ifne, 0), a(1),                .{ .string = "[" }, append,               pop,
        target(0),          i(3),            a(0),                arraylength,        branch(if_icmplt, 1), a(1),
        .{ .string = "]" }, append,          pop,                 @"return",          target(1),            i(3),
        branch(ifeq, 2),    a(1),            .{ .string = ", " }, append,             pop,                  target(2),
        a(0),               i(3),            aaload,              a(1),               a(2),                 static("-element-text", "(" ++ O ++ B ++ P ++ ")V"),
        iinc,               slot(3),         by_1,                branch(goto, 0),
    }),
    hidden("-element-text", "(" ++ O ++ B ++ P ++ ")V", &([_]Op{
        a(0),            kind_of,                               branch(ifne, 0),
        a(1),            a(0),                                  text_of,
        append,          pop,                                   @"return",
        target(0),       a(0),                                  kind_of,
        iconst_1,        branch(if_icmpne, 1),                  a(1),
        a(0),            static("-text", "(" ++ O ++ ")" ++ S), append,
        pop,             @"return",                             target(1),
        a(2),            a(0),                                  .{ .call = .{ .opcode = 0xb8, .class = path, .name = "-has", .descriptor = "(" ++ P ++ O ++ ")Z" } },
        branch(ifeq, 2), a(1),                                  .{ .string = "[...]" },
        append,          pop,                                   @"return",
        target(2),       a(0),                                  as(objects),
        a(1),
    } ++ newPath(&.{ a(0), as(objects) }, a(2)) ++ [_]Op{ iconst_0, deep_text, @"return" })),
    code("deepHashCode", "(" ++ objects ++ ")I", &.{ a(0), branch(ifnonnull, 0), iconst_0, ireturn, target(0), a(0), iconst_0, iconst_1, static("-deep-hash", "(" ++ objects ++ "II)I"), ireturn }),
    // Of the elements from this index on, with the hash of those before.
    hidden("-deep-hash", "(" ++ objects ++ "II)I", &.{
        target(0),       i(1),                                      a(0),   arraylength,     branch(if_icmplt, 1), i(2),    ireturn,
        target(1),       i(2),                                      bipush, .{ .byte = 31 }, imul,                 a(0),    i(1),
        aaload,          static("-element-hash", "(" ++ O ++ ")I"), iadd,   istore(2),       iinc,                 slot(1), by_1,
        branch(goto, 0),
    }),
    hidden("-element-hash", "(" ++ O ++ ")I", &.{
        a(0),                              kind_of, branch(ifne, 0), a(0),     hash_of,              ireturn,
        target(0),                         a(0),    kind_of,         iconst_1, branch(if_icmpne, 1), a(0),
        static("-hash", "(" ++ O ++ ")I"), ireturn, target(1),       a(0),     as(objects),          static("deepHashCode", "(" ++ objects ++ ")I"),
        ireturn,
    }),
    code("deepEquals", "(" ++ objects ++ objects ++ ")Z", &.{
        a(0),      a(1),        branch(if_acmpne, 0), iconst_1,                                                  ireturn,
        target(0), a(0),        branch(ifnull, 1),    a(1),                                                      branch(ifnull, 1),
        a(0),      arraylength, a(1),                 arraylength,                                               branch(if_icmpne, 1),
        a(0),      a(1),        iconst_0,             static("-deep-equal", "(" ++ objects ++ objects ++ "I)Z"), ireturn,
        target(1), iconst_0,    ireturn,
    }),
    // The elements from this index on.
    hidden("-deep-equal", "(" ++ objects ++ objects ++ "I)Z", &.{
        target(0),                                     i(2),            a(0), arraylength, branch(if_icmplt, 1), iconst_1,        ireturn,
        target(1),                                     a(0),            i(2), aaload,      a(1),                 i(2),            aaload,
        static(equal_elements, "(" ++ O ++ O ++ ")Z"), branch(ifeq, 2), iinc, slot(2),     by_1,                 branch(goto, 0), target(2),
        iconst_0,                                      ireturn,
    }),
    shared(equal_elements, "(" ++ O ++ O ++ ")Z", &.{
        a(0),                                                                                                        a(1),        branch(if_acmpne, 0),                                    iconst_1, ireturn,
        target(0),                                                                                                   a(0),        branch(ifnull, 1),                                       a(0),     kind_of,
        branch(ifeq, 2),                                                                                             a(0),        kind_of,                                                 a(1),     kind_of,
        branch(if_icmpne, 2),                                                                                        a(0),        kind_of,                                                 iconst_1, branch(if_icmpne, 3),
        a(0),                                                                                                        a(1),        static("-equal", "(" ++ O ++ O ++ ")Z"),                 ireturn,  target(1),
        iconst_0,                                                                                                    ireturn,     target(2),                                               a(0),     a(1),
        .{ .call = .{ .opcode = 0xb6, .class = library.object, .name = "equals", .descriptor = "(" ++ O ++ ")Z" } }, ireturn,     target(3),                                               a(0),     as(objects),
        a(1),                                                                                                        as(objects), static("deepEquals", "(" ++ objects ++ objects ++ ")Z"), ireturn,
    }),
};
/// `Objects.deepEquals` calls it for two objects that are not null.
pub const equal_elements = "-element-equal";

fn code(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    const flags: u16 = acc.public | acc.static;
    return .{ .flags = flags, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

fn hidden(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

/// For the other classes here and for `Objects`.
fn shared(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.static, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

fn function(comptime name: []const u8, comptime descriptor: []const u8, comptime symbol: []const u8) Method {
    return .{ .flags = acc.public | acc.static, .name = name, .descriptor = descriptor, .body = .{ .native = .{ .symbol = symbol } } };
}

fn helper(comptime name: []const u8, comptime descriptor: []const u8, comptime native: Native) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .body = .{ .native = native } };
}

fn static(comptime name: []const u8, comptime descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb8, .class = class_name, .name = name, .descriptor = descriptor } };
}

/// Pushes the argument, after the check that Java makes for it by using it.
fn need(comptime load: Op, comptime message: []const u8) [4]Op {
    return .{ load, .{ .string = message }, static("-need", "(" ++ O ++ S ++ ")V"), load };
}

pub fn as(comptime of: []const u8) Op {
    return .{ .class = .{ .opcode = 0xc0, .name = of } };
}

pub fn branch(opcode: u8, to: u8) Op {
    return .{ .branch = .{ .opcode = opcode, .to = to } };
}

pub fn target(number: u8) Op {
    return .{ .target = number };
}

/// Loads the parameter in this slot.
pub fn get(of: u8, number: u8) Op {
    return .{ .local = .{ .opcode = switch (of) {
        'J' => 0x16,
        'F' => 0x17,
        'D' => 0x18,
        'L', '[' => 0x19,
        else => 0x15,
    }, .slot = number } };
}

pub fn a(number: u8) Op {
    return get('L', number);
}

pub fn i(number: u8) Op {
    return get('I', number);
}

pub fn istore(number: u8) Op {
    return .{ .local = .{ .opcode = 0x36, .slot = number } };
}

pub fn astore(number: u8) Op {
    return .{ .local = .{ .opcode = 0x3a, .slot = number } };
}

fn slot(number: u8) Op {
    return .{ .byte = number };
}

pub const aconst_null: Op = .{ .byte = 0x01 };
pub const iconst_m1: Op = .{ .byte = 0x02 };
pub const iconst_0: Op = .{ .byte = 0x03 };
pub const iconst_1: Op = .{ .byte = 0x04 };
const iconst_2: Op = .{ .byte = 0x05 };
pub const bipush: Op = .{ .byte = 0x10 };
pub const aaload: Op = .{ .byte = 0x32 };
pub const aastore: Op = .{ .byte = 0x53 };
pub const pop: Op = .{ .byte = 0x57 };
pub const dup: Op = .{ .byte = 0x59 };
const swap: Op = .{ .byte = 0x5f };
pub const iadd: Op = .{ .byte = 0x60 };
pub const isub: Op = .{ .byte = 0x64 };
const imul: Op = .{ .byte = 0x68 };
const iushr: Op = .{ .byte = 0x7c };
pub const iand: Op = .{ .byte = 0x7e };
/// Then the slot and the number to add.
pub const iinc: Op = .{ .byte = 0x84 };
pub const by_1: Op = .{ .byte = 1 };
const less_1: Op = .{ .byte = 0xff };
pub const ireturn: Op = .{ .byte = 0xac };
pub const areturn: Op = .{ .byte = 0xb0 };
pub const @"return": Op = .{ .byte = 0xb1 };
pub const arraylength: Op = .{ .byte = 0xbe };
pub const ifeq = 0x99;
pub const ifne = 0x9a;
pub const ifge = 0x9c;
const if_icmpeq = 0x9f;
const if_icmpne = 0xa0;
pub const if_icmplt = 0xa1;
pub const if_icmpge = 0xa2;
pub const if_icmpgt = 0xa3;
const if_acmpne = 0xa6;
pub const goto = 0xa7;
pub const ifnull = 0xc6;
pub const ifnonnull = 0xc7;
