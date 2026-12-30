//! `java/util/Formatter`, the exceptions for a wrong format, and the methods
//! that use it, as class files that library.zig describes. runtime.c reads the
//! format and makes the text of numbers.
//!
//! What a `Formatter` calls on the arguments and on what it writes to is what
//! Temurin 17 does. docs/support.md says where it differs.

const std = @import("std");
const acc = classfile.acc;
const classfile = @import("classfile.zig");
const library = @import("library.zig");
const streams = @import("streams.zig");
const arrays = @import("arrays.zig");
const writers = @import("writers.zig");
const Entry = library.Entry;
const Method = library.Method;
const Op = library.Op;

const formatter = "java/util/Formatter";
const formattable = "java/util/Formattable";
const wrong_format = "java/util/IllegalFormatException";
const F = "L" ++ formatter ++ ";";
const A = "Ljava/lang/Appendable;";
const L = "Ljava/util/Locale;";
const X = "Ljava/io/IOException;";
const Class = "Ljava/lang/Class;";
const Object = "Ljava/lang/Object;";
const Objects = "[Ljava/lang/Object;";
const O = streams.O;
const S = streams.S;
const C = streams.C;
const CS = streams.CS;

/// What runtime.c calls `enum part` and `enum wrong`.
const conversion = 0;
const argument = 1;
const width = 2;
const precision = 3;
const flags = 4;
const part_size = 6;
const left = 1;
const alternate = 2;
const upper = 256;
const date = 512;

const entry: Entry = .{
    .name = formatter,
    .flags = acc.public | acc.super | acc.final,
    .fields = &.{ to, in_locale, problem },
    .interfaces = &.{ "java/io/Closeable", "java/io/Flushable" },
    .methods = &([_]Method{
        code("<init>", "()V", flat(.{ a(0), new(builder, "()V", &.{}), default, first, @"return" })),
        code("<init>", "(" ++ A ++ ")V", &.{ a(0), a(1), default, first, @"return" }),
        code("<init>", "(" ++ L ++ ")V", flat(.{ a(0), new(builder, "()V", &.{}), a(1), first, @"return" })),
        code("<init>", "(" ++ A ++ L ++ ")V", flat(.{ a(0), object_init, set(in_locale, a(2)), a(1), branch(ifnonnull, 0), set(to, new(builder, "()V", &.{})), @"return", target(0), set(to, a(1)), @"return" })),
        code("<init>", "(Ljava/io/PrintStream;)V", &.{ a(0), a(1), static("java/util/Objects", "requireNonNull", "(" ++ Object ++ ")" ++ Object), as("java/lang/Appendable"), default, first, @"return" }),
        code("<init>", "(" ++ O ++ ")V", &.{ a(0), a(1), utf_8, default, special(formatter, "<init>", "(" ++ O ++ C ++ L ++ ")V"), @"return" }),
        code("<init>", "(" ++ O ++ S ++ ")V", &.{ a(0), a(1), a(2), default, special(formatter, "<init>", "(" ++ O ++ S ++ L ++ ")V"), @"return" }),
        code("<init>", "(" ++ O ++ S ++ L ++ ")V", flat(.{
            a(0), new("java/io/BufferedWriter", "(Ljava/io/Writer;)V", new("java/io/OutputStreamWriter", "(" ++ O ++ S ++ ")V", &.{ a(1), a(2) })), a(3), first, @"return",
        })),
        code("<init>", "(" ++ O ++ C ++ L ++ ")V", flat(.{
            a(0), new("java/io/BufferedWriter", "(Ljava/io/Writer;)V", new("java/io/OutputStreamWriter", "(" ++ O ++ C ++ ")V", &.{ a(1), a(2) })), a(3), first, @"return",
        })),
    } ++ filesOf(S) ++ filesOf("Ljava/io/File;") ++ [_]Method{
        // What it writes to. It has none after `close`.
        code("out", "()" ++ A, flat(.{ load(to), branch(ifnonnull, 0), throwNew("java/util/FormatterClosedException"), target(0), load(to), areturn })),
        code("locale", "()" ++ L, flat(.{ a(0), out, pop, load(in_locale), areturn })),
        code("ioException", "()" ++ X, flat(.{ load(problem), areturn })),
        code("toString", "()" ++ S, &.{ a(0), out, virtual(library.object, "toString", "()" ++ S), areturn }),
        with(&.{X}, code("flush", "()V", flat(.{
            aconst_null,                           astore(1),
            a(0),                                  out,
            is("java/io/Flushable"),               branch(ifeq, 1),
            target(0),                             load(to),
            as("java/io/Flushable"),               interface("java/io/Flushable", "flush", "()V"),
            target(1),                             @"return",
            handlerOf(0, 1, streams.io_exception), astore(1),
            set(problem, a(1)),                    @"return",
        }))),
        with(&.{X}, code("close", "()V", flat(.{
            aconst_null,          astore(1),               load(to),                                       branch(ifnull, 2),
            target(0),            load(to),                is("java/io/Closeable"),                        branch(ifeq, 1),
            load(to),             as("java/io/Closeable"), interface("java/io/Closeable", "close", "()V"), target(1),
            set(to, aconst_null), target(2),               @"return",                                      handlerOf(0, 1, streams.io_exception),
            astore(1),            set(problem, a(1)),      branch(goto, 1),                                handlerOf(0, 1, "java/lang/Throwable"),
            a(0),                 aconst_null,             put(formatter, to),                             athrow,
        }))),
        code("format", "(" ++ S ++ Objects ++ ")" ++ F, flat(.{ a(0), load(in_locale), a(1), a(2), virtual(formatter, "format", with_locale), areturn })),
        // The locals: the parts of the format, where the next one starts, and an
        // exception. One that a stream throws ends only that part.
        with(&.{ "[I", "I", X }, code("format", with_locale, flat(.{
            aconst_null,                           astore(4),                                                             iconst_0,                                                             istore(5),
            aconst_null,                           astore(6),                                                             a(0),                                                                 out,
            pop,                                   missing(2, "Cannot invoke \"String.length()\" because \"s\" is null"), a(2),                                                                 iconst_0,
            newarray,                              slot(10),                                                              parse,                                                                astore(4),
            target(0),                             i(5),                                                                  a(4),                                                                 arraylength,
            branch(if_icmplt, 1),                  a(0),                                                                  areturn,                                                              target(1),
            of(4, 5, conversion),                  branch(ifne, 2),                                                       load(to),                                                             a(2),
            of(4, 5, argument),                    of(4, 5, width),                                                       interface("java/lang/Appendable", "append", "(" ++ CS ++ "II)" ++ A), pop,
            branch(goto, 3),                       target(2),                                                             a(0),                                                                 a(1),
            a(4),                                  i(5),                                                                  a(3),                                                                 a(4),
            i(5),                                  static(formatter, "-argument", "(" ++ Objects ++ "[II)" ++ Object),    special(formatter, "-part", "(" ++ L ++ "[II" ++ Object ++ ")V"),     target(3),
            iinc,                                  slot(5),                                                               slot(part_size),                                                      branch(goto, 0),
            handlerOf(1, 3, streams.io_exception), astore(6),                                                             set(problem, a(6)),                                                   branch(goto, 3),
        }))),
        // The argument of a part, or null if it has none.
        hidden("-argument", "(" ++ Objects ++ "[II)" ++ Object, flat(.{
            of(1, 2, conversion), branch(iflt, 3),      of(1, 2, argument), bipush,
            slot(0xFE),           branch(if_icmpeq, 1), of(1, 2, argument), branch(iflt, 0),
            a(0),                 branch(ifnull, 1),    of(1, 2, argument), a(0),
            arraylength,          branch(if_icmplt, 2), target(0),          new("java/util/MissingFormatArgumentException", "(" ++ S ++ ")V", &.{ a(1), i(2), text }),
            athrow,               target(1),            aconst_null,        areturn,
            target(2),            a(0),                 of(1, 2, argument), aaload,
            areturn,              target(3),            a(1),               i(2),
            aconst_null,          wrong,                athrow,
        })),
        // Writes a part with a conversion. The locals: the text, and what is wrong
        // with the argument.
        with(&.{ S, "[I" }, private("-part", "(" ++ L ++ "[II" ++ Object ++ ")V", flat(.{
            aconst_null,                                                        astore(5),                                                  aconst_null,                                                astore(6),
            of(2, 3, conversion),                                               bipush,                                                     slot('n'),                                                  branch(if_icmpne, 0),
            load(to),                                                           @as(Op, .{ .string = "\n" }),                               append,                                                     @"return",
            target(0),
            // `%t`
                                                                     of(2, 3, flags),                                            sipush,                                                     slot(date >> 8),
            slot(0),                                                            iand,                                                       branch(ifeq, 7),                                            a(4),
            branch(ifnull, 6),                                                  a(4),                                                       is("java/lang/Long"),                                       branch(ifne, 8),
            a(4),                                                               is("java/util/Date"),                                       branch(ifne, 8),                                            a(4),
            is("java/util/Calendar"),                                           branch(ifne, 8),                                            a(4),                                                       is("java/time/temporal/TemporalAccessor"),
            branch(ifeq, 9),                                                    target(8),                                                  a(0),                                                       a(2),
            i(3),                                                               of(2, 3, conversion),                                       a(4),                                                       a(1),
            static(formatter, "-date", of_date),                                put_text,                                                   @"return",                                                  target(6),
            a(0),                                                               a(2),                                                       i(3),                                                       @as(Op, .{ .string = "null" }),
            put_text,                                                           @"return",                                                  target(7),                                                  of(2, 3, conversion),
            bipush,                                                             slot('s'),                                                  branch(if_icmpne, 1),                                       a(0),
            a(1),                                                               a(2),                                                       i(3),                                                       a(4),
            special(formatter, "-object", "(" ++ L ++ "[II" ++ Object ++ ")V"), @"return",                                                  target(1),                                                  a(2),
            i(3),                                                               a(4),                                                       static(formatter, "-simple", "([II" ++ Object ++ ")" ++ S), astore(5),
            a(5),                                                               branch(ifnonnull, 3),                                       target(9),                                                  a(2),
            i(3),                                                               a(4),                                                       iconst_0,                                                   newarray,
            slot(10),                                                           static(formatter, "-check", "([II" ++ Object ++ "[I)[I"),   astore(6),                                                  a(6),
            branch(ifnull, 2),                                                  a(6),                                                       iconst_0,                                                   a(4),
            wrong,                                                              athrow,                                                     target(2),
            // The text of a big number is what its own `toString` makes, so a
            // program without one does not need its class.
                                                             a(4),
            static(formatter, "-is-big", "(" ++ Object ++ ")Z"),                branch(ifeq, 4),                                            a(2),                                                       i(3),
            a(4),                                                               virtual(library.object, "toString", "()" ++ S),             static(formatter, "-big", "([II" ++ S ++ ")" ++ S),         astore(5),
            branch(goto, 5),                                                    target(4),                                                  a(2),                                                       i(3),
            a(4),                                                               static(formatter, "-number", "([II" ++ Object ++ ")" ++ S), astore(5),                                                  target(5),
            of(2, 3, conversion),                                               a(5),                                                       a(1),                                                       static("sun/util/resources/Numbers", "text", "(I" ++ S ++ L ++ ")" ++ S),
            astore(5),                                                          of(2, 3, conversion),                                       bipush,                                                     slot('c'),
            branch(if_icmpeq, 3),                                               a(0),                                                       a(2),                                                       i(3),
            new(builder, "(" ++ S ++ ")V", &.{a(5)}),                           justify,                                                    @"return",                                                  target(3),
            a(0),                                                               a(2),                                                       i(3),                                                       a(5),
            put_text,                                                           @"return",
        }))),
        // The text for `%%`, `%b` and `%h`, and for null, or null for others.
        hidden("-simple", "([II" ++ Object ++ ")" ++ S, flat(.{
            of(0, 1, conversion),                                   bipush,                         slot('%'),            branch(if_icmpne, 0),
            @as(Op, .{ .string = "%" }),                            areturn,                        target(0),            of(0, 1, conversion),
            bipush,                                                 slot('b'),                      branch(if_icmpeq, 1), a(2),
            branch(ifnull, 3),                                      of(0, 1, conversion),           bipush,               slot('h'),
            branch(if_icmpeq, 4),                                   aconst_null,                    areturn,              target(1),
            a(2),                                                   is("java/lang/Boolean"),        branch(ifeq, 2),      a(2),
            virtual(library.object, "toString", "()" ++ S),         areturn,                        target(2),            a(2),
            branch(ifnull, 5),                                      @as(Op, .{ .string = "true" }), areturn,              target(5),
            @as(Op, .{ .string = "false" }),                        areturn,                        target(3),            @as(Op, .{ .string = "null" }),
            areturn,                                                target(4),                      a(2),                 virtual(library.object, "hashCode", "()I"),
            static("java/lang/Integer", "toHexString", "(I)" ++ S), areturn,
        })),
        hidden("-date", of_date, &.{ i(0), a(1), a(2), static("sun/util/calendar/Times", "text", of_date), areturn }),
        with(&.{F}, private("-object", "(" ++ L ++ "[II" ++ Object ++ ")V", flat(.{
            aconst_null,                                             astore(5),                           a(4),                                                             is(formattable),
            branch(ifeq, 1),                                         a(0),                                astore(5),                                                        load(in_locale),
            a(1),                                                    branch(if_acmpeq, 0),                new(formatter, "(" ++ A ++ L ++ ")V", flat(.{ load(to), a(1) })), astore(5),
            target(0),                                               a(4),                                as(formattable),                                                  a(5),
            // `LEFT_JUSTIFY`, `ALTERNATE` and `UPPERCASE`, which is 2.
            of(2, 3, flags),                                         static(formatter, "-flags", "(I)I"), of(2, 3, width),                                                  of(2, 3, precision),
            interface(formattable, "formatTo", "(" ++ F ++ "III)V"), @"return",                           target(1),                                                        of(2, 3, flags),
            iconst_2,                                                iand,                                branch(ifeq, 2),                                                  new("java/util/FormatFlagsConversionMismatchException", "(" ++ S ++ "C)V", &.{ .{ .string = "#" }, bipush, slot('s') }),
            athrow,                                                  target(2),                           a(4),                                                             branch(ifnonnull, 3),
            a(0),                                                    a(2),                                i(3),                                                             @as(Op, .{ .string = "null" }),
            put_text,                                                @"return",                           target(3),                                                        a(0),
            a(2),                                                    i(3),                                a(4),                                                             virtual(library.object, "toString", "()" ++ S),
            put_text,                                                @"return",
        }))),
        hidden("-flags", "(I)I", &.{ i(0), iconst_1, iand, i(0), iconst_2, iand, iconst_1, ishl, ior, i(0), sipush, slot(1), slot(0), iand, bipush, slot(7), ishr, ior, ireturn }),
        // Writes a text with the precision and in the case of the part.
        private("-text", "([II" ++ S ++ ")V", flat(.{
            of(1, 2, precision), branch(iflt, 0),                                   missing(3, "Cannot invoke \"String.length()\" because \"s\" is null"), of(1, 2, precision),
            a(3),                virtual(library.string, "length", "()I"),          branch(if_icmpge, 0),                                                  a(3),
            iconst_0,            of(1, 2, precision),                               virtual(library.string, "substring", "(II)" ++ S),                     astore(3),
            target(0),           of(1, 2, flags),                                   sipush,                                                                slot(upper >> 8),
            slot(0),             iand,                                              branch(ifeq, 1),                                                       missing(3, "Cannot invoke \"String.toUpperCase(java.util.Locale)\" because \"s\" is null"),
            a(3),                virtual(library.string, "toUpperCase", "()" ++ S), astore(3),                                                             target(1),
            a(0),                a(1),                                              i(2),                                                                  a(3),
            justify,             @"return",
        })),
        with(&.{"I"}, private("-justify", "([II" ++ CS ++ ")V", flat(.{
            iconst_0,                                                istore(4),                                                                              of(1, 2, width), branch(ifge, 0),
            load(to),                                                a(3),                                                                                   append,          @"return",
            target(0),                                               missing(3, "Cannot invoke \"java.lang.CharSequence.length()\" because \"cs\" is null"), of(1, 2, width), a(3),
            interface("java/lang/CharSequence", "length", "()I"),    isub,                                                                                   istore(4),       of(1, 2, flags),
            iconst_1,                                                iand,                                                                                   branch(ifeq, 1), load(to),
            a(3),                                                    append,                                                                                 target(1),       i(4),
            branch(ifle, 2),                                         load(to),                                                                               bipush,          slot(' '),
            interface("java/lang/Appendable", "append", "(C)" ++ A), pop,                                                                                    iinc,            slot(4),
            slot(0xFF),                                              branch(goto, 1),                                                                        target(2),       of(1, 2, flags),
            iconst_1,                                                iand,                                                                                   branch(ifne, 3), load(to),
            a(3),                                                    append,                                                                                 target(3),       @"return",
        }))),
        // The exception for what runtime.c says is wrong.
        with(&.{ "I", "I" }, hidden("-wrong", "([II" ++ Object ++ ")Ljava/lang/RuntimeException;", flat(.{
            of(0, 1, conversion),                                           ineg,                                                                       istore(3),                                                                                                                                           of(0, 1, argument),
            istore(4),                                                      i(3),                                                                       bipush,                                                                                                                                              slot(4),
            branch(if_icmpne, 0),                                           new("java/util/IllegalFormatPrecisionException", "(I)V", &.{i(4)}),         areturn,                                                                                                                                             target(0),
            i(3),                                                           bipush,                                                                     slot(5),                                                                                                                                             branch(if_icmpne, 1),
            new("java/util/IllegalFormatWidthException", "(I)V", &.{i(4)}), areturn,                                                                    target(1),                                                                                                                                           i(3),
            bipush,                                                         slot(8),                                                                    branch(if_icmpne, 2),                                                                                                                                new(illegal_index, "(I)V", &.{i(4)}),
            areturn,                                                        target(2),                                                                  i(3),                                                                                                                                                bipush,
            slot(10),                                                       branch(if_icmpne, 3),                                                       new("java/util/IllegalFormatConversionException", "(C" ++ Class ++ ")V", &.{ i(4), i2c, a(2), virtual(library.object, "getClass", "()" ++ Class) }), areturn,
            target(3),                                                      i(3),                                                                       bipush,                                                                                                                                              slot(11),
            branch(if_icmpne, 4),                                           new("java/util/IllegalFormatCodePointException", "(I)V", &.{i(4)}),         areturn,                                                                                                                                             target(4),
            i(3),                                                           i(4),                                                                       a(0),                                                                                                                                                i(1),
            text,                                                           static(formatter, "-wrong", "(II" ++ S ++ ")Ljava/lang/RuntimeException;"), areturn,
        }))),
        hidden("-wrong", "(II" ++ S ++ ")Ljava/lang/RuntimeException;", flat(.{
            i(0),                                                                                              bipush,                                                                   slot(1),                                                                    branch(if_icmpne, 0),
            new("java/util/UnknownFormatConversionException", "(" ++ S ++ ")V", &.{a(2)}),                     areturn,                                                                  target(0),                                                                  i(0),
            bipush,                                                                                            slot(2),                                                                  branch(if_icmpne, 1),                                                       new("java/util/IllegalFormatFlagsException", "(" ++ S ++ ")V", &.{a(2)}),
            areturn,                                                                                           target(1),                                                                i(0),                                                                       bipush,
            slot(3),                                                                                           branch(if_icmpne, 2),                                                     new("java/util/DuplicateFormatFlagsException", "(" ++ S ++ ")V", &.{a(2)}), areturn,
            target(2),                                                                                         i(0),                                                                     bipush,                                                                     slot(6),
            branch(if_icmpne, 3),                                                                              new("java/util/MissingFormatWidthException", "(" ++ S ++ ")V", &.{a(2)}), areturn,                                                                    target(3),
            new("java/util/FormatFlagsConversionMismatchException", "(" ++ S ++ "C)V", &.{ a(2), i(1), i2c }), areturn,
        })),
        native("-parse", "(" ++ S ++ "[I)[I", "zjar_parse_format"),
        native("-text", "([II)" ++ S, "zjar_part_text"),
        native("-check", "([II" ++ Object ++ "[I)[I", "zjar_check_argument"),
        native("-number", "([II" ++ Object ++ ")" ++ S, "zjar_format_number"),
        native("-is-big", "(" ++ Object ++ ")Z", "zjar_is_big"),
        native("-big", "([II" ++ S ++ ")" ++ S, "zjar_format_big"),
    }),
};
const to = library.hidden("-to", A);
const in_locale = library.hidden("-locale", L);
const problem = library.hidden("-problem", X);

const of_date = "(I" ++ Object ++ L ++ ")" ++ S;
const with_locale = "(" ++ L ++ S ++ Objects ++ ")" ++ F;
/// What makes the text of a date in a program that has no format for one.
pub fn withoutDates(class_name: []const u8, name: []const u8) ?library.Native {
    if (!std.mem.eql(u8, class_name, formatter) or !std.mem.eql(u8, name, "-date")) return null;
    return .{ .symbol = "zjar_no_date" };
}

/// Whether a text of a program can be a format with a date, or a part of one:
/// `%t`, or a `%` whose conversion is not in the text. A character below a
/// space stands for a value in the recipe of a concatenation.
pub fn hasDate(string: []const u8) bool {
    var rest = string;
    while (std.mem.findScalar(u8, rest, '%')) |at| {
        rest = rest[at + 1 ..];
        const end = std.mem.findNone(u8, rest, "-#+ 0,(<.$123456789") orelse return true;
        if (rest[end] | 0x20 == 't' or rest[end] < ' ') return true;
        // The second of two.
        if (rest[end] == '%') rest = rest[end + 1 ..];
    }
    return false;
}

test hasDate {
    for ([_][]const u8{ "%tY", "a %1$-12Tb", "%", "50%", "%1$\x01", "%<\x02d", "%%%t", "% t" }) |string| try std.testing.expect(hasDate(string));
    for ([_][]const u8{ "", "t", "%d t", "%%t", "%n%s", "%5.2f%%" }) |string| try std.testing.expect(!hasDate(string));
}

/// The constructors with a file or its name.
fn filesOf(comptime from: []const u8) [4]Method {
    const last = special(formatter, "<init>", "(" ++ O ++ C ++ L ++ ")V");
    const file = writers.fileOf(from);
    return .{
        code("<init>", "(" ++ from ++ ")V", flat(.{ a(0), file, utf_8, default, last, @"return" })),
        code("<init>", "(" ++ from ++ S ++ ")V", &.{ a(0), a(1), a(2), default, special(formatter, "<init>", "(" ++ from ++ S ++ L ++ ")V"), @"return" }),
        with(&.{C}, code("<init>", "(" ++ from ++ S ++ L ++ ")V", flat(.{ a(2), library.charsetOf("ofStream"), astore(4), a(0), file, a(4), a(3), last, @"return" }))),
        code("<init>", "(" ++ from ++ C ++ L ++ ")V", flat(.{ a(2), @as(Op, .{ .string = "charset" }), there, pop, a(0), file, a(2), a(3), last, @"return" })),
    };
}

const first = special(formatter, "<init>", "(" ++ A ++ L ++ ")V");
const out = virtual(formatter, "out", "()" ++ A);
const parse = static(formatter, "-parse", "(" ++ S ++ "[I)[I");
const text = static(formatter, "-text", "([II)" ++ S);
const wrong = static(formatter, "-wrong", "([II" ++ Object ++ ")Ljava/lang/RuntimeException;");
const put_text = special(formatter, "-text", "([II" ++ S ++ ")V");
const justify = special(formatter, "-justify", "([II" ++ CS ++ ")V");
const append = [_]Op{ interface("java/lang/Appendable", "append", "(" ++ CS ++ ")" ++ A), pop };
const illegal_index = "java/util/IllegalFormatArgumentIndexException";

/// A number of the part that starts at this place of the array.
fn of(comptime parts: u8, comptime at: u8, comptime which: u8) [5]Op {
    return .{ a(parts), i(at), .{ .byte = 0x03 + which }, iadd, iaload };
}

fn load(comptime field: classfile.Field) [2]Op {
    return .{ a(0), take(formatter, field) };
}

fn set(comptime field: classfile.Field, comptime value: anytype) []const Op {
    return flat(.{ a(0), value, put(formatter, field) });
}

fn hidden(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

/// The methods `format` and `printf` of a class that can be closed. They do
/// nothing with the format then. `end` comes after all is written.
pub fn formats(comptime class: []const u8, comptime open: []const Op, comptime end: []const Op) [4]Method {
    const T = "L" ++ class ++ ";";
    const short = "(" ++ S ++ Objects ++ ")" ++ T;
    const long = "(" ++ L ++ S ++ Objects ++ ")" ++ T;
    const make = new(formatter, "(" ++ A ++ ")V", &.{a(0)});
    return .{
        code("printf", short, &.{ a(0), a(1), a(2), virtual(class, "format", short), areturn }),
        code("printf", long, &.{ a(0), a(1), a(2), a(3), virtual(class, "format", long), areturn }),
        code("format", short, flat(.{ open, branch(ifeq, 0), make, a(1), a(2), virtual(formatter, "format", "(" ++ S ++ Objects ++ ")" ++ F), pop, end, target(0), a(0), areturn })),
        code("format", long, flat(.{ open, branch(ifeq, 0), make, a(1), a(2), a(3), virtual(formatter, "format", with_locale), pop, end, target(0), a(0), areturn })),
    };
}

pub const of_strings = methods: {
    const make = new(formatter, "()V", &.{});
    const short = virtual(formatter, "format", "(" ++ S ++ Objects ++ ")" ++ F);
    const end = [_]Op{ virtual(formatter, "toString", "()" ++ S), areturn };
    const ops = [_][]const Op{
        flat(.{ make, a(0), a(1), short, end }),
        flat(.{ make, a(0), a(1), a(2), virtual(formatter, "format", with_locale), end }),
        flat(.{ make, a(0), a(1), short, end }),
    };
    break :methods [_]Method{
        .{ .flags = acc.public | acc.static, .name = "format", .descriptor = "(" ++ S ++ Objects ++ ")" ++ S, .body = .{ .code = ops[0] } },
        .{ .flags = acc.public | acc.static, .name = "format", .descriptor = "(" ++ L ++ S ++ Objects ++ ")" ++ S, .body = .{ .code = ops[1] } },
        .{ .name = "formatted", .descriptor = "(" ++ Objects ++ ")" ++ S, .body = .{ .code = ops[2] } },
    };
};

/// An exception with one value, and the message that the recipe makes of it.
fn wrongText(comptime name: []const u8, comptime getter: []const u8, comptime recipe: []const u8) Entry {
    const class = "java/util/" ++ name;
    const value = library.hidden("-value", S);
    const get = [_]Op{ a(0), take(class, value) };
    return .{
        .name = class,
        .super = wrong_format,
        .fields = &.{value},
        .methods = &.{
            code("<init>", "(" ++ S ++ ")V", flat(.{ a(0), above, a(1), branch(ifnonnull, 0), throwNew("java/lang/NullPointerException"), target(0), a(0), a(1), put(class, value), @"return" })),
            code(getter, "()" ++ S, &(get ++ [_]Op{areturn})),
            code("getMessage", "()" ++ S, &(get ++ made(recipe, "(" ++ S))),
        },
    };
}

fn wrongNumber(comptime name: []const u8, comptime getter: []const u8, comptime recipe: []const u8, comptime is_hex: bool) Entry {
    const class = "java/util/" ++ name;
    const value = library.hidden("-value", "I");
    const get = [_]Op{ a(0), take(class, value) };
    return .{
        .name = class,
        .super = wrong_format,
        .fields = &.{value},
        .methods = &.{
            code("<init>", "(I)V", &.{ a(0), above, a(0), i(1), put(class, value), @"return" }),
            code(getter, "()I", &(get ++ [_]Op{ireturn})),
            code("getMessage", "()" ++ S, flat(.{ get, if (is_hex) static("java/lang/Integer", "toHexString", "(I)" ++ S) else static(library.string, "valueOf", "(I)" ++ S), made(recipe, "(" ++ S) })),
        },
    };
}

/// One with a character too.
fn wrongPair(comptime name: []const u8, comptime descriptor: []const u8, comptime second: classfile.Field, comptime getter: []const u8, comptime message: []const Op) Entry {
    const class = "java/util/" ++ name;
    const is_first = descriptor[1] == 'C';
    const character = i(if (is_first) 1 else 2);
    const other = a(if (is_first) 2 else 1);
    return .{
        .name = class,
        .super = wrong_format,
        .fields = &.{ of_conversion, second },
        .methods = &.{
            code("<init>", descriptor, flat(.{
                a(0),      above,                     other, branch(ifnonnull, 0), throwNew("java/lang/NullPointerException"), target(0), a(0),
                character, put(class, of_conversion), a(0),  other,                put(class, second),                         @"return",
            })),
            code("getConversion", "()C", &.{ a(0), take(class, of_conversion), ireturn }),
            code(getter, "()" ++ second.descriptor, &.{ a(0), take(class, second), areturn }),
            code("getMessage", "()" ++ S, message),
        },
    };
}
const of_conversion = library.hidden("-conversion", "C");
const of_class = library.hidden("-class", Class);
const of_flags = library.hidden("-flags", S);

fn made(comptime recipe: []const u8, comptime takes: []const u8) [2]Op {
    return .{ .{ .text = .{ .recipe = recipe, .takes = takes } }, areturn };
}

const above = special(wrong_format, "<init>", "()V");
const mismatch = "java/util/FormatFlagsConversionMismatchException";
const illegal_conversion = "java/util/IllegalFormatConversionException";

pub const entries = [_]Entry{
    .{ .name = formattable, .methods = &.{.{ .name = "formatTo", .descriptor = "(" ++ F ++ "III)V", .body = .abstract }}, .flags = acc.public | acc.interface | acc.abstract },
    .{ .name = "java/util/FormatterClosedException", .super = "java/lang/IllegalStateException", .constructors = &.{.nothing} },
    .{ .name = wrong_format, .super = "java/lang/IllegalArgumentException", .methods = &.{.{ .flags = 0, .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{ a(0), special("java/lang/IllegalArgumentException", "<init>", "()V"), @"return" } } }} },
    wrongText("UnknownFormatConversionException", "getConversion", "Conversion = '\x01'"),
    wrongText("IllegalFormatFlagsException", "getFlags", "Flags = '\x01'"),
    wrongText("DuplicateFormatFlagsException", "getFlags", "Flags = '\x01'"),
    wrongText("UnknownFormatFlagsException", "getFlags", "Flags = \x01"),
    wrongText("MissingFormatWidthException", "getFormatSpecifier", "\x01"),
    wrongText("MissingFormatArgumentException", "getFormatSpecifier", "Format specifier '\x01'"),
    wrongNumber("IllegalFormatPrecisionException", "getPrecision", "\x01", false),
    wrongNumber("IllegalFormatWidthException", "getWidth", "\x01", false),
    wrongNumber("IllegalFormatCodePointException", "getCodePoint", "Code point = 0x\x01", true),
    index: {
        // Of the package.
        var index = wrongNumber("IllegalFormatArgumentIndexException", "getIndex", "", false);
        index.flags = acc.super;
        var methods = index.methods[0..3].*;
        for (methods[0..2]) |*method| method.flags = 0;
        methods[2].body = .{ .code = flat(.{
            a(0),    take(illegal_index, library.hidden("-value", "I")), branch(iflt, 0),
            a(0),    take(illegal_index, library.hidden("-value", "I")), @as(Op, .{ .text = .{ .recipe = "Illegal format argument index = \x01", .takes = "(I" } }),
            areturn, target(0),                                          @as(Op, .{ .string = "Format argument index: (not representable as int)" }),
            areturn,
        }) };
        const final = methods;
        index.methods = &final;
        break :index index;
    },
    wrongPair("FormatFlagsConversionMismatchException", "(" ++ S ++ "C)V", of_flags, "getFlags", &([_]Op{ a(0), take(mismatch, of_conversion), a(0), take(mismatch, of_flags) } ++ made("Conversion = \x01, Flags = \x01", "(C" ++ S))),
    wrongPair("IllegalFormatConversionException", "(C" ++ Class ++ ")V", of_class, "getArgumentClass", &([_]Op{ a(0), take(illegal_conversion, of_conversion), a(0), take(illegal_conversion, of_class), virtual("java/lang/Class", "getName", "()" ++ S) } ++ made("\x01 != \x01", "(C" ++ S))),
    entry,
};

fn is(comptime class: []const u8) Op {
    return .{ .class = .{ .opcode = 0xc1, .name = class } };
}

fn interface(comptime class: []const u8, comptime name: []const u8, comptime descriptor: []const u8) Op {
    return .{ .interface = .{ .class = class, .name = name, .descriptor = descriptor } };
}

const as = arrays.as;
const builder = "java/lang/StringBuilder";
const default: Op = static("java/util/Locale", "forFormat", "()" ++ L);
const utf_8 = writers.utf_8;
const throwNew = writers.throwNew;
const missing = writers.missing;
const handlerOf = writers.handlerOf;
const object_init = special(library.object, "<init>", "()V");
const iconst_2: Op = .{ .byte = 0x05 };
const aaload: Op = .{ .byte = 0x32 };
const iaload: Op = .{ .byte = 0x2e };
const ineg: Op = .{ .byte = 0x74 };
const ishl: Op = .{ .byte = 0x78 };
const ishr: Op = .{ .byte = 0x7a };
const ior: Op = .{ .byte = 0x80 };
const if_acmpeq = 0xa5;
const closed = streams.closed;
const flat = streams.flat;
const new = streams.new;
const code = streams.code;
const private = streams.private;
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
const sipush = streams.sipush;
const pop = streams.pop;
const iadd = streams.iadd;
const isub = streams.isub;
const i2c = streams.i2c;
const iand = streams.iand;
const iinc = streams.iinc;
const ireturn = streams.ireturn;
const areturn = streams.areturn;
const @"return" = streams.@"return";
const newarray = streams.newarray;
const arraylength = streams.arraylength;
const athrow = streams.athrow;
const ifeq = streams.ifeq;
const ifne = streams.ifne;
const iflt = streams.iflt;
const ifge = streams.ifge;
const ifle = streams.ifle;
const if_icmpeq = streams.if_icmpeq;
const if_icmpne = streams.if_icmpne;
const if_icmplt = streams.if_icmplt;
const if_icmpge = streams.if_icmpge;
const goto = streams.goto;
const ifnull = streams.ifnull;
const ifnonnull = streams.ifnonnull;
