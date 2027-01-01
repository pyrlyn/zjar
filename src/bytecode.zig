//! Instruction decoder and verifier for the supported subset.
//!
//! Decoding covers every JVM opcode length, including instructions this
//! stage will not compile, so a truncated instruction is not confused with
//! an unsupported one. Verification walks the code reachable from the method
//! entry, then the rest from its frames, because the JVM verifies dead code
//! too. An unsupported instruction there is not a refusal, since dead code is
//! not compiled, but it ends the check of its block.
//!
//! At each reachable branch target the inferred locals and operand stack
//! must be assignable to the corresponding StackMapTable frame. A live
//! int is assignable to `top`, which is how javac marks a dead local.
//! The verifier rejects missing or inconsistent required frames without
//! synthesizing replacements.
//!
//! Locals and the stack are kept slot by slot, as the JVM numbers them: a
//! long is `long` followed by `long2`, a double is `double` followed by
//! `double2`, and no instruction may separate them. A float takes one slot.
//!
//! Type states are kept only where a block starts, and their total size per
//! method is limited, so a forged `max_locals` or frame list cannot exhaust
//! memory.

const std = @import("std");
const Allocator = std.mem.Allocator;
const classfile = @import("classfile.zig");
const dynamic_zig = @import("dynamic.zig");
const npe = @import("npe.zig");
const opcode = @import("opcode.zig");
const program = @import("program.zig");
const library = @import("library.zig");
const throwable = library.throwable;

pub const VerifyError = error{
    TruncatedInstruction,
    BadOpcode,
    BadBranchTarget,
    BadSwitch,
    BadWide,
    FallOffCode,
    BadLocalIndex,
    BadStack,
    StackOverflow,
    MissingStackMap,
    InconsistentStackMap,
    BadStackMap,
    BadReturn,
    BadConstant,
    BadVariableRange,
    BadArrayType,
    BadExceptionHandler,
    UnsupportedOpcode,
    UnsupportedConstant,
    UnsupportedField,
    UnsupportedInvoke,
    UnsupportedSignature,
    UnsupportedExceptionHandler,
    UnsupportedType,
    UnresolvedMethod,
    IllegalAccess,
    MethodTooLarge,
    OutOfMemory,
};

/// Where a decode or verify error was found.
pub const Spot = struct {
    bytecode_offset: ?u16 = null,
    class_file_offset: ?usize = null,
    opcode_name: ?[]const u8 = null,
};

pub const Ty = union(enum) {
    top,
    int,
    /// The first slot of a long.
    long,
    /// The second one. It always follows `long`.
    long2,
    /// The first slot of a double.
    double,
    /// The second one. It always follows `double`.
    double2,
    float,
    /// A class of the JAR, `Object` or an array that the program can have.
    object: []const u8,
    /// Another class or array, which only a frame can name. The compiled
    /// program has no such object.
    foreign: []const u8,
    /// An object of one of these classes and arrays, where paths of a method
    /// without frames meet. None of them fits another one.
    either: []const []const u8,
    null,
    /// The null at this offset, which stands for the address of a `jsr`.
    address: u16,
    /// `this` in a constructor that has not called another one yet.
    uninit_this,
    /// What the `new` at this offset made, before its constructor was called.
    uninit: u16,

    /// Whether a value of this type is a reference that the compiled program
    /// holds.
    pub fn isReference(ty: Ty) bool {
        return switch (ty) {
            .null, .object, .either, .uninit_this, .uninit => true,
            else => false,
        };
    }

    /// Whether the value is an object that no constructor has seen.
    fn isUninit(ty: Ty) bool {
        return ty == .uninit_this or ty == .uninit;
    }

    /// What the slot after this one holds, if the value takes two.
    fn second(ty: Ty) ?Ty {
        return switch (ty) {
            .long => .long2,
            .double => .double2,
            else => null,
        };
    }

    fn isSecond(ty: Ty) bool {
        return ty == .long2 or ty == .double2;
    }
};

/// The types a value can have outside the verifier. Types narrower than int
/// are ints here.
pub const Prim = enum {
    int,
    long,
    double,
    float,
    /// An object, or null.
    ref,

    pub fn slots(p: Prim) u2 {
        return switch (p) {
            .int, .float, .ref => 1,
            .long, .double => 2,
        };
    }

    /// The type of its first slot. Not for `ref`, where the class matters.
    fn first(p: Prim) Ty {
        return switch (p) {
            .int => .int,
            .long => .long,
            .double => .double,
            .float => .float,
            .ref => unreachable,
        };
    }

    /// Null for void.
    fn ofDescriptor(desc: []const u8) ?Prim {
        return if (desc.len == 1) of(desc[0]) else .ref;
    }

    fn of(descriptor_char: u8) ?Prim {
        return switch (descriptor_char) {
            'B', 'C', 'I', 'S', 'Z' => .int,
            'J' => .long,
            'D' => .double,
            'F' => .float,
            else => null,
        };
    }
};

/// What an array holds. In the order of the `newarray` operand, which starts
/// at 4 (JVMS 6.5 newarray).
pub const Elem = enum {
    boolean,
    char,
    float,
    double,
    byte,
    short,
    int,
    long,
    /// An object, such as another array.
    ref,

    /// Of a field with this type. A field is stored as an element is.
    pub fn ofDescriptor(desc: []const u8) Elem {
        if (desc.len > 1) return .ref;
        return for (std.enums.values(Elem)) |e| {
            if (e != .ref and e.arrayName()[1] == desc[0]) break e;
        } else unreachable;
    }

    /// How many bytes it takes in an object.
    pub fn size(e: Elem) u8 {
        return switch (e) {
            .boolean, .byte => 1,
            .char, .short => 2,
            .int, .float => 4,
            .long, .double, .ref => 8,
        };
    }

    /// Null for what is not an array. `name` is a class name or a descriptor;
    /// they are the same for an array.
    pub fn ofArray(name: []const u8) ?Elem {
        const last = std.mem.trimStart(u8, name, "[");
        const dimensions = name.len - last.len;
        if (dimensions == 0 or last.len == 0) return null;
        if (last.len > 2 and last[0] == 'L') return .ref;
        if (last.len != 1 or Prim.of(last[0]) == null) return null;
        if (dimensions > 1) return .ref;
        return for (std.enums.values(Elem)) |e| {
            if (std.mem.eql(u8, name, e.arrayName())) break e;
        } else unreachable;
    }

    /// Of an array with elements of a primitive type.
    pub fn arrayName(e: Elem) []const u8 {
        return switch (e) {
            .ref => unreachable,
            .boolean => "[Z",
            .char => "[C",
            .float => "[F",
            .double => "[D",
            .byte => "[B",
            .short => "[S",
            .int => "[I",
            .long => "[J",
        };
    }

    /// The type of an element on the stack.
    pub fn prim(e: Elem) Prim {
        return if (e == .ref) .ref else Prim.of(e.arrayName()[1]).?;
    }
};

pub const Cond = enum {
    eq,
    ne,
    lt,
    ge,
    gt,
    le,
    icmpeq,
    icmpne,
    icmplt,
    icmpge,
    icmpgt,
    icmple,
    isnull,
    notnull,
    acmpeq,
    acmpne,

    /// Of references, not of ints.
    pub fn ofRefs(c: Cond) bool {
        return switch (c) {
            .isnull, .notnull, .acmpeq, .acmpne => true,
            else => false,
        };
    }

    pub fn pops(c: Cond) u8 {
        return switch (c) {
            .eq, .ne, .lt, .ge, .gt, .le, .isnull, .notnull => 1,
            else => 2,
        };
    }
};

pub const Bin = enum {
    add,
    sub,
    mul,
    @"and",
    @"or",
    xor,
    shl,
    shr,
    ushr,
    /// Of integers: signed, rounding toward zero. A zero divisor throws
    /// `ArithmeticException`; `MIN_VALUE / -1` is `MIN_VALUE`. Of floats and
    /// doubles it cannot throw.
    div,
    /// Has the sign of the dividend. Of integers: a zero divisor throws
    /// `ArithmeticException`; `MIN_VALUE % -1` is 0. Of floats and doubles:
    /// exact, from a quotient rounded toward zero (C `fmod`, not the IEEE 754
    /// remainder), and it cannot throw.
    rem,

    pub fn isShift(op: Bin) bool {
        return op == .shl or op == .shr or op == .ushr;
    }
};

/// Conversions between types that are values here. `Narrow` has the others.
pub const Conv = enum {
    i2l,
    i2d,
    l2i,
    l2d,
    /// NaN gives 0 and a value out of range the nearest limit (JVMS 6.5 d2i).
    d2i,
    d2l,
    i2f,
    l2f,
    /// As `d2i` and `d2l`.
    f2i,
    f2l,
    /// Exact: every float is a double.
    f2d,
    /// Rounds to the nearest float, ties to even (JVMS 6.5 d2f).
    d2f,

    pub fn from(c: Conv) Prim {
        return switch (c) {
            .i2l, .i2d, .i2f => .int,
            .l2i, .l2d, .l2f => .long,
            .d2i, .d2l, .d2f => .double,
            .f2i, .f2l, .f2d => .float,
        };
    }

    pub fn to(c: Conv) Prim {
        return switch (c) {
            .l2i, .d2i, .f2i => .int,
            .i2l, .d2l, .f2l => .long,
            .i2d, .l2d, .f2d => .double,
            .i2f, .l2f, .d2f => .float,
        };
    }
};

pub const Cmp = enum {
    lcmp,
    /// -1 if an operand is NaN.
    dcmpl,
    /// 1 if an operand is NaN.
    dcmpg,
    fcmpl,
    fcmpg,

    pub fn operand(c: Cmp) Prim {
        return switch (c) {
            .lcmp => .long,
            .dcmpl, .dcmpg => .double,
            .fcmpl, .fcmpg => .float,
        };
    }
};

/// Instructions that only move stack slots. The forms of JVMS 6.5 for
/// category 2 values move the same slots as the forms for two category 1
/// values; the verifier refuses to separate the slots of a
/// long or a double.
pub const Shuffle = enum {
    pop,
    pop2,
    dup,
    dup_x1,
    dup_x2,
    dup2,
    dup2_x1,
    dup2_x2,
    swap,

    pub const max_take = 4;

    pub const Shape = struct {
        /// How many slots are taken off the stack.
        take: u8,
        /// What is put back, bottom first, as indices into the taken slots
        /// (0 is the deepest).
        put: []const u8,
    };

    pub fn shape(s: Shuffle) Shape {
        return switch (s) {
            .pop => .{ .take = 1, .put = &.{} },
            .pop2 => .{ .take = 2, .put = &.{} },
            .dup => .{ .take = 1, .put = &.{ 0, 0 } },
            .dup_x1 => .{ .take = 2, .put = &.{ 1, 0, 1 } },
            .dup_x2 => .{ .take = 3, .put = &.{ 2, 0, 1, 2 } },
            .dup2 => .{ .take = 2, .put = &.{ 0, 1, 0, 1 } },
            .dup2_x1 => .{ .take = 3, .put = &.{ 1, 2, 0, 1, 2 } },
            .dup2_x2 => .{ .take = 4, .put = &.{ 2, 3, 0, 1, 2, 3 } },
            .swap => .{ .take = 2, .put = &.{ 1, 0 } },
        };
    }
};

/// The types narrower than int. Their values are ints on the stack.
pub const Narrow = enum {
    byte,
    char,
    short,
    boolean,

    /// What a constant of this type in the class file stands for.
    pub fn of(n: Narrow, v: i32) i32 {
        return switch (n) {
            .byte => @as(i8, @truncate(v)),
            .char => @as(u16, @truncate(@as(u32, @bitCast(v)))),
            .short => @as(i16, @truncate(v)),
            .boolean => v & 1,
        };
    }

    /// The narrowing `ireturn` does for a method with this descriptor
    /// (JVMS 6.5 ireturn), or null when the result is an int. `putstatic`
    /// does the same for a field.
    pub fn ofResult(desc: []const u8) ?Narrow {
        if (desc.len > 1 and desc[desc.len - 2] == '[') return null;
        return switch (desc[desc.len - 1]) {
            'B' => .byte,
            'C' => .char,
            'S' => .short,
            'Z' => .boolean,
            else => null,
        };
    }
};

pub const Switch = struct {
    default: u16,
    /// Strictly increasing. `targets[i]` belongs to `keys[i]`.
    keys: []const i32,
    targets: []const u16,
};

/// The initialization of a class that an instruction needs.
pub const Init = struct {
    /// Into `Program.inits`.
    index: usize,
    /// It has at least started when the instruction runs. It may have failed.
    started: bool,
};

pub const Call = struct {
    class_name: []const u8,
    method_name: []const u8,
    descriptor: []const u8,
    how: How = .static,
    /// The instruction says that the class is an interface.
    interface: bool = false,
    /// What runs, and what may still have to run before it. Filled by the
    /// loader.
    target: Target = .{ .method = 0 },
    init: ?Init = null,
    /// As in `Access`. Not for a static method or a constructor.
    message: []const u8 = "",
    /// For a static method that dynamic.zig wrote for a call of an object, its
    /// first argument: what the program calls.
    named: ?Named = null,
    /// Only for a constructor of `String`.
    made: ?Made = null,
    /// The number of the module that calls, if the method depends on it.
    caller: ?u32 = null,

    /// A string cannot change, and its size depends on the arguments. So `new`
    /// pushes null, and a static method of library.zig makes the string for
    /// the constructor. These locals and stack slots get it.
    pub const Made = struct { locals: []const usize, stack: []const usize };

    pub const Named = struct { class_name: []const u8, method_name: []const u8, descriptor: []const u8 };

    /// The object is below the arguments, except for a static method.
    /// `special` is `invokespecial` of a method.
    pub const How = enum { static, constructor, special, virtual };

    pub const Target = union(enum) {
        /// Index into `Program.methods`.
        method: usize,
        /// Index into `Program.selectors`: the class of the object decides.
        selector: usize,
    };

    pub fn receiver(c: Call) bool {
        return c.how != .static;
    }

    /// Whether the object can be null.
    pub fn throws(c: Call) bool {
        return c.how == .special or c.how == .virtual or c.named != null;
    }
};

/// A field, as indices into `Classes.list` and the fields of that class.
pub const FieldAt = struct { class_index: usize, field_index: usize };

/// A use of a field of an object.
pub const Field = struct {
    class_name: []const u8,
    name: []const u8,
    descriptor: []const u8,
    /// The loader fills this in, and `offset`: where it is in the object.
    declared: FieldAt = .{ .class_index = 0, .field_index = 0 },
    offset: u32 = 0,
    /// Index into `Program.weak` or `library.referent`, if the field is weak. Filled by the loader.
    weak: ?usize = null,
    /// As in `Access`.
    message: []const u8 = "",

    pub fn elem(f: Field) Elem {
        return .ofDescriptor(f.descriptor);
    }
};

/// A use of a static field.
pub const StaticField = struct {
    class_name: []const u8,
    name: []const u8,
    descriptor: []const u8,
    /// Index into `Program.fields`. Filled by the loader.
    index: usize = 0,
    /// As in `Call`.
    init: ?Init = null,

    pub fn prim(f: StaticField) Prim {
        return Prim.ofDescriptor(f.descriptor).?;
    }
};

/// `slot` is the first one for a long or a double.
pub const Var = struct { slot: u16, ty: Prim };

/// An instruction that throws a `NullPointerException` without an array.
pub const Access = struct {
    elem: Elem,
    /// Whether a store asks the array if it can hold the object.
    check: bool = false,
    /// The message of that exception. Filled when the method is verified.
    message: []const u8 = "",
};

pub const TypeTest = struct {
    /// Of a class in the JAR, `Object` or an array.
    class_name: []const u8,
    /// Index into `Program.tests`, filled by the loader.
    index: usize = 0,
};

pub const InstOp = union(enum) {
    nop,
    null,
    new_object: struct {
        class_name: []const u8,
        /// Index into `Program.classes`, and `init` as in `Call`. Filled by
        /// the loader.
        index: usize = 0,
        init: ?Init = null,
    },
    get_field: Field,
    put_field: Field,
    check_cast: TypeTest,
    instance_of: TypeTest,
    /// `sizes` is how many lengths are on the stack: `multianewarray` makes the
    /// arrays in the array too.
    /// `index` is into `Program.arrays`, set when the array is resolved.
    new_array: struct { class_name: []const u8, sizes: u8 = 1, index: usize = 0 },
    array_load: Access,
    array_store: Access,
    /// The type of the elements does not matter.
    array_length: Access,
    iconst: i32,
    lconst: i64,
    /// The bits, so that the sign of a zero and a NaN survive.
    dconst: u64,
    /// The bits, as for a double.
    fconst: u32,
    /// The constant in modified UTF-8. `index` is into `Program.strings`,
    /// filled by the loader.
    string: struct { text: []const u8, index: usize = 0 },
    /// The object of `java/lang/Class` for a class or an array, or for the
    /// primitive type of `library.primitiveType`. `index` is into
    /// `Program.class_objects`, filled by the loader.
    class: struct { class_name: []const u8, index: usize = 0 },
    load: Var,
    store: Var,
    iinc: struct { local: u16, by: i16 },
    /// The count of a shift is an int for both types.
    bin: struct { op: Bin, ty: Prim },
    neg: Prim,
    conv: Conv,
    cmp: Cmp,
    shuffle: Shuffle,
    narrow: Narrow,
    branch: struct { cond: Cond, target: u16 },
    goto: u16,
    @"switch": *const Switch,
    ret,
    ret_value: Prim,
    get_static: StaticField,
    put_static: StaticField,
    text: Text,
    call: Call,
    throw: struct {
        /// As in `Access`.
        message: []const u8 = "",
    },
    monitor: struct {
        enter: bool,
        /// As in `Access`.
        message: []const u8 = "",
    },
};

/// A string that is made of values, one after the other, as `javac` writes `+`.
pub const Text = struct {
    /// What the instruction pops.
    args: []const Kind,
    parts: []Part,

    pub const Part = union(enum) {
        /// Index into `args`.
        arg: usize,
        /// As `InstOp.string`.
        constant: struct { text: []const u8, index: usize = 0 },
    };

    /// How Java writes a value.
    pub const Kind = enum {
        int,
        long,
        float,
        double,
        char,
        boolean,
        string,
        /// An object of a class for a primitive type.
        box,

        pub fn ofDescriptor(desc: []const u8) ?Kind {
            return switch (desc[0]) {
                'I', 'S', 'B' => .int,
                'J' => .long,
                'F' => .float,
                'D' => .double,
                'C' => .char,
                'Z' => .boolean,
                else => if (std.mem.eql(u8, desc, "L" ++ library.string ++ ";")) .string else if (library.isBox(desc)) .box else null,
            };
        }

        pub fn prim(kind: Kind) Prim {
            return switch (kind) {
                .int, .char, .boolean => .int,
                .long => .long,
                .float => .float,
                .double => .double,
                .string, .box => .ref,
            };
        }
    };

    /// How many slots of the stack the instruction pops.
    pub fn slots(text: Text) usize {
        var n: usize = 0;
        for (text.args) |kind| n += kind.prim().slots();
        return n;
    }
};

/// An entry of an exception table.
pub const Handler = struct {
    /// Null if it catches everything.
    class_name: ?[]const u8,
    /// Where its code starts.
    target: u16,
    /// Index into `Program.tests`, for a class. Filled by the loader.
    index: ?usize = null,
};

pub const Inst = struct {
    at: u16,
    op: InstOp,
    /// Starts a basic block. Only then are `locals` and `stack` (the types on
    /// entry) filled in.
    leader: bool,
    locals: []const Ty = &.{},
    stack: []const Ty = &.{},
    /// Those that cover it, in the order of the exception table. Other
    /// instructions share the slice.
    handlers: []const *Handler = &.{},
};

/// Whether the compiled program can have values of every type in the
/// descriptor.
fn acceptsDescriptor(world: *const program.Classes, desc: []const u8) bool {
    if (desc.len < 3 or desc[0] != '(') return false;
    var i: usize = 1;
    while (i < desc.len and desc[i] != ')') {
        const end = fieldEnd(desc, i) orelse return false;
        if (tyOf(world, desc[i..end]) == .foreign) return false;
        i = end;
    }
    if (i >= desc.len) return false;
    const result = desc[i + 1 ..];
    return std.mem.eql(u8, result, "V") or tyOf(world, result) != .foreign;
}

/// The parameter types, first to last. `desc` is well formed.
pub fn params(arena: Allocator, desc: []const u8) error{OutOfMemory}![]const Prim {
    const list = try paramDescriptors(arena, desc);
    const out = try arena.alloc(Prim, list.len);
    for (out, list) |*ty, param| ty.* = Prim.ofDescriptor(param).?;
    return out;
}

/// The descriptor of each parameter, first to last. `desc` is well formed.
pub fn paramDescriptors(arena: Allocator, desc: []const u8) error{OutOfMemory}![]const []const u8 {
    var list: std.ArrayList([]const u8) = .empty;
    var i: usize = 1;
    while (desc[i] != ')') {
        const end = fieldEnd(desc, i).?;
        try list.append(arena, desc[i..end]);
        i = end;
    }
    return list.items;
}

pub fn resultDescriptor(desc: []const u8) []const u8 {
    return desc[std.mem.indexOfScalar(u8, desc, ')').? + 1 ..];
}

/// The type of the result, or null for void.
pub fn resultOf(desc: []const u8) ?Prim {
    return Prim.ofDescriptor(resultDescriptor(desc));
}

test "a constant is narrowed as putstatic narrows a value" {
    const eq = std.testing.expectEqual;
    try eq(@as(i32, -56), Narrow.byte.of(200));
    try eq(@as(i32, 0xfffe), Narrow.char.of(-2));
    try eq(@as(i32, -25536), Narrow.short.of(40000));
    try eq(@as(i32, 1), Narrow.boolean.of(3));
    try eq(@as(i32, 0), Narrow.boolean.of(2));
}

pub const Raw = struct {
    at: u16,
    op: u8,
    len: u16,
    target: ?u16 = null,
    local: ?u16 = null,
    imm: i32 = 0,
    cp: ?u16 = null,
    @"switch": ?*const Switch = null,
};

const State = struct {
    locals: []const Ty,
    stack: []const Ty,
    /// The constructor has not called another one yet. It must before it
    /// returns, also when no local holds `this` (JVMS 4.10.1.4).
    this_uninit: bool = false,
};

/// Limit on the type-state cells one method may need. A method of the
/// largest legal size with ordinary frames stays far below it.
const max_state_cells: usize = 4 * 1024 * 1024;

const Budget = struct {
    left: usize = max_state_cells,

    fn charge(b: *Budget, cells: usize) VerifyError!void {
        if (cells > b.left) return error.MethodTooLarge;
        b.left -= cells;
    }
};

/// From this version on a class file has the types that the verifier needs
/// (JVMS 4.10). For older ones it infers them (JVMS 4.10.2), as Java does when
/// what a class file of version 50 says is wrong or missing.
const first_with_frames: u16 = 51;

const MapFrame = struct {
    at: u16,
    locals: []const Ty,
    stack: []const Ty,
};

pub fn verify(
    arena: Allocator,
    world: *const program.Classes,
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    spot: *Spot,
) VerifyError![]Inst {
    const code = method.code orelse {
        spot.bytecode_offset = 0;
        return error.FallOffCode;
    };
    const raw, const starts = try decode(arena, code.code, code.code_offset, cf.major < first_with_frames, spot);
    if (cf.major < first_with_frames) for (raw) |in| {
        // subroutines.zig has left them, because of a rule or their size.
        if (in.op == 0xa8 or in.op == 0xa9 or in.op == 0xc9) return mark(spot, code, in, error.UnsupportedOpcode);
    };
    try checkVariableRanges(code, starts, spot);
    const prefix = try argumentPrefix(arena, world, cf, method, code.code_offset, spot);
    const prefix_slots = try slotsOf(arena, prefix);
    if (prefix_slots.len > code.max_locals) {
        spot.bytecode_offset = 0;
        spot.class_file_offset = code.code_offset;
        return error.BadLocalIndex;
    }
    var budget: Budget = .{};
    const infers = cf.major < first_with_frames;
    const frames = if (infers) &.{} else parseStackMap(arena, world, cf, code, prefix, &budget, spot) catch |err| {
        if (err == error.MethodTooLarge) spot.bytecode_offset = 0;
        return err;
    };

    // Instruction and frame indices by bytecode offset.
    const insn_at = try arena.alloc(?u32, code.code.len);
    @memset(insn_at, null);
    for (raw, 0..) |in, i| insn_at[in.at] = @intCast(i);
    const frame_at = try arena.alloc(?u32, code.code.len);
    @memset(frame_at, null);
    for (frames, 0..) |f, i| {
        if (insn_at[f.at] == null) {
            spot.bytecode_offset = f.at;
            spot.class_file_offset = code.code_offset + f.at;
            spot.opcode_name = "StackMapTable";
            return error.BadStackMap;
        }
        for ([_][]const Ty{ f.locals, f.stack }) |types| for (types) |ty| {
            if (ty != .uninit) continue;
            if (ty.uninit < code.code.len) if (insn_at[ty.uninit]) |made| if (raw[made].op == 0xbb) continue;
            return badMap(spot, code, f.at);
        };
        frame_at[f.at] = @intCast(i);
    }

    const covers = try coverage(arena, world, cf, code, raw, insn_at, &budget, spot);
    const entry = try arena.alloc(?State, raw.len);
    @memset(entry, null);
    const ops = try arena.alloc(?InstOp, raw.len);
    @memset(ops, null);
    var flow: Flow = .{
        .waits = if (infers) try arena.alloc(bool, raw.len) else null,
        .arena = arena,
        .world = world,
        .spot = spot,
        .code = code,
        .insn_at = insn_at,
        .frames = frames,
        .frame_at = frame_at,
        .budget = &budget,
        .covers = covers,
        .entry = entry,
    };
    if (flow.waits) |waits| {
        @memset(waits, false);
        // Paths can meet at what a jump or an exception leads to.
        for (raw) |in| {
            if (in.target) |to| frame_at[to] = 0;
            if (in.@"switch") |s| {
                frame_at[s.default] = 0;
                for (s.targets) |to| frame_at[to] = 0;
            }
        }
        for (code.exception_table) |handler| frame_at[handler.handler_pc] = 0;
    }
    try flow.enter(0, .{ .locals = try padLocals(arena, prefix_slots, code.max_locals), .stack = &.{}, .this_uninit = prefix.len != 0 and prefix[0] == .uninit_this }, .fall);

    const walk: Walk = .{
        .world = world,
        .cf = cf,
        .method = method,
        .raw = raw,
        .locals = try arena.alloc(Ty, code.max_locals),
        .stack = try arena.alloc(Ty, code.max_stack),
    };
    var done: usize = 0;
    while (done < flow.queue.items.len) : (done += 1) {
        // One that is entered again with other types is checked again, and
        // what the last time gives counts.
        if (flow.waits) |waits| waits[flow.queue.items[done]] = false;
        try walk.block(&flow, flow.queue.items[done], ops);
    }
    // Java does not look at dead code when it infers types.
    if (!infers) try checkDeadCode(&flow, walk);

    var out: std.ArrayList(Inst) = .empty;
    for (raw, ops, entry, covers) |in, maybe_op, state, handlers| {
        const op = maybe_op orelse continue; // unreachable
        try out.append(arena, .{
            .at = in.at,
            .op = op,
            .leader = state != null,
            .locals = if (state) |st| st.locals else &.{},
            .stack = if (state) |st| st.stack else &.{},
            .handlers = handlers,
        });
    }
    // Java hides the methods of lambdas, and there it has no message.
    if (cf.host == null or cf.is_proxy) npe.addMessages(arena, cf, method, out.items) catch |err| {
        if (err == error.MethodTooLarge) spot.bytecode_offset = 0;
        return err;
    };
    return out.toOwnedSlice(arena);
}

/// The exception handlers that cover each instruction, in the order of the
/// table (JVMS 2.10). Instructions next to each other share the slice.
fn coverage(
    arena: Allocator,
    world: *const program.Classes,
    cf: *const classfile.ClassFile,
    code: classfile.Code,
    raw: []const Raw,
    insn_at: []const ?u32,
    budget: *Budget,
    spot: *Spot,
) VerifyError![]const []const *Handler {
    const out = try arena.alloc([]const *Handler, raw.len);
    @memset(out, &.{});
    const table = code.exception_table;
    if (table.len == 0) return out;
    const all = try arena.alloc(Handler, table.len);
    const by_start = try arena.alloc(u16, table.len);
    // Whether the handlers that cover an instruction differ from those of the
    // one before.
    const changes = try arena.alloc(bool, code.code.len + 1);
    @memset(changes, false);
    for (table, all, by_start, 0..) |in, *handler, *order, i| {
        order.* = @intCast(i);
        spot.bytecode_offset = in.handler_pc;
        spot.class_file_offset = code.code_offset + in.handler_pc;
        spot.opcode_name = "exception_table";
        if (insn_at[in.start_pc] == null or insn_at[in.handler_pc] == null or
            (in.end_pc != code.code.len and insn_at[in.end_pc] == null)) return error.BadExceptionHandler;
        changes[in.start_pc] = true;
        changes[in.end_pc] = true;
        handler.* = .{ .class_name = null, .target = in.handler_pc };
        if (in.catch_type == 0) continue;
        const name = cf.className(in.catch_type);
        handler.class_name = name;
        const ty = classTy(world, name);
        // An array is no exception, whatever it holds.
        if (name[0] == '[') return error.BadExceptionHandler;
        if (ty == .foreign) return error.UnsupportedType;
        switch (try fits(world, ty, .{ .object = throwable })) {
            .yes => {},
            .no => return error.BadExceptionHandler,
            .unknown => return error.UnsupportedType,
        }
    }
    spot.* = .{};
    std.mem.sort(u16, by_start, table, struct {
        fn before(t_: []const classfile.ExceptionHandler, a: u16, b: u16) bool {
            return t_[a].start_pc < t_[b].start_pc;
        }
    }.before);
    var active: std.ArrayList(u16) = .empty;
    var next: usize = 0;
    var now: []const *Handler = &.{};
    for (raw, out) |in, *covers| {
        if (changes[in.at]) {
            var kept: usize = 0;
            for (active.items) |i| if (table[i].end_pc > in.at) {
                active.items[kept] = i;
                kept += 1;
            };
            active.shrinkRetainingCapacity(kept);
            while (next < by_start.len and table[by_start[next]].start_pc == in.at) : (next += 1) try active.append(arena, by_start[next]);
            std.mem.sort(u16, active.items, {}, std.sort.asc(u16));
            budget.charge(active.items.len) catch |err| return mark(spot, code, in, err);
            const list = try arena.alloc(*Handler, active.items.len);
            for (active.items, list) |i, *handler| handler.* = &all[i];
            now = list;
        }
        covers.* = now;
    }
    return out;
}

/// Whether the instruction can give a local another type.
fn changesLocals(op: u8) bool {
    return switch (op) {
        // the stores, invokespecial and new
        0x36...0x4e, 0xb7, 0xbb => true,
        else => false,
    };
}

const Walk = struct {
    world: *const program.Classes,
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    raw: []const Raw,
    /// Scratch space for the types while a block is checked.
    locals: []Ty,
    stack: []Ty,

    /// Checks the block that starts at instruction `first` and enters the
    /// blocks after it. Without `ops` the block is dead code.
    fn block(w: Walk, flow: *Flow, first: u32, ops: ?[]?InstOp) VerifyError!void {
        const start = flow.entry[first].?;
        @memcpy(w.locals, start.locals);
        // Frames deeper than max_stack are refused when they are parsed.
        @memcpy(w.stack[0..start.stack.len], start.stack);
        var depth: usize = start.stack.len;
        var this_uninit = start.this_uninit;
        var idx: usize = first;
        // The handlers that accept the types of the locals as they are.
        var accepted: []const *Handler = &.{};
        while (true) {
            const in = w.raw[idx];
            // The types before the instruction, with only the exception on the
            // stack, reach each handler (JVMS 4.10.1.6).
            const covers = flow.covers[idx];
            if (covers.ptr != accepted.ptr or covers.len != accepted.len) for (covers) |handler| {
                const caught: Ty = .{ .object = handler.class_name orelse throwable };
                try flow.enter(handler.target, .{ .locals = w.locals, .stack = &.{caught}, .this_uninit = this_uninit }, .jump);
            };
            accepted = if (changesLocals(in.op)) &.{} else covers;
            const was_uninit = this_uninit;
            const op = try exec(flow.arena, w.world, w.cf, w.method, flow.code, in, w.locals, w.stack, &depth, &this_uninit, flow.spot);
            // Valid only if no handler returns, which nothing here checks.
            if (was_uninit and !this_uninit and covers.len != 0) return mark(flow.spot, flow.code, in, error.UnsupportedExceptionHandler);
            if (ops) |list| list[idx] = op;
            const now: State = .{ .locals = w.locals, .stack = w.stack[0..depth], .this_uninit = this_uninit };
            switch (op) {
                .ret, .ret_value, .throw => return,
                .goto => |target| return flow.enter(target, now, .jump),
                .@"switch" => |s| {
                    try flow.enter(s.default, now, .jump);
                    for (s.targets) |target| try flow.enter(target, now, .jump);
                    return;
                },
                else => {},
            }
            idx += 1;
            if (idx == w.raw.len) return mark(flow.spot, flow.code, in, error.FallOffCode);
            const next = w.raw[idx].at;
            switch (op) {
                .branch => |b| {
                    try flow.enter(b.target, now, .jump);
                    return flow.enter(next, now, .fall);
                },
                else => if (flow.frame_at[next] != null) return flow.enter(next, now, .fall),
            }
        }
    }
};

/// The rules of JVMS 4.10.1 for the whole code array, called when all live
/// blocks have been checked. Control cannot run off the end, and after an
/// instruction that never falls through there is a frame, also when nothing
/// jumps there. The code that only such a frame describes is then checked
/// like the rest.
fn checkDeadCode(flow: *Flow, walk: Walk) VerifyError!void {
    for (walk.raw, 0..) |in, i| {
        const last = i + 1 == walk.raw.len;
        if (!neverFallsThrough(in.op)) {
            if (last) return mark(flow.spot, flow.code, in, error.FallOffCode);
        } else if (!last and flow.frame_at[walk.raw[i + 1].at] == null) {
            return flow.fail(walk.raw[i + 1].at, error.MissingStackMap);
        }
    }
    var done = flow.queue.items.len;
    for (flow.frames) |frame| {
        const idx = flow.insn_at[frame.at].?;
        if (flow.entry[idx] != null) continue;
        const locals = try padLocals(flow.arena, frame.locals, flow.code.max_locals);
        flow.budget.charge(locals.len + frame.stack.len) catch |err| return flow.fail(frame.at, err);
        flow.entry[idx] = .{ .locals = locals, .stack = frame.stack, .this_uninit = holdsUninitThis(frame) };
        try flow.queue.append(flow.arena, idx);
        while (done < flow.queue.items.len) : (done += 1) {
            walk.block(flow, flow.queue.items[done], null) catch |err| switch (err) {
                // Nothing is known about the types after such an instruction.
                error.UnsupportedOpcode,
                error.UnsupportedConstant,
                error.UnsupportedField,
                error.UnsupportedExceptionHandler,
                error.UnsupportedInvoke,
                error.UnsupportedSignature,
                error.UnsupportedType,
                error.UnresolvedMethod,
                => {},
                else => return err,
            };
        }
    }
}

/// JVMS 4.7.13: the range of a local variable starts and ends at an
/// instruction. `classfile.parse` has checked the rest of the table.
fn checkVariableRanges(code: classfile.Code, starts: []const bool, spot: *Spot) VerifyError!void {
    for (code.attributes) |a| {
        if (!std.mem.eql(u8, a.name, "LocalVariableTable")) continue;
        var at: usize = 2;
        while (at < a.data.len) : (at += 10) {
            const start = std.mem.readInt(u16, a.data[at..][0..2], .big);
            const end = @as(usize, start) + std.mem.readInt(u16, a.data[at + 2 ..][0..2], .big);
            if (starts[start] and starts[end]) continue;
            spot.bytecode_offset = start;
            spot.class_file_offset = a.offset + 6 + at;
            return error.BadVariableRange;
        }
    }
}

pub fn neverFallsThrough(op: u8) bool {
    return switch (op) {
        // goto, tableswitch, lookupswitch, the returns, athrow and goto_w
        0xa7, 0xaa, 0xab, 0xac...0xb1, 0xbf, 0xc8 => true,
        else => false,
    };
}

const Flow = struct {
    arena: Allocator,
    world: *const program.Classes,
    spot: *Spot,
    code: classfile.Code,
    insn_at: []const ?u32,
    frames: []const MapFrame,
    frame_at: []const ?u32,
    budget: *Budget,
    /// For each instruction.
    covers: []const []const *Handler,
    /// Types on entry, for instructions that start a block.
    entry: []?State,
    queue: std.ArrayList(u32) = .empty,
    /// Null if the class file has frames. Otherwise `frame_at` only says where
    /// paths may meet, and this says which blocks wait in the queue.
    waits: ?[]bool,

    /// Control reaches the block at `target` with the types `now`.
    fn enter(f: *Flow, target: u16, now: State, how: enum { fall, jump }) VerifyError!void {
        // `decode` has checked that every target is an instruction.
        const idx = f.insn_at[target].?;
        f.budget.charge(now.locals.len + now.stack.len) catch |err| return f.fail(target, err);
        if (f.waits) |waits| {
            if (f.entry[idx]) |*before| {
                if (!try f.meet(target, before, now)) return;
            } else f.entry[idx] = .{ .locals = try f.arena.dupe(Ty, now.locals), .stack = try f.arena.dupe(Ty, now.stack), .this_uninit = now.this_uninit };
            if (waits[idx]) return;
            waits[idx] = true;
        } else if (f.frame_at[target]) |fi| {
            const want: State = f.entry[idx] orelse blk: {
                const frame = f.frames[fi];
                break :blk .{ .locals = try padLocals(f.arena, frame.locals, f.code.max_locals), .stack = frame.stack, .this_uninit = holdsUninitThis(frame) };
            };
            switch (try assignable(f.world, now, want)) {
                .yes => {},
                .no => return f.fail(target, error.InconsistentStackMap),
                .unknown => return f.fail(target, error.UnsupportedType),
            }
            if (!keepsMarkers(now, want)) return f.fail(target, error.UnsupportedType);
            if (f.entry[idx] != null) return;
            f.entry[idx] = want;
        } else {
            if (how == .jump) return f.fail(target, error.MissingStackMap);
            // Without a frame the only way in is from the instruction before
            // (or the method entry), so this happens once.
            f.entry[idx] = .{ .locals = try f.arena.dupe(Ty, now.locals), .stack = try f.arena.dupe(Ty, now.stack), .this_uninit = now.this_uninit };
        }
        try f.queue.append(f.arena, idx);
    }

    /// Makes the types what they are on either path, and says whether that
    /// changes them. Each change takes some away, so there is an end.
    fn meet(f: *Flow, target: u16, before: *State, now: State) VerifyError!bool {
        if (before.stack.len != now.stack.len) return f.fail(target, error.BadStack);
        var changed = now.this_uninit and !before.this_uninit;
        before.this_uninit = before.this_uninit or now.this_uninit;
        for ([_]*[]const Ty{ &before.locals, &before.stack }, [_][]const Ty{ now.locals, now.stack }) |all, others| {
            var own: ?[]Ty = null;
            for (all.*, others, 0..) |ty, other, i| {
                if (try fits(f.world, other, ty) == .yes) continue;
                const both = try common(f.arena, f.world, ty, other);
                // A local that has something else on each path is lost.
                if (both == .top and all == &before.stack) return f.fail(target, error.BadStack);
                const list = own orelse list: {
                    f.budget.charge(all.len) catch |err| return f.fail(target, err);
                    break :list try f.arena.dupe(Ty, all.*);
                };
                list[i] = both;
                own = list;
            }
            if (own) |list| {
                all.* = list;
                changed = true;
            }
        }
        return changed;
    }

    fn fail(f: *Flow, at: u16, err: VerifyError) VerifyError {
        f.spot.bytecode_offset = at;
        f.spot.class_file_offset = f.code.code_offset + at;
        f.spot.opcode_name = if (err == error.MethodTooLarge or f.waits != null) null else "StackMapTable";
        return err;
    }
};

fn exec(
    arena: Allocator,
    world: *const program.Classes,
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    code: classfile.Code,
    in: Raw,
    locals: []Ty,
    stack: []Ty,
    depth: *usize,
    this_uninit: *bool,
    spot: *Spot,
) VerifyError!InstOp {
    const info = opcode.describe(in.op);
    if (!info.supported) return mark(spot, code, in, error.UnsupportedOpcode);
    var w = Work{
        .arena = arena,
        .world = world,
        .locals = locals,
        .stack = stack,
        .depth = depth,
        .spot = spot,
        .code = code,
        .in = in,
    };
    switch (in.op) {
        0x00 => return .nop,
        0x01 => {
            const stands_for = if (code.subroutines) |subroutines| std.mem.indexOfScalar(u16, subroutines.addresses, in.at) != null else false;
            // Nor through one on the stack.
            if (stands_for) for (stack[0..depth.*]) |*ty| if (ty.* == .uninit) {
                ty.* = .top;
            };
            try w.push(if (stands_for) .{ .address = in.at } else .null);
            return .null;
        },
        0x02...0x08 => {
            const v: i32 = @as(i32, in.op) - 3;
            try w.push(.int);
            return .{ .iconst = v };
        },
        0x10, 0x11 => {
            try w.push(.int);
            return .{ .iconst = in.imm };
        },
        0x12, 0x13 => {
            const index = in.cp orelse return mark(spot, code, in, error.BadConstant);
            if (index != 0 and index < cf.constants.len and cf.constants[index] == .float) {
                try w.pushPrim(.float);
                return .{ .fconst = cf.constants[index].float };
            }
            if (index != 0 and index < cf.constants.len and cf.constants[index] == .string) {
                try w.push(.{ .object = library.string });
                return .{ .string = .{ .text = cf.utf8(cf.constants[index].string) } };
            }
            if (try lateConstant(world, cf, index, &w, spot, code, in)) |it| return it;
            if (classNameAt(cf, index)) |name| {
                // Before Java 5 the constant was only for other instructions.
                if (cf.major < 49) return mark(spot, code, in, error.BadConstant);
                if (classTy(world, name) == .foreign) return mark(spot, code, in, error.UnsupportedType);
                try w.push(.{ .object = library.class });
                return .{ .class = .{ .class_name = name } };
            }
            const v = try intConstant(cf, index, spot, code, in);
            try w.push(.int);
            return .{ .iconst = v };
        },
        0x09, 0x0a => {
            try w.pushPrim(.long);
            return .{ .lconst = in.op - 0x09 };
        },
        0x14 => {
            const index = in.cp orelse return mark(spot, code, in, error.BadConstant);
            if (index == 0 or index >= cf.constants.len) return mark(spot, code, in, error.BadConstant);
            switch (cf.constants[index]) {
                .long => |v| {
                    try w.pushPrim(.long);
                    return .{ .lconst = v };
                },
                .double => |bits| {
                    try w.pushPrim(.double);
                    return .{ .dconst = bits };
                },
                .dynamic => return try lateConstant(world, cf, index, &w, spot, code, in) orelse mark(spot, code, in, error.BadConstant),
                else => return mark(spot, code, in, error.BadConstant),
            }
        },
        0x0e, 0x0f => {
            try w.pushPrim(.double);
            return .{ .dconst = @bitCast(@as(f64, if (in.op == 0x0e) 0 else 1)) };
        },
        0x0b, 0x0c, 0x0d => {
            try w.pushPrim(.float);
            return .{ .fconst = @bitCast(@as(f32, @floatFromInt(in.op - 0x0b))) };
        },
        0x15...0x18, 0x1a...0x29 => {
            const ty: Prim = switch (in.op) {
                0x15, 0x1a...0x1d => .int,
                0x16, 0x1e...0x21 => .long,
                0x17, 0x22...0x25 => .float,
                else => .double,
            };
            const slot = try w.localSlot(ty);
            // The second slot always matches the first, so one look is enough.
            if (!oneAssignable(locals[slot], ty.first())) return mark(spot, code, in, error.BadStack);
            try w.pushPrim(ty);
            return .{ .load = .{ .slot = slot, .ty = ty } };
        },
        0x19, 0x2a...0x2d => {
            const slot = try w.localSlot(.ref);
            try w.needReference(locals[slot]);
            try w.push(locals[slot]);
            return .{ .load = .{ .slot = slot, .ty = .ref } };
        },
        0x3a, 0x4b...0x4e => {
            const ty = try w.pop();
            if (ty != .address) try w.needReference(ty);
            const slot = try w.localSlot(.ref);
            w.overwrite(slot);
            locals[slot] = ty;
            return .{ .store = .{ .slot = slot, .ty = .ref } };
        },
        0x2e...0x31, 0x33...0x35 => {
            try w.popInt();
            const elem = try w.popArray(elemOf(in.op - 0x2e));
            try w.pushPrim(elem.prim());
            return .{ .array_load = .{ .elem = elem } };
        },
        0x4f...0x52, 0x54...0x56 => {
            const named = elemOf(in.op - 0x4f);
            try w.popPrim(named.prim());
            try w.popInt();
            return .{ .array_store = .{ .elem = try w.popArray(named) } };
        },
        0xbc => {
            const code_of_type = in.local.?;
            if (code_of_type < 4 or code_of_type > 11) return mark(spot, code, in, error.BadArrayType);
            const elem = std.enums.values(Elem)[code_of_type - 4];
            try w.popInt();
            try w.push(.{ .object = elem.arrayName() });
            return .{ .new_array = .{ .class_name = elem.arrayName() } };
        },
        0xbd => {
            const component = classNameAt(cf, in.cp.?) orelse return mark(spot, code, in, error.BadConstant);
            // At most 255 dimensions (JVMS 4.9.1).
            if (std.mem.startsWith(u8, component, &@as([255]u8, @splat('[')))) return mark(spot, code, in, error.BadArrayType);
            const name = try std.mem.concat(arena, u8, if (component[0] == '[') &.{ "[", component } else &.{ "[L", component, ";" });
            if (classTy(world, name) == .foreign) return mark(spot, code, in, error.UnsupportedType);
            try w.popInt();
            try w.push(.{ .object = name });
            return .{ .new_array = .{ .class_name = name } };
        },
        0xc5 => {
            const name = classNameAt(cf, in.cp.?) orelse return mark(spot, code, in, error.BadConstant);
            const dimensions = name.len - std.mem.trimStart(u8, name, "[").len;
            if (in.imm == 0 or in.imm > dimensions) return mark(spot, code, in, error.BadArrayType);
            if (classTy(world, name) == .foreign) return mark(spot, code, in, error.UnsupportedType);
            for (0..@intCast(in.imm)) |_| try w.popInt();
            try w.push(.{ .object = name });
            return .{ .new_array = .{ .class_name = name, .sizes = @intCast(in.imm) } };
        },
        0x32 => {
            try w.popInt();
            try w.push(try w.popOuterArray());
            return .{ .array_load = .{ .elem = .ref } };
        },
        0x53 => {
            const have = try w.popObject();
            try w.popInt();
            const want = try w.popOuterArray();
            if (have == .foreign) return mark(spot, code, in, error.UnsupportedType);
            // The verifier accepts any reference, and the array may hold less
            // than its type here says: `Object[] a = new Main[1]`. An array of
            // arrays of a primitive type always is what it says.
            const exact = want == .object and want.object[0] == '[' and want.object[want.object.len - 1] != ';';
            return .{ .array_store = .{
                .elem = .ref,
                .check = have != .null and (!exact or try fits(world, have, want) != .yes),
            } };
        },
        0xbe => {
            const elem: Elem = switch (try w.pop()) {
                .null => .int,
                .either => |names| try w.elemOfEach(names),
                .object => |name| Elem.ofArray(name) orelse return mark(spot, code, in, error.BadStack),
                .foreign => |name| return mark(spot, code, in, if (name[0] == '[') error.UnsupportedType else error.BadStack),
                else => return mark(spot, code, in, error.BadStack),
            };
            try w.push(.int);
            return .{ .array_length = .{ .elem = elem } };
        },
        0x36...0x39, 0x3b...0x4a => {
            const ty: Prim = switch (in.op) {
                0x36, 0x3b...0x3e => .int,
                0x37, 0x3f...0x42 => .long,
                0x38, 0x43...0x46 => .float,
                else => .double,
            };
            try w.popPrim(ty);
            const slot = try w.localSlot(ty);
            w.overwrite(slot);
            locals[slot] = ty.first();
            if (ty.first().second()) |second| {
                w.overwrite(slot + 1);
                locals[slot + 1] = second;
            }
            return .{ .store = .{ .slot = slot, .ty = ty } };
        },
        0x84 => {
            const slot = try w.localSlot(.int);
            if (locals[slot] != .int) return mark(spot, code, in, error.BadStack);
            return .{ .iinc = .{ .local = slot, .by = @intCast(in.imm) } };
        },
        0x60, 0x61, 0x64, 0x65, 0x68, 0x69, 0x6c, 0x6d, 0x70, 0x71, 0x78...0x83 => {
            // Each pair is the int form and then the long form.
            const ty: Prim = if (in.op & 1 == 0) .int else .long;
            const op: Bin = switch (in.op & ~@as(u8, 1)) {
                0x60 => .add,
                0x64 => .sub,
                0x68 => .mul,
                0x6c => .div,
                0x70 => .rem,
                0x78 => .shl,
                0x7a => .shr,
                0x7c => .ushr,
                0x7e => .@"and",
                0x80 => .@"or",
                0x82 => .xor,
                else => unreachable,
            };
            try w.popPrim(if (op.isShift()) .int else ty);
            try w.popPrim(ty);
            try w.pushPrim(ty);
            return .{ .bin = .{ .op = op, .ty = ty } };
        },
        0x62, 0x63, 0x66, 0x67, 0x6a, 0x6b, 0x6e, 0x6f, 0x72, 0x73 => {
            // Each pair is the float form and then the double form.
            const ty: Prim = if (in.op & 1 == 0) .float else .double;
            try w.popPrim(ty);
            try w.popPrim(ty);
            try w.pushPrim(ty);
            return .{ .bin = .{ .op = switch (in.op & ~@as(u8, 1)) {
                0x62 => .add,
                0x66 => .sub,
                0x6a => .mul,
                0x6e => .div,
                0x72 => .rem,
                else => unreachable,
            }, .ty = ty } };
        },
        0x74...0x77 => {
            const ty: Prim = switch (in.op) {
                0x74 => .int,
                0x75 => .long,
                0x76 => .float,
                else => .double,
            };
            try w.popPrim(ty);
            try w.pushPrim(ty);
            return .{ .neg = ty };
        },
        0x85...0x90 => {
            const conv: Conv = switch (in.op) {
                0x85 => .i2l,
                0x86 => .i2f,
                0x87 => .i2d,
                0x88 => .l2i,
                0x89 => .l2f,
                0x8a => .l2d,
                0x8b => .f2i,
                0x8c => .f2l,
                0x8d => .f2d,
                0x8e => .d2i,
                0x8f => .d2l,
                else => .d2f,
            };
            try w.popPrim(conv.from());
            try w.pushPrim(conv.to());
            return .{ .conv = conv };
        },
        0x94...0x98 => {
            const cmp: Cmp = switch (in.op) {
                0x94 => .lcmp,
                0x95 => .fcmpl,
                0x96 => .fcmpg,
                0x97 => .dcmpl,
                else => .dcmpg,
            };
            try w.popPrim(cmp.operand());
            try w.popPrim(cmp.operand());
            try w.push(.int);
            return .{ .cmp = cmp };
        },
        0x57...0x5f => {
            const op: Shuffle = @fromBackingInt(@intCast(in.op - 0x57));
            const shape = op.shape();
            var taken: [Shuffle.max_take]Ty = undefined;
            var n: usize = shape.take;
            while (n > 0) {
                n -= 1;
                taken[n] = try w.pop();
            }
            const rest = depth.*;
            for (shape.put) |i| try w.push(taken[i]);
            if (!wholeValues(stack[0..depth.*], rest)) return mark(spot, code, in, error.BadStack);
            return .{ .shuffle = op };
        },
        0x91, 0x92, 0x93 => {
            try w.popInt();
            try w.push(.int);
            return .{ .narrow = switch (in.op) {
                0x91 => .byte,
                0x92 => .char,
                else => .short,
            } };
        },
        0x99...0xa6, 0xc6, 0xc7 => {
            const cond = condOf(in.op);
            for (0..cond.pops()) |_| {
                if (!cond.ofRefs()) {
                    try w.popInt();
                    continue;
                }
                // `Call.made`: the program would see the null.
                if (isNewString(cf, code, try w.popReference())) return mark(spot, code, in, error.UnsupportedType);
            }
            return .{ .branch = .{ .cond = cond, .target = in.target orelse return mark(spot, code, in, error.BadBranchTarget) } };
        },
        0xa7, 0xc8 => {
            if (code.subroutines) |subroutines| for (subroutines.returns) |back| {
                if (back.at != in.at) continue;
                // The address must be the one of the call that this copy is for.
                if (back.local >= locals.len) return mark(spot, code, in, error.BadLocalIndex);
                if (!std.meta.eql(locals[back.local], Ty{ .address = back.address })) return mark(spot, code, in, error.UnsupportedOpcode);
                // Java does not follow an object without its constructor out of
                // the subroutine that made it.
                for (locals) |*ty| if (ty.* == .uninit and ty.uninit >= back.start) {
                    ty.* = .top;
                };
            };
            return .{ .goto = in.target orelse return mark(spot, code, in, error.BadBranchTarget) };
        },
        0xaa, 0xab => {
            try w.popInt();
            return .{ .@"switch" = in.@"switch" orelse return mark(spot, code, in, error.BadSwitch) };
        },
        0xac...0xaf => {
            const ty: Prim = switch (in.op) {
                0xac => .int,
                0xad => .long,
                0xae => .float,
                else => .double,
            };
            // Anything left below the result is discarded (JVMS 6.5 ireturn).
            try w.popPrim(ty);
            if (resultOf(method.descriptor) != ty) return mark(spot, code, in, error.BadReturn);
            return .{ .ret_value = ty };
        },
        0xb0 => {
            const ty = try w.popObject();
            const want = resultDescriptor(method.descriptor);
            if (want[0] != 'L' and want[0] != '[') return mark(spot, code, in, error.BadReturn);
            try w.needAssignable(ty, tyOf(world, want));
            return .{ .ret_value = .ref };
        },
        0xb1 => {
            if (!std.mem.endsWith(u8, method.descriptor, ")V") or this_uninit.*) return mark(spot, code, in, error.BadReturn);
            return .ret;
        },
        0xb2 => {
            const field = try member(cf, in.cp orelse return mark(spot, code, in, error.BadConstant), .field, spot, code, in);
            if (tyOf(world, field.descriptor) == .foreign) return mark(spot, code, in, error.UnsupportedField);
            try w.pushDescriptor(field.descriptor);
            return .{ .get_static = .{ .class_name = field.class_name, .name = field.name, .descriptor = field.descriptor } };
        },
        0xb3 => {
            const field = try member(cf, in.cp orelse return mark(spot, code, in, error.BadConstant), .field, spot, code, in);
            if (tyOf(world, field.descriptor) == .foreign) return mark(spot, code, in, error.UnsupportedField);
            try w.popDescriptor(field.descriptor);
            return .{ .put_static = .{ .class_name = field.class_name, .name = field.name, .descriptor = field.descriptor } };
        },
        0xb4, 0xb5 => {
            const m = try member(cf, in.cp orelse return mark(spot, code, in, error.BadConstant), .field, spot, code, in);
            if (!world.has(m.class_name) or tyOf(world, m.descriptor) == .foreign) return mark(spot, code, in, error.UnsupportedField);
            const field: Field = .{ .class_name = m.class_name, .name = m.name, .descriptor = m.descriptor };
            if (in.op == 0xb5) try w.popDescriptor(m.descriptor);
            const object = try w.popReference();
            // A constructor may set the fields of its class before it calls
            // another one (JVMS 4.10.1.9.putfield). `javac` does so for the
            // outer instance of an inner class.
            const early = in.op == 0xb5 and object == .uninit_this and std.mem.eql(u8, m.class_name, cf.thisName()) and declares(cf, m);
            if (!early) {
                try w.needAssignable(object, .{ .object = m.class_name });
                if (try world.onlyInOwn(cf, m.class_name, m.name, m.descriptor))
                    try w.needAssignable(object, .{ .object = cf.thisName() });
            }
            if (in.op == 0xb5) return .{ .put_field = field };
            try w.pushDescriptor(m.descriptor);
            return .{ .get_field = field };
        },
        0xbf => {
            try w.needAssignable(try w.popObject(), .{ .object = throwable });
            return .{ .throw = .{} };
        },
        0xc2, 0xc3 => {
            // `Call.made`: there is no object yet.
            if (isNewString(cf, code, try w.popReference())) return mark(spot, code, in, error.UnsupportedType);
            return .{ .monitor = .{ .enter = in.op == 0xc2 } };
        },
        0xbb => {
            const name = classNameAt(cf, in.cp orelse return mark(spot, code, in, error.BadConstant)) orelse return mark(spot, code, in, error.BadConstant);
            if (name[0] == '[') return mark(spot, code, in, error.BadConstant);
            if (!world.has(name)) return mark(spot, code, in, error.UnsupportedType);
            // What this instruction made before and is still not initialized
            // would look the same (JVMS 4.10.1.9.new).
            const made: Ty = .{ .uninit = in.at };
            for (stack[0..depth.*]) |ty| if (std.meta.eql(ty, made)) return mark(spot, code, in, error.BadStack);
            for (locals) |*ty| {
                if (std.meta.eql(ty.*, made)) ty.* = .top;
            }
            try w.push(made);
            if (isNewString(cf, code, made)) return .null;
            return .{ .new_object = .{ .class_name = name } };
        },
        0xc0, 0xc1 => {
            const name = classNameAt(cf, in.cp orelse return mark(spot, code, in, error.BadConstant)) orelse return mark(spot, code, in, error.BadConstant);
            const ty = classTy(world, name);
            if (try w.popObject() == .foreign or ty == .foreign) return mark(spot, code, in, error.UnsupportedType);
            if (in.op == 0xc1) {
                try w.push(.int);
                return .{ .instance_of = .{ .class_name = name } };
            }
            try w.push(ty);
            return .{ .check_cast = .{ .class_name = name } };
        },
        0xb7 => {
            const cp = in.cp orelse return mark(spot, code, in, error.BadConstant);
            const m = try member(cf, cp, .any_method, spot, code, in);
            if (!world.has(m.class_name)) return mark(spot, code, in, error.UnsupportedInvoke);
            if (!std.mem.eql(u8, m.name, "<init>")) {
                if (m.name[0] == '<') return mark(spot, code, in, error.BadConstant);
                // Members.java calls a method of any object so.
                if (cf.is_trusted and cf.host != null) return .{ .call = try w.instanceCall(m, .special, m.class_name) };
                const above = if (m.interface) world.directInterface(cf, m.class_name) else world.superclass(cf, m.class_name) != null;
                if (!above) return mark(spot, code, in, error.BadStack);
                return .{ .call = try w.instanceCall(m, .special, cf.thisName()) };
            }
            if (m.interface) return mark(spot, code, in, error.BadConstant);
            if (!acceptsDescriptor(world, m.descriptor)) return mark(spot, code, in, error.UnsupportedSignature);
            var args = std.mem.reverseIterator(try paramDescriptors(arena, m.descriptor));
            while (args.next()) |param| try w.popDescriptor(param);
            const object = try w.popReference();
            const made = switch (object) {
                .uninit_this => made: {
                    if (!std.mem.eql(u8, m.class_name, cf.thisName()) and !std.mem.eql(u8, m.class_name, cf.superName().?))
                        return mark(spot, code, in, error.BadStack);
                    this_uninit.* = false;
                    break :made cf.thisName();
                },
                .uninit => |at| made: {
                    const wanted = classNameAt(cf, std.mem.readInt(u16, code.code[at + 1 ..][0..2], .big)) orelse "";
                    // As for an object from a stream, which only the part above gets started.
                    if (cf.is_trusted and world.has(wanted)) break :made wanted;
                    if (!std.mem.eql(u8, m.class_name, wanted))
                        return mark(spot, code, in, error.BadStack);
                    if (world.onlyByOwn(cf, m.class_name, m.descriptor)) return mark(spot, code, in, error.IllegalAccess);
                    break :made m.class_name;
                },
                else => return mark(spot, code, in, error.BadStack),
            };
            const is_string = isNewString(cf, code, object);
            var slots: [2]std.ArrayList(usize) = .{ .empty, .empty };
            for ([_][]Ty{ locals, stack[0..depth.*] }, &slots) |types, *found| for (types, 0..) |*ty, slot| {
                if (!std.meta.eql(ty.*, object)) continue;
                ty.* = .{ .object = made };
                if (is_string) try found.append(arena, slot);
            };
            // The constructor of `Object` does nothing.
            if (std.mem.eql(u8, m.class_name, "java/lang/Object")) {
                if (!std.mem.eql(u8, m.descriptor, "()V")) return mark(spot, code, in, error.UnresolvedMethod);
                return .{ .shuffle = .pop };
            }
            return .{ .call = .{ .class_name = m.class_name, .method_name = m.name, .descriptor = m.descriptor, .how = .constructor, .made = if (is_string) .{ .locals = slots[0].items, .stack = slots[1].items } else null } };
        },
        0xb6 => {
            const m = try member(cf, in.cp orelse return mark(spot, code, in, error.BadConstant), .method, spot, code, in);
            if (m.name[0] == '<') return mark(spot, code, in, error.BadConstant);
            for (cf.calls) |call| if (call.constant == in.cp.?) {
                _ = try w.instanceCall(m, .virtual, m.class_name);
                return .{ .call = .{
                    .class_name = call.class_name,
                    .method_name = dynamic_zig.method_name,
                    .descriptor = try std.fmt.allocPrint(arena, "(L{s};{s}", .{ m.class_name, m.descriptor[1..] }),
                    .named = .{ .class_name = m.class_name, .method_name = m.name, .descriptor = m.descriptor },
                } };
            };
            // `javac` names the array only for the method that every array has.
            const clones = m.class_name[0] == '[' and std.mem.eql(u8, m.name, "clone") and std.mem.eql(u8, m.descriptor, "()Ljava/lang/Object;");
            if (!(if (clones) tyOf(world, m.class_name) != .foreign else world.has(m.class_name))) return mark(spot, code, in, error.UnsupportedInvoke);
            const own = world.methodOnlyInOwn(cf, m.class_name, m.name, m.descriptor);
            return .{ .call = try w.instanceCall(m, .virtual, if (own) cf.thisName() else m.class_name) };
        },
        0xba => {
            // The last two bytes are always zero.
            if (code.code[in.at + 3] != 0 or code.code[in.at + 4] != 0) return mark(spot, code, in, error.BadConstant);
            const cp = in.cp orelse return mark(spot, code, in, error.BadConstant);
            if (cp == 0 or cp >= cf.constants.len or cf.constants[cp] != .invoke_dynamic) return mark(spot, code, in, error.BadConstant);
            const dynamic = cf.constants[cp].invoke_dynamic;
            const descriptor = cf.utf8(cf.constants[dynamic.name_and_type].name_and_type.descriptor);
            const takes = try paramDescriptors(arena, descriptor);
            for (cf.calls) |call| if (call.constant == cp and (call.at == null or call.at.? == code.code_offset + in.at)) {
                if (!acceptsDescriptor(world, descriptor)) return mark(spot, code, in, error.UnsupportedSignature);
                for (call.types) |ty| if (!acceptsDescriptor(world, ty)) return mark(spot, code, in, error.UnsupportedSignature);
                for (call.fits) |pair| if (try fits(world, tyOf(world, pair[0]), tyOf(world, pair[1])) != .yes) return mark(spot, code, in, error.UnsupportedOpcode);
                const made = &world.list[world.find(call.class_name).?].cf;
                for (made.interfaces) |index| {
                    const i = world.find(made.className(index)) orelse continue;
                    if (world.list[i].cf.access_flags & classfile.acc.interface == 0) return mark(spot, code, in, error.UnsupportedOpcode);
                }
                var args = std.mem.reverseIterator(takes);
                while (args.next()) |param| try w.popDescriptor(param);
                if (resultOf(descriptor) != null) try w.pushDescriptor(resultDescriptor(descriptor));
                return .{ .call = .{ .class_name = call.class_name, .method_name = dynamic_zig.method_name, .descriptor = descriptor, .interface = false } };
            };
            const args = try w.textOf(takes) orelse return mark(spot, code, in, error.UnsupportedOpcode);
            const parts = try concatenation(arena, cf, dynamic, descriptor, args) orelse return mark(spot, code, in, error.UnsupportedOpcode);
            var left = std.mem.reverseIterator(takes);
            while (left.next()) |param| try w.popDescriptor(param);
            try w.push(.{ .object = library.string });
            return .{ .text = .{ .args = args, .parts = parts } };
        },
        0xb8 => {
            const cp = in.cp orelse return mark(spot, code, in, error.BadConstant);
            const m = try member(cf, cp, .any_method, spot, code, in);
            if (!acceptsDescriptor(world, m.descriptor)) return mark(spot, code, in, error.UnsupportedSignature);
            var args = std.mem.reverseIterator(try paramDescriptors(arena, m.descriptor));
            while (args.next()) |param| try w.popDescriptor(param);
            if (resultOf(m.descriptor) != null) try w.pushDescriptor(resultDescriptor(m.descriptor));
            return .{ .call = .{
                .class_name = m.class_name,
                .method_name = m.name,
                .descriptor = m.descriptor,
                .interface = m.interface,
            } };
        },
        0xb9 => {
            const m = try member(cf, in.cp orelse return mark(spot, code, in, error.BadConstant), .interface_method, spot, code, in);
            if (m.name[0] == '<') return mark(spot, code, in, error.BadConstant);
            if (!world.has(m.class_name)) return mark(spot, code, in, error.UnsupportedInvoke);
            const before = depth.*;
            const call = try w.instanceCall(m, .virtual, m.class_name);
            // The instruction repeats how many slots it pops, and ends with 0.
            const slots = before + (if (resultOf(m.descriptor)) |ty| ty.slots() else 0) - depth.*;
            if (code.code[in.at + 3] != slots or code.code[in.at + 4] != 0) return mark(spot, code, in, error.BadConstant);
            return .{ .call = call };
        },
        else => return mark(spot, code, in, error.UnsupportedOpcode),
    }
}

pub const concat_class = "java/lang/invoke/StringConcatFactory";
pub const concat_name = "makeConcatWithConstants";
/// `javac` writes this one if the user asks for it.
const plain_concat_name = "makeConcat";
const plain_concat_descriptor = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;";
pub const concat_descriptor = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;";

/// Whether a concatenation can give its text as this type. `javac` writes that of
/// the variable for `+=`.
fn takesText(descriptor: []const u8) bool {
    for ([_][]const u8{ "String", "Object", "CharSequence", "Comparable", "constant/Constable", "constant/ConstantDesc" }) |name| {
        if (descriptor.len == "Ljava/lang/;".len + name.len and std.mem.startsWith(u8, descriptor, "Ljava/lang/") and std.mem.eql(u8, descriptor["Ljava/lang/".len..][0..name.len], name)) return true;
    }
    return std.mem.eql(u8, descriptor, "Ljava/io/Serializable;");
}

/// The limit of the bootstrap method. `javac` splits what is longer.
const max_slots = 200;

/// Whether the compiler itself does what this bootstrap method would.
pub fn isConcatenation(arena: Allocator, cf: *const classfile.ClassFile, dynamic: classfile.DynamicRef) error{OutOfMemory}!bool {
    const descriptor = cf.utf8(cf.constants[dynamic.name_and_type].name_and_type.descriptor);
    const takes = try paramDescriptors(arena, descriptor);
    const kinds = try arena.alloc(Text.Kind, takes.len);
    for (takes, kinds) |param, *kind| kind.* = Text.Kind.ofDescriptor(param) orelse return false;
    const parts = concatenation(arena, cf, dynamic, descriptor, kinds) catch return error.OutOfMemory;
    return parts != null;
}

/// What an `invokedynamic` puts together if its bootstrap method is one of
/// `StringConcatFactory`, as `javac` writes it for `+`.
/// Null if it is another one, or if that one would refuse the call.
fn concatenation(arena: Allocator, cf: *const classfile.ClassFile, dynamic: classfile.DynamicRef, descriptor: []const u8, args: []const Text.Kind) VerifyError!?[]Text.Part {
    const bootstrap = cf.bootstrap_methods[dynamic.bootstrap];
    const handle = cf.constants[bootstrap.method_ref].method_handle;
    const invoke_static = 6;
    if (handle.kind != invoke_static or cf.constants[handle.reference] != .methodref) return null;
    const method = cf.constants[handle.reference].methodref;
    const signature = cf.constants[method.name_and_type].name_and_type;
    if (!std.mem.eql(u8, classNameAt(cf, method.class).?, concat_class) or !takesText(resultDescriptor(descriptor))) return null;
    if (std.mem.eql(u8, cf.utf8(signature.name), plain_concat_name) and std.mem.eql(u8, cf.utf8(signature.descriptor), plain_concat_descriptor)) {
        if ((Text{ .parts = &.{}, .args = args }).slots() > max_slots or bootstrap.arguments.len != 0) return null;
        const all = try arena.alloc(Text.Part, args.len);
        for (all, 0..) |*part, i| part.* = .{ .arg = i };
        return all;
    }
    if (!std.mem.eql(u8, cf.utf8(signature.name), concat_name) or !std.mem.eql(u8, cf.utf8(signature.descriptor), concat_descriptor)) return null;
    var constants = bootstrap.arguments;
    if (constants.len == 0 or cf.constants[constants[0]] != .string) return null;
    // Modified UTF-8 has these two characters as they are.
    const recipe = cf.utf8(cf.constants[constants[0]].string);
    constants = constants[1..];
    var parts: std.ArrayList(Text.Part) = .empty;
    var next: usize = 0;
    var from: usize = 0;
    while (from < recipe.len) {
        const to = std.mem.indexOfAnyPos(u8, recipe, from, "\x01\x02") orelse recipe.len;
        if (to != from) {
            try parts.append(arena, .{ .constant = .{ .text = recipe[from..to] } });
            from = to;
            continue;
        }
        if (recipe[from] == 1) {
            try parts.append(arena, .{ .arg = next });
            next += 1;
        } else {
            if (constants.len == 0 or cf.constants[constants[0]] != .string) return null;
            try parts.append(arena, .{ .constant = .{ .text = cf.utf8(cf.constants[constants[0]].string) } });
            constants = constants[1..];
        }
        from += 1;
    }
    const text: Text = .{ .args = args, .parts = parts.items };
    if (next != args.len or text.slots() > max_slots or constants.len != 0) return null;
    return parts.items;
}

fn declares(cf: *const classfile.ClassFile, field: Resolved) bool {
    for (cf.fields) |f| {
        if (std.mem.eql(u8, f.name, field.name) and std.mem.eql(u8, f.descriptor, field.descriptor)) return true;
    }
    return false;
}

/// What the array instruction at this distance from `iaload` or `iastore`
/// works on. The same instruction is for bytes and for booleans.
fn elemOf(distance: u8) Elem {
    return switch (distance) {
        0 => .int,
        1 => .long,
        2 => .float,
        3 => .double,
        5 => .byte,
        6 => .char,
        7 => .short,
        else => unreachable,
    };
}

const Work = struct {
    arena: Allocator,
    world: *const program.Classes,
    locals: []Ty,
    stack: []Ty,
    depth: *usize,
    spot: *Spot,
    code: classfile.Code,
    in: Raw,

    fn push(w: Work, ty: Ty) VerifyError!void {
        if (w.depth.* == w.stack.len) return mark(w.spot, w.code, w.in, error.StackOverflow);
        w.stack[w.depth.*] = ty;
        w.depth.* += 1;
    }

    fn pop(w: Work) VerifyError!Ty {
        if (w.depth.* == 0) return mark(w.spot, w.code, w.in, error.BadStack);
        w.depth.* -= 1;
        return w.stack[w.depth.*];
    }

    fn popInt(w: Work) VerifyError!void {
        switch (try w.pop()) {
            .int => {},
            else => return mark(w.spot, w.code, w.in, error.BadStack),
        }
    }

    fn pushPrim(w: Work, ty: Prim) VerifyError!void {
        try w.push(ty.first());
        if (ty.first().second()) |second| try w.push(second);
    }

    fn popPrim(w: Work, ty: Prim) VerifyError!void {
        // The top slot. Below the second slot of a long or a double is its
        // first one, as the stack is kept.
        const top = ty.first().second() orelse ty.first();
        if (!oneAssignable(try w.pop(), top)) return mark(w.spot, w.code, w.in, error.BadStack);
        if (ty.slots() == 2) _ = try w.pop();
    }

    /// Pushes a value of this type, which has a `Prim`.
    fn pushDescriptor(w: Work, desc: []const u8) VerifyError!void {
        const ty = Prim.ofDescriptor(desc).?;
        if (ty == .ref) try w.push(tyOf(w.world, desc)) else try w.pushPrim(ty);
    }

    /// Null if there is a type whose text is not known here.
    fn textOf(w: Work, takes: []const []const u8) VerifyError!?[]Text.Kind {
        const kinds = try w.arena.alloc(Text.Kind, takes.len);
        for (takes, kinds) |param, *kind| kind.* = Text.Kind.ofDescriptor(param) orelse return null;
        return kinds;
    }

    fn popDescriptor(w: Work, desc: []const u8) VerifyError!void {
        const ty = Prim.ofDescriptor(desc).?;
        if (ty == .ref) try w.needAssignable(try w.popObject(), tyOf(w.world, desc)) else try w.popPrim(ty);
    }

    /// Also one that is not initialized.
    fn popReference(w: Work) VerifyError!Ty {
        const ty = try w.pop();
        try w.needReference(ty);
        return ty;
    }

    fn popObject(w: Work) VerifyError!Ty {
        const ty = try w.popReference();
        return if (ty.isUninit()) mark(w.spot, w.code, w.in, error.BadStack) else ty;
    }

    fn needReference(w: Work, ty: Ty) VerifyError!void {
        if (ty.isReference()) return;
        return mark(w.spot, w.code, w.in, switch (ty) {
            .foreign => error.UnsupportedType,
            else => error.BadStack,
        });
    }

    fn needAssignable(w: Work, have: Ty, want: Ty) VerifyError!void {
        switch (try fits(w.world, have, want)) {
            .yes => {},
            .no => return mark(w.spot, w.code, w.in, error.BadStack),
            .unknown => return mark(w.spot, w.code, w.in, error.UnsupportedType),
        }
    }

    /// Pops the arguments and an object of this class, and pushes the result.
    fn instanceCall(w: Work, m: Resolved, how: Call.How, class_name: []const u8) VerifyError!Call {
        if (!acceptsDescriptor(w.world, m.descriptor)) return mark(w.spot, w.code, w.in, error.UnsupportedSignature);
        var args = std.mem.reverseIterator(try paramDescriptors(w.arena, m.descriptor));
        while (args.next()) |param| try w.popDescriptor(param);
        try w.needAssignable(try w.popReference(), .{ .object = class_name });
        if (resultOf(m.descriptor) != null) try w.pushDescriptor(resultDescriptor(m.descriptor));
        return .{ .class_name = m.class_name, .method_name = m.name, .descriptor = m.descriptor, .how = how, .interface = m.interface };
    }

    /// An array for an instruction that names this element type, or null.
    fn popArray(w: Work, named: Elem) VerifyError!Elem {
        const ty = try w.pop();
        if (ty == .null) return named;
        if (ty == .object) {
            const elem = Elem.ofArray(ty.object);
            if (elem == named or (named == .byte and elem == .boolean)) return elem.?;
        }
        // Only `byte[]` and `boolean[]` have the same instructions.
        if (ty == .either) {
            for (ty.either) |name| {
                const elem = Elem.ofArray(name);
                if (elem != named and (named != .byte or elem != .boolean)) break;
            } else return w.elemOfEach(ty.either);
        }
        return mark(w.spot, w.code, w.in, error.BadStack);
    }

    /// An array of arrays, or null. The result is the type of what it holds.
    fn popOuterArray(w: Work) VerifyError!Ty {
        const ty = try w.pop();
        if (ty == .null) return .null;
        if (ty == .foreign and ty.foreign[0] == '[') return mark(w.spot, w.code, w.in, error.UnsupportedType);
        if (ty == .object) if (Elem.ofArray(ty.object) == .ref) return .{ .object = componentOf(ty.object) };
        if (ty == .either) {
            var held: Ty = .null;
            for (ty.either) |name| {
                if (Elem.ofArray(name) != .ref) break;
                held = try common(w.arena, w.world, held, .{ .object = componentOf(name) });
            } else return held;
        }
        return mark(w.spot, w.code, w.in, error.BadStack);
    }

    /// What arrays of these classes hold, which decides on the machine code.
    fn elemOfEach(w: Work, names: []const []const u8) VerifyError!Elem {
        const first = Elem.ofArray(names[0]) orelse return mark(w.spot, w.code, w.in, error.BadStack);
        for (names[1..]) |name| {
            const elem = Elem.ofArray(name) orelse return mark(w.spot, w.code, w.in, error.BadStack);
            if (elem != first) return mark(w.spot, w.code, w.in, error.UnsupportedType);
        }
        return first;
    }

    /// The local this instruction names, when the whole value fits.
    fn localSlot(w: Work, ty: Prim) VerifyError!u16 {
        const slot: u16 = switch (w.in.op) {
            0x1a...0x2d => (w.in.op - 0x1a) % 4,
            0x3b...0x4e => (w.in.op - 0x3b) % 4,
            else => w.in.local.?,
        };
        if (@as(usize, slot) + ty.slots() > w.locals.len) return mark(w.spot, w.code, w.in, error.BadLocalIndex);
        return slot;
    }

    /// `slot` is about to change. The other half of a long or double in it
    /// is no longer a value.
    fn overwrite(w: Work, slot: usize) void {
        if (w.locals[slot].second() != null) w.locals[slot + 1] = .top;
        if (w.locals[slot].isSecond()) w.locals[slot - 1] = .top;
        w.locals[slot] = .top;
    }
};

/// No long or double is cut in two at or above slot `from`, or at the border
/// below it. Everything lower was checked before.
fn wholeValues(stack: []const Ty, from: usize) bool {
    for (from -| 1..stack.len) |i| {
        if (stack[i].second()) |second| {
            if (i + 1 == stack.len or !oneAssignable(stack[i + 1], second)) return false;
        }
        if (stack[i].isSecond()) {
            if (i == 0) return false;
            const second = stack[i - 1].second() orelse return false;
            if (!oneAssignable(stack[i], second)) return false;
        }
    }
    return true;
}

const Resolved = struct {
    class_name: []const u8,
    name: []const u8,
    descriptor: []const u8,
    /// The constant is a `CONSTANT_InterfaceMethodref`.
    interface: bool,
};

fn member(
    cf: *const classfile.ClassFile,
    index: u16,
    want: enum { field, method, interface_method, any_method },
    spot: *Spot,
    code: classfile.Code,
    in: Raw,
) VerifyError!Resolved {
    if (index == 0 or index >= cf.constants.len) return mark(spot, code, in, error.BadConstant);
    const ref = switch (want) {
        .field => switch (cf.constants[index]) {
            .fieldref => |r| r,
            else => return mark(spot, code, in, error.BadConstant),
        },
        .method => switch (cf.constants[index]) {
            .methodref => |r| r,
            else => return mark(spot, code, in, error.BadConstant),
        },
        .interface_method => switch (cf.constants[index]) {
            .interface_methodref => |r| r,
            else => return mark(spot, code, in, error.BadConstant),
        },
        .any_method => switch (cf.constants[index]) {
            .methodref => |r| r,
            // JVMS 4.9.1
            .interface_methodref => |r| if (cf.major >= 52) r else return mark(spot, code, in, error.BadConstant),
            else => return mark(spot, code, in, error.BadConstant),
        },
    };
    const class_name = classNameAt(cf, ref.class) orelse return mark(spot, code, in, error.BadConstant);
    if (ref.name_and_type == 0 or ref.name_and_type >= cf.constants.len) return mark(spot, code, in, error.BadConstant);
    const nt = switch (cf.constants[ref.name_and_type]) {
        .name_and_type => |n| n,
        else => return mark(spot, code, in, error.BadConstant),
    };
    const name = resolvedName(cf, nt.name) orelse return mark(spot, code, in, error.BadConstant);
    const descriptor = resolvedName(cf, nt.descriptor) orelse return mark(spot, code, in, error.BadConstant);
    return .{
        .class_name = class_name,
        .name = name,
        .descriptor = descriptor,
        .interface = cf.constants[index] == .interface_methodref,
    };
}

/// The call that gives a constant which Java finds out when an instruction first
/// needs it. Null for others.
fn lateConstant(world: *const program.Classes, cf: *const classfile.ClassFile, index: u16, w: *Work, spot: *Spot, code: classfile.Code, in: Raw) VerifyError!?InstOp {
    for (cf.calls) |call| if (call.constant == index) {
        if (index >= cf.constants.len) break;
        const is = switch (cf.constants[index]) {
            .method_handle => "Ljava/lang/invoke/MethodHandle;",
            .method_type => "Ljava/lang/invoke/MethodType;",
            .dynamic => |of| cf.utf8(cf.constants[of.name_and_type].name_and_type.descriptor),
            else => return null,
        };
        // `ldc2_w` is for these two, and the others are not.
        if ((in.op == 0x14) != (is[0] == 'J' or is[0] == 'D')) return mark(spot, code, in, error.BadConstant);
        for (call.types) |ty| if (!acceptsDescriptor(world, ty)) return mark(spot, code, in, error.UnsupportedSignature);
        try w.pushDescriptor(is);
        return .{ .call = .{ .class_name = call.class_name, .method_name = dynamic_zig.constant_name, .descriptor = try std.mem.concat(w.arena, u8, &.{ "()", is }), .interface = false } };
    };
    return null;
}

fn intConstant(
    cf: *const classfile.ClassFile,
    index: u16,
    spot: *Spot,
    code: classfile.Code,
    in: Raw,
) VerifyError!i32 {
    if (index == 0 or index >= cf.constants.len) return mark(spot, code, in, error.BadConstant);
    return switch (cf.constants[index]) {
        .integer => |v| v,
        .class, .method_handle, .method_type, .dynamic => mark(spot, code, in, error.UnsupportedConstant),
        else => mark(spot, code, in, error.BadConstant),
    };
}

/// Whether this is what `new` of `String` pushed, before the constructor ran.
fn isNewString(cf: *const classfile.ClassFile, code: classfile.Code, ty: Ty) bool {
    if (ty != .uninit) return false;
    return std.mem.eql(u8, classNameAt(cf, std.mem.readInt(u16, code.code[ty.uninit + 1 ..][0..2], .big)) orelse "", "java/lang/String");
}

fn classNameAt(cf: *const classfile.ClassFile, index: u16) ?[]const u8 {
    if (index == 0 or index >= cf.constants.len) return null;
    const utf = switch (cf.constants[index]) {
        .class => |u| u,
        else => return null,
    };
    if (utf == 0 or utf >= cf.constants.len) return null;
    return switch (cf.constants[utf]) {
        .utf8 => |s| s,
        else => null,
    };
}

fn resolvedName(cf: *const classfile.ClassFile, index: u16) ?[]const u8 {
    if (index == 0 or index >= cf.constants.len) return null;
    return switch (cf.constants[index]) {
        .utf8 => |s| s,
        else => null,
    };
}

fn condOf(op: u8) Cond {
    return switch (op) {
        0x99 => .eq,
        0x9a => .ne,
        0x9b => .lt,
        0x9c => .ge,
        0x9d => .gt,
        0x9e => .le,
        0x9f => .icmpeq,
        0xa0 => .icmpne,
        0xa1 => .icmplt,
        0xa2 => .icmpge,
        0xa3 => .icmpgt,
        0xa4 => .icmple,
        0xa5 => .acmpeq,
        0xa6 => .acmpne,
        0xc6 => .isnull,
        0xc7 => .notnull,
        else => .eq,
    };
}

fn mark(spot: *Spot, code: classfile.Code, in: Raw, err: VerifyError) VerifyError {
    spot.bytecode_offset = in.at;
    spot.class_file_offset = code.code_offset + in.at;
    spot.opcode_name = opcode.describe(in.op).name;
    return err;
}

/// Whether a value can be used where another type is expected. `unknown`
/// when that depends on classes that are not in the JAR, or, for an
/// interface, on what the program does.
pub const Fit = enum { yes, no, unknown };

pub fn fits(world: *const program.Classes, have: Ty, want: Ty) error{OutOfMemory}!Fit {
    if (have == .either) {
        var all: Fit = .yes;
        for (have.either) |name| switch (try fits(world, .{ .object = name }, want)) {
            .yes => {},
            .no => return .no,
            .unknown => all = .unknown,
        };
        return all;
    }
    if (want == .either) {
        if (have == .null) return .yes;
        for (want.either) |name| if (try fits(world, have, .{ .object = name }) == .yes) return .yes;
        return .unknown;
    }
    const want_name = switch (want) {
        .top => return .yes,
        .object, .foreign => |name| name,
        else => return if (std.meta.eql(have, want)) .yes else .no,
    };
    const have_name = switch (have) {
        .null => return .yes,
        .object, .foreign => |name| name,
        else => return .no,
    };
    // Arrays fit when what they hold does (JVMS 4.10.1.2).
    var h = have_name;
    var w = want_name;
    while (h[0] == '[' and w[0] == '[') {
        h = h[1..];
        w = w[1..];
    }
    if (std.mem.eql(u8, h, w)) return .yes;
    if (w.ptr != want_name.ptr) {
        if (h.len == 1 or w.len == 1) return .no;
        if (h[0] == 'L') h = h[1 .. h.len - 1];
        if (w[0] == 'L') w = w[1 .. w.len - 1];
    }
    if (w[0] == '[') return .no;
    if (std.mem.eql(u8, w, "java/lang/Object")) return .yes;
    if (h[0] == '[') {
        for (library.of_arrays) |name| if (std.mem.eql(u8, w, name)) return .yes;
        return if (world.has(w)) .no else .unknown;
    }
    return world.fits(h, w);
}

/// What a value is that has one of two types. The JVM takes the nearest common
/// superclass and lets everything pass as an interface (JVMS 4.10.2.2). Here
/// all classes are kept, so that nothing passes which would fail later.
fn common(arena: Allocator, world: *const program.Classes, a: Ty, b: Ty) error{OutOfMemory}!Ty {
    if (try fits(world, a, b) == .yes) return b;
    if (try fits(world, b, a) == .yes) return a;
    var names: std.ArrayList([]const u8) = .empty;
    for ([_]Ty{ a, b }) |ty| {
        const alone: [1][]const u8 = .{if (ty == .object) ty.object else ""};
        const all: []const []const u8 = switch (ty) {
            .object => &alone,
            .either => |all| all,
            else => return .top,
        };
        next: for (all) |name| {
            var i: usize = 0;
            while (i < names.items.len) {
                const other = names.items[i];
                if (try fits(world, .{ .object = name }, .{ .object = other }) == .yes) continue :next;
                if (try fits(world, .{ .object = other }, .{ .object = name }) == .yes) _ = names.orderedRemove(i) else i += 1;
            }
            try names.append(arena, name);
        }
    }
    return .{ .either = try names.toOwnedSlice(arena) };
}

/// For types other than classes, which need no `Classes`.
fn oneAssignable(have: Ty, want: Ty) bool {
    return want == .top or std.meta.eql(have, want);
}

fn assignable(world: *const program.Classes, have: State, want: State) error{OutOfMemory}!Fit {
    if (have.locals.len != want.locals.len or have.stack.len != want.stack.len) return .no;
    if (have.this_uninit and !want.this_uninit) return .no;
    var result: Fit = .yes;
    for ([_][2][]const Ty{ .{ have.locals, want.locals }, .{ have.stack, want.stack } }) |pair| {
        for (pair[0], pair[1]) |h, w| switch (try fits(world, h, w)) {
            .yes => {},
            .no => return .no,
            .unknown => result = .unknown,
        };
    }
    return result;
}

/// Of assignable states: whether each reference stays one of a class that the
/// program can have.
fn keepsMarkers(have: State, want: State) bool {
    for ([_][2][]const Ty{ .{ have.locals, want.locals }, .{ have.stack, want.stack } }) |pair| {
        for (pair[0], pair[1]) |h, w| {
            if (w == .foreign and h.isReference()) return false;
        }
    }
    return true;
}

/// Types as a frame or a descriptor lists them, one for each value, to slots.
fn slotsOf(arena: Allocator, values: []const Ty) VerifyError![]const Ty {
    var wide: usize = 0;
    for (values) |ty| wide += @intFromBool(ty.second() != null);
    if (wide == 0) return values;
    const out = try arena.alloc(Ty, values.len + wide);
    var i: usize = 0;
    for (values) |ty| {
        out[i] = ty;
        i += 1;
        if (ty.second()) |second| {
            out[i] = second;
            i += 1;
        }
    }
    return out;
}

fn padLocals(arena: Allocator, prefix: []const Ty, max_locals: u16) VerifyError![]Ty {
    const out = try arena.alloc(Ty, max_locals);
    for (out, 0..) |*dst, i| dst.* = if (i < prefix.len) prefix[i] else .top;
    return out;
}

fn holdsUninitThis(f: MapFrame) bool {
    for (f.locals) |ty| if (ty == .uninit_this) return true;
    return false;
}

fn argumentPrefix(
    arena: Allocator,
    world: *const program.Classes,
    cf: *const classfile.ClassFile,
    method: *const classfile.Method,
    code_offset: usize,
    spot: *Spot,
) VerifyError![]Ty {
    var list: std.ArrayList(Ty) = .empty;
    if (method.access_flags & classfile.acc.static == 0) {
        const constructs = std.mem.eql(u8, method.name, "<init>");
        try list.append(arena, if (constructs) .uninit_this else .{ .object = cf.thisName() });
    }
    const desc = method.descriptor;
    if (desc.len < 3 or desc[0] != '(') {
        spot.bytecode_offset = 0;
        spot.class_file_offset = code_offset;
        return error.BadStack;
    }
    var i: usize = 1;
    while (i < desc.len and desc[i] != ')') {
        const end = fieldEnd(desc, i) orelse {
            spot.bytecode_offset = 0;
            spot.class_file_offset = code_offset;
            return error.BadStack;
        };
        try list.append(arena, tyOf(world, desc[i..end]));
        i = end;
    }
    return list.toOwnedSlice(arena);
}

/// Of a value with this descriptor.
fn tyOf(world: *const program.Classes, desc: []const u8) Ty {
    if (Prim.of(desc[0])) |prim| return prim.first();
    return classTy(world, if (desc[0] == 'L') desc[1 .. desc.len - 1] else desc);
}

/// Of an object of this class or array.
fn classTy(world: *const program.Classes, name: []const u8) Ty {
    const known = if (leafClass(name)) |leaf| world.has(leaf) else Elem.ofArray(name) != null;
    return if (known) .{ .object = name } else .{ .foreign = name };
}

/// The class that an array holds objects of in its last dimension, or the
/// class itself. Null for an array of a primitive type.
pub fn leafClass(name: []const u8) ?[]const u8 {
    if (name[0] != '[') return name;
    const last = std.mem.trimStart(u8, name, "[");
    return if (last.len > 2 and last[0] == 'L') last[1 .. last.len - 1] else null;
}

/// The class name of what an array of objects or arrays holds.
pub fn componentOf(name: []const u8) []const u8 {
    return if (name[1] == '[') name[1..] else name[2 .. name.len - 1];
}

fn fieldEnd(s: []const u8, start: usize) ?usize {
    var i = start;
    while (i < s.len and s[i] == '[') i += 1;
    if (i >= s.len) return null;
    switch (s[i]) {
        'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z' => return i + 1,
        'L' => {
            const semi = std.mem.indexOfScalarPos(u8, s, i + 1, ';') orelse return null;
            return semi + 1;
        },
        else => return null,
    }
}

fn parseStackMap(
    arena: Allocator,
    world: *const program.Classes,
    cf: *const classfile.ClassFile,
    code: classfile.Code,
    prefix: []const Ty,
    budget: *Budget,
    spot: *Spot,
) VerifyError![]MapFrame {
    const data = code.stack_map_table orelse return &.{};
    var cur = Cur{ .data = data };
    const n = try cur.half(spot, code);
    var frames: std.ArrayList(MapFrame) = .empty;
    // One type for each value, and the same in slots.
    var locals: []const Ty = prefix;
    var local_slots = try slotsOf(arena, prefix);
    var prev: i32 = -1;
    var nseen: u16 = 0;
    while (nseen < n) : (nseen += 1) {
        const kind = try cur.byte(spot, code);
        var delta: u16 = undefined;
        var next_locals: []const Ty = locals;
        var stack: []Ty = &.{};
        if (kind <= 63) {
            delta = kind;
        } else if (kind <= 127) {
            delta = kind - 64;
            stack = try one(arena, try cur.vtype(world, cf, spot, code));
        } else if (kind == 247) {
            delta = try cur.half(spot, code);
            stack = try one(arena, try cur.vtype(world, cf, spot, code));
        } else if (kind >= 248 and kind <= 250) {
            delta = try cur.half(spot, code);
            const k = @as(usize, 251) - @as(usize, kind);
            if (k > locals.len) return badMap(spot, code, prev);
            next_locals = locals[0 .. locals.len - k];
        } else if (kind == 251) {
            delta = try cur.half(spot, code);
        } else if (kind >= 252 and kind <= 254) {
            delta = try cur.half(spot, code);
            const k = @as(usize, kind) - 251;
            const added = try arena.alloc(Ty, k);
            for (added) |*item| item.* = try cur.vtype(world, cf, spot, code);
            try budget.charge(locals.len + k);
            const merged = try arena.alloc(Ty, locals.len + k);
            @memcpy(merged[0..locals.len], locals);
            @memcpy(merged[locals.len..], added);
            next_locals = merged;
        } else if (kind == 255) {
            delta = try cur.half(spot, code);
            const nloc: usize = try cur.half(spot, code);
            // Every type takes at least one byte.
            try cur.need(nloc, spot, code);
            const locs = try arena.alloc(Ty, nloc);
            for (locs) |*item| item.* = try cur.vtype(world, cf, spot, code);
            const nstk: usize = try cur.half(spot, code);
            try cur.need(nstk, spot, code);
            stack = try arena.alloc(Ty, nstk);
            for (stack) |*item| item.* = try cur.vtype(world, cf, spot, code);
            next_locals = locs;
        } else return badMap(spot, code, prev);

        const at_i: i32 = if (prev < 0) delta else prev + @as(i32, delta) + 1;
        if (at_i < 0 or at_i >= code.code.len) return badMap(spot, code, prev);
        const at: u16 = @intCast(at_i);
        if (next_locals.ptr != locals.ptr or next_locals.len != locals.len) {
            try budget.charge(2 * next_locals.len);
            local_slots = try slotsOf(arena, next_locals);
            locals = next_locals;
        }
        const stack_slots = try slotsOf(arena, stack);
        if (stack_slots.len > code.max_stack or local_slots.len > code.max_locals) return badMap(spot, code, at_i);
        try frames.append(arena, .{ .at = at, .locals = local_slots, .stack = stack_slots });
        prev = at_i;
    }
    if (cur.i != data.len) return badMap(spot, code, prev);
    return frames.toOwnedSlice(arena);
}

fn one(arena: Allocator, ty: Ty) VerifyError![]Ty {
    const s = try arena.alloc(Ty, 1);
    s[0] = ty;
    return s;
}

fn badMap(spot: *Spot, code: classfile.Code, prev: i32) VerifyError {
    if (prev >= 0) {
        spot.bytecode_offset = @intCast(prev);
        spot.class_file_offset = code.code_offset + @as(usize, @intCast(prev));
    } else {
        spot.bytecode_offset = 0;
        spot.class_file_offset = code.code_offset;
    }
    spot.opcode_name = "StackMapTable";
    return error.BadStackMap;
}

const Cur = struct {
    data: []const u8,
    i: usize = 0,

    fn need(c: Cur, n: usize, spot: *Spot, code: classfile.Code) VerifyError!void {
        if (c.data.len - c.i < n) return badMap(spot, code, -1);
    }

    fn byte(c: *Cur, spot: *Spot, code: classfile.Code) VerifyError!u8 {
        try c.need(1, spot, code);
        const v = c.data[c.i];
        c.i += 1;
        return v;
    }

    fn half(c: *Cur, spot: *Spot, code: classfile.Code) VerifyError!u16 {
        try c.need(2, spot, code);
        const v = std.mem.readInt(u16, c.data[c.i..][0..2], .big);
        c.i += 2;
        return v;
    }

    fn vtype(c: *Cur, world: *const program.Classes, cf: *const classfile.ClassFile, spot: *Spot, code: classfile.Code) VerifyError!Ty {
        const tag = try c.byte(spot, code);
        switch (tag) {
            0 => return .top,
            1 => return .int,
            2 => return .float,
            3 => return .double,
            4 => return .long,
            5 => return .null,
            6 => return .uninit_this,
            7 => {
                const idx = try c.half(spot, code);
                const name = classNameAt(cf, idx) orelse return badMap(spot, code, -1);
                return classTy(world, name);
            },
            8 => return .{ .uninit = try c.half(spot, code) },
            else => return badMap(spot, code, -1),
        }
    }
};

/// The instructions, and for each offset up to the end whether one starts or
/// the code ends there.
pub fn decode(arena: Allocator, code: []const u8, code_offset: usize, old: bool, spot: *Spot) VerifyError!struct { []Raw, []const bool } {
    var raw: std.ArrayList(Raw) = .empty;
    var at: usize = 0;
    while (at < code.len) {
        const start = at;
        const op = code[at];
        const info = opcode.describe(op);
        var item = Raw{ .at = @intCast(start), .op = op, .len = 0 };
        switch (info.form) {
            .invalid => {
                spot.bytecode_offset = @intCast(start);
                spot.class_file_offset = code_offset + start;
                spot.opcode_name = "unknown";
                return error.BadOpcode;
            },
            .fixed => {
                if (start + info.len > code.len) return truncated(spot, code_offset, start, op);
                try fillFixed(code, code_offset, spot, &item);
                at = start + info.len;
                item.len = info.len;
            },
            .wide => {
                const len = try wideLen(code, code_offset, spot, start);
                item.len = @intCast(len);
                // From here on it is the instruction it widens.
                item.op = code[start + 1];
                item.local = std.mem.readInt(u16, code[start + 2 ..][0..2], .big);
                if (item.op == 0x84) item.imm = std.mem.readInt(i16, code[start + 4 ..][0..2], .big);
                at = start + len;
            },
            .tableswitch => {
                item.@"switch", at = try parseTable(arena, code, code_offset, spot, start);
                item.len = @intCast(at - start);
            },
            .lookupswitch => {
                item.@"switch", at = try parseLookup(arena, code, code_offset, spot, start);
                item.len = @intCast(at - start);
            },
        }
        // JVMS 4.9.1: jsr, ret and jsr_w are not in a class file of version
        // 51.0 or later.
        if (!old and (item.op == 0xa8 or item.op == 0xa9 or item.op == 0xc9)) {
            spot.bytecode_offset = @intCast(start);
            spot.class_file_offset = code_offset + start;
            spot.opcode_name = opcode.describe(item.op).name;
            return error.BadOpcode;
        }
        try raw.append(arena, item);
    }

    const starts = try arena.alloc(bool, code.len + 1);
    @memset(starts, false);
    for (raw.items) |in| starts[in.at] = true;
    for (raw.items) |in| {
        if (in.target) |tg| if (!starts[tg]) return branchErr(spot, code_offset, in.at, in.op);
        if (in.@"switch") |s| {
            if (!starts[s.default]) return branchErr(spot, code_offset, in.at, in.op);
            for (s.targets) |tg| if (!starts[tg]) return branchErr(spot, code_offset, in.at, in.op);
        }
    }
    // The end of the code ends a range of local variables too.
    starts[code.len] = true;
    return .{ try raw.toOwnedSlice(arena), starts };
}

fn fillFixed(
    code: []const u8,
    code_offset: usize,
    spot: *Spot,
    item: *Raw,
) VerifyError!void {
    const op = item.op;
    const at = item.at;
    switch (op) {
        0x10 => item.imm = @as(i8, @bitCast(code[at + 1])),
        0x11 => item.imm = std.mem.readInt(i16, code[at + 1 ..][0..2], .big),
        0x12 => item.cp = code[at + 1],
        0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38, 0x39, 0x3a, 0xa9, 0xbc => item.local = code[at + 1],
        0x84 => {
            item.local = code[at + 1];
            item.imm = @as(i8, @bitCast(code[at + 2]));
        },
        0x13, 0x14, 0xb2, 0xb3, 0xb4, 0xb5, 0xb6, 0xb7, 0xb8, 0xbb, 0xbd, 0xc0, 0xc1 => {
            item.cp = std.mem.readInt(u16, code[at + 1 ..][0..2], .big);
        },
        0x99...0xa8, 0xc6, 0xc7 => {
            item.target = try relTarget(code, code_offset, spot, at, 2);
        },
        0xb9, 0xba => item.cp = std.mem.readInt(u16, code[at + 1 ..][0..2], .big),
        0xc5 => {
            item.cp = std.mem.readInt(u16, code[at + 1 ..][0..2], .big);
            item.imm = code[at + 3];
        },
        0xc8, 0xc9 => item.target = try relTarget(code, code_offset, spot, at, 4),
        else => {},
    }
}

fn relTarget(code: []const u8, code_offset: usize, spot: *Spot, at: u16, width: usize) VerifyError!u16 {
    const rel: i64 = switch (width) {
        2 => std.mem.readInt(i16, code[at + 1 ..][0..2], .big),
        4 => std.mem.readInt(i32, code[at + 1 ..][0..4], .big),
        else => unreachable,
    };
    const abs = @as(i64, at) + rel;
    if (abs < 0 or abs >= code.len) return branchErr(spot, code_offset, at, code[at]);
    return @intCast(abs);
}

fn wideLen(code: []const u8, code_offset: usize, spot: *Spot, at: usize) VerifyError!usize {
    if (at + 1 >= code.len) return truncated(spot, code_offset, at, 0xc4);
    const w = code[at + 1];
    const len: usize = switch (w) {
        0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38, 0x39, 0x3a, 0xa9 => 4,
        0x84 => 6,
        else => {
            spot.bytecode_offset = @intCast(at);
            spot.class_file_offset = code_offset + at;
            spot.opcode_name = "wide";
            return error.BadWide;
        },
    };
    if (at + len > code.len) return truncated(spot, code_offset, at, 0xc4);
    return len;
}

/// The instruction at `at` and the offset after it.
const Parsed = struct { *const Switch, usize };

fn parseTable(arena: Allocator, code: []const u8, code_offset: usize, spot: *Spot, at: usize) VerifyError!Parsed {
    var pos = (at + 4) & ~@as(usize, 3);
    if (pos + 12 > code.len) return truncated(spot, code_offset, at, 0xaa);
    const default = try switchTarget(code, code_offset, spot, at, pos);
    const low = readI32(code, pos + 4);
    const high = readI32(code, pos + 8);
    pos += 12;
    if (low > high) return switchErr(spot, code_offset, at, 0xaa);
    const n: usize = @intCast(@as(i64, high) - low + 1);
    if (n > (code.len - pos) / 4) return truncated(spot, code_offset, at, 0xaa);
    const keys = try arena.alloc(i32, n);
    const targets = try arena.alloc(u16, n);
    for (keys, targets, 0..) |*key, *target, i| {
        key.* = @intCast(@as(i64, low) + @as(i64, @intCast(i)));
        target.* = try switchTarget(code, code_offset, spot, at, pos);
        pos += 4;
    }
    return .{ try newSwitch(arena, .{ .default = default, .keys = keys, .targets = targets }), pos };
}

fn parseLookup(arena: Allocator, code: []const u8, code_offset: usize, spot: *Spot, at: usize) VerifyError!Parsed {
    var pos = (at + 4) & ~@as(usize, 3);
    if (pos + 8 > code.len) return truncated(spot, code_offset, at, 0xab);
    const default = try switchTarget(code, code_offset, spot, at, pos);
    const npairs = readI32(code, pos + 4);
    pos += 8;
    if (npairs < 0) return switchErr(spot, code_offset, at, 0xab);
    const n: usize = @intCast(npairs);
    if (n > (code.len - pos) / 8) return truncated(spot, code_offset, at, 0xab);
    const keys = try arena.alloc(i32, n);
    const targets = try arena.alloc(u16, n);
    for (keys, targets, 0..) |*key, *target, i| {
        key.* = readI32(code, pos);
        if (i > 0 and key.* <= keys[i - 1]) return switchErr(spot, code_offset, at, 0xab);
        target.* = try switchTarget(code, code_offset, spot, at, pos + 4);
        pos += 8;
    }
    return .{ try newSwitch(arena, .{ .default = default, .keys = keys, .targets = targets }), pos };
}

fn newSwitch(arena: Allocator, s: Switch) VerifyError!*const Switch {
    const out = try arena.create(Switch);
    out.* = s;
    return out;
}

/// The target of the switch at `at` whose offset is stored at `pos`.
fn switchTarget(code: []const u8, code_offset: usize, spot: *Spot, at: usize, pos: usize) VerifyError!u16 {
    const abs = @as(i64, @intCast(at)) + readI32(code, pos);
    if (abs < 0 or abs >= code.len) return branchErr(spot, code_offset, @intCast(at), code[at]);
    return @intCast(abs);
}

fn readI32(code: []const u8, at: usize) i32 {
    return std.mem.readInt(i32, code[at..][0..4], .big);
}

fn truncated(spot: *Spot, code_offset: usize, at: usize, op: u8) VerifyError {
    spot.bytecode_offset = @intCast(at);
    spot.class_file_offset = code_offset + at;
    spot.opcode_name = opcode.describe(op).name;
    return error.TruncatedInstruction;
}

fn branchErr(spot: *Spot, code_offset: usize, at: u16, op: u8) VerifyError {
    spot.bytecode_offset = at;
    spot.class_file_offset = code_offset + at;
    spot.opcode_name = opcode.describe(op).name;
    return error.BadBranchTarget;
}

fn switchErr(spot: *Spot, code_offset: usize, at: usize, op: u8) VerifyError {
    spot.bytecode_offset = @intCast(at);
    spot.class_file_offset = code_offset + at;
    spot.opcode_name = opcode.describe(op).name;
    return error.BadSwitch;
}

// ---------------------------------------------------------------------------
// Tests

const t = std.testing;
const no_classes: program.Classes = .{ .arena = t.failing_allocator, .list = &.{} };
const CT = classfile.testing;

fn run(
    comptime desc: []const u8,
    bytecode: []const u8,
    max_stack: u16,
    max_locals: u16,
    smt: ?[]const u8,
) !struct { insts: []Inst, spot: Spot, arena: std.heap.ArenaAllocator } {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    errdefer arena.deinit();
    const cf = try buildClass(&arena, desc, bytecode, max_stack, max_locals, smt);
    var spot: Spot = .{};
    const insts = try verify(arena.allocator(), &no_classes, &cf, &cf.methods[0], &spot);
    return .{ .insts = insts, .spot = spot, .arena = arena };
}

fn buildClass(
    arena: *std.heap.ArenaAllocator,
    comptime desc: []const u8,
    bytecode: []const u8,
    max_stack: u16,
    max_locals: u16,
    smt: ?[]const u8,
) !classfile.ClassFile {
    const a = arena.allocator();
    const cp = [_][]const u8{
        CT.utf8("com/example/T"),
        CT.class(1),
        CT.utf8("java/lang/Object"),
        CT.class(3),
        CT.utf8("m"),
        CT.utf8(desc),
        CT.utf8("Code"),
        CT.utf8("StackMapTable"),
        CT.utf8("[[I"),
        CT.class(9),
        CT.utf8(@as([254]u8, @splat('[')) ++ "I"),
        CT.class(11),
        CT.utf8(@as([255]u8, @splat('[')) ++ "J"),
        CT.class(13),
        CT.utf8("<init>"),
        CT.utf8("()V"),
        CT.nameAndType(15, 16),
        CT.methodref(4, 17), // of Object
    };
    // StackMapTable is nested inside Code, not a method attribute.
    var code_attrs: [1]CT.AttrSpec = undefined;
    var code_attr_n: usize = 0;
    if (smt) |s| {
        code_attrs[0] = .{ .name = 8, .data = s };
        code_attr_n = 1;
    }
    const body = try CT.code(a, max_stack, max_locals, bytecode, &.{}, code_attrs[0..code_attr_n]);
    const method_attrs = [_]CT.AttrSpec{.{ .name = 7, .data = body }};
    const methods = [_]CT.MemberSpec{.{
        .access = classfile.acc.static,
        .name = 5,
        .descriptor = 6,
        .attributes = &method_attrs,
    }};
    const bytes = try CT.build(a, .{
        .constants = &cp,
        .this_class = 2,
        .super_class = 4,
        .methods = &methods,
    });
    var diag: classfile.Diagnostic = .{};
    return classfile.parse(a, bytes, &diag);
}

test "even method verifies, including both branch targets" {
    // iload_0; iconst_1; iand; ifne +7; iconst_1; goto +4; iconst_0; ireturn
    const got = try run("(I)Z", "\x1a\x04\x7e\x9a\x00\x07\x04\xa7\x00\x04\x03\xac", 2, 1, "\x00\x02\x0a\x40\x01");
    defer got.arena.deinit();
    try t.expectEqual(@as(usize, 8), got.insts.len);
    try t.expect(got.insts[got.insts.len - 1].op == .ret_value);
}

test "stack map that drops a value is malformed" {
    try expectFail(error.InconsistentStackMap, "(I)Z", "\x1a\x04\x7e\x9a\x00\x07\x04\xa7\x00\x04\x03\xac", 2, 1, "\x00\x02\x0a\x00", 11);
}

test "branch target without a stack map is malformed" {
    try expectFail(error.MissingStackMap, "(I)Z", "\x1a\x04\x7e\x9a\x00\x07\x04\xa7\x00\x04\x03\xac", 2, 1, null, 10);
}

test "truncated instruction names its offset and is malformed" {
    try expectFail(error.TruncatedInstruction, "()V", "\x10", 1, 0, null, 0);
}

test "branch into the middle of an instruction is malformed" {
    try expectFail(error.BadBranchTarget, "()V", "\x04\x99\x00\x01\xb1", 1, 0, null, 1);
}

test "local index past max_locals is malformed" {
    try expectFail(error.BadLocalIndex, "()V", "\x1a\xb1", 1, 0, null, 0);
}

test "stack instructions move entries as JVMS 6.5 says" {
    // Entries a b c d, d on top, against the "form 1" operand stacks.
    const cases = [_]struct { Shuffle, []const u8 }{
        .{ .pop, "abc" },        .{ .pop2, "ab" },        .{ .dup, "abcdd" },
        .{ .dup_x1, "abdcd" },   .{ .dup_x2, "adbcd" },   .{ .dup2, "abcdcd" },
        .{ .dup2_x1, "acdbcd" }, .{ .dup2_x2, "cdabcd" }, .{ .swap, "abdc" },
    };
    for (cases) |case| {
        const shape = case[0].shape();
        try t.expect(shape.take <= Shuffle.max_take);
        const rest = "abcd"[0 .. 4 - shape.take];
        const taken = "abcd"[4 - shape.take ..];
        try t.expectEqualStrings(case[1][0..rest.len], rest);
        try t.expectEqual(case[1].len, rest.len + shape.put.len);
        for (shape.put, case[1][rest.len..]) |i, want| try t.expectEqual(want, taken[i]);
        try t.expectEqualStrings(@tagName(case[0]), opcode.describe(@as(u8, 0x57) + @backingInt(case[0])).name);
    }
}

test "stack instructions do not cut a long or a double in two" {
    // All stacks of up to four slots of one- and two-slot values under every
    // instruction, against the forms of JVMS 6.5: i is a category 1 value, L
    // a category 2 value, and the last letter is the top.
    const forms = [_]struct { Shuffle, []const []const u8 }{
        .{ .pop, &.{"i"} },
        .{ .pop2, &.{ "ii", "L" } },
        .{ .dup, &.{"i"} },
        .{ .dup_x1, &.{"ii"} },
        .{ .dup_x2, &.{ "iii", "Li" } },
        .{ .dup2, &.{ "ii", "L" } },
        .{ .dup2_x1, &.{ "iii", "iL" } },
        .{ .dup2_x2, &.{ "iiii", "iiL", "Lii", "LL" } },
        .{ .swap, &.{"ii"} },
    };
    const stacks = [_][]const u8{ "", "i", "L", "ii", "iL", "Li", "LL", "iii", "Lii", "iLi", "iiL", "iiii", "iiiL", "iiLi", "iLii", "Liii", "LLi", "LiL", "iLL", "LLL" };
    // lconst_0 or dconst_0
    for ([_]u8{ 0x09, 0x0e }) |two_slots| for (forms) |form| for (stacks) |values| {
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        var code: std.ArrayList(u8) = .empty;
        for (values) |v| try code.append(arena.allocator(), if (v == 'i') 0x03 else two_slots);
        try code.appendSlice(arena.allocator(), &.{ @as(u8, 0x57) + @backingInt(form[0]), 0xb1 });
        const cf = try buildClass(&arena, "()V", code.items, 16, 0, null);
        var spot: Spot = .{};
        const valid = for (form[1]) |top| {
            if (std.mem.endsWith(u8, values, top)) break true;
        } else false;
        if (valid) {
            _ = try verify(arena.allocator(), &no_classes, &cf, &cf.methods[0], &spot);
        } else {
            try t.expectError(error.BadStack, verify(arena.allocator(), &no_classes, &cf, &cf.methods[0], &spot));
        }
    };
}

test "a store into half of a long ends it" {
    // lconst_0; lstore_0; iconst_0; istore_1; lload_0; ...
    try expectFail(error.BadStack, "()V", "\x09\x3f\x03\x3c\x1e\xb1", 2, 2, null, 4);
    try expectFail(error.BadStack, "()V", "\x09\x3f\x03\x3b\x1e\xb1", 2, 2, null, 4);
    // lstore_1 over the second half of the long in 0, then lload_0.
    try expectFail(error.BadStack, "()V", "\x09\x3f\x09\x40\x1e\xb1", 2, 3, null, 4);
    // iload of the second half, and a long that does not fit into the locals.
    try expectFail(error.BadStack, "()V", "\x09\x3f\x1b\xb1", 2, 2, null, 2);
    try expectFail(error.BadLocalIndex, "()V", "\x09\x40\xb1", 2, 2, null, 1);
}

test "a long and a double never stand for each other" {
    // dconst_0; l2i; and lconst_0; ddiv under a double
    try expectFail(error.BadStack, "()V", "\x0e\x88\xb1", 2, 0, null, 1);
    try expectFail(error.BadStack, "()V", "\x0e\x09\x6f\xb1", 4, 0, null, 2);
    // dconst_0; lstore_0; dconst_0; dstore_0; lload_0; and lconst_0; lstore_0; dload_0
    try expectFail(error.BadStack, "()V", "\x0e\x3f\xb1", 2, 2, null, 1);
    try expectFail(error.BadStack, "()V", "\x0e\x47\x1e\xb1", 2, 2, null, 2);
    try expectFail(error.BadStack, "()V", "\x09\x3f\x26\xb1", 2, 2, null, 2);
    // A result of the other type.
    try expectFail(error.BadReturn, "()J", "\x0e\xaf", 2, 0, null, 1);
    try expectFail(error.BadStack, "()D", "\x09\xaf", 2, 0, null, 1);
    // goto +3; return, with a frame that types the double in local 0 as a long.
    try expectFail(error.InconsistentStackMap, "(D)V", "\xa7\x00\x03\xb1", 0, 2, "\x00\x01\xff\x00\x03\x00\x01\x04\x00\x00", 3);
}

test "a float and an int never stand for each other" {
    // fconst_0; istore_0; and iconst_0; fstore_0
    try expectFail(error.BadStack, "()V", "\x0b\x3b\xb1", 1, 1, null, 1);
    try expectFail(error.BadStack, "()V", "\x03\x43\xb1", 1, 1, null, 1);
    // fconst_0; fstore_0; iload_0; and iconst_0; istore_0; fload_0
    try expectFail(error.BadStack, "()V", "\x0b\x43\x1a\xb1", 1, 1, null, 2);
    try expectFail(error.BadStack, "()V", "\x03\x3b\x22\xb1", 1, 1, null, 2);
    // fconst_0; iconst_0; fadd; and iadd; and fconst_0; ifeq
    try expectFail(error.BadStack, "()V", "\x0b\x03\x62\xb1", 2, 0, null, 2);
    try expectFail(error.BadStack, "()V", "\x0b\x03\x60\xb1", 2, 0, null, 2);
    try expectFail(error.BadStack, "()V", "\x0b\x99\x00\x03\xb1", 1, 0, null, 1);
    // fconst_0; fconst_0; dcmpl; and fconst_0; f2d under a double
    try expectFail(error.BadStack, "()V", "\x0b\x0b\x97\xb1", 2, 0, null, 2);
    try expectFail(error.BadStack, "()V", "\x0e\x8d\xb1", 2, 0, null, 1);
    // A result of the other type.
    try expectFail(error.BadReturn, "()I", "\x0b\xae", 1, 0, null, 1);
    try expectFail(error.BadStack, "()F", "\x03\xae", 1, 0, null, 1);
    // goto +3; return, with a frame that types the float in local 0 as an int.
    try expectFail(error.InconsistentStackMap, "(F)V", "\xa7\x00\x03\xb1", 0, 1, "\x00\x01\xff\x00\x03\x00\x01\x01\x00\x00", 3);
}

test "a frame counts a float as one entry and one slot" {
    // static float m(float a, int b): L0: iinc 1 -1; iload_1; ifgt L0; fload_0; fconst_2; fdiv; freturn
    const code = "\x84\x01\xff\x1b\x9d\xff\xfc\x22\x0d\x6e\xae";
    const got = try run("(FI)F", code, 2, 2, "\x00\x01\xff\x00\x00\x00\x02\x02\x01\x00\x00");
    defer got.arena.deinit();
    const locals = got.insts[0].locals;
    try t.expectEqual(@as(usize, 2), locals.len);
    try t.expect(locals[0] == .float and locals[1] == .int);
    try t.expect(got.insts[4].op.fconst == @as(u32, @bitCast(@as(f32, 2.0))));
    try t.expect(got.insts[5].op.bin.op == .div and got.insts[5].op.bin.ty == .float);
}

test "a store into half of a double ends it" {
    // dconst_0; dstore_0; iconst_0; istore_1 or istore_0; dload_0
    try expectFail(error.BadStack, "()V", "\x0e\x47\x03\x3c\x26\xb1", 2, 2, null, 4);
    try expectFail(error.BadStack, "()V", "\x0e\x47\x03\x3b\x26\xb1", 2, 2, null, 4);
    // lstore_1 over the second half of the double in 0.
    try expectFail(error.BadStack, "()V", "\x0e\x47\x09\x40\x26\xb1", 2, 3, null, 4);
    try expectFail(error.BadLocalIndex, "()V", "\x0e\x48\xb1", 2, 2, null, 1);
}

test "a frame counts a double as one entry and two slots" {
    // static double m(double a, int b): L0: iinc 2 -1; iload_2; ifgt L0; dload_0; dreturn
    const code = "\x84\x02\xff\x1c\x9d\xff\xfc\x26\xaf";
    const got = try run("(DI)D", code, 2, 3, "\x00\x01\xff\x00\x00\x00\x02\x03\x01\x00\x00");
    defer got.arena.deinit();
    const locals = got.insts[0].locals;
    try t.expectEqual(@as(usize, 3), locals.len);
    try t.expect(locals[0] == .double and locals[1] == .double2 and locals[2] == .int);
    // Two doubles do not fit into three locals, and one does not fit into a stack of one.
    try expectFail(error.BadStackMap, "(DI)D", code, 2, 3, "\x00\x01\xff\x00\x00\x00\x02\x03\x03\x00\x00", 0);
    try expectFail(error.BadStackMap, "(DI)D", code, 1, 3, "\x00\x01\x40\x03", 0);
}

test "a frame counts a long as one entry and two slots" {
    // static long m(long a, int b): L0: iinc 2 -1; iload_2; ifgt L0; lload_0; lreturn
    const code = "\x84\x02\xff\x1c\x9d\xff\xfc\x1e\xad";
    const same = try run("(JI)J", code, 2, 3, "\x00\x01\x00");
    defer same.arena.deinit();
    const full = try run("(JI)J", code, 2, 3, "\x00\x01\xff\x00\x00\x00\x02\x04\x01\x00\x00");
    defer full.arena.deinit();
    for ([_][]const Ty{ same.insts[0].locals, full.insts[0].locals }) |locals| {
        try t.expectEqual(@as(usize, 3), locals.len);
        try t.expect(locals[0] == .long and locals[1] == .long2 and locals[2] == .int);
    }
    // Two longs do not fit into three locals.
    try expectFail(error.BadStackMap, "(JI)J", code, 2, 3, "\x00\x01\xff\x00\x00\x00\x02\x04\x04\x00\x00", 0);
    try expectFail(error.BadReturn, "(JI)I", code, 2, 3, "\x00\x01\x00", 8);
}

test "stack instructions check the depth" {
    try expectFail(error.BadStack, "()V", "\x04\x5f\xb1", 2, 0, null, 1); // iconst_1; swap
    try expectFail(error.StackOverflow, "()V", "\x04\x59\xb1", 1, 0, null, 1); // iconst_1; dup
}

test "wide instructions use a two-byte index and increment" {
    // wide iinc 256 -300; wide iload 256; ireturn, after wide istore 256
    const got = try run("()I", "\x04\xc4\x36\x01\x00\xc4\x84\x01\x00\xfe\xd4\xc4\x15\x01\x00\xac", 1, 257, null);
    defer got.arena.deinit();
    try t.expectEqual(@as(u16, 256), got.insts[1].op.store.slot);
    try t.expectEqual(@as(u16, 256), got.insts[2].op.iinc.local);
    try t.expectEqual(@as(i16, -300), got.insts[2].op.iinc.by);
    try t.expectEqual(@as(u16, 256), got.insts[3].op.load.slot);
    try expectFail(error.BadLocalIndex, "()V", "\xc4\x15\x01\x00\xb1", 1, 256, null, 0);
    // aconst_null; wide astore 256; wide aload 256; pop; return
    const refs = try run("()V", "\x01\xc4\x3a\x01\x00\xc4\x19\x01\x00\x57\xb1", 1, 257, null);
    defer refs.arena.deinit();
    try t.expectEqual(@as(u16, 256), refs.insts[1].op.store.slot);
    try t.expectEqual(@as(u16, 256), refs.insts[2].op.load.slot);
    // wide aload is a real instruction, but not of a local without a
    // reference; wide iadd is none.
    try expectFail(error.BadStack, "()V", "\xc4\x19\x00\x00\xb1", 2, 2, null, 0);
    try expectFail(error.BadWide, "()V", "\xc4\x60\x00\x00\xb1", 2, 2, null, 0);
}

// iload_0; switch at 1 with two padding bytes; 24: iconst_1; ireturn; 26: iconst_2; ireturn
const table_code = "\x1a\xaa\x00\x00" ++ "\x00\x00\x00\x19" ++ "\xff\xff\xff\xff" ++ "\x00\x00\x00\x00" ++
    "\x00\x00\x00\x17" ++ "\x00\x00\x00\x19" ++ "\x04\xac\x05\xac";
const lookup_code = "\x1a\xab\x00\x00" ++ "\x00\x00\x00\x1d" ++ "\x00\x00\x00\x02" ++
    "\xff\xff\xff\xff\x00\x00\x00\x1b" ++ "\x00\x00\x00\x07\x00\x00\x00\x1d" ++ "\x04\xac\x05\xac";
const table_map = "\x00\x02\x18\x01";
const lookup_map = "\x00\x02\x1c\x01";
// iload_0; i2l; lstore_1; L: lload_1; lconst_1; ladd; dup2; lstore_1; iload_0; i2l; lcmp; iflt L; lload_1; l2i; ireturn
const long_code = "\x1a\x85\x40\x1f\x0a\x61\x5c\x40\x1a\x85\x94\x9b\xff\xf8\x1f\x88\xac";
const long_map = "\x00\x01\xfc\x00\x03\x04";
// dconst_1; dstore_1; L: dload_1; dconst_1; ddiv; dup2; dstore_1; dconst_0; dcmpl; iflt L; dload_1; dconst_0; dcmpg; ireturn
const double_code = "\x0f\x48\x27\x0f\x6f\x5c\x48\x0e\x97\x9b\xff\xf9\x27\x0e\x98\xac";
const double_map = "\x00\x01\xfc\x00\x02\x03";

test "switches keep their keys and targets" {
    const table = try run("(I)I", table_code, 1, 1, table_map);
    defer table.arena.deinit();
    const ts = table.insts[1].op.@"switch";
    try t.expectEqual(@as(u16, 26), ts.default);
    try t.expectEqualSlices(i32, &.{ -1, 0 }, ts.keys);
    try t.expectEqualSlices(u16, &.{ 24, 26 }, ts.targets);
    const lookup = try run("(I)I", lookup_code, 1, 1, lookup_map);
    defer lookup.arena.deinit();
    const ls = lookup.insts[1].op.@"switch";
    try t.expectEqual(@as(u16, 30), ls.default);
    try t.expectEqualSlices(i32, &.{ -1, 7 }, ls.keys);
    try t.expectEqualSlices(u16, &.{ 28, 30 }, ls.targets);
}

test "damaged switches are malformed" {
    // Every target needs a frame.
    try expectFail(error.MissingStackMap, "(I)I", table_code, 1, 1, "\x00\x01\x18", 26);
    // Nothing on the stack to switch on.
    try expectFail(error.BadStack, "(I)I", "\x00" ++ table_code[1..], 1, 1, table_map, 1);
    // high below low, and a range that does not fit into the method.
    var code = table_code.*;
    code[15] = 0xfe;
    @memset(code[12..15], 0xff);
    try expectFail(error.BadSwitch, "(I)I", &code, 1, 1, table_map, 1);
    code[12] = 0x7f;
    try expectFail(error.TruncatedInstruction, "(I)I", &code, 1, 1, table_map, 1);
    // A case into the middle of an instruction.
    code = table_code.*;
    code[19] = 2;
    try expectFail(error.BadBranchTarget, "(I)I", &code, 1, 1, table_map, 1);
    // Keys that do not increase, a negative and a huge number of pairs.
    var pairs = lookup_code.*;
    @memset(pairs[20..24], 0xff);
    try expectFail(error.BadSwitch, "(I)I", &pairs, 1, 1, lookup_map, 1);
    pairs = lookup_code.*;
    pairs[8] = 0xff;
    try expectFail(error.BadSwitch, "(I)I", &pairs, 1, 1, lookup_map, 1);
    pairs[8] = 0x7f;
    try expectFail(error.TruncatedInstruction, "(I)I", &pairs, 1, 1, lookup_map, 1);
}

test "anewarray makes an array of objects" {
    // iconst_1 iconst_2 anewarray Object; pop; ireturn
    const got = try run("()I", "\x04\x05\xbd\x00\x04\x57\xac", 2, 0, null);
    defer got.arena.deinit();
    try t.expectEqualStrings("[Ljava/lang/Object;", got.insts[2].op.new_array.class_name);
}

test "newarray makes an array of its element type" {
    // iconst_1 iconst_2 newarray int; pop; ireturn
    const got = try run("()I", "\x04\x05\xbc\x0a\x57\xac", 2, 0, null);
    defer got.arena.deinit();
    try t.expectEqualStrings("[I", got.insts[2].op.new_array.class_name);
    // 4 to 11 are types.
    try expectFail(error.BadArrayType, "()I", "\x04\x05\xbc\x03\x57\xac", 2, 0, null, 2);
    try expectFail(error.BadArrayType, "()I", "\x04\x05\xbc\x0c\x57\xac", 2, 0, null, 2);
    // The length is an int.
    try expectFail(error.BadStack, "()I", "\x04\x01\xbc\x0a\x57\xac", 2, 0, null, 2);
}

test "array instructions take an array of their type" {
    // aload_0 iconst_0 iaload ireturn, and the same with null
    const ints = try run("([I)I", "\x2a\x03\x2e\xac", 2, 1, null);
    defer ints.arena.deinit();
    try t.expectEqual(Elem.int, ints.insts[2].op.array_load.elem);
    const none = try run("()I", "\x01\x03\x2e\xac", 2, 0, null);
    defer none.arena.deinit();
    try t.expectEqual(Elem.int, none.insts[2].op.array_load.elem);
    try t.expectEqualStrings("Cannot load from int array because \"null\" is null", none.insts[2].op.array_load.message);
    // baload is for bytes and booleans.
    const bools = try run("([Z)I", "\x2a\x03\x33\xac", 2, 1, null);
    defer bools.arena.deinit();
    try t.expectEqual(Elem.boolean, bools.insts[2].op.array_load.elem);
    try expectFail(error.BadStack, "([F)I", "\x2a\x03\x2e\xac", 2, 1, null, 2);
    try expectFail(error.BadStack, "([Z)I", "\x2a\x03\x34\xac", 2, 1, null, 2);
    try expectFail(error.BadStack, "([S)I", "\x2a\x03\x34\xac", 2, 1, null, 2);
    // aload_0 iconst_0 fconst_0 iastore return
    try expectFail(error.BadStack, "([I)V", "\x2a\x03\x0b\x4f\xb1", 3, 1, null, 3);
    // iconst_0 arraylength ireturn
    try expectFail(error.BadStack, "()I", "\x03\xbe\xac", 1, 0, null, 1);
    // aload_0 arraylength ireturn, of an array of references
    try expectFail(error.UnsupportedType, "([Ljava/lang/String;)I", "\x2a\xbe\xac", 1, 1, null, 0);
}

test "aaload and aastore take an array of arrays" {
    // aload_0 iconst_0 aaload areturn
    const rows = try run("([[I)[I", "\x2a\x03\x32\xb0", 2, 1, null);
    defer rows.arena.deinit();
    try t.expectEqual(Elem.ref, rows.insts[2].op.array_load.elem);
    try expectFail(error.BadStack, "([[I)[J", "\x2a\x03\x32\xb0", 2, 1, null, 3);
    try expectFail(error.BadStack, "([I)[I", "\x2a\x03\x32\xb0", 2, 1, null, 2);
    try expectFail(error.BadStack, "([[I)I", "\x2a\x03\x2e\xac", 2, 1, null, 2);
    // Its elements are unknown here, but it is not malformed. Null has none.
    try expectFail(error.UnsupportedType, "([Ljava/lang/String;)V", "\x2a\x03\x32\x57\xb1", 2, 1, null, 0);
    const none = try run("()[I", "\x01\x03\x32\xb0", 2, 0, null);
    defer none.arena.deinit();
    try t.expectEqualStrings("Cannot load from object array because \"null\" is null", none.insts[2].op.array_load.message);
    // aload_0 iconst_0 aload_1 aastore return
    const store = "\x2a\x03\x2b\x53\xb1";
    const same = try run("([[I[I)V", store, 3, 2, null);
    defer same.arena.deinit();
    try t.expectEqual(Elem.ref, same.insts[3].op.array_store.elem);
    try t.expect(!same.insts[3].op.array_store.check);
    // The array decides when these run.
    inline for ([_][]const u8{ "([[I[J)V", "([[I[[I)V", "([Ljava/lang/Object;[I)V", "([[Ljava/lang/Object;[[I)V" }) |desc| {
        const checked = try run(desc, store, 3, 2, null);
        defer checked.arena.deinit();
        try t.expect(checked.insts[3].op.array_store.check);
    }
    // aload_0 iconst_0 aaload areturn
    const objects = try run("([Ljava/lang/Object;)Ljava/lang/Object;", "\x2a\x03\x32\xb0", 2, 1, null);
    defer objects.arena.deinit();
    try expectFail(error.UnsupportedType, "([Ljava/lang/Object;Ljava/lang/String;)V", store, 3, 2, null, 2);
    try expectFail(error.BadStack, "([[II)V", "\x2a\x03\x1b\x53\xb1", 3, 2, null, 3);
    try expectFail(error.BadStack, "([I[I)V", store, 3, 2, null, 3);
}

test "anewarray and multianewarray make arrays of arrays" {
    // iconst_1 anewarray int[][]; areturn
    const outer = try run("()[[[I", "\x04\xbd\x00\x0a\xb0", 1, 0, null);
    defer outer.arena.deinit();
    try t.expectEqualStrings("[[[I", outer.insts[1].op.new_array.class_name);
    try expectFail(error.BadStack, "()[[I", "\x04\xbd\x00\x0a\xb0", 1, 0, null, 4);
    // An array has at most 255 dimensions.
    const deepest = try run("()V", "\x04\xbd\x00\x0c\x57\xb1", 1, 0, null);
    defer deepest.arena.deinit();
    try t.expectEqual(@as(usize, 256), deepest.insts[1].op.new_array.class_name.len);
    try expectFail(error.BadArrayType, "()V", "\x04\xbd\x00\x0e\x57\xb1", 1, 0, null, 1);
    try expectFail(error.BadStack, "()V", "\x09\xbd\x00\x0a\x57\xb1", 2, 0, null, 1);
    // iconst_1 iconst_2 multianewarray int[][] 2; areturn
    const both = try run("()[[I", "\x04\x05\xc5\x00\x0a\x02\xb0", 2, 0, null);
    defer both.arena.deinit();
    try t.expectEqual(@as(u8, 2), both.insts[2].op.new_array.sizes);
    // One size leaves the other int on the stack.
    const outermost = try run("()[[I", "\x04\x05\xc5\x00\x0a\x01\xb0", 2, 0, null);
    defer outermost.arena.deinit();
    // No size, more than there are dimensions, and a class that is no array
    try expectFail(error.BadArrayType, "()V", "\x04\x05\xc5\x00\x0a\x00\xb1", 2, 0, null, 2);
    try expectFail(error.BadArrayType, "()V", "\x04\x05\xc5\x00\x0a\x03\xb1", 2, 0, null, 2);
    try expectFail(error.BadArrayType, "()V", "\x04\x05\xc5\x00\x02\x01\xb1", 2, 0, null, 2);
    try expectFail(error.BadStack, "()V", "\x04\xc5\x00\x0a\x02\x57\xb1", 2, 0, null, 1);
}

test "the messages of a method have a limit" {
    // aload_1, aload_0 n times, iconst_0, iaload n times, aaload, iconst_0,
    // iaload, ireturn: q[a[a[...0]]][0], and the message names q[...]
    for ([_]struct { u16, bool }{ .{ 200, true }, .{ 1100, false } }) |case| {
        const n = case[0];
        var code: std.ArrayList(u8) = .empty;
        defer code.deinit(t.allocator);
        try code.append(t.allocator, 0x2b);
        try code.appendNTimes(t.allocator, 0x2a, n);
        try code.append(t.allocator, 0x03);
        try code.appendNTimes(t.allocator, 0x2e, n);
        try code.appendSlice(t.allocator, "\x32\x03\x2e\xac");
        if (case[1]) {
            const got = try run("([I[[I)I", code.items, n + 2, 2, null);
            got.arena.deinit();
        } else try expectFail(error.MethodTooLarge, "([I[[I)I", code.items, n + 2, 2, null, 0);
    }
}

test "names of arrays" {
    for ([_]struct { []const u8, ?Elem }{
        .{ "[I", .int },   .{ "[[Z", .ref }, .{ "[[[[J", .ref },           .{ "I", null },
        .{ "[", null },    .{ "[[", null },  .{ "[[Ljava/lang/T;", .ref }, .{ "[V", null },
        .{ "[[II", null }, .{ "", null },    .{ "T", null },
    }) |case| try t.expectEqual(case[1], Elem.ofArray(case[0]));
}

test "a primitive array is only assignable to its own type" {
    // aload_0 areturn
    const same = try run("([I)[I", "\x2a\xb0", 1, 1, null);
    defer same.arena.deinit();
    try t.expectEqual(Prim.ref, same.insts[1].op.ret_value);
    try expectFail(error.BadStack, "([J)[I", "\x2a\xb0", 1, 1, null, 1);
    // Every array has these two interfaces, but no other class.
    inline for ([_][]const u8{ "([I)Ljava/lang/Cloneable;", "([[J)Ljava/io/Serializable;", "([[J)[Ljava/io/Serializable;" }) |descriptor| {
        const marked = try run(descriptor, "\x2a\xb0", 1, 1, null);
        defer marked.arena.deinit();
    }
    try expectFail(error.BadStack, "([I)[Ljava/io/Serializable;", "\x2a\xb0", 1, 1, null, 1);
    // aconst_null areturn, and an int for a reference and the other way round
    const none = try run("()[I", "\x01\xb0", 1, 0, null);
    defer none.arena.deinit();
    try expectFail(error.BadStack, "()[I", "\x03\xb0", 1, 0, null, 1);
    try expectFail(error.BadStack, "()I", "\x01\xac", 1, 0, null, 1);
    try expectFail(error.BadReturn, "()I", "\x01\xb0", 1, 0, null, 1);
    // aload_0 iload_0 if_acmpeq
    try expectFail(error.BadStack, "(I[I)V", "\x2b\x1a\xa5\x00\x03\xb1", 2, 2, "\x00\x01\x05", 2);
    // goto +3; return, with a frame that types the array as an Object
    const wider = try run("([I)V", "\xa7\x00\x03\xb1", 0, 1, "\x00\x01\xff\x00\x03\x00\x01\x07\x00\x04\x00\x00");
    defer wider.arena.deinit();
    // The same frame when local 0 is an int
    try expectFail(error.InconsistentStackMap, "(I)V", "\xa7\x00\x03\xb1", 0, 1, "\x00\x01\xff\x00\x03\x00\x01\x07\x00\x04\x00\x00", 3);
}

test "float and double remainder take two values of their type" {
    // fload_0 fload_1 frem freturn
    const floats = try run("(FF)F", "\x22\x23\x72\xae", 2, 2, null);
    defer floats.arena.deinit();
    try t.expect(floats.insts[2].op.bin.op == .rem and floats.insts[2].op.bin.ty == .float);
    // dload_0 dload_2 drem dreturn
    const doubles = try run("(DD)D", "\x26\x28\x73\xaf", 4, 4, null);
    defer doubles.arena.deinit();
    try t.expect(doubles.insts[2].op.bin.op == .rem and doubles.insts[2].op.bin.ty == .double);
    // Operands of another type are malformed, also when they fill as many slots.
    try expectFail(error.BadStack, "(FI)F", "\x22\x1b\x72\xae", 2, 2, null, 2);
    try expectFail(error.BadStack, "(JD)D", "\x1e\x28\x73\xaf", 4, 4, null, 2);
}

test "integer division and remainder take two values of their width" {
    // iload_0 iload_1 idiv iload_0 iload_1 irem iadd ireturn
    const ints = try run("(II)I", "\x1a\x1b\x6c\x1a\x1b\x70\x60\xac", 3, 2, null);
    defer ints.arena.deinit();
    try t.expect(ints.insts[2].op.bin.op == .div and ints.insts[2].op.bin.ty == .int);
    try t.expect(ints.insts[5].op.bin.op == .rem and ints.insts[5].op.bin.ty == .int);
    // lload_0 lload_2 ldiv lload_0 lload_2 lrem ladd lreturn
    const longs = try run("(JJ)J", "\x1e\x20\x6d\x1e\x20\x71\x61\xad", 6, 4, null);
    defer longs.arena.deinit();
    try t.expect(longs.insts[2].op.bin.op == .div and longs.insts[2].op.bin.ty == .long);
    try t.expect(longs.insts[5].op.bin.op == .rem and longs.insts[5].op.bin.ty == .long);
    // An int divisor under a long dividend is malformed.
    try expectFail(error.BadStack, "(JI)J", "\x1e\x1c\x6d\xad", 3, 3, null, 2);
}

test "unreachable newarray is not compiled and is not a refusal" {
    // return; newarray int; pop; return, with a frame that puts an int on the stack
    const got = try run("()V", "\xb1\xbc\x0a\x57\xb1", 1, 0, "\x00\x01\x41\x01");
    defer got.arena.deinit();
    try t.expectEqual(@as(usize, 1), got.insts.len);
    try t.expect(got.insts[0].op == .ret);
}

test "dead code needs a frame and an end" {
    // return; newarray int; return, and the same without the last return
    try expectFail(error.MissingStackMap, "()V", "\xb1\xbc\x0a\xb1", 1, 0, null, 1);
    try expectFail(error.FallOffCode, "()V", "\xb1\xbc\x0a", 1, 0, "\x00\x01\x41\x01", 1);
    // return; nop; return, and return; athrow; return
    try expectFail(error.MissingStackMap, "()V", "\xb1\x00\xb1", 0, 0, null, 1);
    try expectFail(error.MissingStackMap, "()V", "\xb1\xbf\xb1", 1, 0, "\x00\x01\x41\x07\x00\x04", 2);
}

test "dead code is checked from its frame" {
    // return; iload_0; pop; return, with local 0 as an int, then as a float
    const code = "\xb1\x1a\x57\xb1";
    const got = try run("()V", code, 1, 1, "\x00\x01\xfc\x00\x01\x01");
    defer got.arena.deinit();
    try t.expectEqual(@as(usize, 1), got.insts.len);
    try expectFail(error.BadStack, "()V", code, 1, 1, "\x00\x01\xfc\x00\x01\x02", 1);
    // return; iconst_0; goto +3; return: the jump leaves an int on the stack
    try expectFail(error.InconsistentStackMap, "()V", "\xb1\x03\xa7\x00\x03\xb1", 1, 0, "\x00\x02\x01\x03", 5);
}

test "dead code that needs a class hierarchy is left alone" {
    // return; goto +3; return: local 0 is an Object, then a com/example/T
    const got = try run("()V", "\xb1\xa7\x00\x03\xb1", 0, 1, "\x00\x02\xfc\x00\x01\x07\x00\x04\xff\x00\x02\x00\x01\x07\x00\x02\x00\x00");
    defer got.arena.deinit();
    try t.expectEqual(@as(usize, 1), got.insts.len);
}

test "the range of a local variable is at instructions" {
    // iinc 0 1; return: instructions at 0 and 3, the end at 4
    const starts = [_]bool{ true, false, false, true, true };
    const Case = struct { ?u16, *const [10]u8 };
    for ([_]Case{
        .{ null, "\x00\x00\x00\x04\x00\x01\x00\x01\x00\x00" },
        .{ null, "\x00\x03\x00\x01\x00\x01\x00\x01\x00\x00" },
        .{ 1, "\x00\x01\x00\x02\x00\x01\x00\x01\x00\x00" },
        .{ 0, "\x00\x00\x00\x02\x00\x01\x00\x01\x00\x00" },
    }) |case| {
        const table = [_]u8{ 0, 1 } ++ case[1].*;
        const code: classfile.Code = .{
            .max_stack = 0,
            .max_locals = 1,
            .code = "\x84\x00\x01\xb1",
            .code_offset = 0,
            .exception_table = &.{},
            .attributes = &.{.{ .name = "LocalVariableTable", .data = &table, .offset = 0 }},
            .stack_map_table = null,
        };
        var spot: Spot = .{};
        if (case[0]) |at| {
            try t.expectError(error.BadVariableRange, checkVariableRanges(code, &starts, &spot));
            try t.expectEqual(@as(?u16, at), spot.bytecode_offset);
        } else try checkVariableRanges(code, &starts, &spot);
    }
}

test "jsr and ret are not in Java 17 bytecode" {
    try expectFail(error.BadOpcode, "()V", "\xa8\x00\x03\xb1", 1, 0, null, 0);
    try expectFail(error.BadOpcode, "()V", "\xa9\x00", 0, 1, null, 0);
    try expectFail(error.BadOpcode, "()V", "\xc4\xa9\x00\x00", 0, 1, null, 0);
    try expectFail(error.BadOpcode, "()V", "\xb1\xc9\x00\x00\x00\x05\xb1", 1, 0, null, 1);
}

/// Verifies the code as that of a class file of Java 6.
fn runOld(comptime desc: []const u8, code: []const u8, max_stack: u16, max_locals: u16) !struct { insts: []Inst, arena: std.heap.ArenaAllocator } {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    errdefer arena.deinit();
    var cf = try buildClass(&arena, desc, code, max_stack, max_locals, null);
    cf.major = 50;
    var spot: Spot = .{};
    return .{ .insts = try verify(arena.allocator(), &no_classes, &cf, &cf.methods[0], &spot), .arena = arena };
}

test "a class file of Java 6 needs no frames" {
    // L0: iinc 0 -1; iload_0; ifgt L0; iload_0; ireturn
    const loop = try runOld("(I)I", "\x84\x00\xff\x1a\x9d\xff\xfc\x1a\xac", 1, 1);
    defer loop.arena.deinit();
    try t.expect(loop.insts[0].leader);
    // iconst_0; istore_1; L2: aconst_null; astore_1; goto L2: the int is lost
    // where the paths meet, which nothing reads.
    const lost = try runOld("()V", "\x03\x3c\x01\x4c\xa7\xff\xfe", 1, 2);
    defer lost.arena.deinit();
    // return; iadd: dead code needs no frame.
    const dead = try runOld("()V", "\xb1\x60", 1, 0);
    defer dead.arena.deinit();
    try t.expectEqual(@as(usize, 1), dead.insts.len);
}

test "paths that do not meet well are malformed in Java 6 too" {
    // iload_0; ifeq L5; iconst_0; L5: return, with one value or none
    try t.expectError(error.BadStack, runOld("(I)V", "\x1a\x99\x00\x04\x03\xb1", 1, 1));
    // iload_0; ifeq L6; iconst_0; istore_1; L6: iload_1; ireturn
    try t.expectError(error.BadStack, runOld("(I)I", "\x1a\x99\x00\x05\x03\x3c\x1b\xac", 1, 2));
    // iload_0; ifeq L9; aconst_null; goto L10; nop; L9: iconst_0; L10: areturn
    try t.expectError(error.BadStack, runOld("(I)Ljava/lang/Object;", "\x1a\x99\x00\x08\x01\xa7\x00\x05\x00\x03\xb0", 1, 1));
}

test "a loop head at offset 0 needs its frame too" {
    // L0: iinc 0 -1; iload_0; ifgt L0; iload_0; ireturn
    const code = "\x84\x00\xff\x1a\x9d\xff\xfc\x1a\xac";
    const got = try run("(I)I", code, 1, 1, "\x00\x01\x00");
    defer got.arena.deinit();
    try t.expect(got.insts[0].leader);
    try expectFail(error.MissingStackMap, "(I)I", code, 1, 1, null, 0);
}

test "values left below the result are discarded" {
    const got = try run("()I", "\x04\x05\xac", 2, 0, null);
    defer got.arena.deinit();
    try t.expectEqual(@as(usize, 3), got.insts.len);
}

test "iload of a reference is malformed" {
    try expectFail(error.BadStack, "(Ljava/lang/String;)V", "\x1a\x3c\xb1", 1, 2, null, 0);
}

test "a frame may widen a reference to Object" {
    // goto +3; return, with a frame that types local 0 as java/lang/Object
    const got = try run("(Ljava/lang/String;)V", "\xa7\x00\x03\xb1", 0, 1, "\x00\x01\xff\x00\x03\x00\x01\x07\x00\x04\x00\x00");
    defer got.arena.deinit();
    try t.expectEqual(@as(usize, 2), got.insts.len);
}

test "type states are bounded" {
    // 4000 branches to their own fall-through, each with a frame, in a method
    // that claims 65535 locals: 6 GiB of types without a limit.
    const n = 4000;
    const gpa = t.allocator;
    const code = try gpa.alloc(u8, 4 * n + 1);
    defer gpa.free(code);
    for (0..n) |i| @memcpy(code[4 * i ..][0..4], "\x03\x99\x00\x03");
    code[4 * n] = 0xb1;
    const smt = try gpa.alloc(u8, 2 + n);
    defer gpa.free(smt);
    std.mem.writeInt(u16, smt[0..2], n, .big);
    @memset(smt[2..], 3);
    smt[2] = 4;
    var arena = std.heap.ArenaAllocator.init(gpa);
    defer arena.deinit();
    var spot: Spot = .{};
    const huge = try buildClass(&arena, "()V", code, 1, 65535, smt);
    try t.expectError(error.MethodTooLarge, verify(arena.allocator(), &no_classes, &huge, &huge.methods[0], &spot));
    try t.expect(spot.bytecode_offset != null);
    const normal = try buildClass(&arena, "()V", code, 1, 10, smt);
    _ = try verify(arena.allocator(), &no_classes, &normal, &normal.methods[0], &spot);
}

test "empty stack on ireturn is malformed" {
    try expectFail(error.BadStack, "()I", "\xac", 1, 0, null, 0);
}

fn expectFail(
    expected: VerifyError,
    comptime desc: []const u8,
    bytecode: []const u8,
    max_stack: u16,
    max_locals: u16,
    smt: ?[]const u8,
    offset: u16,
) !void {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const cf = try buildClass(&arena, desc, bytecode, max_stack, max_locals, smt);
    var spot: Spot = .{};
    try t.expectError(expected, verify(arena.allocator(), &no_classes, &cf, &cf.methods[0], &spot));
    try t.expectEqual(offset, spot.bytecode_offset.?);
}

/// new #4 dup dup ifnull(9) nop invokespecial #18 pop iconst_1 ireturn, with
/// two objects that are not initialized in the frame at 9.
const object_code = "\xbb\x00\x04\x59\x59\xc6\x00\x04\x00\xb7\x00\x12\x57\x04\xac";
const object_map = "\x00\x01\xff\x00\x09\x00\x01\x01\x00\x02\x08\x00\x00\x08\x00\x00";

test "an object is initialized before it is used" {
    const got = try run("(I)I", object_code, 3, 1, object_map);
    defer got.arena.deinit();
    try t.expectEqualStrings("java/lang/Object", got.insts[0].op.new_object.class_name);
    try t.expectEqual(Ty{ .uninit = 0 }, got.insts[5].stack[1]);
    // new #4 dup invokespecial #18 areturn
    const made = try run("()Ljava/lang/Object;", "\xbb\x00\x04\x59\xb7\x00\x12\xb0", 2, 0, null);
    defer made.arena.deinit();
    // The frame at 9 names the dup at 3.
    try expectFail(error.BadStackMap, "(I)I", object_code, 3, 1, "\x00\x01\xff\x00\x09\x00\x01\x01\x00\x02\x08\x00\x03\x08\x00\x00", 9);
    // new #4 areturn
    try expectFail(error.BadStack, "()Ljava/lang/Object;", "\xbb\x00\x04\xb0", 1, 0, null, 3);
    // aload_0 invokespecial #18 return
    try expectFail(error.BadStack, "(Ljava/lang/Object;)V", "\x2a\xb7\x00\x12\xb1", 1, 1, null, 1);
    // new #10 pop return, of an array class, and new #2 of one not in the JAR
    try expectFail(error.BadConstant, "()V", "\xbb\x00\x0a\x57\xb1", 1, 0, null, 0);
    try expectFail(error.UnsupportedType, "()V", "\xbb\x00\x02\x57\xb1", 1, 0, null, 0);
}

test "a constructor calls another one" {
    const cases = [_]struct { ?VerifyError, []const u8, ?[]const u8 }{
        .{ null, "\x2a\xb7\x00\x12\xb1", null }, // aload_0 invokespecial #18 return
        .{ error.BadReturn, "\xb1", null },
        .{ error.BadReturn, "\x03\x3b\xb1", null }, // iconst_0 istore_0 return: `this` is gone
        .{ error.BadStack, "\x2a\x59\xb7\x00\x12\xb7\x00\x12\xb1", null }, // twice
        // iconst_0 ifeq(8) aload_0 invokespecial #18 return: called on one path only.
        .{ error.InconsistentStackMap, "\x03\x99\x00\x07\x2a\xb7\x00\x12\xb1", "\x00\x01\xff\x00\x08\x00\x01\x00\x00\x00" },
    };
    for (cases) |case| {
        const expected, const bytes, const map = case;
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        const cf = try buildClass(&arena, "()V", bytes, 2, 1, map);
        var method = cf.methods[0];
        method.name = "<init>";
        method.access_flags = 0;
        var spot: Spot = .{};
        const result = verify(arena.allocator(), &no_classes, &cf, &method, &spot);
        if (expected) |err| try t.expectError(err, result) else _ = try result;
    }
}

const verifyMethod = verify;

const Concat = struct {
    descriptor: []const u8 = "(ILjava/lang/String;)Ljava/lang/String;",
    kind: u8 = 6,
    class_name: []const u8 = "java/lang/invoke/StringConcatFactory",
    name: []const u8 = "makeConcatWithConstants",
    bootstrap: []const u8 = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;",
    recipe: []const u8 = "a\x01\x02\x01b",
    /// Constant 20 is a string, and 21 an int.
    arguments: []const u8 = "\x00\x13\x00\x14",
    code: []const u8 = "\x04\x01\xba\x00\x12\x00\x00\x57\xb1",

    fn verify(c: Concat, arena: *std.heap.ArenaAllocator, spot: *Spot) !Text {
        const a = arena.allocator();
        const cp = [_][]const u8{
            CT.utf8("com/example/T"),
            CT.class(1),
            CT.utf8("java/lang/Object"),
            CT.class(3),
            CT.utf8("m"),
            CT.utf8("()V"),
            CT.utf8("Code"),
            CT.utf8("BootstrapMethods"),
            try utf8(a, c.class_name),
            CT.class(9),
            try utf8(a, c.name),
            try utf8(a, c.bootstrap),
            CT.nameAndType(11, 12),
            CT.methodref(10, 13),
            try std.mem.concat(a, u8, &.{ "\x0f", &.{c.kind}, "\x00\x0e" }), // 15: MethodHandle of 14
            try utf8(a, c.descriptor),
            CT.nameAndType(11, 16),
            CT.ref2(18, 0, 17), // InvokeDynamic
            CT.ref1(8, 21), // String
            CT.ref1(8, 22),
            try utf8(a, c.recipe),
            CT.utf8("constant"),
            CT.integer(5),
        };
        const body = try CT.code(a, 2, 0, c.code, &.{}, &.{});
        const bytes = try CT.build(a, .{
            .constants = &cp,
            .this_class = 2,
            .super_class = 4,
            .methods = &.{.{ .access = classfile.acc.static, .name = 5, .descriptor = 6, .attributes = &.{.{ .name = 7, .data = body }} }},
            .attributes = &.{.{ .name = 8, .data = try std.mem.concat(a, u8, &.{ "\x00\x01\x00\x0f\x00", &.{@intCast(c.arguments.len / 2)}, c.arguments }) }},
        });
        var diag: classfile.Diagnostic = .{};
        const cf = try classfile.parse(a, bytes, &diag);
        const insts = try verifyMethod(a, &no_classes, &cf, &cf.methods[0], spot);
        return insts[2].op.text;
    }

    fn utf8(a: Allocator, text: []const u8) ![]const u8 {
        return std.mem.concat(a, u8, &.{ &.{ 1, 0, @intCast(text.len) }, text });
    }

    fn expect(c: Concat, want: VerifyError) !void {
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        var spot: Spot = .{};
        try t.expectError(want, c.verify(&arena, &spot));
        try t.expectEqual(@as(?u16, 2), spot.bytecode_offset);
    }
};

test "invokedynamic puts text together" {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var spot: Spot = .{};
    const text = try (Concat{}).verify(&arena, &spot);
    try t.expectEqualSlices(Text.Kind, &.{ .int, .string }, text.args);
    try t.expectEqual(5, text.parts.len);
    try t.expectEqualStrings("a", text.parts[0].constant.text);
    try t.expectEqual(0, text.parts[1].arg);
    try t.expectEqualStrings("constant", text.parts[2].constant.text);
    try t.expectEqual(1, text.parts[3].arg);
    try t.expectEqualStrings("b", text.parts[4].constant.text);
}

test "text of invokedynamic can be of a type above String" {
    for ([_][]const u8{ "java/lang/Object", "java/lang/CharSequence", "java/lang/Comparable", "java/io/Serializable" }) |name| {
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        var spot: Spot = .{};
        const descriptor = try std.mem.concat(arena.allocator(), u8, &.{ "(ILjava/lang/String;)L", name, ";" });
        try t.expectEqual(5, (try (Concat{ .descriptor = descriptor }).verify(&arena, &spot)).parts.len);
    }
}

test "invokedynamic of another kind is refused" {
    for ([_]Concat{
        .{ .descriptor = "(ILjava/lang/Object;)Ljava/lang/String;" },
        .{ .descriptor = "(I[C)Ljava/lang/String;" },
        .{ .descriptor = "(ILjava/lang/String;)Ljava/lang/Integer;" },
        .{ .descriptor = "(ILjava/lang/String;)I" },
        .{ .kind = 5 }, // REF_invokeVirtual
        .{ .class_name = "com/example/StringConcatFactory" },
        .{ .name = "makeConcat" },
        .{ .bootstrap = "()Ljava/lang/invoke/CallSite;" },
        .{ .recipe = "\x01\x02" },
        .{ .recipe = "\x01\x02\x01\x01" },
        .{ .recipe = "\x01\x01" },
        .{ .recipe = "\x01\x02\x02\x01" },
        .{ .arguments = "" },
        .{ .arguments = "\x00\x17\x00\x14" },
        .{ .arguments = "\x00\x13\x00\x17" },
    }) |c| {
        errdefer std.debug.print("{any}\n", .{c});
        try c.expect(error.UnsupportedOpcode);
    }
}

test "a damaged invokedynamic is malformed" {
    try (Concat{ .code = "\x04\x01\xba\x00\x12\x00\x01\x57\xb1" }).expect(error.BadConstant);
    try (Concat{ .code = "\x04\x01\xba\x00\x12\x01\x00\x57\xb1" }).expect(error.BadConstant);
    try (Concat{ .code = "\x04\x01\xba\x00\x0e\x00\x00\x57\xb1" }).expect(error.BadConstant);
    try (Concat{ .code = "\x04\x01\xba\x00\x00\x00\x00\x57\xb1" }).expect(error.BadConstant);
    try (Concat{ .code = "\x04\x01\xba\x00\x7f\x00\x00\x57\xb1" }).expect(error.BadConstant);
    // The int is below the string.
    try (Concat{ .code = "\x01\x04\xba\x00\x12\x00\x00\x57\xb1" }).expect(error.BadStack);
}

test "fuzz verify" {
    try std.testing.fuzz({}, fuzzVerify, .{});
}

fn fuzzVerify(_: void, smith: *std.testing.Smith) !void {
    // A loop, a branch and a merge with a value on the stack, then damage.
    const loop_code = "\x84\x00\xff\x1a\x9d\xff\xfc\x1a\x04\x7e\x9a\x00\x07\x04\xa7\x00\x04\x03\xac";
    const loop_map = "\x00\x03\x00\x10\x40\x01";
    // Or a switch.
    const seeds = [_][2][]const u8{ .{ loop_code, loop_map }, .{ table_code, table_map }, .{ lookup_code, lookup_map }, .{ long_code, long_map }, .{ double_code, double_map }, .{ object_code, object_map } };
    const seed = seeds[smith.valueRangeAtMost(u8, 0, seeds.len - 1)];
    var code_buf: [64]u8 = undefined;
    var smt_buf: [16]u8 = undefined;
    const code = code_buf[0..seed[0].len];
    const smt = smt_buf[0..seed[1].len];
    @memcpy(code, seed[0]);
    @memcpy(smt, seed[1]);
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const damaged_code = CT.mutate(smith, code);
    if (damaged_code.len == 0) return;
    const max_stack = smith.valueRangeAtMost(u16, 0, 4);
    const max_locals = smith.valueRangeAtMost(u16, 1, 4);
    const cf = try buildClass(&arena, "(I)I", damaged_code, max_stack, max_locals, CT.mutate(smith, smt));
    var spot: Spot = .{};
    if (verify(arena.allocator(), &no_classes, &cf, &cf.methods[0], &spot)) |insts| {
        try t.expect(insts.len != 0 and insts[0].leader);
    } else |err| {
        if (err == error.OutOfMemory) return err;
        try t.expect(spot.bytecode_offset.? <= damaged_code.len);
    }
}

test "the fuzz seed itself verifies" {
    const got = try run("(I)I", "\x84\x00\xff\x1a\x9d\xff\xfc\x1a\x04\x7e\x9a\x00\x07\x04\xa7\x00\x04\x03\xac", 2, 1, "\x00\x03\x00\x10\x40\x01");
    defer got.arena.deinit();
    try t.expectEqual(@as(usize, 11), got.insts.len);
    const long = try run("(I)I", long_code, 4, 3, long_map);
    defer long.arena.deinit();
    try t.expectEqual(@as(usize, 15), long.insts.len);
    const double = try run("(I)I", double_code, 4, 3, double_map);
    defer double.arena.deinit();
    try t.expectEqual(@as(usize, 14), double.insts.len);
}
