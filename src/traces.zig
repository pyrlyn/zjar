//! Stack traces: `java.lang.StackTraceElement` and the methods of `Throwable`
//! that show or change one, as class files that library.zig describes.
//! runtime.c knows which methods were running. docs/support.md says where a
//! trace differs from Java's.

const classfile = @import("classfile.zig");
const library = @import("library.zig");
const streams = @import("streams.zig");
const writers = @import("writers.zig");
const arrays = @import("arrays.zig");
const acc = classfile.acc;
const Entry = library.Entry;
const Method = library.Method;
const Op = library.Op;

const element_name = "java/lang/StackTraceElement";
pub const array_name = "[" ++ E;
const E = "L" ++ element_name ++ ";";
const T = "L" ++ library.throwable ++ ";";
/// A list of exceptions, for those that a trace showed already.
const L = "L" ++ library.suppressed ++ ";";
/// Java's name of what it prints to.
const line_name = library.throwable ++ "$PrintStreamOrWriter";
const P = "L" ++ line_name ++ ";";
const stream_line = library.throwable ++ "$WrappedPrintStream";
const writer_line = library.throwable ++ "$WrappedPrintWriter";
const PS = "Ljava/io/PrintStream;";
const PW = "Ljava/io/PrintWriter;";

/// Null until something asks for them.
pub const elements = library.hidden("-elements", "[" ++ E);

const no_lock = "Cannot enter synchronized block because the return value of \"java.lang.Throwable$PrintStreamOrWriter.lock()\" is null";

/// Of `Throwable`.
pub const methods = [_]Method{
    code("fillInStackTrace", "()" ++ T, &.{ a(0), streams.special(library.throwable, "-fill-in", "()V"), a(0), areturn }),
    // Not static, so that construction.zig knows that it only looks at the object.
    .{ .flags = classfile.acc.private, .name = "-fill-in", .descriptor = "()V", .body = .{ .native = .{ .symbol = "zjar_fill_in" } } },
    code("printStackTrace", "()V", &.{ a(0), library.standard_error, virtual(library.throwable, "printStackTrace", "(" ++ PS ++ ")V"), @"return" }),
    code("printStackTrace", "(" ++ PS ++ ")V", flat(.{ missing(1, no_lock), a(0), new(stream_line, "(" ++ PS ++ ")V", &.{a(1)}), own("-print", "(" ++ T ++ P ++ ")V"), @"return" })),
    code("printStackTrace", "(" ++ PW ++ ")V", flat(.{ missing(1, no_lock), a(0), new(writer_line, "(" ++ PW ++ ")V", &.{a(1)}), own("-print", "(" ++ T ++ P ++ ")V"), @"return" })),
    // The local: the trace.
    helper(&.{"[" ++ E}, "-print", "(" ++ T ++ P ++ ")V", flat(.{
        a(0),      trace_of, astore(2), a(1),        a(0),                                                println,
        a(1),      a(2),     a(2),      arraylength, no_prefix,                                           show,
        a(0),      a(1),     a(2),      no_prefix,   new(library.suppressed, "(" ++ T ++ ")V", &.{a(0)}), rest,
        @"return",
    })),
    // So many elements, each after the prefix. The locals: the next one.
    helper(&.{"I"}, "-show", "(" ++ P ++ "[" ++ E ++ "I" ++ S ++ ")V", &.{
        iconst_0,                      istore(4), target(0), i(4),    i(2), branch(if_icmplt, 1), @"return",
        target(1),                     a(0),      a(3),      a(1),    i(4), arrays.aaload,        text_of,
        text("\x01\tat \x01", S ++ S), println,   iinc,      slot(4), by_1, branch(goto, 0),
    }),
    // What the exception holds. Takes its trace, the prefix of the lines and
    // the list. The locals: the cause.
    helper(&.{T}, "-rest", "(" ++ T ++ P ++ "[" ++ E ++ S ++ L ++ ")V", &.{
        a(0),                         take(library.throwable, library.first), a(1),      a(2),     a(3),              text("\x01\t", S), a(4), own("-each", "(" ++ L ++ P ++ "[" ++ E ++ S ++ L ++ ")V"),
        a(0),                         library.get_cause,                      astore(5), a(5),     branch(ifnull, 0), a(5),              a(1), a(2),
        .{ .string = "Caused by: " }, a(3),                                   a(4),      enclosed, target(0),         @"return",
    }),
    helper(&.{}, "-each", "(" ++ L ++ P ++ "[" ++ E ++ S ++ L ++ ")V", &.{
        target(0),       a(0),                          branch(ifnonnull, 1),                        @"return",
        target(1),       a(0),                          take(library.suppressed, library.exception), a(1),
        a(2),            .{ .string = "Suppressed: " }, a(3),                                        a(4),
        enclosed,        a(0),                          take(library.suppressed, library.next),      astore(0),
        branch(goto, 0),
    }),
    // Takes the trace of the exception that holds this one, what goes before
    // this one, the prefix and the list. The locals: the trace, and how many of
    // its last elements the other trace has too.
    helper(&.{ "[" ++ E, "I" }, "-enclosed", "(" ++ T ++ P ++ "[" ++ E ++ S ++ S ++ L ++ ")V", &.{
        a(0),      trace_of,        astore(6),                                               a(6),            a(2),                              own("-common", "([" ++ E ++ "[" ++ E ++ ")I"), istore(7),
        a(5),      a(0),            own("-seen", "(" ++ L ++ T ++ ")Z"),                     branch(ifeq, 0), a(1),                              a(4),                                          a(3),
        a(0),      text_of,         text("\x01\x01[CIRCULAR REFERENCE: \x01]", S ++ S ++ S), println,         @"return",                         target(0),                                     a(1),
        a(4),      a(3),            a(0),                                                    text_of,         text("\x01\x01\x01", S ++ S ++ S), println,                                       a(1),
        a(6),      a(6),            arraylength,                                             i(7),            isub,                              a(4),                                          show,
        i(7),      branch(ifeq, 1), a(1),                                                    a(4),            i(7),                              text("\x01\t... \x01 more", S ++ "I"),         println,
        target(1), a(0),            a(1),                                                    a(6),            a(4),                              a(5),                                          rest,
        @"return",
    }),
    // The locals: an index into each.
    helper(&.{ "I", "I" }, "-common", "([" ++ E ++ "[" ++ E ++ ")I", &.{
        a(0),          arraylength,                                              iconst_1,        isub,     istore(2),       a(1),      arraylength, iconst_1,      isub,      istore(3),
        target(0),     i(2),                                                     branch(iflt, 1), i(3),     branch(iflt, 1), a(0),      i(2),        arrays.aaload, a(1),      i(3),
        arrays.aaload, virtual(element_name, "equals", "(Ljava/lang/Object;)Z"), branch(ifeq, 1), iinc,     slot(2),         slot(255), iinc,        slot(3),       slot(255), branch(goto, 0),
        target(1),     a(0),                                                     arraylength,     iconst_1, isub,            i(2),      isub,        ireturn,
    }),
    // Whether the exception is in the list, which has it afterwards.
    helper(&.{}, "-seen", "(" ++ L ++ T ++ ")Z", flat(.{
        target(0), a(0),    take(library.suppressed, library.exception), a(1),                 branch(if_acmpne, 1),                   iconst_1,                                            ireturn,
        target(1), a(0),    take(library.suppressed, library.next),      branch(ifnonnull, 2), a(0),                                   new(library.suppressed, "(" ++ T ++ ")V", &.{a(1)}), put(library.suppressed, library.next),
        iconst_0,  ireturn, target(2),                                   a(0),                 take(library.suppressed, library.next), astore(0),                                           branch(goto, 0),
    })),
    helper(&.{}, "-trace", "(" ++ T ++ ")[" ++ E, &.{
        a(0),      take(library.throwable, elements), branch(ifnull, 0),                   a(0),    take(library.throwable, elements), areturn,
        target(0), a(0),                              own("-make", "(" ++ T ++ ")[" ++ E), areturn,
    }),
    // The locals: the elements and the index of the next one.
    helper(&.{ "[" ++ E, "I" }, "-make", "(" ++ T ++ ")[" ++ E, flat(.{
        a(0),            own("-depth", "(" ++ T ++ ")I"),                        of_elements,    astore(1),   iconst_0,             istore(2),
        target(0),       i(2),                                                   a(1),           arraylength, branch(if_icmplt, 1), a(0),
        a(1),            put(library.throwable, elements),                       a(1),           areturn,     target(1),            a(1),
        i(2),            new(element_name, "(" ++ T ++ "I)V", &.{ a(0), i(2) }), arrays.aastore, iinc,        slot(2),              by_1,
        branch(goto, 0),
    })),
    native("-depth", "(" ++ T ++ ")I", "zjar_trace_depth"),
    code("getStackTrace", "()[" ++ E, &.{ a(0), trace_of, clone, as_elements, areturn }),
    // The locals: a copy and the index of the next element.
    with(&.{ "[" ++ E, "I" }, code("setStackTrace", "([" ++ E ++ ")V", flat(.{
        missing(1, "Cannot invoke \"[Ljava.lang.StackTraceElement;.clone()\" because \"stackTrace\" is null"),
        a(1),
        clone,
        as_elements,
        astore(2),
        iconst_0,
        istore(3),
        target(0),
        i(3),
        a(2),
        arraylength,
        branch(if_icmpge, 2),
        a(2),
        i(3),
        arrays.aaload,
        branch(ifnonnull, 1),
        new(no_object, "(" ++ S ++ ")V", &.{ i(3), text("stackTrace[\x01]", "I") }),
        athrow,
        target(1),
        iinc,
        slot(3),
        by_1,
        branch(goto, 0),
        target(2),
        a(0),
        take(library.throwable, library.untraced),
        branch(ifne, 3),
        a(0),
        a(2),
        put(library.throwable, elements),
        target(3),
        @"return",
    }))),
};
/// What `javac` writes `+` as takes no object.
const text_of = static(library.string, "valueOf", "(Ljava/lang/Object;)" ++ S);
const no_prefix: Op = .{ .string = "" };
const println = virtual(line_name, "println", "(Ljava/lang/Object;)V");
const show = own("-show", "(" ++ P ++ "[" ++ E ++ "I" ++ S ++ ")V");
const rest = own("-rest", "(" ++ T ++ P ++ "[" ++ E ++ S ++ L ++ ")V");
const enclosed = own("-enclosed", "(" ++ T ++ P ++ "[" ++ E ++ S ++ S ++ L ++ ")V");
const trace_of = own("-trace", "(" ++ T ++ ")[" ++ E);
const of_elements: Op = .{ .class = .{ .opcode = 0xbd, .name = element_name } };
const clone = virtual("[" ++ E, "clone", "()Ljava/lang/Object;");
const as_elements: Op = .{ .class = .{ .opcode = 0xc0, .name = "[" ++ E } };
const no_object = "java/lang/NullPointerException";

fn own(comptime name: []const u8, comptime descriptor: []const u8) Op {
    return static(library.throwable, name, descriptor);
}

fn text(comptime recipe: []const u8, comptime takes: []const u8) Op {
    return .{ .text = .{ .recipe = recipe, .takes = "(" ++ takes } };
}

fn helper(comptime locals: []const []const u8, comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .locals = locals, .body = .{ .code = ops } };
}

const line_entry: Entry = .{ .name = line_name, .flags = acc.super | acc.abstract, .methods = &.{
    streams.constructor("()V", 0, &.{}),
    .{ .flags = acc.abstract, .name = "println", .descriptor = "(Ljava/lang/Object;)V", .body = .abstract },
} };

/// One of its two classes.
fn wrapped(comptime name: []const u8, comptime of: []const u8) Entry {
    const to = library.hidden("-to", of);
    return .{ .name = name, .super = line_name, .flags = acc.super, .fields = &.{to}, .methods = &.{
        streams.constructorOf(line_name, "()V", "(" ++ of ++ ")V", 0, &.{}, &.{ a(0), a(1), put(name, to) }),
        .{ .flags = 0, .name = "println", .descriptor = "(Ljava/lang/Object;)V", .body = .{ .code = &.{ a(0), take(name, to), a(1), virtual(of[1 .. of.len - 1], "println", "(Ljava/lang/Object;)V"), @"return" } } },
    } };
}

// Named as in a stream of objects.
const loader = library.hidden("classLoaderName", S);
const module = library.hidden("moduleName", S);
const version = library.hidden("moduleVersion", S);
const class = library.hidden("declaringClass", S);
const method = library.hidden("methodName", S);
const file = library.hidden("fileName", S);
const line = library.hidden("lineNumber", "I");
/// What `toString` leaves out: 1 for the name of a class loader that is Java's,
/// 2 for the version of a module that is.
const format = library.hidden("format", "B");

const element: Entry = .{
    .name = element_name,
    .flags = acc.public | acc.super | acc.final,
    .interfaces = &.{library.serializable},
    .fields = &.{ loader, module, version, class, method, file, line, format },
    .methods = &.{
        // For the exception with this index into its trace.
        streams.constructorOf(library.object, "()V", "(" ++ T ++ "I)V", 0, &.{}, flat(.{
            set(loader, &.{ a(1), i(2), iconst_5, name_of }),
            set(module, &.{ a(1), i(2), iconst_3, name_of }),
            set(version, &.{ a(1), i(2), iconst_4, name_of }),
            set(class, &.{ a(1), i(2), iconst_0, name_of }),
            set(method, &.{ a(1), i(2), iconst_1, name_of }),
            set(file, &.{ a(1), i(2), iconst_2, name_of }),
            set(line, &.{ a(1), i(2), static(element_name, "-line", "(" ++ T ++ "I)I") }),
            set(format, &.{ a(1), i(2), static(element_name, "-format", "(" ++ T ++ "I)I") }),
        })),
        native("-name", "(" ++ T ++ "II)" ++ S, "zjar_trace_name"),
        native("-line", "(" ++ T ++ "I)I", "zjar_trace_line"),
        native("-format", "(" ++ T ++ "I)I", "zjar_trace_format"),
        code("<init>", four, &.{ a(0), aconst_null, aconst_null, aconst_null, a(1), a(2), a(3), i(4), special(element_name, "<init>", all), @"return" }),
        streams.constructor(all, acc.public, flat(.{
            set(loader, &.{a(1)}),
            set(module, &.{a(2)}),
            set(version, &.{a(3)}),
            set(class, &.{ a(4), .{ .string = "Declaring class is null" }, there, as_string }),
            set(method, &.{ a(5), .{ .string = "Method name is null" }, there, as_string }),
            set(file, &.{a(6)}),
            set(line, &.{i(7)}),
        })),
        getter("getClassLoaderName", loader),
        getter("getModuleName", module),
        getter("getModuleVersion", version),
        getter("getClassName", class),
        getter("getMethodName", method),
        getter("getFileName", file),
        code("getLineNumber", "()I", &.{ a(0), take(element_name, line), ireturn }),
        code("isNativeMethod", "()Z", &.{ a(0), take(element_name, line), bipush, native_line, branch(if_icmpne, 0), iconst_1, ireturn, target(0), iconst_0, ireturn }),
        // The local: what goes before the method.
        with(&.{S}, code("toString", "()" ++ S, &.{
            .{ .string = "" },                             astore(1),
            a(0),                                          take(element_name, format),
            iconst_1,                                      iand,
            branch(ifne, 0),                               a(0),
            take(element_name, loader),                    has,
            branch(ifeq, 0),                               a(0),
            take(element_name, loader),                    text("\x01/", S),
            astore(1),                                     target(0),
            a(0),                                          take(element_name, module),
            has,                                           branch(ifeq, 1),
            a(1),                                          a(0),
            take(element_name, module),                    text("\x01\x01", S ++ S),
            astore(1),                                     a(0),
            take(element_name, format),                    iconst_2,
            iand,                                          branch(ifne, 1),
            a(0),                                          take(element_name, version),
            has,                                           branch(ifeq, 1),
            a(1),                                          a(0),
            take(element_name, version),                   text("\x01@\x01", S ++ S),
            astore(1),                                     target(1),
            a(1),                                          virtual(library.string, "isEmpty", "()Z"),
            branch(ifne, 2),                               a(1),
            text("\x01/", S),                              astore(1),
            target(2),                                     a(1),
            a(0),                                          take(element_name, class),
            a(0),                                          take(element_name, method),
            a(0),                                          static(element_name, "-place", "(" ++ E ++ ")" ++ S),
            text("\x01\x01.\x01(\x01)", S ++ S ++ S ++ S), areturn,
        })),
        helper(&.{}, "-has", "(" ++ S ++ ")Z", &.{ a(0), branch(ifnull, 0), a(0), virtual(library.string, "isEmpty", "()Z"), branch(ifne, 0), iconst_1, ireturn, target(0), iconst_0, ireturn }),
        helper(&.{}, "-place", "(" ++ E ++ ")" ++ S, &.{
            a(0),                     virtual(element_name, "isNativeMethod", "()Z"), branch(ifeq, 0),          .{ .string = "Native Method" }, areturn,
            target(0),                a(0),                                           take(element_name, file), branch(ifnonnull, 1),           .{ .string = "Unknown Source" },
            areturn,                  target(1),                                      a(0),                     take(element_name, line),       branch(ifge, 2),
            a(0),                     take(element_name, file),                       areturn,                  target(2),                      a(0),
            take(element_name, file), a(0),                                           take(element_name, line), text("\x01:\x01", S ++ "I"),    areturn,
        }),
        // The local: the other one.
        with(&.{E}, code("equals", "(Ljava/lang/Object;)Z", flat(.{
            aconst_null, astore(2),                                                        a(1),                 @as(Op, .{ .class = .{ .opcode = 0xc1, .name = element_name } }), branch(ifeq, 0),
            a(1),        @as(Op, .{ .class = .{ .opcode = 0xc0, .name = element_name } }), astore(2),            a(0),                                                             take(element_name, line),
            a(2),        take(element_name, line),                                         branch(if_icmpne, 0), same(class),                                                      same(method),
            same(file),  same(loader),                                                     same(module),         same(version),                                                    iconst_1,
            ireturn,     target(0),                                                        iconst_0,             ireturn,
        }))),
        code("hashCode", "()I", flat(.{ iconst_0, more(class), more(method), more(loader), more(module), more(version), more(file), bipush, slot(31), imul, a(0), take(element_name, line), iadd, ireturn })),
    },
};
const four = "(" ++ S ++ S ++ S ++ "I)V";
const all = "(" ++ S ++ S ++ S ++ S ++ S ++ S ++ "I)V";
const name_of = static(element_name, "-name", "(" ++ T ++ "II)" ++ S);
const has = static(element_name, "-has", "(" ++ S ++ ")Z");
/// Java's number for a method without lines because it is native.
const native_line = slot(256 - 2);
const as_string: Op = .{ .class = .{ .opcode = 0xc0, .name = library.string } };
const imul: Op = .{ .byte = 0x68 };
const iconst_2: Op = .{ .byte = 0x05 };
const iconst_3: Op = .{ .byte = 0x06 };
const iconst_4: Op = .{ .byte = 0x07 };
const iconst_5: Op = .{ .byte = 0x08 };
const iand: Op = .{ .byte = 0x7e };
const if_acmpne = 0xa6;

fn set(comptime field: classfile.Field, comptime value: []const Op) []const Op {
    return flat(.{ a(0), value, put(element_name, field) });
}

fn getter(comptime name: []const u8, comptime field: classfile.Field) Method {
    return code(name, "()" ++ S, &.{ a(0), take(element_name, field), areturn });
}

/// Goes on if the field of the other one in local 2 is the same, else to
/// target 0.
fn same(comptime field: classfile.Field) []const Op {
    return &.{ a(0), take(element_name, field), a(2), take(element_name, field), static("java/util/Objects", "equals", "(Ljava/lang/Object;Ljava/lang/Object;)Z"), branch(ifeq, 0) };
}

fn more(comptime field: classfile.Field) []const Op {
    return &.{ bipush, slot(31), imul, a(0), take(element_name, field), static("java/util/Objects", "hashCode", "(Ljava/lang/Object;)I"), iadd };
}

pub const entries = [_]Entry{ element, line_entry, wrapped(stream_line, PS), wrapped(writer_line, PW) };

const S = streams.S;
const missing = writers.missing;
const flat = streams.flat;
const new = streams.new;
const code = streams.code;
const native = streams.native;
const with = streams.with;
const take = streams.take;
const put = streams.put;
const virtual = streams.virtual;
const special = streams.special;
const static = streams.static;
const slot = streams.slot;
const there = streams.there;
const a = streams.a;
const i = streams.i;
const istore = streams.istore;
const astore = streams.astore;
const branch = streams.branch;
const target = streams.target;
const aconst_null = streams.aconst_null;
const iconst_0 = streams.iconst_0;
const iconst_1 = streams.iconst_1;
const bipush = streams.bipush;
const iadd = streams.iadd;
const isub = streams.isub;
const iinc = streams.iinc;
const by_1 = streams.by_1;
const ireturn = streams.ireturn;
const areturn = streams.areturn;
const arraylength = streams.arraylength;
const athrow = streams.athrow;
const ifeq = streams.ifeq;
const ifne = streams.ifne;
const iflt = streams.iflt;
const ifge = streams.ifge;
const ifnull = streams.ifnull;
const ifnonnull = streams.ifnonnull;
const if_icmpne = streams.if_icmpne;
const if_icmplt = streams.if_icmplt;
const if_icmpge = streams.if_icmpge;
const goto = streams.goto;
const @"return" = streams.@"return";
