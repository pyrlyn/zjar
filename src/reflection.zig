//! Finds what the program has for `java.lang.reflect`. The JVM reads the class
//! files while the program runs. Here each class gets another one with methods
//! that make its `Field`, `Method` and `Constructor` objects, and one method
//! for each member that uses it. program.zig adds those of the classes whose
//! `Class` object the program can get.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const classfile = @import("classfile.zig");
const dynamic = @import("dynamic.zig");
const library = @import("library.zig");
const modules = @import("modules.zig");
const acc = classfile.acc;
const Op = library.Op;

const package = "java/lang/reflect/";
/// llvm_emit.zig writes its methods in `library.Written`.
pub const members = library.members;
/// Its methods know the names of classes. In the library it finds nothing.
pub const names = package ++ "Names";

/// No class in a JAR has a dot in its name.
const suffix = ".members";

pub fn className(arena: Allocator, of: []const u8) error{OutOfMemory}![]const u8 {
    return std.mem.concat(arena, u8, &.{ of, suffix });
}

/// The methods that `Members` asks for the arrays.
pub const lists = [_][]const u8{ "fields", "methods", "constructors" };

/// What `Members` asks for with a number: each answer is what a method without
/// parameters returns, whose name is the first letter and the number.
pub const answers = [_][]const u8{ "annotations", "signature", "nested" };
const answer_descriptor = "()Ljava/lang/Object;";
/// The numbers for `annotations` and `signature`: as for `Members.call` for the
/// declaration of a member, and these.
const of_class = -1;
const parameter_annotations = 1 << 20;
const default_value = 2 << 20;
const component_annotations = 3 << 20;
/// For `signature`: its class is one of library.zig, which says nothing about
/// the members.
const built_in = 4 << 20;
/// The numbers for `nested`.
const declared_classes = 0;
const enclosing_method = 1;
const permitted_classes = 2;

/// The generic signatures of the classes in library.zig.
const signatures = @embedFile("signatures.txt");

/// The method that makes an object of the proxy class for these interfaces, of
/// which this class is the first one.
pub const makes_proxy = "proxy";
const makes_proxy_descriptor = "([Ljava/lang/Class;L" ++ handler ++ ";)Ljava/lang/Object;";
const handler = package ++ "InvocationHandler";
const proxy = package ++ "Proxy";
const annotation = "java/lang/annotation/Annotation";
const support = package ++ "Annotations";

/// Whether a class with this constant can ask for members or for a class with
/// a name.
pub fn uses(constant: classfile.Constant) bool {
    if (constant != .utf8) return false;
    const text = constant.utf8;
    for ([_][]const u8{
        "newInstance",          "getRecordComponents",   "isAnnotationPresent",    "getAnnotation",                "getAnnotations",
        "getAnnotationsByType", "getDeclaredAnnotation", "getDeclaredAnnotations", "getDeclaredAnnotationsByType", "getClasses",
        "getDeclaredClasses",   "toGenericString",       "newUpdater",             "getPackage",                   retain_classes,
    }) |name| if (std.mem.eql(u8, text, name)) return true;
    if (usesNames(constant) or usesLookup(constant)) return true;
    for ([_][]const u8{ package ++ "Modifier", package ++ "InvocationTargetException" }) |name| if (std.mem.eql(u8, text, name)) return false;
    return std.mem.indexOf(u8, text, package) != null;
}

/// The option of `StackWalker` with which each method of the program has its class.
const retain_classes = "RETAIN_CLASS_REFERENCE";

/// What `MethodHandles.lookup` and `publicLookup` return. Each lambda has the
/// class in its bootstrap method.
/// It makes proxies for interfaces and asks for their methods.
const handle_proxies = "java/lang/invoke/MethodHandleProxies";
const lambda_factory = "java/lang/invoke/LambdaMetafactory";

/// What the classes that `dynamic.zig` writes for instructions use.
const late_constant = "java/lang/invoke/LateConstant";

fn usesLookup(constant: classfile.Constant) bool {
    return constant == .utf8 and (std.mem.eql(u8, constant.utf8, "()Ljava/lang/invoke/MethodHandles$Lookup;") or std.mem.eql(u8, constant.utf8, handle_proxies) or std.mem.eql(u8, constant.utf8, late_constant));
}

/// Whether the program calls methods of other classes as `super` does.
pub fn usesSpecial(constant: classfile.Constant) bool {
    if (constant != .utf8) return false;
    return for ([_][]const u8{ "findSpecial", "unreflectSpecial", "invokeDefault", "linkSpecial", handle_proxies }) |name| {
        if (std.mem.eql(u8, constant.utf8, name)) break true;
    } else false;
}

/// What Linked.java adds to the number of a method for such a call.
const special = 1 << 16;

pub fn usesClasses(constant: classfile.Constant) bool {
    return constant == .utf8 and std.mem.eql(u8, constant.utf8, retain_classes);
}

pub fn usesPackages(constant: classfile.Constant) bool {
    return constant == .utf8 and std.mem.eql(u8, constant.utf8, "getPackage");
}

pub fn usesNames(constant: classfile.Constant) bool {
    if (constant != .utf8) return false;
    return for ([_][]const u8{ "forName", "loadClass", "findClass", "fromMethodDescriptorString" }) |name| {
        if (std.mem.eql(u8, constant.utf8, name)) break true;
    } else false;
}

/// Classes of Java whose public members are all here.
const whole = [_][]const u8{
    library.object,
    library.record,
    "java/io/Closeable",
    "java/io/Serializable",
    "java/lang/AutoCloseable",
    "java/lang/Cloneable",
    "java/lang/Comparable",
    "java/lang/Iterable",
    "java/lang/Runnable",
    "java/util/concurrent/Callable",
    "java/util/function/BiConsumer",
    "java/util/function/BiFunction",
    "java/util/function/BinaryOperator",
    "java/util/function/Consumer",
    "java/util/function/Function",
    "java/util/function/Predicate",
    "java/util/function/Supplier",
    "java/util/function/UnaryOperator",
};

/// What methods in library.zig throw in Java.
const thrown = [_][3][]const u8{
    .{ "java/io/Closeable", "close", "Ljava/io/IOException;" },
    .{ "java/lang/AutoCloseable", "close", "Ljava/lang/Exception;" },
};

fn isWhole(name: []const u8) bool {
    return for (whole) |it| {
        if (std.mem.eql(u8, it, name)) break true;
    } else false;
}

/// What the program names in its constants. A member of a class of Java is there
/// only if the program has its name and the types of its parameters.
pub const Named = struct {
    strings: std.StringHashMapUnmanaged(void) = .empty,
    types: std.StringHashMapUnmanaged(void) = .empty,

    pub fn add(n: *Named, arena: Allocator, cf: *const classfile.ClassFile) !void {
        for (cf.constants) |constant| switch (constant) {
            .string => |at| try n.strings.put(arena, cf.utf8(at), {}),
            .class => |at| try n.types.put(arena, cf.utf8(at), {}),
            else => {},
        };
    }

    fn hasParameters(n: *const Named, descriptor: []const u8) bool {
        var it: Types = .{ .rest = descriptor[1..] };
        while (it.next()) |of| {
            const element = std.mem.trimStart(u8, of, "[");
            if (classOf(element)) |name| if (!n.types.contains(of) and !n.types.contains(name)) return false;
        }
        return true;
    }
};

/// The types of the parameters of a method, and then of its result.
const Types = struct {
    rest: []const u8,

    fn next(it: *Types) ?[]const u8 {
        if (it.rest[0] == ')') return null;
        return it.take();
    }

    fn take(it: *Types) []const u8 {
        var end: usize = 0;
        while (it.rest[end] == '[') end += 1;
        end = if (it.rest[end] == 'L') std.mem.indexOfScalarPos(u8, it.rest, end, ';').? + 1 else end + 1;
        defer it.rest = it.rest[end..];
        return it.rest[0..end];
    }
};

/// The class or array of a descriptor. Null for a primitive type.
fn classOf(descriptor: []const u8) ?[]const u8 {
    return switch (descriptor[0]) {
        'L' => descriptor[1 .. descriptor.len - 1],
        '[' => descriptor,
        else => null,
    };
}

const Box = struct { type: u8, name: []const u8, unbox: []const u8 };
const boxes = [_]Box{
    .{ .type = 'Z', .name = "java/lang/Boolean", .unbox = "booleanValue" },
    .{ .type = 'B', .name = "java/lang/Byte", .unbox = "byteValue" },
    .{ .type = 'C', .name = "java/lang/Character", .unbox = "charValue" },
    .{ .type = 'S', .name = "java/lang/Short", .unbox = "shortValue" },
    .{ .type = 'I', .name = "java/lang/Integer", .unbox = "intValue" },
    .{ .type = 'J', .name = "java/lang/Long", .unbox = "longValue" },
    .{ .type = 'F', .name = "java/lang/Float", .unbox = "floatValue" },
    .{ .type = 'D', .name = "java/lang/Double", .unbox = "doubleValue" },
    .{ .type = 'V', .name = "java/lang/Void", .unbox = "" },
};

fn boxOf(descriptor: []const u8) ?Box {
    return for (boxes) |box| {
        if (box.type == descriptor[0]) break box;
    } else null;
}

/// The number of a member for `Members.call`: a method has its index, and a
/// field -2 minus its index.
fn fieldNumber(index: usize) i16 {
    return -2 - @as(i16, @intCast(index));
}

pub const access_descriptor = "(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;";

/// The number of a member if this is the method that uses it.
pub fn accessNumber(method: *const classfile.Method) ?i32 {
    if (!std.mem.eql(u8, method.descriptor, access_descriptor)) return null;
    return std.fmt.parseInt(i32, method.name, 10) catch null;
}

/// The number of an answer if this is the method that gives it.
pub fn answerNumber(method: *const classfile.Method, kind: usize) ?i32 {
    if (!std.mem.eql(u8, method.descriptor, answer_descriptor) or method.name[0] != answers[kind][0]) return null;
    return std.fmt.parseInt(i32, method.name[1..], 10) catch null;
}

/// Reads an attribute that the parser has not checked.
const Reader = struct {
    cf: *const classfile.ClassFile,
    data: []const u8,
    at: usize = 0,

    fn int(r: *Reader, comptime T: type) !T {
        const size = @divExact(@bitSizeOf(T), 8);
        if (r.data.len - r.at < size) return error.BadAttribute;
        defer r.at += size;
        return std.mem.readInt(T, r.data[r.at..][0..size], .big);
    }

    fn constant(r: *Reader) !classfile.Constant {
        const at = try r.int(u16);
        return if (at < r.cf.constants.len) r.cf.constants[at] else error.BadAttribute;
    }

    fn text(r: *Reader) ![]const u8 {
        const it = try r.constant();
        return if (it == .utf8) it.utf8 else error.BadAttribute;
    }

    /// The name of the class that a descriptor names.
    fn class(r: *Reader) ![]const u8 {
        const it = try r.text();
        return if (it.len > 2 and it[0] == 'L' and classfile.isFieldDescriptor(it)) it[1 .. it.len - 1] else error.BadAttribute;
    }

    fn skipAnnotation(r: *Reader) error{BadAttribute}!void {
        _ = try r.class();
        for (0..try r.int(u16)) |_| {
            _ = try r.text();
            try r.skipValue();
        }
    }

    fn skipValue(r: *Reader) error{BadAttribute}!void {
        switch (try r.int(u8)) {
            'e' => {
                _ = try r.int(u32);
            },
            '@' => try r.skipAnnotation(),
            '[' => for (0..try r.int(u16)) |_| try r.skipValue(),
            else => {
                _ = try r.int(u16);
            },
        }
    }
};

/// Calls `see(context, name)` for each class that a program can get from the
/// annotations and the generic types in these attributes.
pub fn namedIn(cf: *const classfile.ClassFile, attributes: []const classfile.Attribute, context: anytype) !void {
    for (attributes) |a| {
        var r: Reader = .{ .cf = cf, .data = a.data };
        if (std.mem.eql(u8, a.name, "RuntimeVisibleAnnotations")) {
            seeAnnotations(&r, context) catch |err| if (err != error.BadAttribute) return err;
        } else if (std.mem.eql(u8, a.name, "RuntimeVisibleParameterAnnotations")) {
            const count = r.int(u8) catch continue;
            for (0..count) |_| seeAnnotations(&r, context) catch |err| if (err == error.BadAttribute) break else return err;
        } else if (std.mem.eql(u8, a.name, "AnnotationDefault")) {
            seeValue(&r, context) catch |err| if (err != error.BadAttribute) return err;
        } else if (std.mem.eql(u8, a.name, "Signature")) {
            const text = r.text() catch continue;
            for (try Signature.classes(context.arena, text)) |name| {
                const element = std.mem.trimStart(u8, name, "[");
                if (element.len == name.len) try context.see(name) else if (element[0] == 'L') try context.see(element[1 .. element.len - 1]);
            }
        } else if (std.mem.eql(u8, a.name, "Record")) {
            for (0..r.int(u16) catch 0) |_| {
                _ = r.int(u32) catch break;
                try namedIn(cf, componentAttributes(context.arena, &r) catch |err| if (err == error.OutOfMemory) return err else break, context);
            }
        } else if (std.mem.eql(u8, a.name, "InnerClasses") and !std.mem.eql(u8, cf.thisName(), "module-info")) {
            for (0..r.int(u16) catch 0) |_| if (try declaredBy(&r)) |name| try context.see(name);
        }
    }
}

fn seeAnnotations(r: *Reader, context: anytype) (error{ BadAttribute, OutOfMemory })!void {
    for (0..try r.int(u16)) |_| try seeAnnotation(r, context);
}

fn seeAnnotation(r: *Reader, context: anytype) (error{ BadAttribute, OutOfMemory })!void {
    try context.see(try r.class());
    for (0..try r.int(u16)) |_| {
        _ = try r.text();
        try seeValue(r, context);
    }
}

fn seeValue(r: *Reader, context: anytype) (error{ BadAttribute, OutOfMemory })!void {
    switch (try r.int(u8)) {
        'e' => {
            try context.see(try r.class());
            _ = try r.text();
        },
        'c' => {
            const element = std.mem.trimStart(u8, try r.text(), "[");
            if (element.len > 2 and element[0] == 'L') try context.see(element[1 .. element.len - 1]);
        },
        '@' => try seeAnnotation(r, context),
        '[' => for (0..try r.int(u16)) |_| try seeValue(r, context),
        else => {
            _ = try r.int(u16);
        },
    }
}

/// The attributes of a component of a record.
fn componentAttributes(arena: Allocator, r: *Reader) ![]const classfile.Attribute {
    const all = try arena.alloc(classfile.Attribute, try r.int(u16));
    for (all) |*a| {
        const name = try r.text();
        const size = try r.int(u32);
        if (size > r.data.len - r.at) return error.BadAttribute;
        a.* = .{ .name = name, .data = r.data[r.at..][0..size], .offset = 0 };
        r.at += size;
    }
    return all;
}

/// The class of an entry of `InnerClasses`, if the class of the file declares it.
fn declaredBy(r: *Reader) error{}!?[]const u8 {
    const inner = r.constant() catch return null;
    const outer = r.constant() catch return null;
    const has_name = r.int(u16) catch return null;
    _ = r.int(u16) catch return null;
    if (inner != .class or outer != .class or has_name == 0 or !std.mem.eql(u8, r.cf.utf8(outer.class), r.cf.thisName())) return null;
    return r.cf.utf8(inner.class);
}

/// Reads the classes that a signature names (JVMS 4.7.9.1), in the order of its
/// text. `A<...>.B` names `A` and then `A$B`. An array without type arguments
/// is one name too. GenericTypes.java has the same order.
const Signature = struct {
    arena: Allocator,
    rest: []const u8,
    names: std.ArrayList([]const u8) = .empty,
    depth: usize = 0,

    const Error = error{ BadSignature, OutOfMemory };

    /// If the signature is wrong, only those before the mistake: Java says so
    /// when a program asks.
    fn classes(arena: Allocator, text: []const u8) error{OutOfMemory}![]const []const u8 {
        var it: Signature = .{ .arena = arena, .rest = text };
        it.all() catch |err| if (err == error.OutOfMemory) return error.OutOfMemory;
        return it.names.items;
    }

    fn all(it: *Signature) Error!void {
        if (it.skips('<')) while (!it.skips('>')) {
            const end = std.mem.indexOfScalar(u8, it.rest, ':') orelse return error.BadSignature;
            it.rest = it.rest[end + 1 ..];
            if (it.rest.len != 0 and it.rest[0] != ':') try it.one();
            while (it.skips(':')) try it.one();
        };
        while (it.rest.len != 0) if (!it.skips('(') and !it.skips(')') and !it.skips('^')) try it.one();
    }

    fn skips(it: *Signature, c: u8) bool {
        if (it.rest.len == 0 or it.rest[0] != c) return false;
        it.rest = it.rest[1..];
        return true;
    }

    fn one(it: *Signature) Error!void {
        if (it.rest.len == 0 or it.depth == 255) return error.BadSignature;
        it.depth += 1;
        defer it.depth -= 1;
        const c = it.rest[0];
        if (c == '[') {
            const element = std.mem.trimStart(u8, it.rest, "[");
            const start = it.rest.len - element.len;
            const end = if (element.len == 0) return error.BadSignature else if (element[0] != 'L') 1 else (std.mem.indexOfAny(u8, element, "<;.") orelse return error.BadSignature) + 1;
            if (element[0] != 'T' and element[0] != 'V' and (element[0] != 'L' or element[end - 1] == ';')) {
                try it.names.append(it.arena, it.rest[0 .. start + end]);
                it.rest = element[end..];
                return;
            }
        }
        it.rest = it.rest[1..];
        switch (c) {
            'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z', 'V' => {},
            '[' => try it.one(),
            'T' => it.rest = it.rest[(std.mem.indexOfScalar(u8, it.rest, ';') orelse return error.BadSignature) + 1 ..],
            'L' => try it.class(),
            else => return error.BadSignature,
        }
    }

    fn class(it: *Signature) Error!void {
        var name: []const u8 = "";
        while (true) {
            const end = std.mem.indexOfAny(u8, it.rest, "<;.") orelse return error.BadSignature;
            name = try std.mem.concat(it.arena, u8, &.{ name, if (name.len == 0) "" else "$", it.rest[0..end] });
            const after = it.rest[end];
            it.rest = it.rest[end + 1 ..];
            // `A.B` without arguments of `A` is `A$B`.
            if (after == '.') continue;
            try it.names.append(it.arena, name);
            if (after == ';') return;
            while (!it.skips('>')) {
                if (it.skips('*')) continue;
                if (!it.skips('+')) _ = it.skips('-');
                try it.one();
            }
            if (it.skips(';')) return;
            if (!it.skips('.')) return error.BadSignature;
        }
    }
};

/// The proxy classes of a program. The JVM makes them while it runs, for any
/// interfaces.
pub const Proxies = struct {
    arena: Allocator,
    list: std.ArrayList(Proxy) = .empty,
    known: std.StringHashMapUnmanaged(void) = .empty,
    /// The interfaces of all of them, and those above.
    interfaces: std.StringHashMapUnmanaged(void) = .empty,
    /// Whether the methods of those interfaces are in the lists of their classes.
    is_listed: bool = false,

    pub const Proxy = struct { name: []const u8, interfaces: []const []const u8 };

    /// Whether the class can ask for others than those of annotations.
    pub fn isUsed(p: *Proxies, cf: *const classfile.ClassFile) error{OutOfMemory}!bool {
        var is_used = false;
        for (cf.constants) |constant| {
            if (constant != .class) continue;
            const name = cf.utf8(constant.class);
            if (std.mem.eql(u8, name, handle_proxies) or std.mem.eql(u8, name, lambda_factory) and try p.callsFactory(cf)) p.is_listed = true;
            if (p.is_listed or std.mem.eql(u8, name, proxy)) is_used = true;
        }
        return is_used;
    }

    /// Whether the code itself does, and not only the lambdas of `javac`.
    fn callsFactory(p: *Proxies, cf: *const classfile.ClassFile) error{OutOfMemory}!bool {
        if (cf.is_trusted) return true;
        for (cf.methods) |*m| {
            const code = m.code orelse continue;
            var spot: bytecode.Spot = .{};
            const raw, _ = bytecode.decode(p.arena, code.code, code.code_offset, cf.major < 50, &spot) catch |err| if (err == error.OutOfMemory) return error.OutOfMemory else continue;
            for (raw) |in| {
                const name = loaded(cf, code.code, in) orelse name: {
                    if (in.op != invokestatic) continue;
                    const index = std.mem.readInt(u16, code.code[in.at + 1 ..][0..2], .big);
                    if (index >= cf.constants.len or cf.constants[index] != .methodref) continue;
                    break :name cf.className(cf.constants[index].methodref.class);
                };
                if (std.mem.eql(u8, name, lambda_factory)) return true;
            }
        }
        return false;
    }

    /// Adds one for each interface that the class names as a constant, for each
    /// array of such constants, and for all that the class itself implements.
    pub fn addFrom(p: *Proxies, world: anytype, cf: *const classfile.ClassFile) !void {
        if (cf.access_flags & acc.interface != 0) try p.add(world, &.{cf.thisName()});
        const own = try p.arena.alloc([]const u8, cf.interfaces.len);
        for (cf.interfaces, own) |index, *name| name.* = cf.className(index);
        try p.add(world, own);
        for (cf.methods) |*m| {
            const code = m.code orelse continue;
            var spot: bytecode.Spot = .{};
            // The verifier says what is wrong with it.
            const raw, _ = bytecode.decode(p.arena, code.code, code.code_offset, cf.major < 50, &spot) catch |err| if (err == error.OutOfMemory) return error.OutOfMemory else continue;
            var held: std.ArrayList([]const u8) = .empty;
            var i: usize = 0;
            while (i < raw.len) : (i += 1) {
                if (loaded(cf, code.code, raw[i])) |name| try p.add(world, &.{name});
                if (raw[i].op != anewarray or !std.mem.eql(u8, cf.className(std.mem.readInt(u16, code.code[raw[i].at + 1 ..][0..2], .big)), library.class)) continue;
                held.clearRetainingCapacity();
                while (i + 4 < raw.len and raw[i + 1].op == dup.byte and raw[i + 4].op == aastore.byte) : (i += 4) try held.append(p.arena, loaded(cf, code.code, raw[i + 3]) orelse break);
                try p.add(world, try p.arena.dupe([]const u8, held.items));
            }
        }
    }

    /// The class that an instruction loads as a constant.
    fn loaded(cf: *const classfile.ClassFile, code: []const u8, in: bytecode.Raw) ?[]const u8 {
        const index = switch (in.op) {
            0x12 => code[in.at + 1],
            ldc_w => std.mem.readInt(u16, code[in.at + 1 ..][0..2], .big),
            else => return null,
        };
        return if (index < cf.constants.len and cf.constants[index] == .class) cf.className(index) else null;
    }

    /// Adds nothing if Java makes none, or if the program does not have all.
    pub fn add(p: *Proxies, world: anytype, names_of: []const []const u8) !void {
        if (names_of.len == 0) return;
        var package_of: ?[]const u8 = null;
        for (names_of, 0..) |name, i| {
            const cf = &world.list[world.find(name) orelse return].cf;
            if (cf.access_flags & acc.interface == 0) return;
            for (names_of[0..i]) |other| if (std.mem.eql(u8, name, other)) return;
            if (cf.access_flags & acc.public != 0) continue;
            const its = name[0..(std.mem.lastIndexOfScalar(u8, name, '/') orelse 0)];
            if (package_of) |other| if (!std.mem.eql(u8, its, other)) return;
            package_of = its;
        }
        const key = try std.mem.join(p.arena, " ", names_of);
        if ((try p.known.getOrPut(p.arena, key)).found_existing) return;
        for (names_of) |name| try p.addInterface(world, name);
        // As Java names them, but it counts those that the program has made.
        const in = package_of orelse "jdk/proxy1";
        try p.list.append(p.arena, .{
            .name = try std.fmt.allocPrint(p.arena, "{s}{s}$Proxy{d}", .{ in, if (in.len == 0) "" else "/", p.list.items.len }),
            .interfaces = try p.arena.dupe([]const u8, names_of),
        });
    }

    fn addInterface(p: *Proxies, world: anytype, name: []const u8) !void {
        if ((try p.interfaces.getOrPut(p.arena, name)).found_existing) return;
        const cf = &world.list[world.find(name) orelse return].cf;
        for (cf.interfaces) |index| try p.addInterface(world, cf.className(index));
    }
};

/// Writes a proxy class: each method of the interfaces, and the three of
/// `Object`, gives itself to the handler.
const ProxyWriter = struct {
    w: Writer,
    fields: std.ArrayList(classfile.Field) = .empty,
    /// Of `<clinit>`.
    start: std.ArrayList(Op) = .empty,
    known: std.StringHashMapUnmanaged(void) = .empty,
    seen: std.StringHashMapUnmanaged(void) = .empty,

    /// Those of an interface and of the ones above it. The first of two that are
    /// the same is the one that the handler gets.
    fn interface(p: *ProxyWriter, world: anytype, name: []const u8) (error{ OutOfMemory, BadAttribute, NoType })!void {
        if ((try p.seen.getOrPut(p.w.arena, name)).found_existing) return;
        const cf = &world.list[world.find(name) orelse return error.NoType].cf;
        for (cf.methods, 0..) |*m, i| {
            if (m.access_flags & (acc.static | acc.private) != 0 or m.name[0] == '-' or m.name[0] == '<') continue;
            try p.method(world, cf, m, i);
        }
        for (cf.interfaces) |index| if (std.mem.indexOfScalar(u8, cf.className(index), '-') == null) try p.interface(world, cf.className(index));
    }

    fn method(p: *ProxyWriter, world: anytype, cf: *const classfile.ClassFile, m: *const classfile.Method, index: usize) !void {
        const w = &p.w;
        if ((try p.known.getOrPut(w.arena, try std.mem.concat(w.arena, u8, &.{ m.name, m.descriptor }))).found_existing) return;
        if (!hasTypes(world, m.descriptor)) return error.NoType;
        const as = try shown(w.arena, cf, m, world.list[world.find(cf.thisName()).?].library);
        const holder: Op = .{ .field = .{ .opcode = getstatic, .name = try std.fmt.allocPrint(w.arena, "m{d}", .{p.fields.items.len}), .descriptor = method_type } };
        try p.start.appendSlice(w.arena, &.{
            call(try className(w.arena, cf.thisName()), try makerName(w.arena, "methods", shownFor(cf, index)), "()" ++ method_type),
            .{ .field = .{ .opcode = putstatic, .name = holder.field.name, .descriptor = method_type } },
        });
        try p.fields.append(w.arena, .{ .access_flags = acc.private | acc.static | acc.final, .name = holder.field.name, .descriptor = method_type, .attributes = &.{} });

        var types: std.ArrayList([]const u8) = .empty;
        var it: Types = .{ .rest = m.descriptor[1..] };
        while (it.next()) |descriptor| try types.append(w.arena, descriptor);
        const result = it.rest[1..];
        try w.add(&.{ .{ .target = 0 }, aload_0, .{ .field = .{ .opcode = getfield, .class = proxy, .name = "h", .descriptor = "L" ++ handler ++ ";" } }, aload_0, holder });
        if (types.items.len == 0) try w.add(&.{aconst_null}) else {
            try w.number(@intCast(types.items.len));
            try w.add(&.{.{ .class = .{ .opcode = anewarray, .name = library.object } }});
        }
        var slot: u8 = 1;
        for (types.items, 0..) |descriptor, i| {
            try w.add(&.{dup});
            try w.number(@intCast(i));
            try w.add(&.{.{ .local = .{ .opcode = 0x15 + kindOf(descriptor), .slot = slot } }});
            slot +|= if (descriptor[0] == 'J' or descriptor[0] == 'D') 2 else 1;
            try w.box_(descriptor);
            try w.add(&.{aastore});
        }
        try w.add(&.{.{ .interface = .{ .class = handler, .name = "invoke", .descriptor = "(Ljava/lang/Object;" ++ method_type ++ "[Ljava/lang/Object;)Ljava/lang/Object;" } }});
        if (result[0] == 'V') try w.add(&.{ .{ .byte = 0x57 }, .{ .byte = 0xb1 } }) else {
            try w.unbox(result);
            try w.add(&.{.{ .byte = 0xac + kindOf(result) }});
        }
        const throws_all = for (as.exceptions) |descriptor| {
            if (std.mem.eql(u8, classOf(descriptor).?, library.throwable)) break true;
        } else false;
        if (!throws_all) {
            for ([_][]const u8{ "java/lang/Error", "java/lang/RuntimeException" }) |name| try w.add(&.{ .{ .handler = .{ .from = 0, .to = null, .class = name } }, athrow });
            for (as.exceptions) |descriptor| if (hasType(world, descriptor)) try w.add(&.{ .{ .handler = .{ .from = 0, .to = null, .class = classOf(descriptor).? } }, athrow });
            try w.add(&.{ .{ .handler = .{ .from = 0, .to = null, .class = library.throwable } }, .{ .local = .{ .opcode = 0x19, .slot = 0 } }, call(proxy, "undeclared", "(Ljava/lang/Throwable;Ljava/lang/Object;)Ljava/lang/Throwable;"), athrow });
        }
        try w.methods.append(w.arena, .{ .flags = acc.public | acc.final, .name = m.name, .descriptor = m.descriptor, .body = .{ .code = try w.ops.toOwnedSlice(w.arena) } });
    }
};

/// Java asks for the method by its name and its parameters, and so gets the one
/// that a bridge stands for.
fn shownFor(cf: *const classfile.ClassFile, index: usize) usize {
    const m = &cf.methods[index];
    if (m.access_flags & acc.bridge == 0) return index;
    const parameters = m.descriptor[0 .. std.mem.indexOfScalar(u8, m.descriptor, ')').? + 1];
    return for (cf.methods, 0..) |*other, i| {
        if (other.access_flags & acc.bridge == 0 and std.mem.eql(u8, other.name, m.name) and std.mem.startsWith(u8, other.descriptor, parameters)) break i;
    } else index;
}

/// The number of the kind of a type among the instructions for int, long,
/// float, double and references.
fn kindOf(descriptor: []const u8) u8 {
    return switch (descriptor[0]) {
        'J' => 1,
        'F' => 2,
        'D' => 3,
        'L', '[' => 4,
        else => 0,
    };
}

/// Null if a type of a method is missing.
pub fn proxyClass(arena: Allocator, world: anytype, of: Proxies.Proxy) !?classfile.ClassFile {
    const first = &world.list[world.find(of.interfaces[0]).?].cf;
    var p: ProxyWriter = .{ .w = .{ .arena = arena, .cf = first, .name = of.name } };
    const above = &world.list[world.find(library.object).?].cf;
    for ([_][]const u8{ "hashCode", "equals", "toString" }) |name| for (above.methods, 0..) |*m, i| if (std.mem.eql(u8, m.name, name)) try p.method(world, above, m, i);
    var is_public = true;
    for (of.interfaces) |name| {
        p.interface(world, name) catch |err| return if (err == error.NoType) null else err;
        if (world.list[world.find(name).?].cf.access_flags & acc.public == 0) is_public = false;
    }
    try p.start.append(arena, .{ .byte = 0xb1 });
    try p.w.methods.appendSlice(arena, &.{
        .{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = p.start.items } },
        .{ .flags = acc.public, .name = "<init>", .descriptor = "(L" ++ handler ++ ";)V", .body = .{ .code = &.{ aload_0, aload_1, constructor(proxy, "(L" ++ handler ++ ";)V"), .{ .byte = 0xb1 } } } },
    });
    var out = try library.classOf(arena, .{
        .name = of.name,
        .super = proxy,
        .fields = p.fields.items,
        .methods = p.w.methods.items,
        .interfaces = of.interfaces,
        .flags = acc.super | acc.final | if (is_public) @as(u16, acc.public) else 0,
        .max_stack = 16,
    });
    out.host = first.thisName();
    out.is_trusted = true;
    out.is_proxy = true;
    return out;
}

pub const Writer = struct {
    /// Whether the program asks for calls that are not virtual.
    has_special: bool = false,
    arena: Allocator,
    cf: *const classfile.ClassFile,
    /// The name of the new class.
    name: []const u8,
    ops: std.ArrayList(Op) = .empty,
    methods: std.ArrayList(library.Method) = .empty,

    pub fn add(w: *Writer, ops: []const Op) !void {
        try w.ops.appendSlice(w.arena, ops);
    }

    pub fn finish(w: *Writer, name: []const u8, descriptor: []const u8) !void {
        try w.methods.append(w.arena, .{ .flags = acc.static | acc.synthetic, .name = name, .descriptor = descriptor, .body = .{ .code = try w.ops.toOwnedSlice(w.arena) } });
    }

    pub fn number(w: *Writer, value: i16) !void {
        const bits: u16 = @bitCast(value);
        try w.add(&.{ .{ .byte = sipush }, .{ .byte = @intCast(bits >> 8) }, .{ .byte = @truncate(bits) } });
    }

    fn class(w: *Writer, descriptor: []const u8) !void {
        try w.add(&.{if (classOf(descriptor)) |name|
            .{ .class = .{ .opcode = ldc_w, .name = name } }
        else
            .{ .field = .{ .opcode = getstatic, .class = boxOf(descriptor).?.name, .name = "TYPE", .descriptor = "Ljava/lang/Class;" } }});
    }

    fn own(w: *Writer) !void {
        try w.add(&.{.{ .class = .{ .opcode = ldc_w, .name = w.cf.thisName() } }});
    }

    /// Of the types that the descriptors name.
    pub fn classes(w: *Writer, descriptors: []const []const u8) !void {
        try w.number(@intCast(descriptors.len));
        try w.add(&.{.{ .class = .{ .opcode = anewarray, .name = library.class } }});
        for (descriptors, 0..) |descriptor, i| {
            try w.add(&.{dup});
            try w.number(@intCast(i));
            try w.class(descriptor);
            try w.add(&.{aastore});
        }
    }

    /// A method with an array of what the makers with these numbers make, and null
    /// at the end if there are more.
    fn list(w: *Writer, name: []const u8, of: []const u8, numbers: []const usize, more: bool) !void {
        const ty = try std.mem.concat(w.arena, u8, &.{ "()L", of, ";" });
        try w.number(@intCast(numbers.len + @intFromBool(more)));
        try w.add(&.{.{ .class = .{ .opcode = anewarray, .name = of } }});
        for (numbers, 0..) |index, i| {
            try w.add(&.{dup});
            try w.number(@intCast(i));
            try w.add(&.{ call(w.name, try makerName(w.arena, name, index), ty), aastore });
        }
        try w.add(&.{areturn});
        try w.finish(name, try std.mem.concat(w.arena, u8, &.{ "()[L", of, ";" }));
    }

    /// Takes an object from the stack as one of this type.
    pub fn unbox(w: *Writer, descriptor: []const u8) !void {
        if (boxOf(descriptor)) |box| {
            try w.add(&.{ cast(box.name), .{ .call = .{ .opcode = invokevirtual, .class = box.name, .name = box.unbox, .descriptor = try std.mem.concat(w.arena, u8, &.{ "()", descriptor }) } } });
        } else if (!std.mem.eql(u8, classOf(descriptor).?, library.object)) try w.add(&.{cast(classOf(descriptor).?)});
    }

    pub fn box_(w: *Writer, descriptor: []const u8) !void {
        const box = boxOf(descriptor) orelse return;
        if (box.type == 'V') return w.add(&.{aconst_null});
        try w.add(&.{call(box.name, "valueOf", try std.fmt.allocPrint(w.arena, "({s})L{s};", .{ descriptor, box.name }))});
    }

    fn target(w: *Writer) !void {
        try w.add(&.{aload_0});
        if (!std.mem.eql(u8, w.cf.thisName(), library.object)) try w.add(&.{cast(w.cf.thisName())});
    }

    fn argument(w: *Writer, index: usize, descriptor: []const u8) !void {
        try w.add(&.{aload_1});
        try w.number(@intCast(index));
        try w.add(&.{aaload});
        try w.unbox(descriptor);
    }

    /// `makes_proxy`: it asks for one proxy class after another.
    fn proxies(w: *Writer, all: *const Proxies) !void {
        var name: []const u8 = makes_proxy;
        var count: usize = 0;
        for (all.list.items) |of| {
            if (!std.mem.eql(u8, of.interfaces[0], w.cf.thisName())) continue;
            const descriptors = try w.arena.alloc([]const u8, of.interfaces.len);
            for (of.interfaces, descriptors) |interface, *descriptor| descriptor.* = try std.fmt.allocPrint(w.arena, "L{s};", .{interface});
            count += 1;
            const next = try std.fmt.allocPrint(w.arena, makes_proxy ++ "{d}", .{count});
            try w.add(&.{aload_0});
            try w.classes(descriptors);
            try w.add(&.{
                call(proxy, "same", "([Ljava/lang/Class;[Ljava/lang/Class;)Z"), branch(ifeq, 0),
                .{ .class = .{ .opcode = new, .name = of.name } },              dup,
                aload_1,                                                        constructor(of.name, "(L" ++ handler ++ ";)V"),
                areturn,                                                        .{ .target = 0 },
                aload_0,                                                        aload_1,
                call(w.name, next, makes_proxy_descriptor),                     areturn,
            });
            try w.finish(name, makes_proxy_descriptor);
            name = next;
        }
        if (count == 0) return;
        try w.add(&.{ aconst_null, areturn });
        try w.finish(name, makes_proxy_descriptor);
    }

    fn field(w: *Writer, f: *const classfile.Field, index: usize) !void {
        try w.add(&.{ .{ .class = .{ .opcode = new, .name = package ++ "Field" } }, dup });
        try w.own();
        try w.add(&.{.{ .string = f.name }});
        try w.class(f.descriptor);
        try w.number(@intCast(f.access_flags & 0x7fff));
        try w.number(fieldNumber(index));
        try w.add(&.{ constructor(package ++ "Field", "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/Class;II)V"), areturn });
        try w.finish(try makerName(w.arena, "fields", index), "()L" ++ package ++ "Field;");

        const is_static = f.access_flags & acc.static != 0;
        try w.add(&.{ aload_1, branch(ifnonnull, 0) });
        if (!is_static) try w.target();
        try w.add(&.{.{ .field = .{ .opcode = if (is_static) getstatic else getfield, .class = w.cf.thisName(), .name = f.name, .descriptor = f.descriptor } }});
        try w.box_(f.descriptor);
        try w.add(&.{ areturn, .{ .target = 0 } });
        // Java never changes these.
        if (!is_static or f.access_flags & acc.final == 0) {
            if (!is_static) try w.target();
            try w.argument(0, f.descriptor);
            try w.add(&.{.{ .field = .{ .opcode = if (is_static) putstatic else putfield, .class = w.cf.thisName(), .name = f.name, .descriptor = f.descriptor } }});
        }
        try w.add(&.{ aconst_null, areturn });
        try w.finish(try std.fmt.allocPrint(w.arena, "{d}", .{fieldNumber(index)}), access_descriptor);
    }

    fn method(w: *Writer, m: *const classfile.Method, index: usize, as: Shown, has_access: bool) !void {
        const is_constructor = std.mem.eql(u8, m.name, "<init>");
        const of = if (is_constructor) package ++ "Constructor" else package ++ "Method";
        var types: std.ArrayList([]const u8) = .empty;
        var it: Types = .{ .rest = m.descriptor[1..] };
        while (it.next()) |descriptor| try types.append(w.arena, descriptor);
        const result = it.rest[1..];

        try w.add(&.{ .{ .class = .{ .opcode = new, .name = of } }, dup });
        try w.own();
        if (!is_constructor) try w.add(&.{.{ .string = m.name }});
        try w.number(@intCast(as.flags & 0x7fff));
        try w.classes(types.items);
        try w.classes(as.exceptions);
        // Members.java still asks for what it declares.
        try w.number(if (has_access) @intCast(index) else -1 - @as(i16, @intCast(index)));
        try w.parameterNames(m);
        if (!is_constructor) try w.class(result);
        try w.add(&.{ constructor(of, if (is_constructor)
            "(Ljava/lang/Class;I[Ljava/lang/Class;[Ljava/lang/Class;I[Ljava/lang/String;)V"
        else
            "(Ljava/lang/Class;Ljava/lang/String;I[Ljava/lang/Class;[Ljava/lang/Class;I[Ljava/lang/String;Ljava/lang/Class;)V"), areturn });
        try w.finish(try makerName(w.arena, if (is_constructor) "constructors" else "methods", index), if (is_constructor) "()L" ++ package ++ "Constructor;" else "()L" ++ package ++ "Method;");
        if (!has_access) return;
        try w.access(m, index, false);
        if (w.has_special and !is_constructor and m.access_flags & (acc.static | acc.private | acc.abstract) == 0) try w.access(m, index, true);
    }

    /// The method that calls this one.
    fn access(w: *Writer, m: *const classfile.Method, index: usize, is_special: bool) !void {
        const is_constructor = std.mem.eql(u8, m.name, "<init>");
        const is_static = m.access_flags & acc.static != 0;
        const in_interface = w.cf.access_flags & acc.interface != 0;
        const class_name = w.cf.thisName();
        if (is_constructor) try w.add(&.{ .{ .class = .{ .opcode = new, .name = class_name } }, dup }) else if (!is_static) try w.target();
        var it: Types = .{ .rest = m.descriptor[1..] };
        var i: usize = 0;
        while (it.next()) |descriptor| : (i += 1) try w.argument(i, descriptor);
        try w.add(&.{if (is_constructor)
            constructor(class_name, m.descriptor)
        else if (is_static)
            .{ .call = .{ .opcode = invokestatic, .class = class_name, .name = m.name, .descriptor = m.descriptor, .in_interface = in_interface } }
        else if (is_special)
            .{ .call = .{ .opcode = invokespecial, .class = class_name, .name = m.name, .descriptor = m.descriptor, .in_interface = in_interface } }
        else if (in_interface)
            .{ .interface = .{ .class = class_name, .name = m.name, .descriptor = m.descriptor } }
        else
            .{ .call = .{ .opcode = invokevirtual, .class = class_name, .name = m.name, .descriptor = m.descriptor } }});
        if (!is_constructor) try w.box_(it.rest[1..]);
        try w.add(&.{areturn});
        try w.finish(try std.fmt.allocPrint(w.arena, "{d}", .{if (is_special) index + special else index}), access_descriptor);
    }

    /// Their modifiers and names, or null if the class file has none.
    fn parameterNames(w: *Writer, m: *const classfile.Method) !void {
        const data = attributeOf(m, "MethodParameters") orelse return w.add(&.{aconst_null});
        const count = data[0];
        if (data.len < 1 + @as(usize, 4) * count) return error.BadAttribute;
        try w.number(count);
        try w.add(&.{.{ .class = .{ .opcode = anewarray, .name = library.string } }});
        for (0..count) |i| {
            const at = std.mem.readInt(u16, data[1 + 4 * i ..][0..2], .big);
            const flags = std.mem.readInt(u16, data[3 + 4 * i ..][0..2], .big);
            if (at != 0 and (at >= w.cf.constants.len or w.cf.constants[at] != .utf8)) return error.BadAttribute;
            try w.add(&.{dup});
            try w.number(@intCast(i));
            try w.add(&.{ .{ .string = try std.fmt.allocPrint(w.arena, "{d} {s}", .{ flags, if (at == 0) "" else w.cf.utf8(at) }) }, aastore });
        }
    }

    // Annotations, generic types and what is in a class. Members.java reads them.

    /// A method for `answers` that returns what is on the stack.
    fn answer(w: *Writer, kind: usize, number_of: i32, made: (error{ OutOfMemory, BadAttribute })!void) !void {
        made catch |err| {
            if (err == error.OutOfMemory) return error.OutOfMemory;
            // Java too says so only if the program asks.
            w.ops.clearRetainingCapacity();
            try w.add(&.{ .{ .string = try std.fmt.allocPrint(w.arena, "{s} of {s} that the class file has wrong", .{ answers[kind], w.cf.thisName() }) }, call(members, "end", "(Ljava/lang/String;)V"), aconst_null });
        };
        try w.add(&.{areturn});
        try w.finish(try std.fmt.allocPrint(w.arena, "{c}{d}", .{ answers[kind][0], number_of }), answer_descriptor);
    }

    fn int(w: *Writer, value: usize) !void {
        try w.add(&.{.{ .number = .{ .integer = @intCast(value) } }});
    }

    fn array(w: *Writer, count: usize, of: []const u8) !void {
        try w.int(count);
        try w.add(&.{.{ .class = .{ .opcode = anewarray, .name = of } }});
    }

    fn place(w: *Writer, index: usize) !void {
        try w.add(&.{dup});
        try w.int(index);
    }

    fn declarations(w: *Writer, world: anytype, of_library: bool) !void {
        const cf = w.cf;
        // Members.java does not say what the others of Java have.
        if (!of_library or cf.access_flags & acc.annotation != 0) {
            try w.annotationsOf(world, cf.attributes, of_class);
            for (cf.fields, 0..) |*f, i| try w.annotationsOf(world, f.attributes, fieldNumber(i));
            for (cf.methods, 0..) |*m, i| {
                const index: i32 = @intCast(i);
                try w.annotationsOf(world, m.attributes, index);
                if (dataOf(m.attributes, "RuntimeVisibleParameterAnnotations")) |data| try w.answer(0, parameter_annotations + index, w.parameterAnnotations(world, data));
            }
            if (cf.access_flags & acc.annotation != 0) try w.answer(0, default_value, w.defaults(world));
            if (dataOf(cf.attributes, "Record")) |data| w.components(world, data) catch |err| if (err == error.OutOfMemory) return error.OutOfMemory;
        }
        if (of_library and cf.attributes.len == 0) {
            if (std.mem.eql(u8, cf.thisName(), library.object)) {
                for (cf.methods, 0..) |*m, i| if (std.mem.eql(u8, m.name, "getClass")) try w.answer(1, @intCast(i), w.signature(world, "()Ljava/lang/Class<*>;"));
            } else {
                try w.array(0, library.object);
                try w.answer(1, built_in, {});
            }
            const known = knownSignature(cf.thisName());
            if (known == null) try w.array(0, library.object) else if (known.?.len > 1) try w.signature(world, known.?) else return;
            return w.answer(1, of_class, {});
        }
        try w.signatureOf(world, cf.attributes, of_class);
        for (cf.fields, 0..) |*f, i| try w.signatureOf(world, f.attributes, fieldNumber(i));
        for (cf.methods, 0..) |*m, i| try w.signatureOf(world, m.attributes, @intCast(i));
        if (dataOf(cf.attributes, "InnerClasses")) |data| try w.answer(2, declared_classes, w.declared(world, data));
        if (dataOf(cf.attributes, "EnclosingMethod")) |data| if (!of_library) try w.answer(2, enclosing_method, w.enclosing(world, data));
        if (dataOf(cf.attributes, "PermittedSubclasses")) |data| try w.answer(2, permitted_classes, w.permitted(world, data));
    }

    fn annotationsOf(w: *Writer, world: anytype, attributes: []const classfile.Attribute, number_of: i32) !void {
        const data = dataOf(attributes, "RuntimeVisibleAnnotations") orelse return;
        var r: Reader = .{ .cf = w.cf, .data = data };
        try w.answer(0, number_of, w.annotations(world, &r));
    }

    /// An array of them. It has the name of one that Java has and zjar has not,
    /// and null for one that Java leaves out.
    fn annotations(w: *Writer, world: anytype, r: *Reader) Failure!void {
        const count = try r.int(u16);
        try w.array(count, library.object);
        for (0..count) |i| {
            try w.place(i);
            try w.annotation(world, r, true, 0);
            try w.add(&.{aastore});
        }
    }

    fn annotation(w: *Writer, world: anytype, r: *Reader, is_whole: bool, depth: usize) Failure!void {
        // Each one in another takes a part of the stack.
        if (depth == 32) return error.BadAttribute;
        const name = try r.class();
        const count = try r.int(u16);
        const cf = if (world.find(name)) |index| &world.list[index].cf else null;
        if (cf == null or cf.?.access_flags & acc.annotation == 0 or is_whole and !isAtRunTime(cf.?)) {
            for (0..count) |_| {
                _ = try r.text();
                try r.skipValue();
            }
            return w.add(&.{if (cf == null and modules.isPlatformPackage(modules.packageOf(name))) .{ .string = name } else aconst_null});
        }
        try w.add(&.{.{ .class = .{ .opcode = ldc_w, .name = name } }});
        try w.array(2 * @as(usize, count), library.object);
        for (0..count) |i| {
            const member = try r.text();
            const descriptor = for (cf.?.methods) |*m| {
                if (std.mem.eql(u8, m.name, member) and std.mem.startsWith(u8, m.descriptor, "()")) break m.descriptor[2..];
            } else {
                try r.skipValue();
                continue;
            };
            try w.place(2 * i);
            try w.add(&.{ .{ .string = member }, aastore });
            try w.place(2 * i + 1);
            try w.memberValue(world, r, descriptor, depth);
            try w.add(&.{aastore});
        }
        try w.add(&.{call(support, "make", "(Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;")});
    }

    /// What the methods of an annotation type return if the program does not say
    /// it: a name and a value for each.
    fn defaults(w: *Writer, world: anytype) Failure!void {
        var count: usize = 0;
        for (w.cf.methods) |*m| count += @intFromBool(dataOf(m.attributes, "AnnotationDefault") != null);
        try w.array(2 * count, library.object);
        var i: usize = 0;
        for (w.cf.methods) |*m| {
            var r: Reader = .{ .cf = w.cf, .data = dataOf(m.attributes, "AnnotationDefault") orelse continue };
            if (!std.mem.startsWith(u8, m.descriptor, "()")) return error.BadAttribute;
            try w.place(i);
            try w.add(&.{ .{ .string = m.name }, aastore });
            try w.place(i + 1);
            try w.memberValue(world, &r, m.descriptor[2..], 0);
            try w.add(&.{aastore});
            i += 2;
        }
    }

    /// Of this type, or in its box.
    fn memberValue(w: *Writer, world: anytype, r: *Reader, descriptor: []const u8, depth: usize) Failure!void {
        if (try missingIn(world, r.*)) |it| {
            try r.skipValue();
            return w.add(&.{ if (it.constant == null) .{ .string = it.type } else .{ .class = .{ .opcode = ldc_w, .name = it.type } }, if (it.constant) |name| .{ .string = name } else aconst_null, call(support, "missing", "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;") });
        }
        if (descriptor[0] != '[') {
            try w.element(world, r, descriptor, depth);
            return w.box_(descriptor);
        }
        if (try r.int(u8) != '[') return error.BadAttribute;
        const count = try r.int(u16);
        const of = descriptor[1..];
        if (of[0] == '[') return error.BadAttribute;
        const code: struct { u8, u8 } = switch (of[0]) {
            'Z' => .{ 4, 0x54 },
            'C' => .{ 5, 0x55 },
            'F' => .{ 6, 0x51 },
            'D' => .{ 7, 0x52 },
            'B' => .{ 8, 0x54 },
            'S' => .{ 9, 0x56 },
            'I' => .{ 10, 0x4f },
            'J' => .{ 11, 0x50 },
            else => .{ 0, aastore.byte },
        };
        if (code[0] == 0) try w.array(count, classOf(of) orelse return error.BadAttribute) else {
            try w.int(count);
            try w.add(&.{ .{ .byte = 0xbc }, .{ .byte = code[0] } });
        }
        for (0..count) |i| {
            try w.place(i);
            try w.element(world, r, of, depth);
            try w.add(&.{.{ .byte = code[1] }});
        }
    }

    fn element(w: *Writer, world: anytype, r: *Reader, descriptor: []const u8, depth: usize) Failure!void {
        const tag = try r.int(u8);
        switch (tag) {
            'B', 'C', 'I', 'S', 'Z', 'J', 'F', 'D' => {
                const it = try r.constant();
                const wanted: std.meta.Tag(classfile.Constant) = switch (tag) {
                    'J' => .long,
                    'F' => .float,
                    'D' => .double,
                    else => .integer,
                };
                if (it != wanted or descriptor[0] != tag) return error.BadAttribute;
                try w.add(&.{.{ .number = it }});
            },
            's' => {
                if (!std.mem.eql(u8, descriptor, "Ljava/lang/String;")) return error.BadAttribute;
                try w.add(&.{.{ .string = try r.text() }});
            },
            'e' => {
                const name = try r.class();
                const constant = try r.text();
                if (!std.mem.eql(u8, name, classOf(descriptor) orelse "")) return error.BadAttribute;
                try w.add(&.{.{ .field = .{ .opcode = getstatic, .class = name, .name = constant, .descriptor = descriptor } }});
            },
            'c' => {
                const name = try r.text();
                if (!std.mem.eql(u8, descriptor, "Ljava/lang/Class;") or !std.mem.eql(u8, name, "V") and !classfile.isFieldDescriptor(name)) return error.BadAttribute;
                try w.class(name);
            },
            '@' => {
                var ahead = r.*;
                if (!std.mem.eql(u8, try ahead.class(), classOf(descriptor) orelse "")) return error.BadAttribute;
                try w.annotation(world, r, false, depth + 1);
            },
            else => return error.BadAttribute,
        }
    }

    /// An array of the arrays that `annotations` makes.
    fn parameterAnnotations(w: *Writer, world: anytype, data: []const u8) Failure!void {
        var r: Reader = .{ .cf = w.cf, .data = data };
        const count = try r.int(u8);
        try w.array(count, library.object);
        for (0..count) |i| {
            try w.place(i);
            try w.annotations(world, &r);
            try w.add(&.{aastore});
        }
    }

    /// Each component of a record has the number of its field.
    fn components(w: *Writer, world: anytype, data: []const u8) !void {
        var r: Reader = .{ .cf = w.cf, .data = data };
        for (0..try r.int(u16)) |_| {
            const name = try r.text();
            _ = try r.text();
            const attributes = try componentAttributes(w.arena, &r);
            for (w.cf.fields, 0..) |*f, i| if (f.access_flags & acc.static == 0 and std.mem.eql(u8, f.name, name)) try w.annotationsOf(world, attributes, component_annotations + @as(i32, @intCast(i)));
        }
    }

    fn signatureOf(w: *Writer, world: anytype, attributes: []const classfile.Attribute, number_of: i32) !void {
        var r: Reader = .{ .cf = w.cf, .data = dataOf(attributes, "Signature") orelse return };
        try w.answer(1, number_of, if (r.text()) |text| w.signature(world, text) else |err| err);
    }

    /// An array of the text and the classes that it names.
    fn signature(w: *Writer, world: anytype, text: []const u8) Failure!void {
        const all = try Signature.classes(w.arena, text);
        try w.array(all.len + 1, library.object);
        try w.place(0);
        try w.add(&.{ .{ .string = text }, aastore });
        for (all, 1..) |name, i| {
            try w.place(i);
            try w.classOrName(world, name);
            try w.add(&.{aastore});
        }
    }

    /// The name if the program does not have the class.
    fn classOrName(w: *Writer, world: anytype, name: []const u8) !void {
        const has = if (name[0] == '[') hasType(world, name) else world.has(name);
        try w.add(&.{if (has) .{ .class = .{ .opcode = ldc_w, .name = name } } else .{ .string = name }});
    }

    /// The classes that the class declares.
    fn declared(w: *Writer, world: anytype, data: []const u8) Failure!void {
        var all: std.ArrayList([]const u8) = .empty;
        var r: Reader = .{ .cf = w.cf, .data = data };
        for (0..try r.int(u16)) |_| if (try declaredBy(&r)) |name| try all.append(w.arena, name);
        try w.classNames(world, all.items);
    }

    fn permitted(w: *Writer, world: anytype, data: []const u8) Failure!void {
        var r: Reader = .{ .cf = w.cf, .data = data };
        const all = try w.arena.alloc([]const u8, try r.int(u16));
        for (all) |*name| {
            const it = try r.constant();
            name.* = if (it == .class) w.cf.utf8(it.class) else return error.BadAttribute;
        }
        try w.classNames(world, all);
    }

    fn classNames(w: *Writer, world: anytype, all: []const []const u8) !void {
        try w.array(all.len, library.object);
        for (all, 0..) |name, i| {
            try w.place(i);
            try w.classOrName(world, name);
            try w.add(&.{aastore});
        }
    }

    /// The `Method` or `Constructor` in which the class is, its name if the
    /// program does not have it, or null if it is in no method.
    fn enclosing(w: *Writer, world: anytype, data: []const u8) Failure!void {
        var r: Reader = .{ .cf = w.cf, .data = data };
        const outer = try r.constant();
        const index = try r.int(u16);
        if (outer != .class or index >= w.cf.constants.len) return error.BadAttribute;
        if (index == 0) return w.add(&.{aconst_null});
        const it = w.cf.constants[index];
        if (it != .name_and_type) return error.BadAttribute;
        const name = w.cf.utf8(it.name_and_type.name);
        const descriptor = w.cf.utf8(it.name_and_type.descriptor);
        const holder = w.cf.utf8(outer.class);
        if (world.find(holder)) |at| {
            const cf = &world.list[at].cf;
            for (cf.methods, 0..) |*m, i| {
                if (!std.mem.eql(u8, m.name, name) or !std.mem.eql(u8, m.descriptor, descriptor) or !try isShown(w.arena, world, cf, m)) continue;
                const is_constructor = std.mem.eql(u8, name, "<init>");
                return w.add(&.{call(try className(w.arena, holder), try makerName(w.arena, if (is_constructor) "constructors" else "methods", i), if (is_constructor) "()L" ++ package ++ "Constructor;" else "()L" ++ package ++ "Method;")});
            }
        }
        try w.add(&.{.{ .string = try std.fmt.allocPrint(w.arena, "{s}.{s}{s}", .{ holder, name, descriptor }) }});
    }
};

const Failure = error{ OutOfMemory, BadAttribute };

fn dataOf(attributes: []const classfile.Attribute, name: []const u8) ?[]const u8 {
    return for (attributes) |a| {
        if (std.mem.eql(u8, a.name, name)) break a.data;
    } else null;
}

/// Whether the program can see annotations of this type.
fn isAtRunTime(cf: *const classfile.ClassFile) bool {
    var r: Reader = .{ .cf = cf, .data = dataOf(cf.attributes, "RuntimeVisibleAnnotations") orelse return false };
    return retention(&r) catch false;
}

fn retention(r: *Reader) !bool {
    for (0..try r.int(u16)) |_| {
        const is_it = std.mem.eql(u8, try r.class(), "java/lang/annotation/Retention");
        for (0..try r.int(u16)) |_| {
            _ = try r.text();
            if (!is_it) try r.skipValue() else {
                if (try r.int(u8) != 'e') return error.BadAttribute;
                _ = try r.class();
                return std.mem.eql(u8, try r.text(), "RUNTIME");
            }
        }
    }
    return false;
}

const Missing = struct { type: []const u8, constant: ?[]const u8 = null };

/// The class or the constant of an enum that a value names and the program does
/// not have. An array with one is as good as that one.
fn missingIn(world: anytype, start: Reader) error{BadAttribute}!?Missing {
    var r = start;
    switch (try r.int(u8)) {
        'e' => {
            const name = try r.class();
            const constant = try r.text();
            const cf = &world.list[world.find(name) orelse return .{ .type = name }].cf;
            return for (cf.fields) |*f| {
                if (f.access_flags & acc.@"enum" != 0 and std.mem.eql(u8, f.name, constant)) break null;
            } else .{ .type = name, .constant = constant };
        },
        'c' => {
            const element = std.mem.trimStart(u8, try r.text(), "[");
            if (element.len > 2 and element[0] == 'L' and !world.has(element[1 .. element.len - 1])) return .{ .type = element[1 .. element.len - 1] };
        },
        '[' => for (0..try r.int(u16)) |_| {
            if (try missingIn(world, r)) |it| return it;
            try r.skipValue();
        },
        else => {},
    }
    return null;
}

/// `-` if the class has none, and null if signatures.txt does not say.
fn knownSignature(name: []const u8) ?[]const u8 {
    var lines = std.mem.tokenizeScalar(u8, signatures, '\n');
    return while (lines.next()) |line| {
        if (std.mem.startsWith(u8, line, name) and line.len > name.len and line[name.len] == ' ') break line[name.len + 1 ..];
    } else null;
}

/// Whether the class with the members of this one has a maker for the method.
fn isShown(arena: Allocator, world: anytype, cf: *const classfile.ClassFile, m: *const classfile.Method) !bool {
    const as = shown(arena, cf, m, false) catch |err| return if (err == error.OutOfMemory) error.OutOfMemory else false;
    for (as.exceptions) |descriptor| if (!hasType(world, descriptor)) return false;
    return hasTypes(world, m.descriptor);
}

fn makerName(arena: Allocator, list: []const u8, index: usize) ![]const u8 {
    return std.fmt.allocPrint(arena, "{s}{d}", .{ list, index });
}

fn attributeOf(m: *const classfile.Method, name: []const u8) ?[]const u8 {
    return for (m.attributes) |a| {
        if (std.mem.eql(u8, a.name, name) and a.data.len != 0) break a.data;
    } else null;
}

/// The flags and exceptions that Java shows for a method.
const Shown = struct { flags: u16, exceptions: []const []const u8 };

fn shown(arena: Allocator, cf: *const classfile.ClassFile, m: *const classfile.Method, of_library: bool) !Shown {
    var out: Shown = .{ .flags = m.access_flags, .exceptions = &.{} };
    if (of_library) {
        // The library does not have the methods that are native in Java as such.
        out.flags &= ~@as(u16, if (dynamic.isPolymorphic(cf.thisName(), m.name)) acc.synchronized else acc.native | acc.synchronized);
        if (std.mem.eql(u8, cf.thisName(), library.object)) {
            for ([_][]const u8{ "hashCode", "getClass", "notify", "notifyAll" }) |name| if (std.mem.eql(u8, m.name, name)) {
                out.flags |= acc.native;
            };
            if (std.mem.eql(u8, m.name, "wait")) {
                if (std.mem.eql(u8, m.descriptor, "(J)V")) out.flags |= acc.native;
                out.exceptions = &.{"Ljava/lang/InterruptedException;"};
            }
        }
    }
    for (&thrown) |*it| if (of_library and std.mem.eql(u8, m.name, it[1]) and std.mem.eql(u8, cf.thisName(), it[0])) {
        out.exceptions = it[2..];
    };
    const data = attributeOf(m, "Exceptions") orelse return out;
    const count = if (data.len < 2) return error.BadAttribute else std.mem.readInt(u16, data[0..2], .big);
    if (data.len < 2 + @as(usize, 2) * count) return error.BadAttribute;
    const all = try arena.alloc([]const u8, count);
    for (all, 0..) |*descriptor, i| {
        const at = std.mem.readInt(u16, data[2 + 2 * i ..][0..2], .big);
        if (at >= cf.constants.len or cf.constants[at] != .class) return error.BadAttribute;
        descriptor.* = try std.fmt.allocPrint(arena, "L{s};", .{cf.className(at)});
    }
    out.exceptions = all;
    return out;
}

/// The class with the members of this one. `world` knows which classes there
/// are.
pub fn membersClass(arena: Allocator, world: anytype, cf: *const classfile.ClassFile, of_library: bool, named: *const Named, proxies: *const Proxies, has_special: bool) !classfile.ClassFile {
    const all = !of_library or isWhole(cf.thisName());
    var w: Writer = .{ .arena = arena, .cf = cf, .name = try className(arena, cf.thisName()), .has_special = has_special };
    var numbers: [lists.len]std.ArrayList(usize) = @splat(.empty);
    // The list of each kind ends with null if one is left out.
    var more: [lists.len]bool = @splat(!all);
    for (cf.fields, 0..) |*f, i| {
        if (of_library) {
            if (f.access_flags & acc.public == 0) continue;
            if (!all and !named.strings.contains(f.name)) continue;
        }
        if (!hasType(world, f.descriptor)) {
            more[0] = true;
            continue;
        }
        try w.field(f, i);
        try numbers[0].append(arena, i);
    }
    const has_proxy = proxies.interfaces.contains(cf.thisName());
    for (cf.methods, 0..) |*m, i| {
        if (std.mem.eql(u8, m.name, "<clinit>")) continue;
        const is_constructor = std.mem.eql(u8, m.name, "<init>");
        const kind: usize = if (is_constructor) 2 else 1;
        const is_named = is_constructor or named.strings.contains(m.name);
        if (of_library) {
            if (m.access_flags & acc.public == 0 or m.name[0] == '-') continue;
        }
        // A handler gets the others too.
        const is_listed = !of_library or all or is_named and named.hasParameters(m.descriptor) or has_proxy and proxies.is_listed;
        if (!is_listed and !has_proxy) continue;
        const as = try shown(arena, cf, m, of_library);
        const has_types = for (as.exceptions) |descriptor| {
            if (!hasType(world, descriptor)) break false;
        } else hasTypes(world, m.descriptor);
        if (!has_types) {
            more[kind] = true;
            continue;
        }
        const has_access = if (!is_listed) true else if (of_library)
            // These need threads.
            (is_named or !(std.mem.eql(u8, m.name, "wait") or std.mem.startsWith(u8, m.name, "notify"))) and !dynamic.isPolymorphic(cf.thisName(), m.name)
        else
            m.access_flags & acc.native == 0;
        // Java makes no objects of these.
        const is_made = !is_constructor or cf.access_flags & (acc.abstract | acc.@"enum") == 0;
        try w.method(m, i, as, has_access and is_made);
        if (is_listed) try numbers[kind].append(arena, i);
    }
    try w.proxies(proxies);
    try w.declarations(world, of_library);
    // library.zig has no method for it, since it does nothing.
    if (of_library and std.mem.eql(u8, cf.thisName(), library.object)) {
        try w.method(&.{ .access_flags = acc.public, .name = "<init>", .descriptor = "()V", .arg_slots = 1, .attributes = &.{}, .code = null }, cf.methods.len, .{ .flags = acc.public, .exceptions = &.{} }, true);
        try numbers[2].append(arena, cf.methods.len);
    }
    // No class has two of these with one name, but Java has them in the order of
    // the file for fields, and says nothing for the others.
    for (lists, [_][]const u8{ package ++ "Field", package ++ "Method", package ++ "Constructor" }, &numbers, more) |name, of, *known, rest| try w.list(name, of, known.items, rest);
    var out = try library.classOf(arena, .{ .name = w.name, .flags = acc.super | acc.final | acc.synthetic, .methods = w.methods.items, .max_stack = 264 });
    out.host = cf.thisName();
    out.is_trusted = true;
    return out;
}

fn hasTypes(world: anytype, descriptor: []const u8) bool {
    var it: Types = .{ .rest = descriptor[1..] };
    while (it.next()) |of| if (!hasType(world, of)) return false;
    return hasType(world, it.rest[1..]);
}

fn hasType(world: anytype, descriptor: []const u8) bool {
    const element = std.mem.trimStart(u8, descriptor, "[");
    return element[0] != 'L' or world.has(element[1 .. element.len - 1]);
}

/// A class that the program can find by its name: that name, and what `ldc` has.
pub const Found = struct { name: []const u8, class: []const u8 };

/// What a text names if it is the name of a class or an array, as `ldc` has it.
/// The class may not exist.
pub fn classIn(arena: Allocator, text: []const u8) error{OutOfMemory}!?[]const u8 {
    if (text.len == 0 or std.mem.indexOfAny(u8, text, "/ ") != null) return null;
    const name = try arena.dupe(u8, text);
    std.mem.replaceScalar(u8, name, '.', '/');
    if (name[0] == '[') return if (classfile.isFieldDescriptor(name)) name else null;
    return if (std.mem.indexOfAny(u8, name, ";[") == null) name else null;
}

/// The names of classes in a text, as `Class.forName` reads them: those in the
/// descriptor of a method, with the arrays, and otherwise the text.
pub fn namesIn(arena: Allocator, text: []const u8) error{OutOfMemory}![]const []const u8 {
    if (classfile.methodDescriptorSlots(text) == null) return arena.dupe([]const u8, &.{text});
    var found: std.ArrayList([]const u8) = .empty;
    var it: Types = .{ .rest = text[1..] };
    while (it.next()) |of| try addLeaf(arena, &found, of);
    try addLeaf(arena, &found, it.rest[1..]);
    return found.items;
}

fn addLeaf(arena: Allocator, found: *std.ArrayList([]const u8), descriptor: []const u8) !void {
    const dotted = try arena.dupe(u8, descriptor);
    std.mem.replaceScalar(u8, dotted, '/', '.');
    const leaf = std.mem.trimStart(u8, dotted, "[");
    if (leaf.len < dotted.len) try found.append(arena, dotted);
    if (leaf[0] == 'L') try found.append(arena, leaf[1 .. leaf.len - 1]);
}

/// `Names` that finds these classes, and for methods `each_class`. The others
/// and the packages have a space on both sides.
pub fn namesClass(arena: Allocator, named: []const Found, each_class: []const Found, others: []const u8, module_names: []const u8, packages: []const u8, versions: []const u8) !classfile.ClassFile {
    const descriptor = "(Ljava/lang/String;)Ljava/lang/Class;";
    // As many as one method can have targets.
    const each = 8;
    var methods: std.ArrayList(library.Method) = .empty;
    for ([_][]const u8{ "find", "declaring" }, [_][]const Found{ named, each_class }) |first, found| {
        var at: usize = 0;
        while (true) {
            const name = if (at == 0) first else try std.fmt.allocPrint(arena, "{s}{d}", .{ first, at });
            var ops: std.ArrayList(Op) = .empty;
            const end = @min(found.len, at + each);
            for (found[at..end], 0..) |it, i| try ops.appendSlice(arena, &.{
                aload_0,                                                                                                                     .{ .string = it.name },
                .{ .call = .{ .opcode = invokevirtual, .class = library.string, .name = "equals", .descriptor = "(Ljava/lang/Object;)Z" } }, branch(ifeq, @intCast(i)),
                .{ .class = .{ .opcode = ldc_w, .name = it.class } },                                                                        areturn,
                .{ .target = @intCast(i) },
            });
            at = end;
            const last = at == found.len;
            if (last) try ops.append(arena, aconst_null) else try ops.appendSlice(arena, &.{ aload_0, call(names, try std.fmt.allocPrint(arena, "{s}{d}", .{ first, at }), descriptor) });
            try ops.append(arena, areturn);
            try methods.append(arena, .{ .flags = acc.static, .name = name, .descriptor = descriptor, .body = .{ .code = ops.items } });
            if (last) break;
        }
    }
    for ([_][]const u8{ "others", "modules", "packages", "versions" }, [_][]const u8{ others, module_names, packages, versions }) |name, text|
        try methods.append(arena, .{ .flags = acc.static, .name = name, .descriptor = "()Ljava/lang/String;", .body = .{ .code = try arena.dupe(Op, &.{ .{ .string = text }, areturn }) } });
    var out = try library.classOf(arena, .{ .name = names, .flags = acc.super | acc.final | acc.synthetic, .methods = methods.items });
    out.is_trusted = true;
    return out;
}

fn call(class: []const u8, name: []const u8, descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = invokestatic, .class = class, .name = name, .descriptor = descriptor } };
}

fn constructor(class: []const u8, descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = invokespecial, .class = class, .name = "<init>", .descriptor = descriptor } };
}

fn cast(class: []const u8) Op {
    return .{ .class = .{ .opcode = checkcast, .name = class } };
}

fn branch(opcode: u8, to: u8) Op {
    return .{ .branch = .{ .opcode = opcode, .to = to } };
}

const sipush = 0x11;
const ldc_w = 0x13;
const ifeq = 0x99;
const getstatic = 0xb2;
const putstatic = 0xb3;
const getfield = 0xb4;
const putfield = 0xb5;
const invokevirtual = 0xb6;
const invokespecial = 0xb7;
const invokestatic = 0xb8;
const new = 0xbb;
const anewarray = 0xbd;
const checkcast = 0xc0;
const ifnonnull = 0xc7;

const aconst_null: Op = .{ .byte = 0x01 };
const aload_0: Op = .{ .byte = 0x2a };
const aload_1: Op = .{ .byte = 0x2b };
const aaload: Op = .{ .byte = 0x32 };
const aastore: Op = .{ .byte = 0x53 };
const dup: Op = .{ .byte = 0x59 };
const areturn: Op = .{ .byte = 0xb0 };
const athrow: Op = .{ .byte = 0xbf };
const method_type = "L" ++ package ++ "Method;";

test classIn {
    var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    try std.testing.expectEqualStrings("a/B$C", (try classIn(a, "a.B$C")).?);
    try std.testing.expectEqualStrings("[[La/B;", (try classIn(a, "[[La.B;")).?);
    try std.testing.expectEqualStrings("[I", (try classIn(a, "[I")).?);
    for ([_][]const u8{ "", "a/B", "a b", "[", "[La.B", "La.B;" }) |text| try std.testing.expectEqual(null, try classIn(a, text));
}

test namesIn {
    var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    for ([_][]const u8{ "", "a.B", "(La.B;", "()", "(V)V" }) |text| {
        const found = try namesIn(a, text);
        try std.testing.expectEqual(1, found.len);
        try std.testing.expectEqualStrings(text, found[0]);
    }
    const found = try namesIn(a, "(I[[La/B;J)La/C$D;");
    try std.testing.expectEqual(3, found.len);
    for ([_][]const u8{ "[[La.B;", "a.B", "a.C$D" }, found) |want, name| try std.testing.expectEqualStrings(want, name);
    try std.testing.expectEqual(0, (try namesIn(a, "(I)V")).len);
}

test Signature {
    var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
    defer arena.deinit();
    const cases = .{
        .{ "Ljava/util/List<Ljava/lang/String;>;", &[_][]const u8{ "java/util/List", "java/lang/String" } },
        .{ "<T:Ljava/lang/Object;L::La/I<TT;>;>Ljava/lang/Object;La/B<TT;[I*+La/C;>;", &[_][]const u8{ "java/lang/Object", "a/I", "java/lang/Object", "a/B", "[I", "a/C" } },
        .{ "<E:La/X;>(TE;[[La/B<TE;>.C<La/D;>.F;I)V^La/G;^TE;", &[_][]const u8{ "a/X", "a/B", "a/B$C", "a/D", "a/B$C$F", "a/G" } },
        .{ "<T:TU;U:[[I>TT;[La/B;[TT;[La/B<[La/C;>;", &[_][]const u8{ "[[I", "[La/B;", "a/B", "[La/C;" } },
        .{ "[", &[_][]const u8{} },
        .{ "[La/B", &[_][]const u8{} },
        .{ "La/B", &[_][]const u8{} },
        .{ "La/B<La/C;>", &[_][]const u8{ "a/B", "a/C" } },
        .{ ">", &[_][]const u8{} },
    };
    inline for (cases) |case| {
        const names_of_it = try Signature.classes(arena.allocator(), case[0]);
        try std.testing.expectEqual(case[1].len, names_of_it.len);
        for (case[1], names_of_it) |want, name| try std.testing.expectEqualStrings(want, name);
    }
}

test Types {
    var it: Types = .{ .rest = "I[[JLa/B;[La/B;)V" };
    for ([_][]const u8{ "I", "[[J", "La/B;", "[La/B;" }) |want| try std.testing.expectEqualStrings(want, it.next().?);
    try std.testing.expectEqual(null, it.next());
    try std.testing.expectEqualStrings("V", it.rest[1..]);
}
