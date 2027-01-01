//! The classes of `java.io` that pass on what a program writes, as class files
//! that library.zig describes. runtime.c encodes, and writes the standard
//! output. docs/support.md says where they differ from Java's.
//!
//! What they call on the streams and writers of a program, in which order and
//! with which parts, is what Temurin 17 does.

const std = @import("std");
const acc = classfile.acc;
const classfile = @import("classfile.zig");
const library = @import("library.zig");
const streams = @import("streams.zig");
const arrays = @import("arrays.zig");
const formatter = @import("formatter.zig");
const Entry = library.Entry;
const Method = library.Method;
const Op = library.Op;

const stream_name = library.print_stream;
/// What a `PrintStream` writes with: one of the two that follow.
const target_name = stream_name ++ "$-target";
/// The standard output or the standard error, which runtime.c writes.
const standard_name = stream_name ++ "$-standard";
/// Any other stream.
const ordinary_name = stream_name ++ "$-ordinary";
/// The encoder of one.
const coder_name = stream_name ++ "$-coder";
const encoding_name = "java/io/OutputStreamWriter";
const buffered_name = "java/io/BufferedWriter";
const string_writer_name = "java/io/StringWriter";
const print_writer_name = "java/io/PrintWriter";
const buffer_name = "java/lang/StringBuffer";
const no_index = "java/lang/IndexOutOfBoundsException";
const null_pointer = "java/lang/NullPointerException";
const P = "L" ++ stream_name ++ ";";
const T = "L" ++ target_name ++ ";";
const B = "L" ++ buffered_name ++ ";";
const K = "L" ++ coder_name ++ ";";
const O = streams.O;
const W = streams.W;
const S = streams.S;
const C = streams.C;
const throwable = "Ljava/lang/Throwable;";
const chars_range = "([CII)V";
const string_range = "(" ++ S ++ "II)V";
const bytes_range = "([BII)V";

/// Encodes for an `OutputStream`.
const encoding: Entry = .{
    .name = encoding_name,
    .super = streams.writer_name,
    // Up to where a write that failed has left room, the first half of a
    // surrogate pair that waits for the other or 0, and the charset, which
    // changes with the mark for the order of the bytes, and the one that the
    // program chose. There are no bytes after `close`.
    // Of a charset or an encoder that runtime.c does not know there is `other`,
    // which encodes instead.
    .fields = &.{ coded_to, bytes, at, limit, high, charset, chosen, other },
    .methods = methods: {
        const its = Of(encoding_name);
        const load = its.load;
        const store = its.store;
        const set = its.set;
        const own = its.own;
        const start = flat(.{ set(bytes, [_]Op{ eight_k[0], eight_k[1], eight_k[2], newarray, slot(8) }), set(limit, eight_k) });
        break :methods &.{
            code("<init>", "(" ++ O ++ ")V", &.{ a(0), a(1), utf_8, special(encoding_name, "<init>", "(" ++ O ++ C ++ ")V"), @"return" }),
            code("<init>", "(" ++ O ++ C ++ ")V", flat(.{
                a(0),      a(1),                              special(streams.writer_name, "<init>", "(Ljava/lang/Object;)V"),
                a(2),      @as(Op, .{ .string = "charset" }), there,
                pop,       set(coded_to, a(1)),               set(charset, [_]Op{ a(2), kind }),
                start,     set(chosen, load(charset)),        set(other, writer(2)),
                @"return",
            })),
            code("<init>", "(" ++ O ++ S ++ ")V", flat(.{
                a(1),                          static("java/util/Objects", "requireNonNull", "(Ljava/lang/Object;)Ljava/lang/Object;"), pop,
                a(0),                          a(1),                                                                                    a(2),
                library.charsetOf("ofStream"), special(encoding_name, "<init>", "(" ++ O ++ C ++ ")V"),                                 @"return",
            })),
            code("<init>", "(" ++ O ++ E ++ ")V", flat(.{
                a(0),                                                                                  a(1),                                                                                         special(streams.writer_name, "<init>", "(Ljava/lang/Object;)V"),
                set(chosen, [_]Op{ a(2), static(encoders, "charsetOf", "(" ++ E ++ ")" ++ C), kind }), set(coded_to, a(1)),                                                                          set(charset, flat(.{ load(chosen), a(2), static(encoders, "action", "(" ++ E ++ ")I"), ior })),
                start,                                                                                 set(other, [_]Op{ a(2), static(encoders, "streamOf", "(" ++ E ++ ")" ++ other.descriptor) }), @"return",
            })),
            .{ .flags = acc.private | acc.static, .name = "-writer", .descriptor = "(" ++ C ++ ")" ++ other.descriptor, .body = .{ .code = &.{
                a(0),        library.coding_of, branch(ifnull, 0), a(0), library.coding_of, a(0), virtual(library.coding_name, "writer", "(" ++ C ++ ")" ++ other.descriptor), areturn, target(0),
                aconst_null, areturn,
            } } },
            code("getEncoding", "()" ++ S, flat(.{ load(bytes), branch(ifnonnull, 0), aconst_null, areturn, target(0), load(other), branch(ifnull, 1), load(other), virtual(other_name, "encoding", "()" ++ S), areturn, target(1), load(chosen), library.old_name, areturn })),
            // Of a `PrintStream`, which encodes for itself.
            private("<init>", "(" ++ C ++ "Z)V", flat(.{ a(0), special(streams.writer_name, "<init>", "()V"), set(charset, [_]Op{ a(1), kind }), start, set(other, writer(1)), @"return" })),
            code("-to", "()" ++ O, flat(.{ load(coded_to), areturn })),
            private("-open", "()V", flat(.{ load(bytes), branch(ifnonnull, 0), throw(io_exception, closed), target(0), @"return" })),
            code("write", "(I)V", &.{ a(0), iconst_1, newarray, slot(5), dup, iconst_0, i(1), i2c, castore, iconst_0, iconst_1, own("write", chars_range), @"return" }),
            code("write", chars_range, flat(.{ a(0), own("-open", "()V"), within(needed(1, "cbuf"), 1), i(3), branch(ifne, 2), @"return", target(2), a(0), a(1), i(2), i(2), i(3), iadd, iconst_0, own("-code", "([CIIZ)V"), @"return" })),
            with(&.{"[C"}, code("write", string_range, flat(.{
                aconst_null,                                                                                    astore(4), i(3),     branch(ifge, 0),           throwNew(no_index),
                target(0),                                                                                      i(3),      newarray, slot(5),                   astore(4),
                missing(1, "Cannot invoke \"String.getChars(int, int, char[], int)\" because \"str\" is null"), a(1),      i(2),     i(2),                      i(3),
                iadd,                                                                                           a(4),      iconst_0, get_chars,                 a(0),
                a(4),                                                                                           iconst_0,  i(3),     own("write", chars_range), @"return",
            }))),
            // With 1 for the last characters. The locals: what
            // `zjar_encode_some` says, and the half that waits now, or is encoded
            // already. The field has it without the bit that says so, for what
            // comes after a write that fails.
            with(&.{ "J", "I" }, code("-code", "([CIIZ)V", flat(.{
                lconst_0,                                                                                                           lstore(5),            iconst_0,                                istore(7),
                load(other),                                                                                                        branch(ifnull, 4),    load(other),                             a(1),
                i(2),                                                                                                               i(3),                 virtual(other_name, "start", "([CII)V"), target(3),
                set(at, flat(.{ load(other), load(bytes), load(at), load(limit), i(4), virtual(other_name, "code", "([BIIZ)I") })), load(other),          virtual(other_name, "check", "()V"),     load(other),
                virtual(other_name, "isFull", "()Z"),                                                                               branch(ifeq, 2),      a(0),                                    own("-send", "()V"),
                branch(goto, 3),                                                                                                    target(4),            load(high),                              istore(7),
                target(0),                                                                                                          a(1),                 i(2),                                    i(3),
                load(bytes),                                                                                                        load(at),             load(limit),                             load(charset),
                i(7),                                                                                                               i(4),                 some,                                    lstore(5),
                i(2),                                                                                                               part(0),              iadd,                                    istore(2),
                set(at, part(16)),                                                                                                  part(32),             istore(7),                               set(charset, flat(.{ part(48), sipush, slot(0x0F), slot(0xFF), iand })),
                set(high, [_]Op{ i(7), sipush, slot(0xFB), slot(0xFF), iand }),                                                     part(48),             static(encoders, "check", "(I)V"),       i(2),
                i(3),                                                                                                               branch(if_icmplt, 1), i(4),                                    branch(ifeq, 2),
                i(7),                                                                                                               branch(ifeq, 2),      target(1),                               a(0),
                own("-send", "()V"),                                                                                                branch(goto, 0),      target(2),                               @"return",
            }))),
            native("-some", "([CII[BIIIIZ)J", "zjar_encode_some"),
            // What a write that fails had to do is lost, and there is only so much
            // room after it.
            with(&.{"I"}, code("-send", "()V", flat(.{
                load(at),    istore(1),           set(limit, i(1)), set(at, iconst_0),
                i(1),        branch(ifle, 0),     a(0),             own("-to", "()" ++ O),
                load(bytes), iconst_0,            i(1),             virtual(streams.output_name, "write", bytes_range),
                target(0),   set(limit, eight_k), @"return",
            }))),
            code("-flush", "()V", flat(.{ a(0), own("-open", "()V"), load(at), branch(ifle, 0), a(0), own("-send", "()V"), target(0), @"return" })),
            code("flush", "()V", &.{ a(0), own("-flush", "()V"), a(0), own("-to", "()" ++ O), flush_output, @"return" }),
            code("close", "()V", flat(.{
                load(bytes),             branch(ifnonnull, 0),     @"return",             target(0),
                a(0),                    aconst_null,              iconst_0,              iconst_0,
                iconst_1,                own("-code", "([CIIZ)V"), a(0),                  own("-flush", "()V"),
                a(0),                    own("-to", "()" ++ O),    flush_output,          target(1),
                set(bytes, aconst_null), a(0),                     own("-to", "()" ++ O), close_output,
                @"return",               handler(0, 1),            a(0),                  aconst_null,
                store(bytes),            a(0),                     own("-to", "()" ++ O), close_after,
                @"return",
            })),
            // As the end of `try` does it: closes and throws the exception.
            .{ .flags = acc.public | acc.static, .name = "-close", .descriptor = "(" ++ throwable ++ "Ljava/io/Closeable;)V", .body = .{ .code = &.{
                target(0),     a(1),              .{ .interface = .{ .class = "java/io/Closeable", .name = "close", .descriptor = "()V" } }, target(1), a(0),           athrow,
                handler(0, 1), streams.astore(1), a(0),                                                                                      a(1),      add_suppressed, a(0),
                athrow,
            } } },
        };
    },
};
const coded_to = library.hidden("-out", O);
const bytes = library.hidden("-bytes", "[B");
const at = library.hidden("-at", "I");
const limit = library.hidden("-limit", "I");
const high = library.hidden("-high", "I");
const charset = library.hidden("-charset", "I");
const chosen = library.hidden("-chosen", "I");
const other = library.hidden("-other", "L" ++ other_name ++ ";");
const other_name = "java/nio/charset/StreamEncoding";
const encoders = "java/nio/charset/StandardEncoder";
const E = "Ljava/nio/charset/CharsetEncoder;";
const kind = virtual("java/nio/charset/Charset", "-kind", "()I");
fn writer(comptime local: u8) [2]Op {
    return .{ a(local), static(encoding_name, "-writer", "(" ++ C ++ ")" ++ other.descriptor) };
}
const some = static(encoding_name, "-some", "([CII[BIIIIZ)J");
const close_after = static(encoding_name, "-close", "(" ++ throwable ++ "Ljava/io/Closeable;)V");

/// The 16 bits of local 5 from this one on.
fn part(comptime from: u8) []const Op {
    const shift: []const Op = if (from == 0) &.{} else &.{ bipush, slot(from), lshr };
    return [_]Op{l(5)} ++ shift ++ [_]Op{ l2i, i2c };
}

const buffered: Entry = .{
    .name = buffered_name,
    .super = streams.writer_name,
    .fields = &.{ written_to, chars, count },
    .methods = methods: {
        const its = Of(buffered_name);
        const load = its.load;
        const store = its.store;
        const set = its.set;
        const own = its.own;
        const open = [_]Op{ a(0), own("-open", "()V") };
        const flush = [_]Op{ a(0), own("-flush", "()V") };
        // How much of what is left from local 2 to local 3 fits.
        const fitting = flat(.{ load(chars), arraylength, load(count), isub, i(3), i(2), isub, smaller, istore(4) });
        // The locals: the end, then how much comes next.
        const step = flat(.{ i(2), i(4), iadd, istore(2), set(count, flat(.{ load(count), i(4), iadd })), load(count), load(chars), arraylength });
        break :methods &.{
            code("<init>", "(" ++ W ++ ")V", flat(.{ a(0), a(1), eight_k, special(buffered_name, "<init>", "(" ++ W ++ "I)V"), @"return" })),
            code("<init>", "(" ++ W ++ "I)V", flat(.{
                a(0),      a(1),                  special(streams.writer_name, "<init>", "(Ljava/lang/Object;)V"),
                i(2),      branch(ifgt, 0),       throw(illegal, "Buffer size <= 0"),
                target(0), set(written_to, a(1)), set(chars, [_]Op{ i(2), newarray, slot(5) }),
                @"return",
            })),
            private("-open", "()V", flat(.{ load(written_to), branch(ifnonnull, 0), throw(io_exception, closed), target(0), @"return" })),
            code("-flush", "()V", flat(.{
                open,                 load(count), branch(ifeq, 0), load(written_to),
                load(chars),          iconst_0,    load(count),     virtual(streams.writer_name, "write", chars_range),
                set(count, iconst_0), target(0),   @"return",
            })),
            code("write", "(I)V", flat(.{
                open,                                               load(count), load(chars), arraylength, branch(if_icmplt, 0), flush,
                target(0),                                          load(chars), load(count), i(1),        i2c,                  castore,
                set(count, flat(.{ load(count), iconst_1, iadd })), @"return",
            })),
            with(&.{"I"}, code("write", chars_range, flat(.{
                iconst_0,             istore(4),                                          open,            within(needed(1, "cbuf"), 1),
                i(3),                 branch(ifne, 2),                                    @"return",       target(2),
                i(3),                 load(chars),                                        arraylength,     branch(if_icmplt, 3),
                flush,                load(written_to),                                   a(1),            i(2),
                i(3),                 virtual(streams.writer_name, "write", chars_range), @"return",       target(3),
                i(2),                 i(3),                                               iadd,            istore(3),
                target(4),            i(2),                                               i(3),            branch(if_icmpge, 5),
                fitting,              a(1),                                               i(2),            load(chars),
                load(count),          i(4),                                               copy,            step,
                branch(if_icmplt, 4), flush,                                              branch(goto, 4), target(5),
                @"return",
            }))),
            with(&.{"I"}, code("write", string_range, flat(.{
                iconst_0,                                                                                     istore(4), open,                 i(2),
                i(3),                                                                                         iadd,      istore(3),            target(0),
                i(2),                                                                                         i(3),      branch(if_icmpge, 1), fitting,
                missing(1, "Cannot invoke \"String.getChars(int, int, char[], int)\" because \"s\" is null"), a(1),      i(2),                 i(2),
                i(4),                                                                                         iadd,      load(chars),          load(count),
                get_chars,                                                                                    step,      branch(if_icmplt, 0), flush,
                branch(goto, 0),                                                                              target(1), @"return",
            }))),
            code("newLine", "()V", &.{ a(0), .{ .string = "\n" }, own("write", "(" ++ S ++ ")V"), @"return" }),
            code("flush", "()V", flat(.{ flush, load(written_to), virtual(streams.writer_name, "flush", "()V"), @"return" })),
            with(&.{W}, code("close", "()V", flat(.{
                load(written_to),             astore(1),               a(1),        branch(ifnonnull, 0),
                @"return",                    target(0),               flush,       target(1),
                set(written_to, aconst_null), set(chars, aconst_null), a(1),        close_writer,
                @"return",                    handler(0, 1),           a(0),        aconst_null,
                store(written_to),            a(0),                    aconst_null, store(chars),
                a(1),                         close_after,             @"return",
            }))),
        };
    },
};
const written_to = library.hidden("-out", W);
const chars = library.hidden("-chars", "[C");
const count = library.hidden("-count", "I");

const string_writer: Entry = .{
    .name = string_writer_name,
    .super = streams.writer_name,
    .fields = &.{buffer},
    .methods = methods: {
        const its = Of(string_writer_name);
        const load = its.load;
        const set = its.set;
        const add = [_]Op{ pop, @"return" };
        const D = "L" ++ buffer_name ++ ";";
        break :methods &([_]Method{
            code("<init>", "()V", flat(.{ a(0), special(streams.writer_name, "<init>", "()V"), set(buffer, new(buffer_name, "()V", &.{})), a(0), load(buffer), put(streams.writer_name, streams.lock_field), @"return" })),
            code("<init>", "(I)V", flat(.{ a(0), special(streams.writer_name, "<init>", "()V"), i(1), branch(ifge, 0), throw(illegal, "Negative buffer size"), target(0), set(buffer, new(buffer_name, "(I)V", &.{i(1)})), a(0), load(buffer), put(streams.writer_name, streams.lock_field), @"return" })),
            code("write", "(I)V", flat(.{ load(buffer), i(1), i2c, virtual(buffer_name, "append", "(C)" ++ D), add })),
            code("write", chars_range, flat(.{ within(needed(1, "cbuf"), 1), i(3), branch(ifeq, 2), load(buffer), a(1), i(2), i(3), virtual(buffer_name, "append", "([CII)" ++ D), pop, target(2), @"return" })),
            code("write", "(" ++ S ++ ")V", flat(.{ load(buffer), a(1), virtual(buffer_name, "append", "(" ++ S ++ ")" ++ D), add })),
            code("write", string_range, flat(.{ load(buffer), a(1), i(2), i(2), i(3), iadd, virtual(buffer_name, "append", "(Ljava/lang/CharSequence;II)" ++ D), add })),
            code("toString", "()" ++ S, flat(.{ load(buffer), virtual(buffer_name, "toString", "()" ++ S), areturn })),
            code("getBuffer", "()" ++ D, flat(.{ load(buffer), areturn })),
            code("flush", "()V", &.{@"return"}),
            code("close", "()V", &.{@"return"}),
        } ++ appends(string_writer_name));
    },
};
const buffer = library.hidden("-buffer", "L" ++ buffer_name ++ ";");

/// It never throws an `IOException`, but remembers that there was one.
const print_writer: Entry = .{
    .name = print_writer_name,
    .super = streams.writer_name,
    .fields = &.{ out, flushes, trouble, above_stream },
    .methods = methods: {
        const its = Of(print_writer_name);
        const load = its.load;
        const set = its.set;
        const own = its.own;
        const above = "(" ++ O ++ "Z" ++ C ++ ")V";
        const flush = flat(.{ load(out), virtual(streams.writer_name, "flush", "()V") });
        var methods: []const Method = &([_]Method{
            code("<init>", "(" ++ W ++ ")V", &.{ a(0), a(1), iconst_0, special(print_writer_name, "<init>", "(" ++ W ++ "Z)V"), @"return" }),
            code("<init>", "(" ++ W ++ "Z)V", flat(.{ a(0), a(1), special(streams.writer_name, "<init>", "(Ljava/lang/Object;)V"), set(out, a(1)), set(flushes, i(2)), @"return" })),
            code("<init>", "(" ++ O ++ ")V", &.{ a(0), a(1), iconst_0, special(print_writer_name, "<init>", "(" ++ O ++ "Z)V"), @"return" }),
            code("<init>", "(" ++ O ++ "Z)V", &.{ a(0), a(1), i(2), utf_8, special(print_writer_name, "<init>", above), @"return" }),
            code("<init>", above, flat(.{
                a(0),      new(buffered_name, "(" ++ W ++ ")V", new(encoding_name, "(" ++ O ++ C ++ ")V", &.{ a(1), a(3) })), i(2),            special(print_writer_name, "<init>", "(" ++ W ++ "Z)V"),
                a(1),      is(stream_name),                                                                                   branch(ifeq, 0), set(above_stream, [_]Op{ a(1), as(stream_name) }),
                target(0), @"return",
            })),
        } ++ filesOf(print_writer_name) ++ [_]Method{
            code("write", "(I)V", quiet(flat(.{ load(out), i(1), virtual(streams.writer_name, "write", "(I)V") }))),
            code("write", chars_range, quiet(flat(.{ load(out), a(1), i(2), i(3), virtual(streams.writer_name, "write", chars_range) }))),
            code("write", "([C)V", needed(1, "buf") ++ [_]Op{ a(0), a(1), iconst_0, a(1), arraylength, own("write", chars_range), @"return" }),
            code("write", string_range, quiet(flat(.{ load(out), a(1), i(2), i(3), virtual(streams.writer_name, "write", string_range) }))),
            code("write", "(" ++ S ++ ")V", flat(.{ missing(1, "Cannot invoke \"String.length()\" because \"s\" is null"), a(0), a(1), iconst_0, a(1), virtual(library.string, "length", "()I"), own("write", string_range), @"return" })),
            code("println", "()V", quiet(flat(.{ load(out), @as(Op, .{ .string = "\n" }), virtual(streams.writer_name, "write", "(" ++ S ++ ")V"), load(flushes), branch(ifeq, 1), flush }))),
            code("flush", "()V", quiet(flush)),
            // False if it is closed, which is an error.
            code("-open", "()Z", flat(.{ load(out), branch(ifnull, 0), iconst_1, ireturn, target(0), set(trouble, iconst_1), iconst_0, ireturn })),
            // After a format.
            code("-end", "()V", quiet(flat(.{ load(flushes), branch(ifeq, 1), flush }))),
            // `out` stays if it cannot be closed.
            code("close", "()V", flat(.{
                target(0),              load(out), branch(ifnull, 1), load(out),                     close_writer,
                set(out, aconst_null),  target(1), @"return",         handlerOf(0, 1, io_exception), pop,
                set(trouble, iconst_1), @"return",
            })),
            code("checkError", "()Z", flat(.{
                load(out),                branch(ifnull, 0),                         a(0),            own("flush", "()V"), target(0),
                load(out),                is(print_writer_name),                     branch(ifeq, 1), load(out),           as(print_writer_name),
                own("checkError", "()Z"), ireturn,                                   target(1),       load(above_stream),  branch(ifnull, 2),
                load(above_stream),       virtual(stream_name, "checkError", "()Z"), ireturn,         target(2),           load(trouble),
                ireturn,
            })),
        } ++ marks(print_writer_name) ++ appends(print_writer_name) ++ formatter.formats(print_writer_name, &.{ a(0), own("-open", "()Z") }, &.{ a(0), own("-end", "()V") }));
        for (printed) |of| {
            const print = "(" ++ of ++ ")V";
            const text: []const Op = switch (of[0]) {
                'C' => &.{ i(1), own("write", "(I)V") },
                '[' => &.{ a(1), own("write", print) },
                else => &.{ arrays.get(of[0], 1), valueOf(of), own("write", "(" ++ S ++ ")V") },
            };
            methods = methods ++ [_]Method{
                code("print", print, [_]Op{a(0)} ++ text ++ [_]Op{@"return"}),
                code("println", print, [_]Op{a(0)} ++ printedLine(of, print_writer_name) ++ [_]Op{ a(0), own("println", "()V"), @"return" }),
            };
        }
        break :methods methods;
    },
};
const out = streams.guarded("out", W);
const flushes = library.hidden("-flushes", "Z");
const trouble = library.hidden("-trouble", "Z");
const above_stream = library.hidden("-stream", P);

/// The types that `print` takes.
const printed = [_][]const u8{ "I", "J", "F", "D", "C", "Z", S, "Ljava/lang/Object;", "[C" };

/// Calls the `print` that `println` calls for this type.
fn printedLine(comptime of: []const u8, comptime class: []const u8) []const Op {
    const own = Of(class).own;
    if (std.mem.eql(u8, of, "Ljava/lang/Object;")) return &.{ a(1), valueOf(of), own("print", "(" ++ S ++ ")V") };
    return &.{ arrays.get(of[0], 1), own("print", "(" ++ of ++ ")V") };
}

fn valueOf(comptime of: []const u8) Op {
    return static(library.string, "valueOf", "(" ++ (if (std.mem.eql(u8, of, S)) "Ljava/lang/Object;" else of) ++ ")" ++ S);
}

fn marks(comptime of: []const u8) [2]Method {
    const set = Of(of).set;
    var both: [2]Method = undefined;
    for (&both, [_][]const u8{ "setError", "clearError" }, [_]Op{ iconst_1, iconst_0 }) |*method, name, value| {
        method.* = code(name, "()V", flat(.{ set(trouble, value), @"return" }));
        method.flags = acc.protected;
    }
    return both;
}

/// `append` with the class itself as the result, for `Writer` and `Appendable`
/// too.
fn appends(comptime of: []const u8) [9]Method {
    var all: [9]Method = undefined;
    for ([_][]const u8{ "(" ++ streams.CS ++ ")", "(" ++ streams.CS ++ "II)", "(C)" }, [_][]const Op{ &.{a(1)}, &.{ a(1), i(2), i(3) }, &.{i(1)} }, 0..) |takes, args, n| {
        all[n] = code("append", takes ++ "L" ++ of ++ ";", [_]Op{a(0)} ++ args ++ [_]Op{ special(streams.writer_name, "append", takes ++ W), pop, a(0), areturn });
        all[3 + n] = code("append", takes ++ W, [_]Op{a(0)} ++ args ++ [_]Op{ virtual(of, "append", takes ++ "L" ++ of ++ ";"), areturn });
        all[3 + n].flags |= acc.bridge | acc.synthetic;
    }
    all[6..9].* = library.appendable(of);
    return all;
}

/// What a `PrintWriter` does as long as it is open. An `IOException` goes to
/// `trouble`. The end is target 1.
fn quiet(comptime ops: []const Op) []const Op {
    const its = Of(print_writer_name);
    const failed = its.set(trouble, iconst_1);
    return flat(.{ its.load(out), branch(ifnonnull, 0), failed, @"return", target(0), ops, target(1), @"return", handlerOf(0, 1, io_exception), pop, failed, @"return" });
}

pub const filter_output: Entry = .{
    .name = filter_name,
    .super = streams.output_name,
    .fields = &.{ filtered, closing },
    .methods = methods: {
        const its = Of(filter_name);
        const load = its.load;
        const set = its.set;
        const own = its.own;
        break :methods &.{
            code("<init>", "(" ++ O ++ ")V", flat(.{ a(0), special(streams.output_name, "<init>", "()V"), set(filtered, a(1)), @"return" })),
            code("write", "(I)V", flat(.{ load(filtered), i(1), virtual(streams.output_name, "write", "(I)V"), @"return" })),
            code("write", "([B)V", needed(1, "b") ++ [_]Op{ a(0), a(1), iconst_0, a(1), arraylength, own("write", bytes_range), @"return" }),
            with(&.{"I"}, code("write", bytes_range, flat(.{
                iconst_0, istore(4), within(needed(1, "b"), 1), target(2),       i(4),      i(3),      branch(if_icmpge, 3),
                a(0),     a(1),      i(2),                      i(4),            iadd,      baload,    own("write", "(I)V"),
                iinc,     slot(4),   by_1,                      branch(goto, 2), target(3), @"return",
            }))),
            code("flush", "()V", flat(.{ load(filtered), flush_output, @"return" })),
            // Of two exceptions the second one is thrown, with the first in it.
            with(&.{ throwable, throwable }, code("close", "()V", flat(.{
                aconst_null,          astore(1),              aconst_null,   astore(2),      load(closing),       branch(ifeq, 0), @"return",
                target(0),            set(closing, iconst_1), target(1),     a(0),           own("flush", "()V"), target(2),       load(filtered),
                close_output,         @"return",              handler(1, 2), astore(1),      target(3),           load(filtered),  close_output,
                target(4),            a(1),                   athrow,        handler(3, 4),  astore(2),           a(1),            a(2),
                branch(if_acmpeq, 5), a(2),                   a(1),          add_suppressed, target(5),           a(2),            athrow,
            }))),
        };
    },
};
const filtered = streams.guarded("out", O);
const closing = library.hidden("-closing", "Z");

const buffered_output: Entry = .{
    .name = "java/io/BufferedOutputStream",
    .super = filter_name,
    .fields = &.{ kept_bytes, kept_count },
    .methods = methods: {
        const its = Of("java/io/BufferedOutputStream");
        const load = its.load;
        const set = its.set;
        const own = its.own;
        const flush = [_]Op{ a(0), own("-flush", "()V") };
        const to = [_]Op{ a(0), take(filter_name, filtered) };
        const write_all = virtual(streams.output_name, "write", bytes_range);
        break :methods &.{
            code("<init>", "(" ++ O ++ ")V", flat(.{ a(0), a(1), eight_k, special("java/io/BufferedOutputStream", "<init>", "(" ++ O ++ "I)V"), @"return" })),
            code("<init>", "(" ++ O ++ "I)V", flat(.{ a(0), a(1), special(filter_name, "<init>", "(" ++ O ++ ")V"), i(2), branch(ifgt, 0), throw(illegal, "Buffer size <= 0"), target(0), set(kept_bytes, [_]Op{ i(2), newarray, slot(8) }), @"return" })),
            private("-flush", "()V", flat(.{ load(kept_count), branch(ifle, 0), to, load(kept_bytes), iconst_0, load(kept_count), write_all, set(kept_count, iconst_0), target(0), @"return" })),
            code("write", "(I)V", flat(.{
                load(kept_count), load(kept_bytes), arraylength, branch(if_icmplt, 0), flush,   target(0),
                load(kept_bytes), load(kept_count), i(1),        i2b,                  bastore, set(kept_count, flat(.{ load(kept_count), iconst_1, iadd })),
                @"return",
            })),
            code("write", bytes_range, flat(.{
                i(3),             load(kept_bytes),                                         arraylength,          branch(if_icmplt, 0), flush,
                to,               a(1),                                                     i(2),                 i(3),                 write_all,
                @"return",        target(0),                                                i(3),                 load(kept_bytes),     arraylength,
                load(kept_count), isub,                                                     branch(if_icmple, 1), flush,                target(1),
                a(1),             i(2),                                                     load(kept_bytes),     load(kept_count),     i(3),
                copy,             set(kept_count, flat(.{ load(kept_count), i(3), iadd })), @"return",
            })),
            code("flush", "()V", flat(.{ flush, to, flush_output, @"return" })),
        };
    },
};
const kept_bytes = streams.guarded("buf", "[B");
const kept_count = streams.guarded("count", "I");

/// How a `PrintStream` writes a text: only the text, it and the end of a line,
/// or it and the exception of Java if it is null.
const just = iconst_0;
const as_line = iconst_1;
const not_null = iconst_2;

pub const print_stream: Entry = .{
    .name = stream_name,
    .super = filter_name,
    .fields = &.{ how, flushes, trouble, exact },
    .interfaces = &.{ "java/lang/Appendable", "java/io/Closeable" },
    .methods = methods: {
        const its = Of(stream_name);
        const load = its.load;
        const set = its.set;
        const own = its.own;
        const to = [_]Op{ a(0), take(filter_name, filtered) };
        const all = "(" ++ O ++ "Z" ++ C ++ ")V";
        const whole = needed(1, "buf") ++ [_]Op{ a(0), a(1), iconst_0, a(1), arraylength, own("write", bytes_range), @"return" };
        var methods: []const Method = &([_]Method{
            code("<init>", "(" ++ O ++ ")V", &.{ a(0), a(1), iconst_0, special(stream_name, "<init>", "(" ++ O ++ "Z)V"), @"return" }),
            code("<init>", "(" ++ O ++ "Z)V", &.{ a(0), a(1), i(2), utf_8, special(stream_name, "<init>", all), @"return" }),
            code("<init>", "(" ++ O ++ "Z" ++ S ++ ")V", flat(.{
                a(1),                          @as(Op, .{ .string = "Null output stream" }), there,     pop,
                a(0),                          a(1),                                         i(2),      a(3),
                library.charsetOf("ofStream"), special(stream_name, "<init>", all),          @"return",
            })),
            code("<init>", all, flat(.{
                a(3),                                                     @as(Op, .{ .string = "charset" }),                                                 there,                                            pop,
                a(1),                                                     @as(Op, .{ .string = "Null output stream" }),                                      there,                                            pop,
                a(0),                                                     a(1),                                                                              special(filter_name, "<init>", "(" ++ O ++ ")V"), set(flushes, i(2)),
                set(how, new(ordinary_name, "(" ++ C ++ ")V", &.{a(3)})), set(exact, [_]Op{ a(0), static(stream_name, "-exact", "(Ljava/lang/Object;)Z") }), @"return",
            })),
        } ++ filesOf(stream_name) ++ [_]Method{
            private("<init>", "(Z)V", flat(.{ a(0), aconst_null, special(filter_name, "<init>", "(" ++ O ++ ")V"), set(how, new(standard_name, "(Z)V", &.{i(1)})), set(exact, iconst_1), @"return" })),
            .{ .flags = acc.public | acc.static, .name = "-standard", .descriptor = "(Z)" ++ P, .body = .{ .code = new(stream_name, "(Z)V", &.{i(0)}) ++ [_]Op{areturn} } },
            native("-exact", "(Ljava/lang/Object;)Z", "zjar_is_print_stream"),
            // With the end of a line or without.
            native("-write", "(Z" ++ S ++ "Z)V", "zjar_write"),
            // False if it is closed, which is an error.
            code("-open", "()Z", flat(.{ to, branch(ifnull, 0), iconst_1, ireturn, target(0), set(trouble, iconst_1), iconst_0, ireturn })),
            code("-flush", "()V", flat(.{ to, flush_output, @"return" })),
            code("write", "(I)V", flat(.{ load(how), a(0), i(1), virtual(target_name, "-write", "(" ++ P ++ "I)V"), @"return" })),
            code("write", bytes_range, flat(.{ load(how), a(0), a(1), i(2), i(3), virtual(target_name, "-write", "(" ++ P ++ "[BII)V"), @"return" })),
            code("write", "([B)V", whole),
            code("writeBytes", "([B)V", whole),
            code("flush", "()V", flat(.{ load(how), a(0), virtual(target_name, "-flush", "(" ++ P ++ ")V"), @"return" })),
            code("close", "()V", flat(.{ load(how), a(0), virtual(target_name, "-close", "(" ++ P ++ ")V"), @"return" })),
            code("checkError", "()Z", flat(.{ load(how), a(0), virtual(target_name, "-error", "(" ++ P ++ ")Z"), ireturn })),
            code("println", "()V", flat(.{ load(how), a(0), @as(Op, .{ .string = "" }), as_line, write_text, @"return" })),
            code("append", "(" ++ CS ++ ")" ++ P, &.{ a(0), a(1), valueOf("Ljava/lang/Object;"), own("print", "(" ++ S ++ ")V"), a(0), areturn }),
            code("append", "(" ++ CS ++ "II)" ++ P, &.{
                a(1), branch(ifnonnull, 0), .{ .string = "null" }, astore(1), target(0), a(0), a(1), i(2), i(3), .{ .interface = .{ .class = "java/lang/CharSequence", .name = "subSequence", .descriptor = "(II)" ++ CS } }, own("append", "(" ++ CS ++ ")" ++ P), areturn,
            }),
            code("append", "(C)" ++ P, &.{ a(0), i(1), own("print", "(C)V"), a(0), areturn }),
        } ++ marks(stream_name) ++ library.appendable(stream_name) ++ formatter.formats(stream_name, &(load(how) ++ [_]Op{ a(0), virtual(target_name, "-open", "(" ++ P ++ ")Z") }), &.{}));
        for (printed) |of| {
            const is_chars = of[0] == '[';
            const is_text = std.mem.eql(u8, of, S);
            const text = [_]Op{arrays.get(of[0], 1)} ++ if (is_chars or is_text) [_]Op{} else [_]Op{valueOf(of)};
            const write = if (is_chars) write_chars else write_text;
            methods = methods ++ [_]Method{
                code("print", "(" ++ of ++ ")V", flat(.{ load(how), a(0), text, if (std.mem.eql(u8, of, "Ljava/lang/Object;")) not_null else just, write, @"return" })),
                // Java writes the text and the end of the line at once, unless a
                // class can have its own `print`.
                code("println", "(" ++ of ++ ")V", flat(.{
                    load(exact), branch(ifeq, 0), load(how),                    a(0),      text, as_line,                    write,   @"return",
                    target(0),   a(0),            printedLine(of, stream_name), load(how), a(0), @as(Op, .{ .string = "" }), as_line, write_text,
                    @"return",
                })),
            };
        }
        break :methods methods;
    },
};
const how = library.hidden("-how", T);
const exact = library.hidden("-exact", "Z");
const write_text = virtual(target_name, "-text", "(" ++ P ++ S ++ "I)V");
const write_chars = virtual(target_name, "-text", "(" ++ P ++ "[CI)V");

const target_entry: Entry = .{
    .name = target_name,
    .flags = acc.super | acc.abstract,
    .methods = methods: {
        var methods: [9]Method = undefined;
        methods[0] = streams.constructor("()V", acc.public, &.{});
        for (methods[1..], [_][2][]const u8{ .{ "-text", "(" ++ P ++ S ++ "I)V" }, .{ "-text", "(" ++ P ++ "[CI)V" }, .{ "-write", "(" ++ P ++ "I)V" }, .{ "-write", "(" ++ P ++ "[BII)V" }, .{ "-flush", "(" ++ P ++ ")V" }, .{ "-close", "(" ++ P ++ ")V" }, .{ "-error", "(" ++ P ++ ")Z" }, .{ "-open", "(" ++ P ++ ")Z" } }) |*method, is_a| {
            method.* = .{ .name = is_a[0], .descriptor = is_a[1], .body = .abstract };
        }
        const final = methods;
        break :methods &final;
    },
};

const standard: Entry = .{
    .name = standard_name,
    .super = target_name,
    .flags = acc.super | acc.final,
    .fields = &.{is_error},
    .methods = methods: {
        const its = Of(standard_name);
        const load = its.load;
        const set = its.set;
        const is_closed = flat(.{ load(is_error), static(standard_name, "-is-closed", "(Z)Z") });
        const flush = flat(.{ load(is_error), static(standard_name, "-flush", "(Z)V") });
        const write = static(standard_name, "-write", "(Z[BII)V");
        break :methods &.{
            streams.constructorOf(target_name, "()V", "(Z)V", acc.public, &.{}, set(is_error, i(1))),
            code("-text", "(" ++ P ++ S ++ "I)V", flat(.{
                a(2),                                              branch(ifnonnull, 0), i(3), iconst_2,                                          branch(if_icmpne, 0),
                is_closed,                                         branch(ifne, 0),      a(2), static(standard_name, "-there", "(" ++ S ++ ")V"), target(0),
                load(is_error),                                    a(2),                 i(3), iconst_1,                                          iand,
                static(stream_name, "-write", "(Z" ++ S ++ "Z)V"), @"return",
            })),
            code("-text", "(" ++ P ++ "[CI)V", flat(.{
                is_closed, branch(ifne, 0), a(0), a(1),                       a(2), static(standard_name, "-chars", "([C)" ++ S),          i(3),      virtual(target_name, "-text", "(" ++ P ++ S ++ "I)V"), @"return",
                target(0), a(0),            a(1), @as(Op, .{ .string = "" }), just, virtual(target_name, "-text", "(" ++ P ++ S ++ "I)V"), @"return",
            })),
            code("-write", "(" ++ P ++ "I)V", flat(.{ load(is_error), i(2), static(standard_name, "-write", "(ZI)V"), @"return" })),
            // Java has a buffer of 128 bytes. It copies less than that to the buffer,
            // with the exceptions of `arraycopy`, and leaves more to the system.
            with(&.{"[B"}, code("-write", "(" ++ P ++ "[BII)V", flat(.{
                aconst_null, astore(5),            is_closed,          branch(ifeq, 0), load(is_error),       static(standard_name, "-lost", "(Z)V"), @"return",
                target(0),   i(4),                 bipush,             slot(127),       branch(if_icmpgt, 1), sipush,                                 slot(0),
                slot(128),   newarray,             slot(8),            astore(5),       a(2),                 i(3),                                   a(5),
                iconst_0,    i(4),                 copy,               load(is_error),  a(5),                 iconst_0,                               i(4),
                write,       @"return",            target(1),          flush,           a(2),                 branch(ifnonnull, 2),                   throwNew(null_pointer),
                target(2),   i(3),                 branch(iflt, 3),    i(3),            a(2),                 arraylength,                            i(4),
                isub,        branch(if_icmpgt, 3), load(is_error),     a(2),            i(3),                 i(4),                                   write,
                @"return",   target(3),            throwNew(no_index),
            }))),
            code("-flush", "(" ++ P ++ ")V", flat(.{ flush, @"return" })),
            code("-close", "(" ++ P ++ ")V", flat(.{ load(is_error), static(standard_name, "-close", "(Z)V"), @"return" })),
            code("-error", "(" ++ P ++ ")Z", flat(.{ load(is_error), static(standard_name, "-failed", "(Z)Z"), ireturn })),
            code("-open", "(" ++ P ++ ")Z", flat(.{ is_closed, branch(ifne, 0), iconst_1, ireturn, target(0), load(is_error), static(standard_name, "-lost", "(Z)V"), iconst_0, ireturn })),
            .{ .flags = acc.private | acc.static, .name = "-there", .descriptor = "(" ++ S ++ ")V", .body = .{ .native = .{ .fails = .{ .check = "zjar_is_null", .throw = "no_text" } } } },
            .{ .flags = acc.private | acc.static, .name = "-chars", .descriptor = "([C)" ++ S, .body = .{ .native = .{ .symbol = "zjar_string_of_chars", .fails = .{ .check = "zjar_is_null", .throw = "no_buffer" } } } },
            native("-write", "(ZI)V", "zjar_write_byte"),
            native("-write", "(Z[BII)V", "zjar_write_bytes"),
            native("-is-closed", "(Z)Z", "zjar_is_closed"),
            native("-lost", "(Z)V", "zjar_lost"),
            native("-flush", "(Z)V", "zjar_flush"),
            native("-close", "(Z)V", "zjar_close"),
            native("-failed", "(Z)Z", "zjar_output_failed"),
        };
    },
};
const is_error = library.hidden("-error", "Z");

/// It writes the text to a `BufferedWriter`, that one to an encoder, and the
/// encoder to the `PrintStream`, which can have its own `write`. So the encoder
/// has the stream only while it writes: otherwise they would keep each other.
const ordinary: Entry = .{
    .name = ordinary_name,
    .super = target_name,
    .flags = acc.super | acc.final,
    .fields = &.{ text_to, coder },
    .methods = methods: {
        const its = Of(ordinary_name);
        const load = its.load;
        const set = its.set;
        const failed = [_]Op{ a(1), iconst_1, put(stream_name, trouble) };
        const lend = flat(.{ load(coder), take(coder_name, lent), astore(4), load(coder), a(1), put(coder_name, lent) });
        const back = flat(.{ load(coder), a(4), put(coder_name, lent) });
        const open = [_]Op{ a(1), virtual(stream_name, "-open", "()Z"), branch(ifne, 0), @"return", target(0) };
        const to = [_]Op{ a(1), take(filter_name, filtered) };
        const flush = [_]Op{ a(1), virtual(stream_name, "-flush", "()V") };
        const flush_if = [_]Op{ a(1), take(stream_name, flushes), branch(ifeq, 1) } ++ flush;
        const end = flat(.{ target(1), @"return", handlerOf(0, 1, io_exception), pop, failed, @"return" });
        const given = [_]Op{ a(2), branch(ifnonnull, 2), i(3), iconst_2, branch(if_icmpeq, 2), .{ .string = "null" }, astore(2), target(2) };
        break :methods &.{
            streams.constructorOf(target_name, "()V", "(" ++ C ++ ")V", acc.public, &.{}, flat(.{ set(coder, new(coder_name, "(" ++ C ++ ")V", &.{a(1)})), set(text_to, new(buffered_name, "(" ++ W ++ ")V", &load(coder))) })),
            textOf(S, &given, lend, back, open, flush, failed),
            textOf("[C", &.{}, lend, back, open, flush, failed),
            code("-write", "(" ++ P ++ "I)V", flat(.{ open, to, i(2), virtual(streams.output_name, "write", "(I)V"), i(2), bipush, slot('\n'), branch(if_icmpne, 1), flush_if, end })),
            code("-write", "(" ++ P ++ "[BII)V", flat(.{ open, to, a(2), i(3), i(4), virtual(streams.output_name, "write", bytes_range), flush_if, end })),
            code("-flush", "(" ++ P ++ ")V", flat(.{ open, flush, end })),
            with(&.{ "Ljava/lang/Object;", "Ljava/lang/Object;", P }, code("-close", "(" ++ P ++ ")V", flat(.{
                aconst_null,                astore(2),                  aconst_null,                   astore(3), aconst_null,   astore(4),
                a(1),                       take(filter_name, closing), branch(ifeq, 0),               @"return", target(0),     a(1),
                iconst_1,                   put(filter_name, closing),  lend,                          target(1), load(text_to), close_writer,
                to,                         close_output,               target(2),                     back,      a(1),          aconst_null,
                put(filter_name, filtered), @"return",                  handlerOf(1, 2, io_exception), pop,       failed,        branch(goto, 2),
                handler(1, 2),              back,                       athrow,
            }))),
            code("-open", "(" ++ P ++ ")Z", &.{ a(1), virtual(stream_name, "-open", "()Z"), ireturn }),
            code("-error", "(" ++ P ++ ")Z", flat(.{
                to,        branch(ifnull, 0), a(1),                                      virtual(stream_name, "flush", "()V"),
                target(0), to,                is(stream_name),                           branch(ifeq, 1),
                to,        as(stream_name),   virtual(stream_name, "checkError", "()Z"), ireturn,
                target(1), a(1),              take(stream_name, trouble),                ireturn,
            })),
        };
    },
};
const text_to = library.hidden("-text", B);
const coder = library.hidden("-coder", K);

/// Writes a string or characters, and the end of a line if the number is 1.
fn textOf(comptime of: []const u8, comptime given: []const Op, comptime lend: []const Op, comptime back: []const Op, comptime open: anytype, comptime flush: anytype, comptime failed: anytype) Method {
    const load = Of(ordinary_name).load;
    const string = [_]Op{a(2)} ++ if (of[0] == '[') [_]Op{valueOf("[C")} else [_]Op{};
    return with(&.{P}, code("-text", "(" ++ P ++ of ++ "I)V", flat(.{
        aconst_null,                   astore(4),                               open,          given,                                                    lend,
        target(1),                     load(text_to),                           a(2),          virtual(streams.writer_name, "write", "(" ++ of ++ ")V"), i(3),
        iconst_1,                      branch(if_icmpne, 3),                    load(text_to), virtual(buffered_name, "newLine", "()V"),                 target(3),
        load(text_to),                 virtual(buffered_name, "-flush", "()V"), load(coder),   virtual(coder_name, "-flush", "()V"),                     a(1),
        take(stream_name, flushes),    branch(ifeq, 5),                         i(3),          iconst_1,                                                 branch(if_icmpeq, 4),
        string,                        bipush,                                  slot('\n'),    virtual(library.string, "indexOf", "(I)I"),               branch(iflt, 5),
        target(4),                     flush,                                   target(5),     back,                                                     @"return",
        handlerOf(1, 5, io_exception), pop,                                     failed,        back,                                                     @"return",
        handler(1, 5),                 back,                                    athrow,
    })));
}

const coder_entry: Entry = .{
    .name = coder_name,
    .super = encoding_name,
    .flags = acc.super | acc.final,
    .fields = &.{lent},
    .methods = &.{
        streams.constructorOf(encoding_name, "(" ++ C ++ "Z)V", "(" ++ C ++ ")V", acc.public, &.{ a(1), iconst_1 }, &.{}),
        code("-to", "()" ++ O, &[_]Op{ a(0), take(coder_name, lent), areturn }),
    },
};
const lent = library.hidden("-lent", P);
/// `lent` never holds the stream for longer than a call of it, so that it is
/// in no cycle.
pub const holds_nothing = coder_name;

/// Without those in library.zig: what is above others comes first.
pub const entries = [_]Entry{ encoding, buffered, string_writer, print_writer, buffered_output, target_entry, standard, coder_entry, ordinary };

fn Of(comptime name: []const u8) type {
    return struct {
        fn load(comptime field: classfile.Field) [2]Op {
            return .{ a(0), take(name, field) };
        }
        fn store(comptime field: classfile.Field) Op {
            return put(name, field);
        }
        fn set(comptime field: classfile.Field, comptime value: anytype) []const Op {
            return flat(.{ a(0), value, put(name, field) });
        }
        fn own(comptime method: []const u8, comptime descriptor: []const u8) Op {
            return virtual(name, method, descriptor);
        }
    };
}

/// Java's exceptions for an array in local 1, the start in local 2 and the count
/// in local 3. Has targets 0 and 1.
fn within(comptime there_is: []const Op, comptime array: u8) []const Op {
    return flat(.{ there_is, i(2), branch(iflt, 0), i(3), branch(iflt, 0), i(2), a(array), arraylength, i(3), isub, branch(if_icmple, 1), target(0), throwNew(no_index), target(1) });
}

pub fn throwNew(comptime class: []const u8) []const Op {
    return new(class, "()V", &.{}) ++ [_]Op{athrow};
}

pub fn missing(comptime number: u8, comptime message: []const u8) []const Op {
    return &.{ a(number), .{ .string = message }, static("java/util/Arrays", "-need", "(Ljava/lang/Object;" ++ S ++ ")V") };
}

pub fn handlerOf(comptime from: u8, comptime to: u8, comptime class: []const u8) Op {
    return .{ .handler = .{ .from = from, .to = to, .class = class } };
}

fn handler(comptime from: u8, comptime to: u8) Op {
    return handlerOf(from, to, "java/lang/Throwable");
}

fn is(comptime class: []const u8) Op {
    return .{ .class = .{ .opcode = 0xc1, .name = class } };
}

pub const utf_8: Op = .{ .field = .{ .opcode = 0xb2, .class = "java/nio/charset/StandardCharsets", .name = "UTF_8", .descriptor = C } };
const add_suppressed = virtual("java/lang/Throwable", "addSuppressed", "(" ++ throwable ++ ")V");
const get_chars = virtual(library.string, "getChars", "(II[CI)V");
const flush_output = virtual(streams.output_name, "flush", "()V");
const close_output = virtual(streams.output_name, "close", "()V");
const close_writer = virtual(streams.writer_name, "close", "()V");
const filter_name = "java/io/FilterOutputStream";
const CS = streams.CS;
const iconst_2: Op = .{ .byte = 0x05 };
const i2b: Op = .{ .byte = 0x91 };
const if_acmpeq = 0xa5;
const as = arrays.as;

const io_exception = streams.io_exception;
const illegal = streams.illegal;
const closed = streams.closed;
const needed = streams.needed;
const flat = streams.flat;
const new = streams.new;
const throw = streams.throw;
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
const lstore = streams.lstore;
const l = streams.l;
const there = streams.there;
const copy = streams.copy;
const smaller = streams.smaller;
const eight_k = streams.eight_k;
const a = streams.a;
const i = streams.i;
const istore = streams.istore;
const astore = streams.astore;
const branch = streams.branch;
const target = streams.target;
const aconst_null = streams.aconst_null;
const iconst_0 = streams.iconst_0;
const iconst_1 = streams.iconst_1;
const lconst_0 = streams.lconst_0;
const bipush = streams.bipush;
const sipush = streams.sipush;
const baload = streams.baload;
const bastore = streams.bastore;
const castore = streams.castore;
const pop = streams.pop;
const dup = streams.dup;
const iadd = streams.iadd;
const isub = streams.isub;
const lshr = streams.lshr;
const i2c = streams.i2c;
const iand = streams.iand;
const ior = streams.ior;
const iinc = streams.iinc;
const by_1 = streams.by_1;
const l2i = streams.l2i;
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
const ifgt = streams.ifgt;
const ifle = streams.ifle;
const if_icmpeq = streams.if_icmpeq;
const if_icmpne = streams.if_icmpne;
const if_icmplt = streams.if_icmplt;
const if_icmpge = streams.if_icmpge;
const if_icmpgt = streams.if_icmpgt;
const if_icmple = streams.if_icmple;
const goto = streams.goto;
const ifnull = streams.ifnull;
const ifnonnull = streams.ifnonnull;

/// The constructors with a file or its name. The charset is found, or refused,
/// before there is a file.
fn filesOf(comptime name: []const u8) [6]Method {
    const last = special(name, "<init>", "(" ++ O ++ "Z" ++ C ++ ")V");
    var methods: []const Method = &.{};
    for ([_][]const u8{ S, "Ljava/io/File;" }) |of| {
        const made = fileOf(of);
        methods = methods ++ [_]Method{
            code("<init>", "(" ++ of ++ ")V", flat(.{ a(0), made, iconst_0, utf_8, last, @"return" })),
            with(&.{C}, code("<init>", "(" ++ of ++ S ++ ")V", flat(.{ a(2), library.charsetOf("ofStream"), astore(3), a(0), made, iconst_0, a(3), last, @"return" }))),
            code("<init>", "(" ++ of ++ C ++ ")V", flat(.{ a(2), @as(Op, .{ .string = "charset" }), there, pop, a(0), made, iconst_0, a(2), last, @"return" })),
        };
    }
    return methods[0..6].*;
}

/// A new stream for the file that is the first argument.
pub fn fileOf(comptime descriptor: []const u8) []const Op {
    return new("java/io/FileOutputStream", "(" ++ descriptor ++ ")V", &.{a(1)});
}
