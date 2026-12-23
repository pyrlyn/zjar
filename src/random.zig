//! `java/util/Random` and its interface, with the numbers that Java gives for
//! a seed. The two steps of the generator are C, in runtime.c, because they need
//! constants of type `long`. The rest is bytecode, with the calls of methods
//! that a program can override in the order of Java.

const arrays = @import("arrays.zig");
const classfile = @import("classfile.zig");
const library = @import("library.zig");
const streams = @import("streams.zig");
const Method = library.Method;
const Op = library.Op;
const acc = classfile.acc;

const generator_name = "java/util/random/RandomGenerator";
const random_name = "java/util/Random";
const G = "L" ++ generator_name ++ ";";

pub const entries = [_]library.Entry{
    .{
        .name = generator_name,
        .flags = acc.public | acc.interface | acc.abstract,
        .methods = &.{
            .{ .name = "nextLong", .descriptor = "()J", .body = .abstract },
            code("nextInt", "()I", &.{ a(0), draw('J'), bipush, slot(32), lushr, l2i, ireturn }),
            code("nextBoolean", "()Z", &.{ a(0), draw('I'), branch(ifge, 0), iconst_1, ireturn, target(0), iconst_0, ireturn }),
            // 24 and 53 bits after the point.
            code("nextFloat", "()F", &.{ a(0), draw('I'), bipush, slot(8), iushr, i2f, iconst_1, bipush, slot(24), ishl, i2f, fdiv, freturn }),
            code("nextDouble", "()D", &.{ a(0), draw('J'), bipush, slot(11), lushr, l2d, lconst_1, bipush, slot(53), lshl, l2d, ddiv, dreturn }),
            bytes('J'),
            below('I'),
            below('J'),
            below('F'),
            below('D'),
            between('I'),
            between('J'),
            between('F'),
            between('D'),
        },
    },
    .{
        .name = random_name,
        .interfaces = &.{ generator_name, library.serializable },
        .fields = &.{ seed, next_gaussian, has_gaussian },
        .methods = &.{
            constructorOf(random_name, "(J)V", "()V", acc.public, &.{static(random_name, "-any", "()J")}, &.{}),
            constructor("(J)V", acc.public, &.{ a(0), l(1), virtual(random_name, "setSeed", "(J)V") }),
            native("-any", "()J", "zjar_random_seed"),
            native("-first", "(J)J", "zjar_random_first"),
            native("-step", "(J)J", "zjar_random_step"),
            code("setSeed", "(J)V", &.{ a(0), l(1), static(random_name, "-first", "(J)J"), put(random_name, seed), a(0), iconst_0, put(random_name, has_gaussian), @"return" }),
            .{ .flags = acc.protected, .name = "next", .descriptor = "(I)I", .body = .{ .code = &.{
                a(0), a(0),                    take(random_name, seed), static(random_name, "-step", "(J)J"), put(random_name, seed),
                a(0), take(random_name, seed), bipush,                  slot(48),                             i(1),
                isub, lushr,                   l2i,                     ireturn,
            } } },
            bytes('I'),
            code("nextInt", "()I", bits(32) ++ [_]Op{ireturn}),
            // The locals: the bits and the number.
            with(&.{ "I", "I" }, code("nextInt", "(I)I", flat(.{
                iconst_0,                                istore(2), iconst_0,        istore(3),
                positive('I', "bound must be positive"), bits(31),  istore(2),       i(1),
                i(1),                                    iconst_1,  isub,            iand,
                branch(ifne, 2),                         i(1),      i2l,             i(2),
                i2l,                                     lmul,      bipush,          slot(31),
                lshr,                                    l2i,       ireturn,         target(2),
                i(2),                                    i(1),      irem,            istore(3),
                i(2),                                    i(3),      isub,            i(1),
                iconst_1,                                isub,      iadd,            branch(ifge, 3),
                bits(31),                                istore(2), branch(goto, 2), target(3),
                i(3),                                    ireturn,
            }))),
            code("nextLong", "()J", bits(32) ++ [_]Op{ i2l, bipush, slot(32), lshl } ++ bits(32) ++ [_]Op{ i2l, ladd, lreturn }),
            code("nextBoolean", "()Z", bits(1) ++ [_]Op{ireturn}),
            code("nextFloat", "()F", bits(24) ++ [_]Op{ i2f, iconst_1, bipush, slot(24), ishl, i2f, fdiv, freturn }),
            code("nextDouble", "()D", bits(26) ++ [_]Op{ i2l, bipush, slot(27), lshl } ++ bits(27) ++ [_]Op{ i2l, ladd, l2d, lconst_1, bipush, slot(53), lshl, l2d, ddiv, dreturn }),
            // Two at a time, of a point in the circle. The locals: the point and
            // the square of its distance.
            with(&.{ "D", "D", "D" }, code("nextGaussian", "()D", flat(.{
                dconst_0,                                       store('D', 1),
                dconst_0,                                       store('D', 3),
                dconst_0,                                       store('D', 5),
                a(0),                                           take(random_name, has_gaussian),
                branch(ifeq, 0),                                a(0),
                iconst_0,                                       put(random_name, has_gaussian),
                a(0),                                           take(random_name, next_gaussian),
                dreturn,                                        target(0),
                coordinate,                                     store('D', 1),
                coordinate,                                     store('D', 3),
                get('D', 1),                                    get('D', 1),
                dmul,                                           get('D', 3),
                get('D', 3),                                    dmul,
                dadd,                                           store('D', 5),
                get('D', 5),                                    dconst_1,
                dcmpl,                                          branch(ifge, 0),
                get('D', 5),                                    dconst_0,
                dcmpl,                                          branch(ifeq, 0),
                bipush,                                         slot(0xfe),
                i2d,                                            get('D', 5),
                static("java/lang/StrictMath", "log", "(D)D"),  dmul,
                get('D', 5),                                    ddiv,
                static("java/lang/StrictMath", "sqrt", "(D)D"), store('D', 5),
                a(0),                                           get('D', 3),
                get('D', 5),                                    dmul,
                put(random_name, next_gaussian),                a(0),
                iconst_1,                                       put(random_name, has_gaussian),
                get('D', 1),                                    get('D', 5),
                dmul,                                           dreturn,
            }))),
            whole('I'),
            whole('J'),
            fraction('F'),
            fraction('D'),
        },
    },
};

const seed = library.hidden("seed", "J");
const next_gaussian = library.hidden("nextNextGaussian", "D");
const has_gaussian = library.hidden("haveNextNextGaussian", "Z");

/// From -1 to 1.
const coordinate = [_]Op{ iconst_2, i2d, a(0), draw('D'), dmul, dconst_1, dsub };

fn nameOf(comptime of: u8) []const u8 {
    return switch (of) {
        'I' => "nextInt",
        'J' => "nextLong",
        'F' => "nextFloat",
        'D' => "nextDouble",
        else => unreachable,
    };
}

/// Any number of the type from the generator on the stack.
fn draw(comptime of: u8) Op {
    return .{ .interface = .{ .class = generator_name, .name = nameOf(of), .descriptor = "()" ++ [_]u8{of} } };
}

fn bits(comptime count: u8) []const Op {
    return &.{ a(0), bipush, slot(count), virtual(random_name, "next", "(I)I") };
}

/// The array from the lowest byte of each number on. The locals: the index and
/// the number.
fn bytes(comptime of: u8) Method {
    return with(&.{ "I", &.{of} }, code("nextBytes", "([B)V", flat(.{
        streams.needed(1, "bytes"), iconst_0,                                              istore(2),                      number(of, 0),   store(of, 3),
        target(0),                  i(2),                                                  a(1),                           arraylength,     branch(if_icmpge, 2),
        i(2),                       if (of == 'I') iconst_3 else [_]Op{ bipush, slot(7) }, iand,                           branch(ifne, 1), a(0),
        draw(of),                   store(of, 3),                                          target(1),                      a(1),            i(2),
        get(of, 3),                 if (of == 'I') [_]Op{} else [_]Op{l2i},                i2b,                            bastore,         get(of, 3),
        bipush,                     slot(8),                                               if (of == 'I') ishr else lushr, store(of, 3),    iinc,
        slot(2),                    slot(1),                                               branch(goto, 0),                target(2),       @"return",
    })));
}

/// Throws the exception of Java unless the argument is greater than 0, and for
/// a fraction, finite. Has targets 0 and 1.
fn positive(comptime of: u8, comptime message: []const u8) []const Op {
    return flat(.{ get(of, 1), number(of, 0), compare(of, false, ifle, 0), if (isWhole(of)) branch(goto, 1) else flat(.{ get(of, 1), infinity(of), compare(of, true, iflt, 1) }), target(0), throw(streams.illegal, message), target(1) });
}

/// From 0 up to a bound.
fn below(comptime of: u8) Method {
    return code(nameOf(of), "(" ++ [_]u8{ of, ')', of }, flat(.{
        positive(of, if (isWhole(of)) "bound must be positive" else "bound must be finite and positive"),
        a(0),
        // Adding -0.0 changes nothing.
        number(of, 0),
        if (isWhole(of)) [_]Op{} else [_]Op{op(of, .{ .byte = 0x74 })},
        get(of, 1),
        static(random_name, "-" ++ nameOf(of), "(" ++ G ++ [_]u8{ of, of, ')', of }),
        giveBack(of),
    }));
}

/// From one number up to another one.
fn between(comptime of: u8) Method {
    const bound = 1 + size(of);
    return code(nameOf(of), "(" ++ [_]u8{ of, of, ')', of }, flat(.{
        get(of, 1),
        get(of, bound),
        compare(of, true, ifge, 0),
        if (isWhole(of)) branch(goto, 1) else flat(.{ get(of, bound), get(of, 1), op(of, isub), infinity(of), compare(of, true, iflt, 1) }),
        target(0),
        throw(streams.illegal, "bound must be greater than origin"),
        target(1),
        a(0),
        get(of, 1),
        get(of, bound),
        static(random_name, "-" ++ nameOf(of), "(" ++ G ++ [_]u8{ of, of, ')', of }),
        giveBack(of),
    }));
}

/// Of a generator, an origin and a bound that may be too far from it for the
/// type. The locals: the number, how many there are, and the number without its
/// sign.
fn whole(comptime of: u8) Method {
    const n = size(of);
    const origin = 1;
    const bound = origin + n;
    const given = bound + n;
    const count = given + n;
    const u = count + n;
    const next = [_]Op{ a(0), draw(of) };
    const unsigned = [_]Op{ iconst_1, op(of, iushr), store(of, u) };
    const less_one = [_]Op{ get(of, count), number(of, 1), op(of, isub) };
    return with(&.{ &.{of}, &.{of}, &.{of} }, ranged(of, flat(.{
        next,                       store(of, given),
        get(of, bound),             get(of, origin),
        op(of, isub),               store(of, count),
        number(of, 0),              store(of, u),
        get(of, count),             less_one,
        op(of, iand),               number(of, 0),
        compare(of, true, ifne, 0), get(of, given),
        less_one,                   op(of, iand),
        get(of, origin),            op(of, iadd),
        giveBack(of),               target(0),
        get(of, count),             number(of, 0),
        compare(of, true, ifle, 3), get(of, given),
        unsigned,                   target(1),
        get(of, u),                 get(of, count),
        op(of, irem),               store(of, given),
        get(of, u),                 less_one,
        op(of, iadd),               get(of, given),
        op(of, isub),               number(of, 0),
        compare(of, true, ifge, 2), next,
        unsigned,                   branch(goto, 1),
        target(2),                  get(of, given),
        get(of, origin),            op(of, iadd),
        giveBack(of),
        // Half of the numbers or more are in the range.
                      target(3),
        get(of, given),             get(of, origin),
        compare(of, true, iflt, 4), get(of, given),
        get(of, bound),             compare(of, true, ifge, 4),
        get(of, given),             giveBack(of),
        target(4),                  next,
        store(of, given),           branch(goto, 3),
    })));
}

/// The same for fractions. What rounds up to the bound becomes the number
/// before it, for `float` as Java finds it: right only above 0.
fn fraction(comptime of: u8) Method {
    const origin = 1;
    const bound = origin + size(of);
    const given = bound + size(of);
    const before = if (of == 'F')
        [_]Op{ static("java/lang/Float", "floatToIntBits", "(F)I"), iconst_1, isub, static("java/lang/Float", "intBitsToFloat", "(I)F") }
    else
        [_]Op{ get(of, origin), static("java/lang/Math", "nextAfter", "(DD)D") };
    return with(&.{&.{of}}, ranged(of, flat(.{
        a(0),            draw(of),     get(of, bound),   get(of, origin), op(of, isub),   op(of, imul),
        get(of, origin), op(of, iadd), store(of, given), get(of, given),  get(of, bound), compare(of, false, ifge, 0),
        get(of, given),  giveBack(of), target(0),        get(of, bound),  before,         giveBack(of),
    })));
}

fn ranged(comptime of: u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.private | acc.static, .name = "-" ++ nameOf(of), .descriptor = "(" ++ G ++ [_]u8{ of, of, ')', of }, .body = .{ .code = ops } };
}

fn isWhole(comptime of: u8) bool {
    return of == 'I' or of == 'J';
}

fn size(comptime of: u8) u8 {
    return if (of == 'J' or of == 'D') 2 else 1;
}

fn indexOf(comptime of: u8) u8 {
    return switch (of) {
        'I' => 0,
        'J' => 1,
        'F' => 2,
        'D' => 3,
        else => unreachable,
    };
}

/// The instruction for the type that this one for `int` stands for.
fn op(comptime of: u8, comptime int: Op) Op {
    return .{ .byte = int.byte + indexOf(of) };
}

fn store(comptime of: u8, comptime at: u8) Op {
    return .{ .local = .{ .opcode = 0x36 + indexOf(of), .slot = at } };
}

fn number(comptime of: u8, comptime value: u8) Op {
    return .{ .byte = value + ([_]u8{ 0x03, 0x09, 0x0b, 0x0e })[indexOf(of)] };
}

fn giveBack(comptime of: u8) Op {
    return op(of, ireturn);
}

fn infinity(comptime of: u8) [3]Op {
    return .{ number(of, 1), number(of, 0), op(of, .{ .byte = 0x6c }) };
}

/// Goes to the target if the first of two numbers compares so to the second.
/// One that is NaN is the greater or the less of them.
fn compare(comptime of: u8, comptime nan_is_greater: bool, comptime opcode: u8, comptime to: u8) []const Op {
    if (of == 'I') return &.{branch(opcode + (if_icmpeq - ifeq), to)};
    return &.{ if (of == 'J') lcmp else .{ .byte = 0x95 + 2 * (indexOf(of) - 2) + @as(u8, @intFromBool(nan_is_greater)) }, branch(opcode, to) };
}

const constructor = streams.constructor;
const constructorOf = streams.constructorOf;
const flat = streams.flat;
const throw = streams.throw;
const code = streams.code;
const native = streams.native;
const with = streams.with;
const take = streams.take;
const put = streams.put;
const virtual = streams.virtual;
const static = streams.static;
const slot = streams.slot;
const l = streams.l;
const a = streams.a;
const i = streams.i;
const istore = streams.istore;
const branch = streams.branch;
const target = streams.target;
const iconst_0 = streams.iconst_0;
const iconst_1 = streams.iconst_1;
const iconst_2: Op = .{ .byte = 0x05 };
const iconst_3: Op = .{ .byte = 0x06 };
const lconst_1: Op = .{ .byte = 0x0a };
const dconst_0: Op = .{ .byte = 0x0e };
const dconst_1: Op = .{ .byte = 0x0f };
const bipush = streams.bipush;
const bastore = streams.bastore;
const get = arrays.get;
const iadd = streams.iadd;
const ladd: Op = .{ .byte = 0x61 };
const dadd: Op = .{ .byte = 0x63 };
const isub = streams.isub;
const dsub: Op = .{ .byte = 0x67 };
const imul: Op = .{ .byte = 0x68 };
const lmul: Op = .{ .byte = 0x69 };
const dmul: Op = .{ .byte = 0x6b };
const fdiv: Op = .{ .byte = 0x6e };
const ddiv: Op = .{ .byte = 0x6f };
const irem: Op = .{ .byte = 0x70 };
const ishl: Op = .{ .byte = 0x78 };
const lshl: Op = .{ .byte = 0x79 };
const ishr: Op = .{ .byte = 0x7a };
const lshr = streams.lshr;
const iushr: Op = .{ .byte = 0x7c };
const lushr: Op = .{ .byte = 0x7d };
const iand = streams.iand;
const iinc = streams.iinc;
const i2l: Op = .{ .byte = 0x85 };
const i2f: Op = .{ .byte = 0x86 };
const i2d: Op = .{ .byte = 0x87 };
const l2i = streams.l2i;
const l2d: Op = .{ .byte = 0x8a };
const i2b: Op = .{ .byte = 0x91 };
const lcmp: Op = .{ .byte = 0x94 };
const dcmpl: Op = .{ .byte = 0x97 };
const ireturn = streams.ireturn;
const lreturn: Op = .{ .byte = 0xad };
const freturn: Op = .{ .byte = 0xae };
const dreturn: Op = .{ .byte = 0xaf };
const @"return" = streams.@"return";
const arraylength = streams.arraylength;
const ifeq = streams.ifeq;
const ifne = streams.ifne;
const iflt = streams.iflt;
const ifge = streams.ifge;
const ifle = streams.ifle;
const if_icmpeq = streams.if_icmpeq;
const if_icmpge = streams.if_icmpge;
const goto = streams.goto;
