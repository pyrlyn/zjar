//! Writes the classes with which the library writes and reads the objects of a
//! program in streams (`ObjectOutputStream` and `ObjectInputStream`).
//!
//! A program that names those gets a class `<name>.form` for each class that is
//! `Serializable`, below library/java/io/Form.java. It says what Java finds out by
//! reflection: the version, the fields in the order of the stream, and which
//! methods of the class take part. And it does what only Java's own code can:
//! it makes an object without a constructor of the class, and uses private members.
//!
//! The library has its own fields where Java has others. serial.txt says what the
//! stream of Java has for each class of it (scripts/SerialForms.java writes that).
//! A class gets a form only if its fields and methods say the same, so nothing is
//! ever written that Java would not write. The program stops at the others.

const std = @import("std");
const Allocator = std.mem.Allocator;
const classfile = @import("classfile.zig");
const library = @import("library.zig");
const modules = @import("modules.zig");
const reflection = @import("reflection.zig");
const acc = classfile.acc;
const Op = library.Op;

pub const form = "java/io/Form";
/// The code of the library that fills objects from a stream. flow.zig keeps apart
/// what it does.
pub const filler = "java/io/Filler";
/// Has the natives that find forms, and the forms of classes in library.zig, each
/// from a method with the name of the class.
pub const forms = library.forms;

const table = @embedFile("serial.txt");

/// No class in a JAR has a dot in its name.
const suffix = ".form";
/// The method that makes the form.
pub const make = "make";
pub const make_descriptor = "()L" ++ form ++ ";";

/// The code of the library for a `Throwable`.
const failures = "java/io/Failures";
const input = "java/io/ObjectInputStream";
const output = "java/io/ObjectOutputStream";
const externalizable = "java/io/Externalizable";
const persistent_type = "[Ljava/io/ObjectStreamField;";
const io_exception = "java/io/IOException";
const write_descriptor = "(L" ++ output ++ ";)V";
const read_descriptor = "(L" ++ input ++ ";)V";
const replace_descriptor = "()Ljava/lang/Object;";

/// As in library/java/io/Form.java.
const Flag = struct {
    const externalizable = 1;
    const @"enum" = 2;
    const record = 4;
    const writes = 8;
    const reads = 16;
    const reads_no_data = 32;
    const replaces = 64;
    const resolves = 128;
    const persistent = 256;
    const constructs = 512;
    const of_library = 1024;
};

pub fn className(arena: Allocator, of: []const u8) error{OutOfMemory}![]const u8 {
    return std.mem.concat(arena, u8, &.{ of, suffix });
}

/// The method of `Forms` with the form of a class in library.zig.
pub fn ownName(arena: Allocator, of: []const u8) error{OutOfMemory}![]const u8 {
    const name = try arena.dupe(u8, of);
    for (name) |*c| if (c.* == '/' or c.* == '$') {
        c.* = '_';
    };
    return name;
}

/// The classes of the library that a program can read without a name of theirs in
/// its own code.
pub const usual = [_][]const u8{
    "java/lang/Boolean",              "java/lang/Byte",                 "java/lang/Character",     "java/lang/Short",
    "java/lang/Integer",              "java/lang/Long",                 "java/lang/Float",         "java/lang/Double",
    "java/lang/Number",               "java/lang/String",               "java/lang/Enum",          "java/math/BigDecimal",
    "java/math/BigInteger",           "java/time/Ser",                  "java/util/ArrayDeque",    "java/util/ArrayList",
    "java/util/Arrays$ArrayList",     "java/util/CollSer",              "java/util/Date",          "java/util/HashMap",
    "java/util/HashSet",              "java/util/LinkedHashMap",        "java/util/LinkedHashSet", "java/util/LinkedList",
    "java/util/TreeMap",              "java/util/TreeSet",              "java/util/UUID",          "java/util/Collections$EmptyList",
    "java/util/Collections$EmptyMap", "java/util/Collections$EmptySet",
};

/// Whether the program can use streams of objects.
pub fn uses(constant: classfile.Constant) bool {
    if (constant != .utf8) return false;
    for ([_][]const u8{ input, output, "java/io/ObjectStreamClass" }) |name| if (std.mem.indexOf(u8, constant.utf8, name) != null) return true;
    return false;
}

/// Whether this is code of the library that only fills an object from a stream.
pub fn fills(class_name: []const u8, method_name: []const u8, descriptor: []const u8) bool {
    if (std.mem.endsWith(u8, class_name, suffix)) return true;
    if (!modules.isPlatformPackage(modules.packageOf(class_name))) return false;
    return std.mem.eql(u8, class_name, library.throwable) and std.mem.eql(u8, method_name, library.refill) or
        std.mem.eql(u8, method_name, "readObject") and std.mem.eql(u8, descriptor, read_descriptor) or
        std.mem.eql(u8, method_name, "readExternal") and std.mem.eql(u8, descriptor, "(Ljava/io/ObjectInput;)V");
}

/// What serial.txt has after the name of a class.
fn known(name: []const u8) ?[]const u8 {
    var lines = std.mem.tokenizeScalar(u8, table, '\n');
    return while (lines.next()) |line| {
        if (std.mem.startsWith(u8, line, name) and line.len > name.len and line[name.len] == ' ') break line[name.len + 1 ..];
    } else null;
}

const Field = struct { field: *const classfile.Field, index: usize };

const Maker = struct {
    w: reflection.Writer,
    flags: i32 = 0,

    /// An instance method of the form.
    fn finish(m: *Maker, name: []const u8, descriptor: []const u8) !void {
        try m.w.methods.append(m.w.arena, .{ .flags = acc.public, .name = name, .descriptor = descriptor, .body = .{ .code = try m.w.ops.toOwnedSlice(m.w.arena) } });
    }

    fn object(m: *Maker) !void {
        try m.w.add(&.{ aload_1, cast(m.w.cf.thisName()) });
    }

    /// Calls a method of the class for the object, with the stream if `takes` says
    /// so.
    fn use(m: *Maker, name: []const u8, class_name: []const u8, method: []const u8, takes: ?[]const u8, returns: bool) !void {
        try m.object();
        if (takes != null) try m.w.add(&.{aload_2});
        const descriptor = if (takes) |of| try std.fmt.allocPrint(m.w.arena, "(L{s};)V", .{of}) else if (returns) replace_descriptor else "()V";
        try m.w.add(&.{ .{ .call = .{ .opcode = invokevirtual, .class = class_name, .name = method, .descriptor = descriptor } }, if (returns) areturn else @"return" });
        try m.finish(name, if (std.mem.eql(u8, name, "write"))
            "(Ljava/lang/Object;L" ++ output ++ ";)V"
        else if (std.mem.eql(u8, name, "read"))
            "(Ljava/lang/Object;L" ++ input ++ ";)V"
        else if (returns) "(Ljava/lang/Object;)Ljava/lang/Object;" else "(Ljava/lang/Object;)V");
    }

    /// Puts what an exception has there on the stack.
    fn ofThrowable(m: *Maker, name: []const u8, descriptor: []const u8) !void {
        try m.object();
        try m.w.add(&.{.{ .field = .{ .opcode = getfield, .class = library.throwable, .name = name, .descriptor = descriptor } }});
    }

    /// `get` or `set`, each with some of the fields and a call of the next one.
    fn accesses(m: *Maker, all: []const Field, comptime name: []const u8) !void {
        const sets = comptime std.mem.eql(u8, name, "set");
        const descriptor = if (sets) "(Ljava/lang/Object;ILjava/lang/Object;)V" else "(Ljava/lang/Object;I)Ljava/lang/Object;";
        const each = 8;
        var at: usize = 0;
        while (at < all.len) {
            const end = @min(all.len, at + each);
            const own = if (at == 0) name else try std.fmt.allocPrint(m.w.arena, name ++ "{d}", .{at});
            for (all[at..end], at..) |it, i| {
                const place: u8 = @intCast(i - at);
                try m.w.add(&.{iload_2});
                try m.w.number(@intCast(i));
                try m.w.add(&.{.{ .branch = .{ .opcode = if_icmpne, .to = place } }});
                try m.object();
                const of: Op = .{ .field = .{ .opcode = if (sets) putfield else getfield, .class = m.w.cf.thisName(), .name = it.field.name, .descriptor = it.field.descriptor } };
                if (sets) {
                    try m.w.add(&.{aload_3});
                    try m.w.unbox(it.field.descriptor);
                    try m.w.add(&.{ of, @"return" });
                } else {
                    try m.w.add(&.{of});
                    try m.w.box_(it.field.descriptor);
                    try m.w.add(&.{areturn});
                }
                try m.w.add(&.{.{ .target = place }});
            }
            if (end < all.len) {
                try m.w.add(&.{ aload_0, aload_1, iload_2 });
                if (sets) try m.w.add(&.{aload_3});
                try m.w.add(&.{.{ .call = .{ .opcode = invokevirtual, .class = m.w.name, .name = try std.fmt.allocPrint(m.w.arena, name ++ "{d}", .{end}), .descriptor = descriptor } }});
            } else if (!sets) try m.w.add(&.{aconst_null});
            try m.w.add(&.{if (sets) @"return" else areturn});
            try m.finish(own, descriptor);
            at = end;
        }
    }
};

fn methodOf(cf: *const classfile.ClassFile, name: []const u8, descriptor: []const u8) ?*const classfile.Method {
    return for (cf.methods) |*m| {
        if (std.mem.eql(u8, m.name, name) and std.mem.eql(u8, m.descriptor, descriptor)) break m;
    } else null;
}

/// Java takes only private ones of objects.
fn hasPrivate(cf: *const classfile.ClassFile, name: []const u8, descriptor: []const u8) bool {
    const m = methodOf(cf, name, descriptor) orelse return false;
    return m.access_flags & acc.private != 0 and m.access_flags & acc.static == 0;
}

/// The class with the method that Java takes for an object of this one.
fn inherited(world: anytype, cf: *const classfile.ClassFile, name: []const u8) ?[]const u8 {
    var at = cf;
    while (true) {
        if (methodOf(at, name, replace_descriptor)) |m| {
            if (m.access_flags & (acc.static | acc.abstract) != 0) return null;
            const own = at == cf;
            if (m.access_flags & acc.private != 0 and !own) return null;
            if (m.access_flags & (acc.public | acc.protected | acc.private) == 0 and !samePackage(at, cf)) return null;
            return at.thisName();
        }
        at = superOf(world, at) orelse return null;
    }
}

fn samePackage(a: *const classfile.ClassFile, b: *const classfile.ClassFile) bool {
    return std.mem.eql(u8, modules.packageOf(a.thisName()), modules.packageOf(b.thisName()));
}

fn superOf(world: anytype, cf: *const classfile.ClassFile) ?*const classfile.ClassFile {
    return &world.list[world.find(cf.superName() orelse return null) orelse return null].cf;
}

fn isBelow(world: anytype, cf: *const classfile.ClassFile, name: []const u8) !bool {
    const above = world.find(name) orelse return false;
    return (try world.supersOf(world.find(cf.thisName()).?)).set.isSet(above);
}

fn hasPersistent(cf: *const classfile.ClassFile) bool {
    const flags = acc.private | acc.static | acc.final;
    return for (cf.fields) |*f| {
        if (std.mem.eql(u8, f.name, "serialPersistentFields") and std.mem.eql(u8, f.descriptor, persistent_type) and f.access_flags & flags == flags) break true;
    } else false;
}

/// Whether the class of the library is in a stream as serial.txt says. Of an
/// object that is `replaced` or that writes all itself no field is there.
fn agrees(cf: *const classfile.ClassFile, line: []const u8, replaced: bool) bool {
    var words = std.mem.tokenizeScalar(u8, line, ' ');
    _ = words.next();
    var own = replaced or hasPersistent(cf);
    var fields: usize = 0;
    var methods: [4]bool = @splat(false);
    const names = [_][]const u8{ "writeObject", "readObject", "writeReplace", "readResolve" };
    while (words.next()) |word| {
        if (std.mem.eql(u8, word, "ext")) {
            own = true;
            continue;
        }
        if (word[0] == '#') {
            for (names, &methods) |name, *has| if (std.mem.eql(u8, word[1..], name)) {
                has.* = true;
            };
            continue;
        }
        fields += 1;
        const colon = std.mem.indexOfScalar(u8, word, ':').?;
        if (!own) for (cf.fields) |*f| {
            if (isInStream(f) and std.mem.eql(u8, f.name, word[0..colon]) and std.mem.eql(u8, f.descriptor, word[colon + 1 ..])) break;
        } else return false;
    }
    if (!own) {
        for (cf.fields) |*f| fields -%= @intFromBool(isInStream(f));
        if (fields != 0) return false;
    }
    for (names, methods) |name, has| {
        const ours = for (cf.methods) |*m| {
            if (std.mem.eql(u8, m.name, name)) break true;
        } else false;
        // One that Java does not have only fills what is different here.
        if (ours != has and (has or !std.mem.eql(u8, name, "readObject"))) return false;
    }
    return true;
}

fn isInStream(f: *const classfile.Field) bool {
    return f.access_flags & (acc.static | acc.transient) == 0;
}

/// The class file of `<name>.form` for a class that is `Serializable`, or null if
/// the library cannot do with it what Java does. `weak` says which of the fields
/// have no count for what they refer to.
pub fn formClass(arena: Allocator, world: anytype, index: usize, of_library: bool, modifiers: u16) !?classfile.ClassFile {
    const cf: *const classfile.ClassFile = &world.list[index].cf;
    if (cf.host != null or cf.is_proxy) return null;
    const line = if (of_library) known(cf.thisName()) else null;
    const is_enum = try isBelow(world, cf, library.enumeration);
    const is_interface = cf.access_flags & acc.interface != 0;
    const is_record = cf.superName() != null and std.mem.eql(u8, cf.superName().?, library.record);
    const is_external = try isBelow(world, cf, externalizable);
    // Its fields are not Java's.
    const is_throwable = std.mem.eql(u8, cf.thisName(), library.throwable);
    var m: Maker = .{ .w = .{ .arena = arena, .cf = cf, .name = try className(arena, cf.thisName()) } };
    const replaces = inherited(world, cf, "writeReplace");
    if (of_library) {
        m.flags |= Flag.of_library;
        if (!is_enum) if (line) |it| {
            if (!is_throwable and !agrees(cf, it, replaces != null)) return null;
        } else if (replaces == null) return null;
    }

    var fields: std.ArrayList(Field) = .empty;
    const has_persistent = is_throwable or !is_record and !is_external and hasPersistent(cf);
    if (!is_enum and !is_external and !is_throwable) for (cf.fields, 0..) |*f, i| {
        if (if (has_persistent) f.access_flags & acc.static == 0 else isInStream(f)) try fields.append(arena, .{ .field = f, .index = i });
    };
    std.mem.sort(Field, fields.items, {}, struct {
        fn lessThan(_: void, a: Field, b: Field) bool {
            const of_a = a.field.descriptor.len > 1;
            const of_b = b.field.descriptor.len > 1;
            return if (of_a != of_b) of_b else std.mem.lessThan(u8, a.field.name, b.field.name);
        }
    }.lessThan);
    var text: std.ArrayList(u8) = .empty;
    const types = try arena.alloc([]const u8, fields.items.len);
    for (fields.items, types) |it, *ty| {
        const element = std.mem.trimStart(u8, it.field.descriptor, "[");
        // Of one that the program does not have, no object can be there.
        ty.* = if (element[0] != 'L' or world.has(element[1 .. element.len - 1])) it.field.descriptor else "Ljava/lang/Object;";
        try text.print(arena, "{s} {s}{s}{s}\n", .{
            it.field.descriptor,                                                       it.field.name,
            if (it.field.access_flags & acc.transient != 0) " transient" else " kept", if (world.list[index].isWeak(it.index)) " weak" else "",
        });
    }

    if (is_enum) m.flags |= Flag.@"enum";
    if (is_record) m.flags |= Flag.record;
    if (is_external) m.flags |= Flag.externalizable;
    if (replaces) |owner| {
        m.flags |= Flag.replaces;
        try m.use("replace", owner, "writeReplace", null, true);
    }
    if (inherited(world, cf, "readResolve")) |owner| {
        m.flags |= Flag.resolves;
        try m.use("resolve", owner, "readResolve", null, true);
    }
    if (is_external) {
        for ([_][]const u8{ "write", "read" }, [_][]const u8{ "writeExternal", "readExternal" }, [_][]const u8{ "java/io/ObjectOutput", "java/io/ObjectInput" }) |name, method, takes| try m.use(name, cf.thisName(), method, takes, false);
    } else if (!is_enum and !is_record) {
        if (hasPrivate(cf, "writeObject", write_descriptor)) {
            m.flags |= Flag.writes;
            try m.use("write", cf.thisName(), "writeObject", output, false);
        }
        if (hasPrivate(cf, "readObject", read_descriptor)) {
            m.flags |= Flag.reads;
            try m.use("read", cf.thisName(), "readObject", input, false);
        }
        if (hasPrivate(cf, "readObjectNoData", "()V")) {
            m.flags |= Flag.reads_no_data;
            try m.use("readNoData", cf.thisName(), "readObjectNoData", null, false);
        }
    }
    if (is_throwable) {
        const throwable = "L" ++ library.throwable ++ ";";
        const elements = "[Ljava/lang/StackTraceElement;";
        m.flags |= Flag.writes | Flag.reads;
        try m.object();
        try m.w.add(&.{aload_2});
        for ([_]struct { []const u8, []const u8 }{
            .{ "detailMessage", "Ljava/lang/String;" }, .{ "-computed", "Z" }, .{ "cause", throwable }, .{ "-has-cause", "Z" },
        }) |f| try m.ofThrowable(f[0], f[1]);
        try m.object();
        try m.w.add(&.{.{ .call = .{ .opcode = invokestatic, .class = library.throwable, .name = "-trace", .descriptor = "(" ++ throwable ++ ")" ++ elements } }});
        try m.ofThrowable("-untraced", "Z");
        try m.object();
        try m.w.add(&.{.{ .call = .{ .opcode = invokevirtual, .class = library.throwable, .name = "getSuppressed", .descriptor = "()[" ++ throwable } }});
        try m.ofThrowable("-unsuppressing", "Z");
        try m.w.add(&.{ .{ .call = .{ .opcode = invokestatic, .class = failures, .name = "write", .descriptor = "(" ++ throwable ++ "L" ++ output ++ ";Ljava/lang/String;Z" ++ throwable ++ "Z" ++ elements ++ "Z[" ++ throwable ++ "Z)V" } }, @"return" });
        try m.finish("write", "(Ljava/lang/Object;L" ++ output ++ ";)V");
        try m.object();
        try m.w.add(&.{dup});
        try m.w.add(&.{
            aload_2,
            .{ .call = .{ .opcode = invokestatic, .class = failures, .name = "read", .descriptor = "(" ++ throwable ++ "L" ++ input ++ ";)[Ljava/lang/Object;" } },
            .{ .call = .{ .opcode = invokestatic, .class = library.throwable, .name = library.refill, .descriptor = "(" ++ throwable ++ "[Ljava/lang/Object;)V" } },
            @"return",
        });
        try m.finish("read", "(Ljava/lang/Object;L" ++ input ++ ";)V");
    }
    if (has_persistent) {
        m.flags |= Flag.persistent;
        try m.w.add(&.{ .{ .field = .{ .opcode = getstatic, .class = if (is_throwable) failures else cf.thisName(), .name = if (is_throwable) "FIELDS" else "serialPersistentFields", .descriptor = persistent_type } }, areturn });
        try m.finish("persistent", "()" ++ persistent_type);
    }

    const is_abstract = cf.access_flags & acc.abstract != 0;
    if (!is_interface and !is_enum) {
        // The first class above that is not `Serializable` starts the object.
        var above = cf;
        while (!is_external and !is_record and try isBelow(world, above, library.serializable)) above = superOf(world, above) orelse break;
        const start = methodOf(above, "<init>", "()V");
        const is_object = std.mem.eql(u8, above.thisName(), library.object);
        const allowed = is_object or start != null and if (is_external)
            start.?.access_flags & acc.public != 0
        else
            start.?.access_flags & acc.private == 0 and (start.?.access_flags & (acc.public | acc.protected) != 0 or samePackage(above, cf));
        // The library may only not have it.
        if (start == null and !is_object and !is_record and !is_abstract and world.list[world.find(above.thisName()).?].library) return null;
        if (is_record) {
            try m.w.add(&.{ .{ .class = .{ .opcode = new, .name = cf.thisName() } }, dup });
            var descriptor: std.ArrayList(u8) = .empty;
            for (cf.fields) |*f| {
                if (f.access_flags & acc.static != 0) continue;
                const at = for (fields.items, 0..) |it, i| {
                    if (it.field == f) break i;
                } else return null;
                try m.w.add(&.{aload_1});
                try m.w.number(@intCast(at));
                try m.w.add(&.{aaload});
                try m.w.unbox(f.descriptor);
                try descriptor.appendSlice(arena, f.descriptor);
            }
            const whole = try std.fmt.allocPrint(arena, "({s})V", .{descriptor.items});
            if (methodOf(cf, "<init>", whole) == null) return null;
            try m.w.add(&.{ .{ .call = .{ .opcode = invokespecial, .class = cf.thisName(), .name = "<init>", .descriptor = whole } }, areturn });
            try m.finish("record", "([Ljava/lang/Object;)Ljava/lang/Object;");
            m.flags |= Flag.constructs;
        } else if (allowed and is_abstract) {
            // The stream says so only when it has an object of the class.
            m.flags |= Flag.constructs;
        } else if (allowed) {
            try m.w.add(&.{ .{ .class = .{ .opcode = new, .name = cf.thisName() } }, dup, .{ .call = .{ .opcode = invokespecial, .class = above.thisName(), .name = "<init>", .descriptor = "()V" } }, areturn });
            try m.finish("create", replace_descriptor);
            m.flags |= Flag.constructs;
        }
    }
    try m.accesses(fields.items, "get");
    try m.accesses(fields.items, "set");
    if (types.len > 1000 or text.items.len > std.math.maxInt(u16)) return null;
    if (types.len != 0) {
        try m.w.classes(types);
        try m.w.add(&.{areturn});
        try m.finish("types", "()[Ljava/lang/Class;");
    }

    const version = if (line) |it| it[0 .. std.mem.indexOfScalar(u8, it, ' ') orelse it.len] else if (of_library or is_enum) "0" else for (cf.fields) |*f| {
        // Java takes any number that is one constant for all objects.
        if (std.mem.eql(u8, f.name, "serialVersionUID") and f.access_flags & (acc.static | acc.final) == acc.static | acc.final and std.mem.indexOfScalar(u8, "BCSIJ", f.descriptor[0]) != null) {
            try m.w.add(&.{.{ .field = .{ .opcode = getstatic, .class = cf.thisName(), .name = f.name, .descriptor = f.descriptor } }});
            if (f.descriptor[0] != 'J') try m.w.add(&.{i2l});
            try m.w.add(&.{lreturn});
            try m.finish("uid", "()J");
            break "0";
        }
    } else if (is_record) "0" else try std.fmt.allocPrint(arena, "{d}", .{try versionOf(arena, cf, if (is_interface) modifiers | acc.interface else modifiers)});

    // The constructor.
    try m.w.add(&.{ aload_0, .{ .number = .{ .integer = m.flags } }, .{ .string = version }, .{ .string = text.items }, .{ .call = .{ .opcode = invokespecial, .class = form, .name = "<init>", .descriptor = "(ILjava/lang/String;Ljava/lang/String;)V" } }, @"return" });
    try m.finish("<init>", "()V");
    try m.w.add(&.{ .{ .class = .{ .opcode = new, .name = m.w.name } }, dup, .{ .call = .{ .opcode = invokespecial, .class = m.w.name, .name = "<init>", .descriptor = "()V" } }, areturn });
    try m.w.finish(make, make_descriptor);
    var out = try library.classOf(arena, .{ .name = m.w.name, .super = form, .flags = acc.super | acc.final | acc.synthetic, .methods = m.w.methods.items, .max_stack = 264 });
    out.host = cf.thisName();
    out.is_trusted = true;
    return out;
}

/// The version of a class that does not say one: the start of the SHA-1 of what
/// others can see of it (Java Object Serialization Specification, 4.6).
fn versionOf(arena: Allocator, cf: *const classfile.ClassFile, modifiers: u16) !i64 {
    var out: std.ArrayList(u8) = .empty;
    const Put = struct {
        fn text(gpa: Allocator, to: *std.ArrayList(u8), it: []const u8, from: u8, by: u8) !void {
            try to.appendSlice(gpa, &.{ @intCast(it.len >> 8), @truncate(it.len) });
            const start = to.items.len;
            try to.appendSlice(gpa, it);
            std.mem.replaceScalar(u8, to.items[start..], from, by);
        }
        fn int(gpa: Allocator, to: *std.ArrayList(u8), it: u16) !void {
            try to.appendSlice(gpa, &.{ 0, 0, @intCast(it >> 8), @truncate(it) });
        }
        fn less(_: void, a: []const u8, b: []const u8) bool {
            return std.mem.lessThan(u8, a, b);
        }
        fn fieldLess(_: void, a: *const classfile.Field, b: *const classfile.Field) bool {
            return std.mem.lessThan(u8, a.name, b.name);
        }
        fn methodLess(_: void, a: *const classfile.Method, b: *const classfile.Method) bool {
            return switch (std.mem.order(u8, a.name, b.name)) {
                .eq => std.mem.lessThan(u8, a.descriptor, b.descriptor),
                else => |order| order == .lt,
            };
        }
    };
    var constructors: std.ArrayList(*const classfile.Method) = .empty;
    var methods: std.ArrayList(*const classfile.Method) = .empty;
    var starts = false;
    var declares = false;
    for (cf.methods) |*m| {
        if (std.mem.eql(u8, m.name, "<clinit>")) {
            starts = true;
            continue;
        }
        const constructs = std.mem.eql(u8, m.name, "<init>");
        if (!constructs) declares = true;
        if (m.access_flags & acc.private == 0) try (if (constructs) &constructors else &methods).append(arena, m);
    }
    var shown = modifiers & (acc.public | acc.final | acc.interface | acc.abstract);
    if (shown & acc.interface != 0) shown = if (declares) shown | acc.abstract else shown & ~@as(u16, acc.abstract);
    try Put.text(arena, &out, cf.thisName(), '/', '.');
    try Put.int(arena, &out, shown);
    const interfaces = try arena.alloc([]const u8, cf.interfaces.len);
    for (interfaces, cf.interfaces) |*name, at| {
        const dotted = try arena.dupe(u8, cf.className(at));
        std.mem.replaceScalar(u8, dotted, '/', '.');
        name.* = dotted;
    }
    std.mem.sort([]const u8, interfaces, {}, Put.less);
    for (interfaces) |name| try Put.text(arena, &out, name, '/', '.');
    const of_field = acc.public | acc.private | acc.protected | acc.static | acc.final | acc.volatile_ | acc.transient;
    const fields = try arena.alloc(*const classfile.Field, cf.fields.len);
    for (fields, cf.fields) |*to, *f| to.* = f;
    std.mem.sort(*const classfile.Field, fields, {}, Put.fieldLess);
    for (fields) |f| {
        if (f.access_flags & acc.private != 0 and f.access_flags & (acc.static | acc.transient) != 0) continue;
        try Put.text(arena, &out, f.name, 0, 0);
        try Put.int(arena, &out, f.access_flags & of_field);
        try Put.text(arena, &out, f.descriptor, 0, 0);
    }
    if (starts) {
        try Put.text(arena, &out, "<clinit>", 0, 0);
        try Put.int(arena, &out, acc.static);
        try Put.text(arena, &out, "()V", 0, 0);
    }
    const of_method = acc.public | acc.private | acc.protected | acc.static | acc.final | acc.synchronized | acc.native | acc.abstract | acc.strict;
    for ([_]std.ArrayList(*const classfile.Method){ constructors, methods }) |all| {
        std.mem.sort(*const classfile.Method, all.items, {}, Put.methodLess);
        for (all.items) |m| {
            try Put.text(arena, &out, m.name, 0, 0);
            try Put.int(arena, &out, m.access_flags & of_method);
            try Put.text(arena, &out, m.descriptor, '/', '.');
        }
    }
    var hash: [std.crypto.hash.Sha1.digest_length]u8 = undefined;
    std.crypto.hash.Sha1.hash(out.items, &hash, .{});
    return std.mem.readInt(i64, hash[0..8], .little);
}

fn cast(class: []const u8) Op {
    return .{ .class = .{ .opcode = 0xc0, .name = class } };
}

const if_icmpne = 0xa0;
const getstatic = 0xb2;
const getfield = 0xb4;
const invokestatic = 0xb8;
const putfield = 0xb5;
const invokevirtual = 0xb6;
const invokespecial = 0xb7;
const new = 0xbb;

const aconst_null: Op = .{ .byte = 0x01 };
const iload_2: Op = .{ .byte = 0x1c };
const aload_0: Op = .{ .byte = 0x2a };
const aload_1: Op = .{ .byte = 0x2b };
const aload_2: Op = .{ .byte = 0x2c };
const aload_3: Op = .{ .byte = 0x2d };
const aaload: Op = .{ .byte = 0x32 };
const dup: Op = .{ .byte = 0x59 };
const i2l: Op = .{ .byte = 0x85 };
const lreturn: Op = .{ .byte = 0xad };
const areturn: Op = .{ .byte = 0xb0 };
const @"return": Op = .{ .byte = 0xb1 };
