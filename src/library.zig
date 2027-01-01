//! The classes of the Java library that a program can use as if they were in
//! its JAR: `Object`, strings, the two streams of `System`, what `try` closes,
//! what the JVM throws, and what `javac` and small programs need to throw and
//! catch.
//!
//! Each is written here as the class file that would say the same, so the
//! rest of the compiler treats it like any other. Only the methods that are
//! listed exist. A native one is a function in runtime.c, characters.c,
//! fdlibm.c or llvm_emit.zig.
//! A name that starts with `-` is no name in Java: Java does the same in
//! another way.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const classfile = @import("classfile.zig");
const dynamic_zig = @import("dynamic.zig");
const functions = @import("functions.zig");
const streams = @import("streams.zig");
const traces = @import("traces.zig");
const writers = @import("writers.zig");
const formatter = @import("formatter.zig");
const arrays = @import("arrays.zig");
const acc = classfile.acc;

pub const Entry = struct {
    name: []const u8,
    /// Null only for `Object`.
    super: ?[]const u8 = object,
    fields: []const classfile.Field = &.{},
    constructors: []const Constructor = &.{},
    methods: []const Method = &.{},
    interfaces: []const []const u8 = &.{},
    flags: u16 = acc.public | acc.super,
    max_stack: u16 = 9,
};

/// What a constructor of an exception takes. All but those of `Throwable`
/// leave the work to the superclass.
const Constructor = enum {
    nothing,
    message,
    message_and_cause,
    /// The message is what the cause says.
    cause,
    /// The same without a message.
    only_cause,
    /// A message, a cause, whether it can suppress others, and whether it has
    /// a trace.
    all,
    /// The message is made from an index.
    int,
    long,
};

pub const Method = struct {
    flags: u16 = acc.public,
    name: []const u8,
    descriptor: []const u8,
    body: union(enum) {
        native: Native,
        code: []const Op,
        abstract,
    },
    /// A call that can only reach this method does this instead, and so does
    /// not count its arguments.
    direct: ?Native = null,
    /// The descriptors of the locals after the parameters. They need values
    /// before the first target.
    locals: []const []const u8 = &.{},
};

pub const Op = union(enum) {
    /// An instruction without operands.
    byte: u8,
    /// One for the local in this slot.
    local: struct { opcode: u8, slot: u8 },
    /// `ldc_w` of a string.
    string: []const u8,
    /// `ldc_w` or `ldc2_w` of a number.
    number: classfile.Constant,
    /// Of the class with this name, or of this one.
    field: struct { opcode: u8, class: ?[]const u8 = null, name: []const u8, descriptor: []const u8 },
    class: struct { opcode: u8, name: []const u8 },
    /// To the target with this number. There the locals have the types that
    /// they had at the start, and the stack is empty.
    branch: struct { opcode: u8, to: u8 },
    /// Of branches. No instruction.
    target: u8,
    /// A target where an exception of the class goes that is thrown between
    /// the two others. It is on the stack there. Without `to`, the first
    /// handler is the end.
    handler: struct { from: u8, to: ?u8, class: []const u8 },
    /// Of the class with this name, or of this one.
    call: struct { opcode: u8, class: ?[]const u8 = null, name: []const u8, descriptor: []const u8, in_interface: bool = false },
    /// `invokeinterface`.
    interface: struct { class: []const u8, name: []const u8, descriptor: []const u8 },
    /// What `javac` writes for `+`, with the start of the descriptor up to the
    /// last argument.
    text: struct { recipe: []const u8, takes: []const u8 },
    /// What `javac` writes for a lambda: an object of the interface `of`, whose
    /// method calls a static one of this class. That one takes the values from
    /// the stack first, whose descriptors are `takes`.
    lambda: struct { of: []const u8, name: []const u8, descriptor: []const u8, takes: []const u8, method: []const u8, serializable: bool = false },
};

/// A method that is no bytecode. It borrows its arguments, and a reference
/// that it returns has a count for the caller.
pub const Native = struct {
    /// Null if there is nothing to do after the check. Then it returns nothing.
    symbol: ?[]const u8 = null,
    /// llvm_emit.zig always defines it.
    in_ir: bool = false,
    /// Before the call, for the same arguments: the function `check` tells
    /// whether to throw what `zjar_throw_<throw>` makes. llvm_emit.zig defines
    /// the one and declares the other.
    fails: ?struct { check: []const u8, throw: []const u8 } = null,
    /// The trace of what it throws starts at the caller of the method.
    outside: bool = false,
};

/// Comes first in each method that can call itself, directly or not.
pub const check_stack: Native = .{ .fails = .{ .check = "zjar_is_deep", .throw = "too_deep" }, .outside = true };

/// Lets another thread have its turn if one has waited for some time.
pub const poll: Native = .{ .symbol = "zjar_poll", .in_ir = true };

/// `monitorenter` and `monitorexit`, for an object that is not null.
/// Before a `native` method that is `synchronized`: waits until no other thread
/// has locked the object. The method itself cannot lose the turn.
pub const await_unlocked: Native = .{ .symbol = "zjar_await_unlocked", .in_ir = true };
pub const lock: Native = .{ .symbol = "zjar_lock", .in_ir = true };
pub const unlock: Native = .{ .symbol = "zjar_unlock", .in_ir = true, .fails = .{ .check = "zjar_is_not_locked", .throw = "not_locked" } };

pub const object = "java/lang/Object";
pub const thread = "java/lang/Thread";
pub const string = "java/lang/String";
pub const print_stream = "java/io/PrintStream";

const two: []const Constructor = &.{ .nothing, .message };
const five: []const Constructor = &.{ .nothing, .message, .message_and_cause, .cause, .all };
const four: []const Constructor = &.{ .nothing, .message, .message_and_cause, .cause };

/// Copies an array that is not null.
pub const clone_array = "-clone";
/// Copies the fields of an object that is no array.
const clone_object = "-copy";
/// Of the methods of the runtime that move references from one array to another.
pub const clone_symbol = "zjar_clone_array";
pub const clone_object_symbol = "zjar_clone_object";
pub const range_symbol = "zjar_copy_range";
pub const copy_symbol = "zjar_array_copy";

const object_methods = [_]Method{
    .{ .name = "equals", .descriptor = "(Ljava/lang/Object;)Z", .body = .{ .code = &.{ aload_0, aload_1, static("-same", "(Ljava/lang/Object;Ljava/lang/Object;)Z"), ireturn } } },
    .{ .name = "hashCode", .descriptor = "()I", .body = .{ .code = &.{ aload_0, static("-hash", "(Ljava/lang/Object;)I"), ireturn } } },
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{
        aload_0,                                                                   aload_0,
        .{ .call = .{ .opcode = 0xb6, .name = "hashCode", .descriptor = "()I" } }, static("-text", "(Ljava/lang/Object;I)Ljava/lang/String;"),
        areturn,
    } } },
    waits("notify", "()V", &.{ aload_0, iconst_0, staticOf(thread, "notifyFor", "(Ljava/lang/Object;Z)V") }),
    waits("notifyAll", "()V", &.{ aload_0, iconst_1, staticOf(thread, "notifyFor", "(Ljava/lang/Object;Z)V") }),
    waits("wait", "()V", &.{ aload_0, lconst_0, staticOf(thread, "waitOn", "(Ljava/lang/Object;J)V") }),
    waits("wait", "(J)V", &.{ aload_0, lload_1, staticOf(thread, "waitOn", "(Ljava/lang/Object;J)V") }),
    waits("wait", "(JI)V", &.{ aload_0, lload_1, iload_3, staticOf(thread, "waitOn", "(Ljava/lang/Object;JI)V") }),
    helper("-same", "(Ljava/lang/Object;Ljava/lang/Object;)Z", .{ .symbol = "zjar_same" }),
    helper("-hash", "(Ljava/lang/Object;)I", .{ .symbol = "zjar_identity_hash" }),
    helper(clone_array, "(Ljava/lang/Object;)Ljava/lang/Object;", .{ .symbol = clone_symbol }),
    .{ .flags = acc.protected, .name = "clone", .descriptor = "()Ljava/lang/Object;", .body = .{ .code = [_]Op{ aload_0, is("java/lang/Cloneable"), branch(ifne, 0) } ++
        new("java/lang/CloneNotSupportedException", "(Ljava/lang/String;)V", &.{ aload_0, get_class, get_name }) ++ [_]Op{ athrow, target(0), aload_0, static(clone_object, "(Ljava/lang/Object;)Ljava/lang/Object;"), areturn } } },
    helper(clone_object, "(Ljava/lang/Object;)Ljava/lang/Object;", .{ .symbol = clone_object_symbol }),
    helper("-text", "(Ljava/lang/Object;I)Ljava/lang/String;", .{ .symbol = "zjar_object_text" }),
    .{ .flags = acc.public | acc.final, .name = "getClass", .descriptor = "()Ljava/lang/Class;", .body = .{ .code = &.{ aload_0, static(class_of, "(Ljava/lang/Object;)Ljava/lang/Class;"), areturn } }, .direct = class_of_object },
    helper(class_of, "(Ljava/lang/Object;)Ljava/lang/Class;", class_of_object),
};
fn waits(comptime name: []const u8, comptime descriptor: []const u8, comptime code_of: []const Op) Method {
    return .{ .flags = acc.public | acc.final, .name = name, .descriptor = descriptor, .body = .{ .code = code_of ++ [_]Op{@"return"} } };
}
const class_of_object: Native = .{ .symbol = "zjar_class_of", .in_ir = true };

pub const class = "java/lang/Class";
/// These methods need something from program.zig when a program can reach them.
pub const class_of = "-class";
pub const is_instance = "-is";
/// Takes an object of `Class`. llvm_emit.zig writes the body, since only the
/// compiler knows the enum classes of the program.
pub const constants_of = "-constants";

/// The methods that ask one thing, in the order of the bits of `flags`.
pub const class_questions = [_][]const u8{ "isInterface", "isArray", "isPrimitive", "isEnum", "isAnnotation", "isSynthetic", "isMemberClass", "isLocalClass", "isAnonymousClass", "isRecord" };
pub const array_flag = 1 << 1;
pub const primitive_flag = 1 << 2;
pub const enum_flag = 1 << 3;
/// The number of the module of the class, or of that of the elements, comes
/// after the answers. It is 0 for a class that comes with Java.
pub const module_shift = class_questions.len;

const class_texts = [_][]const u8{ "getName", "getSimpleName", "getTypeName", "getCanonicalName", "getPackageName" };
const class_fields = fields: {
    var fields: []const classfile.Field = &.{};
    for (class_texts) |name| fields = fields ++ [_]classfile.Field{hidden(name, "Ljava/lang/String;")};
    break :fields fields ++ [_]classfile.Field{ hidden("super", "Ljava/lang/Class;"), hidden("component", "Ljava/lang/Class;"), hidden("instances", "J"), hidden("links", "J"), hidden("flags", "I"), hidden("number", "I") };
};

const type_descriptor = "java/lang/invoke/TypeDescriptor";
fn bridge(comptime name: []const u8) Method {
    return .{ .flags = acc.public | acc.bridge | acc.synthetic, .name = name, .descriptor = "()L" ++ type_descriptor ++ "$OfField;", .body = .{ .code = &.{ aload_0, call(name, "()Ljava/lang/Class;"), areturn } } };
}

/// Java describes the numbers and the texts by themselves and the others by
/// classes of java.lang.constant that are not here.
const constable = "java/lang/constant/Constable";
fn described(comptime what: ?[]const u8, comptime flags: u16) Method {
    return .{ .flags = flags, .name = "describeConstable", .descriptor = "()Ljava/util/Optional;", .body = .{ .code = if (what) |of| &.{
        .{ .string = "describeConstable of " ++ of }, staticOf("sun/util/resources/Texts", "stop", "(Ljava/lang/String;)V"), aconst_null, areturn,
    } else &.{ aload_0, staticOf("java/util/Optional", "of", "(Ljava/lang/Object;)Ljava/util/Optional;"), areturn } } };
}

const constants: Op = staticOf(class, constants_of, "(Ljava/lang/Class;)[Ljava/lang/Enum;");
const get_name: Op = .{ .call = .{ .opcode = 0xb6, .class = class, .name = "getName", .descriptor = "()Ljava/lang/String;" } };
const get_class: Op = .{ .call = .{ .opcode = 0xb6, .class = object, .name = "getClass", .descriptor = "()Ljava/lang/Class;" } };

/// All objects are constants of the program (llvm_emit.zig), one for each class.
const class_methods = methods: {
    @setEvalBranchQuota(10000);
    var methods: []const Method = &.{};
    for (class_texts) |name| methods = methods ++ [_]Method{.{ .name = name, .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, field(0xb4, hidden(name, "Ljava/lang/String;")), areturn } } }};
    for ([_][]const u8{ "getSuperclass", "getComponentType", "componentType" }, [_][]const u8{ "super", "component", "component" }) |name, from|
        methods = methods ++ [_]Method{.{ .name = name, .descriptor = "()Ljava/lang/Class;", .body = .{ .code = &.{ aload_0, field(0xb4, hidden(from, "Ljava/lang/Class;")), areturn } } }};
    for (class_questions, 0..) |name, bit| methods = methods ++ [_]Method{.{ .name = name, .descriptor = "()Z", .body = .{ .code = &.{ aload_0, field(0xb4, hidden("flags", "I")), bipush, .{ .byte = bit }, iushr, iconst_1, iand, ireturn } } }};
    break :methods methods ++ [_]Method{
        .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{
            aload_0,                     call("isInterface", "()Z"), branch(ifeq, 0),
            .{ .string = "interface " }, aload_0,                    get_name,
            concat,                      areturn,                    target(0),
            aload_0,                     call("isPrimitive", "()Z"), branch(ifeq, 1),
            aload_0,                     get_name,                   areturn,
            target(1),                   .{ .string = "class " },    aload_0,
            get_name,                    concat,                     areturn,
        } } },
        // Assertions are off, as in Java without `-ea`.
        .{ .name = "desiredAssertionStatus", .descriptor = "()Z", .body = .{ .code = &.{ iconst_0, ireturn } } },
        .{ .name = "isInstance", .descriptor = "(Ljava/lang/Object;)Z", .body = .{ .code = &.{ aload_0, aload_1, static(is_instance, "(Ljava/lang/Class;Ljava/lang/Object;)Z"), ireturn } } },
        helper(is_instance, "(Ljava/lang/Class;Ljava/lang/Object;)Z", .{ .symbol = "zjar_is_instance", .in_ir = true }),
        linked("getInterfaces", "()[Ljava/lang/Class;", "interfaces", areturn),
        linked("getDeclaringClass", "()Ljava/lang/Class;", "declaring", areturn),
        linked("getEnclosingClass", "()Ljava/lang/Class;", "enclosing", areturn),
        linked("getModifiers", "()I", "modifiers", ireturn),
        linked("getPackage", "()Ljava/lang/Package;", "inPackage", areturn),
        linked("descriptorString", "()Ljava/lang/String;", "descriptor", areturn),
        // Only what a program makes while it runs is hidden.
        .{ .name = "isHidden", .descriptor = "()Z", .body = .{ .code = &.{ iconst_0, ireturn } } },
        linked("isAssignableFrom", "(Ljava/lang/Class;)Z", "isAssignable", ireturn),
        linked("asSubclass", "(Ljava/lang/Class;)Ljava/lang/Class;", "asSubclass", areturn),
        .{ .name = "cast", .descriptor = "(Ljava/lang/Object;)Ljava/lang/Object;", .body = .{ .code = [_]Op{
            aload_1, branch(ifnull, 0), aload_0, aload_1, call("isInstance", "(Ljava/lang/Object;)Z"), branch(ifne, 0),
        } ++ new("java/lang/ClassCastException", "(Ljava/lang/String;)V", &.{
            .{ .string = "Cannot cast " }, aload_1, get_class, get_name, concat, .{ .string = " to " }, concat, aload_0, get_name, concat,
        }) ++ [_]Op{ athrow, target(0), aload_1, areturn } } },
        .{ .name = "getResourceAsStream", .descriptor = "(Ljava/lang/String;)Ljava/io/InputStream;", .body = .{ .code = name_from_root ++ [_]Op{ streams.open_resource, areturn } } },
        .{ .name = "getResource", .descriptor = "(Ljava/lang/String;)Ljava/net/URL;", .body = .{ .code = name_from_root ++ [_]Op{ staticOf("java/lang/ClassLoader", "address", "(Ljava/lang/String;I)Ljava/net/URL;"), areturn } } },
        .{ .name = "getClassLoader", .descriptor = "()Ljava/lang/ClassLoader;", .body = .{ .code = &.{
            aload_0, field(0xb4, hidden("flags", "I")), bipush, .{ .byte = module_shift }, iushr, staticOf("java/lang/ClassLoader", "of", "(I)Ljava/lang/ClassLoader;"), areturn,
        } } },
        found("forName", "(Ljava/lang/String;)Ljava/lang/Class;", &.{aload_0}),
        found("forName", "(Ljava/lang/String;ZLjava/lang/ClassLoader;)Ljava/lang/Class;", &.{ aload_0, iload_1, aload_2 }),
        member("newInstance", "()Ljava/lang/Object;"),
        member("getFields", "()[Ljava/lang/reflect/Field;"),
        member("getField", "(Ljava/lang/String;)Ljava/lang/reflect/Field;"),
        member("getDeclaredFields", "()[Ljava/lang/reflect/Field;"),
        member("getDeclaredField", "(Ljava/lang/String;)Ljava/lang/reflect/Field;"),
        member("getMethods", "()[Ljava/lang/reflect/Method;"),
        member("getMethod", "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;"),
        member("getDeclaredMethods", "()[Ljava/lang/reflect/Method;"),
        member("getDeclaredMethod", "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;"),
        member("getConstructors", "()[Ljava/lang/reflect/Constructor;"),
        member("getConstructor", "([Ljava/lang/Class;)Ljava/lang/reflect/Constructor;"),
        member("getDeclaredConstructors", "()[Ljava/lang/reflect/Constructor;"),
        member("getDeclaredConstructor", "([Ljava/lang/Class;)Ljava/lang/reflect/Constructor;"),
        member("getRecordComponents", "()[Ljava/lang/reflect/RecordComponent;"),
        member("getAnnotation", "(Ljava/lang/Class;)Ljava/lang/annotation/Annotation;"),
        member("isAnnotationPresent", "(Ljava/lang/Class;)Z"),
        member("getAnnotations", "()[Ljava/lang/annotation/Annotation;"),
        member("getAnnotationsByType", "(Ljava/lang/Class;)[Ljava/lang/annotation/Annotation;"),
        member("getDeclaredAnnotation", "(Ljava/lang/Class;)Ljava/lang/annotation/Annotation;"),
        member("getDeclaredAnnotationsByType", "(Ljava/lang/Class;)[Ljava/lang/annotation/Annotation;"),
        member("getDeclaredAnnotations", "()[Ljava/lang/annotation/Annotation;"),
        member("getTypeParameters", "()[Ljava/lang/reflect/TypeVariable;"),
        member("getGenericSuperclass", "()Ljava/lang/reflect/Type;"),
        member("getGenericInterfaces", "()[Ljava/lang/reflect/Type;"),
        member("toGenericString", "()Ljava/lang/String;"),
        member("arrayType", "()Ljava/lang/Class;"),
        bridge("arrayType"),
        bridge("componentType"),
        member("getDeclaredClasses", "()[Ljava/lang/Class;"),
        member("getClasses", "()[Ljava/lang/Class;"),
        member("getEnclosingMethod", "()Ljava/lang/reflect/Method;"),
        member("getEnclosingConstructor", "()Ljava/lang/reflect/Constructor;"),
        member("isSealed", "()Z"),
        member("getPermittedSubclasses", "()[Ljava/lang/Class;"),
        .{ .name = "getEnumConstants", .descriptor = "()[Ljava/lang/Object;", .body = .{ .code = &.{ aload_0, constants, areturn } } },
        .{ .flags = acc.static, .name = constants_of, .descriptor = "(Ljava/lang/Class;)[Ljava/lang/Enum;", .body = .{ .code = &.{ aconst_null, areturn } } },
    };
};

/// What a method of `Class` with the name of a resource gives to one that finds
/// it: the name from the root, and the number of the module.
const name_from_root = &[_]Op{
    aload_1,            .{ .string = "Cannot invoke \"String.startsWith(String)\" because \"name\" is null" }, staticOf("java/util/Arrays", "-need", "(Ljava/lang/Object;Ljava/lang/String;)V"), aload_1,
    .{ .string = "/" }, virtualOf(string, "startsWith", "(Ljava/lang/String;)Z"),                              branch(ifeq, 0),                                                                  aload_1,
    iconst_1,           virtualOf(string, "substring", "(I)Ljava/lang/String;"),                               astore_1,                                                                         branch(goto, 1),
    target(0),          aload_0,                                                                               call("getPackageName", "()Ljava/lang/String;"),                                   virtualOf(string, "isEmpty", "()Z"),
    branch(ifne, 1),    aload_0,                                                                               call("getPackageName", "()Ljava/lang/String;"),                                   bipush,
    .{ .byte = '.' },   bipush,                                                                                .{ .byte = '/' },                                                                 virtualOf(string, "replace", "(CC)Ljava/lang/String;"),
    .{ .string = "/" }, concat,                                                                                aload_1,                                                                          concat,
    astore_1,           branch(goto, 1),                                                                       target(1),                                                                        aload_1,
    aload_0,            field(0xb4, hidden("flags", "I")),                                                     bipush,                                                                           .{ .byte = module_shift },
    iushr,
};

pub const class_links = "java/lang/ClassLinks";
pub const members = "java/lang/reflect/Members";
/// Finds what serial.zig makes.
pub const forms = "java/io/Forms";

/// The methods whose bodies llvm_emit.zig writes, since only the compiler knows
/// all classes of the program: `constants_of`, the last two of Forms.java, and the
/// others of Members.java.
pub const Written = enum { constants, fields, methods, constructors, initialize, call, field, nest, caller, proxy, annotations, signature, nested, array, form, known };

pub fn written(class_name: []const u8, name: []const u8) ?Written {
    if (std.mem.eql(u8, class_name, class)) return if (std.mem.eql(u8, name, constants_of)) .constants else null;
    if (std.mem.eql(u8, class_name, forms)) return if (std.mem.eql(u8, name, "form")) .form else if (std.mem.eql(u8, name, "known")) .known else null;
    if (!std.mem.eql(u8, class_name, members)) return null;
    // Others of the same name have bodies.
    return for (std.enums.values(Written)) |it| {
        if (std.mem.eql(u8, name, @tagName(it))) break it;
    } else null;
}

/// The methods that use a member or say whether that is allowed.
pub fn asksCaller(class_name: []const u8, name: []const u8) bool {
    for ([_][]const u8{ "Method", "Field", "Constructor", "AccessibleObject" }) |of| if (std.mem.startsWith(u8, class_name, "java/lang/reflect/") and std.mem.eql(u8, class_name["java/lang/reflect/".len..], of)) return true;
    if (std.mem.eql(u8, name, "newUpdater")) return std.mem.startsWith(u8, class_name, concurrent ++ "atomic/Atomic");
    if (std.mem.eql(u8, name, "invokeDefault")) return std.mem.eql(u8, class_name, "java/lang/reflect/InvocationHandler");
    if (std.mem.eql(u8, name, "lookup")) return std.mem.eql(u8, class_name, "java/lang/invoke/MethodHandles");
    return std.mem.eql(u8, class_name, class) and std.mem.eql(u8, name, "newInstance");
}

/// A method of `Class` that ClassLinks.java has.
fn linked(comptime name: []const u8, comptime descriptor: []const u8, comptime there: []const u8, comptime return_it: Op) Method {
    const args: []const Op = if (descriptor[1] == ')') &.{aload_0} else &.{ aload_0, aload_1 };
    return .{ .name = name, .descriptor = descriptor, .body = .{ .code = args ++ [_]Op{ staticOf(class_links, there, "(Ljava/lang/Class;" ++ descriptor[1..]), return_it } } };
}

/// The same for one that Members.java has.
fn member(comptime name: []const u8, comptime descriptor: []const u8) Method {
    const slots = classfile.methodDescriptorSlots(descriptor).?;
    return .{ .name = name, .descriptor = descriptor, .body = .{ .code = ([_]Op{ aload_0, aload_1, aload_2 })[0 .. 1 + slots] ++ [_]Op{ staticOf(members, name, "(Ljava/lang/Class;" ++ descriptor[1..]), if (descriptor[descriptor.len - 1] == 'Z') ireturn else areturn } } };
}

fn found(comptime name: []const u8, comptime descriptor: []const u8, comptime args: []const Op) Method {
    return .{ .flags = acc.public | acc.static, .name = name, .descriptor = descriptor, .body = .{ .code = args ++ [_]Op{ staticOf(members, name, descriptor), areturn } } };
}

/// The descriptor of an array of what `primitiveType` gives.
pub fn arrayOfPrimitive(name: []const u8) ?[]const u8 {
    inline for ("BCDFIJSZ") |c| if (std.mem.eql(u8, name, primitiveType(c))) return "[" ++ .{c};
    return null;
}

/// What the name of a primitive type is among the names of classes. No class
/// has a dot in its name.
pub fn primitiveType(descriptor: u8) []const u8 {
    return switch (descriptor) {
        'B' => ".byte",
        'C' => ".char",
        'D' => ".double",
        'F' => ".float",
        'I' => ".int",
        'J' => ".long",
        'S' => ".short",
        'Z' => ".boolean",
        'V' => ".void",
        else => unreachable,
    };
}

pub fn isPrimitive(name: []const u8) bool {
    return name[0] == '.';
}

/// Whether a read of the field is a call of `lock_method`.
pub fn isLock(class_name: []const u8, field_name: []const u8) bool {
    return std.mem.eql(u8, field_name, streams.lock_field.name) and (std.mem.eql(u8, class_name, "java/io/Reader") or std.mem.eql(u8, class_name, streams.writer_name));
}
pub const lock_method = streams.lock_method;

/// The primitive type that a static field stands for: `int.class` is
/// `Integer.TYPE`.
pub fn typeOf(class_name: []const u8, field_name: []const u8) ?[]const u8 {
    if (!std.mem.eql(u8, field_name, "TYPE")) return null;
    const names = [_]struct { []const u8, u8 }{
        .{ "Byte", 'B' }, .{ "Character", 'C' }, .{ "Double", 'D' },  .{ "Float", 'F' }, .{ integer["java/lang/".len..], 'I' },
        .{ "Long", 'J' }, .{ "Short", 'S' },     .{ "Boolean", 'Z' }, .{ "Void", 'V' },
    };
    for (names) |it| if (std.mem.startsWith(u8, class_name, "java/lang/") and std.mem.eql(u8, class_name["java/lang/".len..], it[0])) return primitiveType(it[1]);
    return null;
}
const type_field: classfile.Field = .{ .access_flags = acc.public | acc.static | acc.final, .name = "TYPE", .descriptor = "Ljava/lang/Class;", .attributes = &.{} };

fn helper(name: []const u8, descriptor: []const u8, native_code: Native) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .body = .{ .native = native_code } };
}

/// A method that returns an `int`, `char` or `boolean` from native code and can
/// be in the table of a class. The helper takes `this` as an argument too.
fn wrapped(comptime name: []const u8, comptime descriptor: []const u8, comptime helper_descriptor: []const u8, comptime loads: []const Op, comptime native_code: Native) [2]Method {
    return .{
        .{ .name = name, .descriptor = descriptor, .direct = native_code, .body = .{ .code = loads ++ [_]Op{ static("-" ++ name, helper_descriptor), ireturn } } },
        helper("-" ++ name, helper_descriptor, native_code),
    };
}

/// Calls a method of the same class.
fn static(name: []const u8, descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb8, .name = name, .descriptor = descriptor } };
}

const string_methods = pairs(&.{aload_0}, &.{ aload_0, length }) ++ textStreams(string, "", &.{ "chars", "codePoints", "lines" }) ++ textEdits() ++ wrapped("length", "()I", "(Ljava/lang/String;)I", &.{aload_0}, .{ .symbol = "zjar_length", .in_ir = true }) ++
    wrapped("isEmpty", "()Z", "(Ljava/lang/String;)Z", &.{aload_0}, .{ .symbol = "zjar_is_empty", .in_ir = true }) ++
    wrapped("charAt", "(I)C", "(Ljava/lang/String;I)C", &.{ aload_0, iload_1 }, .{ .symbol = "zjar_char_at", .in_ir = true, .fails = .{ .check = "zjar_has_no", .throw = "char_at" } }) ++
    wrapped("equals", "(Ljava/lang/Object;)Z", "(Ljava/lang/String;Ljava/lang/Object;)Z", &.{ aload_0, aload_1 }, .{ .symbol = "zjar_string_equals" }) ++
    wrapped("hashCode", "()I", "(Ljava/lang/String;)I", &.{aload_0}, .{ .symbol = "zjar_string_hash" }) ++ [_]Method{
    .{ .flags = acc.public | acc.bridge | acc.synthetic, .name = "compareTo", .descriptor = "(Ljava/lang/Object;)I", .body = .{ .code = &.{
        aload_0,                                                                                      aload_1, .{ .class = .{ .opcode = 0xc0, .name = string } },
        .{ .call = .{ .opcode = 0xb6, .name = "compareTo", .descriptor = "(Ljava/lang/String;)I" } }, ireturn,
    } } },
    .{ .name = "compareTo", .descriptor = "(Ljava/lang/String;)I", .body = .{ .native = .{ .symbol = "zjar_string_compare", .fails = .{ .check = "zjar_is_not_there", .throw = "compare" } } } },
    .{ .name = "concat", .descriptor = "(Ljava/lang/String;)Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_string_concat", .fails = .{ .check = "zjar_is_not_there", .throw = "concat" } } } },
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, areturn } } },
    valueOf("I", "int"),
    valueOf("J", "long"),
    valueOf("F", "float"),
    valueOf("D", "double"),
    valueOf("C", "char"),
    // Java returns these constants too.
    .{ .flags = acc.public | acc.static, .name = "valueOf", .descriptor = "(Z)Ljava/lang/String;", .body = .{ .code = &.{ iload_0, branch(ifeq, 0), .{ .string = "true" }, areturn, target(0), .{ .string = "false" }, areturn } } },
    .{ .flags = acc.public | acc.static, .name = "valueOf", .descriptor = "([C)Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_string_of_chars", .fails = .{ .check = "zjar_is_null", .throw = "no_value" } } } },
    .{
        .flags = acc.public | acc.static,
        .name = "valueOf",
        .descriptor = "(Ljava/lang/Object;)Ljava/lang/String;",
        .body = .{
            .code = &.{
                aload_0,                                                                                                     branch(ifnonnull, 0),
                .{ .string = "null" },                                                                                       areturn,
                target(0),                                                                                                   aload_0,
                .{ .call = .{ .opcode = 0xb6, .class = object, .name = "toString", .descriptor = "()Ljava/lang/String;" } }, areturn,
            },
        },
    },
};

/// library/java/util/CaseRules.java has the languages with other cases.
fn inLocale(comptime name: []const u8) Method {
    return .{ .name = name, .descriptor = "(Ljava/util/Locale;)Ljava/lang/String;", .body = .{ .code = [_]Op{ aload_1, branch(ifnonnull, 0) } ++ new("java/lang/NullPointerException", "()V", &.{}) ++
        [_]Op{ athrow, target(0), aload_0, aload_1, .{ .call = .{ .opcode = 0xb8, .class = "java/util/CaseRules", .name = name, .descriptor = "(Ljava/lang/String;Ljava/util/Locale;)Ljava/lang/String;" } }, areturn } } };
}

const length: Op = static("-length", "(Ljava/lang/String;)I");
const empty: Op = .{ .string = "" };
const cut: Op = static("-cut", "(Ljava/lang/String;IILjava/lang/String;)Ljava/lang/String;");
const strip: Op = static("-strip", "(Ljava/lang/String;ILjava/lang/String;)Ljava/lang/String;");
const starts: Op = static("-starts", "(Ljava/lang/String;Ljava/lang/String;I)Z");
const index_of: Op = static("-index", "(Ljava/lang/String;Ljava/lang/String;I)I");
const last_index_of: Op = static("-last", "(Ljava/lang/String;Ljava/lang/String;I)I");
const begin_end: Op = static("-begin-end", "(III)V");
const copy: Op = static("-copy", "(Ljava/lang/String;)Ljava/lang/String;");
const no_character: Op = static("-no-character", "([III)I");
const offset_count: Op = static("-offset-count", "(III)V");

const missing: Native = .{ .fails = .{ .check = "zjar_is_nothing", .throw = "missing" } };

/// Pushes the argument, after the check that Java makes for it by using it.
fn need(comptime load: Op, comptime text: []const u8) [4]Op {
    return .{ load, .{ .string = text ++ " is null" }, static("-need", "(Ljava/lang/Object;Ljava/lang/String;)V"), load };
}

/// Java also returns the string itself or the constant "" where it can.
/// The methods that take a regular expression. library/java/util/regex/Strings.java
/// has them.
const pattern_methods = [_]Method{
    .{ .name = "matches", .descriptor = "(Ljava/lang/String;)Z", .body = .{ .code = &.{ aload_0, aload_1, ofPatterns("matches", "(Ljava/lang/String;Ljava/lang/String;)Z"), ireturn } } },
    .{ .name = "replaceFirst", .descriptor = "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", .body = .{ .code = &.{ aload_0, aload_1, aload_2, ofPatterns("replaceFirst", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"), areturn } } },
    .{ .name = "replaceAll", .descriptor = "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", .body = .{ .code = &.{ aload_0, aload_1, aload_2, ofPatterns("replaceAll", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"), areturn } } },
    .{ .name = "split", .descriptor = "(Ljava/lang/String;)[Ljava/lang/String;", .body = .{ .code = &.{ aload_0, aload_1, iconst_0, ofPatterns("split", "(Ljava/lang/String;Ljava/lang/String;I)[Ljava/lang/String;"), areturn } } },
    .{ .name = "split", .descriptor = "(Ljava/lang/String;I)[Ljava/lang/String;", .body = .{ .code = &.{ aload_0, aload_1, iload_2, ofPatterns("split", "(Ljava/lang/String;Ljava/lang/String;I)[Ljava/lang/String;"), areturn } } },
};

fn ofPatterns(name: []const u8, descriptor: []const u8) Op {
    return staticOf("java/util/regex/Strings", name, descriptor);
}

const search_methods = [_]Method{
    // Throws a NullPointerException with the text if the object is null.
    helper("-need", "(Ljava/lang/Object;Ljava/lang/String;)V", missing),
    // Of a string with this length: from here to there, or so many from here.
    helper("-begin-end", "(III)V", .{ .fails = .{ .check = "zjar_is_no_range", .throw = "range" } }),
    helper("-offset-count", "(III)V", .{ .fails = .{ .check = "zjar_is_no_part", .throw = "part" } }),

    .{ .name = "substring", .descriptor = "(I)Ljava/lang/String;", .body = .{ .code = &.{
        aload_0, iload_1,                                                                                       aload_0,
        length,  .{ .call = .{ .opcode = 0xb6, .name = "substring", .descriptor = "(II)Ljava/lang/String;" } }, areturn,
    } } },
    .{ .name = "substring", .descriptor = "(II)Ljava/lang/String;", .body = .{ .code = &.{
        iload_1, iload_2, aload_0, length, begin_end,
        aload_0, iload_1, iload_2, empty,  cut,
        areturn,
    } } },
    .{ .name = "subSequence", .descriptor = "(II)Ljava/lang/CharSequence;", .body = .{ .code = &.{
        aload_0, iload_1, iload_2, .{ .call = .{ .opcode = 0xb6, .name = "substring", .descriptor = "(II)Ljava/lang/String;" } }, areturn,
    } } },
    helper("-cut", "(Ljava/lang/String;IILjava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_string_cut" }),
    .{ .name = "trim", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, iconst_0, empty, strip, areturn } } },
    .{ .name = "strip", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, iconst_3, empty, strip, areturn } } },
    .{ .name = "stripLeading", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, iconst_1, empty, strip, areturn } } },
    .{ .name = "stripTrailing", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, iconst_2, empty, strip, areturn } } },
    // 1 for the start, 2 for the end, 0 for both as `trim` does it.
    helper("-strip", "(Ljava/lang/String;ILjava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_string_strip" }),
    .{ .name = "isBlank", .descriptor = "()Z", .body = .{ .native = .{ .symbol = "zjar_string_is_blank" } } },

    .{ .name = "startsWith", .descriptor = "(Ljava/lang/String;)Z", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot invoke \"String.length()\" because \"prefix\"") ++ [_]Op{ iconst_0, starts, ireturn }) } },
    .{ .name = "startsWith", .descriptor = "(Ljava/lang/String;I)Z", .body = .{ .code = &([_]Op{ iload_2, branch(ifge, 0), iconst_0, ireturn, target(0), aload_0 } ++ need(aload_1, "Cannot invoke \"String.length()\" because \"prefix\"") ++ [_]Op{ iload_2, starts, ireturn }) } },
    .{ .name = "endsWith", .descriptor = "(Ljava/lang/String;)Z", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot invoke \"String.length()\" because \"suffix\"") ++ [_]Op{ aload_0, length, aload_1, length, isub, starts, ireturn }) } },
    helper("-starts", "(Ljava/lang/String;Ljava/lang/String;I)Z", .{ .symbol = "zjar_string_starts" }),
    .{ .name = "regionMatches", .descriptor = "(ILjava/lang/String;II)Z", .body = .{ .code = &([_]Op{ aload_0, iload_1 } ++ need(aload_2, "Cannot read field \"value\" because \"other\"") ++ [_]Op{iload_3} ++ iload_4 ++ [_]Op{ static("-matches", "(Ljava/lang/String;ILjava/lang/String;II)Z"), ireturn }) } },
    helper("-matches", "(Ljava/lang/String;ILjava/lang/String;II)Z", .{ .symbol = "zjar_string_matches" }),
    .{ .name = "regionMatches", .descriptor = "(ZILjava/lang/String;II)Z", .body = .{ .code = &([_]Op{ iload_1, branch(ifne, 0), aload_0, iload_2, aload_3 } ++ iload_4 ++ iload_5 ++
        [_]Op{ call("regionMatches", "(ILjava/lang/String;II)Z"), ireturn, target(0), aload_0, iload_2 } ++ iload_4 ++ iload_5 ++ [_]Op{ static("-inside", "(Ljava/lang/String;III)Z"), branch(ifne, 1), iconst_0, ireturn, target(1), aload_0, iload_2 } ++
        need(aload_3, "Cannot invoke \"String.length()\" because \"other\"") ++ iload_4 ++ iload_5 ++
        [_]Op{ static("-matches-any-case", "(Ljava/lang/String;ILjava/lang/String;II)Z"), ireturn }) } },
    // Java finds these errors before it looks at the other string.
    helper("-inside", "(Ljava/lang/String;III)Z", .{ .symbol = "zjar_character_inside" }),
    helper("-matches-any-case", "(Ljava/lang/String;ILjava/lang/String;II)Z", .{ .symbol = "zjar_character_matches" }),
    .{ .name = "equalsIgnoreCase", .descriptor = "(Ljava/lang/String;)Z", .body = .{ .native = .{ .symbol = "zjar_character_same_strings" } } },
    .{ .name = "compareToIgnoreCase", .descriptor = "(Ljava/lang/String;)I", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot read field \"value\" because \"s2\"") ++
        [_]Op{ static("-compare-any-case", "(Ljava/lang/String;Ljava/lang/String;)I"), ireturn }) } },
    helper("-compare-any-case", "(Ljava/lang/String;Ljava/lang/String;)I", .{ .symbol = "zjar_character_compare_strings" }),
    .{ .name = "toUpperCase", .descriptor = "()Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_character_upper_string" } } },
    .{ .name = "toLowerCase", .descriptor = "()Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_character_lower_string" } } },
    inLocale("toUpperCase"),
    inLocale("toLowerCase"),

    .{ .name = "indexOf", .descriptor = "(I)I", .body = .{ .code = &.{ aload_0, iload_1, iconst_0, static("-find", "(Ljava/lang/String;II)I"), ireturn } } },
    .{ .name = "indexOf", .descriptor = "(II)I", .body = .{ .code = &.{ aload_0, iload_1, iload_2, static("-find", "(Ljava/lang/String;II)I"), ireturn } } },
    helper("-find", "(Ljava/lang/String;II)I", .{ .symbol = "zjar_string_find" }),
    .{ .name = "lastIndexOf", .descriptor = "(I)I", .body = .{ .code = &.{ aload_0, iload_1, aload_0, length, static("-find-last", "(Ljava/lang/String;II)I"), ireturn } } },
    .{ .name = "lastIndexOf", .descriptor = "(II)I", .body = .{ .code = &.{ aload_0, iload_1, iload_2, static("-find-last", "(Ljava/lang/String;II)I"), ireturn } } },
    helper("-find-last", "(Ljava/lang/String;II)I", .{ .symbol = "zjar_string_find_last" }),
    .{ .name = "indexOf", .descriptor = "(Ljava/lang/String;)I", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot invoke \"String.coder()\" because \"str\"") ++ [_]Op{ iconst_0, index_of, ireturn }) } },
    .{ .name = "indexOf", .descriptor = "(Ljava/lang/String;I)I", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot read field \"value\" because \"tgtStr\"") ++ [_]Op{ iload_2, index_of, ireturn }) } },
    helper("-index", "(Ljava/lang/String;Ljava/lang/String;I)I", .{ .symbol = "zjar_string_index" }),
    .{ .name = "lastIndexOf", .descriptor = "(Ljava/lang/String;)I", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot read field \"value\" because \"tgtStr\"") ++ [_]Op{ aload_0, length, last_index_of, ireturn }) } },
    .{ .name = "lastIndexOf", .descriptor = "(Ljava/lang/String;I)I", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot read field \"value\" because \"tgtStr\"") ++ [_]Op{ iload_2, last_index_of, ireturn }) } },
    helper("-last", "(Ljava/lang/String;Ljava/lang/String;I)I", .{ .symbol = "zjar_string_last_index" }),
    .{ .name = "contains", .descriptor = "(Ljava/lang/CharSequence;)Z", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot invoke \"java.lang.CharSequence.toString()\" because \"s\"") ++ [_]Op{
        sequence_text, .{ .call = .{ .opcode = 0xb6, .name = "indexOf", .descriptor = "(Ljava/lang/String;)I" } }, branch(iflt, 0), iconst_1, ireturn, target(0), iconst_0, ireturn,
    }) } },

    .{ .name = "replace", .descriptor = "(CC)Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_string_replace_char" } } },
    .{ .name = "replace", .descriptor = "(Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Ljava/lang/String;", .body = .{ .code = &([_]Op{aload_0} ++
        need(aload_1, "Cannot invoke \"java.lang.CharSequence.toString()\" because \"target\"") ++ [_]Op{sequence_text} ++
        need(aload_2, "Cannot invoke \"java.lang.CharSequence.toString()\" because \"replacement\"") ++ [_]Op{
        sequence_text, static("-replace", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"), areturn,
    }) } },
    .{ .flags = acc.private | acc.static, .name = "-replace", .descriptor = "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", .body = .{ .code = &([_]Op{aload_0} ++
        need(aload_1, "Cannot invoke \"String.length()\" because \"trgtStr\"") ++
        need(aload_2, "Cannot invoke \"String.length()\" because \"replStr\"") ++ [_]Op{
        empty, static("-replaced", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"), areturn,
    }) } },
    helper("-replaced", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_string_replace" }),
    .{ .name = "repeat", .descriptor = "(I)Ljava/lang/String;", .body = .{ .code = [_]Op{ iload_1, branch(ifge, 0) } ++
        new("java/lang/IllegalArgumentException", "(Ljava/lang/String;)V", &.{ .{ .string = "count is negative: " }, iload_1, valueOfInt, .{ .call = .{ .opcode = 0xb6, .name = "concat", .descriptor = "(Ljava/lang/String;)Ljava/lang/String;" } } }) ++ [_]Op{
        athrow, target(0), aload_0, iload_1, empty, static("-repeated", "(Ljava/lang/String;ILjava/lang/String;)Ljava/lang/String;"), areturn,
    } } },
    helper("-repeated", "(Ljava/lang/String;ILjava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_string_repeat" }),

    .{ .name = "toCharArray", .descriptor = "()[C", .body = .{ .code = &.{ aload_0, aload_0, length, newarray, char, static("-filled", "(Ljava/lang/String;[C)[C"), areturn } } },
    helper("-filled", "(Ljava/lang/String;[C)[C", .{ .symbol = "zjar_string_chars" }),
    .{ .name = "getChars", .descriptor = "(II[CI)V", .body = .{ .code = &([_]Op{ iload_1, iload_2, aload_0, length, begin_end } ++ iload_4 ++ [_]Op{ iload_2, iload_1, isub } ++
        need(aload_3, "Cannot read the array length because \"dst\"") ++ [_]Op{ arraylength, offset_count, aload_0, iload_1, iload_2, aload_3 } ++ iload_4 ++
        [_]Op{ static("-copy", "(Ljava/lang/String;II[CI)V"), @"return" }) } },
    helper("-copy", "(Ljava/lang/String;II[CI)V", .{ .symbol = "zjar_string_copy" }),
    // The constructors, as `Call.made` in bytecode.zig says. Each makes a new
    // string, also an empty one.
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ empty, copy, areturn } } },
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "(Ljava/lang/String;)Ljava/lang/String;", .body = .{ .code = &(need(aload_0, "Cannot read field \"value\" because \"original\"") ++ [_]Op{ copy, areturn }) } },
    helper("-copy", "(Ljava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_string_of_chars" }),
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([C)Ljava/lang/String;", .body = .{ .code = &.{ aload_0, static("valueOf", "([C)Ljava/lang/String;"), areturn } } },
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([CII)Ljava/lang/String;", .body = .{ .code = &.{ aload_0, iload_1, iload_2, static("valueOf", "([CII)Ljava/lang/String;"), areturn } } },
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([III)Ljava/lang/String;", .body = .{ .code = [_]Op{ iload_1, iload_2 } ++
        need(aload_0, "Cannot read the array length because \"codePoints\"") ++ [_]Op{ arraylength, offset_count, aload_0, iload_1, iload_2, no_character, branch(iflt, 0) } ++
        new("java/lang/IllegalArgumentException", "(Ljava/lang/String;)V", &.{ aload_0, aload_0, iload_1, iload_2, no_character, iaload, valueOfInt }) ++
        [_]Op{ athrow, target(0), aload_0, iload_1, iload_2, static("-characters", "([III)Ljava/lang/String;"), areturn } } },
    helper("-no-character", "([III)I", .{ .symbol = "zjar_no_character_at" }),
    helper("-characters", "([III)Ljava/lang/String;", .{ .symbol = "zjar_string_of_characters" }),
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "(Ljava/lang/StringBuilder;)Ljava/lang/String;", .body = .{ .code = &(need(aload_0, "Cannot invoke \"java.lang.AbstractStringBuilder.getValue()\" because \"asb\"") ++ [_]Op{ static("-built", "(Ljava/lang/StringBuilder;)Ljava/lang/String;"), areturn }) } },
    helper("-built", "(Ljava/lang/StringBuilder;)Ljava/lang/String;", .{ .symbol = "zjar_string_of_builder" }),
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "(Ljava/lang/StringBuffer;)Ljava/lang/String;", .body = .{ .code = &(need(aload_0, "Cannot invoke \"java.lang.StringBuffer.toString()\" because \"buffer\"") ++ [_]Op{ .{ .call = .{ .opcode = 0xb6, .class = buffer, .name = "toString", .descriptor = "()Ljava/lang/String;" } }, areturn }) } },
    .{ .name = "intern", .descriptor = "()Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_string_intern" } } },
    .{ .name = "contentEquals", .descriptor = "(Ljava/lang/StringBuffer;)Z", .body = .{ .code = &.{ aload_0, aload_1, call("contentEquals", "(Ljava/lang/CharSequence;)Z"), ireturn } } },
    .{ .name = "contentEquals", .descriptor = "(Ljava/lang/CharSequence;)Z", .body = .{ .code = &(need(aload_1, "Cannot invoke \"java.lang.CharSequence.length()\" because \"cs\"") ++ [_]Op{
        sequence_length, aload_0,   length,   branch(if_icmpne, 0), aload_0, aload_1, iconst_0, static("-same", "(Ljava/lang/String;Ljava/lang/CharSequence;I)Z"),
        ireturn,         target(0), iconst_0, ireturn,
    }) } },
    // From this index on. The lengths are the same.
    .{ .flags = acc.private | acc.static, .name = "-same", .descriptor = "(Ljava/lang/String;Ljava/lang/CharSequence;I)Z", .body = .{ .code = &.{
        target(0),              iload_2, aload_0,   length,                                                                           branch(if_icmplt, 1),
        iconst_1,               ireturn, target(1), aload_0,                                                                          iload_2,
        call("charAt", "(I)C"), aload_1, iload_2,   .{ .interface = .{ .class = sequence, .name = "charAt", .descriptor = "(I)C" } }, branch(if_icmpne, 2),
        iinc,                   slot_2,  by_1,      branch(goto, 0),                                                                  target(2),
        iconst_0,               ireturn,
    } } },
    .{ .flags = acc.public | acc.static, .name = "copyValueOf", .descriptor = "([C)Ljava/lang/String;", .body = .{ .code = &.{ aload_0, static("valueOf", "([C)Ljava/lang/String;"), areturn } } },
    .{ .flags = acc.public | acc.static, .name = "copyValueOf", .descriptor = "([CII)Ljava/lang/String;", .body = .{ .code = &.{ aload_0, iload_1, iload_2, static("valueOf", "([CII)Ljava/lang/String;"), areturn } } },
    .{ .flags = acc.public | acc.static, .name = "valueOf", .descriptor = "([CII)Ljava/lang/String;", .body = .{ .code = &([_]Op{ iload_1, iload_2 } ++
        need(aload_0, "Cannot read the array length because \"value\"") ++ [_]Op{ arraylength, offset_count, aload_0, iload_1, iload_2, static("-part", "([CII)Ljava/lang/String;"), areturn }) } },
    helper("-part", "([CII)Ljava/lang/String;", .{ .symbol = "zjar_string_of_part" }),

    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([B)Ljava/lang/String;", .body = .{ .code = &(need(aload_0, no_bytes) ++ [_]Op{ iconst_0, aload_0, arraylength, static(make_string, "([BII)Ljava/lang/String;"), areturn }) } },
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([BI)Ljava/lang/String;", .body = .{ .code = &([_]Op{ aload_0, iload_1, iconst_0 } ++
        need(aload_0, no_ascii) ++ [_]Op{ arraylength, static(make_string, "([BIII)Ljava/lang/String;"), areturn }) } },
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([BIII)Ljava/lang/String;", .body = .{ .code = &([_]Op{ iload_2, iload_3 } ++
        need(aload_0, no_ascii) ++ [_]Op{ arraylength, offset_count, aload_0, iload_1, iload_2, iload_3, static("-high", "([BIII)Ljava/lang/String;"), areturn }) } },
    helper("-high", "([BIII)Ljava/lang/String;", .{ .symbol = "zjar_string_of_low_bytes" }),
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([BLjava/nio/charset/Charset;)Ljava/lang/String;", .body = .{ .code = &(need(aload_0, no_bytes) ++
        [_]Op{ iconst_0, aload_0, arraylength, aload_1, static(make_string, "([BIILjava/nio/charset/Charset;)Ljava/lang/String;"), areturn }) } },
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([BII)Ljava/lang/String;", .body = .{ .code = &([_]Op{ iload_1, iload_2 } ++
        need(aload_0, no_bytes) ++ [_]Op{ arraylength, offset_count, aload_0, iload_1, iload_2, bipush, utf_8, decoded, areturn }) } },
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([BIILjava/nio/charset/Charset;)Ljava/lang/String;", .body = .{ .code = [_]Op{ aload_3, branch(ifnonnull, 0) } ++
        new("java/lang/NullPointerException", "()V", &.{}) ++ [_]Op{ athrow, target(0), iload_1, iload_2 } ++
        need(aload_0, no_bytes) ++ [_]Op{
        arraylength, offset_count, aload_3, coding_of, branch(ifnonnull, 1), aload_0, iload_1,                                                                                                                                      iload_2, aload_3, kind_of, decoded, areturn, target(1),
        aload_3,     coding_of,    aload_3, aload_0,   iload_1,              iload_2, .{ .call = .{ .opcode = 0xb6, .class = coding_name, .name = "decode", .descriptor = "(Ljava/nio/charset/Charset;[BII)Ljava/lang/String;" } }, areturn,
    } } },
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([BLjava/lang/String;)Ljava/lang/String;", .body = .{ .code = &(need(aload_0, no_bytes) ++
        [_]Op{ iconst_0, aload_0, arraylength, aload_1, static(make_string, "([BIILjava/lang/String;)Ljava/lang/String;"), areturn }) } },
    .{ .flags = acc.private | acc.static, .name = make_string, .descriptor = "([BIILjava/lang/String;)Ljava/lang/String;", .body = .{ .code = &.{
        aload_0, iload_1, iload_2, aload_3, charsetOf("ofText"), static(make_string, "([BIILjava/nio/charset/Charset;)Ljava/lang/String;"), areturn,
    } } },
    .{ .name = "getBytes", .descriptor = "()[B", .body = .{ .code = &.{ aload_0, bipush, utf_8, encoded, areturn } } },
    .{ .name = "getBytes", .descriptor = "(Ljava/lang/String;)[B", .body = .{ .code = &.{ aload_0, aload_1, charsetOf("ofText"), .{ .call = .{ .opcode = 0xb6, .name = "getBytes", .descriptor = "(Ljava/nio/charset/Charset;)[B" } }, areturn } } },
    .{ .name = "getBytes", .descriptor = "(Ljava/nio/charset/Charset;)[B", .body = .{ .code = [_]Op{ aload_1, branch(ifnonnull, 0) } ++
        new("java/lang/NullPointerException", "()V", &.{}) ++ [_]Op{ athrow, target(0), aload_1, coding_of, branch(ifnonnull, 1), aload_0, aload_1, kind_of, encoded, areturn, target(1), aload_1, coding_of, aload_1, aload_0, .{ .call = .{ .opcode = 0xb6, .class = coding_name, .name = "encode", .descriptor = "(Ljava/nio/charset/Charset;Ljava/lang/String;)[B" } }, areturn } } },
    helper("-decoded", "([BIII)Ljava/lang/String;", .{ .symbol = "zjar_decode" }),
    .{ .flags = acc.private | acc.static, .name = "-encoded", .descriptor = "(Ljava/lang/String;I)[B", .body = .{ .code = &.{
        aload_0, aload_0, iload_1, static("-size", "(Ljava/lang/String;I)I"), newarray, .{ .byte = 8 }, iload_1, static("-encode", "(Ljava/lang/String;[BI)[B"), areturn,
    } } },
    helper("-size", "(Ljava/lang/String;I)I", .{ .symbol = "zjar_encoded_size" }),
    helper("-encode", "(Ljava/lang/String;[BI)[B", .{ .symbol = "zjar_encode" }),

    .{ .flags = acc.public | acc.static, .name = "join", .descriptor = "(Ljava/lang/CharSequence;Ljava/lang/Iterable;)Ljava/lang/String;", .body = .{ .code = &.{
        aload_0, aload_1, .{ .call = .{ .opcode = 0xb8, .class = "java/util/StringJoiner", .name = "join", .descriptor = "(Ljava/lang/CharSequence;Ljava/lang/Iterable;)Ljava/lang/String;" } }, areturn,
    } } },
    .{ .flags = acc.public | acc.static | acc.varargs, .name = "join", .descriptor = "(Ljava/lang/CharSequence;[Ljava/lang/CharSequence;)Ljava/lang/String;", .body = .{ .code = &(need(aload_0, "Cannot invoke \"java.lang.CharSequence.toString()\" because \"delimiter\"") ++ [_]Op{sequence_text} ++
        need(aload_1, "Cannot read the array length because \"elements\"") ++ [_]Op{
        arraylength, .{ .class = .{ .opcode = 0xbd, .name = string } },                                      aload_1,
        iconst_0,    static("-texts", "([Ljava/lang/String;[Ljava/lang/CharSequence;I)[Ljava/lang/String;"), static("-join", "(Ljava/lang/String;[Ljava/lang/String;)Ljava/lang/String;"),
        areturn,
    }) } },
    // The texts of the elements from this index on.
    .{ .flags = acc.private | acc.static, .name = "-texts", .descriptor = "([Ljava/lang/String;[Ljava/lang/CharSequence;I)[Ljava/lang/String;", .body = .{ .code = &.{
        target(0), iload_2, aload_1,         arraylength, branch(if_icmplt, 1), aload_0,                                                                                                     areturn, target(1),
        aload_0,   iload_2, aload_1,         iload_2,     aaload,               .{ .call = .{ .opcode = 0xb8, .name = "valueOf", .descriptor = "(Ljava/lang/Object;)Ljava/lang/String;" } }, aastore, iinc,
        slot_2,    by_1,    branch(goto, 0),
    } } },
    helper("-join", "(Ljava/lang/String;[Ljava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_string_join", .fails = .{ .check = "zjar_joins_null", .throw = "join" } }),
};
const no_ascii = "Cannot read the array length because \"ascii\"";
const no_bytes = "Cannot read the array length because \"bytes\"";
const decoded: Op = static("-decoded", "([BIII)Ljava/lang/String;");
const encoded: Op = static("-encoded", "(Ljava/lang/String;I)[B");
/// Null for the charsets that runtime.c knows.
pub const coding_of: Op = .{ .call = .{ .opcode = 0xb6, .class = charset, .name = "-coding", .descriptor = "()Ljava/nio/charset/Coding;" } };
pub const coding_name = "java/nio/charset/Coding";
const kind_of: Op = .{ .call = .{ .opcode = 0xb6, .class = charset, .name = "-kind", .descriptor = "()I" } };
const sequence = "java/lang/CharSequence";
const sequence_text: Op = .{ .interface = .{ .class = sequence, .name = "toString", .descriptor = "()Ljava/lang/String;" } };
const valueOfInt: Op = static("valueOf", "(I)Ljava/lang/String;");

/// Lines and escapes. They are written in Java, in library/java/lang/TextEdits.java.
fn textEdits() [5]Method {
    const edits = "java/lang/TextEdits";
    const text = "Ljava/lang/String;";
    return .{
        .{ .name = "indent", .descriptor = "(I)" ++ text, .body = .{ .code = &.{ aload_0, iload_1, staticOf(edits, "indent", "(" ++ text ++ "I)" ++ text), areturn } } },
        .{ .name = "stripIndent", .descriptor = "()" ++ text, .body = .{ .code = &.{ aload_0, staticOf(edits, "stripIndent", "(" ++ text ++ ")" ++ text), areturn } } },
        .{ .name = "translateEscapes", .descriptor = "()" ++ text, .body = .{ .code = &.{ aload_0, staticOf(edits, "translateEscapes", "(" ++ text ++ ")" ++ text), areturn } } },
        .{ .name = "transform", .descriptor = "(Ljava/util/function/Function;)Ljava/lang/Object;", .body = .{ .code = &.{ aload_0, aload_1, staticOf(edits, "transform", "(" ++ text ++ "Ljava/util/function/Function;)Ljava/lang/Object;"), areturn } } },
        .{ .name = "getBytes", .descriptor = "(II[BI)V", .body = .{ .code = &.{ aload_0, iload_1, iload_2, aload_3, .{ .byte = 0x15 }, .{ .byte = 4 }, staticOf(edits, "getBytes", "(" ++ text ++ "II[BI)V"), @"return" } } },
    };
}

/// The streams of a text. They are written in Java, in library/java/lang/TextStreams.java.
fn textStreams(comptime of: []const u8, comptime suffix: []const u8, comptime names: []const []const u8) [names.len]Method {
    var out: [names.len]Method = undefined;
    for (&out, names) |*to, name| {
        const result = if (std.mem.eql(u8, name, "lines")) ")Ljava/util/stream/Stream;" else ")Ljava/util/stream/IntStream;";
        to.* = .{ .name = name, .descriptor = "(" ++ result, .body = .{ .code = &.{ aload_0, staticOf("java/lang/TextStreams", name ++ suffix, "(L" ++ of ++ ";" ++ result), areturn } } };
    }
    return out;
}

const sequence_methods = textStreams(sequence, "Of", &.{ "chars", "codePoints" }) ++ [_]Method{
    .{ .flags = acc.public | acc.static, .name = "compare", .descriptor = "(Ljava/lang/CharSequence;Ljava/lang/CharSequence;)I", .body = .{ .code = &.{ aload_0, aload_1, staticOf("java/lang/TextStreams", "compare", "(Ljava/lang/CharSequence;Ljava/lang/CharSequence;)I"), ireturn } } },
    .{ .name = "length", .descriptor = "()I", .body = .abstract },
    .{ .name = "charAt", .descriptor = "(I)C", .body = .abstract },
    .{ .name = "subSequence", .descriptor = "(II)Ljava/lang/CharSequence;", .body = .abstract },
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .abstract },
    .{ .name = "isEmpty", .descriptor = "()Z", .body = .{ .code = &.{
        aload_0, .{ .interface = .{ .class = sequence, .name = "length", .descriptor = "()I" } }, branch(ifne, 0), iconst_1, ireturn, target(0), iconst_0, ireturn,
    } } },
};

/// Makes the string for a constructor of `String`.
pub const make_string = "-new";

/// The units are a string that no program sees, with room for more than the
/// count. runtime.c changes both.
const builder = "java/lang/StringBuilder";
const units = hidden("-units", "Ljava/lang/String;");
const count = hidden("-count", "I");

const builder_methods = [_]Method{
    .{ .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{ aload_0, make_text, aload_0, iconst_0, bipush, sixteen, open, @"return" } } },
    .{ .name = "<init>", .descriptor = "(I)V", .body = .{ .code = &.{ aload_0, make_text, iload_1, static("-size", "(I)V"), aload_0, iload_1, iconst_0, open, @"return" } } },
    .{ .name = "<init>", .descriptor = "(Ljava/lang/String;)V", .body = .{ .code = &([_]Op{ aload_0, make_text, aload_0 } ++ need(aload_1, "Cannot invoke \"String.length()\" because \"str\"") ++ [_]Op{ string_length, bipush, sixteen, open, aload_0, aload_1, append_string, pop, @"return" }) } },
    .{ .name = "<init>", .descriptor = "(Ljava/lang/CharSequence;)V", .body = .{ .code = &([_]Op{ aload_0, make_text, aload_0 } ++ need(aload_1, "Cannot invoke \"java.lang.CharSequence.length()\" because \"seq\"") ++ [_]Op{
        sequence_length, static("-not-negative", "(I)I"), bipush, sixteen, open, aload_0, aload_1, call("append", "(Ljava/lang/CharSequence;)Ljava/lang/StringBuilder;"), pop, @"return",
    }) } },
    helper("-open", "(Ljava/lang/StringBuilder;II)V", .{ .symbol = "zjar_builder_open" }),
    helper("-size", "(I)V", .{ .fails = .{ .check = "zjar_is_negative", .throw = "size" } }),
    .{ .flags = acc.private | acc.static, .name = "-not-negative", .descriptor = "(I)I", .body = .{ .code = [_]Op{ iload_0, branch(ifge, 0) } ++
        new("java/lang/NegativeArraySizeException", "(Ljava/lang/String;)V", &.{ .{ .string = "Negative length: " }, iload_0, text_of_int, concat }) ++ [_]Op{ athrow, target(0), iload_0, ireturn } } },
    helper("-need", "(Ljava/lang/Object;Ljava/lang/String;)V", missing),
    // From here to there, of this length.
    helper("-bounds", "(III)V", .{ .fails = .{ .check = "zjar_is_no_range", .throw = "start" } }),
    // The same with another exception.
    .{ .flags = acc.private | acc.static, .name = "-range", .descriptor = "(III)V", .body = .{ .code = [_]Op{ iload_0, iload_1, iload_2, static("-is-range", "(III)Z"), branch(ifne, 0) } ++
        new("java/lang/IndexOutOfBoundsException", "(Ljava/lang/String;)V", &.{ iload_0, iload_1, iload_2, static("-range-text", "(III)Ljava/lang/String;") }) ++ [_]Op{ athrow, target(0), @"return" } } },
    forPackage(helper("-is-range", "(III)Z", .{ .symbol = "zjar_is_range" })),
    helper("-range-text", "(III)Ljava/lang/String;", .{ .symbol = "zjar_range_text" }),
    helper("-place", "(II)V", .{ .fails = .{ .check = "zjar_is_no_place", .throw = "place" } }),
    helper("-index", "(Ljava/lang/StringBuilder;I)V", .{ .fails = .{ .check = "zjar_builder_has_no", .throw = "index" } }),

    // In Java it comes from `CharSequence`.
    .{ .name = "isEmpty", .descriptor = "()Z", .body = .{ .code = &.{ aload_0, size, branch(ifne, 0), iconst_1, ireturn, target(0), iconst_0, ireturn } } },
    .{ .name = "capacity", .descriptor = "()I", .body = .{ .code = &.{ aload_0, field(0xb4, units), string_length, ireturn } } },
    .{ .name = "ensureCapacity", .descriptor = "(I)V", .body = .{ .native = .{ .symbol = "zjar_builder_ensure" } } },
    .{ .name = "trimToSize", .descriptor = "()V", .body = .{ .native = .{ .symbol = "zjar_builder_trim" } } },
    .{ .name = "setLength", .descriptor = "(I)V", .body = .{ .code = [_]Op{ iload_1, branch(ifge, 0) } ++ new("java/lang/StringIndexOutOfBoundsException", "(I)V", &.{iload_1}) ++ [_]Op{
        athrow, target(0), aload_0, iload_1, static("-resize", "(Ljava/lang/StringBuilder;I)V"), @"return",
    } } },
    helper("-resize", "(Ljava/lang/StringBuilder;I)V", .{ .symbol = "zjar_builder_resize" }),
    .{ .name = "setCharAt", .descriptor = "(IC)V", .body = .{ .code = &.{ aload_0, iload_1, static("-index", "(Ljava/lang/StringBuilder;I)V"), aload_0, iload_1, iload_2, static("-set", "(Ljava/lang/StringBuilder;IC)V"), @"return" } } },
    helper("-set", "(Ljava/lang/StringBuilder;IC)V", .{ .symbol = "zjar_builder_set", .in_ir = true }),
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, iconst_0, aload_0, size, empty, cut_builder, areturn } } },
    .{ .name = "substring", .descriptor = "(I)Ljava/lang/String;", .body = .{ .code = &.{ aload_0, iload_1, aload_0, size, call("substring", "(II)Ljava/lang/String;"), areturn } } },
    .{ .name = "substring", .descriptor = "(II)Ljava/lang/String;", .body = .{ .code = &.{ iload_1, iload_2, aload_0, size, bounds, aload_0, iload_1, iload_2, empty, cut_builder, areturn } } },
    .{ .name = "subSequence", .descriptor = "(II)Ljava/lang/CharSequence;", .body = .{ .code = &.{ aload_0, iload_1, iload_2, call("substring", "(II)Ljava/lang/String;"), areturn } } },
    helper("-cut", "(Ljava/lang/StringBuilder;IILjava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_builder_cut" }),
    .{ .name = "getChars", .descriptor = "(II[CI)V", .body = .{ .code = &([_]Op{ iload_1, iload_2, aload_0, size, bounds } ++ iload_4 ++ iload_4 ++ [_]Op{ iload_2, iadd, iload_1, isub } ++
        need(aload_3, "Cannot read the array length because \"dst\"") ++ [_]Op{ arraylength, range, aload_0, iload_1, iload_2, aload_3 } ++ iload_4 ++ [_]Op{ static("-copy", "(Ljava/lang/StringBuilder;II[CI)V"), @"return" }) } },
    helper("-copy", "(Ljava/lang/StringBuilder;II[CI)V", .{ .symbol = "zjar_builder_copy" }),
    .{ .name = "compareTo", .descriptor = "(Ljava/lang/StringBuilder;)I", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot read field \"value\" because \"another\"") ++ [_]Op{ static("-compare", "(Ljava/lang/StringBuilder;Ljava/lang/StringBuilder;)I"), ireturn }) } },
    .{ .flags = acc.public | acc.bridge | acc.synthetic, .name = "compareTo", .descriptor = "(Ljava/lang/Object;)I", .body = .{ .code = &.{ aload_0, aload_1, as(builder), call("compareTo", "(Ljava/lang/StringBuilder;)I"), ireturn } } },
    helper("-compare", "(Ljava/lang/StringBuilder;Ljava/lang/StringBuilder;)I", .{ .symbol = "zjar_builder_compare" }),
    .{ .name = "indexOf", .descriptor = "(Ljava/lang/String;)I", .body = .{ .code = &.{ aload_0, aload_1, iconst_0, call("indexOf", "(Ljava/lang/String;I)I"), ireturn } } },
    .{ .name = "indexOf", .descriptor = "(Ljava/lang/String;I)I", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot read field \"value\" because \"tgtStr\"") ++ [_]Op{ iload_2, static("-first", "(Ljava/lang/StringBuilder;Ljava/lang/String;I)I"), ireturn }) } },
    helper("-first", "(Ljava/lang/StringBuilder;Ljava/lang/String;I)I", .{ .symbol = "zjar_builder_index" }),
    .{ .name = "lastIndexOf", .descriptor = "(Ljava/lang/String;)I", .body = .{ .code = &.{ aload_0, aload_1, aload_0, size, call("lastIndexOf", "(Ljava/lang/String;I)I"), ireturn } } },
    .{ .name = "lastIndexOf", .descriptor = "(Ljava/lang/String;I)I", .body = .{ .code = &([_]Op{aload_0} ++ need(aload_1, "Cannot read field \"value\" because \"tgtStr\"") ++ [_]Op{ iload_2, static("-last", "(Ljava/lang/StringBuilder;Ljava/lang/String;I)I"), ireturn }) } },
    helper("-last", "(Ljava/lang/StringBuilder;Ljava/lang/String;I)I", .{ .symbol = "zjar_builder_last_index" }),

    .{ .name = "reverse", .descriptor = "()Ljava/lang/StringBuilder;", .body = .{ .native = .{ .symbol = "zjar_builder_reverse" } } },
    .{ .name = "delete", .descriptor = "(II)Ljava/lang/StringBuilder;", .body = .{ .code = &(to_the_end ++ [_]Op{ aload_0, iload_1, iload_2, empty, splice, areturn }) } },
    .{ .name = "deleteCharAt", .descriptor = "(I)Ljava/lang/StringBuilder;", .body = .{ .code = &.{ aload_0, iload_1, static("-index", "(Ljava/lang/StringBuilder;I)V"), aload_0, iload_1, iload_1, iconst_1, iadd, empty, splice, areturn } } },
    .{ .name = "replace", .descriptor = "(IILjava/lang/String;)Ljava/lang/StringBuilder;", .body = .{ .code = &(to_the_end ++ [_]Op{ aload_0, iload_1, iload_2 } ++ need(aload_3, "Cannot invoke \"String.length()\" because \"str\"") ++ [_]Op{ splice, areturn }) } },
    // Puts the string, or "null", where the units from here to there were.
    helper("-splice", "(Ljava/lang/StringBuilder;IILjava/lang/String;)Ljava/lang/StringBuilder;", .{ .symbol = "zjar_builder_splice" }),

    appendNative("Ljava/lang/String;", "string"),
    appendNative("Z", "boolean"),
    appendNative("C", "char"),
    appendNative("I", "int"),
    appendNative("J", "long"),
    appendNative("F", "float"),
    appendNative("D", "double"),
    .{ .name = "append", .descriptor = "(Ljava/lang/Object;)Ljava/lang/StringBuilder;", .body = .{ .code = &.{ aload_0, aload_1, text_of, append_string, areturn } } },
    .{ .name = "append", .descriptor = "([C)Ljava/lang/StringBuilder;", .body = .{ .code = &([_]Op{ aload_0, aload_0, size } ++ need(aload_1, "Cannot read the array length because \"str\"") ++ [_]Op{ iconst_0, aload_1, arraylength, insert_chars, areturn }) } },
    .{ .name = "append", .descriptor = "([CII)Ljava/lang/StringBuilder;", .body = .{ .code = &([_]Op{ iload_2, iload_2, iload_3, iadd } ++ need(aload_1, "Cannot read the array length because \"str\"") ++ [_]Op{
        arraylength, range, aload_0, aload_0, size, aload_1, iload_2, iload_2, iload_3, iadd, insert_chars, areturn,
    }) } },
    .{ .name = "append", .descriptor = "(Ljava/lang/CharSequence;)Ljava/lang/StringBuilder;", .body = .{ .code = &.{
        aload_1,         branch(ifnull, 0),
        aload_1,         is(string),
        branch(ifeq, 1), target(0),
        aload_0,         aload_1,
        as(string),      append_string,
        areturn,         target(1),
        aload_0,         aload_1,
        iconst_0,        aload_1,
        sequence_length, call("append", "(Ljava/lang/CharSequence;II)Ljava/lang/StringBuilder;"),
        areturn,
    } } },
    .{ .name = "append", .descriptor = "(Ljava/lang/StringBuffer;)Ljava/lang/StringBuilder;", .body = .{ .code = &.{ aload_0, aload_1, call("append", "(Ljava/lang/CharSequence;)Ljava/lang/StringBuilder;"), areturn } } },
    .{ .name = "append", .descriptor = "(Ljava/lang/CharSequence;II)Ljava/lang/StringBuilder;", .body = .{ .code = &.{
        aload_1, branch(ifnonnull, 0), .{ .string = "null" }, astore_1,        target(0),
        iload_2, iload_3,              aload_1,               sequence_length, range,
        aload_0, aload_0,              size,                  aload_1,         iload_2,
        iload_3, insert,               areturn,
    } } },
    .{ .name = "appendCodePoint", .descriptor = "(I)Ljava/lang/StringBuilder;", .body = .{ .code = [_]Op{ iload_1, static("-is-character", "(I)Z"), branch(ifne, 0) } ++
        new("java/lang/IllegalArgumentException", "(Ljava/lang/String;)V", &.{ iload_1, static("-no-character", "(I)Ljava/lang/String;") }) ++ [_]Op{ athrow, target(0), aload_0, iload_1, static("-character", "(Ljava/lang/StringBuilder;I)Ljava/lang/StringBuilder;"), areturn } } },
    helper("-is-character", "(I)Z", .{ .symbol = "zjar_is_character" }),
    forPackage(helper("-no-character", "(I)Ljava/lang/String;", .{ .symbol = "zjar_no_character" })),
    helper("-character", "(Ljava/lang/StringBuilder;I)Ljava/lang/StringBuilder;", .{ .symbol = "zjar_builder_append_character" }),

    .{ .name = "insert", .descriptor = "(ILjava/lang/String;)Ljava/lang/StringBuilder;", .body = .{ .code = &.{ iload_1, aload_0, size, place, aload_0, iload_1, iload_1, aload_2, splice, areturn } } },
    insertText("Ljava/lang/Object;", aload_2),
    insertText("Z", iload_2),
    insertText("C", iload_2),
    insertText("I", iload_2),
    insertText("J", lload_2),
    insertText("F", fload_2),
    insertText("D", dload_2),
    .{ .name = "insert", .descriptor = "(I[C)Ljava/lang/StringBuilder;", .body = .{ .code = &([_]Op{ iload_1, aload_0, size, place, aload_0, iload_1 } ++ need(aload_2, "Cannot read the array length because \"str\"") ++ [_]Op{ iconst_0, aload_2, arraylength, insert_chars, areturn }) } },
    .{ .name = "insert", .descriptor = "(I[CII)Ljava/lang/StringBuilder;", .body = .{ .code = &([_]Op{ iload_1, aload_0, size, place, iload_3, iload_3 } ++ iload_4 ++ [_]Op{iadd} ++ need(aload_2, "Cannot read the array length because \"str\"") ++ [_]Op{
        arraylength, bounds, aload_0, iload_1, aload_2, iload_3, iload_3,
    } ++ iload_4 ++ [_]Op{ iadd, insert_chars, areturn }) } },
    .{ .name = "insert", .descriptor = "(ILjava/lang/CharSequence;)Ljava/lang/StringBuilder;", .body = .{ .code = &.{
        aload_2,         branch(ifnonnull, 0),                                                     .{ .string = "null" }, astore_2, target(0),
        aload_0,         iload_1,                                                                  aload_2,               iconst_0, aload_2,
        sequence_length, call("insert", "(ILjava/lang/CharSequence;II)Ljava/lang/StringBuilder;"), areturn,
    } } },
    .{ .name = "insert", .descriptor = "(ILjava/lang/CharSequence;II)Ljava/lang/StringBuilder;", .body = .{ .code = &([_]Op{
        aload_2, branch(ifnonnull, 0), .{ .string = "null" }, astore_2, target(0),
        iload_1, aload_0,              size,                  place,    iload_3,
    } ++ iload_4 ++ [_]Op{ aload_2, sequence_length, range, aload_0, iload_1, aload_2, iload_3 } ++ iload_4 ++ [_]Op{ insert, areturn }) } },
    // Part of a sequence. What another class has is read before the builder
    // changes.
    .{ .flags = acc.private | acc.static, .name = "-insert", .descriptor = "(Ljava/lang/StringBuilder;ILjava/lang/CharSequence;II)Ljava/lang/StringBuilder;", .body = .{ .code = &([_]Op{
        aload_2, is(string), branch(ifeq, 0), aload_0, iload_1, aload_2, as(string), iload_3,
    } ++ iload_4 ++ [_]Op{ static("-insert", "(Ljava/lang/StringBuilder;ILjava/lang/String;II)Ljava/lang/StringBuilder;"), areturn, target(0), aload_2, is(builder), branch(ifeq, 1), aload_0, iload_1, aload_2, as(builder), iload_3 } ++ iload_4 ++ [_]Op{
        insert_builder, areturn, target(1), aload_0, iload_1, aload_2, iload_3,
    } ++ iload_4 ++ [_]Op{ static("-read", "(Ljava/lang/CharSequence;II)[C"), iconst_0 } ++ iload_4 ++ [_]Op{ iload_3, isub, insert_chars, areturn }) } },
    helper("-insert", "(Ljava/lang/StringBuilder;I[CII)Ljava/lang/StringBuilder;", .{ .symbol = "zjar_builder_insert" }),
    helper("-insert", "(Ljava/lang/StringBuilder;ILjava/lang/String;II)Ljava/lang/StringBuilder;", .{ .symbol = "zjar_builder_insert" }),
    helper("-insert", "(Ljava/lang/StringBuilder;ILjava/lang/StringBuilder;II)Ljava/lang/StringBuilder;", .{ .symbol = "zjar_builder_insert_builder" }),
    .{ .flags = acc.static, .name = "-read", .descriptor = "(Ljava/lang/CharSequence;II)[C", .body = .{ .code = &.{
        aload_0, iload_1, iload_2, iload_2, iload_1, isub, newarray, char, iconst_0, static("-read", "(Ljava/lang/CharSequence;II[CI)[C"), areturn,
    } } },
    // From here to there, the rest from this index of the array on.
    .{ .flags = acc.private | acc.static, .name = "-read", .descriptor = "(Ljava/lang/CharSequence;II[CI)[C", .body = .{ .code = &([_]Op{
        target(0), iload_1, iload_2, branch(if_icmplt, 1), aload_3, areturn, target(1), aload_3,
    } ++ iload_4 ++ [_]Op{
        aload_0, iload_1, .{ .interface = .{ .class = sequence, .name = "charAt", .descriptor = "(I)C" } }, castore,
        iinc,    slot_1,  by_1,                                                                             iinc,
        slot_4,  by_1,    branch(goto, 0),
    }) } },
} ++ appendable(builder) ++ textStreams(sequence, "Late", &.{ "chars", "codePoints" }) ++ pairs(&.{ aload_0, field(0xb4, units) }, &.{ aload_0, size }) ++ wrapped("length", "()I", "(Ljava/lang/StringBuilder;)I", &.{aload_0}, .{ .symbol = "zjar_builder_length", .in_ir = true }) ++
    wrapped("charAt", "(I)C", "(Ljava/lang/StringBuilder;I)C", &.{ aload_0, iload_1 }, .{ .symbol = "zjar_builder_char_at", .in_ir = true, .fails = .{ .check = "zjar_builder_has_no", .throw = "index" } });

/// `StringBuffer` has the methods of `StringBuilder`. Its locks change nothing
/// in one thread.
const buffer = "java/lang/StringBuffer";
const buffer_methods = methods: {
    @setEvalBranchQuota(1_000_000);
    var all: [builder_methods.len]Method = undefined;
    for (&all, builder_methods) |*to, from| {
        to.* = from;
        to.descriptor = ofBuffer(from.descriptor);
        const code = switch (from.body) {
            .code => |code| code,
            else => continue,
        };
        var ops: [code.len]Op = undefined;
        @memcpy(&ops, code);
        for (&ops) |*op| switch (op.*) {
            .field => |*x| x.descriptor = ofBuffer(x.descriptor),
            .class => |*x| x.name = ofBuffer(x.name),
            .call => |*x| x.descriptor = ofBuffer(x.descriptor),
            else => {},
        };
        const done = ops;
        to.body = .{ .code = &done };
    }
    break :methods all;
};

/// The descriptor or name with `StringBuffer` for each `StringBuilder`.
fn ofBuffer(comptime text: []const u8) []const u8 {
    const size_after = std.mem.replacementSize(u8, text, builder, buffer);
    var out: [size_after]u8 = undefined;
    _ = std.mem.replace(u8, text, builder, buffer, &out);
    const done = out;
    return &done;
}

fn appendNative(comptime descriptor: []const u8, comptime name: []const u8) Method {
    return .{ .name = "append", .descriptor = "(" ++ descriptor ++ ")Ljava/lang/StringBuilder;", .body = .{ .native = .{ .symbol = "zjar_builder_append_" ++ name } } };
}

fn insertText(comptime descriptor: []const u8, comptime load: Op) Method {
    return .{ .name = "insert", .descriptor = "(I" ++ descriptor ++ ")Ljava/lang/StringBuilder;", .body = .{ .code = &.{
        aload_0, iload_1, load, .{ .call = .{ .opcode = 0xb8, .class = string, .name = "valueOf", .descriptor = "(" ++ descriptor ++ ")Ljava/lang/String;" } }, call("insert", "(ILjava/lang/String;)Ljava/lang/StringBuilder;"), areturn,
    } } };
}

/// The end is at most the count, and then both are checked.
const to_the_end = [_]Op{ iload_2, aload_0, size, branch(if_icmple, 0), aload_0, size, istore_2, target(0), iload_1, iload_2, aload_0, size, bounds };
const size: Op = field(0xb4, count);
const bounds: Op = static("-bounds", "(III)V");
const range: Op = static("-range", "(III)V");
const place: Op = static("-place", "(II)V");
const open: Op = static("-open", "(Ljava/lang/StringBuilder;II)V");
const splice: Op = static("-splice", "(Ljava/lang/StringBuilder;IILjava/lang/String;)Ljava/lang/StringBuilder;");
const insert: Op = static("-insert", "(Ljava/lang/StringBuilder;ILjava/lang/CharSequence;II)Ljava/lang/StringBuilder;");
const insert_chars: Op = static("-insert", "(Ljava/lang/StringBuilder;I[CII)Ljava/lang/StringBuilder;");
const insert_builder: Op = static("-insert", "(Ljava/lang/StringBuilder;ILjava/lang/StringBuilder;II)Ljava/lang/StringBuilder;");
const cut_builder: Op = static("-cut", "(Ljava/lang/StringBuilder;IILjava/lang/String;)Ljava/lang/String;");
const append_string: Op = call("append", "(Ljava/lang/String;)Ljava/lang/StringBuilder;");
const string_length: Op = .{ .call = .{ .opcode = 0xb6, .class = string, .name = "length", .descriptor = "()I" } };
const sequence_length: Op = .{ .interface = .{ .class = sequence, .name = "length", .descriptor = "()I" } };
const text_of_int: Op = .{ .call = .{ .opcode = 0xb8, .class = string, .name = "valueOf", .descriptor = "(I)Ljava/lang/String;" } };
const concat: Op = .{ .call = .{ .opcode = 0xb6, .class = string, .name = "concat", .descriptor = "(Ljava/lang/String;)Ljava/lang/String;" } };
const make_text: Op = .{ .call = .{ .opcode = 0xb7, .class = "java/lang/AbstractStringBuilder", .name = "<init>", .descriptor = "()V" } };
const make_object: Op = .{ .call = .{ .opcode = 0xb7, .class = object, .name = "<init>", .descriptor = "()V" } };

/// Calls a method of the same class for an object of it.
fn call(name: []const u8, descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb6, .name = name, .descriptor = descriptor } };
}

fn as(class_name: []const u8) Op {
    return .{ .class = .{ .opcode = 0xc0, .name = class_name } };
}

fn is(class_name: []const u8) Op {
    return .{ .class = .{ .opcode = 0xc1, .name = class_name } };
}

fn valueOf(comptime descriptor: []const u8, comptime name: []const u8) Method {
    return .{ .flags = acc.public | acc.static, .name = "valueOf", .descriptor = "(" ++ descriptor ++ ")Ljava/lang/String;", .body = .{ .native = .{ .symbol = "zjar_string_of_" ++ name } } };
}

/// The field `in` is in streams.zig.
const system_methods = [_]Method{
    .{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = &.{
        iconst_0,  standard, field(0xb3, system_out),
        iconst_1,  standard, field(0xb3, system_err),
        @"return",
    } } },
    .{ .flags = acc.public | acc.static, .name = "setOut", .descriptor = "(Ljava/io/PrintStream;)V", .body = .{ .code = &.{ aload_0, field(0xb3, system_out), @"return" } } },
    .{ .flags = acc.public | acc.static, .name = "setErr", .descriptor = "(Ljava/io/PrintStream;)V", .body = .{ .code = &.{ aload_0, field(0xb3, system_err), @"return" } } },
    .{ .flags = acc.public | acc.static, .name = "setIn", .descriptor = "(Ljava/io/InputStream;)V", .body = .{ .code = &.{ aload_0, streams.put_in, @"return" } } },
    .{ .flags = acc.public | acc.static, .name = "arraycopy", .descriptor = "(Ljava/lang/Object;ILjava/lang/Object;II)V", .body = .{ .native = .{ .symbol = copy_symbol, .fails = .{ .check = "zjar_cannot_copy", .throw = "copy" } } } },
    // For the library, of bytes and characters: construction.zig sees that
    // these copy no references.
    .{ .flags = acc.static, .name = "-copy", .descriptor = "(Ljava/lang/Object;ILjava/lang/Object;II)V", .body = .{ .native = .{ .symbol = copy_symbol, .fails = .{ .check = "zjar_cannot_copy", .throw = "copy" } } } },
    .{ .flags = acc.public | acc.static, .name = "exit", .descriptor = "(I)V", .body = .{ .code = &.{ iload_0, staticOf("java/lang/Shutdown", "exit", "(I)V"), @"return" } } },
    .{ .flags = acc.public | acc.static, .name = "nanoTime", .descriptor = "()J", .body = .{ .native = .{ .symbol = "zjar_nano_time" } } },
    .{ .flags = acc.public | acc.static, .name = "currentTimeMillis", .descriptor = "()J", .body = .{ .native = .{ .symbol = "zjar_time" } } },
    .{ .flags = acc.public | acc.static, .name = "identityHashCode", .descriptor = "(Ljava/lang/Object;)I", .body = .{ .native = .{ .symbol = "zjar_identity_hash" } } },
    .{ .flags = acc.public | acc.static, .name = "lineSeparator", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ .{ .string = "\n" }, areturn } } },
    valued("getProperty", "(Ljava/lang/String;)Ljava/lang/String;", &.{aload_0}, areturn),
    valued("getProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", &.{ aload_0, aload_1 }, areturn),
    valued("setProperty", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", &.{ aload_0, aload_1 }, areturn),
    valued("clearProperty", "(Ljava/lang/String;)Ljava/lang/String;", &.{aload_0}, areturn),
    valued("getProperties", "()Ljava/util/Properties;", &.{}, areturn),
    valued("setProperties", "(Ljava/util/Properties;)V", &.{aload_0}, @"return"),
    valued("getenv", "(Ljava/lang/String;)Ljava/lang/String;", &.{aload_0}, areturn),
    valued("getenv", "()Ljava/util/Map;", &.{}, areturn),
    valued("mapLibraryName", "(Ljava/lang/String;)Ljava/lang/String;", &.{aload_0}, areturn),
    computed("console", "()Ljava/io/Console;", &.{ staticOf("java/io/Console", "get", "()Ljava/io/Console;"), areturn }),
    computed("inheritedChannel", "()Ljava/nio/channels/Channel;", &.{ staticOf("java/nio/channels/spi/SelectorProvider", "provider", "()Ljava/nio/channels/spi/SelectorProvider;"), .{ .call = .{ .opcode = 0xb6, .class = "java/nio/channels/spi/SelectorProvider", .name = "inheritedChannel", .descriptor = "()Ljava/nio/channels/Channel;" } }, areturn }),
    .{ .flags = acc.public | acc.static, .name = "getSecurityManager", .descriptor = "()Ljava/lang/SecurityManager;", .body = .{ .code = &.{ aconst_null, areturn } } },
    computed("getLogger", "(Ljava/lang/String;)Ljava/lang/System$Logger;", &.{ aload_0, staticOf(system_logger, "getLogger", "(Ljava/lang/String;)Ljava/lang/System$Logger;"), areturn }),
    computed("getLogger", "(Ljava/lang/String;Ljava/util/ResourceBundle;)Ljava/lang/System$Logger;", &.{ aload_0, aload_1, staticOf(system_logger, "getLogger", "(Ljava/lang/String;Ljava/util/ResourceBundle;)Ljava/lang/System$Logger;"), areturn }),
    // Objects are freed when nothing refers to them, so there is nothing to do.
    .{ .flags = acc.public | acc.static, .name = "gc", .descriptor = "()V", .body = .{ .code = &.{@"return"} } },
    .{ .flags = acc.public | acc.static, .name = "runFinalization", .descriptor = "()V", .body = .{ .code = &.{@"return"} } },
};
const system_values = "java/lang/SystemValues";
const system_logger = "java/lang/SystemLogger";
pub const logger_interface = "java/lang/System$Logger";

fn decodes(comptime of: []const u8) Method {
    const descriptor = "(Ljava/lang/String;)Ljava/lang/" ++ of ++ ";";
    return computed("decode", descriptor, &.{ aload_0, staticOf(system_values, "decode" ++ of, descriptor), areturn });
}

/// A method that SystemValues.java has.
fn valued(comptime name: []const u8, comptime descriptor: []const u8, comptime args: []const Op, comptime ends: Op) Method {
    return computed(name, descriptor, args ++ [_]Op{ staticOf(system_values, name, descriptor), ends });
}

const file_calls = "java/io/FileCalls";
const path_calls = "java/nio/file/PathCalls";
const inet_calls = "java/net/InetCalls";
const socket_calls = "java/net/SocketCalls";
const open_file = "sun/nio/ch/OpenFile";
const process_calls = "java/lang/ProcessCalls";
const tls_calls = "sun/security/ssl/TlsCalls";

/// The `native` methods of the classes in library/java.
const java_natives = [_]struct { []const u8, []const u8, []const u8, []const u8 }{
    .{ "java/lang/Shutdown", "end", "(I)V", "zjar_exit" },
    .{ "java/lang/Shutdown", "halt", "(I)V", "zjar_halt" },
    .{ "java/io/Console", "exists", "()Z", "zjar_console_exists" },
    .{ "java/io/Console", "echo", "(Z)I", "zjar_console_echo" },
    .{ "java/lang/SecurityManager", "stop", "(Ljava/lang/String;)V", "zjar_not_supported" },
    .{ class_links, "link", "(Ljava/lang/Class;I)Ljava/lang/Object;", "zjar_class_link" },
    .{ class_links, "modifiers", "(Ljava/lang/Class;)I", "zjar_class_modifiers" },
    .{ members, "module", "(Ljava/lang/Class;)I", "zjar_class_module" },
    .{ members, "end", "(Ljava/lang/String;)V", "zjar_not_supported" },
    .{ "java/util/jar/JarFile", "stop", "(Ljava/lang/String;)V", "zjar_not_supported" },
    .{ "sun/util/resources/Texts", "stop", "(Ljava/lang/String;)V", "zjar_not_supported" },
    .{ "java/io/Forms", "begin", "()V", "zjar_stream_begins" },
    .{ members, "follow", "()V", "zjar_stream_begins" },
    .{ thread, "current", "()Ljava/lang/Thread;", "zjar_thread_current" },
    .{ thread, "adopt", "(Ljava/lang/Thread;Ljava/lang/String;)J", "zjar_thread_adopt" },
    .{ thread, "begin", "(Ljava/lang/Thread;Ljava/lang/String;ZJ)J", "zjar_thread_begin" },
    .{ thread, "awaitSignal", "(Ljava/lang/Thread;Ljava/lang/String;)J", "zjar_thread_await_signal" },
    .{ thread, "signal", "()I", "zjar_thread_signal" },
    .{ thread, "turn", "()V", "zjar_thread_turn" },
    .{ thread, "sleepFor", "(J)V", "zjar_thread_sleep" },
    .{ thread, "park", "(J)V", "zjar_thread_park" },
    .{ thread, "unpark", "(J)V", "zjar_thread_unpark" },
    .{ thread, "interrupt", "(J)V", "zjar_thread_interrupt" },
    .{ thread, "rename", "(JLjava/lang/String;)V", "zjar_thread_rename" },
    .{ thread, "state", "(J)I", "zjar_thread_state" },
    .{ thread, "everyone", "([Ljava/lang/Thread;)I", "zjar_thread_all" },
    .{ thread, "trace", "(Ljava/lang/Throwable;J)V", "zjar_thread_trace" },
    .{ "java/lang/StackWalker", "fill", "(Ljava/lang/Throwable;)Z", "zjar_walk" },
    .{ thread, "waitForOthers", "()V", "zjar_thread_finish" },
    .{ thread, "isLocked", "(Ljava/lang/Object;)Z", "zjar_thread_has_locked" },
    .{ thread, "notify", "(Ljava/lang/Object;Z)V", "zjar_thread_notify" },
    .{ thread, "waitFor", "(Ljava/lang/Object;J)Z", "zjar_thread_waits" },
    .{ thread, "say", "(Ljava/lang/String;)V", "zjar_thread_say" },
    .{ reference, "enqueue", "(Ljava/lang/ref/Reference;)Z", "zjar_reference_enqueue" },
    .{ "java/lang/ref/ReferenceQueue", "take", "(Ljava/lang/ref/ReferenceQueue;Ljava/lang/ref/Reference;)Z", "zjar_reference_take" },
    .{ "java/time/Clock", "micros", "()J", "zjar_micros" },
    .{ "sun/security/provider/SystemRandom", "fill", "([B)V", "zjar_fill_random" },
    .{ "java/util/TimeZone", "systemZone", "(Z)Ljava/lang/String;", "zjar_system_zone" },
    .{ system_values, "text", "(I)Ljava/lang/String;", "zjar_system_text" },
    .{ "java/net/Socks", "text", "(I)Ljava/lang/String;", "zjar_system_text" },
    .{ system_values, "number", "(I)J", "zjar_system_number" },
    .{ system_values, "variable", "(I)Ljava/lang/String;", "zjar_variable" },
    .{ file_calls, "open", "(Ljava/lang/String;I)I", "zjar_file_open" },
    .{ file_calls, "close", "(I)I", "zjar_file_close" },
    .{ file_calls, "sync", "(I)I", "zjar_file_sync" },
    .{ file_calls, "read", "(I[BII)I", "zjar_file_read" },
    .{ file_calls, "write", "(I[BII)I", "zjar_file_write" },
    .{ file_calls, "move", "(IJ)J", "zjar_file_move" },
    .{ file_calls, "seek", "(IJ)J", "zjar_file_seek" },
    .{ file_calls, "length", "(I)J", "zjar_file_length" },
    .{ file_calls, "setLength", "(IJ)I", "zjar_file_set_length" },
    .{ file_calls, "available", "(I)I", "zjar_file_available" },
    .{ file_calls, "state", "(Ljava/lang/String;I)J", "zjar_file_state" },
    .{ file_calls, "may", "(Ljava/lang/String;I)Z", "zjar_file_may" },
    .{ file_calls, "change", "(Ljava/lang/String;IJ)I", "zjar_file_change" },
    .{ file_calls, "rename", "(Ljava/lang/String;Ljava/lang/String;)I", "zjar_file_rename" },
    .{ file_calls, "names", "(Ljava/lang/String;)Ljava/lang/String;", "zjar_file_names" },
    .{ file_calls, "real", "(Ljava/lang/String;)Ljava/lang/String;", "zjar_file_real" },
    .{ file_calls, "problem", "(I)Ljava/lang/String;", "zjar_file_problem" },
    .{ path_calls, "open", "(Ljava/lang/String;II)I", "zjar_path_open" },
    .{ open_file, "close", "(I)I", "zjar_file_close" },
    .{ open_file, "sync", "(I)I", "zjar_file_sync" },
    .{ open_file, "read", "(I[BII)I", "zjar_file_read" },
    .{ open_file, "write", "(I[BII)I", "zjar_file_write" },
    .{ open_file, "readAt", "(I[BIIJ)I", "zjar_file_read_at" },
    .{ open_file, "writeAt", "(I[BIIJ)I", "zjar_file_write_at" },
    .{ open_file, "move", "(IJ)J", "zjar_file_move" },
    .{ open_file, "seek", "(IJ)J", "zjar_file_seek" },
    .{ open_file, "length", "(I)J", "zjar_file_length" },
    .{ open_file, "setLength", "(IJ)I", "zjar_file_set_length" },
    .{ open_file, "identity", "(I[J)I", "zjar_file_identity" },
    .{ open_file, "lock", "(IJJIZ)I", "zjar_file_lock" },
    .{ open_file, "problem", "(I)Ljava/lang/String;", "zjar_file_problem" },
    .{ path_calls, "close", "(I)I", "zjar_file_close" },
    .{ path_calls, "read", "(I[BII)I", "zjar_file_read" },
    .{ path_calls, "write", "(I[BII)I", "zjar_file_write" },
    .{ path_calls, "move", "(IJ)J", "zjar_file_move" },
    .{ path_calls, "size", "(I)J", "zjar_path_size" },
    .{ path_calls, "state", "(Ljava/lang/String;Z[J)I", "zjar_path_state" },
    .{ path_calls, "access", "(Ljava/lang/String;I)I", "zjar_path_access" },
    .{ path_calls, "change", "(Ljava/lang/String;II)I", "zjar_path_change" },
    .{ path_calls, "set", "(Ljava/lang/String;IIZ)I", "zjar_path_set" },
    .{ path_calls, "contentType", "(Ljava/lang/String;)Ljava/lang/String;", "zjar_path_content_type" },
    .{ "java/nio/file/Owners", "name", "(IZ)Ljava/lang/String;", "zjar_owner_name" },
    .{ "java/nio/file/Owners", "number", "(Ljava/lang/String;Z)J", "zjar_owner_number" },
    .{ "java/nio/file/UserView", "names", "(Ljava/lang/String;Z[I)Ljava/lang/String;", "zjar_attribute_names" },
    .{ "java/nio/file/UserView", "get", "(Ljava/lang/String;ZLjava/lang/String;[B)I", "zjar_attribute_get" },
    .{ "java/nio/file/UserView", "put", "(Ljava/lang/String;ZLjava/lang/String;[B)I", "zjar_attribute_put" },
    .{ "java/nio/file/UserView", "remove", "(Ljava/lang/String;ZLjava/lang/String;)I", "zjar_attribute_remove" },
    .{ "java/nio/file/SystemStore", "about", "(Ljava/lang/String;[J[I)Ljava/lang/String;", "zjar_store_about" },
    .{ "java/nio/file/SystemStore", "places", "()Ljava/lang/String;", "zjar_store_places" },
    .{ path_calls, "times", "(Ljava/lang/String;Z[J)I", "zjar_path_times" },
    .{ path_calls, "both", "(Ljava/lang/String;Ljava/lang/String;I)I", "zjar_path_both" },
    .{ path_calls, "names", "(Ljava/lang/String;[I)Ljava/lang/String;", "zjar_path_names" },
    .{ path_calls, "target", "(Ljava/lang/String;[I)Ljava/lang/String;", "zjar_path_target" },
    .{ path_calls, "real", "(Ljava/lang/String;[I)Ljava/lang/String;", "zjar_path_real" },
    .{ path_calls, "marks", "(Ljava/lang/String;Z)Ljava/lang/String;", "zjar_path_marks" },
    .{ "java/net/UriText", "composed", "(Ljava/lang/String;Z)Ljava/lang/String;", "zjar_path_marks" },
    .{ path_calls, "problem", "(I)Ljava/lang/String;", "zjar_file_problem" },
    .{ "sun/net/www/Handlers", "stop", "(Ljava/lang/String;)V", "zjar_not_supported" },
    .{ tls_calls, "open", "(Ljava/lang/String;)J", "zjar_tls_open" },
    .{ tls_calls, "free", "(J)V", "zjar_tls_free" },
    .{ tls_calls, "handshake", "(J)I", "zjar_tls_handshake" },
    .{ tls_calls, "read", "(J[BII)I", "zjar_tls_read" },
    .{ tls_calls, "write", "(J[BII)I", "zjar_tls_write" },
    .{ tls_calls, "end", "(J)V", "zjar_tls_end" },
    .{ tls_calls, "feed", "(J[BI)V", "zjar_tls_feed" },
    .{ tls_calls, "take", "(J[B)I", "zjar_tls_take" },
    .{ tls_calls, "suite", "(J)I", "zjar_tls_suite" },
    .{ tls_calls, "certificate", "(JI[B)I", "zjar_tls_certificate" },
    .{ tls_calls, "request", "(J[B)I", "zjar_tls_request" },
    .{ tls_calls, "identify", "(J[B[BZ)I", "zjar_tls_identify" },
    .{ tls_calls, "check", "(JLjava/lang/String;)I", "zjar_tls_check" },
    .{ "sun/security/ssl/SystemTrust", "check", "([BZ)I", "zjar_tls_trusts" },
    .{ "sun/security/ssl/SystemTrust", "roots", "([B)I", "zjar_tls_roots" },
    .{ "com/sun/crypto/provider/CommonCrypto", "derive", "(I[B[BI[B)I", "zjar_tls_derive" },
    .{ "com/sun/crypto/provider/CommonCrypto", "mac", "(I[B[B[B)V", "zjar_tls_mac" },
    .{ "com/sun/crypto/provider/CommonCrypto", "blocks", "(IZ[B[B[BII[B)I", "zjar_tls_blocks" },
    .{ "com/sun/crypto/provider/CommonCrypto", "count", "([B[BI[BII[BI)I", "zjar_tls_count" },
    .{ "com/sun/crypto/provider/CommonCrypto", "hash", "([B[B[BII)V", "zjar_tls_hash" },
    .{ "sun/security/util/SystemKeys", "verify", "(Z[BLjava/lang/String;[B[B)I", "zjar_tls_verify" },
    .{ "sun/security/util/SystemKeys", "raw", "(Z[B[B[B)I", "zjar_tls_raw" },
    .{ "sun/security/util/SystemKeys", "sign", "([B[B[B)I", "zjar_tls_sign" },
    .{ "sun/security/util/SystemKeys", "agree", "([B[B[B)I", "zjar_tls_agree" },
    .{ "sun/security/util/SystemKeys", "make", "(ZI[B)I", "zjar_tls_make" },
    .{ process_calls, "open", "(Ljava/lang/String;I)I", "zjar_file_open" },
    .{ process_calls, "available", "(I)I", "zjar_file_available" },
    .{ process_calls, "problem", "(I)Ljava/lang/String;", "zjar_file_problem" },
    .{ process_calls, "pipe", "([I)I", "zjar_process_pipe" },
    .{ process_calls, "start", "([Ljava/lang/String;[Ljava/lang/String;Ljava/lang/String;III)I", "zjar_process_start" },
    .{ process_calls, "result", "(I)I", "zjar_process_result" },
    .{ process_calls, "await", "(IJ)V", "zjar_process_await" },
    .{ process_calls, "signal", "(IZ)Z", "zjar_process_signal" },
    .{ process_calls, "find", "(I[J)Z", "zjar_process_find" },
    .{ process_calls, "everyone", "([J)I", "zjar_process_everyone" },
    .{ process_calls, "command", "(I)Ljava/lang/String;", "zjar_process_command" },
    .{ process_calls, "user", "(I)Ljava/lang/String;", "zjar_process_user" },
    .{ process_calls, "own", "()I", "zjar_process_own" },
    .{ process_calls, "used", "()J", "zjar_process_used" },
    .{ inet_calls, "find", "(Ljava/lang/String;[B)I", "zjar_net_find" },
    .{ inet_calls, "problem", "(I)Ljava/lang/String;", "zjar_net_problem" },
    .{ inet_calls, "name", "([B)Ljava/lang/String;", "zjar_net_name" },
    .{ inet_calls, "ownName", "()Ljava/lang/String;", "zjar_net_own_name" },
    .{ inet_calls, "scope", "(Ljava/lang/String;)I", "zjar_net_scope" },
    .{ inet_calls, "interfaces", "([B)I", "zjar_net_interfaces" },
    .{ inet_calls, "about", "(Ljava/lang/String;I)I", "zjar_net_about" },
    .{ inet_calls, "hardware", "(Ljava/lang/String;[B)I", "zjar_net_hardware" },
    .{ socket_calls, "open", "(IZ)I", "zjar_socket_open" },
    .{ socket_calls, "bind", "(I[BII)I", "zjar_socket_bind" },
    .{ socket_calls, "listen", "(II)I", "zjar_socket_listen" },
    .{ socket_calls, "connect", "(I[BIII)I", "zjar_socket_connect" },
    .{ socket_calls, "accept", "(II)I", "zjar_socket_accept" },
    .{ socket_calls, "read", "(I[BIII)I", "zjar_socket_read" },
    .{ socket_calls, "write", "(I[BII)I", "zjar_socket_write" },
    .{ socket_calls, "urgent", "(II)I", "zjar_socket_urgent" },
    .{ socket_calls, "bell", "()I", "zjar_socket_bell" },
    .{ socket_calls, "ring", "(I)V", "zjar_socket_ring" },
    .{ socket_calls, "finish", "(I)I", "zjar_socket_finish" },
    .{ socket_calls, "put", "(I[BII)I", "zjar_socket_put" },
    .{ socket_calls, "await", "(IZI)I", "zjar_socket_await" },
    .{ socket_calls, "select", "([I[IIII)I", "zjar_socket_select" },
    .{ socket_calls, "pipe", "([I)I", "zjar_socket_pipe" },
    .{ socket_calls, "send", "(I[BII[BIII)I", "zjar_socket_send" },
    .{ socket_calls, "receive", "(I[BII[BI)I", "zjar_socket_receive" },
    .{ socket_calls, "disconnect", "(I[BII)I", "zjar_socket_disconnect" },
    .{ socket_calls, "group", "(I[B[BIZ)I", "zjar_socket_group" },
    .{ socket_calls, "available", "(I)I", "zjar_socket_available" },
    .{ socket_calls, "shutdown", "(IZ)I", "zjar_socket_shutdown" },
    .{ socket_calls, "close", "(I)V", "zjar_socket_close" },
    .{ socket_calls, "address", "(I[B)I", "zjar_socket_address" },
    .{ socket_calls, "option", "(II)I", "zjar_socket_option" },
    .{ socket_calls, "setOption", "(III)I", "zjar_socket_set_option" },
    .{ socket_calls, "problem", "(I)Ljava/lang/String;", "zjar_file_problem" },
};

const standard: Op = .{ .call = .{ .opcode = 0xb8, .class = print_stream, .name = "-standard", .descriptor = "(Z)Ljava/io/PrintStream;" } };
const system_out = stream("out");
const system_err = stream("err");

fn stream(name: []const u8) classfile.Field {
    return .{ .access_flags = acc.public | acc.static | acc.final, .name = name, .descriptor = "L" ++ print_stream ++ ";", .attributes = &.{} };
}

/// The methods of `Appendable`, which call those that return the class itself.
pub fn appendable(comptime of: []const u8) [3]Method {
    var out: [3]Method = undefined;
    for (&out, [_][]const u8{ "(Ljava/lang/CharSequence;)", "(Ljava/lang/CharSequence;II)", "(C)" }, [_][]const Op{ &.{aload_1}, &.{ aload_1, iload_2, iload_3 }, &.{iload_1} }) |*method, takes, args| {
        const own = Op{ .call = .{ .opcode = 0xb6, .name = "append", .descriptor = takes ++ "L" ++ of ++ ";" } };
        method.* = .{ .flags = acc.public | acc.bridge | acc.synthetic, .name = "append", .descriptor = takes ++ "Ljava/lang/Appendable;", .body = .{ .code = [_]Op{aload_0} ++ args ++ [_]Op{ own, areturn } } };
    }
    return out;
}

const throwable_methods = [_]Method{
    .{ .name = "getMessage", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, field(0xb4, message), areturn } } },
    .{ .name = "getLocalizedMessage", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{
        aload_0,
        .{ .call = .{ .opcode = 0xb6, .name = "getMessage", .descriptor = "()Ljava/lang/String;" } },
        areturn,
    } } },
    .{ .name = "getCause", .descriptor = "()Ljava/lang/Throwable;", .body = .{ .code = &.{ aload_0, field(0xb4, cause), areturn } } },
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{
        aload_0,                                                                                               aload_0,
        .{ .call = .{ .opcode = 0xb6, .name = "getLocalizedMessage", .descriptor = "()Ljava/lang/String;" } }, static("-text", "(Ljava/lang/Throwable;Ljava/lang/String;)Ljava/lang/String;"),
        areturn,
    } } },
    helper("-text", "(Ljava/lang/Throwable;Ljava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_throwable_text" }),
    // Null for null.
    .{
        .flags = acc.private | acc.static,
        .name = "-describe",
        .descriptor = "(Ljava/lang/Throwable;)Ljava/lang/String;",
        .body = .{
            .code = &.{
                aload_0,                                                                                    branch(ifnonnull, 0),
                aconst_null,                                                                                areturn,
                target(0),                                                                                  aload_0,
                .{ .call = .{ .opcode = 0xb6, .name = "toString", .descriptor = "()Ljava/lang/String;" } }, areturn,
            },
        },
    },
    // What Java does when nothing catches the exception. `zjar_uncaught` in
    // runtime.c prints the same without calls.
    .{ .flags = acc.public | acc.static, .name = report, .descriptor = report_descriptor, .body = .{ .code = &.{
        standard_error,                                                                                                  .{ .string = "Exception in thread \"main\" " },
        .{ .call = .{ .opcode = 0xb6, .class = print_stream, .name = "print", .descriptor = "(Ljava/lang/String;)V" } }, aload_0,
        standard_error,                                                                                                  .{ .call = .{ .opcode = 0xb6, .name = "printStackTrace", .descriptor = "(Ljava/io/PrintStream;)V" } },
        @"return",
    } } },
    .{ .name = "initCause", .descriptor = "(Ljava/lang/Throwable;)Ljava/lang/Throwable;", .body = .{ .code = &.{
        aload_0,                field(0xb4, has_cause), branch(ifeq, 0),
        aload_0,                aload_1,                static("-overwritten", "(Ljava/lang/Throwable;Ljava/lang/Throwable;)Ljava/lang/IllegalStateException;"),
        athrow,                 target(0),              aload_1,
        aload_0,                branch(if_acmpne, 1),   .{ .string = "Self-causation not permitted" },
        aload_0,                itself,                 athrow,
        target(1),              aload_0,                aload_1,
        field(0xb5, cause),     aload_0,                iconst_1,
        field(0xb5, has_cause), aload_0,                areturn,
    } } },
    .{ .flags = acc.private | acc.static, .name = "-fill", .descriptor = "(Ljava/lang/Throwable;Z)V", .body = .{ .code = &([_]Op{ iload_1, branch(ifeq, 0) } ++ fill ++ [_]Op{ @"return", target(0), aload_0, iconst_1, field(0xb5, untraced), @"return" }) } },
    .{ .flags = acc.private | acc.static, .name = "-overwritten", .descriptor = "(Ljava/lang/Throwable;Ljava/lang/Throwable;)Ljava/lang/IllegalStateException;", .body = .{
        .code = new("java/lang/IllegalStateException", "(Ljava/lang/String;Ljava/lang/Throwable;)V", &.{ aload_1, static("-said", "(Ljava/lang/Throwable;)Ljava/lang/String;"), static("-overwrite", "(Ljava/lang/String;)Ljava/lang/String;"), aload_0 }) ++ [_]Op{areturn},
    } },
    .{ .flags = acc.private | acc.static, .name = "-said", .descriptor = "(Ljava/lang/Throwable;)Ljava/lang/String;", .body = .{ .code = &.{
        aload_0, branch(ifnonnull, 0), .{ .string = "a null" }, areturn, target(0),
        aload_0, text_of,              areturn,
    } } },
    helper("-overwrite", "(Ljava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_overwrite" }),
    .{ .flags = acc.private | acc.static, .name = "-itself", .descriptor = "(Ljava/lang/String;Ljava/lang/Throwable;)Ljava/lang/IllegalArgumentException;", .body = .{
        .code = new("java/lang/IllegalArgumentException", "(Ljava/lang/String;Ljava/lang/Throwable;)V", &.{ aload_0, aload_1 }) ++ [_]Op{areturn},
    } },
    .{ .flags = acc.public | acc.final, .name = "addSuppressed", .descriptor = "(Ljava/lang/Throwable;)V", .body = .{
        .code = [_]Op{
            aload_1,                                         aload_0,   branch(if_acmpne, 0),
            .{ .string = "Self-suppression not permitted" }, aload_1,   itself,
            athrow,                                          target(0), aload_1,
            branch(ifnonnull, 1),
        } ++ new("java/lang/NullPointerException", "(Ljava/lang/String;)V", &.{.{ .string = "Cannot suppress a null exception." }}) ++ [_]Op{
            athrow,
            target(1),
            aload_0,
            field(0xb4, unsuppressing),
            branch(ifeq, 2),
            @"return",
            target(2),
            aload_0,
        } ++ new(suppressed, "(Ljava/lang/Throwable;)V", &.{aload_1}) ++ [_]Op{ static("-link", "(Ljava/lang/Throwable;L" ++ suppressed ++ ";)V"), @"return" },
    } },
    .{ .flags = acc.private | acc.static, .name = "-link", .descriptor = "(Ljava/lang/Throwable;L" ++ suppressed ++ ";)V", .body = .{ .code = &.{
        aload_0,           field(0xb4, first), branch(ifnonnull, 0),
        aload_0,           aload_1,            field(0xb5, first),
        aload_0,           aload_1,            field(0xb5, last),
        @"return",         target(0),          aload_0,
        field(0xb4, last), aload_1,            ofSuppressed(0xb5, next),
        aload_0,           aload_1,            field(0xb5, last),
        @"return",
    } } },
    .{ .flags = acc.public | acc.final, .name = "getSuppressed", .descriptor = "()[Ljava/lang/Throwable;", .body = .{ .code = &.{
        aload_0, static("-count", "(Ljava/lang/Throwable;)I"),                                             .{ .class = .{ .opcode = 0xbd, .name = throwable } },
        aload_0, static("-listed", "([Ljava/lang/Throwable;Ljava/lang/Throwable;)[Ljava/lang/Throwable;"), areturn,
    } } },
    helper("-count", "(Ljava/lang/Throwable;)I", .{ .symbol = "zjar_suppressed_count" }),
    // What `read` of Failures.java gives. The local: the index of the next
    // suppressed exception.
    .{ .flags = acc.private | acc.static, .name = refill, .descriptor = "(Ljava/lang/Throwable;[Ljava/lang/Object;)V", .locals = &.{"I"}, .body = .{ .code = [_]Op{
        aload_0,                      aload_1,                 iconst_0, aaload,                     as(string),              field(0xb5, message),
        aload_0,                      aload_1,                 iconst_1, aaload,                     as(throwable),           field(0xb5, cause),
        aload_0,                      aload_1,                 iconst_2, aaload,                     as("java/lang/Boolean"), is_true,
        field(0xb5, has_cause),       aload_0,                 aload_1,  iconst_3,                   aaload,                  as(traces.array_name),
        field(0xb5, traces.elements), aload_0,                 aload_1,  iconst_4,                   aaload,                  as("java/lang/Boolean"),
        is_true,                      field(0xb5, untraced),   aload_0,  aload_1,                    bipush,                  .{ .byte = 6 },
        aaload,                       as("java/lang/Boolean"), is_true,  field(0xb5, unsuppressing), iconst_0,                istore_2,
        target(0),                    iload_2,                 aload_1,  iconst_5,                   aaload,                  as("[Ljava/lang/Throwable;"),
        arraylength,                  branch(if_icmpge, 1),    aload_0,
    } ++ new(suppressed, "(Ljava/lang/Throwable;)V", &.{ aload_1, iconst_5, aaload, as("[Ljava/lang/Throwable;"), iload_2, aaload }) ++ [_]Op{
        static("-link", "(Ljava/lang/Throwable;L" ++ suppressed ++ ";)V"), iload_2, iconst_1, iadd, istore_2, branch(goto, 0), target(1), @"return",
    } } },
    helper("-listed", "([Ljava/lang/Throwable;Ljava/lang/Throwable;)[Ljava/lang/Throwable;", .{ .symbol = "zjar_suppressed" }),
} ++ traces.methods;
pub const standard_error: Op = .{ .field = .{ .opcode = 0xb2, .class = "java/lang/System", .name = "err", .descriptor = "L" ++ print_stream ++ ";" } };
const itself: Op = static("-itself", "(Ljava/lang/String;Ljava/lang/Throwable;)Ljava/lang/IllegalArgumentException;");
const text_of: Op = .{ .call = .{ .opcode = 0xb8, .class = string, .name = "valueOf", .descriptor = "(Ljava/lang/Object;)Ljava/lang/String;" } };
pub const get_cause: Op = .{ .call = .{ .opcode = 0xb6, .name = "getCause", .descriptor = "()Ljava/lang/Throwable;" } };
const fill: [3]Op = .{ aload_0, .{ .call = .{ .opcode = 0xb6, .name = "fillInStackTrace", .descriptor = "()Ljava/lang/Throwable;" } }, pop };

const is_true: Op = virtualOf("java/lang/Boolean", "booleanValue", "()Z");

/// The methods of `Throwable` that fill one from a stream, and that report one.
pub const refill = "-refill";
pub const report = "-report";
const report_descriptor = "(Ljava/lang/Throwable;)V";

/// `struct throwable` in runtime.c has them too.
const message = hidden("detailMessage", "Ljava/lang/String;");
const cause = hidden("cause", "Ljava/lang/Throwable;");
/// Java has the exception itself as its cause until it is set.
const has_cause = hidden("-has-cause", "Z");
const unsuppressing = hidden("-unsuppressing", "Z");
/// The exception never gets a trace.
pub const untraced = hidden("-untraced", "Z");
/// Java makes the message only when asked, so the field has none.
const message_computed = hidden("-computed", "Z");
/// The suppressed exceptions, with the first one first.
pub const first = hidden("-first", "L" ++ suppressed ++ ";");
const last = hidden("-last", "L" ++ suppressed ++ ";");
/// Only runtime.c looks into it.
const trace = hidden("-trace", "[J");

/// A link of that list, for which Java has an `ArrayList`. No class of the
/// program can name it: only `java.base` has classes in its package.
pub const suppressed = "java/lang/-Suppressed";
pub const exception = package("exception", "Ljava/lang/Throwable;");
pub const next = package("next", "L" ++ suppressed ++ ";");
const suppressed_methods = [_]Method{.{ .flags = 0, .name = "<init>", .descriptor = "(Ljava/lang/Throwable;)V", .body = .{ .code = &.{
    aload_0,                .{ .call = .{ .opcode = 0xb7, .class = object, .name = "<init>", .descriptor = "()V" } },
    aload_0,                aload_1,
    field(0xb5, exception), @"return",
} } }};

fn package(name: []const u8, descriptor: []const u8) classfile.Field {
    return .{ .access_flags = 0, .name = name, .descriptor = descriptor, .attributes = &.{} };
}

fn ofSuppressed(opcode: u8, of: classfile.Field) Op {
    return .{ .field = .{ .opcode = opcode, .class = suppressed, .name = of.name, .descriptor = of.descriptor } };
}

fn new(comptime class_name: []const u8, comptime descriptor: []const u8, comptime args: []const Op) []const Op {
    return [_]Op{ .{ .class = .{ .opcode = 0xbb, .name = class_name } }, dup } ++ args ++ [_]Op{.{ .call = .{ .opcode = 0xb7, .class = class_name, .name = "<init>", .descriptor = descriptor } }};
}

fn branch(opcode: u8, to: u8) Op {
    return .{ .branch = .{ .opcode = opcode, .to = to } };
}

fn target(number: u8) Op {
    return .{ .target = number };
}
const ifeq = 0x99;
const ifne = 0x9a;
const iflt = 0x9b;
const if_icmple = 0xa4;
const ifnull = 0xc6;
const ifge = 0x9c;
const if_icmplt = 0xa1;
const if_acmpne = 0xa6;
const goto = 0xa7;
const ifnonnull = 0xc7;

const aconst_null: Op = .{ .byte = 0x01 };
const iconst_0: Op = .{ .byte = 0x03 };
const iconst_1: Op = .{ .byte = 0x04 };
const lconst_0: Op = .{ .byte = 0x09 };
const iconst_2: Op = .{ .byte = 0x05 };
const iconst_3: Op = .{ .byte = 0x06 };
const iconst_4: Op = .{ .byte = 0x07 };
const iconst_5: Op = .{ .byte = 0x08 };
const lmul: Op = .{ .byte = 0x69 };
const imul: Op = .{ .byte = 0x68 };
const lload_0: Op = .{ .byte = 0x1e };
const iconst_m1: Op = .{ .byte = 0x02 };
const i2l: Op = .{ .byte = 0x85 };
const l2i: Op = .{ .byte = 0x88 };
const i2c: Op = .{ .byte = 0x92 };
const i2b: Op = .{ .byte = 0x91 };
const i2s: Op = .{ .byte = 0x93 };
const ldiv: Op = .{ .byte = 0x6d };
const lushr: Op = .{ .byte = 0x7d };
const iushr: Op = .{ .byte = 0x7c };
const iand: Op = .{ .byte = 0x7e };
const land: Op = .{ .byte = 0x7f };
const ior: Op = .{ .byte = 0x80 };
const lxor: Op = .{ .byte = 0x83 };
const lcmp: Op = .{ .byte = 0x94 };
const pop2: Op = .{ .byte = 0x58 };
const lreturn: Op = .{ .byte = 0xad };
const ifgt = 0x9d;
const if_icmpeq = 0x9f;
const if_icmpne = 0xa0;
const if_icmpge = 0xa2;
const if_icmpgt = 0xa3;
const iload_0: Op = .{ .byte = 0x1a };
const iload_1: Op = .{ .byte = 0x1b };
const iload_2: Op = .{ .byte = 0x1c };
const lload_2: Op = .{ .byte = 0x20 };
const fload_2: Op = .{ .byte = 0x24 };
const dload_2: Op = .{ .byte = 0x28 };
const lload_1: Op = .{ .byte = 0x1f };
const fload_1: Op = .{ .byte = 0x23 };
const dload_1: Op = .{ .byte = 0x27 };
const iload_3: Op = .{ .byte = 0x1d };
const iload_4: [2]Op = .{ .{ .byte = 0x15 }, .{ .byte = 4 } };
const iload_5: [2]Op = .{ .{ .byte = 0x15 }, .{ .byte = 5 } };
const astore_0: Op = .{ .byte = 0x4b };
const aaload: Op = .{ .byte = 0x32 };
const aastore: Op = .{ .byte = 0x53 };
const iaload: Op = .{ .byte = 0x2e };
const caload: Op = .{ .byte = 0x34 };
const iadd: Op = .{ .byte = 0x60 };
const castore: Op = .{ .byte = 0x55 };
const istore_2: Op = .{ .byte = 0x3d };
const astore_1: Op = .{ .byte = 0x4c };
const astore_2: Op = .{ .byte = 0x4d };
const isub: Op = .{ .byte = 0x64 };
const ixor: Op = .{ .byte = 0x82 };
const iinc: Op = .{ .byte = 0x84 };
const slot_1: Op = .{ .byte = 1 };
const slot_2: Op = .{ .byte = 2 };
const slot_3: Op = .{ .byte = 3 };
const slot_4: Op = .{ .byte = 4 };
const bipush: Op = .{ .byte = 0x10 };
const sixteen: Op = .{ .byte = 16 };
const by_1: Op = .{ .byte = 1 };
const arraylength: Op = .{ .byte = 0xbe };
const newarray: Op = .{ .byte = 0xbc };
const char: Op = .{ .byte = 5 };
const athrow: Op = .{ .byte = 0xbf };
const pop: Op = .{ .byte = 0x57 };
const dup: Op = .{ .byte = 0x59 };
const @"return": Op = .{ .byte = 0xb1 };
const aload_0: Op = .{ .byte = 0x2a };
const aload_1: Op = .{ .byte = 0x2b };
const aload_2: Op = .{ .byte = 0x2c };
const aload_3: Op = .{ .byte = 0x2d };
const areturn: Op = .{ .byte = 0xb0 };
const ireturn: Op = .{ .byte = 0xac };
const describe: Op = .{ .call = .{ .opcode = 0xb8, .name = "-describe", .descriptor = "(Ljava/lang/Throwable;)Ljava/lang/String;" } };

fn field(opcode: u8, of: classfile.Field) Op {
    return .{ .field = .{ .opcode = opcode, .name = of.name, .descriptor = of.descriptor } };
}

pub const enumeration = "java/lang/Enum";
pub const record = "java/lang/Record";
const record_methods = [_]Method{
    .{ .flags = acc.protected, .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{ aload_0, make_object, @"return" } } },
    .{ .flags = acc.public | acc.abstract, .name = "equals", .descriptor = "(Ljava/lang/Object;)Z", .body = .abstract },
    .{ .flags = acc.public | acc.abstract, .name = "hashCode", .descriptor = "()I", .body = .abstract },
    .{ .flags = acc.public | acc.abstract, .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .abstract },
};
const enum_name = hidden("name", "Ljava/lang/String;");
const ordinal = hidden("ordinal", "I");

const get_super: Op = .{ .call = .{ .opcode = 0xb6, .class = class, .name = "getSuperclass", .descriptor = "()Ljava/lang/Class;" } };

const enum_methods = [_]Method{
    .{ .flags = acc.protected, .name = "<init>", .descriptor = "(Ljava/lang/String;I)V", .body = .{ .code = &.{ aload_0, make_object, aload_0, aload_1, field(0xb5, enum_name), aload_0, iload_2, field(0xb5, ordinal), @"return" } } },
    .{ .flags = acc.public | acc.final, .name = "name", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, field(0xb4, enum_name), areturn } } },
    .{ .flags = acc.public | acc.final, .name = "ordinal", .descriptor = "()I", .body = .{ .code = &.{ aload_0, field(0xb4, ordinal), ireturn } } },
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, field(0xb4, enum_name), areturn } } },
    .{ .flags = acc.protected | acc.final, .name = "clone", .descriptor = "()Ljava/lang/Object;", .body = .{ .code = new("java/lang/CloneNotSupportedException", "()V", &.{}) ++ [_]Op{athrow} } },
    .{ .flags = acc.public | acc.final, .name = "equals", .descriptor = "(Ljava/lang/Object;)Z", .body = .{ .code = &.{ aload_0, aload_1, .{ .call = .{ .opcode = 0xb7, .class = object, .name = "equals", .descriptor = "(Ljava/lang/Object;)Z" } }, ireturn } } },
    .{ .flags = acc.public | acc.final, .name = "hashCode", .descriptor = "()I", .body = .{ .code = &.{ aload_0, .{ .call = .{ .opcode = 0xb7, .class = object, .name = "hashCode", .descriptor = "()I" } }, ireturn } } },
    .{ .flags = acc.public | acc.bridge | acc.synthetic, .name = "compareTo", .descriptor = "(Ljava/lang/Object;)I", .body = .{ .code = &.{
        aload_0,                                                                                    aload_1, .{ .class = .{ .opcode = 0xc0, .name = enumeration } },
        .{ .call = .{ .opcode = 0xb6, .name = "compareTo", .descriptor = "(Ljava/lang/Enum;)I" } }, ireturn,
    } } },
    .{ .flags = acc.public | acc.final, .name = "compareTo", .descriptor = "(Ljava/lang/Enum;)I", .body = .{ .code = [_]Op{aload_0} ++
        need(aload_1, "Cannot invoke \"Object.getClass()\" because \"other\"") ++ [_]Op{ static("-same", "(Ljava/lang/Enum;Ljava/lang/Enum;)Z"), branch(ifne, 0) } ++
        new("java/lang/ClassCastException", "()V", &.{}) ++
        [_]Op{ athrow, target(0), aload_0, field(0xb4, ordinal), aload_1, field(0xb4, ordinal), isub, ireturn } } },
    helper("-need", "(Ljava/lang/Object;Ljava/lang/String;)V", missing),
    // Whether both are constants of the same class.
    helper("-same", "(Ljava/lang/Enum;Ljava/lang/Enum;)Z", .{ .symbol = "zjar_same_enum" }),
    // A constant with a body has a class of its own below the enum class.
    .{ .flags = acc.public | acc.final, .name = "getDeclaringClass", .descriptor = "()Ljava/lang/Class;", .body = .{ .code = &.{
        aload_0,              get_class, get_super, .{ .class = .{ .opcode = 0x13, .name = enumeration } },
        branch(if_acmpne, 0), aload_0,   get_class, areturn,
        target(0),            aload_0,   get_class, get_super,
        areturn,
    } } },
    computed("valueOf", "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Enum;", &(need(aload_0, "Cannot invoke \"java.lang.Class.enumConstantDirectory()\" because \"enumClass\"") ++
        [_]Op{ aload_1, aload_0, constants, iconst_0, static("-find", "(Ljava/lang/Class;Ljava/lang/String;[Ljava/lang/Enum;I)Ljava/lang/Enum;"), areturn })),
    // From this index on.
    hiddenMethod("-find", "(Ljava/lang/Class;Ljava/lang/String;[Ljava/lang/Enum;I)Ljava/lang/Enum;", [_]Op{ aload_2, branch(ifnonnull, 0) } ++
        new("java/lang/IllegalArgumentException", "(Ljava/lang/String;)V", &.{ aload_0, get_name, .{ .string = " is not an enum class" }, concat }) ++ [_]Op{
        athrow,               target(0), iload_3, aload_2,                arraylength, branch(if_icmpge, 1),
        aload_2,              iload_3,   aaload,  field(0xb4, enum_name), aload_1,     ofString("equals", "(Ljava/lang/Object;)Z"),
        branch(ifeq, 2),      aload_2,   iload_3, aaload,                 areturn,     target(2),
        iinc,                 slot_3,    by_1,    branch(goto, 0),        target(1),   aload_1,
        branch(ifnonnull, 3),
    } ++ new("java/lang/NullPointerException", "(Ljava/lang/String;)V", &.{.{ .string = "Name is null" }}) ++ [_]Op{ athrow, target(3) } ++
        new("java/lang/IllegalArgumentException", "(Ljava/lang/String;)V", &.{
            .{ .string = "No enum constant " }, aload_0, .{ .call = .{ .opcode = 0xb6, .class = class, .name = "getCanonicalName", .descriptor = "()Ljava/lang/String;" } }, text_of, concat, .{ .string = "." }, concat, aload_1, concat,
        }) ++ [_]Op{athrow}),
};

const any_number = "java/lang/Number";
const integer = "java/lang/Integer";
const long = "java/lang/Long";
const no_number = "java/lang/NumberFormatException";

const number_methods = [_]Method{
    .{ .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{ aload_0, make_object, @"return" } } },
    .{ .name = "intValue", .descriptor = "()I", .body = .abstract },
    .{ .name = "longValue", .descriptor = "()J", .body = .abstract },
    .{ .name = "floatValue", .descriptor = "()F", .body = .abstract },
    .{ .name = "doubleValue", .descriptor = "()D", .body = .abstract },
    .{ .name = "byteValue", .descriptor = "()B", .body = .{ .code = &.{ aload_0, call("intValue", "()I"), i2b, ireturn } } },
    .{ .name = "shortValue", .descriptor = "()S", .body = .{ .code = &.{ aload_0, call("intValue", "()I"), i2s, ireturn } } },
};

/// The class for the values of a primitive type.
fn wrapper(comptime of: u8, comptime name: []const u8, comptime own: []const Method) Entry {
    const is_number = of != 'C' and of != 'Z';
    return .{
        .name = name,
        .super = if (is_number) any_number else object,
        .fields = &([_]classfile.Field{ hidden("value", &.{of}), type_field } ++ switch (of) {
            'F', 'D' => [_]classfile.Field{},
            'Z' => [_]classfile.Field{ box_named(name, "TRUE"), box_named(name, "FALSE") },
            else => [_]classfile.Field{cache(name)},
        }),
        .methods = wrapperMethods(of, name) ++ own ++ [_]Method{described(switch (of) {
            'I', 'J', 'F', 'D' => null,
            else => "a value of " ++ name,
        }, acc.public)},
        .interfaces = if (is_number) &.{ "java/lang/Comparable", constable } else &.{ serializable, "java/lang/Comparable", constable },
        .flags = acc.public | acc.super | acc.final,
    };
}

/// The class for the values of a primitive type.
pub fn boxOf(of: u8) []const u8 {
    return switch (of) {
        'B' => "java/lang/Byte",
        'C' => "java/lang/Character",
        'D' => "java/lang/Double",
        'F' => "java/lang/Float",
        'I' => integer,
        'J' => long,
        'S' => "java/lang/Short",
        'Z' => "java/lang/Boolean",
        else => unreachable,
    };
}

/// Whether the type is that of a class for a primitive type.
pub fn isBox(descriptor: []const u8) bool {
    const names = [_][]const u8{ "Byte", "Short", "Integer", "Long", "Float", "Double", "Character", "Boolean" };
    for (names) |name| if (std.mem.startsWith(u8, descriptor, "Ljava/lang/") and std.mem.eql(u8, descriptor["Ljava/lang/".len .. descriptor.len - 1], name)) return true;
    return false;
}

/// The boxes that `valueOf` returns again and again.
fn cache(comptime name: []const u8) classfile.Field {
    return .{ .access_flags = acc.private | acc.static | acc.final, .name = "-cache", .descriptor = "[L" ++ name ++ ";", .attributes = &.{} };
}

fn box_named(comptime name: []const u8, comptime of: []const u8) classfile.Field {
    return .{ .access_flags = acc.public | acc.static | acc.final, .name = of, .descriptor = "L" ++ name ++ ";", .attributes = &.{} };
}

fn wrapperMethods(comptime of: u8, comptime name: []const u8) []const Method {
    @setEvalBranchQuota(20000);
    const p: []const u8 = &.{of};
    const box = "L" ++ name ++ ";";
    const int = of != 'J' and of != 'F' and of != 'D';
    const load_0: Op = .{ .byte = switch (of) {
        'J' => 0x1e,
        'F' => 0x22,
        'D' => 0x26,
        else => 0x1a,
    } };
    const load_1: Op = .{ .byte = load_0.byte + 1 };
    // The second argument of the same type.
    const load_next = if (of == 'J' or of == 'D') Op{ .byte = load_0.byte + 2 } else load_1;
    const return_it: Op = .{ .byte = switch (of) {
        'J' => 0xad,
        'F' => 0xae,
        'D' => 0xaf,
        else => 0xac,
    } };
    const value = field(0xb4, hidden("value", p));
    const compare = static("compare", "(" ++ p ++ p ++ ")I");
    const short_name = name["java/lang/".len..];
    const primitive = switch (of) {
        'I' => "int",
        'C' => "char",
        else => .{std.ascii.toLower(short_name[0])} ++ short_name[1..],
    };
    const shown = if (of == 'B' or of == 'S') "I" else p;
    const make = new(name, "(" ++ p ++ ")V", &.{load_0}) ++ [_]Op{areturn};

    var methods: []const Method = &.{
        .{ .name = "<init>", .descriptor = "(" ++ p ++ ")V", .body = .{ .code = &.{
            aload_0,                         .{ .call = .{ .opcode = 0xb7, .class = if (of == 'C' or of == 'Z') object else any_number, .name = "<init>", .descriptor = "()V" } },
            aload_0,                         load_1,
            field(0xb5, hidden("value", p)), @"return",
        } } },
        .{ .name = "equals", .descriptor = "(Ljava/lang/Object;)Z", .body = .{ .code = &([_]Op{ aload_1, is(name), branch(ifeq, 0), aload_0, value, aload_1, as(name), value } ++
            (if (int) [_]Op{branch(if_icmpne, 0)} else [_]Op{ compare, branch(ifne, 0) }) ++ [_]Op{ iconst_1, ireturn, target(0), iconst_0, ireturn }) } },
        .{ .name = "hashCode", .descriptor = "()I", .body = .{ .code = &.{ aload_0, value, static("hashCode", "(" ++ p ++ ")I"), ireturn } } },
        .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, value, static("toString", "(" ++ p ++ ")Ljava/lang/String;"), areturn } } },
        .{ .name = "compareTo", .descriptor = "(" ++ box ++ ")I", .body = .{ .code = &([_]Op{ aload_0, value } ++
            need(aload_1, "Cannot read field \"value\" because \"" ++ (if (of == 'Z') "b" else "another" ++ short_name) ++ "\"") ++ [_]Op{ value, compare, ireturn }) } },
        .{ .flags = acc.public | acc.bridge | acc.synthetic, .name = "compareTo", .descriptor = "(Ljava/lang/Object;)I", .body = .{ .code = &.{ aload_0, aload_1, as(name), call("compareTo", "(" ++ box ++ ")I"), ireturn } } },
        helper("-need", "(Ljava/lang/Object;Ljava/lang/String;)V", missing),
        .{ .flags = acc.public | acc.static, .name = "toString", .descriptor = "(" ++ p ++ ")Ljava/lang/String;", .body = .{ .code = &.{ load_0, .{ .call = .{ .opcode = 0xb8, .class = string, .name = "valueOf", .descriptor = "(" ++ shown ++ ")Ljava/lang/String;" } }, areturn } } },
        .{ .flags = acc.public | acc.static, .name = "compare", .descriptor = "(" ++ p ++ p ++ ")I", .body = switch (of) {
            'I' => .{ .code = &.{ iload_0, iload_1, branch(if_icmpge, 0), iconst_m1, ireturn, target(0), iload_0, iload_1, branch(if_icmple, 1), iconst_1, ireturn, target(1), iconst_0, ireturn } },
            'J' => .{ .code = &.{ load_0, load_next, lcmp, ireturn } },
            'F' => .{ .native = .{ .symbol = "zjar_compare_float" } },
            'D' => .{ .native = .{ .symbol = "zjar_compare_double" } },
            else => .{ .code = &.{ iload_0, iload_1, isub, ireturn } },
        } },
        .{ .flags = acc.public | acc.static, .name = "hashCode", .descriptor = "(" ++ p ++ ")I", .body = .{ .code = switch (of) {
            'J' => &.{ load_0, load_0, bipush, .{ .byte = 32 }, lushr, lxor, l2i, ireturn },
            'F' => &.{ load_0, static("floatToIntBits", "(F)I"), ireturn },
            'D' => &.{ load_0, static("doubleToLongBits", "(D)J"), .{ .call = .{ .opcode = 0xb8, .class = long, .name = "hashCode", .descriptor = "(J)I" } }, ireturn },
            'Z' => &([_]Op{ iload_0, branch(ifeq, 0) } ++ sipush(1231) ++ [_]Op{ ireturn, target(0) } ++ sipush(1237) ++ [_]Op{ireturn}),
            else => &.{ iload_0, ireturn },
        } } },
        .{ .flags = acc.public | acc.static, .name = "valueOf", .descriptor = "(" ++ p ++ ")" ++ box, .body = .{ .code = switch (of) {
            'F', 'D' => make,
            'Z' => &.{ iload_0, branch(ifeq, 0), field(0xb2, box_named(name, "TRUE")), areturn, target(0), field(0xb2, box_named(name, "FALSE")), areturn },
            'C' => [_]Op{ iload_0, bipush, .{ .byte = 127 }, branch(if_icmpgt, 0), field(0xb2, cache(name)), iload_0, aaload, areturn, target(0) } ++ make,
            'J' => [_]Op{ load_0, l2i, i2b, i2l, load_0, lcmp, branch(ifne, 0), field(0xb2, cache(name)), load_0, l2i } ++ sipush(128) ++ [_]Op{ iadd, aaload, areturn, target(0) } ++ make,
            else => [_]Op{ iload_0, i2b, iload_0, branch(if_icmpne, 0), field(0xb2, cache(name)), iload_0 } ++ sipush(128) ++ [_]Op{ iadd, aaload, areturn, target(0) } ++ make,
        } } },
    };
    if (of != 'C') {
        const parse = "parse" ++ .{std.ascii.toUpper(primitive[0])} ++ primitive[1..];
        methods = methods ++ [_]Method{.{ .name = "<init>", .descriptor = "(Ljava/lang/String;)V", .body = .{ .code = &.{
            aload_0, aload_1, static(parse, "(Ljava/lang/String;)" ++ p), .{ .call = .{ .opcode = 0xb7, .name = "<init>", .descriptor = "(" ++ p ++ ")V" } }, @"return",
        } } }};
    }
    if (of == 'F') methods = methods ++ [_]Method{.{ .name = "<init>", .descriptor = "(D)V", .body = .{ .code = &.{
        aload_0, .{ .byte = 0x27 }, .{ .byte = 0x90 }, .{ .call = .{ .opcode = 0xb7, .name = "<init>", .descriptor = "(F)V" } }, @"return",
    } } }};
    if (of == 'C' or of == 'Z') {
        methods = methods ++ [_]Method{.{ .name = primitive ++ "Value", .descriptor = "()" ++ p, .body = .{ .code = &.{ aload_0, value, return_it } } }};
    } else for ([_][]const u8{ "byte", "short", "int", "long", "float", "double" }, "BSIJFD", 0..) |to, d, i| {
        const kind: usize = switch (of) {
            'J' => 1,
            'F' => 2,
            'D' => 3,
            else => 0,
        };
        const to_kind = if (i < 2) 0 else i - 2;
        // Each type has the conversions to the other three, in this order.
        var convert: []const Op = if (kind == to_kind) &.{} else &.{.{ .byte = 0x85 + 3 * kind + to_kind - @intFromBool(to_kind > kind) }};
        if (i < 2 and of != d and !(of == 'B')) convert = convert ++ &[_]Op{if (i == 0) i2b else i2s};
        methods = methods ++ [_]Method{.{ .name = to ++ "Value", .descriptor = "()" ++ &[_]u8{d}, .body = .{ .code = [_]Op{ aload_0, value } ++ convert ++ [_]Op{.{ .byte = 0xac + to_kind }} } }};
    }
    const takes = "([Ljava/lang/Object;Ljava/lang/Object;I)V";
    const start: []const Op = switch (of) {
        'F', 'D' => return methods,
        'Z' => new(name, "(Z)V", &.{iconst_1}) ++ [_]Op{field(0xb3, box_named(name, "TRUE"))} ++ new(name, "(Z)V", &.{iconst_0}) ++ [_]Op{ field(0xb3, box_named(name, "FALSE")), @"return" },
        else => sipush(if (of == 'C') 128 else 256) ++ [_]Op{ .{ .class = .{ .opcode = 0xbd, .name = name } }, dup } ++
            new(name, "(" ++ p ++ ")V", &.{if (of == 'J') .{ .byte = 0x09 } else iconst_0}) ++ sipush(if (of == 'C') 0 else -128) ++
            [_]Op{ static("-fill", takes), field(0xb3, cache(name)), @"return" },
    };
    if (of != 'Z') methods = methods ++ [_]Method{helper("-fill", takes, .{ .symbol = "zjar_fill" })};
    return methods ++ [_]Method{.{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = start } }};
}

fn sipush(comptime v: i16) [3]Op {
    const pattern: u16 = @bitCast(v);
    return .{ .{ .byte = 0x11 }, .{ .byte = pattern >> 8 }, .{ .byte = pattern & 0xFF } };
}

/// A virtual method of any class.
fn virtualOf(class_name: []const u8, name: []const u8, descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb6, .class = class_name, .name = name, .descriptor = descriptor } };
}

/// A static method of any class.
fn staticOf(class_name: []const u8, name: []const u8, descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb8, .class = class_name, .name = name, .descriptor = descriptor } };
}

fn function(comptime name: []const u8, comptime descriptor: []const u8, comptime symbol: []const u8) Method {
    return .{ .flags = acc.public | acc.static, .name = name, .descriptor = descriptor, .body = .{ .native = .{ .symbol = symbol } } };
}

fn computed(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.public | acc.static, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

const ten = [_]Op{ bipush, .{ .byte = 10 } };

/// Integers from text. A short type takes what `int` takes and then checks it.
fn parses(comptime of: u8, comptime name: []const u8, comptime parse: []const u8) []const Method {
    const p: []const u8 = &.{of};
    const radix = "(Ljava/lang/String;I)" ++ p;
    const return_it: Op = if (of == 'J') .{ .byte = 0xad } else ireturn;
    const with_radix = static(parse, radix);
    const box = static("valueOf", "(" ++ p ++ ")L" ++ name ++ ";");
    const bad = "(Ljava/lang/String;I)Ljava/lang/String;";
    return &(.{
        computed(parse, "(Ljava/lang/String;)" ++ p, &([_]Op{aload_0} ++ ten ++ [_]Op{ with_radix, return_it })),
        computed("valueOf", "(Ljava/lang/String;)L" ++ name ++ ";", &([_]Op{aload_0} ++ ten ++ [_]Op{ with_radix, box, areturn })),
        computed("valueOf", "(Ljava/lang/String;I)L" ++ name ++ ";", &.{ aload_0, iload_1, with_radix, box, areturn }),
    } ++ if (of == 'I' or of == 'J') .{
        computed(parse, radix, [_]Op{ aload_0, iload_1, static("-is", "(Ljava/lang/String;I)Z"), branch(ifne, 0) } ++
            new(no_number, "(Ljava/lang/String;)V", &.{ aload_0, iload_1, static("-unparsed", bad) }) ++
            [_]Op{ athrow, target(0), aload_0, iload_1, static("-parsed", radix), return_it }),
        helper("-is", "(Ljava/lang/String;I)Z", .{ .symbol = if (of == 'I') "zjar_is_int" else "zjar_is_long" }),
        helper("-parsed", radix, .{ .symbol = if (of == 'I') "zjar_parse_int" else "zjar_parse_long" }),
        helper("-unparsed", bad, .{ .symbol = "zjar_unparsed" }),
    } else .{
        computed(parse, radix, [_]Op{ aload_0, iload_1, parse_int, if (of == 'B') i2b else i2s, aload_0, iload_1, parse_int, branch(if_icmpeq, 0) } ++
            new(no_number, "(Ljava/lang/String;)V", &.{ aload_0, iload_1, static("-outside", bad) }) ++
            [_]Op{ athrow, target(0), aload_0, iload_1, parse_int, if (of == 'B') i2b else i2s, ireturn }),
        helper("-outside", bad, .{ .symbol = "zjar_outside" }),
        computed("toUnsignedInt", "(" ++ p ++ ")I", if (of == 'B') &([_]Op{iload_0} ++ sipush(0xFF) ++ [_]Op{ iand, ireturn }) else &.{ iload_0, i2c, ireturn }),
        computed("compareUnsigned", "(" ++ p ++ p ++ ")I", &.{ iload_0, static("toUnsignedInt", "(" ++ p ++ ")I"), iload_1, static("toUnsignedInt", "(" ++ p ++ ")I"), isub, ireturn }),
        computed("toUnsignedLong", "(" ++ p ++ ")J", &.{ iload_0, static("toUnsignedInt", "(" ++ p ++ ")I"), i2l, .{ .byte = 0xad } }),
    });
}
const parse_int = staticOf(integer, "parseInt", "(Ljava/lang/String;I)I");

/// Written in Java, in library/java/lang/TextNumbers.java.
fn ofParts(comptime name: []const u8, comptime descriptor: []const u8, comptime arguments: []const Op, comptime return_it: Op) Method {
    const takes = if (std.mem.eql(u8, descriptor[0 .. descriptor.len - 1], "(Ljava/lang/String;)")) "(Ljava/lang/String;I)" ++ descriptor[descriptor.len - 1 ..] else descriptor;
    return computed(name, descriptor, arguments ++ [_]Op{ staticOf("java/lang/TextNumbers", name, takes), return_it });
}

const integer_methods = parses('I', integer, "parseInt") ++ bits('I') ++ [_]Method{
    ofParts("parseInt", "(Ljava/lang/CharSequence;III)I", &.{ aload_0, iload_1, iload_2, iload_3 }, ireturn),
    ofParts("parseUnsignedInt", "(Ljava/lang/CharSequence;III)I", &.{ aload_0, iload_1, iload_2, iload_3 }, ireturn),
    ofParts("parseUnsignedInt", "(Ljava/lang/String;I)I", &.{ aload_0, iload_1 }, ireturn),
    ofParts("parseUnsignedInt", "(Ljava/lang/String;)I", &([_]Op{aload_0} ++ ten), ireturn),
    decodes("Integer"),
    valued("getInteger", "(Ljava/lang/String;Ljava/lang/Integer;)Ljava/lang/Integer;", &.{ aload_0, aload_1 }, areturn),
    computed("getInteger", "(Ljava/lang/String;)Ljava/lang/Integer;", &.{ aload_0, aconst_null, static("getInteger", "(Ljava/lang/String;Ljava/lang/Integer;)Ljava/lang/Integer;"), areturn }),
    computed("getInteger", "(Ljava/lang/String;I)Ljava/lang/Integer;", &.{ aload_0, iload_1, static("valueOf", "(I)Ljava/lang/Integer;"), static("getInteger", "(Ljava/lang/String;Ljava/lang/Integer;)Ljava/lang/Integer;"), areturn }),
    computed("sum", "(II)I", &.{ iload_0, iload_1, iadd, ireturn }),
    computed("max", "(II)I", &.{ iload_0, iload_1, branch(if_icmplt, 0), iload_0, ireturn, target(0), iload_1, ireturn }),
    computed("min", "(II)I", &.{ iload_0, iload_1, branch(if_icmpgt, 0), iload_0, ireturn, target(0), iload_1, ireturn }),
    computed("signum", "(I)I", &.{ iload_0, iconst_0, static("compare", "(II)I"), ireturn }),
    computed("toUnsignedLong", "(I)J", &.{ iload_0, i2l, iconst_m1, i2l, bipush, .{ .byte = 32 }, lushr, land, lreturn }),
    computed("compareUnsigned", "(II)I", &.{ iload_0, unsigned, iload_1, unsigned, lcmp, ireturn }),
    computed("divideUnsigned", "(II)I", &.{ iload_0, unsigned, iload_1, unsigned, ldiv, l2i, ireturn }),
    computed("remainderUnsigned", "(II)I", &.{ iload_0, unsigned, iload_1, unsigned, .{ .byte = 0x71 }, l2i, ireturn }),
    computed("toString", "(II)Ljava/lang/String;", &.{ iload_0, i2l, iload_1, staticOf(long, "toString", "(JI)Ljava/lang/String;"), areturn }),
    computed("toUnsignedString", "(II)Ljava/lang/String;", &.{ iload_0, unsigned, iload_1, unsigned_text, areturn }),
    computed("toUnsignedString", "(I)Ljava/lang/String;", &([_]Op{ iload_0, unsigned } ++ ten ++ [_]Op{ unsigned_text, areturn })),
    computed("toHexString", "(I)Ljava/lang/String;", &.{ iload_0, unsigned, bipush, sixteen, unsigned_text, areturn }),
    computed("toOctalString", "(I)Ljava/lang/String;", &.{ iload_0, unsigned, bipush, .{ .byte = 8 }, unsigned_text, areturn }),
    computed("toBinaryString", "(I)Ljava/lang/String;", &.{ iload_0, unsigned, iconst_2, unsigned_text, areturn }),
};
const unsigned = static("toUnsignedLong", "(I)J");
const unsigned_text = staticOf(long, "toUnsignedString", "(JI)Ljava/lang/String;");

const long_methods = parses('J', long, "parseLong") ++ bits('J') ++ [_]Method{
    ofParts("parseLong", "(Ljava/lang/CharSequence;III)J", &.{ aload_0, iload_1, iload_2, iload_3 }, lreturn),
    ofParts("parseUnsignedLong", "(Ljava/lang/CharSequence;III)J", &.{ aload_0, iload_1, iload_2, iload_3 }, lreturn),
    ofParts("parseUnsignedLong", "(Ljava/lang/String;I)J", &.{ aload_0, iload_1 }, lreturn),
    ofParts("parseUnsignedLong", "(Ljava/lang/String;)J", &([_]Op{aload_0} ++ ten), lreturn),
    decodes("Long"),
    valued("getLong", "(Ljava/lang/String;Ljava/lang/Long;)Ljava/lang/Long;", &.{ aload_0, aload_1 }, areturn),
    computed("getLong", "(Ljava/lang/String;)Ljava/lang/Long;", &.{ aload_0, aconst_null, static("getLong", "(Ljava/lang/String;Ljava/lang/Long;)Ljava/lang/Long;"), areturn }),
    computed("getLong", "(Ljava/lang/String;J)Ljava/lang/Long;", &.{ aload_0, lload_1, static("valueOf", "(J)Ljava/lang/Long;"), static("getLong", "(Ljava/lang/String;Ljava/lang/Long;)Ljava/lang/Long;"), areturn }),
    computed("sum", "(JJ)J", &.{ lload_0, lload_2, .{ .byte = 0x61 }, lreturn }),
    computed("max", "(JJ)J", &.{ lload_0, lload_2, lcmp, branch(iflt, 0), lload_0, lreturn, target(0), lload_2, lreturn }),
    computed("min", "(JJ)J", &.{ lload_0, lload_2, lcmp, branch(ifgt, 0), lload_0, lreturn, target(0), lload_2, lreturn }),
    computed("signum", "(J)I", &.{ lload_0, iconst_0, i2l, lcmp, ireturn }),
    function("compareUnsigned", "(JJ)I", "zjar_compare_unsigned"),
    // The first division throws if the divisor is 0.
    computed("divideUnsigned", "(JJ)J", &.{ lload_0, lload_2, ldiv, pop2, lload_0, lload_2, static("-divide", "(JJ)J"), lreturn }),
    computed("remainderUnsigned", "(JJ)J", &.{ lload_0, lload_2, ldiv, pop2, lload_0, lload_2, static("-remainder", "(JJ)J"), lreturn }),
    helper("-divide", "(JJ)J", .{ .symbol = "zjar_divide_unsigned" }),
    helper("-remainder", "(JJ)J", .{ .symbol = "zjar_remainder_unsigned" }),
    function("toString", "(JI)Ljava/lang/String;", "zjar_in_radix"),
    function("toUnsignedString", "(JI)Ljava/lang/String;", "zjar_unsigned_in_radix"),
    computed("toUnsignedString", "(J)Ljava/lang/String;", &([_]Op{lload_0} ++ ten ++ [_]Op{ unsigned_text, areturn })),
    computed("toHexString", "(J)Ljava/lang/String;", &.{ lload_0, bipush, sixteen, unsigned_text, areturn }),
    computed("toOctalString", "(J)Ljava/lang/String;", &.{ lload_0, bipush, .{ .byte = 8 }, unsigned_text, areturn }),
    computed("toBinaryString", "(J)Ljava/lang/String;", &.{ lload_0, iconst_2, unsigned_text, areturn }),
};

fn bits(comptime of: u8) [9]Method {
    const p: []const u8 = &.{of};
    const end = if (of == 'I') "_int" else "_long";
    return .{
        function("bitCount", "(" ++ p ++ ")I", "zjar_bit_count" ++ end),
        function("numberOfLeadingZeros", "(" ++ p ++ ")I", "zjar_leading_zeros" ++ end),
        function("numberOfTrailingZeros", "(" ++ p ++ ")I", "zjar_trailing_zeros" ++ end),
        function("highestOneBit", "(" ++ p ++ ")" ++ p, "zjar_highest_bit" ++ end),
        function("lowestOneBit", "(" ++ p ++ ")" ++ p, "zjar_lowest_bit" ++ end),
        function("reverse", "(" ++ p ++ ")" ++ p, "zjar_reverse" ++ end),
        function("reverseBytes", "(" ++ p ++ ")" ++ p, "zjar_reverse_bytes" ++ end),
        function("rotateLeft", "(" ++ p ++ "I)" ++ p, "zjar_rotate_left" ++ end),
        function("rotateRight", "(" ++ p ++ "I)" ++ p, "zjar_rotate_right" ++ end),
    };
}

/// What `Double` and `Float` have besides.
fn floating(comptime of: u8, comptime name: []const u8, comptime primitive: []const u8, comptime raw: []const Method) []const Method {
    const p: []const u8 = &.{of};
    const load: Op = .{ .byte = if (of == 'F') 0x22 else 0x26 };
    const load_next: Op = .{ .byte = if (of == 'F') 0x23 else 0x28 };
    const return_it: Op = .{ .byte = if (of == 'F') 0xae else 0xaf };
    const parse = "parse" ++ .{std.ascii.toUpper(primitive[0])} ++ primitive[1..];
    const from_text = "(Ljava/lang/String;)" ++ p;
    const test_it = "(" ++ p ++ ")Z";
    const value = field(0xb4, hidden("value", p));
    return raw ++ [_]Method{
        computed(parse, from_text, need(aload_0, "Cannot invoke \"String.trim()\" because \"in\"") ++ [_]Op{ static("-is", "(Ljava/lang/String;)Z"), branch(ifne, 0) } ++
            new(no_number, "(Ljava/lang/String;)V", &.{ aload_0, static("-unparsed", "(Ljava/lang/String;)Ljava/lang/String;") }) ++
            [_]Op{ athrow, target(0), aload_0, static("-parsed", from_text), return_it }),
        helper("-is", "(Ljava/lang/String;)Z", .{ .symbol = "zjar_is_decimal" }),
        helper("-parsed", from_text, .{ .symbol = "zjar_parse_" ++ primitive }),
        helper("-unparsed", "(Ljava/lang/String;)Ljava/lang/String;", .{ .symbol = "zjar_no_decimal" }),
        computed("valueOf", "(Ljava/lang/String;)L" ++ name ++ ";", &.{ aload_0, static(parse, from_text), static("valueOf", "(" ++ p ++ ")L" ++ name ++ ";"), areturn }),
        // Only NaN is not equal to itself.
        computed("isNaN", test_it, &.{ load, load, .{ .byte = if (of == 'F') 0x95 else 0x97 }, branch(ifne, 0), iconst_0, ireturn, target(0), iconst_1, ireturn }),
        function("isInfinite", test_it, "zjar_is_infinite_" ++ primitive),
        function("isFinite", test_it, "zjar_is_finite_" ++ primitive),
        .{ .name = "isNaN", .descriptor = "()Z", .body = .{ .code = &.{ aload_0, value, static("isNaN", test_it), ireturn } } },
        .{ .name = "isInfinite", .descriptor = "()Z", .body = .{ .code = &.{ aload_0, value, static("isInfinite", test_it), ireturn } } },
        computed("sum", "(" ++ p ++ p ++ ")" ++ p, &.{ load, load_next, .{ .byte = if (of == 'F') 0x62 else 0x63 }, return_it }),
        computed("toHexString", "(" ++ p ++ ")Ljava/lang/String;", &.{ load, staticOf("java/lang/HexNumbers", "toHexString", "(" ++ p ++ ")Ljava/lang/String;"), areturn }),
        function("max", "(" ++ p ++ p ++ ")" ++ p, "zjar_max_" ++ primitive),
        function("min", "(" ++ p ++ p ++ ")" ++ p, "zjar_min_" ++ primitive),
    };
}

const double_methods = floating('D', "java/lang/Double", "double", &.{
    function("doubleToLongBits", "(D)J", "zjar_double_bits"),
    function("doubleToRawLongBits", "(D)J", "zjar_raw_double_bits"),
    function("longBitsToDouble", "(J)D", "zjar_double_of_bits"),
});
const float_methods = floating('F', "java/lang/Float", "float", &.{
    function("floatToIntBits", "(F)I", "zjar_float_bits"),
    function("floatToRawIntBits", "(F)I", "zjar_raw_float_bits"),
    function("intBitsToFloat", "(I)F", "zjar_float_of_bits"),
});

const boolean_methods = [_]Method{
    valued("getBoolean", "(Ljava/lang/String;)Z", &.{aload_0}, ireturn),
    function("parseBoolean", "(Ljava/lang/String;)Z", "zjar_parse_boolean"),
    computed("valueOf", "(Ljava/lang/String;)Ljava/lang/Boolean;", &.{ aload_0, static("parseBoolean", "(Ljava/lang/String;)Z"), static("valueOf", "(Z)Ljava/lang/Boolean;"), areturn }),
    computed("logicalAnd", "(ZZ)Z", &.{ iload_0, iload_1, iand, ireturn }),
    computed("logicalOr", "(ZZ)Z", &.{ iload_0, iload_1, ior, ireturn }),
    computed("logicalXor", "(ZZ)Z", &.{ iload_0, iload_1, ixor, ireturn }),
};

const no_place = new("java/lang/IndexOutOfBoundsException", "()V", &.{}) ++ [_]Op{athrow};
// From here to there, of this length.
const within: Op = staticOf(character, "-within", "(III)V");
// Of units, from here, up to there.
const character_from: Op = static("-from", "([CII)I");
const character_until: Op = static("-until", "([CII)I");
const char_at: Op = .{ .interface = .{ .class = sequence, .name = "charAt", .descriptor = "(I)C" } };
const read_sequence: Op = staticOf(builder, "-read", "(Ljava/lang/CharSequence;II)[C");

/// The methods of `String` and `StringBuilder` for characters that can be a
/// pair of units.
fn pairs(comptime load_units: []const Op, comptime load_length: []const Op) [4]Method {
    const in_string = "(Ljava/lang/String;II)I";
    return .{
        .{ .name = "codePointAt", .descriptor = "(I)I", .body = .{ .code = [_]Op{iload_1} ++ load_length ++ [_]Op{staticOf(character, "-index", "(II)V")} ++
            load_units ++ [_]Op{iload_1} ++ load_length ++ [_]Op{ staticOf(character, "-from", in_string), ireturn } } },
        .{ .name = "codePointBefore", .descriptor = "(I)I", .body = .{ .code = [_]Op{ iload_1, iconst_1, isub } ++ load_length ++ [_]Op{ staticOf(character, "-has-no", "(II)Z"), branch(ifeq, 0) } ++
            new("java/lang/StringIndexOutOfBoundsException", "(I)V", &.{iload_1}) ++ [_]Op{ athrow, target(0) } ++ load_units ++ [_]Op{ iload_1, iconst_0, staticOf(character, "-until", in_string), ireturn } } },
        .{ .name = "codePointCount", .descriptor = "(II)I", .body = .{ .code = [_]Op{ iload_1, iload_2 } ++ load_length ++ [_]Op{within} ++
            load_units ++ [_]Op{ iload_1, iload_2, staticOf(character, "-count", in_string), ireturn } } },
        .{ .name = "offsetByCodePoints", .descriptor = "(II)I", .body = .{ .code = [_]Op{ iload_1, iload_1 } ++ load_length ++ [_]Op{within} ++
            load_units ++ [_]Op{iconst_0} ++ load_length ++ [_]Op{ iload_1, iload_2, staticOf(character, "-move", "(Ljava/lang/String;IIII)I"), staticOf(character, "-found", "(I)I"), ireturn } } },
    };
}

const pair_methods = [_]Method{
    function("isValidCodePoint", "(I)Z", "zjar_is_character"),
    function("isBmpCodePoint", "(I)Z", "zjar_is_one_unit"),
    function("isSupplementaryCodePoint", "(I)Z", "zjar_is_two_units"),
    function("isHighSurrogate", "(C)Z", "zjar_is_high"),
    function("isLowSurrogate", "(C)Z", "zjar_is_low"),
    function("isSurrogate", "(C)Z", "zjar_is_half"),
    function("isSurrogatePair", "(CC)Z", "zjar_is_pair"),
    function("charCount", "(I)I", "zjar_size_of"),
    function("toCodePoint", "(CC)I", "zjar_both_of"),
    function("highSurrogate", "(I)C", "zjar_high_of"),
    function("lowSurrogate", "(I)C", "zjar_low_of"),

    helper("-from", "([CII)I", .{ .symbol = "zjar_character_from" }),
    forPackage(helper("-from", "(Ljava/lang/String;II)I", .{ .symbol = "zjar_character_from" })),
    helper("-until", "([CII)I", .{ .symbol = "zjar_character_until" }),
    forPackage(helper("-until", "(Ljava/lang/String;II)I", .{ .symbol = "zjar_character_until" })),
    helper("-count", "([CII)I", .{ .symbol = "zjar_count_characters" }),
    forPackage(helper("-count", "(Ljava/lang/String;II)I", .{ .symbol = "zjar_count_characters" })),
    helper("-move", "([CIIII)I", .{ .symbol = "zjar_move_characters" }),
    forPackage(helper("-move", "(Ljava/lang/String;IIII)I", .{ .symbol = "zjar_move_characters" })),
    forPackage(helper("-has-no", "(II)Z", .{ .symbol = "zjar_has_no_index" })),
    forPackage(helper("-index", "(II)V", .{ .fails = .{ .check = "zjar_is_no_index", .throw = "at" } })),
    forPackage(hiddenMethod("-within", "(III)V", [_]Op{ iload_0, iload_1, iload_2, staticOf(builder, "-is-range", "(III)Z"), branch(ifne, 0) } ++ no_place ++ [_]Op{ target(0), @"return" })),
    forPackage(hiddenMethod("-found", "(I)I", [_]Op{ iload_0, branch(ifge, 0) } ++ no_place ++ [_]Op{ target(0), iload_0, ireturn })),

    computed("codePointAt", "([CI)I", &(need(aload_0, "Cannot read the array length because \"a\"") ++ [_]Op{ pop, aload_0, iload_1, caload, pop, aload_0, iload_1, aload_0, arraylength, character_from, ireturn })),
    computed("codePointAt", "([CII)I", [_]Op{ iload_1, iload_2, branch(if_icmpge, 0), iload_2, branch(iflt, 0), iload_2 } ++ need(aload_0, "Cannot read the array length because \"a\"") ++
        [_]Op{ arraylength, branch(if_icmpgt, 0), aload_0, iload_1, caload, pop, aload_0, iload_1, iload_2, character_from, ireturn, target(0) } ++ no_place),
    computed("codePointBefore", "([CI)I", &(need(aload_0, "Cannot load from char array because \"a\"") ++ [_]Op{ iload_1, iconst_1, isub, caload, pop, aload_0, iload_1, iconst_0, character_until, ireturn })),
    computed("codePointBefore", "([CII)I", [_]Op{ iload_1, iload_2, branch(if_icmple, 0), iload_2, branch(iflt, 0), iload_2 } ++ need(aload_0, "Cannot read the array length because \"a\"") ++
        [_]Op{ arraylength, branch(if_icmpge, 0), aload_0, iload_1, iconst_1, isub, caload, pop, aload_0, iload_1, iload_2, character_until, ireturn, target(0) } ++ no_place),
    computed("codePointCount", "([CII)I", &([_]Op{ iload_1, iload_1, iload_2, iadd } ++ need(aload_0, "Cannot read the array length because \"a\"") ++
        [_]Op{ arraylength, within, aload_0, iload_1, iload_1, iload_2, iadd, static("-count", "([CII)I"), ireturn })),
    computed("offsetByCodePoints", "([CIIII)I", &([_]Op{ iload_1, iload_1, iload_2, iadd } ++ need(aload_0, "Cannot read the array length because \"a\"") ++
        [_]Op{ arraylength, within, iload_1, iload_3, iload_1, iload_2, iadd, within, aload_0, iload_1, iload_1, iload_2, iadd, iload_3 } ++ iload_4 ++
        [_]Op{ static("-move", "([CIIII)I"), static("-found", "(I)I"), ireturn })),

    computed("codePointAt", "(Ljava/lang/CharSequence;I)I", &([_]Op{ aload_0, iload_1 } ++ need(aload_0, "Cannot invoke \"java.lang.CharSequence.charAt(int)\" because \"seq\"") ++
        [_]Op{ iload_1, char_at, static("-from", "(Ljava/lang/CharSequence;IC)I"), ireturn })),
    hiddenMethod("-from", "(Ljava/lang/CharSequence;IC)I", &.{
        iload_2, static("isHighSurrogate", "(C)Z"), branch(ifeq, 0), iinc,    slot_1,  by_1,                        iload_1, aload_0,   sequence_length, branch(if_icmpge, 0),
        iload_2, aload_0,                           iload_1,         char_at, iload_2, static("-joined", "(CCC)I"), ireturn, target(0), iload_2,         ireturn,
    }),
    computed("codePointBefore", "(Ljava/lang/CharSequence;I)I", &([_]Op{ aload_0, iload_1 } ++ need(aload_0, "Cannot invoke \"java.lang.CharSequence.charAt(int)\" because \"seq\"") ++
        [_]Op{ iload_1, iconst_1, isub, char_at, static("-until", "(Ljava/lang/CharSequence;IC)I"), ireturn })),
    hiddenMethod("-until", "(Ljava/lang/CharSequence;IC)I", &.{
        iload_2, static("isLowSurrogate", "(C)Z"), branch(ifeq, 0), iload_1,   iconst_2, branch(if_icmplt, 0),
        aload_0, iload_1,                          iconst_2,        isub,      char_at,  iload_2,
        iload_2, static("-joined", "(CCC)I"),      ireturn,         target(0), iload_2,  ireturn,
    }),
    // Both if they are a pair, or else the third.
    hiddenMethod("-joined", "(CCC)I", &.{ iload_0, iload_1, static("isSurrogatePair", "(CC)Z"), branch(ifeq, 0), iload_0, iload_1, static("toCodePoint", "(CC)I"), ireturn, target(0), iload_2, ireturn }),
    // The next two read a sequence once, so that it cannot change on the way.
    computed("codePointCount", "(Ljava/lang/CharSequence;II)I", &([_]Op{ iload_1, iload_2 } ++ need(aload_0, "Cannot invoke \"java.lang.CharSequence.length()\" because \"seq\"") ++
        [_]Op{ sequence_length, within, aload_0, iload_1, iload_2, read_sequence, iconst_0, iload_2, iload_1, isub, static("-count", "([CII)I"), ireturn })),
    computed("offsetByCodePoints", "(Ljava/lang/CharSequence;II)I", &([_]Op{ aload_0, iconst_0 } ++ need(aload_0, "Cannot invoke \"java.lang.CharSequence.length()\" because \"seq\"") ++
        [_]Op{ sequence_length, read_sequence, iload_1, iload_2, static("-move", "([CII)I"), ireturn })),
    hiddenMethod("-move", "([CII)I", &.{ iload_1, iload_1, aload_0, arraylength, within, aload_0, iconst_0, aload_0, arraylength, iload_1, iload_2, static("-move", "([CIIII)I"), static("-found", "(I)I"), ireturn }),

    hiddenMethod("-valid", "(I)V", [_]Op{ iload_0, static("isValidCodePoint", "(I)Z"), branch(ifne, 0) } ++
        new("java/lang/IllegalArgumentException", "(Ljava/lang/String;)V", &.{ iload_0, staticOf(builder, "-no-character", "(I)Ljava/lang/String;") }) ++ [_]Op{ athrow, target(0), @"return" }),
    computed("toString", "(I)Ljava/lang/String;", &.{ iload_0, static("toChars", "(I)[C"), staticOf(string, "valueOf", "([C)Ljava/lang/String;"), areturn }),
    computed("toChars", "(I)[C", &.{ iload_0, static("-valid", "(I)V"), iload_0, static("charCount", "(I)I"), newarray, char, iload_0, static("-chars", "([CI)[C"), areturn }),
    hiddenMethod("-chars", "([CI)[C", &.{ iload_1, aload_0, iconst_0, static("toChars", "(I[CI)I"), pop, aload_0, areturn }),
    computed("toChars", "(I[CI)I", &([_]Op{ iload_0, static("-valid", "(I)V"), iload_0, static("charCount", "(I)I"), iconst_2, branch(if_icmpeq, 0) } ++ to_store ++
        [_]Op{ iload_2, iload_0, i2c, castore, iconst_1, ireturn, target(0) } ++ to_store ++
        [_]Op{ iload_2, iconst_1, iadd, iload_0, static("lowSurrogate", "(I)C"), castore, aload_1, iload_2, iload_0, static("highSurrogate", "(I)C"), castore, iconst_2, ireturn })),
};
/// Other classes of its package can call it.
fn forPackage(comptime method: Method) Method {
    var open_method = method;
    open_method.flags &= ~acc.private;
    return open_method;
}

const to_store = need(aload_1, "Cannot store to char array because \"dst\"");

fn hiddenMethod(comptime name: []const u8, comptime descriptor: []const u8, comptime ops: []const Op) Method {
    return .{ .flags = acc.private | acc.static, .name = name, .descriptor = descriptor, .body = .{ .code = ops } };
}

const character = "java/lang/Character";
const character_names = "sun/text/CharacterNames";

/// What looks for a character by its name in a program that has no pattern with one.
pub fn withoutNames(class_name: []const u8, name: []const u8) ?Native {
    if (!std.mem.eql(u8, class_name, "java/util/regex/Compiler") or !std.mem.eql(u8, name, "named")) return null;
    return .{ .symbol = "zjar_no_names" };
}

const character_methods = pair_methods ++ [_]Method{
    function("digit", "(CI)I", "zjar_digit"),
    function("digit", "(II)I", "zjar_digit"),
    function("isDigit", "(C)Z", "zjar_is_digit"),
    function("isDigit", "(I)Z", "zjar_is_digit"),
    function("isWhitespace", "(C)Z", "zjar_is_space"),
    function("isWhitespace", "(I)Z", "zjar_is_space"),
    function("forDigit", "(II)C", "zjar_for_digit"),
    function("isAlphabetic", "(I)Z", "zjar_character_is_alphabetic"),
    function("isIdeographic", "(I)Z", "zjar_character_is_ideographic"),
    computed("getName", "(I)Ljava/lang/String;", &.{ iload_0, staticOf(character_names, "name", "(I)Ljava/lang/String;"), areturn }),
    computed("codePointOf", "(Ljava/lang/String;)I", &.{ aload_0, staticOf(character_names, "codePointOf", "(Ljava/lang/String;)I"), ireturn }),
    function("isJavaLetter", "(C)Z", "zjar_character_starts_java"),
    function("isJavaLetterOrDigit", "(C)Z", "zjar_character_continues_java"),
} ++ ofCharacter("isLetter", "Z", "is_letter") ++ ofCharacter("isLetterOrDigit", "Z", "is_letter_or_digit") ++
    ofCharacter("isDefined", "Z", "is_defined") ++ ofCharacter("isUpperCase", "Z", "is_upper") ++
    ofCharacter("isLowerCase", "Z", "is_lower") ++ ofCharacter("isTitleCase", "Z", "is_title") ++
    ofCharacter("isSpaceChar", "Z", "is_space") ++ ofCharacter("isISOControl", "Z", "is_control") ++
    ofCharacter("isMirrored", "Z", "is_mirrored") ++ ofCharacter("isIdentifierIgnorable", "Z", "is_ignorable") ++
    ofCharacter("isJavaIdentifierStart", "Z", "starts_java") ++ ofCharacter("isJavaIdentifierPart", "Z", "continues_java") ++
    ofCharacter("isUnicodeIdentifierStart", "Z", "starts_identifier") ++ ofCharacter("isUnicodeIdentifierPart", "Z", "continues_identifier") ++
    ofCharacter("getType", "I", "type") ++ ofCharacter("getDirectionality", "B", "direction") ++ ofCharacter("getNumericValue", "I", "value") ++
    ofCharacter("toUpperCase", "", "upper") ++ ofCharacter("toLowerCase", "", "lower") ++ ofCharacter("toTitleCase", "", "title");

/// The two forms of a method of `Character`, for a `char` and for an `int`,
/// which `src/characters.c` has as one. The result is of the same type if none
/// is given.
fn ofCharacter(comptime name: []const u8, comptime result: []const u8, comptime symbol: []const u8) [2]Method {
    return .{
        function(name, "(C)" ++ (if (result.len == 0) "C" else result), "zjar_character_" ++ symbol),
        function(name, "(I)" ++ (if (result.len == 0) "I" else result), "zjar_character_" ++ symbol),
    };
}

fn ofString(name: []const u8, descriptor: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb6, .class = string, .name = name, .descriptor = descriptor } };
}

const charset = "java/nio/charset/Charset";
const charset_name = hidden("-name", "Ljava/lang/String;");
const charset_kind = hidden("-kind", "I");
const charset_coding = hidden("-coding", "Ljava/nio/charset/Coding;");
const charset_aliases = hidden("-aliases", "Ljava/util/Set;");
/// The class in `sun/nio/cs` and the constant in `StandardCharsets` have the
/// same name. The place here is the number that runtime.c knows.
const charsets = [_]struct { class: []const u8, name: []const u8, super: []const u8 = "sun/nio/cs/Unicode" }{
    .{ .class = "US_ASCII", .name = "US-ASCII", .super = charset },
    .{ .class = "ISO_8859_1", .name = "ISO-8859-1", .super = charset },
    .{ .class = "UTF_8", .name = "UTF-8" },
    .{ .class = "UTF_16BE", .name = "UTF-16BE" },
    .{ .class = "UTF_16LE", .name = "UTF-16LE" },
    .{ .class = "UTF_16", .name = "UTF-16" },
};
const utf_8: Op = .{ .byte = 2 };
const charset_constructor = "(Ljava/lang/String;I)V";

fn charsetNamed(name: []const u8) classfile.Field {
    return .{ .access_flags = acc.public | acc.static | acc.final, .name = name, .descriptor = "Ljava/nio/charset/Charset;", .attributes = &.{} };
}

/// Finds a charset by its name, or fails.
pub fn charsetOf(comptime method: []const u8) Op {
    return staticOf(charset_names, method, "(Ljava/lang/String;)Ljava/nio/charset/Charset;");
}
/// The old name of a charset, which `getEncoding` gives.
pub const old_name: Op = staticOf(charset_names, "oldName", "(I)Ljava/lang/String;");
const charset_names = "java/nio/charset/CharsetNames";

const charset_methods = [_]Method{
    .{ .flags = 0, .name = "<init>", .descriptor = charset_constructor, .body = .{ .code = &.{ aload_0, make_object, aload_0, aload_1, field(0xb5, charset_name), aload_0, iload_2, field(0xb5, charset_kind), @"return" } } },
    // Of the charsets that have a decoder and an encoder of their own.
    .{ .flags = acc.protected, .name = "<init>", .descriptor = "(Ljava/lang/String;[Ljava/lang/String;)V", .body = .{ .code = [_]Op{
        aload_0, make_object, aload_0,                   aload_1, aload_2, staticOf("java/nio/charset/OtherCharsets", "named", "(Ljava/lang/String;[Ljava/lang/String;)Ljava/util/Set;"), field(0xb5, charset_aliases),
        aload_0, aload_1,     field(0xb5, charset_name), aload_0, bipush,  .{ .byte = charsets.len },                                                                                     field(0xb5, charset_kind),
        aload_0,
    } ++ new("java/nio/charset/CharsetCoding", "()V", &.{}) ++ [_]Op{ field(0xb5, charset_coding), @"return" } } },
    .{ .name = "-kind", .descriptor = "()I", .body = .{ .code = &.{ aload_0, field(0xb4, charset_kind), ireturn } } },
    .{ .name = "-coding", .descriptor = "()Ljava/nio/charset/Coding;", .body = .{ .code = &.{ aload_0, field(0xb4, charset_coding), areturn } } },
    .{ .flags = acc.public | acc.static, .name = "availableCharsets", .descriptor = "()Ljava/util/SortedMap;", .body = .{ .code = &.{ staticOf("java/nio/charset/OtherCharsets", "all", "()Ljava/util/SortedMap;"), areturn } } },
    // The strings of zjar programs are UTF-8 everywhere.
    .{ .flags = acc.public | acc.static, .name = "defaultCharset", .descriptor = "()Ljava/nio/charset/Charset;", .body = .{ .code = &.{ .{ .field = .{ .opcode = 0xb2, .class = "java/nio/charset/StandardCharsets", .name = "UTF_8", .descriptor = "Ljava/nio/charset/Charset;" } }, areturn } } },
    .{ .flags = acc.public | acc.static, .name = "forName", .descriptor = "(Ljava/lang/String;)Ljava/nio/charset/Charset;", .body = .{ .code = &.{ aload_0, charsetOf("forName"), areturn } } },
    .{ .flags = acc.public | acc.static, .name = "isSupported", .descriptor = "(Ljava/lang/String;)Z", .body = .{ .code = &.{ aload_0, staticOf(charset_names, "isSupported", "(Ljava/lang/String;)Z"), ireturn } } },
    .{ .name = "contains", .descriptor = "(Ljava/nio/charset/Charset;)Z", .body = .{ .code = &.{ aload_0, field(0xb4, charset_kind), aload_1, staticOf(charset_names, "contains", "(ILjava/nio/charset/Charset;)Z"), ireturn } } },
    .{ .flags = acc.public | acc.final, .name = "aliases", .descriptor = "()Ljava/util/Set;", .body = .{ .code = &.{ aload_0, field(0xb4, charset_aliases), branch(ifnull, 0), aload_0, field(0xb4, charset_aliases), areturn, target(0), aload_0, field(0xb4, charset_kind), staticOf(charset_names, "aliases", "(I)Ljava/util/Set;"), areturn } } },
    .{ .name = "name", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, field(0xb4, charset_name), areturn } } },
    .{ .name = "displayName", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, field(0xb4, charset_name), areturn } } },
    .{ .name = "toString", .descriptor = "()Ljava/lang/String;", .body = .{ .code = &.{ aload_0, field(0xb4, charset_name), areturn } } },
    .{ .name = "hashCode", .descriptor = "()I", .body = .{ .code = &.{ aload_0, field(0xb4, charset_name), ofString("hashCode", "()I"), ireturn } } },
    .{ .flags = acc.public | acc.final, .name = "equals", .descriptor = "(Ljava/lang/Object;)Z", .body = .{ .code = &.{
        aload_1,  .{ .class = .{ .opcode = 0xc1, .name = charset } }, branch(ifeq, 0), aload_0, field(0xb4, charset_name), aload_1, .{ .class = .{ .opcode = 0xc0, .name = charset } }, field(0xb4, charset_name), ofString("equals", "(Ljava/lang/Object;)Z"), ireturn, target(0),
        iconst_0, ireturn,
    } } },
    .{ .name = "newDecoder", .descriptor = "()Ljava/nio/charset/CharsetDecoder;", .body = .{ .code = &.{ aload_0, staticOf("java/nio/charset/StandardDecoder", "of", "(Ljava/nio/charset/Charset;)Ljava/nio/charset/CharsetDecoder;"), areturn } } },
    .{ .name = "newEncoder", .descriptor = "()Ljava/nio/charset/CharsetEncoder;", .body = .{ .code = &.{ aload_0, staticOf("java/nio/charset/StandardEncoder", "of", "(Ljava/nio/charset/Charset;)Ljava/nio/charset/CharsetEncoder;"), areturn } } },
    .{ .flags = acc.public | acc.final, .name = "decode", .descriptor = "(Ljava/nio/ByteBuffer;)Ljava/nio/CharBuffer;", .body = .{ .code = &.{ aload_0, aload_1, staticOf("java/nio/charset/StandardDecoder", "decode", "(Ljava/nio/charset/Charset;Ljava/nio/ByteBuffer;)Ljava/nio/CharBuffer;"), areturn } } },
    .{ .flags = acc.public | acc.final, .name = "encode", .descriptor = "(Ljava/nio/CharBuffer;)Ljava/nio/ByteBuffer;", .body = .{ .code = &.{ aload_0, aload_1, staticOf("java/nio/charset/StandardEncoder", "encode", "(Ljava/nio/charset/Charset;Ljava/nio/CharBuffer;)Ljava/nio/ByteBuffer;"), areturn } } },
    .{ .flags = acc.public | acc.final, .name = "encode", .descriptor = "(Ljava/lang/String;)Ljava/nio/ByteBuffer;", .body = .{ .code = &.{ aload_0, aload_1, staticOf("java/nio/charset/StandardEncoder", "encode", "(Ljava/nio/charset/Charset;Ljava/lang/String;)Ljava/nio/ByteBuffer;"), areturn } } },
    .{ .name = "displayName", .descriptor = "(Ljava/util/Locale;)Ljava/lang/String;", .body = .{ .code = &.{ aload_0, field(0xb4, charset_name), areturn } } },
    .{ .name = "canEncode", .descriptor = "()Z", .body = .{ .code = &.{ iconst_1, ireturn } } },
    .{ .name = "isRegistered", .descriptor = "()Z", .body = .{ .code = &.{ aload_0, field(0xb4, charset_name), staticOf(charset_names, "isRegistered", "(Ljava/lang/String;)Z"), ireturn } } },
    .{ .name = "compareTo", .descriptor = "(Ljava/nio/charset/Charset;)I", .body = .{ .code = &([_]Op{ aload_0, field(0xb4, charset_name) } ++
        need(aload_1, "Cannot invoke \"java.nio.charset.Charset.name()\" because \"that\"") ++ [_]Op{ field(0xb4, charset_name), ofString("compareToIgnoreCase", "(Ljava/lang/String;)I"), ireturn }) } },
    .{ .flags = acc.public | acc.bridge | acc.synthetic, .name = "compareTo", .descriptor = "(Ljava/lang/Object;)I", .body = .{ .code = &.{
        aload_0, aload_1, .{ .class = .{ .opcode = 0xc0, .name = charset } }, .{ .call = .{ .opcode = 0xb6, .name = "compareTo", .descriptor = "(Ljava/nio/charset/Charset;)I" } }, ireturn,
    } } },
    helper("-need", "(Ljava/lang/Object;Ljava/lang/String;)V", missing),
};

/// Java exports the package of these classes to no program, so they are not
/// public here.
const charset_entries = entries: {
    var all: [charsets.len + 3]Entry = undefined;
    var fields: [charsets.len]classfile.Field = undefined;
    var make: []const Op = &.{};
    for (charsets, 0..) |it, i| {
        const class_name = "sun/nio/cs/" ++ it.class;
        fields[i] = charsetNamed(it.class);
        make = make ++ new(class_name, "()V", &.{}) ++ [_]Op{field(0xb3, fields[i])};
        all[i + 2] = .{ .name = class_name, .super = it.super, .flags = acc.super | (if (i == 2) acc.final else 0), .methods = &.{
            .{ .flags = 0, .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{ aload_0, .{ .string = it.name }, bipush, .{ .byte = i }, charsetConstructor(it.super), @"return" } } },
        } };
    }
    all[0] = .{ .name = charset, .fields = &.{ charset_name, charset_kind, charset_coding, charset_aliases }, .methods = &charset_methods, .interfaces = &.{"java/lang/Comparable"}, .flags = acc.public | acc.super | acc.abstract };
    all[1] = .{ .name = "sun/nio/cs/Unicode", .super = charset, .flags = acc.super | acc.abstract, .methods = &.{
        .{ .flags = 0, .name = "<init>", .descriptor = charset_constructor, .body = .{ .code = &.{ aload_0, aload_1, iload_2, charsetConstructor(charset), @"return" } } },
    } };
    const standard_fields = fields;
    const code = make ++ [_]Op{@"return"};
    all[all.len - 1] = .{ .name = "java/nio/charset/StandardCharsets", .fields = &standard_fields, .flags = acc.public | acc.super | acc.final, .methods = &.{
        .{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = code } },
    } };
    break :entries all;
};

fn charsetConstructor(comptime of: []const u8) Op {
    return .{ .call = .{ .opcode = 0xb7, .class = of, .name = "<init>", .descriptor = charset_constructor } };
}

const arithmetic = "java/lang/ArithmeticException";
const math_class = "java/lang/Math";

/// `Math`, or `StrictMath` if `strict`. What Java leaves open to one unit in
/// the last place is not there: `sin`, `exp`, `pow` and so on.
fn mathMethods(comptime strict: bool) []const Method {
    @setEvalBranchQuota(20000);
    var methods: []const Method = &.{
        function("ceil", "(D)D", "llvm.ceil.f64"),
        function("floor", "(D)D", "llvm.floor.f64"),
        function("rint", "(D)D", "llvm.roundeven.f64"),
        function("sqrt", "(D)D", "llvm.sqrt.f64"),
        function("round", "(F)I", "zjar_round_float"),
        function("round", "(D)J", "zjar_round_double"),
        function("random", "()D", "zjar_random"),
        function("atan2", "(DD)D", "fdlibm_atan2"),
        function("hypot", "(DD)D", "fdlibm_hypot"),
        function("pow", "(DD)D", "fdlibm_pow"),
        function("toRadians", "(D)D", "zjar_to_radians"),
        function("toDegrees", "(D)D", "zjar_to_degrees"),
        function("IEEEremainder", "(DD)D", "remainder"),
        function("multiplyHigh", "(JJ)J", "zjar_multiply_high"),
        computed("multiplyFull", "(II)J", &.{ iload_0, i2l, iload_1, i2l, lmul, lreturn }),
        computed("toIntExact", "(J)I", ([_]Op{ lload_0, l2i, i2l, lload_0, lcmp, branch(ifne, 0), lload_0, l2i, ireturn, target(0) } ++ overflow("integer overflow"))),
        computed("multiplyExact", "(JI)J", &.{ lload_0, iload_2, i2l, static("multiplyExact", "(JJ)J"), lreturn }),
        computed("floorDiv", "(JI)J", &.{ lload_0, iload_2, i2l, static("floorDiv", "(JJ)J"), lreturn }),
        computed("floorMod", "(JI)I", &.{ lload_0, iload_2, i2l, static("floorMod", "(JJ)J"), l2i, ireturn }),
        computed("floorDiv", "(II)I", &.{ iload_0, i2l, iload_1, i2l, static("floorDiv", "(JJ)J"), l2i, ireturn }),
        computed("floorMod", "(II)I", &.{ iload_0, i2l, iload_1, i2l, static("floorMod", "(JJ)J"), l2i, ireturn }),
        // The first division throws if the divisor is 0.
        computed("floorDiv", "(JJ)J", &.{ lload_0, lload_2, ldiv, pop2, lload_0, lload_2, static("-floor-div", "(JJ)J"), lreturn }),
        computed("floorMod", "(JJ)J", &.{ lload_0, lload_2, ldiv, pop2, lload_0, lload_2, static("-floor-mod", "(JJ)J"), lreturn }),
        helper("-floor-div", "(JJ)J", .{ .symbol = "zjar_floor_div" }),
        helper("-floor-mod", "(JJ)J", .{ .symbol = "zjar_floor_mod" }),
    };
    // Java allows `Math` other results than `StrictMath` here. zjar has one.
    for ([_][]const u8{
        "sin",  "cos",  "tan",  "asin", "acos",  "atan",  "exp",  "expm1",
        "sinh", "cosh", "tanh", "log",  "log10", "log1p", "cbrt",
    }) |name| methods = methods ++ [_]Method{function(name, "(D)D", "fdlibm_" ++ name)};
    for ([_]u8{ 'I', 'J' }, [_][]const u8{ integer, long }, [_][]const u8{ "integer", "long" }, [_][]const u8{ "Integer", "Long" }, 0..) |of, box, kind, big, i| {
        const p: []const u8 = &.{of};
        const one = "(" ++ p ++ ")" ++ p;
        const both = "(" ++ p ++ p ++ ")" ++ p;
        const a: Op = .{ .byte = 0x1a + 4 * i };
        const b: Op = .{ .byte = 0x1b + 5 * i };
        const zero: Op = .{ .byte = 0x03 + 6 * i };
        const one_more: Op = .{ .byte = 0x04 + 6 * i };
        const give: Op = .{ .byte = 0xac + i };
        const negate: Op = .{ .byte = 0x74 + i };
        const negative: []const Op = if (of == 'I') &.{a} else &.{ a, zero, lcmp };
        for ([_][]const u8{ "add", "subtract", "multiply" }, [_][]const u8{ "add", "sub", "mul" }, 0..) |name, op, n| {
            methods = methods ++ [_]Method{
                computed(name ++ "Exact", both, ([_]Op{ a, b, static("-" ++ op ++ "-overflows", "(" ++ p ++ p ++ ")Z"), branch(ifne, 0), a, b, .{ .byte = 0x60 + 4 * n + i }, give, target(0) } ++ overflow(kind ++ " overflow"))),
                helper("-" ++ op ++ "-overflows", "(" ++ p ++ p ++ ")Z", .{ .symbol = "zjar_" ++ op ++ "_overflows_" ++ kind, .in_ir = true }),
            };
        }
        methods = methods ++ [_]Method{
            computed("incrementExact", one, &.{ a, one_more, static("addExact", both), give }),
            computed("decrementExact", one, &.{ a, one_more, static("subtractExact", both), give }),
            computed("negateExact", one, &.{ zero, a, static("subtractExact", both), give }),
            computed("abs", one, negative ++ [_]Op{ branch(ifge, 0), a, negate, give, target(0), a, give }),
            // Only the smallest value is negative here.
            computed("absExact", one, [_]Op{ a, static("abs", one) } ++ (if (of == 'J') [_]Op{ zero, lcmp } else [_]Op{}) ++ [_]Op{ branch(iflt, 0), a, static("abs", one), give, target(0) } ++
                overflow("Overflow to represent absolute value of " ++ big ++ ".MIN_VALUE")),
            computed("max", both, &.{ a, b, staticOf(box, "max", both), give }),
            computed("min", both, &.{ a, b, staticOf(box, "min", both), give }),
        };
    }
    for ([_]u8{ 'F', 'D' }, [_][]const u8{ "float", "double" }, [_][]const u8{ "f32", "f64" }, 0..) |of, kind, ir, i| {
        const p: []const u8 = &.{of};
        const one = "(" ++ p ++ ")" ++ p;
        const both = "(" ++ p ++ p ++ ")" ++ p;
        const a: Op = .{ .byte = 0x22 + 4 * i };
        const b: Op = .{ .byte = 0x23 + 5 * i };
        const give: Op = .{ .byte = 0xae + i };
        methods = methods ++ [_]Method{
            function("abs", one, "llvm.fabs." ++ ir),
            function("max", both, "zjar_max_" ++ kind),
            function("min", both, "zjar_min_" ++ kind),
            function("fma", "(" ++ p ++ p ++ p ++ ")" ++ p, "llvm.fma." ++ ir),
            function("ulp", one, "zjar_ulp_" ++ kind),
            function("signum", one, "zjar_signum_" ++ kind),
            function("getExponent", "(" ++ p ++ ")I", "zjar_exponent_" ++ kind),
            function("nextAfter", "(" ++ p ++ "D)" ++ p, "zjar_next_after_" ++ kind),
            function("nextUp", one, "zjar_next_up_" ++ kind),
            function("nextDown", one, "zjar_next_down_" ++ kind),
            function("scalb", "(" ++ p ++ "I)" ++ p, if (of == 'F') "scalbnf" else "scalbn"),
            // `StrictMath` takes the sign of a NaN as positive.
            if (strict) computed("copySign", both, &.{ a, b, static("-sign", one), staticOf(math_class, "copySign", both), give }) else function("copySign", both, "llvm.copysign." ++ ir),
        } ++ if (strict) [_]Method{helper("-sign", one, .{ .symbol = "zjar_sign_" ++ kind })} else [_]Method{};
    }
    return methods;
}

fn overflow(comptime text: []const u8) []const Op {
    return new(arithmetic, "(Ljava/lang/String;)V", &.{.{ .string = text }}) ++ [_]Op{athrow};
}

const supplied: Op = .{ .interface = .{ .class = "java/util/function/Supplier", .name = "get", .descriptor = "()Ljava/lang/Object;" } };
const no_index = "java/lang/IndexOutOfBoundsException";
const no_null = "java/lang/NullPointerException";

const objects_methods = checks('I') ++ checks('J') ++ [_]Method{
    computed("equals", "(Ljava/lang/Object;Ljava/lang/Object;)Z", &.{
        aload_0,                                                                                                    aload_1, branch(if_acmpne, 0), iconst_1, ireturn,
        target(0),                                                                                                  aload_0, branch(ifnull, 1),    aload_0,  aload_1,
        .{ .call = .{ .opcode = 0xb6, .class = object, .name = "equals", .descriptor = "(Ljava/lang/Object;)Z" } }, ireturn, target(1),            iconst_0, ireturn,
    }),
    computed("hashCode", "(Ljava/lang/Object;)I", &.{ aload_0, branch(ifnull, 0), aload_0, .{ .call = .{ .opcode = 0xb6, .class = object, .name = "hashCode", .descriptor = "()I" } }, ireturn, target(0), iconst_0, ireturn }),
    .{ .flags = acc.public | acc.static | acc.varargs, .name = "hash", .descriptor = "([Ljava/lang/Object;)I", .body = .{ .code = &.{
        aload_0, branch(ifnull, 0), aload_0, iconst_0, iconst_1, static("-hash", "([Ljava/lang/Object;II)I"), ireturn, target(0), iconst_0, ireturn,
    } } },
    // Of the elements from this index on, with the hash of those before.
    .{ .flags = acc.private | acc.static, .name = "-hash", .descriptor = "([Ljava/lang/Object;II)I", .body = .{ .code = &.{
        target(0),       iload_1,                                     aload_0, arraylength,     branch(if_icmplt, 1), iload_2, ireturn,
        target(1),       iload_2,                                     bipush,  .{ .byte = 31 }, imul,                 aload_0, iload_1,
        aaload,          static("hashCode", "(Ljava/lang/Object;)I"), iadd,    istore_2,        iinc,                 slot_1,  by_1,
        branch(goto, 0),
    } } },
    computed("toString", "(Ljava/lang/Object;)Ljava/lang/String;", &.{ aload_0, text_of, areturn }),
    computed("toString", "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/String;", &.{ aload_0, branch(ifnull, 0), aload_0, .{ .call = .{ .opcode = 0xb6, .class = object, .name = "toString", .descriptor = "()Ljava/lang/String;" } }, areturn, target(0), aload_1, areturn }),
    computed("isNull", "(Ljava/lang/Object;)Z", &.{ aload_0, branch(ifnull, 0), iconst_0, ireturn, target(0), iconst_1, ireturn }),
    computed("nonNull", "(Ljava/lang/Object;)Z", &.{ aload_0, branch(ifnull, 0), iconst_1, ireturn, target(0), iconst_0, ireturn }),
    computed("requireNonNull", "(Ljava/lang/Object;)Ljava/lang/Object;", [_]Op{ aload_0, branch(ifnull, 0), aload_0, areturn, target(0) } ++ new(no_null, "()V", &.{}) ++ [_]Op{athrow}),
    computed("requireNonNull", "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;", [_]Op{ aload_0, branch(ifnull, 0), aload_0, areturn, target(0) } ++ new(no_null, "(Ljava/lang/String;)V", &.{aload_1}) ++ [_]Op{athrow}),
    computed("requireNonNullElse", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", &.{ aload_0, branch(ifnull, 0), aload_0, areturn, target(0), aload_1, .{ .string = "defaultObj" }, static("requireNonNull", "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;"), areturn }),
    computed("requireNonNull", "(Ljava/lang/Object;Ljava/util/function/Supplier;)Ljava/lang/Object;", [_]Op{ aload_0, branch(ifnull, 0), aload_0, areturn, target(0), aload_1, branch(ifnonnull, 1) } ++ new(no_null, "(Ljava/lang/String;)V", &.{aconst_null}) ++ [_]Op{ athrow, target(1) } ++
        new(no_null, "(Ljava/lang/String;)V", &.{ aload_1, supplied, as(string) }) ++ [_]Op{athrow}),
    computed("compare", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/util/Comparator;)I", &([_]Op{ aload_0, aload_1, branch(if_acmpne, 0), iconst_0, ireturn, target(0) } ++
        need(aload_2, "Cannot invoke \"java.util.Comparator.compare(Object, Object)\" because \"c\"") ++
        [_]Op{ as("java/util/Comparator"), aload_0, aload_1, .{ .interface = .{ .class = "java/util/Comparator", .name = "compare", .descriptor = "(Ljava/lang/Object;Ljava/lang/Object;)I" } }, ireturn })),
    computed("requireNonNullElseGet", "(Ljava/lang/Object;Ljava/util/function/Supplier;)Ljava/lang/Object;", &.{
        aload_0,                           branch(ifnull, 0),
        aload_0,                           areturn,
        target(0),                         aload_1,
        .{ .string = "supplier" },         static("requireNonNull", "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;"),
        as("java/util/function/Supplier"), supplied,
        .{ .string = "supplier.get()" },   static("requireNonNull", "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;"),
        areturn,
    }),
    computed("deepEquals", "(Ljava/lang/Object;Ljava/lang/Object;)Z", &.{
        aload_0,                                                                                        aload_1,           branch(if_acmpne, 0), iconst_1,
        ireturn,                                                                                        target(0),         aload_0,              branch(ifnull, 1),
        aload_1,                                                                                        branch(ifnull, 1), aload_0,              aload_1,
        staticOf("java/util/Arrays", arrays.equal_elements, "(Ljava/lang/Object;Ljava/lang/Object;)Z"), ireturn,           target(1),            iconst_0,
        ireturn,
    }),
    helper("-need", "(Ljava/lang/Object;Ljava/lang/String;)V", missing),
    helper("-outside", "(JJJI)Z", .{ .symbol = "zjar_outside_range" }),
    helper("-range", "(JJJI)Ljava/lang/String;", .{ .symbol = "zjar_bounds_text" }),
};

/// The checks of an index and of ranges, which `kind` tells `src/runtime.c`.
fn checks(comptime of: u8) []const Method {
    const p: []const u8 = &.{of};
    const a: []const Op = if (of == 'I') &.{ iload_0, i2l } else &.{lload_0};
    const b: []const Op = if (of == 'I') &.{ iload_1, i2l } else &.{lload_2};
    const c: []const Op = if (of == 'I') &.{ iload_2, i2l } else &.{ .{ .byte = 0x16 }, .{ .byte = 4 } };
    var methods: []const Method = &.{};
    for ([_][]const u8{ "checkIndex", "checkFromToIndex", "checkFromIndexSize" }, 0..) |name, kind| {
        const all = a ++ (if (kind == 0) [_]Op{ iconst_0, i2l } ++ b else b ++ c) ++ [_]Op{.{ .byte = 0x03 + kind }};
        methods = methods ++ [_]Method{computed(name, "(" ++ p ++ p ++ (if (kind == 0) "" else p) ++ ")" ++ p, all ++ [_]Op{ static("-outside", "(JJJI)Z"), branch(ifne, 0), .{ .byte = if (of == 'I') 0x1a else 0x1e }, .{ .byte = if (of == 'I') 0xac else 0xad }, target(0) } ++
            new(no_index, "(Ljava/lang/String;)V", all ++ [_]Op{static("-range", "(JJJI)Ljava/lang/String;")}) ++ [_]Op{athrow})};
    }
    return methods;
}

fn indexMessage(descriptor: []const u8, symbol: []const u8) Method {
    return .{ .flags = acc.private | acc.static, .name = "-message", .descriptor = descriptor, .body = .{ .native = .{ .symbol = symbol } } };
}

const close: Method = .{ .name = "close", .descriptor = "()V", .body = .abstract };

pub const serializable = "java/io/Serializable";
/// The interfaces of every array (JLS 10.7). They have no methods.
pub const of_arrays = [_][]const u8{ "java/lang/Cloneable", serializable };

const entries = [_]Entry{
    .{ .name = object, .super = null, .methods = &object_methods },
    .{ .name = string, .methods = &(string_methods ++ search_methods ++ pattern_methods ++ formatter.of_strings ++ [_]Method{described(null, acc.public)}), .interfaces = &.{ serializable, "java/lang/Comparable", sequence, constable, functions.case_order_constant.name }, .flags = acc.public | acc.super | acc.final },
    .{ .name = sequence, .methods = &sequence_methods, .flags = acc.public | acc.interface | acc.abstract },
    .{ .name = "java/lang/Appendable", .methods = &.{
        .{ .name = "append", .descriptor = "(Ljava/lang/CharSequence;)Ljava/lang/Appendable;", .body = .abstract },
        .{ .name = "append", .descriptor = "(Ljava/lang/CharSequence;II)Ljava/lang/Appendable;", .body = .abstract },
        .{ .name = "append", .descriptor = "(C)Ljava/lang/Appendable;", .body = .abstract },
    }, .flags = acc.public | acc.interface | acc.abstract },
    .{ .name = "java/lang/AbstractStringBuilder", .methods = &.{.{ .flags = 0, .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{ aload_0, make_object, @"return" } } }}, .interfaces = &.{ "java/lang/Appendable", sequence }, .flags = acc.super | acc.abstract },
    .{ .name = builder, .super = "java/lang/AbstractStringBuilder", .fields = &.{ units, count }, .methods = &builder_methods, .interfaces = &.{ serializable, "java/lang/Comparable", sequence }, .flags = acc.public | acc.super | acc.final },
    .{ .name = buffer, .super = "java/lang/AbstractStringBuilder", .fields = &.{ units, count }, .methods = &buffer_methods, .interfaces = &.{ serializable, "java/lang/Comparable", sequence }, .flags = acc.public | acc.super | acc.final },
    // Only for the objects of `Class` of annotation types.
    .{ .name = "java/lang/Comparable", .methods = &.{.{ .name = "compareTo", .descriptor = "(Ljava/lang/Object;)I", .body = .abstract }}, .flags = acc.public | acc.interface | acc.abstract },
    .{ .name = class, .fields = class_fields, .methods = class_methods ++ [_]Method{described("a class", acc.public)}, .interfaces = &.{ serializable, "java/lang/reflect/GenericDeclaration", "java/lang/reflect/Type", "java/lang/reflect/AnnotatedElement", type_descriptor ++ "$OfField", constable }, .flags = acc.public | acc.super | acc.final },
    .{ .name = "java/lang/Void", .fields = &.{type_field}, .flags = acc.public | acc.super | acc.final },
    .{ .name = record, .methods = &record_methods, .flags = acc.public | acc.super | acc.abstract },
    .{ .name = enumeration, .fields = &.{ enum_name, ordinal }, .methods = &(enum_methods ++ [_]Method{described("an enum constant", acc.public | acc.final)}), .interfaces = &.{ constable, "java/lang/Comparable", serializable }, .flags = acc.public | acc.super | acc.abstract },
    .{ .name = any_number, .methods = &number_methods, .interfaces = &.{serializable}, .flags = acc.public | acc.super | acc.abstract },
    wrapper('B', "java/lang/Byte", parses('B', "java/lang/Byte", "parseByte") ++ [_]Method{decodes("Byte")}),
    wrapper('S', "java/lang/Short", parses('S', "java/lang/Short", "parseShort") ++ [_]Method{ decodes("Short"), function("reverseBytes", "(S)S", "zjar_reverse_bytes_short") }),
    wrapper('I', integer, integer_methods),
    wrapper('J', long, long_methods),
    wrapper('F', "java/lang/Float", float_methods),
    wrapper('D', "java/lang/Double", double_methods),
    wrapper('C', character, &character_methods),
    wrapper('Z', "java/lang/Boolean", &boolean_methods),
    .{ .name = math_class, .methods = mathMethods(false), .flags = acc.public | acc.super | acc.final },
    .{ .name = "java/lang/StrictMath", .methods = mathMethods(true), .flags = acc.public | acc.super | acc.final },
    .{ .name = "java/util/Objects", .methods = objects_methods, .flags = acc.public | acc.super | acc.final },
    .{ .name = of_arrays[0], .flags = acc.public | acc.interface | acc.abstract },
    .{ .name = serializable, .flags = acc.public | acc.interface | acc.abstract },
    .{ .name = "java/lang/AutoCloseable", .methods = &.{close}, .flags = acc.public | acc.interface | acc.abstract },
    .{ .name = "java/io/Closeable", .methods = &.{close}, .interfaces = &.{"java/lang/AutoCloseable"}, .flags = acc.public | acc.interface | acc.abstract },
    .{ .name = "java/io/Flushable", .methods = &.{.{ .name = "flush", .descriptor = "()V", .body = .abstract }}, .flags = acc.public | acc.interface | acc.abstract },
    streams.output,
    writers.filter_output,
    writers.print_stream,
    .{ .name = "java/lang/System", .fields = &.{ system_out, system_err }, .methods = &system_methods, .interfaces = &.{streams.system_in.name}, .flags = acc.public | acc.super | acc.final },
    .{ .name = throwable, .fields = &.{ message, cause, has_cause, unsuppressing, untraced, message_computed, first, last, trace, traces.elements }, .constructors = five, .methods = &throwable_methods, .interfaces = &.{serializable} },
    .{ .name = suppressed, .fields = &.{ exception, next }, .methods = &suppressed_methods, .flags = acc.super | acc.final },
    .{ .name = "java/lang/Exception", .super = "java/lang/Throwable", .constructors = five },
    .{ .name = "java/lang/CloneNotSupportedException", .super = "java/lang/Exception", .constructors = two },
    .{ .name = "java/lang/InterruptedException", .super = "java/lang/Exception", .constructors = two },
    .{ .name = "java/io/IOException", .super = "java/lang/Exception", .constructors = four },
    .{ .name = "java/io/EOFException", .super = "java/io/IOException", .constructors = two },
    .{ .name = "java/lang/RuntimeException", .super = "java/lang/Exception", .constructors = five },
    .{ .name = "java/lang/ArithmeticException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/ArrayStoreException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/ClassCastException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/IllegalArgumentException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/lang/NumberFormatException", .super = "java/lang/IllegalArgumentException", .constructors = two },
    .{ .name = "java/lang/IllegalThreadStateException", .super = "java/lang/IllegalArgumentException", .constructors = two },
    .{ .name = "java/lang/IllegalMonitorStateException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/IllegalStateException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/lang/IndexOutOfBoundsException", .super = "java/lang/RuntimeException", .constructors = &.{ .nothing, .message, .int, .long }, .methods = &.{ indexMessage("(I)Ljava/lang/String;", "zjar_index_message"), indexMessage("(J)Ljava/lang/String;", "zjar_long_index_message") } },
    .{ .name = "java/lang/ArrayIndexOutOfBoundsException", .super = "java/lang/IndexOutOfBoundsException", .constructors = &.{ .nothing, .message, .int }, .methods = &.{indexMessage("(I)Ljava/lang/String;", "zjar_array_index_message")} },
    .{ .name = "java/lang/StringIndexOutOfBoundsException", .super = "java/lang/IndexOutOfBoundsException", .constructors = &.{ .nothing, .message, .int }, .methods = &.{indexMessage("(I)Ljava/lang/String;", "zjar_string_index_message")} },
    .{ .name = "java/lang/NegativeArraySizeException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/NullPointerException", .super = "java/lang/RuntimeException", .constructors = two },
    .{ .name = "java/lang/UnsupportedOperationException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/util/ConcurrentModificationException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/util/NoSuchElementException", .super = "java/lang/RuntimeException", .constructors = four },
    .{ .name = "java/lang/Error", .super = "java/lang/Throwable", .constructors = five },
    .{ .name = "java/lang/AssertionError", .super = "java/lang/Error", .constructors = &.{ .nothing, .message_and_cause }, .methods = &assertion_methods },
    .{ .name = "java/lang/VirtualMachineError", .super = "java/lang/Error", .constructors = four, .flags = acc.public | acc.super | acc.abstract },
    .{ .name = "java/lang/StackOverflowError", .super = "java/lang/VirtualMachineError", .constructors = two },
    // For programs that throw it. The runtime does not: it ends the program.
    .{ .name = "java/lang/OutOfMemoryError", .super = "java/lang/VirtualMachineError", .constructors = two },
    .{ .name = "java/lang/LinkageError", .super = "java/lang/Error", .constructors = &.{ .nothing, .message, .message_and_cause } },
    .{ .name = "java/lang/IncompatibleClassChangeError", .super = "java/lang/LinkageError", .constructors = two },
    .{ .name = "java/lang/NoSuchFieldError", .super = "java/lang/IncompatibleClassChangeError", .constructors = two },
    .{ .name = "java/lang/ExceptionInInitializerError", .super = "java/lang/LinkageError", .constructors = &.{.only_cause}, .methods = &initializer_methods },
    .{ .name = "java/lang/NoClassDefFoundError", .super = "java/lang/LinkageError", .constructors = two },
} ++ functions.entries ++ arrays.entries ++ charset_entries ++ streams.entries ++ writers.entries ++ formatter.entries ++ traces.entries;

/// `assert` with a detail. If that is an exception, it is the cause too.
const assertion_methods = [_]Method{
    .{ .name = "<init>", .descriptor = "(Ljava/lang/Object;)V", .body = .{ .code = &.{
        aload_0,
        aload_1,
        text_of,
        .{ .call = .{ .opcode = 0xb7, .class = "java/lang/Error", .name = "<init>", .descriptor = "(Ljava/lang/String;)V" } },
        aload_0,
        aload_1,
        static("-cause", "(Ljava/lang/Throwable;Ljava/lang/Object;)V"),
        @"return",
    } } },
    .{ .flags = acc.private | acc.static, .name = "-cause", .descriptor = "(Ljava/lang/Throwable;Ljava/lang/Object;)V", .body = .{ .code = &.{
        aload_1,    .{ .class = .{ .opcode = 0xc1, .name = throwable } }, branch(ifeq, 0),
        aload_0,    aload_1,                                              .{ .class = .{ .opcode = 0xc0, .name = throwable } },
        init_cause, pop,                                                  target(0),
        @"return",
    } } },
} ++ assertionOf("Z", iload_1) ++ assertionOf("C", iload_1) ++ assertionOf("I", iload_1) ++ assertionOf("J", lload_1) ++ assertionOf("F", fload_1) ++ assertionOf("D", dload_1);

fn assertionOf(comptime descriptor: []const u8, comptime load: Op) [1]Method {
    return .{.{ .name = "<init>", .descriptor = "(" ++ descriptor ++ ")V", .body = .{ .code = &.{
        aload_0,
        load,
        .{ .call = .{ .opcode = 0xb8, .class = string, .name = "valueOf", .descriptor = "(" ++ descriptor ++ ")Ljava/lang/String;" } },
        .{ .call = .{ .opcode = 0xb7, .class = "java/lang/Error", .name = "<init>", .descriptor = "(Ljava/lang/String;)V" } },
        @"return",
    } } }};
}
const init_cause: Op = .{ .call = .{ .opcode = 0xb6, .class = throwable, .name = "initCause", .descriptor = "(Ljava/lang/Throwable;)Ljava/lang/Throwable;" } };

/// No `initCause` can follow these.
const initializer_methods = [_]Method{
    .{ .name = "<init>", .descriptor = "()V", .body = .{ .code = &.{
        aload_0,    .{ .call = .{ .opcode = 0xb7, .class = "java/lang/LinkageError", .name = "<init>", .descriptor = "()V" } },
        aload_0,    aconst_null,
        init_cause, pop,
        @"return",
    } } },
    .{ .name = "<init>", .descriptor = "(Ljava/lang/String;)V", .body = .{ .code = &.{
        aload_0,   aload_1, aconst_null, .{ .call = .{ .opcode = 0xb7, .class = "java/lang/LinkageError", .name = "<init>", .descriptor = "(Ljava/lang/String;Ljava/lang/Throwable;)V" } },
        @"return",
    } } },
    .{ .name = "getException", .descriptor = "()Ljava/lang/Throwable;", .body = .{ .code = &.{ aload_0, .{ .call = .{ .opcode = 0xb7, .class = "java/lang/LinkageError", .name = "getCause", .descriptor = "()Ljava/lang/Throwable;" } }, areturn } } },
};

pub fn hidden(name: []const u8, descriptor: []const u8) classfile.Field {
    return .{ .access_flags = acc.private, .name = name, .descriptor = descriptor, .attributes = &.{} };
}

/// What a method of a class that comes from here is, if it is not bytecode.
pub fn native(class_name: []const u8, name: []const u8, descriptor: []const u8) ?Native {
    if (javaNative(class_name, name, descriptor)) |it| return it;
    const m = methodOf(class_name, name, descriptor) orelse return null;
    return if (m.body == .native) m.body.native else null;
}

fn javaNative(class_name: []const u8, name: []const u8, descriptor: []const u8) ?Native {
    return for (java_natives) |of| {
        if (std.mem.eql(u8, class_name, of[0]) and std.mem.eql(u8, name, of[1]) and std.mem.eql(u8, descriptor, of[2])) break .{ .symbol = of[3] };
    } else null;
}

/// What a call that can only reach the method does, if it does not call it.
pub fn direct(class_name: []const u8, name: []const u8, descriptor: []const u8) ?Native {
    if (javaNative(class_name, name, descriptor)) |it| return it;
    const m = methodOf(class_name, name, descriptor) orelse return null;
    return if (m.body == .native) m.body.native else m.direct;
}

fn methodOf(class_name: []const u8, name: []const u8, descriptor: []const u8) ?Method {
    for (entries) |entry| {
        if (!std.mem.eql(u8, entry.name, class_name)) continue;
        for (entry.methods) |m| {
            if (std.mem.eql(u8, m.name, name) and std.mem.eql(u8, m.descriptor, descriptor)) return m;
        }
    }
    return null;
}

/// What the runtime throws, as `enum thrown` in runtime.c.
pub const Thrown = enum {
    arithmetic,
    null_pointer,
    array_index,
    string_index,
    array_store,
    class_cast,
    negative_size,
    monitor_state,
    stack_overflow,
    /// The last two only if the program can catch what an initializer throws.
    initializer,
    no_class,

    pub fn className(thrown: Thrown) []const u8 {
        return switch (thrown) {
            .arithmetic => "java/lang/ArithmeticException",
            .null_pointer => "java/lang/NullPointerException",
            .array_index => "java/lang/ArrayIndexOutOfBoundsException",
            .string_index => "java/lang/StringIndexOutOfBoundsException",
            .array_store => "java/lang/ArrayStoreException",
            .class_cast => "java/lang/ClassCastException",
            .negative_size => "java/lang/NegativeArraySizeException",
            .monitor_state => "java/lang/IllegalMonitorStateException",
            .stack_overflow => "java/lang/StackOverflowError",
            .initializer => "java/lang/ExceptionInInitializerError",
            .no_class => "java/lang/NoClassDefFoundError",
        };
    }
};

pub fn classes(arena: Allocator) error{OutOfMemory}![]const classfile.ClassFile {
    const out = try arena.alloc(classfile.ClassFile, entries.len);
    for (entries, out) |entry, *cf| cf.* = try classOf(arena, entry);
    return out;
}

pub fn classOf(arena: Allocator, entry: Entry) error{OutOfMemory}!classfile.ClassFile {
    var writer: Writer = .{ .arena = arena, .name = entry.name, .is_interface = entry.flags & acc.interface != 0, .max_stack = entry.max_stack };
    try writer.constants.append(arena, .unused);
    var methods: std.ArrayList(classfile.Method) = .empty;
    for (entry.constructors) |constructor| try methods.append(arena, try writer.method(try constructorOf(arena, entry, constructor)));
    for (entry.methods) |m| try methods.append(arena, try writer.method(m));
    const this_class = try writer.class(entry.name);
    const interfaces = try arena.alloc(u16, entry.interfaces.len);
    for (entry.interfaces, interfaces) |name, *index| index.* = try writer.class(name);
    const super_class = if (entry.super) |super| try writer.class(super) else 0;
    return .{
        .minor = 0,
        .major = 61,
        .constants = writer.constants.items,
        .access_flags = entry.flags,
        .this_class = this_class,
        .super_class = super_class,
        .interfaces = interfaces,
        .fields = entry.fields,
        .methods = methods.items,
        .attributes = &.{},
        .bootstrap_methods = writer.bootstrap_methods.items,
    };
}

const Writer = struct {
    arena: Allocator,
    name: []const u8,
    is_interface: bool,
    max_stack: u16,
    constants: std.ArrayList(classfile.Constant) = .empty,
    bootstrap_methods: std.ArrayList(classfile.BootstrapMethod) = .empty,

    fn method(w: *Writer, m: Method) error{OutOfMemory}!classfile.Method {
        const slots = classfile.methodDescriptorSlots(m.descriptor).? + @intFromBool(m.flags & acc.static == 0);
        return .{
            .access_flags = m.flags | @as(u16, switch (m.body) {
                .native => acc.native,
                .code => 0,
                .abstract => acc.abstract,
            }) | if (locks(w.name, m)) acc.synchronized else 0,
            .name = m.name,
            .descriptor = m.descriptor,
            .arg_slots = @intCast(slots),
            .attributes = &.{},
            .code = switch (m.body) {
                .native, .abstract => null,
                .code => |ops| try w.code(ops, m, @intCast(slots)),
            },
        };
    }

    fn code(w: *Writer, ops: []const Op, m: Method, slots: u16) !classfile.Code {
        var out: std.ArrayList(u8) = .empty;
        var targets: [10]usize = undefined;
        var branches: std.ArrayList(struct { at: usize, to: u8 }) = .empty;
        var frames: std.ArrayList(u8) = .empty;
        var frame_count: u16 = 0;
        var after_frame: usize = 0;
        var handlers: std.ArrayList(classfile.ExceptionHandler) = .empty;
        var max_locals = slots;
        for (m.locals) |local| max_locals += if (local[0] == 'J' or local[0] == 'D') 2 else 1;
        for (ops) |op| {
            const opcode, const constant = switch (op) {
                .byte => |byte| {
                    try out.append(w.arena, byte);
                    continue;
                },
                .local => |local| {
                    try out.appendSlice(w.arena, &.{ local.opcode, local.slot });
                    continue;
                },
                .string => |text| .{ 0x13, classfile.Constant{ .string = try w.add(.{ .utf8 = text }) } },
                .number => |value| .{ if (value == .long or value == .double) @as(u8, 0x14) else 0x13, value },
                .class => |c| .{ c.opcode, classfile.Constant{ .class = try w.add(.{ .utf8 = c.name }) } },
                .branch => |b| {
                    try branches.append(w.arena, .{ .at = out.items.len, .to = b.to });
                    try out.appendSlice(w.arena, &.{ b.opcode, 0, 0 });
                    continue;
                },
                .target => |number| {
                    const at = out.items.len;
                    targets[number] = at;
                    // One frame for two targets at the same place.
                    if (frame_count != 0 and after_frame == at + 1) continue;
                    const delta: u16 = @intCast(at - after_frame);
                    // `full_frame` the first time if there are more locals or a
                    // constructor has made its object, else `same_frame` or
                    // `same_frame_extended`.
                    if (frame_count == 0 and (m.locals.len != 0 or std.mem.eql(u8, m.name, "<init>"))) {
                        try frames.appendSlice(w.arena, &.{ 255, @intCast(delta >> 8), @truncate(delta) });
                        try w.allLocals(&frames, m);
                        try frames.appendSlice(w.arena, &.{ 0, 0 });
                    } else if (delta < 64) try frames.append(w.arena, @intCast(delta)) else try frames.appendSlice(w.arena, &.{ 251, @intCast(delta >> 8), @truncate(delta) });
                    frame_count += 1;
                    after_frame = at + 1;
                    continue;
                },
                .handler => |h| {
                    const at = out.items.len;
                    const caught = try w.class(h.class);
                    const end = if (h.to) |to| targets[to] else if (handlers.items.len != 0) handlers.items[0].handler_pc else at;
                    try handlers.append(w.arena, .{ .start_pc = @intCast(targets[h.from]), .end_pc = @intCast(end), .handler_pc = @intCast(at), .catch_type = caught });
                    // `same_locals_1_stack_item_frame_extended`, after the frame
                    // of the target `from`.
                    const delta: u16 = @intCast(at - after_frame);
                    try frames.appendSlice(w.arena, &.{ 247, @intCast(delta >> 8), @truncate(delta), 7, @intCast(caught >> 8), @truncate(caught) });
                    frame_count += 1;
                    after_frame = at + 1;
                    continue;
                },
                .field => |f| .{ f.opcode, classfile.Constant{ .fieldref = try w.member(f.class orelse w.name, f.name, f.descriptor) } },
                .call => |c| .{ c.opcode, try w.methodOf(c.class orelse w.name, c.name, c.descriptor, if (c.class == null) w.is_interface else c.in_interface) },
                .interface => |i| {
                    const index = try w.add(.{ .interface_methodref = try w.member(i.class, i.name, i.descriptor) });
                    try out.appendSlice(w.arena, &.{ 0xb9, @intCast(index >> 8), @truncate(index), @intCast(1 + classfile.methodDescriptorSlots(i.descriptor).?), 0 });
                    continue;
                },
                .text => |text| {
                    const index = try w.concatenation(text.recipe, text.takes);
                    try out.appendSlice(w.arena, &.{ 0xba, @intCast(index >> 8), @truncate(index), 0, 0 });
                    continue;
                },
                .lambda => |lambda| {
                    const own = try std.mem.concat(w.arena, u8, &.{ "(", lambda.takes, lambda.descriptor[1..] });
                    const ty = try w.add(.{ .method_type = try w.add(.{ .utf8 = lambda.descriptor }) });
                    const body = try w.add(try w.methodOf(w.name, lambda.method, own, w.is_interface));
                    const handle = try w.add(.{ .method_handle = .{ .kind = 6, .reference = body } });
                    const index = try w.dynamic(
                        .{ .methodref = if (lambda.serializable)
                            try w.member(dynamic_zig.factory, "altMetafactory", dynamic_zig.other_factory_descriptor)
                        else
                            try w.member(dynamic_zig.factory, "metafactory", dynamic_zig.factory_descriptor) },
                        try w.arena.dupe(u16, if (lambda.serializable) &.{ ty, handle, ty, try w.add(.{ .integer = 1 }) } else &.{ ty, handle, ty }),
                        lambda.name,
                        try std.mem.concat(w.arena, u8, &.{ "(", lambda.takes, ")L", lambda.of, ";" }),
                    );
                    try out.appendSlice(w.arena, &.{ 0xba, @intCast(index >> 8), @truncate(index), 0, 0 });
                    continue;
                },
            };
            const index = try w.add(constant);
            try out.appendSlice(w.arena, &.{ opcode, @intCast(index >> 8), @truncate(index) });
        }
        for (branches.items) |b| {
            const offset = @as(i64, @intCast(targets[b.to])) - @as(i64, @intCast(b.at));
            std.mem.writeInt(i16, out.items[b.at + 1 ..][0..2], @intCast(offset), .big);
        }
        const number: [2]u8 = .{ @intCast(frame_count >> 8), @truncate(frame_count) };
        return .{
            .max_stack = w.max_stack,
            .max_locals = max_locals,
            .code = out.items,
            .code_offset = 0,
            .exception_table = handlers.items,
            .attributes = &.{},
            .stack_map_table = if (frame_count != 0) try std.mem.concat(w.arena, u8, &.{ &number, frames.items }) else null,
        };
    }

    /// The number and the verification types of the locals (JVMS 4.7.4).
    fn allLocals(w: *Writer, frames: *std.ArrayList(u8), m: Method) !void {
        const start = frames.items.len;
        try frames.appendSlice(w.arena, &.{ 0, 0 });
        var number: u16 = 0;
        if (m.flags & acc.static == 0) {
            try w.localType(frames, w.name);
            number += 1;
        }
        var left = m.descriptor[1..];
        while (left[0] != ')') : (number += 1) {
            const size_of_it = classfile.fieldTypeEnd(left, 0).?;
            try w.localType(frames, left[0..size_of_it]);
            left = left[size_of_it..];
        }
        for (m.locals) |local| try w.localType(frames, local);
        number += @intCast(m.locals.len);
        std.mem.writeInt(u16, frames.items[start..][0..2], number, .big);
    }

    /// Of a descriptor or a class name.
    fn localType(w: *Writer, frames: *std.ArrayList(u8), of: []const u8) !void {
        if (of.len == 1) return frames.append(w.arena, switch (of[0]) {
            'F' => 2,
            'D' => 3,
            'J' => 4,
            else => 1,
        });
        const index = try w.class(if (of[0] == 'L') of[1 .. of.len - 1] else of);
        try frames.appendSlice(w.arena, &.{ 7, @intCast(index >> 8), @truncate(index) });
    }

    fn concatenation(w: *Writer, recipe: []const u8, takes: []const u8) !u16 {
        return w.dynamic(
            .{ .methodref = try w.member(bytecode.concat_class, bytecode.concat_name, bytecode.concat_descriptor) },
            try w.arena.dupe(u16, &.{try w.add(.{ .string = try w.add(.{ .utf8 = recipe }) })}),
            bytecode.concat_name,
            try std.mem.concat(w.arena, u8, &.{ takes, ")Ljava/lang/String;" }),
        );
    }

    fn dynamic(w: *Writer, bootstrap: classfile.Constant, arguments: []const u16, name: []const u8, descriptor: []const u8) !u16 {
        try w.bootstrap_methods.append(w.arena, .{
            .method_ref = try w.add(.{ .method_handle = .{ .kind = 6, .reference = try w.add(bootstrap) } }),
            .arguments = arguments,
        });
        return w.add(.{ .invoke_dynamic = .{ .bootstrap = @intCast(w.bootstrap_methods.items.len - 1), .name_and_type = try w.signature(name, descriptor) } });
    }

    fn methodOf(w: *Writer, class_name: []const u8, name: []const u8, descriptor: []const u8, in_interface: bool) !classfile.Constant {
        const ref = try w.member(class_name, name, descriptor);
        return if (in_interface) .{ .interface_methodref = ref } else .{ .methodref = ref };
    }

    fn member(w: *Writer, class_name: []const u8, name: []const u8, descriptor: []const u8) !classfile.MemberRef {
        return .{ .class = try w.class(class_name), .name_and_type = try w.signature(name, descriptor) };
    }

    fn signature(w: *Writer, name: []const u8, descriptor: []const u8) !u16 {
        return w.add(.{ .name_and_type = .{ .name = try w.add(.{ .utf8 = name }), .descriptor = try w.add(.{ .utf8 = descriptor }) } });
    }

    fn class(w: *Writer, name: []const u8) !u16 {
        return w.add(.{ .class = try w.add(.{ .utf8 = name }) });
    }

    /// Twice the same constant does no harm.
    fn add(w: *Writer, constant: classfile.Constant) error{OutOfMemory}!u16 {
        try w.constants.append(w.arena, constant);
        return @intCast(w.constants.items.len - 1);
    }
};

/// The bytecode of a constructor.
fn constructorOf(arena: Allocator, entry: Entry, takes: Constructor) error{OutOfMemory}!Method {
    const descriptor = switch (takes) {
        .nothing => "()V",
        .message => "(Ljava/lang/String;)V",
        .message_and_cause => "(Ljava/lang/String;Ljava/lang/Throwable;)V",
        .cause, .only_cause => "(Ljava/lang/Throwable;)V",
        .all => "(Ljava/lang/String;Ljava/lang/Throwable;ZZ)V",
        .int => "(I)V",
        .long => "(J)V",
    };
    const above: Op = .{ .call = .{ .opcode = 0xb7, .class = entry.super.?, .name = "<init>", .descriptor = switch (takes) {
        .int, .long => "(Ljava/lang/String;)V",
        .only_cause => "(Ljava/lang/String;Ljava/lang/Throwable;)V",
        else => descriptor,
    } } };
    const made: Op = .{ .call = .{ .opcode = 0xb8, .name = "-message", .descriptor = if (takes == .int) "(I)Ljava/lang/String;" else "(J)Ljava/lang/String;" } };
    const plain: Op = .{ .call = .{ .opcode = 0xb7, .class = entry.super.?, .name = "<init>", .descriptor = "()V" } };
    const ops: []const Op = if (entry.fields.len != 0) switch (takes) {
        .nothing => &([_]Op{ aload_0, plain } ++ fill ++ [_]Op{@"return"}),
        .message => &([_]Op{ aload_0, plain } ++ fill ++ [_]Op{ aload_0, aload_1, field(0xb5, message), @"return" }),
        .message_and_cause => &([_]Op{ aload_0, plain } ++ fill ++ [_]Op{ aload_0, aload_1, field(0xb5, message), aload_0, aload_2, field(0xb5, cause), aload_0, iconst_1, field(0xb5, has_cause), @"return" }),
        .cause => &([_]Op{ aload_0, plain } ++ fill ++ [_]Op{ aload_0, aload_1, describe, field(0xb5, message), aload_0, aload_1, field(0xb5, cause), aload_0, iconst_1, field(0xb5, has_cause), @"return" }),
        .all => &([_]Op{ aload_0, plain, aload_0 } ++ iload_4 ++ [_]Op{
            static("-fill", "(Ljava/lang/Throwable;Z)V"),
            aload_0,
            aload_1,
            field(0xb5, message),
            aload_0,
            aload_2,
            field(0xb5, cause),
            aload_0,
            iconst_1,
            field(0xb5, has_cause),
            aload_0,
            iload_3,
            iconst_1,
            ixor,
            field(0xb5, unsuppressing),
            @"return",
        }),
        .only_cause, .int, .long => unreachable,
    } else switch (takes) {
        .nothing => &.{ aload_0, above, @"return" },
        .message, .cause => &.{ aload_0, aload_1, above, @"return" },
        .message_and_cause => &.{ aload_0, aload_1, aload_2, above, @"return" },
        .only_cause => &.{ aload_0, aconst_null, aload_1, above, @"return" },
        .all => &([_]Op{ aload_0, aload_1, aload_2, iload_3 } ++ iload_4 ++ [_]Op{ above, @"return" }),
        .int => &.{ aload_0, iload_1, made, above, @"return" },
        .long => &.{ aload_0, lload_1, made, above, @"return" },
    };
    return .{ .flags = if (takes == .all) acc.protected else acc.public, .name = "<init>", .descriptor = descriptor, .body = .{ .code = try arena.dupe(Op, ops) } };
}

pub const throwable = "java/lang/Throwable";

pub const reference = "java/lang/ref/Reference";
/// Stands for the number of a weak field in `Program.weak`. The runtime clears
/// this one, and it is null then.
pub const referent = std.math.maxInt(usize);

/// Whether the field holds nothing any more when a thread has ended, has got or
/// given back the lock that this is about, or has done the task. So a circle
/// through it does not last, unless nobody starts the thread, gives back the
/// lock or ends the pool.
pub fn endsWithThread(class_name: []const u8, name: []const u8) bool {
    if (std.mem.eql(u8, class_name, thread)) {
        for ([_][]const u8{ "target", "handler", "locals", "inherited", "blocker" }) |other| if (std.mem.eql(u8, name, other)) return true;
        return false;
    }
    // A reference in the list of a queue does not know the queue any more, and
    // is in one place of it.
    if (std.mem.eql(u8, class_name, reference)) return std.mem.eql(u8, name, "queue") or std.mem.eql(u8, name, "next");
    // Null when the action has run.
    if (std.mem.eql(u8, class_name, "java/lang/ref/Cleaner$Action")) return std.mem.eql(u8, name, "work");
    if (std.mem.eql(u8, class_name, "java/util/Timer$Tasks")) return std.mem.eql(u8, name, "heap");
    // `getBundle` makes the parent first, and the parent of a logger has a
    // shorter name. A program that makes a circle with `setParent` keeps it.
    if (std.mem.eql(u8, class_name, "java/util/ResourceBundle")) return std.mem.eql(u8, name, "parent");
    if (std.mem.eql(u8, class_name, "java/util/logging/Logger")) return std.mem.eql(u8, name, "parent");
    // The cause under another name, and a circle of causes is allowed.
    if (std.mem.eql(u8, class_name, "java/io/WriteAbortedException")) return std.mem.eql(u8, name, "detail");
    if (std.mem.eql(u8, class_name, "java/lang/reflect/InvocationTargetException")) return std.mem.eql(u8, name, "target");
    // An annotation has texts, numbers, classes, constants and other annotations,
    // and all of those were there before it.
    if (std.mem.eql(u8, class_name, "java/lang/reflect/Annotations$Handler")) return std.mem.eql(u8, name, "values");
    if (std.mem.eql(u8, class_name, "java/lang/reflect/Annotations$Missing")) return std.mem.eql(u8, name, "type");
    if (std.mem.eql(u8, class_name, "java/lang/reflect/GenericTypes")) return std.mem.eql(u8, name, "named");
    // Null when all of a body is there, or nobody wants it any more.
    if (std.mem.startsWith(u8, class_name, http)) {
        for ([_][2][]const u8{
            .{ "Control", "upload" },
            .{ "RequestPublishers$Chain", "from" },
            .{ "RequestPublishers$Chain", "subscriber" },
            .{ "RequestPublishers$Pull", "subscriber" },
            .{ "ResponseSubscribers$Ask", "owner" },
            .{ "ResponseSubscribers$Relay", "to" },
            .{ "Upload", "subscription" },
        }) |other| if (std.mem.eql(u8, class_name[http.len..], other[0]) and std.mem.eql(u8, name, other[1])) return true;
        return false;
    }
    if (!std.mem.startsWith(u8, class_name, concurrent)) return false;
    for ([_][2][]const u8{
        .{ "CompletableFuture", "stack" },
        .{ "ExecutorCompletionService$QueueingFuture", "completionQueue" },
        .{ "ForkJoinPool", "submissions" },
        .{ "ForkJoinPool", "workers" },
        .{ "ForkJoinWorkerThread", "tasks" },
        .{ "FutureTask", "callable" },
        .{ "FutureTask", "runner" },
        .{ "ScheduledThreadPoolExecutor$ScheduledFutureTask", "outerTask" },
        .{ "ThreadPoolExecutor", "workQueue" },
        .{ "ThreadPoolExecutor", "workers" },
        .{ "ThreadPoolExecutor$Worker", "pool" },
        .{ "ThreadPoolExecutor$Worker", "thread" },
        .{ "Want", "thread" },
        .{ "locks/AbstractOwnableSynchronizer", "exclusiveOwnerThread" },
        .{ "locks/ReentrantReadWriteLock$Hold", "thread" },
        .{ "locks/Waiter", "thread" },
    }) |other| if (std.mem.eql(u8, class_name[concurrent.len..], other[0]) and std.mem.eql(u8, name, other[1])) return true;
    return false;
}

/// Whether the method locks its object. In Java it is `synchronized` or locks
/// the object, or the `lock` of a reader or writer, in its code.
fn locks(class_name: []const u8, m: Method) bool {
    if (m.body == .abstract or m.flags & (acc.static | acc.private) != 0 or m.name[0] == '<' or m.name[0] == '-') return false;
    if (std.mem.eql(u8, class_name, throwable)) {
        for ([_][]const u8{ "fillInStackTrace", "getCause", "initCause", "getSuppressed", "addSuppressed" }) |other| if (std.mem.eql(u8, m.name, other)) return true;
        return false;
    }
    // Java calls `valueOf` before it locks the stream.
    if (std.mem.eql(u8, m.descriptor, "(Ljava/lang/Object;)V")) return false;
    if (std.mem.eql(u8, class_name, "java/io/Reader")) return std.mem.eql(u8, m.name, "skip");
    for ([_][]const u8{
        buffer,
        "java/io/BufferedInputStream",
        "java/io/BufferedOutputStream",
        "java/io/BufferedReader",
        "java/io/BufferedWriter",
        "java/io/ByteArrayInputStream",
        "java/io/ByteArrayOutputStream",
        "java/io/InputStreamReader",
        "java/io/OutputStreamWriter",
        "java/io/PrintStream",
        "java/io/PrintWriter",
        "java/io/StringReader",
        "java/io/StringWriter",
        "java/io/Writer",
    }) |other| if (std.mem.eql(u8, class_name, other)) return true;
    return false;
}

/// The class whose field `lock` a method of the library locks, if it is not
/// null. Java gives an `InputStreamReader` or `OutputStreamWriter` its stream as
/// `lock`, but these lock themselves.
pub fn lockHolder(class_name: []const u8, method_name: []const u8) ?[]const u8 {
    if (std.mem.eql(u8, class_name, "java/io/Reader")) return if (std.mem.eql(u8, method_name, "skip")) class_name else null;
    for ([_][]const u8{ "java/io/BufferedReader", "java/io/StringReader" }) |other| if (std.mem.eql(u8, class_name, other)) return "java/io/Reader";
    for ([_][]const u8{ "java/io/BufferedWriter", "java/io/PrintWriter", "java/io/StringWriter", streams.writer_name }) |other| if (std.mem.eql(u8, class_name, other)) return streams.writer_name;
    return null;
}

const concurrent = "java/util/concurrent/";
const http = "jdk/internal/net/http/";

/// Whether other threads must not see what a method of this class has done so
/// far. It never loses the turn, not even in a loop.
pub fn isAtomic(class_name: []const u8) bool {
    // Until these know who calls them, no other thread may call them.
    if (std.mem.eql(u8, class_name, class) or std.mem.startsWith(u8, class_name, "java/lang/reflect/")) return true;
    if (!std.mem.startsWith(u8, class_name, concurrent)) return false;
    for ([_][]const u8{ "Blocking", "CompletableFuture", "ConcurrentHashMap", "CountDownLatch", "CountedCompleter", "Exchanger", "ForkJoin", "FutureTask", "Line", "Phaser", "Semaphore", "ThreadPoolExecutor", "Want", "atomic/", "locks/" }) |other| {
        if (std.mem.startsWith(u8, class_name[concurrent.len..], other)) return true;
    }
    return false;
}

/// Whether the fields of this class can lead to an object of the program, as
/// fields of the program do. `links` tells it of the exceptions, `Class` leads
/// only to other constants, and writers.zig tells of its class.
pub fn holds(name: []const u8) bool {
    for ([_][]const u8{ throwable, suppressed, class, writers.holds_nothing }) |other| if (std.mem.eql(u8, name, other)) return false;
    return true;
}

/// Whether this method of `Throwable` makes one exception hold another.
pub fn links(name: []const u8, descriptor: []const u8) bool {
    return linksLate(name) or std.mem.eql(u8, name, "<init>") and std.mem.indexOf(u8, descriptor, throwable) != null;
}

/// Whether this method of `Throwable` can do the same later. For one that others know
/// already that lets exceptions hold each other.
pub fn linksLate(name: []const u8) bool {
    return std.mem.eql(u8, name, "initCause") or std.mem.eql(u8, name, "addSuppressed");
}

/// Whether this static method only gives a new exception its trace. That is
/// `fillInStackTrace`, which the program can have for its own.
pub fn fillsTrace(class_name: []const u8, name: []const u8) bool {
    return std.mem.eql(u8, class_name, throwable) and std.mem.eql(u8, name, "-fill");
}

/// Whether this copies elements from its first argument into the third.
pub fn copiesArray(class_name: []const u8, name: []const u8) bool {
    return std.mem.eql(u8, class_name, "java/lang/System") and std.mem.eql(u8, name, "arraycopy");
}

/// Whether this method of `Arrays` only stores in an array what the array has
/// already, to sort it.
pub fn movesElements(class_name: []const u8, name: []const u8) bool {
    if (!std.mem.eql(u8, class_name, "java/util/Arrays")) return false;
    for ([_][]const u8{ "-merge", "-reverse", "-insert" }) |one| if (std.mem.eql(u8, name, one)) return true;
    return false;
}

/// Whether `zjar_uncaught` does not print what Java does if the program calls
/// this method.
pub fn changesReport(class_name: []const u8, name: []const u8) bool {
    if (std.mem.eql(u8, class_name, throwable)) return linksLate(name) or std.mem.eql(u8, name, "setStackTrace");
    return std.mem.eql(u8, class_name, "java/lang/System") and std.mem.eql(u8, name, "setErr");
}

/// Whether Java calls this method of an exception that nothing caught.
pub fn isInReport(name: []const u8, descriptor: []const u8) bool {
    const methods = [_]struct { []const u8, []const u8 }{
        .{ "getCause", "()Ljava/lang/Throwable;" },
        .{ "getLocalizedMessage", "()Ljava/lang/String;" },
        .{ "getMessage", "()Ljava/lang/String;" },
        .{ "toString", "()Ljava/lang/String;" },
        .{ "printStackTrace", "(Ljava/io/PrintStream;)V" },
    };
    for (methods) |method| if (std.mem.eql(u8, name, method[0]) and std.mem.eql(u8, descriptor, method[1])) return true;
    return false;
}

test "each superclass comes before the class" {
    for (entries[1..], 1..) |entry, i| {
        for (entries[0..i]) |above| {
            if (std.mem.eql(u8, above.name, entry.super.?)) break;
        } else return error.TestUnexpectedResult;
    }
    for (std.enums.values(Thrown)) |thrown| {
        for (entries) |entry| {
            if (std.mem.eql(u8, entry.name, thrown.className())) break;
        } else return error.TestUnexpectedResult;
    }
}

test "no table of methods holds a native method" {
    // Its function borrows its arguments and never throws, unlike others.
    for (entries) |entry| {
        for (entry.methods) |m| {
            if (m.body != .native or m.flags & (acc.private | acc.static) != 0) continue;
            if (entry.flags & acc.final == 0) return error.TestUnexpectedResult;
            for (object_methods) |of| if (std.mem.eql(u8, m.name, of.name)) return error.TestUnexpectedResult;
        }
    }
}

test "only the methods in links make an exception hold another one" {
    for (entries) |entry| {
        for (entry.methods) |m| {
            // What fills one from a stream is the affair of flow.zig.
            if (m.body != .code or std.mem.eql(u8, m.name, refill)) continue;
            for (m.body.code) |op| {
                if (op == .field and op.field.opcode == 0xb5 and std.mem.eql(u8, op.field.name, cause.name)) try std.testing.expect(links(m.name, m.descriptor));
                if (op == .call and std.mem.eql(u8, op.call.name, "-link")) try std.testing.expect(links(m.name, m.descriptor));
            }
        }
    }
}

fn entryOf(name: []const u8) ?Entry {
    return for (entries) |entry| {
        if (std.mem.eql(u8, entry.name, name)) break entry;
    } else null;
}

/// How many methods of interfaces a class has no own code for.
fn inheritedBy(class_name: []const u8) usize {
    var total: usize = 0;
    var at: ?[]const u8 = class_name;
    while (at) |name| : (at = entryOf(name).?.super) {
        for (entryOf(name).?.interfaces) |interface| total += inheritedFrom(class_name, interface);
    }
    return total;
}

fn inheritedFrom(class_name: []const u8, interface: []const u8) usize {
    // They are in library/java, and the classes here have all their methods.
    for ([_][]const u8{ "java/lang/Readable", "java/lang/reflect/GenericDeclaration", "java/lang/reflect/Type", "java/lang/reflect/AnnotatedElement", type_descriptor ++ "$OfField", constable }) |name| if (std.mem.eql(u8, interface, name)) return 0;
    const from = entryOf(interface).?;
    var total: usize = 0;
    for (from.methods) |m| {
        if (m.flags & (acc.static | acc.private) != 0) continue;
        var at: ?[]const u8 = class_name;
        const own = while (at) |name| : (at = entryOf(name).?.super) {
            if (methodOf(name, m.name, m.descriptor) != null) break true;
        } else false;
        if (!own) total += 1;
    }
    for (from.interfaces) |above| total += inheritedFrom(class_name, above);
    return total;
}

// Java could have an own method where the library has none. So compare the
// class with `javap` before its number changes here.
test "the classes that inherit methods of interfaces do so in Java" {
    const checked = [_]struct { []const u8, usize }{
        // Its two subclasses have them, and no other class can name it.
        .{ "java/lang/AbstractStringBuilder", 9 },
        .{ "java/lang/String$CaseInsensitiveComparator", 7 },
        .{ "java/util/Arrays$NaturalOrder", 7 },
        .{ "java/util/Comparators$NaturalOrderComparator", 6 },
        .{ "java/util/Comparators$NullComparator", 5 },
    };
    for (entries) |entry| {
        if (entry.flags & acc.interface != 0) continue;
        const expected = for (checked) |c| {
            if (std.mem.eql(u8, c[0], entry.name)) break c[1];
        } else 0;
        std.testing.expectEqual(expected, inheritedBy(entry.name)) catch |err| {
            std.debug.print("{s}\n", .{entry.name});
            return err;
        };
    }
}
