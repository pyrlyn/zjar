//! The classes of `java/io` that read bytes or characters, those that write
//! bytes to an array, and `System.in`. The others that write are in
//! writers.zig. What reads the standard input and decodes characters is C, in
//! runtime.c. The rest is bytecode. The calls of the methods that a program can
//! override are those that Java makes.

pub const arrays = @import("arrays.zig");
const acc = classfile.acc;
const classfile = @import("classfile.zig");
const library = @import("library.zig");
const Entry = library.Entry;
const Method = library.Method;
const Op = library.Op;

const input_name = "java/io/InputStream";
pub const output_name = "java/io/OutputStream";
const filter_name = "java/io/FilterInputStream";
const buffered_name = "java/io/BufferedInputStream";
const descriptor_name = "Ljava/io/FileDescriptor;";
const bytes_name = "java/io/ByteArrayOutputStream";
const from_bytes_name = "java/io/ByteArrayInputStream";
const reader_name = "java/io/Reader";
const decoding_name = "java/io/InputStreamReader";
const lines_name = "java/io/BufferedReader";
const from_string_name = "java/io/StringReader";
pub const writer_name = "java/io/Writer";
const system_name = "java/lang/System$-in";
const resource_name = "sun/net/www/protocol/jar/JarURLConnection$JarURLInputStream";
pub const io_exception = "java/io/IOException";
pub const illegal = "java/lang/IllegalArgumentException";
const I = "L" ++ input_name ++ ";";
pub const O = "L" ++ output_name ++ ";";
pub const S = "Ljava/lang/String;";
const R = "L" ++ reader_name ++ ";";
pub const C = "Ljava/nio/charset/Charset;";
/// library/java/io/NullStreams.java
const null_streams = "java/io/NullStreams";
const range = "([BII)I";
const char_range = "([CII)I";

const interfaces: []const []const u8 = &.{"java/io/Closeable"};
const abstract_flags = acc.public | acc.super | acc.abstract;

pub const output: Entry = .{ .name = output_name, .interfaces = &.{ "java/io/Closeable", "java/io/Flushable" }, .flags = abstract_flags, .methods = &.{
    constructor("()V", acc.public, &.{}),
    .{ .flags = acc.public | acc.static, .name = "nullOutputStream", .descriptor = "()Ljava/io/OutputStream;", .body = .{ .code = &.{ static(null_streams, "output", "()Ljava/io/OutputStream;"), areturn } } },
    .{ .name = "write", .descriptor = "(I)V", .body = .abstract },
    code("write", "([B)V", needed(1, "b") ++ [_]Op{ a(0), a(1), iconst_0, a(1), arraylength, virtual(output_name, "write", "([BII)V"), @"return" }),
    with(&.{"I"}, code("write", "([BII)V", needed(1, "b") ++ [_]Op{
        i(2),                                  i(3),            a(1),
        arraylength,                           check,           pop,
        iconst_0,                              istore(4),       target(0),
        i(4),                                  i(3),            branch(if_icmpge, 1),
        a(0),                                  a(1),            i(2),
        i(4),                                  iadd,            baload,
        virtual(output_name, "write", "(I)V"), iinc,            slot(4),
        by_1,                                  branch(goto, 0), target(1),
        @"return",
    })),
    code("flush", "()V", &.{@"return"}),
    code("close", "()V", &.{@"return"}),
} };

const input: Entry = .{
    .name = input_name,
    .interfaces = interfaces,
    .flags = abstract_flags,
    .methods = &.{
        constructor("()V", acc.public, &.{}),
        .{ .flags = acc.public | acc.static, .name = "nullInputStream", .descriptor = "()Ljava/io/InputStream;", .body = .{ .code = &.{ static(null_streams, "input", "()Ljava/io/InputStream;"), areturn } } },
        .{ .name = "read", .descriptor = "()I", .body = .abstract },
        code("read", "([B)I", read_all_of_it),
        // The first byte can fail. Another one that does only ends the count.
        with(&.{ "I", "I" }, code("read", range, needed(1, "b") ++ [_]Op{
            i(2),                 i(3),            a(1),
            arraylength,          check,           pop,
            iconst_0,             istore(4),       iconst_0,
            istore(5),            i(3),            branch(ifne, 0),
            iconst_0,             ireturn,         target(0),
            a(0),                 read_one,        istore(4),
            i(4),                 iconst_m1,       branch(if_icmpne, 1),
            iconst_m1,            ireturn,         target(1),
            a(1),                 i(2),            i(4),
            bastore,              iconst_1,        istore(5),
            target(2),            i(5),            i(3),
            branch(if_icmpge, 4), a(0),            read_one,
            istore(4),            i(4),            iconst_m1,
            branch(if_icmpeq, 4), a(1),            i(2),
            i(5),                 iadd,            i(4),
            bastore,              iinc,            slot(5),
            by_1,                 branch(goto, 2), target(4),
            i(5),                 ireturn,         .{ .handler = .{ .from = 2, .to = 4, .class = io_exception } },
            pop,                  i(5),            ireturn,
        })),
        code("readAllBytes", "()[B", flat(.{ a(0), largest, virtual(input_name, "readNBytes", "(I)[B"), areturn })),
        code("readNBytes", "(I)[B", [_]Op{ i(1), branch(ifge, 0) } ++ throw(illegal, "len < 0") ++ [_]Op{ target(0), a(0), i(1), static(input_name, "-read", "(" ++ I ++ "I)[B"), areturn }),
        // The locals: what was read, a part of it, the last count, the size of the
        // part.
        with(&.{ "L" ++ bytes_name ++ ";", "[B", "I", "I" }, .{ .flags = acc.private | acc.static, .name = "-read", .descriptor = "(" ++ I ++ "I)[B", .body = .{ .code = flat(.{
            new(bytes_name, "()V", &.{}),               astore(2),                               aconst_null,     astore(3),
            iconst_0,                                   istore(4),                               iconst_0,        istore(5),
            target(0),                                  i(1),                                    eight_k,         smaller,
            newarray,                                   byte,                                    astore(3),       iconst_0,
            istore(5),                                  target(1),                               a(0),            a(3),
            i(5),                                       a(3),                                    arraylength,     i(5),
            isub,                                       i(1),                                    smaller,         virtual(input_name, "read", range),
            istore(4),                                  i(4),                                    branch(ifle, 2), i(5),
            i(4),                                       iadd,                                    istore(5),       i(1),
            i(4),                                       isub,                                    istore(1),       branch(goto, 1),
            target(2),                                  a(2),                                    a(3),            iconst_0,
            i(5),                                       virtual(bytes_name, "write", "([BII)V"), i(4),            branch(iflt, 3),
            i(1),                                       branch(ifgt, 0),                         target(3),       a(2),
            virtual(bytes_name, "toByteArray", "()[B"), areturn,
        }) } }),
        with(&.{ "I", "I" }, code("readNBytes", range, needed(1, "b") ++ [_]Op{
            i(2),            i(3),                               a(1),
            arraylength,     check,                              pop,
            iconst_0,        istore(4),                          iconst_0,
            istore(5),       target(0),                          i(4),
            i(3),            branch(if_icmpge, 1),               a(0),
            a(1),            i(2),                               i(4),
            iadd,            i(3),                               i(4),
            isub,            virtual(input_name, "read", range), istore(5),
            i(5),            branch(iflt, 1),                    i(4),
            i(5),            iadd,                               istore(4),
            branch(goto, 0), target(1),                          i(4),
            ireturn,
        })),
        // The locals: what is left, the buffer, the last count.
        with(&.{ "J", "[B", "I" }, code("skip", "(J)J", flat(.{
            l(1),            lstore(3),       aconst_null,
            astore(5),       iconst_0,        istore(6),
            l(1),            lconst_0,        lcmp,
            branch(ifgt, 0), lconst_0,        lreturn,
            target(0),       two_k,           i2l,
            l(3),            smaller_long,    l2i,
            newarray,        byte,            astore(5),
            target(1),       l(3),            lconst_0,
            lcmp,            branch(ifle, 2), a(0),
            a(5),            iconst_0,        a(5),
            arraylength,     i2l,             l(3),
            smaller_long,    l2i,             virtual(input_name, "read", range),
            istore(6),       i(6),            branch(iflt, 2),
            l(3),            i(6),            i2l,
            lsub,            lstore(3),       branch(goto, 1),
            target(2),       l(1),            l(3),
            lsub,            lreturn,
        }))),
        with(&.{"J"}, code("skipNBytes", "(J)V", [_]Op{
            lconst_0,        lstore(3),            target(0),
            l(1),            lconst_0,             lcmp,
            branch(ifgt, 1), @"return",            target(1),
            a(0),            l(1),                 virtual(input_name, "skip", "(J)J"),
            lstore(3),       l(3),                 lconst_0,
            lcmp,            branch(ifeq, 2),      l(3),
            lconst_0,        lcmp,                 branch(iflt, 3),
            l(3),            l(1),                 lcmp,
            branch(ifgt, 3), l(1),                 l(3),
            lsub,            lstore(1),            branch(goto, 0),
            target(2),       a(0),                 read_one,
            iconst_m1,       branch(if_icmpeq, 4), l(1),
            lconst_1,        lsub,                 lstore(1),
            branch(goto, 0), target(4),
        } ++ new("java/io/EOFException", "()V", &.{}) ++ [_]Op{ athrow, target(3) } ++ throw(io_exception, "Unable to skip exactly"))),
        code("available", "()I", &.{ iconst_0, ireturn }),
        code("close", "()V", &.{@"return"}),
        code("mark", "(I)V", &.{@"return"}),
        code("reset", "()V", throw(io_exception, "mark/reset not supported")),
        code("markSupported", "()Z", &.{ iconst_0, ireturn }),
        with(&.{ "J", "[B", "I" }, code("transferTo", "(" ++ O ++ ")J", flat(.{
            a(1),      @as(Op, .{ .string = "out" }),            there,
            pop,       lconst_0,                                 lstore(2),
            eight_k,   newarray,                                 byte,
            astore(4), iconst_0,                                 istore(5),
            target(0), a(0),                                     a(4),
            iconst_0,  eight_k,                                  virtual(input_name, "read", range),
            istore(5), i(5),                                     branch(iflt, 1),
            a(1),      a(4),                                     iconst_0,
            i(5),      virtual(output_name, "write", "([BII)V"), l(2),
            i(5),      i2l,                                      ladd,
            lstore(2), branch(goto, 0),                          target(1),
            l(2),      lreturn,
        }))),
    },
};

const filter: Entry = .{ .name = filter_name, .super = input_name, .fields = &.{of_filter}, .methods = &.{
    constructorOf(input_name, "()V", "(" ++ I ++ ")V", acc.protected, &.{}, &.{ a(0), a(1), put(filter_name, of_filter) }),
    code("read", "()I", flat(.{ in, read_one, ireturn })),
    code("read", "([B)I", read_all_of_it),
    code("read", range, flat(.{ in, a(1), i(2), i(3), virtual(input_name, "read", range), ireturn })),
    code("skip", "(J)J", flat(.{ in, l(1), virtual(input_name, "skip", "(J)J"), lreturn })),
    code("available", "()I", flat(.{ in, available, ireturn })),
    code("close", "()V", flat(.{ in, virtual(input_name, "close", "()V"), @"return" })),
    code("mark", "(I)V", flat(.{ in, i(1), virtual(input_name, "mark", "(I)V"), @"return" })),
    code("reset", "()V", flat(.{ in, virtual(input_name, "reset", "()V"), @"return" })),
    code("markSupported", "()Z", flat(.{ in, virtual(input_name, "markSupported", "()Z"), ireturn })),
} };
const of_filter = guarded("in", I);
const in = [_]Op{ a(0), take(filter_name, of_filter) };

const buf = guarded("buf", "[B");
const count = guarded("count", "I");
const pos = guarded("pos", "I");
const mark = guarded("mark", "I");
const mark_at = guarded("markpos", "I");
const mark_limit = guarded("marklimit", "I");

const buffered: Entry = .{
    .name = buffered_name,
    .super = filter_name,
    .fields = &.{ buf, count, pos, mark_at, mark_limit },
    .methods = methods: {
        const its = struct {
            fn load(comptime field: classfile.Field) [2]Op {
                return .{ a(0), take(buffered_name, field) };
            }
            fn store(comptime field: classfile.Field) Op {
                return put(buffered_name, field);
            }
        };
        const load = its.load;
        const store = its.store;
        const filled = flat(.{ load(count), load(pos), isub });
        const stream = [_]Op{ a(0), virtual(buffered_name, "-in", "()" ++ I) };
        const buffer = [_]Op{ a(0), virtual(buffered_name, "-buffer", "()[B") };
        const fill = [_]Op{ a(0), virtual(buffered_name, "-fill", "()V") };
        break :methods &.{
            code("<init>", "(" ++ I ++ ")V", flat(.{ a(0), a(1), eight_k, special(buffered_name, "<init>", "(" ++ I ++ "I)V"), @"return" })),
            .{ .name = "<init>", .descriptor = "(" ++ I ++ "I)V", .body = .{ .code = flat(.{ a(0), a(1), special(filter_name, "<init>", "(" ++ I ++ ")V"), a(0), iconst_m1, store(mark_at), i(2), branch(ifgt, 0), throw(illegal, "Buffer size <= 0"), target(0), a(0), i(2), newarray, byte, store(buf), @"return" }) } },
            private("-in", "()" ++ I, flat(.{ in, branch(ifnonnull, 0), throw(io_exception, closed), target(0), in, areturn })),
            private("-buffer", "()[B", flat(.{ load(buf), branch(ifnonnull, 0), throw(io_exception, closed), target(0), load(buf), areturn })),
            // Reads more when all is read, and keeps what comes after the mark.
            with(&.{ "[B", "I" }, private("-fill", "()V", flat(.{
                buffer,          astore(1),                          iconst_0,             istore(2),
                load(mark_at),   branch(ifge, 0),                    a(0),                 iconst_0,
                store(pos),      branch(goto, 3),                    target(0),            load(pos),
                a(1),            arraylength,                        branch(if_icmplt, 3), load(mark_at),
                branch(ifle, 1), load(pos),                          load(mark_at),        isub,
                istore(2),       a(1),                               load(mark_at),        a(1),
                iconst_0,        i(2),                               copy,                 a(0),
                i(2),            store(pos),                         a(0),                 iconst_0,
                store(mark_at),  branch(goto, 3),                    target(1),            a(1),
                arraylength,     load(mark_limit),                   branch(if_icmplt, 2), a(0),
                iconst_m1,       store(mark_at),                     a(0),                 iconst_0,
                store(pos),      branch(goto, 3),                    target(2),            a(1),
                // Twice as much, but not more than the mark needs.
                load(pos),       i2l,                                iconst_2,             i2l,
                lmul,            load(mark_limit),                   i2l,                  smaller_long,
                l2i,             copy_of,                            astore(1),            a(0),
                a(1),            store(buf),                         target(3),            a(0),
                load(pos),       store(count),                       stream,               a(1),
                load(pos),       a(1),                               arraylength,          load(pos),
                isub,            virtual(input_name, "read", range), istore(2),            i(2),
                branch(ifle, 4), a(0),                               i(2),                 load(pos),
                iadd,            store(count),                       target(4),            @"return",
            }))),
            code("read", "()I", flat(.{ load(pos), load(count), branch(if_icmplt, 0), fill, load(pos), load(count), branch(if_icmplt, 0), iconst_m1, ireturn, target(0), buffer, next, ireturn })),
            // What the buffer has, or one read of the stream.
            with(&.{"I"}, private("-read", range, flat(.{
                filled,        istore(4),       i(4),                               branch(ifgt, 1),
                i(3),          buffer,          arraylength,                        branch(if_icmplt, 0),
                load(mark_at), branch(ifge, 0), stream,                             a(1),
                i(2),          i(3),            virtual(input_name, "read", range), ireturn,
                target(0),     fill,            filled,                             istore(4),
                i(4),          branch(ifgt, 1), iconst_m1,                          ireturn,
                target(1),     i(4),            i(3),                               smaller,
                istore(4),     buffer,          load(pos),                          a(1),
                i(2),          i(4),            copy,                               a(0),
                load(pos),     i(4),            iadd,                               store(pos),
                i(4),          ireturn,
            }))),
            // Until there is enough, or no more without a wait.
            with(&.{ "I", "I" }, code("read", range, flat(.{
                buffer,               pop,             iconst_0,                                                istore(4),
                iconst_0,             istore(5),       needed(1, "b"),                                          i(2),
                i(3),                 ior,             i(2),                                                    i(3),
                iadd,                 ior,             a(1),                                                    arraylength,
                i(2),                 i(3),            iadd,                                                    isub,
                ior,                  branch(ifge, 0), new("java/lang/IndexOutOfBoundsException", "()V", &.{}), athrow,
                target(0),            i(3),            branch(ifne, 1),                                         iconst_0,
                ireturn,              target(1),       a(0),                                                    a(1),
                i(2),                 i(4),            iadd,                                                    i(3),
                i(4),                 isub,            virtual(buffered_name, "-read", range),                  istore(5),
                i(5),                 branch(ifgt, 3), i(4),                                                    branch(ifne, 2),
                i(5),                 ireturn,         target(2),                                               i(4),
                ireturn,              target(3),       i(4),                                                    i(5),
                iadd,                 istore(4),       i(4),                                                    i(3),
                branch(if_icmpge, 2), in,              branch(ifnull, 1),                                       in,
                available,            branch(ifle, 2), branch(goto, 1),
            }))),
            with(&.{"J"}, code("skip", "(J)J", flat(.{
                buffer,          pop,             lconst_0,                            lstore(3),
                l(1),            lconst_0,        lcmp,                                branch(ifgt, 0),
                lconst_0,        lreturn,         target(0),                           filled,
                i2l,             lstore(3),       l(3),                                lconst_0,
                lcmp,            branch(ifgt, 2), load(mark_at),                       branch(ifge, 1),
                stream,          l(1),            virtual(input_name, "skip", "(J)J"), lreturn,
                target(1),       fill,            filled,                              i2l,
                lstore(3),       l(3),            lconst_0,                            lcmp,
                branch(ifgt, 2), lconst_0,        lreturn,                             target(2),
                l(3),            l(1),            smaller_long,                        lstore(3),
                a(0),            load(pos),       l(3),                                l2i,
                iadd,            store(pos),      l(3),                                lreturn,
            }))),
            // As in Java, which gets the largest `int` too if the stream says less
            // than 0.
            with(&.{"I"}, code("available", "()I", flat(.{ stream, available, istore(1), filled, largest, i(1), isub, branch(if_icmpgt, 0), filled, i(1), iadd, ireturn, target(0), largest, ireturn }))),
            code("mark", "(I)V", flat(.{ a(0), i(1), store(mark_limit), a(0), load(pos), store(mark_at), @"return" })),
            code("reset", "()V", flat(.{ buffer, pop, load(mark_at), branch(ifge, 0), throw(io_exception, "Resetting to invalid mark"), target(0), a(0), load(mark_at), store(pos), @"return" })),
            code("markSupported", "()Z", &.{ iconst_1, ireturn }),
            with(&.{I}, code("close", "()V", flat(.{ in, astore(1), a(0), aconst_null, store(buf), a(0), aconst_null, put(filter_name, of_filter), a(1), branch(ifnull, 0), a(1), virtual(input_name, "close", "()V"), target(0), @"return" }))),
        };
    },
};
pub const closed = "Stream closed";
/// The next byte of the buffer on the stack, for a class with `pos`.
const next = [_]Op{ a(0), dup, take(buffered_name, pos), dup_x1, iconst_1, iadd, put(buffered_name, pos), baload, sipush, slot(0), slot(255), iand };

const from_bytes: Entry = .{
    .name = from_bytes_name,
    .super = input_name,
    .fields = &.{ buf, pos, mark, count },
    .methods = methods: {
        const its = struct {
            fn load(comptime field: classfile.Field) [2]Op {
                return .{ a(0), take(from_bytes_name, field) };
            }
            fn store(comptime field: classfile.Field) Op {
                return put(from_bytes_name, field);
            }
        };
        const load = its.load;
        const store = its.store;
        const left = flat(.{ load(count), load(pos), isub });
        break :methods &.{
            constructorOf(input_name, "()V", "([B)V", acc.public, &.{}, flat(.{ a(0), a(1), store(buf), needed(1, "buf"), a(0), a(1), arraylength, store(count) })),
            constructorOf(input_name, "()V", "([BII)V", acc.public, &.{}, flat(.{ a(0), a(1), store(buf), a(0), i(2), store(pos), needed(1, "buf"), a(0), i(2), i(3), iadd, a(1), arraylength, smaller, store(count), a(0), i(2), store(mark) })),
            code("read", "()I", flat(.{ load(pos), load(count), branch(if_icmplt, 0), iconst_m1, ireturn, target(0), load(buf), a(0), dup, take(from_bytes_name, pos), dup_x1, iconst_1, iadd, store(pos), baload, sipush, slot(0), slot(255), iand, ireturn })),
            code("read", range, flat(.{
                needed(1, "b"), i(2),                 i(3),            a(1),     arraylength, check,     pop,       load(pos),
                load(count),    branch(if_icmplt, 0), iconst_m1,       ireturn,  target(0),   left,      i(3),      smaller,
                istore(3),      i(3),                 branch(ifgt, 1), iconst_0, ireturn,     target(1), load(buf), load(pos),
                a(1),           i(2),                 i(3),            copy,     a(0),        load(pos), i(3),      iadd,
                store(pos),     i(3),                 ireturn,
            })),
            with(&.{"[B"}, code("readAllBytes", "()[B", flat(.{ load(buf), load(pos), load(count), copy_part, astore(1), a(0), load(count), store(pos), a(1), areturn }))),
            with(&.{"I"}, code("readNBytes", range, &.{ a(0), a(1), i(2), i(3), virtual(from_bytes_name, "read", range), istore(4), i(4), iconst_m1, branch(if_icmpne, 0), iconst_0, ireturn, target(0), i(4), ireturn })),
            // Not more than 128 KiB at a time. The locals: how much, what is left
            // of it, one part.
            with(&.{ "I", "I", "I" }, code("transferTo", "(" ++ O ++ ")J", flat(.{
                left,                                     istore(2),       i(2),       istore(3),       iconst_0,  istore(4),  target(0),
                i(3),                                     branch(ifle, 1), i(3),       iconst_2,        bipush,    slot(16),   ishl,
                smaller,                                  istore(4),       needed_out, a(1),            load(buf), load(pos),  i(4),
                virtual(output_name, "write", "([BII)V"), a(0),            load(pos),  i(4),            iadd,      store(pos), i(3),
                i(4),                                     isub,            istore(3),  branch(goto, 0), target(1), i(2),       i2l,
                lreturn,
            }))),
            with(&.{"J"}, code("skip", "(J)J", flat(.{ left, i2l, l(1), lconst_0, larger_long, smaller_long, lstore(3), a(0), load(pos), l(3), l2i, iadd, store(pos), l(3), lreturn }))),
            code("available", "()I", flat(.{ left, ireturn })),
            code("markSupported", "()Z", &.{ iconst_1, ireturn }),
            code("mark", "(I)V", flat(.{ a(0), load(pos), store(mark), @"return" })),
            code("reset", "()V", flat(.{ a(0), load(mark), store(pos), @"return" })),
            code("close", "()V", &.{@"return"}),
        };
    },
};

const to_bytes: Entry = .{
    .name = bytes_name,
    .super = output_name,
    .fields = &.{ buf, count },
    .methods = methods: {
        const its = struct {
            fn load(comptime field: classfile.Field) [2]Op {
                return .{ a(0), take(bytes_name, field) };
            }
            fn store(comptime field: classfile.Field) Op {
                return put(bytes_name, field);
            }
        };
        const load = its.load;
        const store = its.store;
        break :methods &.{
            code("<init>", "()V", &.{ a(0), bipush, slot(32), special(bytes_name, "<init>", "(I)V"), @"return" }),
            code("<init>", "(I)V", flat(.{
                a(0),      special(output_name, "<init>", "()V"), i(1), branch(ifge, 0), new(illegal, "(" ++ S ++ ")V", &.{ i(1), .{ .text = .{ .recipe = "Negative initial size: \x01", .takes = "(I" } } }), athrow,
                target(0), a(0),                                  i(1), newarray,        byte,                                                                                                                 store(buf),
                @"return",
            })),
            // Makes room for so many more bytes.
            private("-room", "(I)V", flat(.{
                load(count), i2l,             i(1),         i2l,       ladd,      load(buf),   arraylength, i2l,
                lcmp,        branch(ifle, 0), a(0),         load(buf), load(buf), arraylength, i2l,         iconst_2,
                i2l,         lmul,            load(count),  i2l,       i(1),      i2l,         ladd,        larger_long,
                largest,     i2l,             smaller_long, l2i,       copy_of,   store(buf),  target(0),   @"return",
            })),
            code("write", "(I)V", flat(.{ a(0), iconst_1, virtual(bytes_name, "-room", "(I)V"), load(buf), load(count), i(1), bastore, a(0), load(count), iconst_1, iadd, store(count), @"return" })),
            code("write", "([BII)V", flat(.{ needed(1, "b"), i(2), i(3), a(1), arraylength, check, pop, a(0), i(3), virtual(bytes_name, "-room", "(I)V"), a(1), i(2), load(buf), load(count), i(3), copy, a(0), load(count), i(3), iadd, store(count), @"return" })),
            code("writeBytes", "([B)V", needed(1, "b") ++ [_]Op{ a(0), a(1), iconst_0, a(1), arraylength, virtual(bytes_name, "write", "([BII)V"), @"return" }),
            code("writeTo", "(" ++ O ++ ")V", flat(.{ needed_out, a(1), load(buf), iconst_0, load(count), virtual(output_name, "write", "([BII)V"), @"return" })),
            code("reset", "()V", flat(.{ a(0), iconst_0, store(count), @"return" })),
            code("toByteArray", "()[B", flat(.{ load(buf), load(count), copy_of, areturn })),
            code("size", "()I", flat(.{ load(count), ireturn })),
            code("toString", "()" ++ S, flat(.{ new(library.string, "([BII)V", &(load(buf) ++ [_]Op{iconst_0} ++ load(count))), areturn })),
            code("toString", "(I)" ++ S, flat(.{ new(library.string, "([BIII)V", &(load(buf) ++ [_]Op{ i(1), iconst_0 } ++ load(count))), areturn })),
            code("toString", "(" ++ S ++ ")" ++ S, flat(.{ new(library.string, "([BII" ++ S ++ ")V", &(load(buf) ++ [_]Op{iconst_0} ++ load(count) ++ [_]Op{a(1)})), areturn })),
            code("toString", "(Ljava/nio/charset/Charset;)" ++ S, flat(.{ new(library.string, "([BIILjava/nio/charset/Charset;)V", &(load(buf) ++ [_]Op{iconst_0} ++ load(count) ++ [_]Op{a(1)})), areturn })),
            code("close", "()V", &.{@"return"}),
        };
    },
};

/// What `Class.getResourceAsStream` gives, which is in the executable. For a
/// file from a directory the program gets it with a buffer around it, as
/// Java's `FileInputStream`. The fields are those of `resource_stream` in
/// runtime.c. A module gives streams of other classes, without a buffer.
const resources = [_]Entry{
    resourceOf(resource_name, filter_name, &.{}, &resource_helpers),
    // For library/java/lang/ClassLoader.java.
    .{ .name = "java/lang/Resources", .flags = acc.super | acc.final, .methods = &.{
        .{ .flags = acc.static, .name = "open", .descriptor = "(" ++ S ++ "I)" ++ I, .body = .{ .code = &.{ a(0), i(1), open_resource, areturn } } },
        .{ .flags = acc.static, .name = "of", .descriptor = "(J)" ++ I, .body = .{ .code = &.{ l(0), static(resource_name, "-of", "(J)" ++ I), areturn } } },
        native("find", "(" ++ S ++ "I)J", "zjar_find_resource"),
        native("next", "(" ++ S ++ "II)J", "zjar_next_resource"),
        native("isFile", "(J)Z", "zjar_resource_is_file"),
    } },
    resourceOf(inflater_name, filter_name, &.{}, &.{}),
    resourceOf(stored_name, input_name, &.{library.hidden("in", I)}, &.{}),
};
const inflater_name = "java/util/zip/ZipFile$ZipFileInflaterInputStream";
const stored_name = "java/util/zip/ZipFile$ZipFileInputStream";

fn resourceOf(comptime name: []const u8, comptime super: []const u8, comptime above: []const classfile.Field, comptime helpers: []const Method) Entry {
    const filters = above.len == 0;
    return .{ .name = name, .super = super, .fields = above ++ [_]classfile.Field{
        library.hidden("-resource", "J"),
        library.hidden("-at", "J"),
        library.hidden("-rest", "J"),
        library.hidden("-closed", "J"),
    }, .methods = [_]Method{
        constructorOf(super, if (filters) "(" ++ I ++ ")V" else "()V", "(J)V", 0, if (filters) &.{aconst_null} else &.{}, &.{
            a(0),                                    l(1), put(name, library.hidden("-resource", "J")),
            a(0),                                    l(1), static(resource_name, "-size", "(J)J"),
            put(name, library.hidden("-rest", "J")),
        }),
        with(&.{"[B"}, code("read", "()I", &.{ iconst_1, newarray, byte, astore(1), a(0), a(1), iconst_0, iconst_1, virtual(name, "read", range), iconst_1, branch(if_icmpeq, 0), iconst_m1, ireturn, target(0), a(1), iconst_0, baload, sipush, slot(0), slot(255), iand, ireturn })),
        with(&.{"I"}, code("read", range, flat(.{
            a(0),      a(1),                                                    i(2),                 i(3),                 static(resource_name, "-read", "(Ljava/io/InputStream;[BII)I"), istore(4),
            i(4),      iconst_m1,                                               branch(if_icmplt, 0), i(4),                 ireturn,                                                        target(0),
            i(4),      bipush,                                                  slot(0xfe),           branch(if_icmpne, 1), throw(io_exception, closed),                                    target(1),
            i(4),      bipush,                                                  slot(0xfd),           branch(if_icmpne, 2), new("java/lang/NullPointerException", "()V", &.{}),             athrow,
            target(2), new("java/lang/IndexOutOfBoundsException", "()V", &.{}), athrow,
        }))),
        with(&.{"I"}, code("skip", "(J)J", flat(.{
            a(0),      l(1),                 static(resource_name, "-problem", "(Ljava/io/InputStream;J)I"), istore(3),                                                   i(3),                                                                                branch(ifeq, 2),
            i(3),      iconst_1,             branch(if_icmpne, 0),                                           throw(io_exception, closed),                                 target(0),                                                                           i(3),
            iconst_2,  branch(if_icmpne, 1), throw(illegal, "negative skip length"),                         target(1),                                                   new(io_exception, "(" ++ S ++ ")V", &.{static(resource_name, "-error", "()" ++ S)}), athrow,
            target(2), a(0),                 l(1),                                                           static(resource_name, "-skip", "(Ljava/io/InputStream;J)J"), lreturn,
        }))),
        code("available", "()I", &.{ a(0), static(resource_name, "-available", "(Ljava/io/InputStream;)I"), ireturn }),
        code("close", "()V", &.{ a(0), static(resource_name, "-close", "(Ljava/io/InputStream;)V"), @"return" }),
        code("markSupported", "()Z", &.{ iconst_0, ireturn }),
        code("mark", "(I)V", &.{@"return"}),
        code("reset", "()V", throw(io_exception, "mark/reset not supported")),
    } ++ helpers };
}

/// Only the first of `resources` has these.
const resource_helpers = [_]Method{
    // Takes the name from the root and the number of the module of the class.
    .{ .flags = acc.static, .name = "-open", .descriptor = "(" ++ S ++ "I)" ++ I, .body = .{ .code = &.{ a(0), i(1), static(resource_name, "-find", "(" ++ S ++ "I)J"), static(resource_name, "-of", "(J)" ++ I), areturn } } },
    // Null for 0, which is no resource.
    .{ .flags = acc.static, .name = "-of", .descriptor = "(J)" ++ I, .locals = &.{"I"}, .body = .{ .code = flat(.{
        iconst_0,
        istore(2),
        l(0),
        lconst_0,
        lcmp,
        branch(ifne, 0),
        aconst_null,
        areturn,
        target(0),
        l(0),
        static(resource_name, "-kind", "(J)I"),
        istore(2),
        i(2),
        iconst_2,
        branch(if_icmpne, 1),
        new(inflater_name, "(J)V", &.{l(0)}),
        areturn,
        target(1),
        i(2),
        iconst_1,
        branch(if_icmpne, 2),
        new(stored_name, "(J)V", &.{l(0)}),
        areturn,
        target(2),
        i(2),
        branch(ifne, 3),
        new(resource_name, "(J)V", &.{l(0)}),
        areturn,
        target(3),
        new(buffered_name, "(" ++ I ++ ")V", new(resource_name, "(J)V", &.{l(0)})),
        areturn,
    }) } },
    native("-find", "(" ++ S ++ "I)J", "zjar_find_resource"),
    native("-size", "(J)J", "zjar_resource_size"),
    native("-kind", "(J)I", "zjar_resource_kind"),
    native("-read", "(Ljava/io/InputStream;[BII)I", "zjar_read_resource"),
    native("-problem", "(Ljava/io/InputStream;J)I", "zjar_resource_problem"),
    native("-skip", "(Ljava/io/InputStream;J)J", "zjar_skip_resource"),
    native("-available", "(Ljava/io/InputStream;)I", "zjar_resource_available"),
    native("-close", "(Ljava/io/InputStream;)V", "zjar_close_resource"),
    native("-error", "()" ++ S, "zjar_error_text"),
};
pub const open_resource = static(resource_name, "-open", "(" ++ S ++ "I)" ++ I);

/// `System` inherits `in` from this interface, which Java does not have. So
/// only a program that reads it has the code.
pub const system_in: Entry = .{ .name = system_name, .fields = &.{standard}, .flags = acc.interface | acc.abstract, .methods = &.{
    .{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = new(buffered_name, "(" ++ I ++ ")V", new("java/io/FileInputStream", "(" ++ descriptor_name ++ ")V", &.{.{ .field = .{ .opcode = 0xb2, .class = "java/io/FileDescriptor", .name = "in", .descriptor = descriptor_name } }})) ++ [_]Op{ .{ .field = .{ .opcode = 0xb3, .name = standard.name, .descriptor = I } }, @"return" } } },
} };
const standard: classfile.Field = .{ .access_flags = acc.public | acc.static | acc.final, .name = "in", .descriptor = I, .attributes = &.{} };

pub const put_in: Op = .{ .field = .{ .opcode = 0xb3, .class = system_name, .name = standard.name, .descriptor = I } };

/// `call` reads as many characters as the buffer has room for.
fn intoBuffer(comptime call: Op) Method {
    const room = "java/io/BufferRoom";
    const B = "Ljava/nio/CharBuffer;";
    return with(&.{"[C"}, code("read", "(" ++ B ++ ")I", &.{
        a(1),                                      static(room, "array", "(" ++ B ++ ")[C"), astore(2), a(1), a(2), a(0), a(2), a(1), static(room, "offset", "(" ++ B ++ ")I"), a(1), virtual("java/nio/CharBuffer", "remaining", "()I"), call,
        static(room, "read", "(" ++ B ++ "[CI)I"), ireturn,
    }));
}

/// The field `lock` of a `Reader` or `Writer`, null if it is the object itself: that must not refer to itself.
/// program.zig makes a call of this method of each instruction that reads it.
pub const lock_field = guarded("lock", "Ljava/lang/Object;");
pub const lock_method = "-lock";
fn withLock(comptime class: []const u8) [2]Method {
    return .{
        constructorOf(library.object, "()V", "(Ljava/lang/Object;)V", acc.protected, &.{}, flat(.{ a(1), branch(ifnonnull, 0), new("java/lang/NullPointerException", "()V", &.{}), athrow, target(0), a(0), a(1), put(class, lock_field) })),
        private(lock_method, "()Ljava/lang/Object;", flat(.{ a(0), take(class, lock_field), branch(ifnonnull, 0), a(0), areturn, target(0), a(0), take(class, lock_field), areturn })),
    };
}

const reader: Entry = .{
    .name = reader_name,
    .interfaces = &.{ "java/lang/Readable", "java/io/Closeable" },
    .fields = &.{ skipped, lock_field },
    .flags = abstract_flags,
    .methods = &.{
        constructor("()V", acc.protected, &.{}),
        withLock(reader_name)[0],
        withLock(reader_name)[1],
        .{ .flags = acc.public | acc.static, .name = "nullReader", .descriptor = "()Ljava/io/Reader;", .body = .{ .code = &.{ static(null_streams, "reader", "()Ljava/io/Reader;"), areturn } } },
        with(&.{"[C"}, code("read", "()I", &.{ iconst_1, newarray, char, astore(1), a(0), a(1), iconst_0, iconst_1, virtual(reader_name, "read", char_range), iconst_m1, branch(if_icmpne, 0), iconst_m1, ireturn, target(0), a(1), iconst_0, caload, ireturn })),
        code("read", "([C)I", needed(1, "cbuf") ++ [_]Op{ a(0), a(1), iconst_0, a(1), arraylength, virtual(reader_name, "read", char_range), ireturn }),
        intoBuffer(virtual(reader_name, "read", char_range)),
        .{ .name = "read", .descriptor = char_range, .body = .abstract },
        // The locals: the size of a part, what is left, the last count.
        with(&.{ "I", "J", "I" }, code("skip", "(J)J", flat(.{
            iconst_0,                   istore(3), lconst_0,  lstore(4), iconst_0,                   istore(6),         not_negative, l(1),                                     eight_k,     i2l,             smaller_long,         l2i,
            istore(3),                  l(1),      lstore(4), a(0),      take(reader_name, skipped), branch(ifnull, 1), a(0),         take(reader_name, skipped),               arraylength, i(3),            branch(if_icmpge, 2), target(1),
            a(0),                       i(3),      newarray,  char,      put(reader_name, skipped),  target(2),         l(4),         lconst_0,                                 lcmp,        branch(ifle, 3), a(0),                 a(0),
            take(reader_name, skipped), iconst_0,  l(4),      i(3),      i2l,                        smaller_long,      l2i,          virtual(reader_name, "read", char_range), istore(6),   i(6),            iconst_m1,            branch(if_icmpeq, 3),
            l(4),                       i(6),      i2l,       lsub,      lstore(4),                  branch(goto, 2),   target(3),    l(1),                                     l(4),        lsub,            lreturn,
        }))),
        code("ready", "()Z", &.{ iconst_0, ireturn }),
        code("markSupported", "()Z", &.{ iconst_0, ireturn }),
        code("mark", "(I)V", throw(io_exception, "mark() not supported")),
        code("reset", "()V", throw(io_exception, "reset() not supported")),
        .{ .name = "close", .descriptor = "()V", .body = .abstract },
        with(&.{ "J", "[C", "I" }, code("transferTo", "(L" ++ writer_name ++ ";)J", flat(.{
            a(1),      @as(Op, .{ .string = "out" }),            there,
            pop,       lconst_0,                                 lstore(2),
            eight_k,   newarray,                                 char,
            astore(4), iconst_0,                                 istore(5),
            target(0), a(0),                                     a(4),
            iconst_0,  eight_k,                                  virtual(reader_name, "read", char_range),
            istore(5), i(5),                                     branch(iflt, 1),
            a(1),      a(4),                                     iconst_0,
            i(5),      virtual(writer_name, "write", "([CII)V"), l(2),
            i(5),      i2l,                                      ladd,
            lstore(2), branch(goto, 0),                          target(1),
            l(2),      lreturn,
        }))),
    },
};
const skipped = library.hidden("-skipped", "[C");

/// Decodes what an `InputStream` gives.
const decoding: Entry = .{
    .name = decoding_name,
    .super = reader_name,
    // The bytes, how many of them are used and there, the character that `read()`
    // has read too much or -1, the charset, and the one that the mark for the
    // order of the bytes has made of it. The decoder is null if the program gave
    // none.
    // Of a charset that runtime.c does not know there is `other`, which reads
    // instead.
    .fields = &.{ from, bytes, used, filled_to, extra, coded, coded_now, decoder, other },
    .methods = methods: {
        const its = struct {
            fn load(comptime field: classfile.Field) [2]Op {
                return .{ a(0), take(decoding_name, field) };
            }
            fn store(comptime field: classfile.Field) Op {
                return put(decoding_name, field);
            }
            fn own(comptime name: []const u8, comptime descriptor: []const u8) Op {
                return virtual(decoding_name, name, descriptor);
            }
        };
        const load = its.load;
        const store = its.store;
        const own = its.own;
        const open = [_]Op{ a(0), own("-open", "()V") };
        break :methods &.{
            code("<init>", "(" ++ I ++ ")V", &.{ a(0), a(1), utf_8, special(decoding_name, "<init>", "(" ++ I ++ C ++ ")V"), @"return" }),
            code("<init>", "(" ++ I ++ C ++ ")V", &.{ a(0), a(1), a(2), a(2), a(1), static(decoding_name, "-reader", "(" ++ C ++ I ++ ")" ++ other.descriptor), special(decoding_name, "<init>", "(" ++ I ++ C ++ other.descriptor ++ ")V"), @"return" }),
            .{ .flags = acc.private | acc.static, .name = "-reader", .descriptor = "(" ++ C ++ I ++ ")" ++ other.descriptor, .body = .{ .code = &.{
                a(0),        branch(ifnull, 0), a(0), library.coding_of, branch(ifnull, 0), a(0), library.coding_of, a(0), a(1), virtual(library.coding_name, "reader", "(" ++ C ++ I ++ ")" ++ other.descriptor), areturn, target(0),
                aconst_null, areturn,
            } } },
            .{ .flags = acc.private, .name = "<init>", .descriptor = "(" ++ I ++ C ++ other.descriptor ++ ")V", .body = .{ .code = flat(.{
                a(0),             a(1), special(reader_name, "<init>", "(Ljava/lang/Object;)V"), a(2),         branch(ifnonnull, 0), throw("java/lang/NullPointerException", "charset"),
                target(0),        a(0), a(1),                                                    store(from),  a(0),                 eight_k,
                newarray,         byte, store(bytes),                                            a(0),         iconst_m1,            store(extra),
                a(0),             a(2), virtual("java/nio/charset/Charset", "-kind", "()I"),     store(coded), a(0),                 load(coded),
                store(coded_now), a(0), a(3),                                                    store(other), @"return",
            }) } },
            code("<init>", "(" ++ I ++ S ++ ")V", flat(.{
                a(1),                          static("java/util/Objects", "requireNonNull", "(Ljava/lang/Object;)Ljava/lang/Object;"), pop,
                a(0),                          a(1),                                                                                    a(2),
                library.charsetOf("ofStream"), special(decoding_name, "<init>", "(" ++ I ++ C ++ ")V"),                                 @"return",
            })),
            code("<init>", "(" ++ I ++ decoder.descriptor ++ ")V", flat(.{
                a(0), a(1), a(2),           static(decoders, "charsetOf", "(" ++ decoder.descriptor ++ ")" ++ C), a(2), a(1), static(decoders, "streamOf", "(" ++ decoder.descriptor ++ I ++ ")" ++ other.descriptor), special(decoding_name, "<init>", "(" ++ I ++ C ++ other.descriptor ++ ")V"),
                a(0), a(2), store(decoder), @"return",
            })),
            code("getEncoding", "()" ++ S, flat(.{ load(from), branch(ifnonnull, 0), aconst_null, areturn, target(0), load(other), branch(ifnull, 1), load(other), virtual(other_name, "encoding", "()" ++ S), areturn, target(1), load(coded), library.old_name, areturn })),
            private("-open", "()V", flat(.{ load(from), branch(ifnonnull, 0), throw(io_exception, closed), target(0), @"return" })),
            // Two characters, as in Java, because a pair must fit.
            with(&.{ "[C", "I" }, code("read", "()I", flat(.{
                iconst_0, istore(2),       aconst_null,  astore(1), load(extra),  branch(iflt, 0), load(extra),              istore(2),
                a(0),     iconst_m1,       store(extra), i(2),      ireturn,      target(0),       iconst_2,                 newarray,
                char,     astore(1),       a(0),         a(1),      iconst_0,     iconst_2,        own("-read", char_range), istore(2),
                i(2),     branch(ifgt, 1), iconst_m1,    ireturn,   target(1),    i(2),            iconst_2,                 branch(if_icmpne, 2),
                a(0),     a(1),            iconst_1,     caload,    store(extra), target(2),       a(1),                     iconst_0,
                caload,   ireturn,
            }))),
            code("read", char_range, &.{ a(0), a(1), i(2), i(3), own("-read", char_range), ireturn }),
            // The locals: 1 if the character that was read too much is used, the
            // next one.
            with(&.{ "I", "I" }, private("-read", char_range, flat(.{
                open,                                                    iconst_0,             istore(4),                  iconst_0,
                istore(5),                                               i(2),                 branch(iflt, 0),            needed(1, "cbuf"),
                i(2),                                                    i(3),                 ior,                        i(2),
                i(3),                                                    iadd,                 ior,                        a(1),
                arraylength,                                             i(2),                 i(3),                       iadd,
                isub,                                                    ior,                  branch(ifge, 1),            target(0),
                new("java/lang/IndexOutOfBoundsException", "()V", &.{}), athrow,               target(1),                  i(3),
                branch(ifne, 2),                                         iconst_0,             ireturn,                    target(2),
                load(extra),                                             branch(iflt, 3),      a(1),                       i(2),
                load(extra),                                             i2c,                  castore,                    a(0),
                iconst_m1,                                               store(extra),         iconst_1,                   istore(4),
                iinc,                                                    slot(2),              by_1,                       iinc,
                slot(3),                                                 slot(255),            i(3),                       branch(ifeq, 6),
                a(0),                                                    own("-ready", "()Z"), branch(ifeq, 6),            target(3),
                i(3),                                                    iconst_1,             branch(if_icmpne, 5),       a(0),
                own("read", "()I"),                                      istore(5),            i(5),                       branch(ifge, 4),
                i(4),                                                    branch(ifne, 6),      iconst_m1,                  ireturn,
                target(4),                                               a(1),                 i(2),                       i(5),
                i2c,                                                     castore,              i(4),                       iconst_1,
                iadd,                                                    ireturn,              target(5),                  i(4),
                a(0),                                                    a(1),                 i(2),                       i(2),
                i(3),                                                    iadd,                 own("-decode", char_range), iadd,
                ireturn,                                                 target(6),            i(4),                       ireturn,
            }))),
            // From `start` up to `end`. The locals: the place, 1 after the last byte,
            // what `zjar_decode_some` says.
            with(&.{ "I", "I", "J" }, private("-decode", char_range, flat(.{
                iconst_0,                                istore(4),                                       iconst_0,                                                      istore(5),
                lconst_0,                                lstore(6),                                       load(other),                                                   branch(ifnull, 4),
                load(other),                             a(1),                                            i(2),                                                          i(3),
                virtual(other_name, "read", char_range), ireturn,                                         target(4),                                                     i(2),
                istore(4),                               target(0),                                       load(bytes),                                                   load(used),
                load(filled_to),                         a(1),                                            i(4),                                                          i(3),
                load(coded_now),                         load(decoder),                                   static(decoders, "action", "(" ++ decoder.descriptor ++ ")I"), ior,
                i(5),                                    static(decoding_name, "-some", "([BII[CIIII)J"), lstore(6),                                                     a(0),
                load(used),                              l(6),                                            bipush,                                                        slot(32),
                lshr,                                    l2i,                                             i2c,                                                           iadd,
                store(used),                             a(0),                                            l(6),                                                          bipush,
                slot(48),                                lshr,                                            l2i,                                                           i2b,
                store(coded_now),                        l(6),                                            bipush,                                                        slot(48),
                lshr,                                    l2i,                                             static(decoders, "check", "(I)V"),                             i(4),
                l(6),                                    l2i,                                             largest,                                                       iand,
                iadd,                                    istore(4),                                       l(6),                                                          l2i,
                branch(iflt, 2),                         i(5),                                            branch(ifne, 2),                                               i(4),
                i(3),                                    branch(if_icmpge, 2),                            i(4),                                                          i(2),
                branch(if_icmple, 1),                    a(0),                                            own("-more", "()Z"),                                           branch(ifeq, 2),
                target(1),                               a(0),                                            own("-fill", "()I"),                                           branch(ifge, 0),
                iconst_1,                                istore(5),                                       i(4),                                                          i(2),
                branch(if_icmpne, 0),                    load(used),                                      load(filled_to),                                               branch(if_icmplt, 0),
                target(2),                               i(5),                                            branch(ifeq, 3),                                               a(0),
                load(coded),                             store(coded_now),                                i(4),                                                          i(2),
                branch(if_icmpne, 3),                    iconst_m1,                                       ireturn,                                                       target(3),
                i(4),                                    i(2),                                            isub,                                                          ireturn,
            }))),
            native("-some", "([BII[CIIII)J", "zjar_decode_some"),
            // Reads after the bytes that are left. Negative at the end.
            with(&.{"I"}, private("-fill", "()I", flat(.{
                load(bytes),      load(used),      load(bytes),                                                        iconst_0,
                load(filled_to),  load(used),      isub,                                                               copy,
                a(0),             load(filled_to), load(used),                                                         isub,
                store(filled_to), a(0),            iconst_0,                                                           store(used),
                load(from),       load(bytes),     load(filled_to),                                                    eight_k,
                load(filled_to),  isub,            virtual(input_name, "read", range),                                 istore(1),
                i(1),             branch(ifne, 0), throw(io_exception, "Underlying input stream returned zero bytes"), target(0),
                i(1),             branch(iflt, 2), i(1),                                                               eight_k,
                load(filled_to),  isub,            branch(if_icmple, 1),                                               new(illegal, "(" ++ S ++ ")V", &(load(filled_to) ++ [_]Op{ i(1), iadd, .{ .text = .{ .recipe = "newPosition > limit: (\x01 > 8192)", .takes = "(I" } } })),
                athrow,           target(1),       a(0),                                                               load(filled_to),
                i(1),             iadd,            store(filled_to),                                                   target(2),
                i(1),             ireturn,
            }))),
            private("-more", "()Z", flat(.{ target(0), load(from), available, branch(ifle, 1), iconst_1, ireturn, target(1), iconst_0, ireturn, @as(Op, .{ .handler = .{ .from = 0, .to = 1, .class = io_exception } }), pop, iconst_0, ireturn })),
            private("-ready", "()Z", flat(.{ load(used), load(filled_to), branch(if_icmpge, 0), iconst_1, ireturn, target(0), load(other), branch(ifnull, 1), load(other), virtual(other_name, "hasBytes", "()Z"), branch(ifeq, 1), iconst_1, ireturn, target(1), a(0), own("-more", "()Z"), ireturn })),
            code("ready", "()Z", flat(.{ open, load(extra), branch(iflt, 0), iconst_1, ireturn, target(0), a(0), own("-ready", "()Z"), ireturn })),
            intoBuffer(special(decoding_name, "read", char_range)),
            with(&.{I}, code("close", "()V", flat(.{ load(from), astore(1), a(1), branch(ifnull, 0), a(0), aconst_null, store(from), a(1), virtual(input_name, "close", "()V"), target(0), @"return" }))),
        };
    },
};
pub const from = library.hidden("-in", I);
const bytes = library.hidden("-bytes", "[B");
const used = library.hidden("-used", "I");
const filled_to = library.hidden("-to", "I");
const extra = library.hidden("-extra", "I");
const coded = library.hidden("-charset", "I");
const decoder = library.hidden("-decoder", "Ljava/nio/charset/CharsetDecoder;");
const other = library.hidden("-other", "L" ++ other_name ++ ";");
const other_name = "java/nio/charset/StreamDecoding";
const decoders = "java/nio/charset/StandardDecoder";
const coded_now = library.hidden("-charset-now", "I");
const utf_8: Op = .{ .field = .{ .opcode = 0xb2, .class = "java/nio/charset/StandardCharsets", .name = "UTF_8", .descriptor = C } };
const not_negative = flat(.{ l(1), lconst_0, lcmp, branch(ifge, 0), throw(illegal, "skip value is negative"), target(0) });

const lines: Entry = .{
    .name = lines_name,
    .super = reader_name,
    // Of the mark: its place, -1 without one, -2 when it is lost, how far one can
    // read after it, and `skip_lf` at that time. That is 1 after a `\r`.
    .fields = &.{ read_from, chars, to, at, marked, limit, skip_lf, marked_skip_lf },
    .methods = methods: {
        const its = struct {
            fn load(comptime field: classfile.Field) [2]Op {
                return .{ a(0), take(lines_name, field) };
            }
            fn store(comptime field: classfile.Field) Op {
                return put(lines_name, field);
            }
            fn set(comptime field: classfile.Field, comptime value: anytype) []const Op {
                return flat(.{ a(0), value, store(field) });
            }
        };
        const load = its.load;
        const store = its.store;
        const set = its.set;
        const open = [_]Op{ a(0), virtual(lines_name, "-open", "()V") };
        // Whether there is a character now, after a read if there was none.
        const more = [_]Op{ a(0), virtual(lines_name, "-more", "()Z") };
        const fill = [_]Op{ a(0), virtual(lines_name, "-fill", "()V") };
        const step = set(at, flat(.{ load(at), iconst_1, iadd }));
        const at_lf = flat(.{ load(chars), load(at), caload, bipush, slot('\n') });
        const underlying_ready = flat(.{ load(read_from), virtual(reader_name, "ready", "()Z") });
        break :methods &.{
            code("<init>", "(" ++ R ++ ")V", flat(.{ a(0), a(1), eight_k, special(lines_name, "<init>", "(" ++ R ++ "I)V"), @"return" })),
            .{ .name = "<init>", .descriptor = "(" ++ R ++ "I)V", .body = .{ .code = flat(.{
                a(0),                 a(1),                                      special(reader_name, "<init>", "(Ljava/lang/Object;)V"), i(2),      branch(ifgt, 0), throw(illegal, "Buffer size <= 0"), target(0),
                set(read_from, a(1)), set(chars, [_]Op{ i(2), newarray, char }), set(marked, iconst_m1),                                  @"return",
            }) } },
            private("-open", "()V", flat(.{ load(read_from), branch(ifnonnull, 0), throw(io_exception, closed), target(0), @"return" })),
            private("-more", "()Z", flat(.{ load(at), load(to), branch(if_icmplt, 0), fill, load(at), load(to), branch(if_icmplt, 0), iconst_0, ireturn, target(0), iconst_1, ireturn })),
            // Reads more when all is read, and keeps what comes after the mark. The
            // locals: where to, how much is kept, then how much was read.
            with(&.{ "I", "I", "[C" }, private("-fill", "()V", flat(.{
                iconst_0,             istore(1),             iconst_0,                                 istore(2),                                aconst_null,          astore(3),
                load(marked),         branch(iflt, 3),       load(at),                                 load(marked),                             isub,                 istore(2),
                i(2),                 load(limit),           branch(if_icmplt, 0),                     set(marked, [_]Op{ bipush, slot(0xfe) }), set(limit, iconst_0), branch(goto, 3),
                target(0),            load(chars),           astore(3),                                load(limit),                              load(chars),          arraylength,
                branch(if_icmple, 1), load(limit),           newarray,                                 char,                                     astore(3),            target(1),
                load(chars),          load(marked),          a(3),                                     iconst_0,                                 i(2),                 copy,
                set(chars, a(3)),     set(marked, iconst_0), i(2),                                     istore(1),                                set(to, i(2)),        set(at, i(2)),
                target(3),            load(read_from),       load(chars),                              i(1),                                     load(chars),          arraylength,
                i(1),                 isub,                  virtual(reader_name, "read", char_range), istore(2),                                i(2),                 branch(ifeq, 3),
                i(2),                 branch(iflt, 4),       set(to, [_]Op{ i(1), i(2), iadd }),       set(at, i(1)),                            target(4),            @"return",
            }))),
            code("read", "()I", flat(.{
                open,     target(0),            more,      branch(ifne, 1), iconst_m1, ireturn,     target(1), load(skip_lf), branch(ifeq, 2),      set(skip_lf, iconst_0),
                at_lf,    branch(if_icmpne, 2), step,      branch(goto, 0), target(2), load(chars), a(0),      dup,           take(lines_name, at), dup_x1,
                iconst_1, iadd,                 store(at), caload,          ireturn,
            })),
            // What the buffer has, or one read of the other reader.
            private("-read", char_range, flat(.{
                load(at),             load(to),        branch(if_icmplt, 0),                     i(3),                                     load(chars),            arraylength,
                branch(if_icmplt, 0), load(marked),    branch(ifge, 0),                          load(skip_lf),                            branch(ifne, 0),        load(read_from),
                a(1),                 i(2),            i(3),                                     virtual(reader_name, "read", char_range), ireturn,                target(0),
                more,                 branch(ifeq, 1), load(skip_lf),                            branch(ifeq, 2),                          set(skip_lf, iconst_0), at_lf,
                branch(if_icmpne, 2), step,            more,                                     branch(ifne, 2),                          target(1),              iconst_m1,
                ireturn,              target(2),       i(3),                                     load(to),                                 load(at),               isub,
                smaller,              istore(3),       load(chars),                              load(at),                                 a(1),                   i(2),
                i(3),                 copy,            set(at, flat(.{ load(at), i(3), iadd })), i(3),                                     ireturn,
            })),
            with(&.{ "I", "I" }, code("read", char_range, flat(.{
                open,            iconst_0,                                 istore(4), iconst_0,  istore(5),       needed(1, "cbuf"),                        i(2),                 i(3),
                a(1),            arraylength,                              check,     pop,       i(3),            branch(ifne, 0),                          iconst_0,             ireturn,
                target(0),       a(0),                                     a(1),      i(2),      i(3),            virtual(lines_name, "-read", char_range), istore(4),            i(4),
                branch(ifgt, 1), i(4),                                     ireturn,   target(1), i(4),            i(3),                                     branch(if_icmpge, 2), underlying_ready,
                branch(ifeq, 2), a(0),                                     a(1),      i(2),      i(4),            iadd,                                     i(3),                 i(4),
                isub,            virtual(lines_name, "-read", char_range), istore(5), i(5),      branch(ifle, 2), i(4),                                     i(5),                 iadd,
                istore(4),       branch(goto, 1),                          target(2), i(4),      ireturn,
            }))),
            // For `LineNumberReader`: whether to skip a `\n`, and an array that Java
            // fills with whether the line had an end, which nothing here reads.
            .{ .flags = 0, .name = "readLine", .descriptor = "(Z[Z)" ++ S, .body = .{ .code = flat(.{
                i(1), branch(ifeq, 0), set(skip_lf, iconst_1), target(0), a(0), special(lines_name, "readLine", "()" ++ S), areturn,
            }) } },
            // The locals: what comes before this part, the place, the character there,
            // the start.
            with(&.{ "Ljava/lang/StringBuilder;", "I", "I", "I" }, code("readLine", "()" ++ S, flat(.{
                open,                                         aconst_null,                    astore(1),              iconst_0,                               istore(2),                                                          iconst_0,
                istore(3),                                    iconst_0,                       istore(4),              target(0),                              more,                                                               branch(ifne, 2),
                a(1),                                         branch(ifnull, 1),              a(1),                   virtual(builder_name, "length", "()I"), branch(ifeq, 1),                                                    a(1),
                virtual(builder_name, "toString", "()" ++ S), areturn,                        target(1),              aconst_null,                            areturn,                                                            target(2),
                load(skip_lf),                                branch(ifeq, 3),                at_lf,                  branch(if_icmpne, 3),                   step,                                                               target(3),
                set(skip_lf, iconst_0),                       load(at),                       istore(2),              iconst_0,                               istore(3),                                                          target(4),
                i(2),                                         load(to),                       branch(if_icmpge, 5),   load(chars),                            i(2),                                                               caload,
                istore(3),                                    i(3),                           bipush,                 slot('\n'),                             branch(if_icmpeq, 5),                                               i(3),
                bipush,                                       slot('\r'),                     branch(if_icmpeq, 5),   iinc,                                   slot(2),                                                            by_1,
                branch(goto, 4),                              target(5),                      load(at),               istore(4),                              set(at, i(2)),                                                      a(1),
                branch(ifnonnull, 6),                         new(builder_name, "()V", &.{}), astore(1),              target(6),                              a(1),                                                               load(chars),
                i(4),                                         i(2),                           i(4),                   isub,                                   virtual(builder_name, "append", "([CII)Ljava/lang/StringBuilder;"), pop,
                i(2),                                         load(to),                       branch(if_icmpge, 0),   step,                                   i(3),                                                               bipush,
                slot('\r'),                                   branch(if_icmpne, 7),           set(skip_lf, iconst_1), target(7),                              a(1),                                                               virtual(builder_name, "toString", "()" ++ S),
                areturn,
            }))),
            // library/java/io/ReaderLines.java
            code("lines", "()Ljava/util/stream/Stream;", &.{ a(0), static("java/io/ReaderLines", "lines", "(L" ++ lines_name ++ ";)Ljava/util/stream/Stream;"), areturn }),
            with(&.{ "J", "I" }, code("skip", "(J)J", flat(.{
                iconst_0,        istore(5),     l(1),            lstore(3),              not_negative,    open,
                target(1),       l(3),          lconst_0,        lcmp,                   branch(ifle, 4), more,
                branch(ifeq, 4), load(skip_lf), branch(ifeq, 2), set(skip_lf, iconst_0), at_lf,           branch(if_icmpne, 2),
                step,            target(2),     load(to),        load(at),               isub,            istore(5),
                l(3),            i(5),          i2l,             lcmp,                   branch(ifgt, 3), set(at, flat(.{ load(at), l(3), l2i, iadd })),
                lconst_0,        lstore(3),     branch(goto, 4), target(3),              l(3),            i(5),
                i2l,             lsub,          lstore(3),       set(at, load(to)),      branch(goto, 1), target(4),
                l(1),            l(3),          lsub,            lreturn,
            }))),
            code("ready", "()Z", flat(.{
                open,      load(skip_lf), branch(ifeq, 2), load(at),             load(to),         branch(if_icmplt, 0), underlying_ready, branch(ifeq, 0), fill,
                target(0), load(at),      load(to),        branch(if_icmpge, 2), at_lf,            branch(if_icmpne, 1), step,             target(1),       set(skip_lf, iconst_0),
                target(2), load(at),      load(to),        branch(if_icmplt, 3), underlying_ready, ireturn,              target(3),        iconst_1,        ireturn,
            })),
            code("markSupported", "()Z", &.{ iconst_1, ireturn }),
            code("mark", "(I)V", flat(.{ i(1), branch(ifge, 0), throw(illegal, "Read-ahead limit < 0"), target(0), open, set(limit, i(1)), set(marked, load(at)), set(marked_skip_lf, load(skip_lf)), @"return" })),
            code("reset", "()V", flat(.{ open, load(marked), branch(ifge, 1), load(marked), iconst_m1, branch(if_icmpeq, 0), throw(io_exception, "Mark invalid"), target(0), throw(io_exception, "Stream not marked"), target(1), set(at, load(marked)), set(skip_lf, load(marked_skip_lf)), @"return" })),
            // It is closed also if the other reader fails to close.
            code("close", "()V", flat(.{ load(read_from), branch(ifnull, 1), target(0), load(read_from), virtual(reader_name, "close", "()V"), set(read_from, aconst_null), set(chars, aconst_null), target(1), @"return", @as(Op, .{ .handler = .{ .from = 0, .to = 1, .class = "java/lang/Throwable" } }), set(read_from, aconst_null), set(chars, aconst_null), athrow })),
        };
    },
};
const read_from = library.hidden("-in", R);
const chars = library.hidden("-chars", "[C");
pub const to = library.hidden("-to", "I");
const at = library.hidden("-at", "I");
const marked = library.hidden("-marked", "I");
const limit = library.hidden("-limit", "I");
const skip_lf = library.hidden("-skip-lf", "I");
const marked_skip_lf = library.hidden("-marked-skip-lf", "I");
const builder_name = "java/lang/StringBuilder";

const from_string: Entry = .{
    .name = from_string_name,
    .super = reader_name,
    .fields = &.{ text, at, marked },
    .methods = methods: {
        const its = struct {
            fn load(comptime field: classfile.Field) [2]Op {
                return .{ a(0), take(from_string_name, field) };
            }
            fn store(comptime field: classfile.Field) Op {
                return put(from_string_name, field);
            }
        };
        const load = its.load;
        const store = its.store;
        const open = [_]Op{ a(0), virtual(from_string_name, "-open", "()V") };
        const length = virtual(library.string, "length", "()I");
        const left = flat(.{ load(text), length, load(at), isub });
        break :methods &.{
            constructorOf(reader_name, "()V", "(" ++ S ++ ")V", acc.public, &.{}, &.{ a(1), .{ .string = "Cannot invoke \"String.length()\" because \"s\" is null" }, static("java/util/Arrays", "-need", "(Ljava/lang/Object;" ++ S ++ ")V"), a(0), a(1), store(text) }),
            private("-open", "()V", flat(.{ load(text), branch(ifnonnull, 0), throw(io_exception, closed), target(0), @"return" })),
            code("read", "()I", flat(.{ open, left, branch(ifgt, 0), iconst_m1, ireturn, target(0), load(text), a(0), dup, take(from_string_name, at), dup_x1, iconst_1, iadd, store(at), virtual(library.string, "charAt", "(I)C"), ireturn })),
            code("read", char_range, flat(.{
                open,     needed(1, "cbuf"), i(2),      i(3),    a(1),      arraylength,                                     check,           pop,
                i(3),     branch(ifne, 0),   iconst_0,  ireturn, target(0), left,                                            branch(ifgt, 1), iconst_m1,
                ireturn,  target(1),         left,      i(3),    smaller,   istore(3),                                       load(text),      load(at),
                load(at), i(3),              iadd,      a(1),    i(2),      virtual(library.string, "getChars", "(II[CI)V"), a(0),            load(at),
                i(3),     iadd,              store(at), i(3),    ireturn,
            })),
            // Also back, for a negative number.
            with(&.{"J"}, code("skip", "(J)J", flat(.{ open, lconst_0, lstore(3), left, branch(ifgt, 0), lconst_0, lreturn, target(0), left, i2l, l(1), smaller_long, load(at), ineg, i2l, larger_long, lstore(3), a(0), load(at), l(3), l2i, iadd, store(at), l(3), lreturn }))),
            code("ready", "()Z", flat(.{ open, iconst_1, ireturn })),
            code("markSupported", "()Z", &.{ iconst_1, ireturn }),
            code("mark", "(I)V", flat(.{ i(1), branch(ifge, 0), throw(illegal, "Read-ahead limit < 0"), target(0), open, a(0), load(at), store(marked), @"return" })),
            code("reset", "()V", flat(.{ open, a(0), load(marked), store(at), @"return" })),
            code("close", "()V", flat(.{ a(0), aconst_null, store(text), @"return" })),
        };
    },
};
const text = library.hidden("-text", S);

/// The part of the characters that Java writes at a time.
const written = library.hidden("-written", "[C");
const one_k = [_]Op{ sipush, slot(0x04), slot(0) };
pub const W = "L" ++ writer_name ++ ";";
pub const CS = "Ljava/lang/CharSequence;";

const writer: Entry = .{
    .name = writer_name,
    .interfaces = &.{ "java/lang/Appendable", "java/io/Closeable", "java/io/Flushable" },
    .fields = &.{ written, lock_field },
    .flags = abstract_flags,
    .methods = &([_]Method{
        constructor("()V", acc.protected, &.{}),
        withLock(writer_name)[0],
        withLock(writer_name)[1],
        .{ .flags = acc.public | acc.static, .name = "nullWriter", .descriptor = "()Ljava/io/Writer;", .body = .{ .code = &.{ static(null_streams, "writer", "()Ljava/io/Writer;"), areturn } } },
        code("write", "(I)V", flat(.{ a(0), one_k, virtual(writer_name, "-room", "(I)V"), a(0), take(writer_name, written), iconst_0, i(1), i2c, castore, a(0), a(0), take(writer_name, written), iconst_0, iconst_1, virtual(writer_name, "write", "([CII)V"), @"return" })),
        private("-room", "(I)V", flat(.{ a(0), take(writer_name, written), branch(ifnonnull, 0), a(0), i(1), newarray, char, put(writer_name, written), target(0), @"return" })),
        code("write", "([C)V", needed(1, "cbuf") ++ [_]Op{ a(0), a(1), iconst_0, a(1), arraylength, virtual(writer_name, "write", "([CII)V"), @"return" }),
        .{ .name = "write", .descriptor = "([CII)V", .body = .abstract },
        code("write", "(" ++ S ++ ")V", &.{ a(1), .{ .string = "Cannot invoke \"String.length()\" because \"str\" is null" }, static("java/util/Arrays", "-need", "(Ljava/lang/Object;" ++ S ++ ")V"), a(0), a(1), iconst_0, a(1), virtual(library.string, "length", "()I"), virtual(writer_name, "write", "(" ++ S ++ "II)V"), @"return" }),
        with(&.{"[C"}, code("write", "(" ++ S ++ "II)V", flat(.{
            aconst_null, astore(4),                                       i(3),     one_k, branch(if_icmpgt, 0), a(0),      one_k,                                    virtual(writer_name, "-room", "(I)V"), a(0), take(writer_name, written), astore(4), branch(goto, 1),
            target(0),   i(3),                                            newarray, char,  astore(4),            target(1), a(1),                                     i(2),                                  i(2), i(3),                       iadd,      a(4),
            iconst_0,    virtual(library.string, "getChars", "(II[CI)V"), a(0),     a(4),  iconst_0,             i(3),      virtual(writer_name, "write", "([CII)V"), @"return",
        }))),
        code("append", "(" ++ CS ++ ")" ++ W, &.{ a(0), a(1), static(library.string, "valueOf", "(Ljava/lang/Object;)" ++ S), virtual(writer_name, "write", "(" ++ S ++ ")V"), a(0), areturn }),
        code("append", "(" ++ CS ++ "II)" ++ W, &.{ a(1), branch(ifnonnull, 0), .{ .string = "null" }, astore(1), target(0), a(0), a(1), i(2), i(3), .{ .interface = .{ .class = "java/lang/CharSequence", .name = "subSequence", .descriptor = "(II)" ++ CS } }, virtual(writer_name, "append", "(" ++ CS ++ ")" ++ W), areturn }),
        code("append", "(C)" ++ W, &.{ a(0), i(1), virtual(writer_name, "write", "(I)V"), a(0), areturn }),
        .{ .name = "flush", .descriptor = "()V", .body = .abstract },
        .{ .name = "close", .descriptor = "()V", .body = .abstract },
    } ++ library.appendable(writer_name)),
};

pub const entries = [_]Entry{ input, filter, buffered, from_bytes, to_bytes } ++ resources ++ [_]Entry{ system_in, reader, writer, decoding, lines, from_string };

const read_all_of_it = needed(1, "b") ++ [_]Op{ a(0), a(1), iconst_0, a(1), arraylength, virtual(input_name, "read", range), ireturn };

/// Throws Java's exception if the parameter is a null array.
pub fn needed(comptime number: u8, comptime name: []const u8) []const Op {
    return &.{ a(number), .{ .string = "Cannot read the array length because \"" ++ name ++ "\" is null" }, static("java/util/Arrays", "-need", "(Ljava/lang/Object;" ++ S ++ ")V") };
}
const needed_out = [_]Op{ a(1), .{ .string = "Cannot invoke \"java.io.OutputStream.write(byte[], int, int)\" because \"out\" is null" }, static("java/util/Arrays", "-need", "(Ljava/lang/Object;" ++ S ++ ")V") };

/// All the parts one after the other: instructions and arrays of them.
pub fn flat(comptime parts: anytype) []const Op {
    @setEvalBranchQuota(10_000);
    var all: []const Op = &.{};
    for (parts) |part| all = all ++ if (@TypeOf(part) == Op) [_]Op{part} else part;
    return all;
}

pub fn new(comptime class: []const u8, comptime descriptor: []const u8, comptime args: []const Op) []const Op {
    return [_]Op{ .{ .class = .{ .opcode = 0xbb, .name = class } }, dup } ++ args ++ [_]Op{special(class, "<init>", descriptor)};
}

pub fn throw(comptime class: []const u8, comptime message: []const u8) []const Op {
    return new(class, "(" ++ S ++ ")V", &.{.{ .string = message }}) ++ [_]Op{athrow};
}

pub fn code(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

pub fn private(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.private, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

pub fn native(comptime name: []const u8, comptime descriptor: []const u8, comptime symbol: []const u8) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .body = .{ .native = .{ .symbol = symbol } } };
}

pub fn constructor(comptime descriptor: []const u8, comptime flags: u16, comptime ops: []const Op) Method {
    return constructorOf(library.object, "()V", descriptor, flags, &.{}, ops);
}

pub fn constructorOf(comptime super: []const u8, comptime above: []const u8, comptime descriptor: []const u8, comptime flags: u16, comptime args: []const Op, comptime ops: []const Op) Method {
    return .{ .flags = flags, .name = "<init>", .descriptor = descriptor, .body = .{ .code = [_]Op{a(0)} ++ args ++ [_]Op{special(super, "<init>", above)} ++ ops ++ [_]Op{@"return"} } };
}

/// The method with more locals.
pub fn with(comptime locals: []const []const u8, comptime method: Method) Method {
    var out = method;
    out.locals = locals;
    return out;
}

pub fn guarded(comptime name: []const u8, comptime descriptor: []const u8) classfile.Field {
    return .{ .access_flags = acc.protected, .name = name, .descriptor = descriptor, .attributes = &.{} };
}

pub fn take(comptime class: []const u8, comptime field: classfile.Field) Op {
    return .{ .field = .{ .opcode = 0xb4, .class = class, .name = field.name, .descriptor = field.descriptor } };
}

pub fn put(comptime class: []const u8, comptime field: classfile.Field) Op {
    return .{ .field = .{ .opcode = 0xb5, .class = class, .name = field.name, .descriptor = field.descriptor } };
}

pub fn virtual(comptime class: []const u8, comptime name: []const u8, comptime descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb6, .class = class, .name = name, .descriptor = descriptor } };
}

pub fn special(comptime class: []const u8, comptime name: []const u8, comptime descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb7, .class = class, .name = name, .descriptor = descriptor } };
}

pub fn static(comptime class: []const u8, comptime name: []const u8, comptime descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb8, .class = class, .name = name, .descriptor = descriptor } };
}

pub fn slot(comptime number: u8) Op {
    return .{ .byte = number };
}

pub fn lstore(comptime number: u8) Op {
    return .{ .local = .{ .opcode = 0x37, .slot = number } };
}

pub fn l(comptime number: u8) Op {
    return arrays.get('J', number);
}

const read_one = virtual(input_name, "read", "()I");
const available = virtual(input_name, "available", "()I");
const check = static("java/util/Objects", "checkFromIndexSize", "(III)I");
pub const there = static("java/util/Objects", "requireNonNull", "(Ljava/lang/Object;" ++ S ++ ")Ljava/lang/Object;");
pub const copy = static("java/lang/System", "-copy", "(Ljava/lang/Object;ILjava/lang/Object;II)V");
const copy_of = static("java/util/Arrays", "copyOf", "([BI)[B");
const copy_part = static("java/util/Arrays", "copyOfRange", "([BII)[B");
pub const smaller = static("java/lang/Math", "min", "(II)I");
const smaller_long = static("java/lang/Math", "min", "(JJ)J");
const larger_long = static("java/lang/Math", "max", "(JJ)J");
const largest = [_]Op{ iconst_m1, iconst_1, iushr };
pub const eight_k = [_]Op{ sipush, slot(0x20), slot(0) };
const two_k = [_]Op{ sipush, slot(0x08), slot(0) };

pub const a = arrays.a;
pub const i = arrays.i;
pub const istore = arrays.istore;
pub const astore = arrays.astore;
pub const branch = arrays.branch;
pub const target = arrays.target;
pub const aconst_null = arrays.aconst_null;
const iconst_m1 = arrays.iconst_m1;
pub const iconst_0 = arrays.iconst_0;
pub const iconst_1 = arrays.iconst_1;
const iconst_2: Op = .{ .byte = 0x05 };
pub const lconst_0: Op = .{ .byte = 0x09 };
const lconst_1: Op = .{ .byte = 0x0a };
pub const bipush = arrays.bipush;
/// Then two bytes.
pub const sipush: Op = .{ .byte = 0x11 };
pub const baload: Op = .{ .byte = 0x33 };
pub const bastore: Op = .{ .byte = 0x54 };
const caload: Op = .{ .byte = 0x34 };
pub const castore: Op = .{ .byte = 0x55 };
pub const pop = arrays.pop;
pub const dup = arrays.dup;
const dup_x1: Op = .{ .byte = 0x5a };
pub const iadd = arrays.iadd;
const ladd: Op = .{ .byte = 0x61 };
pub const isub = arrays.isub;
const lsub: Op = .{ .byte = 0x65 };
const lmul: Op = .{ .byte = 0x69 };
const ishl: Op = .{ .byte = 0x78 };
pub const lshr: Op = .{ .byte = 0x7b };
const ineg: Op = .{ .byte = 0x74 };
pub const i2c: Op = .{ .byte = 0x92 };
const iushr: Op = .{ .byte = 0x7c };
pub const iand = arrays.iand;
pub const ior: Op = .{ .byte = 0x80 };
const i2b: Op = .{ .byte = 0x91 };
pub const iinc = arrays.iinc;
pub const by_1 = arrays.by_1;
const i2l: Op = .{ .byte = 0x85 };
pub const l2i: Op = .{ .byte = 0x88 };
const lcmp: Op = .{ .byte = 0x94 };
pub const ireturn = arrays.ireturn;
const lreturn: Op = .{ .byte = 0xad };
pub const areturn = arrays.areturn;
pub const @"return" = arrays.@"return";
/// Then the type of the elements.
pub const newarray: Op = .{ .byte = 0xbc };
const byte: Op = .{ .byte = 8 };
const char: Op = .{ .byte = 5 };
pub const arraylength = arrays.arraylength;
pub const athrow: Op = .{ .byte = 0xbf };
pub const ifeq = arrays.ifeq;
pub const ifne = arrays.ifne;
pub const iflt = 0x9b;
pub const ifge = arrays.ifge;
pub const ifgt = 0x9d;
pub const ifle = 0x9e;
pub const if_icmpeq = 0x9f;
pub const if_icmpne = 0xa0;
pub const if_icmplt = arrays.if_icmplt;
pub const if_icmpge = arrays.if_icmpge;
pub const if_icmpgt = arrays.if_icmpgt;
pub const if_icmple = 0xa4;
pub const goto = arrays.goto;
pub const ifnull = arrays.ifnull;
pub const ifnonnull = arrays.ifnonnull;
