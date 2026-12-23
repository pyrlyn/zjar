//! The interfaces for lambdas in `java.base`: those of `java/util/function`,
//! `Runnable`, `Callable` and `Comparator`, and the comparators of the library.
//! library.zig has the other classes.

const std = @import("std");
const classfile = @import("classfile.zig");
const library = @import("library.zig");
const acc = classfile.acc;
const Entry = library.Entry;
const Method = library.Method;
const Op = library.Op;

const O = "Ljava/lang/Object;";
const package = "java/util/function/";

/// An interface with one abstract method. `O` stands for `Object` in the
/// descriptor.
const Shape = struct { []const u8, []const u8, []const u8 };

const consumers = [_]Shape{
    .{ "Consumer", "accept", "(O)V" },       .{ "BiConsumer", "accept", "(OO)V" },  .{ "IntConsumer", "accept", "(I)V" },
    .{ "DoubleConsumer", "accept", "(D)V" }, .{ "LongConsumer", "accept", "(J)V" },
};
const predicates = [_]Shape{
    .{ "Predicate", "test", "(O)Z" },       .{ "BiPredicate", "test", "(OO)Z" },  .{ "IntPredicate", "test", "(I)Z" },
    .{ "DoublePredicate", "test", "(D)Z" }, .{ "LongPredicate", "test", "(J)Z" },
};
/// These take what they give.
const operators = [_]Shape{
    .{ "Function", "apply", "(O)O" },                    .{ "IntUnaryOperator", "applyAsInt", "(I)I" },
    .{ "DoubleUnaryOperator", "applyAsDouble", "(D)D" }, .{ "LongUnaryOperator", "applyAsLong", "(J)J" },
};
/// Those without other methods.
const others = [_]Shape{
    .{ "BooleanSupplier", "getAsBoolean", "()Z" },        .{ "DoubleBinaryOperator", "applyAsDouble", "(DD)D" },
    .{ "DoubleFunction", "apply", "(D)O" },               .{ "DoubleSupplier", "getAsDouble", "()D" },
    .{ "DoubleToIntFunction", "applyAsInt", "(D)I" },     .{ "DoubleToLongFunction", "applyAsLong", "(D)J" },
    .{ "IntBinaryOperator", "applyAsInt", "(II)I" },      .{ "IntFunction", "apply", "(I)O" },
    .{ "IntSupplier", "getAsInt", "()I" },                .{ "IntToDoubleFunction", "applyAsDouble", "(I)D" },
    .{ "IntToLongFunction", "applyAsLong", "(I)J" },      .{ "LongBinaryOperator", "applyAsLong", "(JJ)J" },
    .{ "LongFunction", "apply", "(J)O" },                 .{ "LongSupplier", "getAsLong", "()J" },
    .{ "LongToDoubleFunction", "applyAsDouble", "(J)D" }, .{ "LongToIntFunction", "applyAsInt", "(J)I" },
    .{ "ObjDoubleConsumer", "accept", "(OD)V" },          .{ "ObjIntConsumer", "accept", "(OI)V" },
    .{ "ObjLongConsumer", "accept", "(OJ)V" },            .{ "Supplier", "get", "()O" },
    .{ "ToDoubleBiFunction", "applyAsDouble", "(OO)D" },  .{ "ToDoubleFunction", "applyAsDouble", "(O)D" },
    .{ "ToIntBiFunction", "applyAsInt", "(OO)I" },        .{ "ToIntFunction", "applyAsInt", "(O)I" },
    .{ "ToLongBiFunction", "applyAsLong", "(OO)J" },      .{ "ToLongFunction", "applyAsLong", "(O)J" },
};

pub const entries = entries: {
    @setEvalBranchQuota(100_000);
    var all: []const Entry = &.{
        interfaceOf("java/lang/Runnable", &.{abstract("run", "()V")}, &.{}),
        interfaceOf("java/util/concurrent/Callable", &.{abstract("call", "()O")}, &.{}),
        interfaceOf(package ++ "BiFunction", &([_]Method{abstract("apply", "(OO)O")} ++ then(package ++ "BiFunction", "apply", "(OO)O", package ++ "Function", "apply", "(O)O")), &.{}),
        interfaceOf(package ++ "UnaryOperator", &identity(package ++ "UnaryOperator", "apply", "(O)O"), &.{package ++ "Function"}),
        interfaceOf(package ++ "BinaryOperator", &(choice("minBy", ifle) ++ choice("maxBy", ifge)), &.{package ++ "BiFunction"}),
        interfaceOf(comparator, &comparator_methods, &.{}),
        natural,
        reverse,
        reversed_other,
        nulls,
        case_order,
        case_order_constant,
        .{ .name = "java/util/Collections", .methods = &collections_methods },
    };
    for (consumers) |it| {
        const name = package ++ it[0];
        all = all ++ [_]Entry{interfaceOf(name, &([_]Method{abstract(it[1], it[2])} ++ both(name, it[1], it[2])), &.{})};
    }
    for (predicates) |it| {
        const name = package ++ it[0];
        const own = [_]Method{abstract(it[1], it[2])} ++ join(name, it[2], "and", ifeq, iconst_0) ++ join(name, it[2], "or", ifne, iconst_1) ++ negate(name, it[2]);
        all = all ++ [_]Entry{interfaceOf(name, &(own ++ if (std.mem.eql(u8, it[0], "Predicate")) predicate_methods else [_]Method{}), &.{})};
    }
    for (operators) |it| {
        const name = package ++ it[0];
        all = all ++ [_]Entry{interfaceOf(name, &([_]Method{abstract(it[1], it[2])} ++ identity(name, it[1], it[2]) ++ then(name, it[1], it[2], name, it[1], it[2]) ++ compose(name, it[1], it[2])), &.{})};
    }
    for (others) |it| all = all ++ [_]Entry{interfaceOf(package ++ it[0], &.{abstract(it[1], it[2])}, &.{})};
    break :entries all[0..all.len].*;
};

fn interfaceOf(comptime name: []const u8, comptime methods: []const Method, comptime interfaces: []const []const u8) Entry {
    return .{ .name = name, .methods = methods, .interfaces = interfaces, .flags = acc.public | acc.interface | acc.abstract };
}

/// Writes `Object` for each `O`.
fn full(comptime short: []const u8) []const u8 {
    comptime {
        var out: []const u8 = "";
        for (short) |c| out = out ++ if (c == 'O') O else &[_]u8{c};
        return out;
    }
}

fn abstract(comptime name: []const u8, comptime short: []const u8) Method {
    return .{ .name = name, .descriptor = full(short), .body = .abstract };
}

/// A static method that a lambda calls, or that another method shares.
fn hidden(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

/// Loads the arguments of a method with this short descriptor, the first one
/// from this slot.
fn args(comptime short: []const u8, comptime first: u8) []const Op {
    comptime {
        var ops: []const Op = &.{};
        var slot = first;
        for (short[1..std.mem.indexOfScalar(u8, short, ')').?]) |c| {
            ops = ops ++ [_]Op{.{ .byte = @as(u8, switch (c) {
                'I' => 0x1a,
                'J' => 0x1e,
                'D' => 0x26,
                else => 0x2a,
            }) + slot }};
            slot += if (c == 'J' or c == 'D') 2 else 1;
        }
        return ops;
    }
}

fn returnOf(comptime short: []const u8) Op {
    return .{ .byte = switch (short[short.len - 1]) {
        'V' => 0xb1,
        'O' => 0xb0,
        'J' => 0xad,
        'D' => 0xaf,
        else => 0xac,
    } };
}

fn on(comptime class: []const u8, comptime name: []const u8, comptime short: []const u8) Op {
    return .{ .interface = .{ .class = class, .name = name, .descriptor = full(short) } };
}

fn taking(comptime taken: []const u8, comptime short: []const u8) []const u8 {
    return "(" ++ taken ++ full(short)[1..];
}

fn descriptorOf(comptime class: []const u8) []const u8 {
    return "L" ++ class ++ ";";
}

/// A lambda of an interface whose method `name` has this short descriptor.
fn lambda(comptime of: []const u8, comptime name: []const u8, comptime short: []const u8, comptime taken: []const u8, comptime method: []const u8) Op {
    return .{ .lambda = .{ .of = of, .name = name, .descriptor = full(short), .takes = taken, .method = method, .serializable = std.mem.eql(u8, of, comparator) } };
}

/// Throws an exception without a message if the argument is null.
fn required(comptime load: Op) [3]Op {
    return .{ load, .{ .call = .{ .opcode = 0xb8, .class = "java/util/Objects", .name = "requireNonNull", .descriptor = "(" ++ O ++ ")" ++ O } }, pop };
}

/// A default method that takes a function and returns a lambda with this one
/// and that one.
fn combined(comptime class: []const u8, comptime method: []const u8, comptime short: []const u8, comptime name: []const u8, comptime other: []const u8, comptime ops: []const Op) [2]Method {
    const own = descriptorOf(class);
    const taken = own ++ descriptorOf(other);
    return .{
        .{ .name = name, .descriptor = "(" ++ descriptorOf(other) ++ ")" ++ own, .body = .{ .code = &(required(aload_1) ++ [_]Op{ aload_0, aload_1, lambda(class, method, short, taken, "-" ++ name), areturn }) } },
        hidden("-" ++ name, taking(taken, short), ops),
    };
}

fn both(comptime class: []const u8, comptime method: []const u8, comptime short: []const u8) [2]Method {
    const run = args(short, 2) ++ [_]Op{on(class, method, short)};
    return combined(class, method, short, "andThen", class, [_]Op{aload_0} ++ run ++ [_]Op{aload_1} ++ run ++ [_]Op{@"return"});
}

/// The result of this one goes into the other one, whose result is `O` or of
/// the same type.
fn then(comptime class: []const u8, comptime method: []const u8, comptime short: []const u8, comptime other: []const u8, comptime other_method: []const u8, comptime other_short: []const u8) [2]Method {
    return combined(class, method, short, "andThen", other, [_]Op{ aload_1, aload_0 } ++ args(short, 2) ++ [_]Op{ on(class, method, short), on(other, other_method, other_short), returnOf(short) });
}

fn compose(comptime class: []const u8, comptime method: []const u8, comptime short: []const u8) [2]Method {
    const call = on(class, method, short);
    return combined(class, method, short, "compose", class, [_]Op{ aload_0, aload_1 } ++ args(short, 2) ++ [_]Op{ call, call, returnOf(short) });
}

/// `and` and `or`: the first result decides with this branch.
fn join(comptime class: []const u8, comptime short: []const u8, comptime name: []const u8, comptime decides: u8, comptime result: Op) [2]Method {
    const call = on(class, "test", short);
    return combined(class, "test", short, name, class, [_]Op{aload_0} ++ args(short, 2) ++ [_]Op{ call, branch(decides, 0), aload_1 } ++ args(short, 2) ++ [_]Op{ call, ireturn, target(0), result, ireturn });
}

fn negate(comptime class: []const u8, comptime short: []const u8) [2]Method {
    const own = descriptorOf(class);
    return .{
        .{ .name = "negate", .descriptor = "()" ++ own, .body = .{ .code = &.{ aload_0, lambda(class, "test", short, own, "-negate"), areturn } } },
        hidden("-negate", taking(own, short), [_]Op{aload_0} ++ args(short, 1) ++ [_]Op{ on(class, "test", short), iconst_1, .{ .byte = 0x82 }, ireturn }), // ixor
    };
}

fn identity(comptime class: []const u8, comptime method: []const u8, comptime short: []const u8) [2]Method {
    return .{
        static("identity", "()" ++ descriptorOf(class), &.{ lambda(class, method, short, "", "-same"), areturn }),
        hidden("-same", full(short), args(short, 0) ++ [_]Op{returnOf(short)}),
    };
}

fn static(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.public | acc.static, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

/// `minBy` or `maxBy`: the first one, if this branch says so for it.
fn choice(comptime name: []const u8, comptime decides: u8) [2]Method {
    const class = package ++ "BinaryOperator";
    return .{
        static(name, "(" ++ descriptorOf(comparator) ++ ")" ++ descriptorOf(class), &(required(aload_0) ++ [_]Op{ aload_0, lambda(class, "apply", "(OO)O", descriptorOf(comparator), "-" ++ name), areturn })),
        hidden("-" ++ name, taking(descriptorOf(comparator), "(OO)O"), &.{ aload_0, aload_1, aload_2, compare, branch(decides, 0), aload_2, areturn, target(0), aload_1, areturn }),
    };
}

const predicate = package ++ "Predicate";
const predicate_methods = [_]Method{
    static("isEqual", "(" ++ O ++ ")" ++ descriptorOf(predicate), &.{
        aload_0,   branch(ifnull, 0),                              aload_0, lambda(predicate, "test", "(O)Z", O, "-equal"), areturn,
        target(0), lambda(predicate, "test", "(O)Z", "", "-null"), areturn,
    }),
    hidden("-equal", full("(OO)Z"), &.{ aload_0, aload_1, .{ .call = .{ .opcode = 0xb6, .class = library.object, .name = "equals", .descriptor = full("(O)Z") } }, ireturn }),
    hidden("-null", full("(O)Z"), &.{ aload_0, branch(ifnull, 0), iconst_0, ireturn, target(0), iconst_1, ireturn }),
    static("not", "(" ++ descriptorOf(predicate) ++ ")" ++ descriptorOf(predicate), &(required(aload_0) ++ [_]Op{ aload_0, .{ .interface = .{ .class = predicate, .name = "negate", .descriptor = "()" ++ descriptorOf(predicate) } }, areturn })),
};

const comparator = "java/util/Comparator";
const C = descriptorOf(comparator);
const F = descriptorOf(package ++ "Function");
const compare = on(comparator, "compare", "(OO)I");
const apply = on(package ++ "Function", "apply", "(O)O");
const compare_to: Op = .{ .interface = .{ .class = "java/lang/Comparable", .name = "compareTo", .descriptor = full("(O)I") } };
const as_comparable: Op = .{ .class = .{ .opcode = 0xc0, .name = "java/lang/Comparable" } };

fn comparing(comptime name: []const u8, comptime descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb8, .class = comparator, .name = name, .descriptor = descriptor, .in_interface = true } };
}
const then_comparing: Op = .{ .interface = .{ .class = comparator, .name = "thenComparing", .descriptor = "(" ++ C ++ ")" ++ C } };

const comparator_methods = [_]Method{
    abstract("compare", "(OO)I"),
    abstract("equals", "(O)Z"),
    .{ .name = "reversed", .descriptor = "()" ++ C, .body = .{ .code = &.{ aload_0, .{ .call = .{ .opcode = 0xb8, .class = "java/util/Collections", .name = "reverseOrder", .descriptor = "(" ++ C ++ ")" ++ C } }, areturn } } },
    .{ .name = "thenComparing", .descriptor = "(" ++ C ++ ")" ++ C, .body = .{ .code = &(required(aload_1) ++ [_]Op{ aload_0, aload_1, lambda(comparator, "compare", "(OO)I", C ++ C, "-then"), areturn }) } },
    hidden("-then", taking(C ++ C, "(OO)I"), &.{ aload_0, aload_2, aload_3, compare, aload_1, aload_2, aload_3, .{ .call = .{ .opcode = 0xb8, .name = "-or", .descriptor = taking("I" ++ C, "(OO)I") } }, ireturn }),
    // The result, or what the comparator says if it is 0.
    hidden("-or", taking("I" ++ C, "(OO)I"), &.{ iload_0, branch(ifne, 0), aload_1, aload_2, aload_3, compare, ireturn, target(0), iload_0, ireturn }),
    .{ .name = "thenComparing", .descriptor = "(" ++ F ++ C ++ ")" ++ C, .body = .{ .code = &.{ aload_0, aload_1, aload_2, comparing("comparing", "(" ++ F ++ C ++ ")" ++ C), then_comparing, areturn } } },
    .{ .name = "thenComparing", .descriptor = "(" ++ F ++ ")" ++ C, .body = .{ .code = &.{ aload_0, aload_1, comparing("comparing", "(" ++ F ++ ")" ++ C), then_comparing, areturn } } },
    static("reverseOrder", "()" ++ C, &.{ .{ .call = .{ .opcode = 0xb8, .class = "java/util/Collections", .name = "reverseOrder", .descriptor = "()" ++ C } }, areturn }),
    static("naturalOrder", "()" ++ C, &.{ only(natural.name), areturn }),
    static("nullsFirst", "(" ++ C ++ ")" ++ C, &(newNulls(&.{ iconst_1, aload_0 }) ++ [_]Op{areturn})),
    static("nullsLast", "(" ++ C ++ ")" ++ C, &(newNulls(&.{ iconst_0, aload_0 }) ++ [_]Op{areturn})),
    static("comparing", "(" ++ F ++ C ++ ")" ++ C, &(required(aload_0) ++ required(aload_1) ++ [_]Op{ aload_0, aload_1, lambda(comparator, "compare", "(OO)I", F ++ C, "-by"), areturn })),
    hidden("-by", taking(F ++ C, "(OO)I"), &.{ aload_1, aload_0, aload_2, apply, aload_0, aload_3, apply, compare, ireturn }),
    static("comparing", "(" ++ F ++ ")" ++ C, &(required(aload_0) ++ [_]Op{ aload_0, lambda(comparator, "compare", "(OO)I", F, "-by"), areturn })),
    hidden("-by", taking(F, "(OO)I"), &.{ aload_0, aload_1, apply, as_comparable, aload_0, aload_2, apply, compare_to, ireturn }),
} ++ comparingBy("Int", "java/lang/Integer", 'I') ++ comparingBy("Long", "java/lang/Long", 'J') ++ comparingBy("Double", "java/lang/Double", 'D');

fn comparingBy(comptime name: []const u8, comptime box: []const u8, comptime of: u8) [3]Method {
    const class = package ++ "To" ++ name ++ "Function";
    const key = on(class, "applyAs" ++ name, "(O)" ++ [_]u8{of});
    const descriptor = "(" ++ descriptorOf(class) ++ ")" ++ C;
    return .{
        static("comparing" ++ name, descriptor, &(required(aload_0) ++ [_]Op{ aload_0, lambda(comparator, "compare", "(OO)I", descriptorOf(class), "-by" ++ name), areturn })),
        hidden("-by" ++ name, taking(descriptorOf(class), "(OO)I"), &.{ aload_0, aload_1, key, aload_0, aload_2, key, .{ .call = .{ .opcode = 0xb8, .class = box, .name = "compare", .descriptor = "(" ++ [_]u8{ of, of } ++ ")I" } }, ireturn }),
        .{ .name = "thenComparing" ++ name, .descriptor = descriptor, .body = .{ .code = &.{ aload_0, aload_1, comparing("comparing" ++ name, descriptor), then_comparing, areturn } } },
    };
}

/// The only object of the class.
fn only(comptime class: []const u8) Op {
    return .{ .field = .{ .opcode = 0xb2, .class = class, .name = instance.name, .descriptor = C } };
}
const instance: classfile.Field = .{ .access_flags = acc.static | acc.final, .name = "INSTANCE", .descriptor = C, .attributes = &.{} };

fn makeOnly(comptime class: []const u8) Method {
    return .{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = &.{
        .{ .class = .{ .opcode = 0xbb, .name = class } },                                        dup,
        .{ .call = .{ .opcode = 0xb7, .class = class, .name = "<init>", .descriptor = "()V" } }, .{ .field = .{ .opcode = 0xb3, .name = instance.name, .descriptor = C } },
        @"return",
    } } };
}
const plain: Method = .{ .flags = acc.private, .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{ aload_0, make_object, @"return" } } };
const make_object: Op = .{ .call = .{ .opcode = 0xb7, .class = library.object, .name = "<init>", .descriptor = "()V" } };

/// Java's message for the first operand of `compareTo`.
fn needed(comptime load: Op, comptime name: []const u8) [3]Op {
    return neededText(load, "Cannot invoke \"java.lang.Comparable.compareTo(Object)\" because \"" ++ name ++ "\"");
}
fn neededText(comptime load: Op, comptime text: []const u8) [3]Op {
    return .{ load, .{ .string = text ++ " is null" }, .{ .call = .{ .opcode = 0xb8, .class = "java/util/Objects", .name = "requireNonNull", .descriptor = "(" ++ O ++ "Ljava/lang/String;)" ++ O } } };
}

/// `String` inherits its constant from this interface, which Java does not
/// have. So only a program that reads the constant makes it.
pub const case_order_constant: Entry = .{
    .name = library.string ++ "$-order",
    .fields = &.{.{ .access_flags = acc.public | acc.static | acc.final, .name = "CASE_INSENSITIVE_ORDER", .descriptor = C, .attributes = &.{} }},
    .methods = &.{.{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = &.{
        only(case_order.name), .{ .field = .{ .opcode = 0xb3, .name = "CASE_INSENSITIVE_ORDER", .descriptor = C } }, @"return",
    } } }},
    .flags = acc.interface | acc.abstract,
};
const case_order = ordering(library.string ++ "$CaseInsensitiveComparator", &.{
    plain,
    makeOnly(library.string ++ "$CaseInsensitiveComparator"),
    .{ .name = "compare", .descriptor = full("(OO)I"), .body = .{ .code = &([_]Op{ aload_1, as_string, pop, aload_2, as_string, pop } ++
        neededText(aload_1, "Cannot read field \"value\" because \"s1\"") ++ [_]Op{
        as_string, aload_2, as_string, .{ .call = .{ .opcode = 0xb6, .class = library.string, .name = "compareToIgnoreCase", .descriptor = "(Ljava/lang/String;)I" } }, ireturn,
    }) } },
}, &.{instance});
const as_string: Op = .{ .class = .{ .opcode = 0xc0, .name = library.string } };

/// A comparator that is no lambda.
fn ordering(comptime name: []const u8, comptime methods: []const Method, comptime fields: []const classfile.Field) Entry {
    return .{ .name = name, .fields = fields, .methods = methods, .interfaces = &.{ comparator, library.serializable }, .flags = acc.super };
}

/// Java has an enum for it.
const natural: Entry = .{ .name = natural_name, .super = library.enumeration, .fields = &.{instance}, .interfaces = &.{comparator}, .flags = acc.super | acc.final | acc.@"enum", .methods = &.{
    .{ .flags = acc.private, .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{ aload_0, .{ .string = instance.name }, iconst_0, .{ .call = .{ .opcode = 0xb7, .class = library.enumeration, .name = "<init>", .descriptor = "(Ljava/lang/String;I)V" } }, @"return" } } },
    static("values", "()[" ++ descriptorOf(natural_name), &.{ iconst_1, .{ .class = .{ .opcode = 0xbd, .name = natural_name } }, dup, iconst_0, only(natural_name), .{ .class = .{ .opcode = 0xc0, .name = natural_name } }, .{ .byte = 0x53 }, areturn }),
    makeOnly(natural_name),
    .{ .name = "compare", .descriptor = full("(OO)I"), .body = .{ .code = &([_]Op{ aload_1, as_comparable, pop, aload_2, as_comparable, pop } ++ needed(aload_1, "c1") ++ [_]Op{ as_comparable, aload_2, compare_to, ireturn }) } },
    .{ .name = "reversed", .descriptor = "()" ++ C, .body = .{ .code = &.{ only("java/util/Collections$ReverseComparator"), areturn } } },
} };
const natural_name = "java/util/Comparators$NaturalOrderComparator";

const reverse = ordering("java/util/Collections$ReverseComparator", &.{
    plain,
    makeOnly("java/util/Collections$ReverseComparator"),
    .{ .name = "compare", .descriptor = full("(OO)I"), .body = .{ .code = &([_]Op{ aload_1, as_comparable, pop, aload_2, as_comparable, pop } ++ needed(aload_2, "c2") ++ [_]Op{ as_comparable, aload_1, compare_to, ireturn }) } },
    .{ .name = "reversed", .descriptor = "()" ++ C, .body = .{ .code = &.{ only(natural.name), areturn } } },
}, &.{instance});

const reversed_field: classfile.Field = .{ .access_flags = acc.final, .name = "cmp", .descriptor = C, .attributes = &.{} };
const reversed_name = "java/util/Collections$ReverseComparator2";
const get_other: Op = .{ .field = .{ .opcode = 0xb4, .class = reversed_name, .name = "cmp", .descriptor = C } };
const is_reversed: Op = .{ .class = .{ .opcode = 0xc1, .name = reversed_name } };
const as_reversed: Op = .{ .class = .{ .opcode = 0xc0, .name = reversed_name } };
const reversed_other = ordering(reversed_name, &.{
    .{ .flags = 0, .name = "<init>", .descriptor = "(" ++ C ++ ")V", .body = .{ .code = &.{ aload_0, make_object, aload_0, aload_1, .{ .field = .{ .opcode = 0xb5, .name = "cmp", .descriptor = C } }, @"return" } } },
    .{ .name = "compare", .descriptor = full("(OO)I"), .body = .{ .code = &.{ aload_0, get_other, aload_2, aload_1, compare, ireturn } } },
    .{ .name = "equals", .descriptor = full("(O)Z"), .body = .{ .code = &.{
        aload_1,   aload_0,   branch(if_acmpne, 0), iconst_1,        ireturn,
        target(0), aload_1,   is_reversed,          branch(ifeq, 1), aload_0,
        get_other, aload_1,   as_reversed,          get_other,       on(comparator, "equals", "(O)Z"),
        ireturn,   target(1), iconst_0,             ireturn,
    } } },
    .{
        .name = "hashCode",
        .descriptor = "()I",
        .body = .{
            .code = &.{
                aload_0, get_other, .{ .call = .{ .opcode = 0xb6, .class = library.object, .name = "hashCode", .descriptor = "()I" } },
                .{ .byte = 0x03 }, .{ .byte = 0x02 }, .{ .byte = 0x10 }, .{ .byte = 31 }, .{ .byte = 0x78 }, .{ .byte = 0x60 }, // 0 + (-1 << 31)
                .{ .byte = 0x82 }, ireturn, // ixor
            },
        },
    },
    .{ .name = "reversed", .descriptor = "()" ++ C, .body = .{ .code = &.{ aload_0, get_other, areturn } } },
}, &.{reversed_field});

const collections_methods = [_]Method{
    static("reverseOrder", "()" ++ C, &.{ only(reverse.name), areturn }),
    static("reverseOrder", "(" ++ C ++ ")" ++ C, &([_]Op{
        aload_0,            branch(ifnonnull, 0), only(reverse.name), areturn,
        target(0),          aload_0,              only(reverse.name), branch(if_acmpne, 1),
        only(natural.name), areturn,              target(1),          aload_0,
        only(natural.name), branch(if_acmpne, 2), only(reverse.name), areturn,
        target(2),          aload_0,              is_reversed,        branch(ifeq, 3),
        aload_0,            as_reversed,          get_other,          areturn,
        target(3),
    } ++ [_]Op{ .{ .class = .{ .opcode = 0xbb, .name = reversed_name } }, dup, aload_0, .{ .call = .{ .opcode = 0xb7, .class = reversed_name, .name = "<init>", .descriptor = "(" ++ C ++ ")V" } }, areturn })),
};

const nulls_name = "java/util/Comparators$NullComparator";
const nulls_first: Op = .{ .field = .{ .opcode = 0xb4, .class = nulls_name, .name = "nullFirst", .descriptor = "Z" } };
const real: Op = .{ .field = .{ .opcode = 0xb4, .class = nulls_name, .name = "real", .descriptor = C } };

fn newNulls(comptime values: []const Op) [values.len + 3]Op {
    return [_]Op{ .{ .class = .{ .opcode = 0xbb, .name = nulls_name } }, dup } ++ values[0..values.len].* ++ [_]Op{.{ .call = .{ .opcode = 0xb7, .class = nulls_name, .name = "<init>", .descriptor = "(Z" ++ C ++ ")V" } }};
}

const nulls = ordering(nulls_name, &.{
    .{ .flags = 0, .name = "<init>", .descriptor = "(Z" ++ C ++ ")V", .body = .{ .code = &.{
        aload_0, make_object, aload_0,                                                            iload_1,   .{ .field = .{ .opcode = 0xb5, .name = "nullFirst", .descriptor = "Z" } },
        aload_0, aload_2,     .{ .field = .{ .opcode = 0xb5, .name = "real", .descriptor = C } }, @"return",
    } } },
    .{ .name = "compare", .descriptor = full("(OO)I"), .body = .{ .code = &.{
        aload_1,   branch(ifnonnull, 0), aload_2,              branch(ifnonnull, 1), iconst_0,    ireturn,
        target(1), aload_0,              nulls_first,          branch(ifne, 2),      iconst_1,    ireturn,
        target(0), aload_2,              branch(ifnonnull, 3), aload_0,              nulls_first, branch(ifeq, 2),
        iconst_1,  ireturn,              target(2),            .{ .byte = 0x02 },    ireturn,     target(3),
        aload_0,   real,                 branch(ifnonnull, 4), iconst_0,             ireturn,     target(4),
        aload_0,   real,                 aload_1,              aload_2,              compare,     ireturn,
    } } },
    .{ .name = "thenComparing", .descriptor = "(" ++ C ++ ")" ++ C, .body = .{ .code = &(required(aload_1) ++ [_]Op{ aload_0, real, branch(ifnonnull, 0) } ++ newNulls(&.{ aload_0, nulls_first, aload_1 }) ++ [_]Op{ areturn, target(0) } ++
        newNulls(&.{ aload_0, nulls_first, aload_0, real, aload_1, then_comparing }) ++ [_]Op{areturn}) } },
    .{ .name = "reversed", .descriptor = "()" ++ C, .body = .{ .code = &([_]Op{ aload_0, real, branch(ifnonnull, 0) } ++ newNulls(&.{ aload_0, nulls_first, iconst_1, .{ .byte = 0x82 }, aconst_null }) ++ [_]Op{ areturn, target(0) } ++
        newNulls(&.{ aload_0, nulls_first, iconst_1, .{ .byte = 0x82 }, aload_0, real, .{ .interface = .{ .class = comparator, .name = "reversed", .descriptor = "()" ++ C } } }) ++ [_]Op{areturn}) } },
}, &.{ .{ .access_flags = acc.private | acc.final, .name = "nullFirst", .descriptor = "Z", .attributes = &.{} }, .{ .access_flags = acc.private | acc.final, .name = "real", .descriptor = C, .attributes = &.{} } });

fn branch(opcode: u8, to: u8) Op {
    return .{ .branch = .{ .opcode = opcode, .to = to } };
}

fn target(number: u8) Op {
    return .{ .target = number };
}

const ifeq = 0x99;
const ifne = 0x9a;
const ifge = 0x9c;
const ifle = 0x9e;
const if_acmpne = 0xa6;
const ifnull = 0xc6;
const ifnonnull = 0xc7;
const aconst_null: Op = .{ .byte = 0x01 };
const iconst_0: Op = .{ .byte = 0x03 };
const iconst_1: Op = .{ .byte = 0x04 };
const iload_0: Op = .{ .byte = 0x1a };
const iload_1: Op = .{ .byte = 0x1b };
const aload_0: Op = .{ .byte = 0x2a };
const aload_1: Op = .{ .byte = 0x2b };
const aload_2: Op = .{ .byte = 0x2c };
const aload_3: Op = .{ .byte = 0x2d };
const pop: Op = .{ .byte = 0x57 };
const dup: Op = .{ .byte = 0x59 };
const ireturn: Op = .{ .byte = 0xac };
const areturn: Op = .{ .byte = 0xb0 };
const @"return": Op = .{ .byte = 0xb1 };
