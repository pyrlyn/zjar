//! Opcode table (plan.md sections 2 and 3.2).
//!
//! Every JVM opcode byte is classified here. `supported` is the subset
//! `zjar build` may compile. A real opcode with `supported == false` is a
//! correct class file this stage refuses. A byte that is not an opcode is
//! malformed input, not an unsupported feature.
//!
//! `idiv`, `irem`, `ldiv` and `lrem` are supported because the verifier
//! refuses exception handlers: a zero divisor always ends the program with
//! an uncaught `ArithmeticException` (plan.md section 12).
//!
//! The instructions for fields are supported for fields of primitive types,
//! arrays of them, `Object` and classes of the JAR. The other `getstatic` and
//! every `invokedynamic` belong to printing and to `+` with a string. Any
//! other use is refused by the verifier, not by this table.

const Form = enum {
    /// Not an instruction. Includes the reserved debugger and implementation-defined bytes.
    invalid,
    /// `len` is the full instruction size, including the opcode.
    fixed,
    wide,
    tableswitch,
    lookupswitch,
};

pub const Info = struct {
    name: []const u8,
    form: Form,
    /// Full instruction size for `fixed`. Zero for invalid and variable-length forms.
    len: u8,
    supported: bool,
};

const lens = blk: {
    var table: [256]u8 = @splat(0);
    // nop through jsr_w are the contiguous JVM instruction set. Lengths below
    // overwrite this default of one byte.
    var i: u16 = 0;
    while (i <= 0xc9) : (i += 1) table[i] = 1;
    const two = [_]u8{ 0x10, 0x12, 0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38, 0x39, 0x3a, 0xa9, 0xbc };
    for (two) |op| table[op] = 2;
    const three = [_]u8{
        0x11, 0x13, 0x14, 0x84, 0xb2, 0xb3, 0xb4, 0xb5, 0xb6, 0xb7, 0xb8,
        0xbb, 0xbd, 0xc0, 0xc1, 0xc6, 0xc7,
    };
    for (three) |op| table[op] = 3;
    var br: u16 = 0x99;
    while (br <= 0xa8) : (br += 1) table[br] = 3;
    table[0xc5] = 4;
    table[0xb9] = 5;
    table[0xba] = 5;
    table[0xc8] = 5;
    table[0xc9] = 5;
    table[0xaa] = 0;
    table[0xab] = 0;
    table[0xc4] = 0;
    break :blk table;
};

const supported = blk: {
    var table: [256]bool = @splat(false);
    const ops = [_]u8{
        0x00, // nop
        0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08, // iconst
        0x10, 0x11, // bipush sipush
        0x12, 0x13, // ldc ldc_w (int and float constants only; the verifier checks the kind)
        0x15, 0x1a, 0x1b, 0x1c, 0x1d, // iload
        0x09, 0x0a, 0x14, // lconst ldc2_w (not a dynamic constant)
        0x16, 0x1e, 0x1f, 0x20, 0x21, // lload
        0x37, 0x3f, 0x40, 0x41, 0x42, // lstore
        0x61, 0x65, 0x69, 0x6d, 0x71, 0x75, // ladd lsub lmul ldiv lrem lneg
        0x79, 0x7b, 0x7d, // lshl lshr lushr
        0x7f, 0x81, 0x83, // land lor lxor
        0x85, 0x88, 0x94, // i2l l2i lcmp
        0x0e, 0x0f, // dconst
        0x18, 0x26, 0x27, 0x28, 0x29, // dload
        0x39, 0x47, 0x48, 0x49, 0x4a, // dstore
        0x63, 0x67, 0x6b, 0x6f, 0x73, 0x77, // dadd dsub dmul ddiv drem dneg
        0x87, 0x8a, 0x8e, 0x8f, // i2d l2d d2i d2l
        0x97, 0x98, // dcmpl dcmpg
        0x0b, 0x0c, 0x0d, // fconst
        0x17, 0x22, 0x23, 0x24, 0x25, // fload
        0x38, 0x43, 0x44, 0x45, 0x46, // fstore
        0x62, 0x66, 0x6a, 0x6e, 0x72, 0x76, // fadd fsub fmul fdiv frem fneg
        0x86, 0x89, 0x8b, 0x8c, 0x8d, 0x90, // i2f l2f f2i f2l f2d d2f
        0x95, 0x96, // fcmpl fcmpg
        0x01, 0x19, 0x2a, 0x2b, 0x2c, 0x2d, // aconst_null, aload
        0x3a, 0x4b, 0x4c, 0x4d, 0x4e, // astore
        0x2e, 0x2f, 0x30, 0x31, 0x33, 0x34, 0x35, // array loads, not aaload
        0x4f, 0x50, 0x51, 0x52, 0x54, 0x55, 0x56, // array stores, not aastore
        0xa5, 0xa6, 0xb0, 0xc6, 0xc7, // references: if_acmp, areturn, ifnull
        0xbc, 0xbd, 0xc5, 0xbe, 0xbf, // newarray anewarray multianewarray arraylength athrow
        0xc2, 0xc3, // monitorenter monitorexit
        0x32, 0x53, // aaload aastore
        0x36, 0x3b, 0x3c, 0x3d, 0x3e, // istore
        0x84, // iinc
        0xc4, // wide, of the supported instructions it can modify
        0x57, 0x58, 0x59, 0x5a, 0x5b, 0x5c, 0x5d, 0x5e, 0x5f, // pop pop2 dup* swap
        0x91, 0x92, 0x93, // i2b i2c i2s
        0x60, 0x64, 0x68, 0x6c, 0x70, 0x74, // iadd isub imul idiv irem ineg
        0x78, 0x7a, 0x7c, // ishl ishr iushr
        0x7e, 0x80, 0x82, // iand ior ixor
        0x99, 0x9a, 0x9b, 0x9c, 0x9d, 0x9e, // if*
        0x9f, 0xa0, 0xa1, 0xa2, 0xa3, 0xa4, // if_icmp*
        0xa7, 0xc8, // goto goto_w
        0xaa, 0xab, // tableswitch lookupswitch
        0xac, 0xad, 0xae, 0xaf, 0xb1, // ireturn lreturn freturn dreturn return
        0xb2, 0xb3, 0xb4, 0xb5, // getstatic putstatic getfield putfield
        0xb7, // invokespecial
        0xbb, // new, of a class in this JAR or Object
        0xb6, // invokevirtual
        0xb8, // invokestatic of a subset descriptor in this JAR
        0xb9, // invokeinterface in this JAR
        0xba, // invokedynamic for `+` with a string
        0xc0, 0xc1, // checkcast instanceof
    };
    for (ops) |op| table[op] = true;
    break :blk table;
};

const names = blk: {
    var table: [256][]const u8 = @splat("");
    const rows = [_]struct { u8, []const u8 }{
        .{ 0x00, "nop" },
        .{ 0x01, "aconst_null" },
        .{ 0x02, "iconst_m1" },
        .{ 0x03, "iconst_0" },
        .{ 0x04, "iconst_1" },
        .{ 0x05, "iconst_2" },
        .{ 0x06, "iconst_3" },
        .{ 0x07, "iconst_4" },
        .{ 0x08, "iconst_5" },
        .{ 0x09, "lconst_0" },
        .{ 0x0a, "lconst_1" },
        .{ 0x0b, "fconst_0" },
        .{ 0x0c, "fconst_1" },
        .{ 0x0d, "fconst_2" },
        .{ 0x0e, "dconst_0" },
        .{ 0x0f, "dconst_1" },
        .{ 0x10, "bipush" },
        .{ 0x11, "sipush" },
        .{ 0x12, "ldc" },
        .{ 0x13, "ldc_w" },
        .{ 0x14, "ldc2_w" },
        .{ 0x15, "iload" },
        .{ 0x16, "lload" },
        .{ 0x17, "fload" },
        .{ 0x18, "dload" },
        .{ 0x19, "aload" },
        .{ 0x1a, "iload_0" },
        .{ 0x1b, "iload_1" },
        .{ 0x1c, "iload_2" },
        .{ 0x1d, "iload_3" },
        .{ 0x1e, "lload_0" },
        .{ 0x1f, "lload_1" },
        .{ 0x20, "lload_2" },
        .{ 0x21, "lload_3" },
        .{ 0x22, "fload_0" },
        .{ 0x23, "fload_1" },
        .{ 0x24, "fload_2" },
        .{ 0x25, "fload_3" },
        .{ 0x26, "dload_0" },
        .{ 0x27, "dload_1" },
        .{ 0x28, "dload_2" },
        .{ 0x29, "dload_3" },
        .{ 0x2a, "aload_0" },
        .{ 0x2b, "aload_1" },
        .{ 0x2c, "aload_2" },
        .{ 0x2d, "aload_3" },
        .{ 0x2e, "iaload" },
        .{ 0x2f, "laload" },
        .{ 0x30, "faload" },
        .{ 0x31, "daload" },
        .{ 0x32, "aaload" },
        .{ 0x33, "baload" },
        .{ 0x34, "caload" },
        .{ 0x35, "saload" },
        .{ 0x36, "istore" },
        .{ 0x37, "lstore" },
        .{ 0x38, "fstore" },
        .{ 0x39, "dstore" },
        .{ 0x3a, "astore" },
        .{ 0x3b, "istore_0" },
        .{ 0x3c, "istore_1" },
        .{ 0x3d, "istore_2" },
        .{ 0x3e, "istore_3" },
        .{ 0x3f, "lstore_0" },
        .{ 0x40, "lstore_1" },
        .{ 0x41, "lstore_2" },
        .{ 0x42, "lstore_3" },
        .{ 0x43, "fstore_0" },
        .{ 0x44, "fstore_1" },
        .{ 0x45, "fstore_2" },
        .{ 0x46, "fstore_3" },
        .{ 0x47, "dstore_0" },
        .{ 0x48, "dstore_1" },
        .{ 0x49, "dstore_2" },
        .{ 0x4a, "dstore_3" },
        .{ 0x4b, "astore_0" },
        .{ 0x4c, "astore_1" },
        .{ 0x4d, "astore_2" },
        .{ 0x4e, "astore_3" },
        .{ 0x4f, "iastore" },
        .{ 0x50, "lastore" },
        .{ 0x51, "fastore" },
        .{ 0x52, "dastore" },
        .{ 0x53, "aastore" },
        .{ 0x54, "bastore" },
        .{ 0x55, "castore" },
        .{ 0x56, "sastore" },
        .{ 0x57, "pop" },
        .{ 0x58, "pop2" },
        .{ 0x59, "dup" },
        .{ 0x5a, "dup_x1" },
        .{ 0x5b, "dup_x2" },
        .{ 0x5c, "dup2" },
        .{ 0x5d, "dup2_x1" },
        .{ 0x5e, "dup2_x2" },
        .{ 0x5f, "swap" },
        .{ 0x60, "iadd" },
        .{ 0x61, "ladd" },
        .{ 0x62, "fadd" },
        .{ 0x63, "dadd" },
        .{ 0x64, "isub" },
        .{ 0x65, "lsub" },
        .{ 0x66, "fsub" },
        .{ 0x67, "dsub" },
        .{ 0x68, "imul" },
        .{ 0x69, "lmul" },
        .{ 0x6a, "fmul" },
        .{ 0x6b, "dmul" },
        .{ 0x6c, "idiv" },
        .{ 0x6d, "ldiv" },
        .{ 0x6e, "fdiv" },
        .{ 0x6f, "ddiv" },
        .{ 0x70, "irem" },
        .{ 0x71, "lrem" },
        .{ 0x72, "frem" },
        .{ 0x73, "drem" },
        .{ 0x74, "ineg" },
        .{ 0x75, "lneg" },
        .{ 0x76, "fneg" },
        .{ 0x77, "dneg" },
        .{ 0x78, "ishl" },
        .{ 0x79, "lshl" },
        .{ 0x7a, "ishr" },
        .{ 0x7b, "lshr" },
        .{ 0x7c, "iushr" },
        .{ 0x7d, "lushr" },
        .{ 0x7e, "iand" },
        .{ 0x7f, "land" },
        .{ 0x80, "ior" },
        .{ 0x81, "lor" },
        .{ 0x82, "ixor" },
        .{ 0x83, "lxor" },
        .{ 0x84, "iinc" },
        .{ 0x85, "i2l" },
        .{ 0x86, "i2f" },
        .{ 0x87, "i2d" },
        .{ 0x88, "l2i" },
        .{ 0x89, "l2f" },
        .{ 0x8a, "l2d" },
        .{ 0x8b, "f2i" },
        .{ 0x8c, "f2l" },
        .{ 0x8d, "f2d" },
        .{ 0x8e, "d2i" },
        .{ 0x8f, "d2l" },
        .{ 0x90, "d2f" },
        .{ 0x91, "i2b" },
        .{ 0x92, "i2c" },
        .{ 0x93, "i2s" },
        .{ 0x94, "lcmp" },
        .{ 0x95, "fcmpl" },
        .{ 0x96, "fcmpg" },
        .{ 0x97, "dcmpl" },
        .{ 0x98, "dcmpg" },
        .{ 0x99, "ifeq" },
        .{ 0x9a, "ifne" },
        .{ 0x9b, "iflt" },
        .{ 0x9c, "ifge" },
        .{ 0x9d, "ifgt" },
        .{ 0x9e, "ifle" },
        .{ 0x9f, "if_icmpeq" },
        .{ 0xa0, "if_icmpne" },
        .{ 0xa1, "if_icmplt" },
        .{ 0xa2, "if_icmpge" },
        .{ 0xa3, "if_icmpgt" },
        .{ 0xa4, "if_icmple" },
        .{ 0xa5, "if_acmpeq" },
        .{ 0xa6, "if_acmpne" },
        .{ 0xa7, "goto" },
        .{ 0xa8, "jsr" },
        .{ 0xa9, "ret" },
        .{ 0xaa, "tableswitch" },
        .{ 0xab, "lookupswitch" },
        .{ 0xac, "ireturn" },
        .{ 0xad, "lreturn" },
        .{ 0xae, "freturn" },
        .{ 0xaf, "dreturn" },
        .{ 0xb0, "areturn" },
        .{ 0xb1, "return" },
        .{ 0xb2, "getstatic" },
        .{ 0xb3, "putstatic" },
        .{ 0xb4, "getfield" },
        .{ 0xb5, "putfield" },
        .{ 0xb6, "invokevirtual" },
        .{ 0xb7, "invokespecial" },
        .{ 0xb8, "invokestatic" },
        .{ 0xb9, "invokeinterface" },
        .{ 0xba, "invokedynamic" },
        .{ 0xbb, "new" },
        .{ 0xbc, "newarray" },
        .{ 0xbd, "anewarray" },
        .{ 0xbe, "arraylength" },
        .{ 0xbf, "athrow" },
        .{ 0xc0, "checkcast" },
        .{ 0xc1, "instanceof" },
        .{ 0xc2, "monitorenter" },
        .{ 0xc3, "monitorexit" },
        .{ 0xc4, "wide" },
        .{ 0xc5, "multianewarray" },
        .{ 0xc6, "ifnull" },
        .{ 0xc7, "ifnonnull" },
        .{ 0xc8, "goto_w" },
        .{ 0xc9, "jsr_w" },
    };
    for (rows) |row| table[row[0]] = row[1];
    break :blk table;
};

pub fn describe(op: u8) Info {
    const form: Form = switch (op) {
        0xc4 => .wide,
        0xaa => .tableswitch,
        0xab => .lookupswitch,
        else => if (lens[op] == 0) .invalid else .fixed,
    };
    return .{
        .name = if (names[op].len == 0) "unknown" else names[op],
        .form = form,
        .len = lens[op],
        .supported = supported[op],
    };
}

const t = @import("std").testing;

test "opcode table classifies every byte" {
    var valid: usize = 0;
    for (0..256) |i| {
        const op: u8 = @intCast(i);
        const info = describe(op);
        switch (info.form) {
            .invalid => {
                try t.expect(!info.supported);
                try t.expectEqual(@as(u8, 0), info.len);
                try t.expectEqualStrings("unknown", info.name);
            },
            .fixed => {
                try t.expect(info.len >= 1);
                try t.expect(!stdEqlEmpty(info.name));
                valid += 1;
            },
            .wide, .tableswitch, .lookupswitch => {
                try t.expectEqual(@as(u8, 0), info.len);
                try t.expect(!stdEqlEmpty(info.name));
                valid += 1;
            },
        }
    }
    // nop .. jsr_w, with no holes.
    try t.expectEqual(@as(usize, 0xca), valid);
    try t.expect(describe(0x60).supported); // iadd
    for ([_]u8{ 0x6c, 0x6d, 0x70, 0x71 }) |op| try t.expect(describe(op).supported); // idiv ldiv irem lrem
    try t.expect(describe(0x6f).supported); // ddiv
    try t.expect(describe(0x73).supported); // drem
    try t.expect(describe(0x6e).supported); // fdiv
    try t.expect(describe(0x72).supported); // frem
    try t.expect(describe(0xbb).supported); // new
    try t.expect(describe(0xbf).supported); // athrow
    try t.expectEqualStrings("idiv", describe(0x6c).name);
    try t.expectEqualStrings("unknown", describe(0xca).name);
}

test "docs/support.md lists exactly the supported instructions" {
    const std = @import("std");
    var listed: [256]bool = @splat(false);
    var lines = std.mem.splitScalar(u8, @embedFile("support.md"), '\n');
    while (lines.next()) |line| {
        // | `0x60` | `iadd` | ... |
        if (!std.mem.startsWith(u8, line, "| `0x")) continue;
        const op = try std.fmt.parseInt(u8, line[5..7], 16);
        const name = line["| `0x60` | `".len..];
        try t.expectEqualStrings(describe(op).name, name[0..std.mem.indexOfScalar(u8, name, '`').?]);
        try t.expect(!listed[op]);
        listed[op] = true;
    }
    for (0..256) |op| try t.expectEqual(supported[op], listed[op]);

    // docs/matrix.md has the others, so each instruction is in one of them.
    lines = std.mem.splitScalar(u8, @embedFile("matrix.md"), '\n');
    while (lines.next()) |line| {
        if (!std.mem.startsWith(u8, line, "| `0x")) continue;
        const op = try std.fmt.parseInt(u8, line[5..7], 16);
        const name = line["| `0x60` | `".len..];
        try t.expectEqualStrings(describe(op).name, name[0..std.mem.indexOfScalar(u8, name, '`').?]);
        try t.expect(!listed[op]);
        listed[op] = true;
    }
    for (0..256) |op| try t.expectEqual(describe(@intCast(op)).form != .invalid, listed[op]);
}

fn stdEqlEmpty(s: []const u8) bool {
    return s.len == 0 or stdMemEql(s, "unknown");
}

fn stdMemEql(a: []const u8, b: []const u8) bool {
    return @import("std").mem.eql(u8, a, b);
}
