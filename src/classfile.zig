//! Bounded class-file reader (JVMS 17, chapter 4), shared by `inspect` and
//! `build` (plan.md section 2, tasks 2 and 7).
//!
//! `parse` checks the format: every read is bounded, every constant-pool
//! reference is checked for range and kind, names and descriptors are
//! validated, and attribute lengths must match their contents. It does not
//! decode instructions; the verifier does that from `Code.code`. The caller
//! enforces the versions that `build` accepts. The parser checks
//! that it can read the format and that the declared version allows the
//! constants used, so `inspect` can report other readable versions.
//!
//! Slices in the result point into the input bytes; arrays are allocated
//! from the arena passed to `parse`.

const std = @import("std");
const Allocator = std.mem.Allocator;

pub const acc = struct {
    pub const public: u16 = 0x0001;
    pub const private: u16 = 0x0002;
    pub const protected: u16 = 0x0004;
    pub const static: u16 = 0x0008;
    pub const final: u16 = 0x0010;
    pub const super: u16 = 0x0020;
    pub const synchronized: u16 = 0x0020;
    pub const volatile_: u16 = 0x0040;
    pub const bridge: u16 = 0x0040;
    pub const transient: u16 = 0x0080;
    pub const varargs: u16 = 0x0080;
    pub const native: u16 = 0x0100;
    pub const interface: u16 = 0x0200;
    pub const abstract: u16 = 0x0400;
    pub const strict: u16 = 0x0800;
    pub const synthetic: u16 = 0x1000;
    pub const annotation: u16 = 0x2000;
    pub const @"enum": u16 = 0x4000;
    pub const module: u16 = 0x8000;
};

/// Oldest major version whose format this reader handles (JDK 1.0.2).
pub const min_major: u16 = 45;

pub const FormatError = error{
    TruncatedClassFile,
    BadClassMagic,
    UnsupportedClassVersion,
    TrailingClassBytes,
    UnknownConstantTag,
    ConstantTagNotAllowed,
    BadConstantIndex,
    WrongConstantKind,
    BadModifiedUtf8,
    BadClassName,
    BadMemberName,
    DuplicateMember,
    BadFieldDescriptor,
    BadMethodDescriptor,
    BadMethodHandle,
    BadBootstrapMethod,
    BadAccessFlags,
    BadAttributeLength,
    BadAttribute,
    DuplicateAttribute,
    MissingCodeAttribute,
    UnexpectedCodeAttribute,
    BadCodeAttribute,
    TooManyArgumentSlots,
};

pub const Error = FormatError || Allocator.Error;

/// Where a parse error was found. Offsets are byte offsets into the class file.
pub const Diagnostic = struct {
    /// Start of the structure (constant, member, attribute) being read.
    offset: ?usize = null,
    /// Field or method being read, once its name and descriptor are known.
    member_name: ?[]const u8 = null,
    member_descriptor: ?[]const u8 = null,
};

pub const MemberRef = struct { class: u16, name_and_type: u16 };
pub const NameAndType = struct { name: u16, descriptor: u16 };
pub const MethodHandle = struct { kind: u8, reference: u16 };
pub const DynamicRef = struct { bootstrap: u16, name_and_type: u16 };

pub const Constant = union(enum) {
    /// Index 0 and the slot after a long or double.
    unused,
    utf8: []const u8,
    integer: i32,
    float: u32,
    long: i64,
    double: u64,
    class: u16,
    string: u16,
    fieldref: MemberRef,
    methodref: MemberRef,
    interface_methodref: MemberRef,
    name_and_type: NameAndType,
    method_handle: MethodHandle,
    method_type: u16,
    dynamic: DynamicRef,
    invoke_dynamic: DynamicRef,
    module: u16,
    package: u16,
};

pub const Attribute = struct {
    name: []const u8,
    data: []const u8,
    /// Offset of the attribute's name index in the class file.
    offset: usize,
};

pub const ExceptionHandler = struct { start_pc: u16, end_pc: u16, handler_pc: u16, catch_type: u16 };

/// Where the code has what the addresses of `jsr` were for.
pub const Subroutines = struct {
    /// Each `aconst_null` that stands for an address.
    addresses: []const u16,
    returns: []const Return,
};

/// The `goto` at `at` was a `ret` for the address in this local, from the
/// subroutine whose copy starts at `start`.
pub const Return = struct { at: u16, local: u16, address: u16, start: u16 };

pub const Code = struct {
    max_stack: u16,
    max_locals: u16,
    code: []const u8,
    /// Offset of the first bytecode byte in the class file.
    code_offset: usize,
    exception_table: []const ExceptionHandler,
    attributes: []const Attribute,
    /// Raw `StackMapTable` contents, decoded by the verifier.
    stack_map_table: ?[]const u8,
    /// Set if subroutines.zig wrote the code.
    subroutines: ?Subroutines = null,

    /// The line of the instruction at `pc`, found as HotSpot does: entries may
    /// be in any order and in several attributes (JVMS 4.7.12). Its packed table
    /// cannot start with line 0 at 0, so it skips that.
    pub fn line(c: *const Code, pc: u16) ?u16 {
        var best: ?u16 = null;
        var best_pc: u16 = 0;
        var first = true;
        for (c.attributes) |a| {
            if (!std.mem.eql(u8, a.name, "LineNumberTable")) continue;
            var at: usize = 2;
            while (at < a.data.len) : (at += 4) {
                const start = std.mem.readInt(u16, a.data[at..][0..2], .big);
                const number = std.mem.readInt(u16, a.data[at + 2 ..][0..2], .big);
                if (first and start == 0 and number == 0) continue;
                first = false;
                if (start == pc) return number;
                if (start < pc and start >= best_pc) {
                    best = number;
                    best_pc = start;
                }
            }
        }
        return best;
    }
};

pub const Field = struct {
    access_flags: u16,
    name: []const u8,
    descriptor: []const u8,
    attributes: []const Attribute,
};

pub const Method = struct {
    access_flags: u16,
    name: []const u8,
    descriptor: []const u8,
    /// Argument slots, including `this` for instance methods.
    arg_slots: u16,
    attributes: []const Attribute,
    code: ?Code,
};

pub const BootstrapMethod = struct { method_ref: u16, arguments: []const u16 };

/// The class that dynamic.zig wrote for a `CONSTANT_InvokeDynamic` entry. Java
/// refuses the entry unless the first type of each pair is a subtype of the
/// second one. They are descriptors. It also loads the classes that the
/// descriptors of methods in `types` name. With `at`, the class is only for the
/// instruction there in the file. Also for constants that Java finds out late.
pub const WrittenCall = struct { constant: u16, at: ?usize = null, class_name: []const u8, fits: []const [2][]const u8 = &.{}, types: []const []const u8 = &.{} };

pub const ClassFile = struct {
    minor: u16,
    major: u16,
    constants: []const Constant,
    access_flags: u16,
    this_class: u16,
    /// 0 for `java/lang/Object` and `module-info`.
    super_class: u16,
    interfaces: []const u16,
    fields: []const Field,
    methods: []const Method,
    attributes: []const Attribute,
    bootstrap_methods: []const BootstrapMethod,
    calls: []const WrittenCall = &.{},
    /// For a class that dynamic.zig wrote: the one with the instruction, whose
    /// private members it can use.
    host: ?[]const u8 = null,
    /// For a class that reflection.zig wrote: it can use all that it names.
    is_trusted: bool = false,
    /// Java has this class too, so it says what is null there.
    is_proxy: bool = false,

    /// Internal name of a validated `CONSTANT_Class` entry.
    pub fn className(cf: *const ClassFile, index: u16) []const u8 {
        return cf.constants[cf.constants[index].class].utf8;
    }

    pub fn utf8(cf: *const ClassFile, index: u16) []const u8 {
        return cf.constants[index].utf8;
    }

    pub fn thisName(cf: *const ClassFile) []const u8 {
        return cf.className(cf.this_class);
    }

    pub fn superName(cf: *const ClassFile) ?[]const u8 {
        return if (cf.super_class == 0) null else cf.className(cf.super_class);
    }

    /// The contents of an attribute of the class. One that is later than the
    /// version of the class file means nothing.
    pub fn attribute(cf: *const ClassFile, known: Parser.Known) ?[]const u8 {
        if (!known.applies(.class, cf.major)) return null;
        for (cf.attributes) |a| if (std.mem.eql(u8, a.name, @tagName(known))) return a.data;
        return null;
    }

    pub fn findMethod(cf: *const ClassFile, name: []const u8, descriptor: []const u8) ?*const Method {
        for (cf.methods) |*m| {
            if (std.mem.eql(u8, m.name, name) and std.mem.eql(u8, m.descriptor, descriptor)) return m;
        }
        return null;
    }
};

// ---------------------------------------------------------------------------
// Entry point selection

pub const main_name = "main";
pub const main_descriptor = "([Ljava/lang/String;)V";

pub const MainError = error{ MainMethodNotFound, MainMethodNotPublicStatic };

/// Finds `public static void main(String[])` (plan.md section 2).
pub fn findMain(cf: *const ClassFile) MainError!*const Method {
    const m = cf.findMethod(main_name, main_descriptor) orelse return error.MainMethodNotFound;
    const need = acc.public | acc.static;
    if (m.access_flags & need != need) return error.MainMethodNotPublicStatic;
    return m;
}

/// Whether the launcher looks for `main` in the superclass of `cf`. It finds
/// the method with `Class.getMethod`, which sees only public methods.
pub fn inheritsMain(cf: *const ClassFile) bool {
    const m = cf.findMethod(main_name, main_descriptor) orelse return true;
    return m.access_flags & acc.public == 0;
}

/// Maps a class name as written in `Main-Class` or `--main-class` to its JAR
/// entry (`com/example/Main.class`). The packages are separated by `.` or, as
/// the Java launcher allows, by `/`.
pub fn entryForBinaryName(gpa: Allocator, binary_name: []const u8) error{ BadMainClassName, OutOfMemory }![]u8 {
    if (binary_name.len == 0) return error.BadMainClassName;
    var it = std.mem.splitAny(u8, binary_name, "./");
    while (it.next()) |seg| {
        if (!isUnqualifiedName(seg)) return error.BadMainClassName;
    }
    const path = try std.mem.concat(gpa, u8, &.{ binary_name, ".class" });
    std.mem.replaceScalar(u8, path[0..binary_name.len], '.', '/');
    return path;
}

// ---------------------------------------------------------------------------
// Names and descriptors (JVMS 4.2, 4.3)

/// Unqualified name: non-empty, none of `. ; [ /`.
pub fn isUnqualifiedName(s: []const u8) bool {
    if (s.len == 0) return false;
    for (s) |c| switch (c) {
        '.', ';', '[', '/' => return false,
        else => {},
    };
    return true;
}

/// Method name: an unqualified name without `<` or `>`, or `<init>`/`<clinit>`.
pub fn isMethodName(s: []const u8) bool {
    if (std.mem.eql(u8, s, "<init>") or std.mem.eql(u8, s, "<clinit>")) return true;
    if (!isUnqualifiedName(s)) return false;
    return std.mem.indexOfAny(u8, s, "<>") == null;
}

/// Binary name in internal form: `/`-separated unqualified names.
pub fn isInternalName(s: []const u8) bool {
    if (s.len == 0) return false;
    var it = std.mem.splitScalar(u8, s, '/');
    while (it.next()) |seg| if (!isUnqualifiedName(seg)) return false;
    return true;
}

/// Name in a `CONSTANT_Class`: an internal name or an array descriptor.
pub fn isClassRefName(s: []const u8) bool {
    if (s.len > 0 and s[0] == '[') return isFieldDescriptor(s);
    return isInternalName(s);
}

/// Index just past one field type starting at `start`, or null.
pub fn fieldTypeEnd(s: []const u8, start: usize) ?usize {
    var i = start;
    while (i < s.len and s[i] == '[') i += 1;
    if (i - start > 255) return null;
    if (i >= s.len) return null;
    switch (s[i]) {
        'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z' => return i + 1,
        'L' => {
            const semi = std.mem.indexOfScalarPos(u8, s, i + 1, ';') orelse return null;
            if (!isInternalName(s[i + 1 .. semi])) return null;
            return semi + 1;
        },
        else => return null,
    }
}

pub fn isFieldDescriptor(s: []const u8) bool {
    return (fieldTypeEnd(s, 0) orelse return false) == s.len;
}

/// Argument slots of a method descriptor (`long` and `double` take two), or
/// null if `s` is not a valid method descriptor. Does not count `this`.
pub fn methodDescriptorSlots(s: []const u8) ?usize {
    if (s.len == 0 or s[0] != '(') return null;
    var i: usize = 1;
    var slots: usize = 0;
    while (true) {
        if (i >= s.len) return null;
        if (s[i] == ')') break;
        const end = fieldTypeEnd(s, i) orelse return null;
        slots += if (end == i + 1 and (s[i] == 'J' or s[i] == 'D')) 2 else 1;
        i = end;
    }
    i += 1;
    if (i + 1 == s.len and s[i] == 'V') return slots;
    if ((fieldTypeEnd(s, i) orelse return null) != s.len) return null;
    return slots;
}

fn returnsVoid(descriptor: []const u8) bool {
    return std.mem.endsWith(u8, descriptor, ")V");
}

/// Modified UTF-8 (JVMS 4.4.7): no zero bytes, no bytes 0xF0..0xFF, and
/// well-formed one-, two- and three-byte sequences.
pub fn isModifiedUtf8(s: []const u8) bool {
    var i: usize = 0;
    while (i < s.len) {
        const b = s[i];
        if (b == 0 or b >= 0xf0) return false;
        if (b < 0x80) {
            i += 1;
        } else if (b & 0xe0 == 0xc0) {
            if (i + 1 >= s.len or s[i + 1] & 0xc0 != 0x80) return false;
            // Two-byte form is only U+0000 (C0 80) and U+0080..U+07FF (JVMS 4.4.7).
            const cp: u16 = (@as(u16, b & 0x1f) << 6) | (s[i + 1] & 0x3f);
            if (cp != 0 and cp < 0x80) return false;
            i += 2;
        } else if (b & 0xf0 == 0xe0) {
            if (i + 2 >= s.len or s[i + 1] & 0xc0 != 0x80 or s[i + 2] & 0xc0 != 0x80) return false;
            // Three-byte form is only U+0800..U+FFFF, including surrogate pairs.
            const cp: u16 = (@as(u16, b & 0x0f) << 12) | (@as(u16, s[i + 1] & 0x3f) << 6) | (s[i + 2] & 0x3f);
            if (cp < 0x800) return false;
            i += 3;
        } else return false;
    }
    return true;
}

/// The UTF-16 code unit at `i.*` in modified UTF-8, which has a surrogate pair
/// as two of three bytes. Moves `i.*` past it.
pub fn nextUnit(s: []const u8, i: *usize) u16 {
    const b = s[i.*];
    const len: usize = if (b < 0x80) 1 else if (b < 0xe0) 2 else 3;
    var unit: u16 = switch (len) {
        1 => b,
        2 => b & 0x1f,
        else => b & 0x0f,
    };
    for (s[i.* + 1 ..][0 .. len - 1]) |more| unit = unit << 6 | (more & 0x3f);
    i.* += len;
    return unit;
}

// ---------------------------------------------------------------------------
// Parser

const Reader = struct {
    bytes: []const u8,
    pos: usize,
    end: usize,

    fn need(r: *const Reader, n: usize) FormatError!void {
        if (r.end - r.pos < n) return error.TruncatedClassFile;
    }

    fn int(r: *Reader, comptime Int: type) FormatError!Int {
        const n = @sizeOf(Int);
        try r.need(n);
        const v = std.mem.readInt(Int, r.bytes[r.pos..][0..n], .big);
        r.pos += n;
        return v;
    }

    fn take(r: *Reader, n: usize) FormatError![]const u8 {
        try r.need(n);
        const s = r.bytes[r.pos .. r.pos + n];
        r.pos += n;
        return s;
    }

    /// Fails early when `count` items of at least `min_size` bytes cannot
    /// fit, so a forged count cannot force a large allocation.
    fn needItems(r: *const Reader, count: usize, min_size: usize) FormatError!void {
        try r.need(count * min_size);
    }

    fn sub(r: *const Reader, start: usize, len: usize) Reader {
        return .{ .bytes = r.bytes, .pos = start, .end = start + len };
    }
};

const Parser = struct {
    arena: Allocator,
    diag: *Diagnostic,
    major: u16 = 0,
    access_flags: u16 = 0,
    constants: []Constant = undefined,
    constant_offsets: []usize = undefined,

    fn mark(p: *Parser, offset: usize) void {
        p.diag.offset = offset;
    }

    fn entry(p: *Parser, index: u16) FormatError!Constant {
        if (index == 0 or index >= p.constants.len) return error.BadConstantIndex;
        const c = p.constants[index];
        if (c == .unused) return error.BadConstantIndex;
        return c;
    }

    fn utf8At(p: *Parser, index: u16) FormatError![]const u8 {
        return switch (try p.entry(index)) {
            .utf8 => |s| s,
            else => error.WrongConstantKind,
        };
    }

    fn classAt(p: *Parser, index: u16) FormatError![]const u8 {
        return switch (try p.entry(index)) {
            .class => |name| try p.utf8At(name),
            else => error.WrongConstantKind,
        };
    }

    fn nameAndTypeAt(p: *Parser, index: u16) FormatError!struct { name: []const u8, descriptor: []const u8 } {
        return switch (try p.entry(index)) {
            .name_and_type => |nt| .{ .name = try p.utf8At(nt.name), .descriptor = try p.utf8At(nt.descriptor) },
            else => error.WrongConstantKind,
        };
    }

    fn constantPool(p: *Parser, r: *Reader) Error!void {
        p.mark(r.pos);
        const count = try r.int(u16);
        if (count == 0) return error.BadConstantIndex;
        // Every entry takes at least three bytes (a tag and a u16).
        try r.needItems(count - 1, 3);
        p.constants = try p.arena.alloc(Constant, count);
        p.constant_offsets = try p.arena.alloc(usize, count);
        p.constants[0] = .unused;
        p.constant_offsets[0] = r.pos;

        var i: usize = 1;
        while (i < count) : (i += 1) {
            p.mark(r.pos);
            p.constant_offsets[i] = r.pos;
            const tag = try r.int(u8);
            const tag_min: u16 = switch (tag) {
                15, 16, 18 => 51,
                19, 20 => 53,
                17 => 55,
                else => 0,
            };
            if (p.major < tag_min) return error.ConstantTagNotAllowed;
            p.constants[i] = switch (tag) {
                1 => blk: {
                    const s = try r.take(try r.int(u16));
                    if (!isModifiedUtf8(s)) return error.BadModifiedUtf8;
                    break :blk .{ .utf8 = s };
                },
                3 => .{ .integer = @bitCast(try r.int(u32)) },
                4 => .{ .float = try r.int(u32) },
                5, 6 => {
                    const v = try r.int(u64);
                    // A long or double takes two slots; both must exist.
                    if (i + 1 >= count) return error.BadConstantIndex;
                    p.constants[i] = if (tag == 5) .{ .long = @bitCast(v) } else .{ .double = v };
                    i += 1;
                    p.constants[i] = .unused;
                    p.constant_offsets[i] = p.constant_offsets[i - 1];
                    continue;
                },
                7 => .{ .class = try r.int(u16) },
                8 => .{ .string = try r.int(u16) },
                9 => .{ .fieldref = .{ .class = try r.int(u16), .name_and_type = try r.int(u16) } },
                10 => .{ .methodref = .{ .class = try r.int(u16), .name_and_type = try r.int(u16) } },
                11 => .{ .interface_methodref = .{ .class = try r.int(u16), .name_and_type = try r.int(u16) } },
                12 => .{ .name_and_type = .{ .name = try r.int(u16), .descriptor = try r.int(u16) } },
                15 => .{ .method_handle = .{ .kind = try r.int(u8), .reference = try r.int(u16) } },
                16 => .{ .method_type = try r.int(u16) },
                17 => .{ .dynamic = .{ .bootstrap = try r.int(u16), .name_and_type = try r.int(u16) } },
                18 => .{ .invoke_dynamic = .{ .bootstrap = try r.int(u16), .name_and_type = try r.int(u16) } },
                19 => .{ .module = try r.int(u16) },
                20 => .{ .package = try r.int(u16) },
                else => return error.UnknownConstantTag,
            };
        }
    }

    /// Checks every cross-reference once the whole pool is read.
    fn checkConstants(p: *Parser, bootstrap_count: usize) FormatError!void {
        for (p.constants, 0..) |c, i| {
            if (c != .unused) p.mark(p.constant_offsets[i]);
            switch (c) {
                .unused, .utf8, .integer, .float, .long, .double => {},
                .class => |name| if (!isClassRefName(try p.utf8At(name))) return error.BadClassName,
                .string, .method_type => |s| {
                    const v = try p.utf8At(s);
                    if (c == .method_type and methodDescriptorSlots(v) == null) return error.BadMethodDescriptor;
                },
                .fieldref => |ref| {
                    _ = try p.classAt(ref.class);
                    const nt = try p.nameAndTypeAt(ref.name_and_type);
                    if (!isUnqualifiedName(nt.name)) return error.BadMemberName;
                    if (!isFieldDescriptor(nt.descriptor)) return error.BadFieldDescriptor;
                },
                .methodref, .interface_methodref => |ref| {
                    _ = try p.classAt(ref.class);
                    const nt = try p.nameAndTypeAt(ref.name_and_type);
                    if (!isMethodName(nt.name) or std.mem.eql(u8, nt.name, "<clinit>")) return error.BadMemberName;
                    if (methodDescriptorSlots(nt.descriptor) == null) return error.BadMethodDescriptor;
                    if (std.mem.eql(u8, nt.name, "<init>") and (c == .interface_methodref or !returnsVoid(nt.descriptor)))
                        return error.BadMemberName;
                },
                .name_and_type => |nt| {
                    const name = try p.utf8At(nt.name);
                    const descriptor = try p.utf8At(nt.descriptor);
                    if (!isUnqualifiedName(name)) return error.BadMemberName;
                    if (descriptor.len > 0 and descriptor[0] == '(') {
                        if (methodDescriptorSlots(descriptor) == null) return error.BadMethodDescriptor;
                    } else if (!isFieldDescriptor(descriptor)) return error.BadFieldDescriptor;
                },
                .method_handle => |mh| try p.checkMethodHandle(mh),
                .dynamic, .invoke_dynamic => |d| {
                    if (d.bootstrap >= bootstrap_count) return error.BadBootstrapMethod;
                    const nt = try p.nameAndTypeAt(d.name_and_type);
                    if (!isUnqualifiedName(nt.name)) return error.BadMemberName;
                    if (c == .dynamic and !isFieldDescriptor(nt.descriptor)) return error.BadFieldDescriptor;
                    if (c == .invoke_dynamic and methodDescriptorSlots(nt.descriptor) == null) return error.BadMethodDescriptor;
                },
                .module, .package => |name| {
                    if (p.access_flags & acc.module == 0) return error.ConstantTagNotAllowed;
                    _ = try p.utf8At(name);
                },
            }
        }
    }

    fn checkMethodHandle(p: *Parser, mh: MethodHandle) FormatError!void {
        const target = try p.entry(mh.reference);
        const ref: MemberRef = switch (mh.kind) {
            1...4 => switch (target) {
                .fieldref => |f| f,
                else => return error.BadMethodHandle,
            },
            5, 8 => switch (target) {
                .methodref => |m| m,
                else => return error.BadMethodHandle,
            },
            6, 7 => switch (target) {
                .methodref => |m| m,
                .interface_methodref => |m| if (p.major >= 52) m else return error.BadMethodHandle,
                else => return error.BadMethodHandle,
            },
            9 => switch (target) {
                .interface_methodref => |m| m,
                else => return error.BadMethodHandle,
            },
            else => return error.BadMethodHandle,
        };
        const nt = try p.nameAndTypeAt(ref.name_and_type);
        const is_init = std.mem.eql(u8, nt.name, "<init>");
        const is_clinit = std.mem.eql(u8, nt.name, "<clinit>");
        if (mh.kind == 8 and !is_init) return error.BadMethodHandle;
        if (mh.kind >= 5 and mh.kind != 8 and (is_init or is_clinit)) return error.BadMethodHandle;
    }

    /// The structure that has the attributes, with what their checks need.
    const Place = union(enum) {
        class,
        field: struct { is_static: bool, descriptor: []const u8 },
        method,
        code: struct { len: usize, max_locals: u16 },
        record_component,
    };

    /// The attributes that are checked here (JVMS 4.7).
    const Known = enum {
        ConstantValue,
        Exceptions,
        MethodParameters,
        InnerClasses,
        EnclosingMethod,
        SourceFile,
        Signature,
        LineNumberTable,
        LocalVariableTable,
        LocalVariableTypeTable,
        Deprecated,
        Synthetic,
        NestHost,
        NestMembers,
        PermittedSubclasses,
        Record,

        /// JVMS table 4.7-B and 4.7-C: an attribute of a later version or in
        /// another place has no meaning and is ignored.
        fn applies(k: Known, place: Place, major: u16) bool {
            const since: u16 = switch (k) {
                .Signature, .EnclosingMethod, .LocalVariableTypeTable => 49,
                .NestHost, .NestMembers => 55,
                .MethodParameters => 52,
                .Record => 60,
                .PermittedSubclasses => 61,
                else => 45,
            };
            if (major < since) return false;
            return switch (k) {
                .ConstantValue => place == .field and place.field.is_static,
                .Exceptions, .MethodParameters => place == .method,
                .LineNumberTable, .LocalVariableTable, .LocalVariableTypeTable => place == .code,
                .Deprecated, .Synthetic => place == .class or place == .field or place == .method,
                .Signature => place != .code,
                else => place == .class,
            };
        }

        /// These may be split over several attributes of one Code attribute.
        fn mayRepeat(k: Known) bool {
            return switch (k) {
                .LineNumberTable, .LocalVariableTable, .LocalVariableTypeTable => true,
                else => false,
            };
        }
    };

    fn checkAttribute(p: *Parser, outer: *const Reader, a: *const Attribute, known: Known, place: Place) Error!void {
        var r = subReader(outer, a);
        const fixed: ?usize = switch (known) {
            .Deprecated, .Synthetic => 0,
            .ConstantValue, .SourceFile, .Signature, .NestHost => 2,
            .EnclosingMethod => 4,
            else => null,
        };
        const entry_size: usize = switch (known) {
            .Exceptions, .NestMembers, .PermittedSubclasses => 2,
            .LineNumberTable => 4,
            .InnerClasses => 8,
            .LocalVariableTable, .LocalVariableTypeTable => 10,
            else => 0,
        };
        if (fixed) |len| {
            if (a.data.len != len) return error.BadAttributeLength;
        }
        switch (known) {
            .Deprecated, .Synthetic => return,
            .ConstantValue => {
                const value = try p.entry(try r.int(u16));
                const matches = switch (place.field.descriptor[0]) {
                    'B', 'C', 'I', 'S', 'Z' => value == .integer,
                    'J' => value == .long,
                    'F' => value == .float,
                    'D' => value == .double,
                    else => value == .string and std.mem.eql(u8, place.field.descriptor, "Ljava/lang/String;"),
                };
                if (!matches) return error.WrongConstantKind;
                return;
            },
            .SourceFile, .Signature => {
                _ = try p.utf8At(try r.int(u16));
                return;
            },
            .NestHost => {
                _ = try p.classAt(try r.int(u16));
                return;
            },
            .EnclosingMethod => {
                _ = try p.classAt(try r.int(u16));
                const enclosing = try r.int(u16);
                if (enclosing != 0) _ = try p.nameAndTypeAt(enclosing);
                return;
            },
            .MethodParameters => {
                const n = try r.int(u8);
                // Only reflection reads the entries, so the JVM checks them
                // there and not when it defines the class.
                if (a.data.len != 1 + 4 * @as(usize, n)) return error.BadAttributeLength;
                return;
            },
            else => {},
        }

        const count = try r.int(u16);
        if (known == .Record) {
            for (0..count) |_| {
                p.mark(r.pos);
                if (!isUnqualifiedName(try p.utf8At(try r.int(u16)))) return error.BadMemberName;
                if (!isFieldDescriptor(try p.utf8At(try r.int(u16)))) return error.BadFieldDescriptor;
                _ = try p.attributes(&r, .record_component);
            }
            p.mark(a.offset);
            if (r.pos != r.end) return error.BadAttributeLength;
            return;
        }
        if (a.data.len != 2 + @as(usize, count) * entry_size) return error.BadAttributeLength;
        for (0..count) |_| {
            p.mark(r.pos);
            switch (known) {
                .Exceptions, .NestMembers, .PermittedSubclasses => _ = try p.classAt(try r.int(u16)),
                .InnerClasses => {
                    _ = try p.classAt(try r.int(u16));
                    const outer_class = try r.int(u16);
                    if (outer_class != 0) _ = try p.classAt(outer_class);
                    const name = try r.int(u16);
                    if (name != 0) _ = try p.utf8At(name);
                    var flags = try r.int(u16) & ~acc.module;
                    if (p.major < 50 and flags & acc.interface != 0) flags |= acc.abstract;
                    try p.checkClassFlags(flags);
                },
                .LineNumberTable => {
                    if (try r.int(u16) >= place.code.len) return error.BadAttribute;
                    _ = try r.int(u16);
                },
                .LocalVariableTable, .LocalVariableTypeTable => {
                    const start: usize = try r.int(u16);
                    const len = try r.int(u16);
                    if (start >= place.code.len or start + len > place.code.len) return error.BadAttribute;
                    if (!isUnqualifiedName(try p.utf8At(try r.int(u16)))) return error.BadMemberName;
                    const ty = try p.utf8At(try r.int(u16));
                    if (known == .LocalVariableTable and !isFieldDescriptor(ty)) return error.BadFieldDescriptor;
                    const wide = std.mem.eql(u8, ty, "J") or std.mem.eql(u8, ty, "D");
                    if (@as(usize, try r.int(u16)) + @intFromBool(wide) >= place.code.max_locals) return error.BadAttribute;
                },
                else => unreachable,
            }
        }
    }

    fn attributes(p: *Parser, r: *Reader, place: Place) Error![]Attribute {
        var seen: std.EnumSet(Known) = .empty;
        p.mark(r.pos);
        const count = try r.int(u16);
        try r.needItems(count, 6);
        const out = try p.arena.alloc(Attribute, count);
        for (out) |*a| {
            p.mark(r.pos);
            const offset = r.pos;
            const name = try p.utf8At(try r.int(u16));
            const data = try r.take(try r.int(u32));
            a.* = .{ .name = name, .data = data, .offset = offset };
            const known = std.meta.stringToEnum(Known, name) orelse continue;
            if (!known.applies(place, p.major)) continue;
            if (seen.contains(known) and !known.mayRepeat()) return error.DuplicateAttribute;
            seen.insert(known);
            try p.checkAttribute(r, a, known, place);
        }
        return out;
    }

    /// The single attribute called `name`, or null; a second one is an error.
    fn single(p: *Parser, attrs: []const Attribute, name: []const u8) FormatError!?*const Attribute {
        var found: ?*const Attribute = null;
        for (attrs) |*a| {
            if (!std.mem.eql(u8, a.name, name)) continue;
            if (found != null) {
                p.mark(a.offset);
                return error.DuplicateAttribute;
            }
            found = a;
        }
        return found;
    }

    fn subReader(r: *const Reader, a: *const Attribute) Reader {
        return r.sub(a.offset + 6, a.data.len);
    }

    fn code(p: *Parser, outer: *const Reader, a: *const Attribute, arg_slots: u16) Error!Code {
        var r = subReader(outer, a);
        p.mark(a.offset);
        const max_stack = try r.int(u16);
        const max_locals = try r.int(u16);
        const len = try r.int(u32);
        if (len == 0 or len > 65535) return error.BadCodeAttribute;
        const code_offset = r.pos;
        const bytecode = try r.take(len);
        if (max_locals < arg_slots) return error.BadCodeAttribute;

        const n_handlers = try r.int(u16);
        try r.needItems(n_handlers, 8);
        const handlers = try p.arena.alloc(ExceptionHandler, n_handlers);
        for (handlers) |*h| {
            p.mark(r.pos);
            h.* = .{
                .start_pc = try r.int(u16),
                .end_pc = try r.int(u16),
                .handler_pc = try r.int(u16),
                .catch_type = try r.int(u16),
            };
            if (h.start_pc >= h.end_pc or h.end_pc > len or h.handler_pc >= len) return error.BadCodeAttribute;
            if (h.catch_type != 0) _ = try p.classAt(h.catch_type);
        }

        const attrs = try p.attributes(&r, .{ .code = .{ .len = len, .max_locals = max_locals } });
        if (r.pos != r.end) {
            p.mark(a.offset);
            return error.BadAttributeLength;
        }
        const smt = try p.single(attrs, "StackMapTable");
        return .{
            .max_stack = max_stack,
            .max_locals = max_locals,
            .code = bytecode,
            .code_offset = code_offset,
            .exception_table = handlers,
            .attributes = attrs,
            .stack_map_table = if (smt) |s| s.data else null,
        };
    }

    fn bootstrapMethods(p: *Parser, outer: *const Reader, a: *const Attribute) Error![]BootstrapMethod {
        var r = subReader(outer, a);
        p.mark(a.offset);
        const count = try r.int(u16);
        try r.needItems(count, 4);
        const out = try p.arena.alloc(BootstrapMethod, count);
        for (out) |*bm| {
            bm.method_ref = try r.int(u16);
            switch (try p.entry(bm.method_ref)) {
                .method_handle => {},
                else => return error.BadBootstrapMethod,
            }
            const n_args = try r.int(u16);
            try r.needItems(n_args, 2);
            const args = try p.arena.alloc(u16, n_args);
            for (args) |*arg| {
                arg.* = try r.int(u16);
                switch (try p.entry(arg.*)) {
                    .integer, .float, .long, .double, .class, .string, .method_handle, .method_type, .dynamic => {},
                    else => return error.BadBootstrapMethod,
                }
            }
            bm.arguments = args;
        }
        if (r.pos != r.end) return error.BadAttributeLength;
        return out;
    }

    fn checkClassFlags(p: *const Parser, f: u16) FormatError!void {
        if (f & acc.module != 0) {
            if (f != acc.module) return error.BadAccessFlags;
        } else if (f & acc.interface != 0) {
            if (f & acc.abstract == 0) return error.BadAccessFlags;
            if (f & acc.final != 0) return error.BadAccessFlags;
            if (p.major >= 49 and f & (acc.super | acc.@"enum") != 0) return error.BadAccessFlags;
        } else {
            if (p.major >= 49 and f & acc.annotation != 0) return error.BadAccessFlags;
            if (f & acc.final != 0 and f & acc.abstract != 0) return error.BadAccessFlags;
        }
    }

    fn atMostOneVisibility(f: u16) bool {
        return @popCount(f & (acc.public | acc.private | acc.protected)) <= 1;
    }

    fn checkFieldFlags(p: *Parser, flags: u16) FormatError!void {
        // Unassigned bits are ignored (JVMS 4.5).
        const f = flags & (acc.public | acc.private | acc.protected | acc.static | acc.final |
            acc.volatile_ | acc.transient | acc.synthetic | acc.@"enum");
        if (!atMostOneVisibility(f)) return error.BadAccessFlags;
        if (f & acc.final != 0 and f & acc.volatile_ != 0) return error.BadAccessFlags;
        if (p.access_flags & acc.interface != 0) {
            const need = acc.public | acc.static | acc.final;
            if (f & need != need) return error.BadAccessFlags;
            const newer: u16 = if (p.major < 49) acc.@"enum" else 0;
            if (f & ~(need | acc.synthetic | newer) != 0) return error.BadAccessFlags;
        }
    }

    fn checkMethodFlags(p: *Parser, flags: u16, name: []const u8) FormatError!void {
        // Unassigned bits are ignored (JVMS 4.6).
        const f = flags & (acc.public | acc.private | acc.protected | acc.static | acc.final |
            acc.synchronized | acc.bridge | acc.varargs | acc.native | acc.abstract | acc.strict | acc.synthetic);
        if (!atMostOneVisibility(f)) return error.BadAccessFlags;
        const in_interface = p.access_flags & acc.interface != 0;
        // ACC_STRICT is meaningless from version 61 on (JVMS 4.6). Before
        // version 49 Java lets an abstract method have these two.
        const newer: u16 = if (p.major < 49) 0 else if (p.major < 61) acc.strict | acc.synchronized else acc.synchronized;
        if (std.mem.eql(u8, name, "<init>")) {
            if (in_interface) return error.BadMemberName;
            const allowed = acc.public | acc.private | acc.protected | acc.varargs | acc.strict | acc.synthetic | (if (p.major < 49) acc.bridge else 0);
            if (f & ~allowed != 0) return error.BadAccessFlags;
            return;
        }
        if (in_interface) {
            if (p.major < 52) {
                const need = acc.public | acc.abstract;
                if (f & need != need) return error.BadAccessFlags;
            } else {
                if (f & (acc.protected | acc.final | acc.synchronized | acc.native) != 0) return error.BadAccessFlags;
                if (@popCount(f & (acc.public | acc.private)) != 1) return error.BadAccessFlags;
            }
        }
        if (f & acc.abstract != 0) {
            if (f & (acc.private | acc.static | acc.final | acc.native | newer) != 0)
                return error.BadAccessFlags;
        }
    }

    fn field(p: *Parser, r: *Reader) Error!Field {
        p.mark(r.pos);
        p.diag.member_name = null;
        p.diag.member_descriptor = null;
        const flags = try r.int(u16);
        const name = try p.utf8At(try r.int(u16));
        const descriptor = try p.utf8At(try r.int(u16));
        p.diag.member_name = name;
        p.diag.member_descriptor = descriptor;
        if (!isUnqualifiedName(name)) return error.BadMemberName;
        if (!isFieldDescriptor(descriptor)) return error.BadFieldDescriptor;
        try p.checkFieldFlags(flags);
        const attrs = try p.attributes(r, .{ .field = .{ .is_static = flags & acc.static != 0, .descriptor = descriptor } });
        return .{ .access_flags = flags, .name = name, .descriptor = descriptor, .attributes = attrs };
    }

    fn method(p: *Parser, r: *Reader) Error!Method {
        const start = r.pos;
        p.mark(start);
        p.diag.member_name = null;
        p.diag.member_descriptor = null;
        var flags = try r.int(u16);
        const name = try p.utf8At(try r.int(u16));
        const descriptor = try p.utf8At(try r.int(u16));
        p.diag.member_name = name;
        p.diag.member_descriptor = descriptor;
        if (!isMethodName(name)) return error.BadMemberName;
        const slots = methodDescriptorSlots(descriptor) orelse return error.BadMethodDescriptor;
        const is_clinit = std.mem.eql(u8, name, "<clinit>");
        if (std.mem.eql(u8, name, "<init>") and !returnsVoid(descriptor)) return error.BadMethodDescriptor;
        if (is_clinit and p.major >= 51) {
            // JVMS 4.6: from 51.0, <clinit> must be static and ()V. The static
            // bit is not optional; without it the method is not a class
            // initializer and the class file is malformed.
            if (flags & acc.static == 0) return error.BadAccessFlags;
            if (!std.mem.eql(u8, descriptor, "()V")) return error.BadMethodDescriptor;
        }
        // Before that it is static without saying so.
        if (is_clinit and p.major < 51) flags = acc.static;
        // For <clinit> only ACC_STATIC and ACC_STRICT count (JVMS 4.6).
        if (!is_clinit) try p.checkMethodFlags(flags, name);
        const arg_slots = slots + @intFromBool(flags & acc.static == 0);
        if (arg_slots > 255) return error.TooManyArgumentSlots;

        const attrs = try p.attributes(r, .method);
        const code_attr = try p.single(attrs, "Code");
        const has_body = is_clinit or flags & (acc.abstract | acc.native) == 0;
        if (has_body and code_attr == null) {
            p.mark(start);
            return error.MissingCodeAttribute;
        }
        if (!has_body and code_attr != null) {
            p.mark(code_attr.?.offset);
            return error.UnexpectedCodeAttribute;
        }
        return .{
            .access_flags = flags,
            .name = name,
            .descriptor = descriptor,
            .arg_slots = @intCast(arg_slots),
            .attributes = attrs,
            .code = if (code_attr) |a| try p.code(r, a, @intCast(arg_slots)) else null,
        };
    }

    const MemberKey = struct { name: []const u8, descriptor: []const u8 };
    const MemberSet = std.HashMapUnmanaged(MemberKey, void, struct {
        pub fn hash(_: @This(), k: MemberKey) u64 {
            return std.hash.Wyhash.hash(std.hash.Wyhash.hash(0, k.name), k.descriptor);
        }
        pub fn eql(_: @This(), a: MemberKey, b: MemberKey) bool {
            return std.mem.eql(u8, a.name, b.name) and std.mem.eql(u8, a.descriptor, b.descriptor);
        }
    }, std.hash_map.default_max_load_percentage);

    /// No two fields, and no two methods, share a name and descriptor
    /// (JVMS 4.5, 4.6). Otherwise a reference would be ambiguous.
    fn unique(p: *Parser, seen: *MemberSet, start: usize, name: []const u8, descriptor: []const u8) Error!void {
        const gop = try seen.getOrPut(p.arena, .{ .name = name, .descriptor = descriptor });
        if (gop.found_existing) {
            p.mark(start);
            return error.DuplicateMember;
        }
    }

    fn classFile(p: *Parser, bytes: []const u8) Error!ClassFile {
        var r: Reader = .{ .bytes = bytes, .pos = 0, .end = bytes.len };
        p.mark(0);
        if (try r.int(u32) != 0xCAFEBABE) return error.BadClassMagic;
        const minor = try r.int(u16);
        p.major = try r.int(u16);
        if (p.major < min_major) return error.UnsupportedClassVersion;

        try p.constantPool(&r);

        p.mark(r.pos);
        p.access_flags = try r.int(u16);
        // Compilers before Java 6 left ACC_ABSTRACT out.
        if (p.major < 50 and p.access_flags & acc.interface != 0) p.access_flags |= acc.abstract;
        const this_class = try r.int(u16);
        const super_class = try r.int(u16);
        try p.checkClassFlags(p.access_flags);
        const this_name = try p.classAt(this_class);
        if (this_name.len > 0 and this_name[0] == '[') return error.BadClassName;
        if (p.access_flags & acc.module != 0 and !std.mem.eql(u8, this_name, "module-info"))
            return error.BadClassName;
        if (super_class == 0) {
            const root = std.mem.eql(u8, this_name, "java/lang/Object") or p.access_flags & acc.module != 0;
            if (!root) return error.BadConstantIndex;
            if (p.access_flags & acc.interface != 0) return error.BadConstantIndex;
        } else {
            if (p.access_flags & acc.module != 0) return error.BadConstantIndex;
            const super_name = try p.classAt(super_class);
            if (super_name.len > 0 and super_name[0] == '[') return error.BadClassName;
            if (p.access_flags & acc.interface != 0 and !std.mem.eql(u8, super_name, "java/lang/Object"))
                return error.BadClassName;
        }

        p.mark(r.pos);
        const n_interfaces = try r.int(u16);
        if (p.access_flags & acc.module != 0 and n_interfaces != 0) return error.BadAccessFlags;
        try r.needItems(n_interfaces, 2);
        const interfaces = try p.arena.alloc(u16, n_interfaces);
        for (interfaces) |*iface| {
            p.mark(r.pos);
            iface.* = try r.int(u16);
            const name = try p.classAt(iface.*);
            if (name.len > 0 and name[0] == '[') return error.BadClassName;
        }

        p.mark(r.pos);
        const n_fields = try r.int(u16);
        if (p.access_flags & acc.module != 0 and n_fields != 0) return error.BadAccessFlags;
        try r.needItems(n_fields, 8);
        const fields = try p.arena.alloc(Field, n_fields);
        var seen: MemberSet = .empty;
        for (fields) |*f| {
            const start = r.pos;
            f.* = try p.field(&r);
            try p.unique(&seen, start, f.name, f.descriptor);
        }

        p.mark(r.pos);
        const n_methods = try r.int(u16);
        if (p.access_flags & acc.module != 0 and n_methods != 0) return error.BadAccessFlags;
        try r.needItems(n_methods, 8);
        const methods = try p.arena.alloc(Method, n_methods);
        seen = .empty;
        for (methods) |*m| {
            const start = r.pos;
            m.* = try p.method(&r);
            try p.unique(&seen, start, m.name, m.descriptor);
        }
        p.diag.member_name = null;
        p.diag.member_descriptor = null;

        const attrs = try p.attributes(&r, .class);
        if (r.pos != r.end) {
            p.mark(r.pos);
            return error.TrailingClassBytes;
        }
        const bootstrap: []const BootstrapMethod = if (try p.single(attrs, "BootstrapMethods")) |a|
            try p.bootstrapMethods(&r, a)
        else
            &.{};
        try p.checkConstants(bootstrap.len);
        p.diag.offset = null;

        return .{
            .minor = minor,
            .major = p.major,
            .constants = p.constants,
            .access_flags = p.access_flags,
            .this_class = this_class,
            .super_class = super_class,
            .interfaces = interfaces,
            .fields = fields,
            .methods = methods,
            .attributes = attrs,
            .bootstrap_methods = bootstrap,
        };
    }
};

/// Parses and format-checks one class file. On error, `diag` says where.
/// Allocations come from `arena`; free them by resetting the arena.
pub fn parse(arena: Allocator, bytes: []const u8, diag: *Diagnostic) Error!ClassFile {
    diag.* = .{};
    var p: Parser = .{ .arena = arena, .diag = diag };
    return p.classFile(bytes);
}

// ---------------------------------------------------------------------------
// Test support: assembles class files from parts, for this file's tests and
// for later stages that need small hand-made classes.

pub const testing = struct {
    pub const AttrSpec = struct { name: u16, data: []const u8 };
    pub const MemberSpec = struct {
        access: u16,
        name: u16,
        descriptor: u16,
        attributes: []const AttrSpec = &.{},
    };
    pub const Spec = struct {
        minor: u16 = 0,
        major: u16 = 61,
        /// Encoded constants (tag and payload), in pool order. A long or
        /// double occupies the following slot too; `build` accounts for it.
        constants: []const []const u8,
        /// Overrides the computed `constant_pool_count`.
        constant_pool_count: ?u16 = null,
        access: u16 = acc.public | acc.super,
        this_class: u16,
        super_class: u16,
        interfaces: []const u16 = &.{},
        fields: []const MemberSpec = &.{},
        methods: []const MemberSpec = &.{},
        attributes: []const AttrSpec = &.{},
        trailing: []const u8 = "",
    };

    pub fn be16(comptime v: u16) [2]u8 {
        return .{ @intCast(v >> 8), @truncate(v) };
    }
    pub fn utf8(comptime s: []const u8) []const u8 {
        const r = comptime "\x01".* ++ be16(s.len) ++ s[0..s.len].*;
        return &r;
    }
    pub fn integer(comptime v: i32) []const u8 {
        const u: u32 = @bitCast(v);
        const r = comptime [_]u8{3} ++ be16(@intCast(u >> 16)) ++ be16(@truncate(u));
        return &r;
    }
    pub fn long(comptime v: i64) []const u8 {
        const u: u64 = @bitCast(v);
        const r = comptime [_]u8{5} ++ be16(@intCast(u >> 48)) ++ be16(@truncate(u >> 32)) ++ be16(@truncate(u >> 16)) ++ be16(@truncate(u));
        return &r;
    }
    pub fn ref1(comptime tag: u8, comptime a: u16) []const u8 {
        const r = comptime [_]u8{tag} ++ be16(a);
        return &r;
    }
    pub fn ref2(comptime tag: u8, comptime a: u16, comptime b: u16) []const u8 {
        const r = comptime [_]u8{tag} ++ be16(a) ++ be16(b);
        return &r;
    }
    pub fn methodHandle(comptime kind: u8, comptime reference: u16) []const u8 {
        const r = comptime [_]u8{ 15, kind } ++ be16(reference);
        return &r;
    }
    pub fn class(comptime name: u16) []const u8 {
        return ref1(7, name);
    }
    pub fn nameAndType(comptime name: u16, comptime descriptor: u16) []const u8 {
        return ref2(12, name, descriptor);
    }
    pub fn methodref(comptime class_index: u16, comptime nt: u16) []const u8 {
        return ref2(10, class_index, nt);
    }

    const Out = struct {
        list: std.ArrayList(u8) = .empty,
        gpa: Allocator,
        fn half(o: *Out, v: usize) !void {
            try o.list.appendSlice(o.gpa, &.{ @intCast(v >> 8 & 0xff), @intCast(v & 0xff) });
        }
        fn word(o: *Out, v: usize) !void {
            try o.half(v >> 16);
            try o.half(v & 0xffff);
        }
        fn bytes(o: *Out, s: []const u8) !void {
            try o.list.appendSlice(o.gpa, s);
        }
        fn attrs(o: *Out, list: []const AttrSpec) !void {
            try o.half(list.len);
            for (list) |a| {
                try o.half(a.name);
                try o.word(a.data.len);
                try o.bytes(a.data);
            }
        }
        fn members(o: *Out, list: []const MemberSpec) !void {
            try o.half(list.len);
            for (list) |m| {
                try o.half(m.access);
                try o.half(m.name);
                try o.half(m.descriptor);
                try o.attrs(m.attributes);
            }
        }
    };

    pub fn build(gpa: Allocator, spec: Spec) ![]u8 {
        var o: Out = .{ .gpa = gpa };
        errdefer o.list.deinit(gpa);
        try o.bytes("\xca\xfe\xba\xbe");
        try o.half(spec.minor);
        try o.half(spec.major);
        var slots: usize = 1;
        for (spec.constants) |c| slots += if (c.len > 0 and (c[0] == 5 or c[0] == 6)) 2 else 1;
        try o.half(spec.constant_pool_count orelse slots);
        for (spec.constants) |c| try o.bytes(c);
        try o.half(spec.access);
        try o.half(spec.this_class);
        try o.half(spec.super_class);
        try o.half(spec.interfaces.len);
        for (spec.interfaces) |i| try o.half(i);
        try o.members(spec.fields);
        try o.members(spec.methods);
        try o.attrs(spec.attributes);
        try o.bytes(spec.trailing);
        return o.list.toOwnedSlice(gpa);
    }

    /// Fuzzing support: overwrites a few bytes of a valid input in place and
    /// sometimes cuts it short. Random bytes alone never get past the magic.
    pub fn mutate(smith: *std.testing.Smith, bytes: []u8) []u8 {
        while (!smith.eosWeightedSimple(3, 1)) bytes[smith.index(bytes.len)] = smith.value(u8);
        if (smith.boolWeighted(7, 1)) return bytes[0..smith.index(bytes.len)];
        return bytes;
    }

    pub const Handler = struct { start: u16, end: u16, handler: u16, catch_type: u16 };

    /// Encodes a `Code` attribute body.
    pub fn code(gpa: Allocator, max_stack: u16, max_locals: u16, bytecode: []const u8, handlers: []const Handler, attrs: []const AttrSpec) ![]u8 {
        var o: Out = .{ .gpa = gpa };
        errdefer o.list.deinit(gpa);
        try o.half(max_stack);
        try o.half(max_locals);
        try o.word(bytecode.len);
        try o.bytes(bytecode);
        try o.half(handlers.len);
        for (handlers) |h| {
            try o.half(h.start);
            try o.half(h.end);
            try o.half(h.handler);
            try o.half(h.catch_type);
        }
        try o.attrs(attrs);
        return o.list.toOwnedSlice(gpa);
    }
};

// ---------------------------------------------------------------------------
// Tests

const t = std.testing;
const T = testing;

// Constant pool of the baseline class used by the tests.
const cp_this_name = 1;
const cp_this = 2;
const cp_object = 4;
const cp_main = 5;
const cp_main_desc = 6;
const cp_code = 7;
const cp_init = 8;
const cp_void_desc = 9;
const cp_helper = 12;
const cp_helper_desc = 13;
const cp_helper_ref = 15;
const cp_long = 17; // takes slots 17 and 18
const cp_smt = 19;
const cp_int_desc = 20;
const cp_field = 21;

const base_cp = [_][]const u8{
    T.utf8("com/example/Main"), // 1
    T.class(1), // 2
    T.utf8("java/lang/Object"), // 3
    T.class(3), // 4
    T.utf8("main"), // 5
    T.utf8(main_descriptor), // 6
    T.utf8("Code"), // 7
    T.utf8("<init>"), // 8
    T.utf8("()V"), // 9
    T.nameAndType(8, 9), // 10
    T.methodref(4, 10), // 11
    T.utf8("helper"), // 12
    T.utf8("(IJ)I"), // 13
    T.nameAndType(12, 13), // 14
    T.methodref(2, 14), // 15
    T.integer(42), // 16
    T.long(-1), // 17, 18
    T.utf8("StackMapTable"), // 19
    T.utf8("I"), // 20
    T.utf8("count"), // 21
};

/// Owns the encoded Code attributes of a test class.
const Fixture = struct {
    init_code: []u8,
    main_code: []u8,
    helper_code: []u8,
    init_attrs: [1]T.AttrSpec,
    main_attrs: [1]T.AttrSpec,
    helper_attrs: [1]T.AttrSpec,
    methods: [3]T.MemberSpec,

    fn create() !*Fixture {
        const f = try t.allocator.create(Fixture);
        errdefer t.allocator.destroy(f);
        // aload_0; invokespecial Object.<init>; return
        f.init_code = try T.code(t.allocator, 1, 1, "\x2a\xb7\x00\x0b\xb1", &.{}, &.{});
        // bipush 7; lconst_0; invokestatic helper; pop; return
        f.main_code = try T.code(t.allocator, 3, 2, "\x10\x07\x09\xb8\x00\x0f\x57\xb1", &.{}, &.{});
        // iload_0; iconst_1; iadd; ireturn
        f.helper_code = try T.code(t.allocator, 2, 3, "\x1a\x04\x60\xac", &.{}, &.{});
        f.init_attrs = .{.{ .name = cp_code, .data = f.init_code }};
        f.main_attrs = .{.{ .name = cp_code, .data = f.main_code }};
        f.helper_attrs = .{.{ .name = cp_code, .data = f.helper_code }};
        f.methods = .{
            .{ .access = acc.public, .name = cp_init, .descriptor = cp_void_desc, .attributes = &f.init_attrs },
            .{ .access = acc.public | acc.static, .name = cp_main, .descriptor = cp_main_desc, .attributes = &f.main_attrs },
            .{ .access = acc.static, .name = cp_helper, .descriptor = cp_helper_desc, .attributes = &f.helper_attrs },
        };
        return f;
    }

    fn destroy(f: *Fixture) void {
        t.allocator.free(f.init_code);
        t.allocator.free(f.main_code);
        t.allocator.free(f.helper_code);
        t.allocator.destroy(f);
    }

    fn spec(f: *const Fixture) T.Spec {
        return .{
            .constants = &base_cp,
            .this_class = cp_this,
            .super_class = cp_object,
            .fields = &.{.{ .access = acc.private, .name = cp_field, .descriptor = cp_int_desc }},
            .methods = &f.methods,
        };
    }
};

fn parseSpec(arena: *std.heap.ArenaAllocator, spec: T.Spec, diag: *Diagnostic) Error!ClassFile {
    const bytes = try T.build(arena.allocator(), spec);
    return parse(arena.allocator(), bytes, diag);
}

fn expectSpecError(expected: anyerror, spec: T.Spec) !void {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var diag: Diagnostic = .{};
    try t.expectError(expected, parseSpec(&arena, spec, &diag));
    try t.expect(diag.offset != null);
}

test "an attribute counts from its version on" {
    const attributes = [_]Attribute{ .{ .name = "NestHost", .data = "ab", .offset = 0 }, .{ .name = "Record", .data = "", .offset = 0 } };
    var cf: ClassFile = undefined;
    cf.attributes = &attributes;
    for ([_]u16{ 54, 55, 59, 60 }, [_]bool{ false, true, true, true }, [_]bool{ false, false, false, true }) |major, nest, record| {
        cf.major = major;
        try t.expectEqual(nest, cf.attribute(.NestHost) != null);
        try t.expectEqual(record, cf.attribute(.Record) != null);
        try t.expect(cf.attribute(.InnerClasses) == null);
    }
}

test "baseline class parses" {
    const f = try Fixture.create();
    defer f.destroy();
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var diag: Diagnostic = .{};
    const cf = try parseSpec(&arena, f.spec(), &diag);

    try t.expectEqual(@as(u16, 61), cf.major);
    try t.expectEqualStrings("com/example/Main", cf.thisName());
    try t.expectEqualStrings("java/lang/Object", cf.superName().?);
    try t.expectEqual(@as(i64, -1), cf.constants[cp_long].long);
    try t.expect(cf.constants[cp_long + 1] == .unused);
    try t.expectEqual(@as(usize, 1), cf.fields.len);
    try t.expectEqualStrings("count", cf.fields[0].name);
    try t.expectEqual(@as(usize, 3), cf.methods.len);

    const main = try findMain(&cf);
    try t.expectEqualStrings("main", main.name);
    try t.expectEqual(@as(u16, 1), main.arg_slots);
    try t.expectEqualStrings("\x10\x07\x09\xb8\x00\x0f\x57\xb1", main.code.?.code);
    try t.expectEqual(@as(u16, 3), main.code.?.max_stack);

    const helper = cf.findMethod("helper", "(IJ)I").?;
    try t.expectEqual(@as(u16, 3), helper.arg_slots);
    try t.expectEqual(@as(u16, 1), cf.methods[0].arg_slots); // <init>: this
    try t.expect(diag.offset == null);
}

test "every truncation is rejected" {
    const f = try Fixture.create();
    defer f.destroy();
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const bytes = try T.build(arena.allocator(), f.spec());
    for (0..bytes.len) |n| {
        var diag: Diagnostic = .{};
        try t.expectError(error.TruncatedClassFile, parse(arena.allocator(), bytes[0..n], &diag));
        try t.expect(diag.offset.? <= n);
    }
}

test "header: magic, versions and trailing bytes" {
    const f = try Fixture.create();
    defer f.destroy();
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const bytes = try T.build(arena.allocator(), f.spec());
    bytes[0] = 0xcb;
    var diag: Diagnostic = .{};
    try t.expectError(error.BadClassMagic, parse(arena.allocator(), bytes, &diag));
    try t.expectEqual(@as(?usize, 0), diag.offset);

    var s = f.spec();
    s.major = 44;
    try expectSpecError(error.UnsupportedClassVersion, s);

    s = f.spec();
    s.trailing = "\x00";
    try expectSpecError(error.TrailingClassBytes, s);

    // Older and newer versions are read; accepting them is the caller's policy.
    for ([_]u16{ 52, 65 }) |major| {
        s = f.spec();
        s.major = major;
        _ = try parseSpec(&arena, s, &diag);
    }
}

test "constants not allowed in the declared version" {
    const f = try Fixture.create();
    defer f.destroy();
    var cp = base_cp ++ [_][]const u8{
        T.ref2(17, 0, 10), // CONSTANT_Dynamic, needs version 55
    };
    var s = f.spec();
    s.constants = &cp;
    s.major = 54;
    try expectSpecError(error.ConstantTagNotAllowed, s);

    cp[cp.len - 1] = T.methodHandle(6, 11); // CONSTANT_MethodHandle, needs version 51
    s.major = 50;
    try expectSpecError(error.ConstantTagNotAllowed, s);

    cp[cp.len - 1] = T.ref1(19, 1); // CONSTANT_Module outside module-info
    s.major = 61;
    try expectSpecError(error.ConstantTagNotAllowed, s);

    cp[cp.len - 1] = "\x02\x00\x00"; // tag 2 is not defined
    try expectSpecError(error.UnknownConstantTag, s);
}

test "constant pool indices and kinds" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();

    var cp = base_cp;
    cp[1] = T.class(0);
    s.constants = &cp;
    try expectSpecError(error.BadConstantIndex, s);

    cp[1] = T.class(200);
    try expectSpecError(error.BadConstantIndex, s);

    cp[1] = T.class(cp_long + 1); // second slot of a long
    try expectSpecError(error.BadConstantIndex, s);

    cp[1] = T.class(16); // an Integer, not Utf8
    try expectSpecError(error.WrongConstantKind, s);

    cp = base_cp;
    cp[10] = T.methodref(1, 10); // class index points at Utf8
    try expectSpecError(error.WrongConstantKind, s);

    cp = base_cp;
    cp[10] = T.methodref(4, 9); // NameAndType index points at Utf8
    try expectSpecError(error.WrongConstantKind, s);

    // this_class must be a Class constant; super_class 0 only for Object.
    s = f.spec();
    s.this_class = cp_this_name;
    try expectSpecError(error.WrongConstantKind, s);
    s = f.spec();
    s.super_class = 0;
    try expectSpecError(error.BadConstantIndex, s);
    s = f.spec();
    s.interfaces = &.{cp_main};
    try expectSpecError(error.WrongConstantKind, s);

    // A long in the last slot has no room for its second slot.
    s = f.spec();
    const cp_tail = base_cp[0 .. cp_long - 1] ++ [_][]const u8{T.long(5)};
    s.constants = cp_tail;
    s.fields = &.{};
    s.methods = &.{};
    s.constant_pool_count = cp_long + 1;
    try expectSpecError(error.BadConstantIndex, s);

    s = f.spec();
    s.constant_pool_count = 0;
    try expectSpecError(error.BadConstantIndex, s);
}

test "modified UTF-8" {
    try t.expect(isModifiedUtf8("plain"));
    try t.expect(isModifiedUtf8("\xc0\x80")); // encoded NUL
    try t.expect(isModifiedUtf8("\xc2\x80")); // U+0080, shortest two-byte non-NUL
    try t.expect(isModifiedUtf8("\xd0\xb6")); // two-byte
    try t.expect(isModifiedUtf8("\xed\xa0\x80\xed\xb0\x80")); // surrogate pair
    try t.expect(!isModifiedUtf8("a\x00b"));
    try t.expect(!isModifiedUtf8("\xf0\x9f\x98\x80")); // four-byte form
    try t.expect(!isModifiedUtf8("\x80"));
    try t.expect(!isModifiedUtf8("\xc3"));
    try t.expect(!isModifiedUtf8("\xe2\x82"));
    try t.expect(!isModifiedUtf8("\xe2\x28\xa1"));
    try t.expect(!isModifiedUtf8("\xc1\x81")); // overlong two-byte 'A'
    try t.expect(!isModifiedUtf8("\xe0\x81\x81")); // overlong three-byte 'A'

    const f = try Fixture.create();
    defer f.destroy();
    var cp = base_cp;
    cp[19] = "\x01\x00\x02a\x00";
    var s = f.spec();
    s.constants = &cp;
    try expectSpecError(error.BadModifiedUtf8, s);
    cp[19] = "\x01\x00\x02\xc1\x81"; // overlong two-byte 'A'
    try expectSpecError(error.BadModifiedUtf8, s);
}

test "field descriptors" {
    const good = [_][]const u8{ "I", "J", "Z", "Ljava/lang/String;", "[I", "[[Ljava/lang/Object;", "La;" };
    for (good) |d| try t.expect(isFieldDescriptor(d));
    const bad = [_][]const u8{ "", "V", "Q", "L;", "Ljava/lang/String", "La//b;", "La.b;", "L/a;", "La/;", "[", "II", "I;" };
    for (bad) |d| try t.expect(!isFieldDescriptor(d));
    const dims: [256]u8 = @splat('[');
    try t.expect(isFieldDescriptor(dims[0..255] ++ "I"));
    try t.expect(!isFieldDescriptor(dims ++ "I"));
}

test "method descriptors" {
    try t.expectEqual(@as(?usize, 0), methodDescriptorSlots("()V"));
    try t.expectEqual(@as(?usize, 1), methodDescriptorSlots(main_descriptor));
    try t.expectEqual(@as(?usize, 6), methodDescriptorSlots("(IJD[J)Ljava/lang/Object;"));
    const bad = [_][]const u8{ "", "V", "()", "(V)V", "(I", "()II", "I()V", "(I)V ", "(La.b;)V", "()[V", "(L;)V" };
    for (bad) |d| try t.expectEqual(@as(?usize, null), methodDescriptorSlots(d));
}

test "names" {
    try t.expect(isInternalName("com/example/Main"));
    try t.expect(isInternalName("Main$1"));
    try t.expect(!isInternalName(""));
    try t.expect(!isInternalName("com.example.Main"));
    try t.expect(!isInternalName("a//b"));
    try t.expect(isClassRefName("[Ljava/lang/String;"));
    try t.expect(!isClassRefName("[V"));
    try t.expect(isMethodName("<init>"));
    try t.expect(!isMethodName("<init"));
    try t.expect(!isMethodName("a<b"));
    try t.expect(!isUnqualifiedName("a;b"));
}

test "bad names and descriptors in the class" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();

    var cp = base_cp;
    cp[0] = T.utf8("com.example.Main"); // dotted this_class name
    s.constants = &cp;
    try expectSpecError(error.BadClassName, s);

    cp = base_cp;
    cp[12] = T.utf8("(I"); // helper descriptor
    try expectSpecError(error.BadMethodDescriptor, s);

    cp = base_cp;
    cp[18] = T.utf8("V"); // field descriptor of `count`
    try expectSpecError(error.BadFieldDescriptor, s);

    cp = base_cp;
    cp[19] = T.utf8("a.b"); // field name
    try expectSpecError(error.BadMemberName, s);

    cp = base_cp;
    cp[11] = T.utf8("<helper>"); // method name
    try expectSpecError(error.BadMemberName, s);

    // <init> must return void, also when referenced.
    cp = base_cp;
    cp[8] = T.utf8("()I");
    try expectSpecError(error.BadMethodDescriptor, s);
}

test "errors in a method name the method" {
    const f = try Fixture.create();
    defer f.destroy();
    var cp = base_cp;
    cp[12] = T.utf8("(Lx;"); // helper descriptor
    var s = f.spec();
    s.constants = &cp;
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var diag: Diagnostic = .{};
    try t.expectError(error.BadMethodDescriptor, parseSpec(&arena, s, &diag));
    try t.expectEqualStrings("helper", diag.member_name.?);
    try t.expectEqualStrings("(Lx;", diag.member_descriptor.?);
}

test "Code attribute presence" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();
    var methods = f.methods;
    s.methods = &methods;

    methods[2].attributes = &.{};
    try expectSpecError(error.MissingCodeAttribute, s);

    methods = f.methods;
    methods[2].access = acc.public | acc.abstract;
    s.access = acc.public | acc.super | acc.abstract;
    try expectSpecError(error.UnexpectedCodeAttribute, s);

    methods = f.methods;
    s.access = acc.public | acc.super;
    const two = [_]T.AttrSpec{ f.helper_attrs[0], f.helper_attrs[0] };
    methods[2].attributes = &two;
    try expectSpecError(error.DuplicateAttribute, s);
}

test "Code attribute contents" {
    const f = try Fixture.create();
    defer f.destroy();
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    var s = f.spec();
    var methods = f.methods;
    s.methods = &methods;

    const Case = struct { err: anyerror, body: []const u8 };
    const cases = [_]Case{
        // empty bytecode
        .{ .err = error.BadCodeAttribute, .body = try T.code(a, 1, 3, "", &.{}, &.{}) },
        // max_locals below the argument slots of (IJ)I
        .{ .err = error.BadCodeAttribute, .body = try T.code(a, 2, 2, "\x1a\x04\x60\xac", &.{}, &.{}) },
        // handler range reversed
        .{ .err = error.BadCodeAttribute, .body = try T.code(a, 2, 3, "\x1a\x04\x60\xac", &.{.{ .start = 2, .end = 1, .handler = 0, .catch_type = 0 }}, &.{}) },
        // handler range past the code
        .{ .err = error.BadCodeAttribute, .body = try T.code(a, 2, 3, "\x1a\x04\x60\xac", &.{.{ .start = 0, .end = 5, .handler = 0, .catch_type = 0 }}, &.{}) },
        // catch type is not a Class
        .{ .err = error.WrongConstantKind, .body = try T.code(a, 2, 3, "\x1a\x04\x60\xac", &.{.{ .start = 0, .end = 4, .handler = 3, .catch_type = cp_main }}, &.{}) },
        // two StackMapTable attributes
        .{ .err = error.DuplicateAttribute, .body = try T.code(a, 2, 3, "\x1a\x04\x60\xac", &.{}, &.{ .{ .name = cp_smt, .data = "\x00\x00" }, .{ .name = cp_smt, .data = "\x00\x00" } }) },
        // attribute length longer than its contents
        .{ .err = error.BadAttributeLength, .body = try std.mem.concat(a, u8, &.{ try T.code(a, 2, 3, "\x1a\x04\x60\xac", &.{}, &.{}), "\x00" }) },
    };
    for (cases) |c| {
        const attrs = [_]T.AttrSpec{.{ .name = cp_code, .data = c.body }};
        methods[2].attributes = &attrs;
        try expectSpecError(c.err, s);
    }

    // A StackMapTable is kept raw for the verifier.
    const smt_body = try T.code(a, 2, 3, "\x1a\x04\x60\xac", &.{}, &.{.{ .name = cp_smt, .data = "\x00\x00" }});
    const attrs = [_]T.AttrSpec{.{ .name = cp_code, .data = smt_body }};
    methods[2].attributes = &attrs;
    var diag: Diagnostic = .{};
    const cf = try parseSpec(&arena, s, &diag);
    try t.expectEqualStrings("\x00\x00", cf.methods[2].code.?.stack_map_table.?);
}

test "access flags" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();
    s.access = acc.public | acc.final | acc.abstract;
    try expectSpecError(error.BadAccessFlags, s);

    s = f.spec();
    var methods = f.methods;
    s.methods = &methods;
    methods[2].access = acc.public | acc.private | acc.static;
    try expectSpecError(error.BadAccessFlags, s);

    s = f.spec();
    s.fields = &.{.{ .access = acc.final | acc.volatile_, .name = cp_field, .descriptor = cp_int_desc }};
    try expectSpecError(error.BadAccessFlags, s);
}

test "duplicate members are rejected" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();
    const two_helpers = f.methods ++ [_]T.MemberSpec{f.methods[2]};
    s.methods = &two_helpers;
    try expectSpecError(error.DuplicateMember, s);

    s = f.spec();
    const field: T.MemberSpec = .{ .access = acc.private, .name = cp_field, .descriptor = cp_int_desc };
    s.fields = &.{ field, field };
    try expectSpecError(error.DuplicateMember, s);

    // The descriptor is part of the identity: an overload is not a duplicate.
    s = f.spec();
    var overload = f.methods[1];
    overload.name = cp_helper;
    const overloaded = f.methods ++ [_]T.MemberSpec{overload};
    s.methods = &overloaded;
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var diag: Diagnostic = .{};
    _ = try parseSpec(&arena, s, &diag);
}

test "NameAndType is checked even when nothing refers to it" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();
    const bad_descriptor = base_cp ++ [_][]const u8{T.nameAndType(cp_helper, cp_main)};
    s.constants = &bad_descriptor;
    try expectSpecError(error.BadFieldDescriptor, s);
    const bad_name = base_cp ++ [_][]const u8{ T.utf8("a;b"), T.nameAndType(22, cp_int_desc) };
    s.constants = &bad_name;
    try expectSpecError(error.BadMemberName, s);
}

test "flags the format ignores do not reject a class" {
    const f = try Fixture.create();
    defer f.destroy();
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var diag: Diagnostic = .{};
    var s = f.spec();

    // JVMS 4.6: for <clinit> only ACC_STATIC (and ACC_STRICT) count, so a
    // native bit does not make it a method without a body.
    const cp = base_cp ++ [_][]const u8{T.utf8("<clinit>")}; // 22
    s.constants = &cp;
    var clinit = f.methods[0];
    clinit.name = 22;
    clinit.access = acc.static | acc.native;
    const with_clinit = f.methods ++ [_]T.MemberSpec{clinit};
    s.methods = &with_clinit;
    const cf = try parseSpec(&arena, s, &diag);
    try t.expect(cf.methods[3].code != null);

    // Unassigned access-flag bits are ignored (JVMS 4.5, 4.6).
    s = f.spec();
    var methods = f.methods;
    methods[0].access |= 0x2000;
    s.methods = &methods;
    _ = try parseSpec(&arena, s, &diag);
}

test "strictfp does not go with abstract below version 61" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();
    var methods = f.methods;
    s.methods = &methods;
    s.access |= acc.abstract;
    methods[2].access = acc.public | acc.abstract | acc.strict;
    methods[2].attributes = &.{};
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var diag: Diagnostic = .{};
    _ = try parseSpec(&arena, s, &diag);
    for ([_]u16{ 51, 60 }) |major| {
        s.major = major;
        try expectSpecError(error.BadAccessFlags, s);
    }
}

test "before Java 6 an interface need not be abstract, and before Java 5 it can be super" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();
    s.methods = &.{};
    s.fields = &.{};
    s.access = acc.interface | acc.super;
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var diag: Diagnostic = .{};
    s.major = 48;
    const cf = try parseSpec(&arena, s, &diag);
    try t.expect(cf.access_flags & acc.abstract != 0);
    s.major = 49;
    try expectSpecError(error.BadAccessFlags, s);
    s.access = acc.interface;
    _ = try parseSpec(&arena, s, &diag);
    s.major = 50;
    try expectSpecError(error.BadAccessFlags, s);
}

test "an interface entry must name a class, not an array" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();
    const cp = base_cp ++ [_][]const u8{ T.utf8("[I"), T.class(22) };
    s.constants = &cp;
    s.interfaces = &.{23};
    try expectSpecError(error.BadClassName, s);
}

test "v51+ <clinit> must be static void" {
    const f = try Fixture.create();
    defer f.destroy();
    const cp = base_cp ++ [_][]const u8{T.utf8("<clinit>")}; // 22
    var s = f.spec();
    s.constants = &cp;
    var clinit = f.methods[0];
    clinit.name = 22;
    clinit.access = 0;
    const with_clinit = f.methods ++ [_]T.MemberSpec{clinit};
    s.methods = &with_clinit;
    try expectSpecError(error.BadAccessFlags, s);

    clinit.access = acc.static;
    clinit.descriptor = cp_helper_desc;
    const with_bad_desc = f.methods ++ [_]T.MemberSpec{clinit};
    s.methods = &with_bad_desc;
    try expectSpecError(error.BadMethodDescriptor, s);
}

test "an interface must have Object as its superclass" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();
    s.access = acc.public | acc.interface | acc.abstract;
    s.fields = &.{};
    s.methods = &.{};
    s.super_class = cp_this;
    try expectSpecError(error.BadClassName, s);

    s.super_class = cp_object;
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var diag: Diagnostic = .{};
    _ = try parseSpec(&arena, s, &diag);
}

test "a module class must be named module-info and have no members" {
    const f = try Fixture.create();
    defer f.destroy();
    var s = f.spec();
    s.access = acc.module;
    s.super_class = 0;
    try expectSpecError(error.BadClassName, s);

    const cp = base_cp ++ [_][]const u8{ T.utf8("module-info"), T.class(22) };
    s.constants = &cp;
    s.this_class = 23;
    try expectSpecError(error.BadAccessFlags, s);

    s.fields = &.{};
    s.methods = &.{};
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var diag: Diagnostic = .{};
    const cf = try parseSpec(&arena, s, &diag);
    try t.expectEqualStrings("module-info", cf.thisName());
    try t.expect(cf.superName() == null);
}

test "too many argument slots" {
    const f = try Fixture.create();
    defer f.destroy();
    var cp = base_cp;
    const longs: [128]u8 = comptime @splat('J');
    cp[12] = comptime T.utf8("(" ++ longs ++ ")I"); // 256 slots
    var s = f.spec();
    s.constants = &cp;
    try expectSpecError(error.TooManyArgumentSlots, s);
}

test "bootstrap methods and invokedynamic" {
    const f = try Fixture.create();
    defer f.destroy();
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const cp = base_cp ++ [_][]const u8{
        T.methodHandle(6, 15), // 22: MethodHandle REF_invokeStatic helper
        T.utf8("BootstrapMethods"), // 23
        T.ref2(18, 0, 14), // 24: InvokeDynamic #0 helper:(IJ)I
    };
    var s = f.spec();
    s.constants = &cp;
    // One bootstrap method: handle 22 with one argument (Integer 16).
    s.attributes = &.{.{ .name = 23, .data = "\x00\x01\x00\x16\x00\x01\x00\x10" }};
    var diag: Diagnostic = .{};
    const cf = try parseSpec(&arena, s, &diag);
    try t.expectEqual(@as(usize, 1), cf.bootstrap_methods.len);

    s.attributes = &.{};
    try expectSpecError(error.BadBootstrapMethod, s); // no BootstrapMethods

    s.attributes = &.{.{ .name = 23, .data = "\x00\x01\x00\x10\x00\x00" }}; // not a handle
    try expectSpecError(error.BadBootstrapMethod, s);

    s.attributes = &.{.{ .name = 23, .data = "\x00\x01\x00\x16\x00\x01\x00\x05" }}; // Utf8 argument
    try expectSpecError(error.BadBootstrapMethod, s);

    var cp2 = cp;
    cp2[20] = T.methodHandle(9, 15); // REF_invokeInterface on a Methodref
    s.constants = &cp2;
    s.attributes = &.{.{ .name = 23, .data = "\x00\x01\x00\x16\x00\x00" }};
    try expectSpecError(error.BadMethodHandle, s);
}

test "main method selection" {
    const f = try Fixture.create();
    defer f.destroy();
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    var s = f.spec();
    var methods = f.methods;
    s.methods = &methods;
    var diag: Diagnostic = .{};

    methods[1].access = acc.public; // not static
    try t.expectError(error.MainMethodNotPublicStatic, findMain(&try parseSpec(&arena, s, &diag)));

    methods[1].access = acc.static; // not public
    try t.expectError(error.MainMethodNotPublicStatic, findMain(&try parseSpec(&arena, s, &diag)));

    s.methods = methods[0..1];
    try t.expectError(error.MainMethodNotFound, findMain(&try parseSpec(&arena, s, &diag)));

    // Same name, other descriptor.
    methods = f.methods;
    methods[1].descriptor = cp_void_desc;
    s.methods = &methods;
    try t.expectError(error.MainMethodNotFound, findMain(&try parseSpec(&arena, s, &diag)));
}

test "main class name to entry" {
    for ([_][]const u8{ "com.example.Main", "com/example/Main", "com/example.Main" }) |name| {
        const p = try entryForBinaryName(t.allocator, name);
        defer t.allocator.free(p);
        try t.expectEqualStrings("com/example/Main.class", p);
    }
    for ([_][]const u8{ "", "a..b", ".a", "a.", "/a", "a/", "a./b", "a;b", "a[" }) |bad|
        try t.expectError(error.BadMainClassName, entryForBinaryName(t.allocator, bad));
}

test "fuzz parse" {
    try std.testing.fuzz({}, fuzzParse, .{});
}

fn fuzzParse(_: void, smith: *std.testing.Smith) !void {
    const f = try Fixture.create();
    defer f.destroy();
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const cp = base_cp ++ [_][]const u8{
        T.methodHandle(6, 15), // 22
        T.utf8("BootstrapMethods"), // 23
        T.ref2(18, 0, 14), // 24
    };
    var spec = f.spec();
    spec.constants = &cp;
    spec.attributes = &.{.{ .name = 23, .data = "\x00\x01\x00\x16\x00\x01\x00\x10" }};
    const bytes = T.mutate(smith, try T.build(arena.allocator(), spec));
    var diag: Diagnostic = .{};
    if (parse(arena.allocator(), bytes, &diag)) |cf| {
        _ = findMain(&cf) catch {};
    } else |err| switch (err) {
        error.OutOfMemory => return err,
        else => try t.expect(diag.offset.? <= bytes.len),
    }
}

test "attribute contents" {
    const f = try Fixture.create();
    defer f.destroy();
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    const a = arena.allocator();

    // The base pool ends at 21; 22 is the attribute's name, 23 on are extras.
    const Place = enum { class, field, method, code };
    const Case = struct { ?anyerror, Place, []const u8, []const u8 };
    const cases = [_]Case{
        .{ null, .class, "SourceFile", "\x00\x05" },
        .{ error.WrongConstantKind, .class, "SourceFile", "\x00\x02" },
        .{ error.BadConstantIndex, .class, "SourceFile", "\x00\x00" },
        .{ error.BadAttributeLength, .class, "SourceFile", "\x00\x05\x00" },
        // In a place where it has no meaning an attribute is ignored.
        .{ null, .method, "SourceFile", "" },
        .{ null, .class, "LineNumberTable", "" },
        .{ null, .class, "Unknown", "\xff" },
        .{ null, .field, "Signature", "\x00\x05" },
        .{ error.WrongConstantKind, .method, "Signature", "\x00\x02" },
        .{ null, .class, "Deprecated", "" },
        .{ error.BadAttributeLength, .field, "Deprecated", "\x00" },
        .{ error.BadAttributeLength, .method, "Synthetic", "\x00" },
        // The field `count` is a static int; 16 is an int and 17 a long.
        .{ null, .field, "ConstantValue", "\x00\x10" },
        .{ error.WrongConstantKind, .field, "ConstantValue", "\x00\x11" },
        .{ error.BadAttributeLength, .field, "ConstantValue", "\x00" },
        .{ null, .method, "Exceptions", "\x00\x01\x00\x04" },
        .{ error.WrongConstantKind, .method, "Exceptions", "\x00\x01\x00\x05" },
        .{ error.BadAttributeLength, .method, "Exceptions", "\x00\x02\x00\x04" },
        .{ null, .method, "MethodParameters", "\x01\x00\x00\x00\x10" },
        .{ null, .method, "MethodParameters", "\x01\xff\xff\x00\x10" },
        .{ error.BadAttributeLength, .method, "MethodParameters", "\x02\x00\x05\x00\x10" },
        .{ null, .class, "InnerClasses", "\x00\x01\x00\x02\x00\x00\x00\x05\x06\x08" },
        .{ error.BadAccessFlags, .class, "InnerClasses", "\x00\x01\x00\x02\x00\x00\x00\x05\x02\x08" },
        .{ error.WrongConstantKind, .class, "InnerClasses", "\x00\x01\x00\x02\x00\x05\x00\x05\x00\x08" },
        .{ error.BadAttributeLength, .class, "InnerClasses", "\x00\x02\x00\x02\x00\x00\x00\x05\x06\x08" },
        .{ null, .class, "EnclosingMethod", "\x00\x04\x00\x0a" },
        .{ error.WrongConstantKind, .class, "EnclosingMethod", "\x00\x04\x00\x05" },
        .{ null, .class, "NestHost", "\x00\x04" },
        .{ error.WrongConstantKind, .class, "NestHost", "\x00\x05" },
        .{ error.WrongConstantKind, .class, "NestMembers", "\x00\x01\x00\x05" },
        .{ error.WrongConstantKind, .class, "PermittedSubclasses", "\x00\x01\x00\x05" },
        // One component `count` of type int without attributes.
        .{ null, .class, "Record", "\x00\x01\x00\x15\x00\x14\x00\x00" },
        .{ error.BadFieldDescriptor, .class, "Record", "\x00\x01\x00\x15\x00\x15\x00\x00" },
        .{ error.BadAttributeLength, .class, "Record", "\x00\x01\x00\x15\x00\x14\x00\x00\x00" },
        // The code of `helper` has four bytes and three locals.
        .{ null, .code, "LineNumberTable", "\x00\x01\x00\x03\x00\x09" },
        .{ error.BadAttribute, .code, "LineNumberTable", "\x00\x01\x00\x04\x00\x09" },
        .{ error.BadAttributeLength, .code, "LineNumberTable", "\x00\x01\x00\x03\x00" },
        .{ null, .code, "LocalVariableTable", "\x00\x01\x00\x00\x00\x04\x00\x15\x00\x14\x00\x02" },
        .{ error.BadAttribute, .code, "LocalVariableTable", "\x00\x01\x00\x01\x00\x04\x00\x15\x00\x14\x00\x02" },
        .{ error.BadAttribute, .code, "LocalVariableTable", "\x00\x01\x00\x00\x00\x04\x00\x15\x00\x14\x00\x03" },
        .{ error.BadFieldDescriptor, .code, "LocalVariableTable", "\x00\x01\x00\x00\x00\x04\x00\x15\x00\x15\x00\x02" },
        // The type table holds signatures, not descriptors.
        .{ null, .code, "LocalVariableTypeTable", "\x00\x01\x00\x00\x00\x04\x00\x15\x00\x15\x00\x02" },
    };
    for (cases) |case| {
        const expected, const place, const name, const data = case;
        errdefer std.debug.print("{s} {x}\n", .{ name, data });
        var s = f.spec();
        s.constants = try std.mem.concat(a, []const u8, &.{ &base_cp, &.{try utf8Entry(a, name)} });
        const extra = [_]T.AttrSpec{.{ .name = 22, .data = data }};
        var methods = f.methods;
        s.methods = &methods;
        const body = try T.code(a, 2, 3, "\x1a\x04\x60\xac", &.{}, &extra);
        const code_attr = [_]T.AttrSpec{.{ .name = cp_code, .data = body }};
        const both = f.helper_attrs ++ extra;
        const field = [_]T.MemberSpec{.{ .access = acc.static, .name = cp_field, .descriptor = cp_int_desc, .attributes = &extra }};
        switch (place) {
            .class => s.attributes = &extra,
            .field => s.fields = &field,
            .method => methods[2].attributes = &both,
            .code => methods[2].attributes = &code_attr,
        }
        if (expected) |err| {
            try expectSpecError(err, s);
        } else {
            var diag: Diagnostic = .{};
            _ = try parseSpec(&arena, s, &diag);
        }
    }

    // A second SourceFile is refused, a second LineNumberTable is not.
    var s = f.spec();
    s.constants = &(base_cp ++ .{ T.utf8("SourceFile"), T.utf8("LineNumberTable") });
    s.attributes = &.{ .{ .name = 22, .data = "\x00\x05" }, .{ .name = 22, .data = "\x00\x05" } };
    try expectSpecError(error.DuplicateAttribute, s);
    s.attributes = &.{};
    var methods = f.methods;
    s.methods = &methods;
    const lines: T.AttrSpec = .{ .name = 23, .data = "\x00\x01\x00\x00\x00\x01" };
    const attrs = [_]T.AttrSpec{.{ .name = cp_code, .data = try T.code(a, 2, 3, "\x1a\x04\x60\xac", &.{}, &.{ lines, lines }) }};
    methods[2].attributes = &attrs;
    var diag: Diagnostic = .{};
    _ = try parseSpec(&arena, s, &diag);
}

test "the line of an instruction" {
    const Case = struct { tables: []const []const u8, pc: u16, line: ?u16 };
    for ([_]Case{
        .{ .tables = &.{}, .pc = 2, .line = null },
        .{ .tables = &.{"\x00\x00"}, .pc = 2, .line = null },
        .{ .tables = &.{"\x00\x01\x00\x03\x00\x05"}, .pc = 2, .line = null },
        // In any order the nearest one before, of equal ones the last.
        .{ .tables = &.{"\x00\x02\x00\x01\x00\x09\x00\x00\x00\x05"}, .pc = 2, .line = 9 },
        .{ .tables = &.{"\x00\x02\x00\x01\x00\x05\x00\x01\x00\x06"}, .pc = 2, .line = 6 },
        .{ .tables = &.{ "\x00\x01\x00\x01\x00\x05", "\x00\x01\x00\x01\x00\x06" }, .pc = 2, .line = 6 },
        // Of those at the instruction the first.
        .{ .tables = &.{"\x00\x02\x00\x02\x00\x05\x00\x02\x00\x06"}, .pc = 2, .line = 5 },
        .{ .tables = &.{"\x00\x01\x00\x00\x00\x00"}, .pc = 0, .line = null },
        .{ .tables = &.{"\x00\x02\x00\x00\x00\x00\x00\x01\xff\xff"}, .pc = 1, .line = 65535 },
        .{ .tables = &.{"\x00\x02\x00\x00\x00\x05\x00\x00\x00\x00"}, .pc = 1, .line = 0 },
        .{ .tables = &.{"\x00\x01\x00\x01\x00\x00"}, .pc = 1, .line = 0 },
    }) |case| {
        var attributes: [3]Attribute = undefined;
        for (case.tables, 0..) |table, i| attributes[i] = .{ .name = "LineNumberTable", .data = table, .offset = 0 };
        attributes[case.tables.len] = .{ .name = "LocalVariableTable", .data = "\x00\x01\x00\x02\x00\x07", .offset = 0 };
        const code: Code = .{ .max_stack = 0, .max_locals = 0, .code = "", .code_offset = 0, .exception_table = &.{}, .attributes = attributes[0 .. case.tables.len + 1], .stack_map_table = null };
        try std.testing.expectEqual(case.line, code.line(case.pc));
    }
}

test "docs/matrix.md lists the attributes with a check as such" {
    const all = @embedFile("matrix.md");
    var listed: std.EnumSet(Parser.Known) = .empty;
    var count: usize = 0;
    var lines = std.mem.splitScalar(u8, all[std.mem.indexOf(u8, all, "## Attributes").?..std.mem.indexOf(u8, all, "## Features").?], '\n');
    while (lines.next()) |line| {
        if (!std.mem.startsWith(u8, line, "| `")) continue;
        count += 1;
        var parts = std.mem.splitScalar(u8, line, '`');
        _ = parts.next();
        const name = parts.next().?;
        const state = parts.next().?;
        // These have a parser of their own instead of an entry in Known.
        const parsed = for ([_][]const u8{ "Code", "StackMapTable", "BootstrapMethods", "Module", "ModulePackages", "ModuleMainClass", "RuntimeVisibleAnnotations", "RuntimeVisibleParameterAnnotations", "AnnotationDefault" }) |own| {
            if (std.mem.eql(u8, own, name)) break true;
        } else false;
        const known = std.meta.stringToEnum(Parser.Known, name);
        if (known) |k| listed.insert(k);
        try t.expectEqual(!(parsed or known != null), std.mem.startsWith(u8, state, " | ignored |"));
    }
    try t.expectEqual(@as(usize, 30), count); // JVMS 17, table 4.7-A
    try t.expect(listed.eql(.full));
}

fn utf8Entry(a: Allocator, s: []const u8) ![]const u8 {
    return std.mem.concat(a, u8, &.{ &.{ 1, 0, @intCast(s.len) }, s });
}
