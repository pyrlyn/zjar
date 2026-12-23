//! Byte streams: the classes of `java/io` that read, those that write to an
//! array, and `System.in`. `PrintStream` is in library.zig. What reads the
//! standard input is C, in runtime.c. The rest is bytecode. The calls of the
//! methods that a program can override are those that Java makes.

const arrays = @import("arrays.zig");
const acc = classfile.acc;
const classfile = @import("classfile.zig");
const library = @import("library.zig");
const Entry = library.Entry;
const Method = library.Method;
const Op = library.Op;

const input_name = "java/io/InputStream";
const output_name = "java/io/OutputStream";
const filter_name = "java/io/FilterInputStream";
const buffered_name = "java/io/BufferedInputStream";
const file_name = "java/io/FileInputStream";
const bytes_name = "java/io/ByteArrayOutputStream";
const from_bytes_name = "java/io/ByteArrayInputStream";
const system_name = "java/lang/System$-in";
const io_exception = "java/io/IOException";
const illegal = "java/lang/IllegalArgumentException";
const I = "L" ++ input_name ++ ";";
const O = "L" ++ output_name ++ ";";
const S = "Ljava/lang/String;";
const range = "([BII)I";

const interfaces: []const []const u8 = &.{"java/io/Closeable"};
const abstract_flags = acc.public | acc.super | acc.abstract;

pub const output: Entry = .{ .name = output_name, .interfaces = &.{ "java/io/Closeable", "java/io/Flushable" }, .flags = abstract_flags, .methods = &.{
    constructor("()V", acc.public, &.{}),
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
const closed = "Stream closed";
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
            code("toString", "(Ljava/nio/charset/Charset;)" ++ S, flat(.{ new(library.string, "([BIILjava/nio/charset/Charset;)V", &(load(buf) ++ [_]Op{iconst_0} ++ load(count) ++ [_]Op{a(1)})), areturn })),
            code("close", "()V", &.{@"return"}),
        };
    },
};

/// The standard input. In Java it is a file like others, but here the program
/// cannot make one.
const file: Entry = .{
    .name = file_name,
    .super = input_name,
    .methods = &.{
        constructorOf(input_name, "()V", "(Z)V", 0, &.{}, &.{}),
        with(&.{"[B"}, code("read", "()I", &.{ iconst_1, newarray, byte, astore(1), a(0), a(1), iconst_0, iconst_1, virtual(file_name, "read", range), iconst_m1, branch(if_icmpne, 0), iconst_m1, ireturn, target(0), a(1), iconst_0, baload, sipush, slot(0), slot(255), iand, ireturn })),
        code("read", range, &.{ a(1), i(2), i(3), static(file_name, "-read", range), static(file_name, "-done", "(I)I"), ireturn }),
        code("available", "()I", &.{ static(file_name, "-available", "()I"), static(file_name, "-done", "(I)I"), ireturn }),
        with(&.{"J"}, code("skip", "(J)J", &.{ l(1), static(file_name, "-skip", "(J)J"), lstore(3), l(3), lconst_0, lcmp, branch(ifge, 0), bipush, slot(0xfe), static(file_name, "-done", "(I)I"), pop, target(0), l(3), lreturn })),
        code("close", "()V", &.{ static(file_name, "-close", "()V"), @"return" }),
        // -2 for an error of the system.
        .{ .flags = acc.private | acc.static, .name = "-done", .descriptor = "(I)I", .body = .{ .code = [_]Op{ i(0), iconst_m1, branch(if_icmplt, 0), i(0), ireturn, target(0) } ++ new(io_exception, "(" ++ S ++ ")V", &.{static(file_name, "-error", "()" ++ S)}) ++ [_]Op{athrow} } },
        native("-read", range, "zjar_read"),
        native("-available", "()I", "zjar_available"),
        native("-skip", "(J)J", "zjar_skip"),
        native("-close", "()V", "zjar_close_input"),
        native("-error", "()" ++ S, "zjar_error_text"),
    },
};

/// `System` inherits `in` from this interface, which Java does not have. So
/// only a program that reads it has the code.
pub const system_in: Entry = .{ .name = system_name, .fields = &.{standard}, .flags = acc.interface | acc.abstract, .methods = &.{
    .{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = new(buffered_name, "(" ++ I ++ ")V", new(file_name, "(Z)V", &.{iconst_0})) ++ [_]Op{ .{ .field = .{ .opcode = 0xb3, .name = standard.name, .descriptor = I } }, @"return" } } },
} };
const standard: classfile.Field = .{ .access_flags = acc.public | acc.static | acc.final, .name = "in", .descriptor = I, .attributes = &.{} };

pub const entries = [_]Entry{ input, filter, buffered, from_bytes, to_bytes, file, system_in };

const read_all_of_it = needed(1, "b") ++ [_]Op{ a(0), a(1), iconst_0, a(1), arraylength, virtual(input_name, "read", range), ireturn };

/// Throws Java's exception if the parameter is a null array.
fn needed(comptime number: u8, comptime name: []const u8) []const Op {
    return &.{ a(number), .{ .string = "Cannot read the array length because \"" ++ name ++ "\" is null" }, static("java/util/Arrays", "-need", "(Ljava/lang/Object;" ++ S ++ ")V") };
}
const needed_out = [_]Op{ a(1), .{ .string = "Cannot invoke \"java.io.OutputStream.write(byte[], int, int)\" because \"out\" is null" }, static("java/util/Arrays", "-need", "(Ljava/lang/Object;" ++ S ++ ")V") };

/// All the parts one after the other: instructions and arrays of them.
fn flat(comptime parts: anytype) []const Op {
    @setEvalBranchQuota(10_000);
    var all: []const Op = &.{};
    for (parts) |part| all = all ++ if (@TypeOf(part) == Op) [_]Op{part} else part;
    return all;
}

fn new(comptime class: []const u8, comptime descriptor: []const u8, comptime args: []const Op) []const Op {
    return [_]Op{ .{ .class = .{ .opcode = 0xbb, .name = class } }, dup } ++ args ++ [_]Op{special(class, "<init>", descriptor)};
}

fn throw(comptime class: []const u8, comptime message: []const u8) []const Op {
    return new(class, "(" ++ S ++ ")V", &.{.{ .string = message }}) ++ [_]Op{athrow};
}

fn code(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

fn private(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.private, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

fn native(comptime name: []const u8, comptime descriptor: []const u8, comptime symbol: []const u8) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .body = .{ .native = .{ .symbol = symbol } } };
}

fn constructor(comptime descriptor: []const u8, comptime flags: u16, comptime ops: []const Op) Method {
    return constructorOf(library.object, "()V", descriptor, flags, &.{}, ops);
}

fn constructorOf(comptime super: []const u8, comptime above: []const u8, comptime descriptor: []const u8, comptime flags: u16, comptime args: []const Op, comptime ops: []const Op) Method {
    return .{ .flags = flags, .name = "<init>", .descriptor = descriptor, .body = .{ .code = [_]Op{a(0)} ++ args ++ [_]Op{special(super, "<init>", above)} ++ ops ++ [_]Op{@"return"} } };
}

/// The method with more locals.
fn with(comptime locals: []const []const u8, comptime method: Method) Method {
    var out = method;
    out.locals = locals;
    return out;
}

fn guarded(comptime name: []const u8, comptime descriptor: []const u8) classfile.Field {
    return .{ .access_flags = acc.protected, .name = name, .descriptor = descriptor, .attributes = &.{} };
}

fn take(comptime class: []const u8, comptime field: classfile.Field) Op {
    return .{ .field = .{ .opcode = 0xb4, .class = class, .name = field.name, .descriptor = field.descriptor } };
}

fn put(comptime class: []const u8, comptime field: classfile.Field) Op {
    return .{ .field = .{ .opcode = 0xb5, .class = class, .name = field.name, .descriptor = field.descriptor } };
}

fn virtual(comptime class: []const u8, comptime name: []const u8, comptime descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb6, .class = class, .name = name, .descriptor = descriptor } };
}

fn special(comptime class: []const u8, comptime name: []const u8, comptime descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb7, .class = class, .name = name, .descriptor = descriptor } };
}

fn static(comptime class: []const u8, comptime name: []const u8, comptime descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb8, .class = class, .name = name, .descriptor = descriptor } };
}

fn slot(comptime number: u8) Op {
    return .{ .byte = number };
}

fn lstore(comptime number: u8) Op {
    return .{ .local = .{ .opcode = 0x37, .slot = number } };
}

fn l(comptime number: u8) Op {
    return arrays.get('J', number);
}

const read_one = virtual(input_name, "read", "()I");
const available = virtual(input_name, "available", "()I");
const check = static("java/util/Objects", "checkFromIndexSize", "(III)I");
const there = static("java/util/Objects", "requireNonNull", "(Ljava/lang/Object;" ++ S ++ ")Ljava/lang/Object;");
const copy = static("java/lang/System", "arraycopy", "(Ljava/lang/Object;ILjava/lang/Object;II)V");
const copy_of = static("java/util/Arrays", "copyOf", "([BI)[B");
const copy_part = static("java/util/Arrays", "copyOfRange", "([BII)[B");
const smaller = static("java/lang/Math", "min", "(II)I");
const smaller_long = static("java/lang/Math", "min", "(JJ)J");
const larger_long = static("java/lang/Math", "max", "(JJ)J");
const largest = [_]Op{ iconst_m1, iconst_1, iushr };
const eight_k = [_]Op{ sipush, slot(0x20), slot(0) };
const two_k = [_]Op{ sipush, slot(0x08), slot(0) };

pub const a = arrays.a;
const i = arrays.i;
const istore = arrays.istore;
pub const astore = arrays.astore;
const branch = arrays.branch;
const target = arrays.target;
const aconst_null = arrays.aconst_null;
const iconst_m1 = arrays.iconst_m1;
const iconst_0 = arrays.iconst_0;
const iconst_1 = arrays.iconst_1;
const iconst_2: Op = .{ .byte = 0x05 };
const lconst_0: Op = .{ .byte = 0x09 };
const lconst_1: Op = .{ .byte = 0x0a };
const bipush = arrays.bipush;
/// Then two bytes.
const sipush: Op = .{ .byte = 0x11 };
const baload: Op = .{ .byte = 0x33 };
const bastore: Op = .{ .byte = 0x54 };
const pop = arrays.pop;
const dup = arrays.dup;
const dup_x1: Op = .{ .byte = 0x5a };
const iadd = arrays.iadd;
const ladd: Op = .{ .byte = 0x61 };
const isub = arrays.isub;
const lsub: Op = .{ .byte = 0x65 };
const lmul: Op = .{ .byte = 0x69 };
const ishl: Op = .{ .byte = 0x78 };
const iushr: Op = .{ .byte = 0x7c };
const iand = arrays.iand;
const ior: Op = .{ .byte = 0x80 };
const iinc = arrays.iinc;
const by_1 = arrays.by_1;
const i2l: Op = .{ .byte = 0x85 };
const l2i: Op = .{ .byte = 0x88 };
const lcmp: Op = .{ .byte = 0x94 };
const ireturn = arrays.ireturn;
const lreturn: Op = .{ .byte = 0xad };
const areturn = arrays.areturn;
const @"return" = arrays.@"return";
/// Then the type of the elements.
const newarray: Op = .{ .byte = 0xbc };
const byte: Op = .{ .byte = 8 };
const arraylength = arrays.arraylength;
const athrow: Op = .{ .byte = 0xbf };
const ifeq = arrays.ifeq;
const ifne = arrays.ifne;
const iflt = 0x9b;
const ifge = arrays.ifge;
const ifgt = 0x9d;
const ifle = 0x9e;
const if_icmpeq = 0x9f;
const if_icmpne = 0xa0;
const if_icmplt = arrays.if_icmplt;
const if_icmpge = arrays.if_icmpge;
const if_icmpgt = arrays.if_icmpgt;
const goto = arrays.goto;
const ifnull = arrays.ifnull;
const ifnonnull = arrays.ifnonnull;
