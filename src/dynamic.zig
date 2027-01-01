//! Writes a class for each `invokedynamic` instruction whose bootstrap method
//! zjar knows, except for `+`, which bytecode.zig reads itself. The instruction
//! becomes a call of a static method of that class. The JVM makes such classes
//! while the program runs. The same is done for the calls of a `MethodHandle`
//! or `VarHandle`, which have the types of their arguments.

const std = @import("std");
const Allocator = std.mem.Allocator;
const bytecode = @import("bytecode.zig");
const classfile = @import("classfile.zig");
const library = @import("library.zig");
const program = @import("program.zig");
const acc = classfile.acc;
const Op = library.Op;

/// The method that an instruction calls. It has the descriptor of the
/// instruction.
pub const method_name = "-call";

/// The classes for all constants that such an instruction of `cf` can name,
/// which `cf` then lists. None is made for a bootstrap method or arguments
/// that zjar does not know. No name of a class in a JAR has a dot, so the
/// program cannot name them.
pub fn classes(arena: Allocator, cf: *classfile.ClassFile) error{OutOfMemory}![]const classfile.ClassFile {
    var made: std.ArrayList(classfile.ClassFile) = .empty;
    var calls: std.ArrayList(classfile.WrittenCall) = .empty;
    var late: Late = .{ .arena = arena, .cf = cf, .made = &made, .calls = &calls };
    for (cf.constants, 0..) |constant, index| {
        if (constant == .methodref) if (try handleCall(arena, cf, .of(cf, constant.methodref), made.items.len)) |class| {
            try calls.append(arena, .{ .constant = @intCast(index), .class_name = class.thisName() });
            try made.append(arena, class);
        };
        if (constant != .invoke_dynamic) continue;
        const site = Site.of(cf, constant.invoke_dynamic) orelse {
            late.has_sites = true;
            continue;
        };
        const written: Written = if (try recordMethod(arena, cf, site)) |class| .{ .class = class } else try function(arena, cf, site, made.items.len) orelse {
            if (!site.isOfJava() and !try bytecode.isConcatenation(arena, cf, constant.invoke_dynamic)) late.has_sites = true;
            continue;
        };
        try calls.append(arena, .{ .constant = @intCast(index), .class_name = written.class.thisName(), .fits = written.fits, .types = written.types });
        try made.append(arena, written.class);
    }
    try late.instructions();
    cf.calls = calls.items;
    return made.items;
}

const Written = struct { class: classfile.ClassFile, fits: []const [2][]const u8 = &.{}, types: []const []const u8 = &.{} };

/// What an `invokedynamic` instruction says.
const Site = struct {
    name: []const u8,
    descriptor: []const u8,
    bootstrap_class: []const u8,
    bootstrap_name: []const u8,
    bootstrap_descriptor: []const u8,
    /// Indices of constants.
    arguments: []const u16,

    fn of(cf: *const classfile.ClassFile, dynamic: classfile.DynamicRef) ?Site {
        const bootstrap = cf.bootstrap_methods[dynamic.bootstrap];
        const handle = cf.constants[bootstrap.method_ref].method_handle;
        if (handle.kind != invoke_static or cf.constants[handle.reference] != .methodref) return null;
        const method = Member.of(cf, cf.constants[handle.reference].methodref);
        const site = cf.constants[dynamic.name_and_type].name_and_type;
        return .{
            .name = cf.utf8(site.name),
            .descriptor = cf.utf8(site.descriptor),
            .bootstrap_class = method.class_name,
            .bootstrap_name = method.name,
            .bootstrap_descriptor = method.descriptor,
            .arguments = bootstrap.arguments,
        };
    }

    /// Whether its bootstrap method is one that only the compiler does.
    fn isOfJava(site: Site) bool {
        return for ([_][]const u8{ "java/lang/invoke/LambdaMetafactory", "java/lang/runtime/ObjectMethods" }) |name| {
            if (std.mem.eql(u8, site.bootstrap_class, name)) break true;
        } else false;
    }

    fn calls(site: Site, class_name: []const u8, name: []const u8, descriptor: []const u8) bool {
        return std.mem.eql(u8, site.bootstrap_class, class_name) and std.mem.eql(u8, site.bootstrap_name, name) and
            std.mem.eql(u8, site.bootstrap_descriptor, descriptor);
    }
};

const get_field = 1;
const invoke_virtual = 5;
const invoke_static = 6;
const invoke_special = 7;
const new_invoke_special = 8;
const invoke_interface = 9;

const Member = struct {
    class_name: []const u8,
    name: []const u8,
    descriptor: []const u8,

    fn of(cf: *const classfile.ClassFile, ref: classfile.MemberRef) Member {
        const signature = cf.constants[ref.name_and_type].name_and_type;
        return .{ .class_name = cf.className(ref.class), .name = cf.utf8(signature.name), .descriptor = cf.utf8(signature.descriptor) };
    }

    fn get(field: Member) Op {
        return .{ .field = .{ .opcode = 0xb4, .class = field.class_name, .name = field.name, .descriptor = field.descriptor } };
    }
};

/// The name of the method that gives a constant.
pub const constant_name = "-get";

/// Writes the classes for what Java finds out when an instruction first needs
/// it: the target of an `invokedynamic`, and constants that are a handle, a type
/// of a method or what a bootstrap method gives (JVMS 5.4.3.5 and 5.4.3.6).
/// LateConstant.java does it.
const Late = struct {
    arena: Allocator,
    cf: *const classfile.ClassFile,
    made: *std.ArrayList(classfile.ClassFile),
    calls: *std.ArrayList(classfile.WrittenCall),
    has_sites: bool = false,
    /// The classes of constants.
    known: std.AutoHashMapUnmanaged(u16, []const u8) = .empty,

    const late_constant = "java/lang/invoke/LateConstant";
    const objects = "[Ljava/lang/Object;";
    const handle_type = "L" ++ method_handle ++ ";";
    const value: Op = .{ .field = .{ .opcode = 0xb2, .name = "VALUE", .descriptor = "L" ++ late_constant ++ ";" } };

    /// Each instruction has its own call site, constants are shared.
    fn instructions(l: *Late) error{OutOfMemory}!void {
        const has_constants = for (l.cf.constants) |it| {
            if (isLate(it)) break true;
        } else false;
        if (!l.has_sites and !has_constants) return;
        for (l.cf.methods) |*m| {
            const code = m.code orelse continue;
            var spot: bytecode.Spot = .{};
            // The verifier says what is wrong with it.
            const raw, _ = bytecode.decode(l.arena, code.code, code.code_offset, l.cf.major < 50, &spot) catch |err| if (err == error.OutOfMemory) return error.OutOfMemory else continue;
            for (raw) |in| {
                const index = in.cp orelse continue;
                if (index == 0 or index >= l.cf.constants.len) continue;
                switch (in.op) {
                    0x12, 0x13, 0x14 => if (isLate(l.cf.constants[index])) {
                        _ = try l.constant(index);
                    },
                    0xba => if (l.cf.constants[index] == .invoke_dynamic) {
                        const is_known = for (l.calls.items) |known| {
                            if (known.constant == index and known.at == null) break true;
                        } else false;
                        const site = l.cf.constants[index].invoke_dynamic;
                        const has_writer = if (Site.of(l.cf, site)) |of| of.isOfJava() else false;
                        if (!is_known and !has_writer and !try bytecode.isConcatenation(l.arena, l.cf, site)) try l.call(index, site, code.code_offset + in.at);
                    },
                    else => {},
                }
            }
        }
    }

    fn isLate(it: classfile.Constant) bool {
        return it == .method_handle or it == .method_type or it == .dynamic;
    }

    fn typeOf(l: *Late, index: u16) []const u8 {
        return switch (l.cf.constants[index]) {
            .method_handle => handle_type,
            .method_type => method_type,
            else => l.cf.utf8(l.cf.constants[l.cf.constants[index].dynamic.name_and_type].name_and_type.descriptor),
        };
    }

    /// Puts the constant on the stack as an object.
    fn push(l: *Late, ops: *std.ArrayList(Op), index: u16) error{OutOfMemory}!void {
        switch (l.cf.constants[index]) {
            .string => |at| try ops.append(l.arena, .{ .string = l.cf.utf8(at) }),
            .class => |at| try ops.append(l.arena, .{ .class = .{ .opcode = 0x13, .name = l.cf.utf8(at) } }),
            .integer, .float, .long, .double => |_, tag| {
                try ops.append(l.arena, .{ .number = l.cf.constants[index] });
                const is = switch (tag) {
                    .integer => "I",
                    .float => "F",
                    .long => "J",
                    else => "D",
                };
                try convert(l.arena, ops, is, is, "Ljava/lang/Object;");
            },
            else => {
                const is = l.typeOf(index);
                try ops.append(l.arena, .{ .call = .{ .opcode = 0xb8, .class = try l.constant(index), .name = constant_name, .descriptor = try std.mem.concat(l.arena, u8, &.{ "()", is }) } });
                try convert(l.arena, ops, is, is, "Ljava/lang/Object;");
            },
        }
    }

    /// The arguments of the methods of LateConstant that run a bootstrap method.
    fn pushBootstrap(l: *Late, ops: *std.ArrayList(Op), of: classfile.DynamicRef) !void {
        const bootstrap = l.cf.bootstrap_methods[of.bootstrap];
        const signature = l.cf.constants[of.name_and_type].name_and_type;
        try l.push(ops, bootstrap.method_ref);
        try ops.append(l.arena, .{ .string = l.cf.utf8(signature.name) });
        try newArray(l.arena, ops, bootstrap.arguments.len, library.object);
        for (bootstrap.arguments, 0..) |argument, i| {
            try ops.append(l.arena, dup);
            try pushInt(l.arena, ops, i);
            try l.push(ops, argument);
            try ops.append(l.arena, .{ .byte = 0x53 }); // aastore
        }
    }

    /// Puts the type object of a method on the stack.
    fn pushType(l: *Late, ops: *std.ArrayList(Op), descriptor: []const u8) !void {
        try l.pushTypes(ops, descriptor);
        try ops.append(l.arena, .{ .call = .{ .opcode = 0xb8, .class = "java/lang/invoke/MethodType", .name = "methodType", .descriptor = "(Ljava/lang/Class;[Ljava/lang/Class;)" ++ method_type } });
    }

    fn pushTypes(l: *Late, ops: *std.ArrayList(Op), descriptor: []const u8) !void {
        const takes = try bytecode.paramDescriptors(l.arena, descriptor);
        try ops.append(l.arena, typeObject(bytecode.resultDescriptor(descriptor)));
        try newArray(l.arena, ops, takes.len, library.class);
        for (takes, 0..) |have, i| {
            try ops.append(l.arena, dup);
            try pushInt(l.arena, ops, i);
            try ops.appendSlice(l.arena, &.{ typeObject(have), .{ .byte = 0x53 } });
        }
    }

    const is_linked: Op = .{ .call = .{ .opcode = 0xb6, .class = late_constant, .name = "isLinked", .descriptor = "()Z" } };

    fn write(l: *Late, kind: []const u8, method: library.Method) ![]const u8 {
        const name = try std.fmt.allocPrint(l.arena, "{s}$${s}.{d}", .{ l.cf.thisName(), kind, l.made.items.len });
        var class = try library.classOf(l.arena, .{
            .name = name,
            .super = library.object,
            .fields = &.{.{ .access_flags = acc.private | acc.static | acc.final, .name = "VALUE", .descriptor = "L" ++ late_constant ++ ";", .attributes = &.{} }},
            .methods = &.{
                .{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = &.{
                    .{ .class = .{ .opcode = 0xbb, .name = late_constant } },
                    dup,
                    .{ .class = .{ .opcode = 0x13, .name = l.cf.thisName() } },
                    .{ .call = .{ .opcode = 0xb7, .class = late_constant, .name = "<init>", .descriptor = "(Ljava/lang/Class;)V" } },
                    .{ .field = .{ .opcode = 0xb3, .name = "VALUE", .descriptor = "L" ++ late_constant ++ ";" } },
                    .{ .byte = 0xb1 },
                } } },
                method,
            },
        });
        class.host = l.cf.host orelse l.cf.thisName();
        class.is_trusted = true;
        try l.made.append(l.arena, class);
        return name;
    }

    /// The class of a constant.
    fn constant(l: *Late, index: u16) error{OutOfMemory}![]const u8 {
        if (l.known.get(index)) |name| return name;
        const is = l.typeOf(index);
        var types: std.ArrayList([]const u8) = .empty;
        var ops: std.ArrayList(Op) = .empty;
        try ops.appendSlice(l.arena, &.{ value, is_linked, .{ .branch = .{ .opcode = 0x9a, .to = 0 } }, value });
        switch (l.cf.constants[index]) {
            .method_type => |at| {
                const descriptor = l.cf.utf8(at);
                try types.append(l.arena, descriptor);
                try l.pushType(&ops, descriptor);
                try ops.append(l.arena, .{ .call = .{ .opcode = 0xb6, .class = late_constant, .name = "type", .descriptor = "(" ++ method_type ++ ")V" } });
            },
            .method_handle => |handle| {
                const m: Member = .of(l.cf, switch (l.cf.constants[handle.reference]) {
                    .fieldref, .methodref, .interface_methodref => |ref| ref,
                    else => unreachable, // The reader has seen to it.
                });
                const is_field = m.descriptor[0] != '(';
                const descriptor = if (is_field) try std.mem.concat(l.arena, u8, &.{ "()", m.descriptor }) else m.descriptor;
                try types.append(l.arena, descriptor);
                try types.append(l.arena, if (m.class_name[0] == '[') try std.fmt.allocPrint(l.arena, "(){s}", .{m.class_name}) else try std.fmt.allocPrint(l.arena, "()L{s};", .{m.class_name}));
                try pushInt(l.arena, &ops, handle.kind);
                try ops.appendSlice(l.arena, &.{ .{ .class = .{ .opcode = 0x13, .name = m.class_name } }, .{ .string = m.name } });
                try l.pushTypes(&ops, descriptor);
                try ops.append(l.arena, .{ .call = .{ .opcode = 0xb6, .class = late_constant, .name = if (handle.kind == 7) "linkSpecial" else "handle", .descriptor = "(ILjava/lang/Class;Ljava/lang/String;Ljava/lang/Class;[Ljava/lang/Class;)V" } });
            },
            else => {
                try types.append(l.arena, try std.mem.concat(l.arena, u8, &.{ "()", is }));
                try l.pushBootstrap(&ops, l.cf.constants[index].dynamic);
                try ops.appendSlice(l.arena, &.{ typeObject(is), .{ .call = .{ .opcode = 0xb6, .class = late_constant, .name = "constant", .descriptor = "(" ++ handle_type ++ "Ljava/lang/String;" ++ objects ++ "Ljava/lang/Class;)V" } } });
            },
        }
        try ops.appendSlice(l.arena, &.{ .{ .target = 0 }, value, .{ .call = .{ .opcode = 0xb6, .class = late_constant, .name = "get", .descriptor = "()Ljava/lang/Object;" } } });
        try convert(l.arena, &ops, "Ljava/lang/Object;", is, is);
        try ops.append(l.arena, .{ .byte = 0xac + kindOf(is[0]) });
        const name = try l.write("Constant", .{ .flags = acc.static, .name = constant_name, .descriptor = try std.mem.concat(l.arena, u8, &.{ "()", is }), .body = .{ .code = ops.items } });
        try l.known.put(l.arena, index, name);
        try l.calls.append(l.arena, .{ .constant = index, .class_name = name, .types = types.items });
        return name;
    }

    fn call(l: *Late, index: u16, of: classfile.DynamicRef, at: usize) !void {
        const descriptor = l.cf.utf8(l.cf.constants[of.name_and_type].name_and_type.descriptor);
        const takes = try bytecode.paramDescriptors(l.arena, descriptor);
        const gives = bytecode.resultDescriptor(descriptor);
        var ops: std.ArrayList(Op) = .empty;
        try ops.appendSlice(l.arena, &.{ value, is_linked, .{ .branch = .{ .opcode = 0x9a, .to = 0 } }, value });
        try l.pushBootstrap(&ops, of);
        try l.pushType(&ops, descriptor);
        try ops.appendSlice(l.arena, &.{
            .{ .call = .{ .opcode = 0xb6, .class = late_constant, .name = "site", .descriptor = "(" ++ handle_type ++ "Ljava/lang/String;" ++ objects ++ method_type ++ ")V" } },
            .{ .target = 0 },
            value,
            .{ .call = .{ .opcode = 0xb6, .class = late_constant, .name = "target", .descriptor = "()" ++ handle_type } },
        });
        try pushArguments(l.arena, &ops, takes, 0);
        try ops.append(l.arena, .{ .call = .{ .opcode = 0xb6, .class = method_handle, .name = "call", .descriptor = "(" ++ objects ++ ")Ljava/lang/Object;" } });
        try giveResult(l.arena, &ops, gives);
        const name = try l.write("Site", .{ .flags = acc.static, .name = method_name, .descriptor = descriptor, .body = .{ .code = ops.items } });
        try l.calls.append(l.arena, .{ .constant = index, .class_name = name, .at = at });
    }
};

/// Puts the arguments of the method into a new array.
fn pushArguments(arena: Allocator, ops: *std.ArrayList(Op), takes: []const []const u8, first: u8) !void {
    try newArray(arena, ops, takes.len, library.object);
    var slot = first;
    for (takes, 0..) |have, i| {
        try ops.append(arena, dup);
        try pushInt(arena, ops, i);
        try load(arena, ops, have[0], slot);
        slot +|= slotsOf(have[0]);
        try convert(arena, ops, have, have, "Ljava/lang/Object;");
        try ops.append(arena, .{ .byte = 0x53 }); // aastore
    }
}

fn giveResult(arena: Allocator, ops: *std.ArrayList(Op), gives: []const u8) !void {
    if (gives[0] == 'V') return ops.appendSlice(arena, &.{ .{ .byte = 0x57 }, .{ .byte = 0xb1 } }); // pop, return
    try convert(arena, ops, "Ljava/lang/Object;", gives, gives);
    try ops.append(arena, .{ .byte = 0xac + kindOf(gives[0]) });
}

const method_handle = "java/lang/invoke/MethodHandle";
const var_handle = "java/lang/invoke/VarHandle";
const method_type = "Ljava/lang/invoke/MethodType;";

/// The methods of `VarHandle` that take any arguments, in the order of
/// `VarHandle.AccessMode`.
pub const access_modes = [_][]const u8{
    "get",                       "set",                     "getVolatile",             "setVolatile",
    "getAcquire",                "setRelease",              "getOpaque",               "setOpaque",
    "compareAndSet",             "compareAndExchange",      "compareAndExchangeAcquire", "compareAndExchangeRelease",
    "weakCompareAndSetPlain",    "weakCompareAndSet",       "weakCompareAndSetAcquire", "weakCompareAndSetRelease",
    "getAndSet",                 "getAndSetAcquire",        "getAndSetRelease",        "getAndAdd",
    "getAndAddAcquire",          "getAndAddRelease",        "getAndBitwiseOr",         "getAndBitwiseOrRelease",
    "getAndBitwiseOrAcquire",    "getAndBitwiseAnd",        "getAndBitwiseAndRelease", "getAndBitwiseAndAcquire",
    "getAndBitwiseXor",          "getAndBitwiseXorRelease", "getAndBitwiseXorAcquire",
};

/// Whether the method takes any arguments, so that it has no code.
pub fn isPolymorphic(class_name: []const u8, name: []const u8) bool {
    if (std.mem.eql(u8, class_name, method_handle)) return std.mem.eql(u8, name, "invoke") or std.mem.eql(u8, name, "invokeExact");
    return std.mem.eql(u8, class_name, var_handle) and for (access_modes) |mode| {
        if (std.mem.eql(u8, name, mode)) break true;
    } else false;
}

/// A call with the types of its arguments (JVMS 2.9.3). Its method puts them
/// into an array for one that Java code can have. Null for other methods.
fn handleCall(arena: Allocator, cf: *const classfile.ClassFile, m: Member, number: usize) error{OutOfMemory}!?classfile.ClassFile {
    const has_type = "(" ++ method_type ++ "[Ljava/lang/Object;)Ljava/lang/Object;";
    var ops: std.ArrayList(Op) = .empty;
    const type_field = "TYPE";
    try ops.appendSlice(arena, &.{ aload_0, .{ .field = .{ .opcode = 0xb2, .name = type_field, .descriptor = method_type } } });
    const does: Op = if (std.mem.eql(u8, m.class_name, method_handle)) does: {
        const exact = std.mem.eql(u8, m.name, "invokeExact");
        if (!exact and !std.mem.eql(u8, m.name, "invoke")) return null;
        break :does .{ .call = .{ .opcode = 0xb6, .class = method_handle, .name = if (exact) "exact" else "plain", .descriptor = has_type } };
    } else if (std.mem.eql(u8, m.class_name, var_handle)) does: {
        const mode = for (access_modes, 0..) |name, i| {
            if (std.mem.eql(u8, m.name, name)) break i;
        } else return null;
        try pushInt(arena, &ops, mode);
        break :does .{ .call = .{ .opcode = 0xb6, .class = var_handle, .name = "access", .descriptor = "(" ++ method_type ++ "I[Ljava/lang/Object;)Ljava/lang/Object;" } };
    } else return null;
    const takes = try bytecode.paramDescriptors(arena, m.descriptor);
    const gives = bytecode.resultDescriptor(m.descriptor);
    if (width(takes) > 254) return null;

    try pushArguments(arena, &ops, takes, 1);
    try ops.append(arena, does);
    try giveResult(arena, &ops, gives);

    var start: std.ArrayList(Op) = .empty;
    try start.append(arena, typeObject(gives));
    try newArray(arena, &start, takes.len, library.class);
    for (takes, 0..) |have, i| {
        try start.append(arena, dup);
        try pushInt(arena, &start, i);
        try start.appendSlice(arena, &.{ typeObject(have), .{ .byte = 0x53 } });
    }
    try start.appendSlice(arena, &.{
        .{ .call = .{ .opcode = 0xb8, .class = method_type[1 .. method_type.len - 1], .name = "methodType", .descriptor = "(Ljava/lang/Class;[Ljava/lang/Class;)" ++ method_type } },
        .{ .field = .{ .opcode = 0xb3, .name = type_field, .descriptor = method_type } },
        .{ .byte = 0xb1 },
    });
    const own = cf.thisName();
    var out = try library.classOf(arena, .{
        .name = try std.fmt.allocPrint(arena, "{s}$$Handle.{d}", .{ own, number }),
        .flags = acc.super | acc.final | acc.synthetic,
        .max_stack = 9,
        .fields = &.{.{ .access_flags = acc.private | acc.static | acc.final, .name = type_field, .descriptor = method_type, .attributes = &.{} }},
        .methods = &.{
            .{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = start.items } },
            .{ .flags = acc.static, .name = method_name, .descriptor = try std.fmt.allocPrint(arena, "(L{s};{s}", .{ m.class_name, m.descriptor[1..] }), .body = .{ .code = ops.items } },
        },
    });
    out.host = own;
    out.is_trusted = true;
    return out;
}

/// The object of `Class` for this descriptor.
fn typeObject(of: []const u8) Op {
    return if (of[0] == 'V' or isPrimitive(of))
        .{ .field = .{ .opcode = 0xb2, .class = if (of[0] == 'V') "java/lang/Void" else library.boxOf(of[0]), .name = "TYPE", .descriptor = "Ljava/lang/Class;" } }
    else
        .{ .class = .{ .opcode = 0x13, .name = nameOf(of) } }; // ldc_w
}

fn newArray(arena: Allocator, ops: *std.ArrayList(Op), count: usize, of: []const u8) !void {
    try pushInt(arena, ops, count);
    try ops.append(arena, .{ .class = .{ .opcode = 0xbd, .name = of } });
}

/// `bipush` or `sipush`
fn pushInt(arena: Allocator, ops: *std.ArrayList(Op), value: usize) !void {
    if (value < 128) return ops.appendSlice(arena, &.{ .{ .byte = 0x10 }, .{ .byte = @intCast(value) } });
    try ops.appendSlice(arena, &.{ .{ .byte = 0x11 }, .{ .byte = @intCast(value >> 8) }, .{ .byte = @truncate(value) } });
}

const record_bootstrap = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/TypeDescriptor;Ljava/lang/Class;Ljava/lang/String;[Ljava/lang/invoke/MethodHandle;)Ljava/lang/Object;";

/// `equals`, `hashCode` or `toString` of a record: what the method of the same
/// name in `java/lang/runtime/ObjectMethods` returns.
fn recordMethod(arena: Allocator, cf: *const classfile.ClassFile, site: Site) error{OutOfMemory}!?classfile.ClassFile {
    if (!site.calls("java/lang/runtime/ObjectMethods", "bootstrap", record_bootstrap)) return null;
    if (site.arguments.len < 2) return null;
    const of = cf.constants[site.arguments[0]];
    const names = cf.constants[site.arguments[1]];
    const own = cf.thisName();
    if (of != .class or names != .string or !std.mem.eql(u8, cf.utf8(of.class), own)) return null;
    const components = try arena.alloc(Member, site.arguments.len - 2);
    for (site.arguments[2..], components) |argument, *component| {
        const constant = cf.constants[argument];
        if (constant != .method_handle or constant.method_handle.kind != get_field) return null;
        component.* = .of(cf, cf.constants[constant.method_handle.reference].fieldref);
        if (!std.mem.eql(u8, component.class_name, own)) return null;
    }
    const ops: []const Op = if (std.mem.eql(u8, site.name, "equals"))
        try equalsOps(arena, own, components)
    else if (std.mem.eql(u8, site.name, "hashCode"))
        try hashOps(arena, components)
    else if (std.mem.eql(u8, site.name, "toString"))
        try textOps(arena, try program.simpleName(arena, cf, false), cf.utf8(names.string), components) orelse return null
    else
        return null;
    const wanted = try std.fmt.allocPrint(arena, "(L{s};{s}", .{ own, switch (site.name[0]) {
        'e' => "Ljava/lang/Object;)Z",
        'h' => ")I",
        else => ")Ljava/lang/String;",
    } });
    if (!std.mem.eql(u8, site.descriptor, wanted)) return null;
    var slots: u16 = 4;
    for (components) |component| slots += if (isWide(component.descriptor[0])) 2 else 1;
    var out = try library.classOf(arena, .{
        .name = try std.fmt.allocPrint(arena, "{s}$$.{s}", .{ own, site.name }),
        .flags = acc.super | acc.final | acc.synthetic,
        .max_stack = slots,
        .methods = &.{.{ .flags = acc.static, .name = method_name, .descriptor = site.descriptor, .body = .{ .code = ops } }},
    });
    out.host = own;
    return out;
}

pub const factory = "java/lang/invoke/LambdaMetafactory";
pub const factory_descriptor = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;";
pub const other_factory_descriptor = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;";

/// The class of the objects for a lambda or a method reference, which
/// implements an interface with a call of the method that has the code. Its
/// fields are the values that the instruction takes. Null if Java would refuse
/// the arguments, or if the object would be serializable.
fn function(arena: Allocator, cf: *const classfile.ClassFile, site: Site, number: usize) error{OutOfMemory}!?Written {
    const others = site.calls(factory, "altMetafactory", other_factory_descriptor);
    if (!others and !site.calls(factory, "metafactory", factory_descriptor)) return null;
    var left: Arguments = .{ .cf = cf, .left = site.arguments };
    const declared = left.methodType() orelse return null;
    const handle = left.next(.method_handle) orelse return null;
    const used = left.methodType() orelse return null;
    var interfaces: std.ArrayList([]const u8) = .empty;
    var descriptors: std.ArrayList([]const u8) = .empty;
    const of = bytecode.resultDescriptor(site.descriptor);
    if (of[0] != 'L' or std.mem.indexOfAny(u8, site.name, ".;[/<>") != null) return null;
    try interfaces.append(arena, nameOf(of));
    try descriptors.append(arena, declared);
    if (others) {
        const flags = left.next(.integer) orelse return null;
        const serializable = 1 << 0;
        const markers = 1 << 1;
        const bridges = 1 << 2;
        if (flags & ~@as(i32, serializable | markers | bridges) != 0) return null;
        if (flags & serializable != 0) try addOnce(arena, &interfaces, library.serializable);
        if (flags & markers != 0) for (0..left.count() orelse return null) |_| {
            try addOnce(arena, &interfaces, cf.utf8(left.next(.class) orelse return null));
        };
        if (flags & bridges != 0) for (0..left.count() orelse return null) |_| {
            try descriptors.append(arena, left.methodType() orelse return null);
        };
        for (descriptors.items, 0..) |descriptor, i| for (descriptors.items[0..i]) |before| if (std.mem.eql(u8, descriptor, before)) return null;
    }
    if (left.left.len != 0) return null;

    const body = try Body.of(arena, cf, handle) orelse return null;
    const captured = try bytecode.paramDescriptors(arena, site.descriptor);
    var fits: Fits = .{ .arena = arena };
    if (!try fits.all(body, captured, used, descriptors.items)) return null;
    // Java's limits for method handles, which need slots of their own.
    if (width(captured) > 253 or width(body.takes) > 254) return null;

    const fields = try arena.alloc(classfile.Field, captured.len);
    for (captured, fields, 1..) |descriptor, *field, i| field.* = .{
        .access_flags = acc.private | acc.final,
        .name = try std.fmt.allocPrint(arena, "arg${d}", .{i}),
        .descriptor = descriptor,
        .attributes = &.{},
    };
    const own = cf.thisName();
    const name = try std.fmt.allocPrint(arena, "{s}$$Lambda.{d}", .{ own, number });
    var methods: std.ArrayList(library.Method) = .empty;
    for (descriptors.items) |descriptor| try methods.append(arena, .{
        .name = site.name,
        .descriptor = descriptor,
        .body = .{ .code = try forward(arena, body, fields, descriptor, used) },
    });
    try construct(arena, &methods, fields, name, site.descriptor);
    const only: classfile.Field = .{ .access_flags = acc.private | acc.static | acc.final, .name = instance, .descriptor = of, .attributes = &.{} };
    var out = try library.classOf(arena, .{
        .name = name,
        .flags = acc.super | acc.final | acc.synthetic,
        .interfaces = interfaces.items,
        .fields = if (fields.len == 0) try arena.dupe(classfile.Field, &.{only}) else fields,
        .methods = methods.items,
        // An object, twice, and each value.
        .max_stack = @intCast(2 + 2 * (body.takes.len + captured.len)),
    });
    out.host = own;
    try descriptors.appendSlice(arena, &.{ used, body.method.descriptor });
    return .{ .class = out, .fits = fits.pairs.items, .types = descriptors.items };
}

fn addOnce(arena: Allocator, names: *std.ArrayList([]const u8), name: []const u8) !void {
    for (names.items) |known| if (std.mem.eql(u8, known, name)) return;
    try names.append(arena, name);
}

const instance = "LAMBDA_INSTANCE$";

/// The constants that a bootstrap method takes.
const Arguments = struct {
    cf: *const classfile.ClassFile,
    left: []const u16,

    fn next(a: *Arguments, comptime tag: std.meta.Tag(classfile.Constant)) ?@FieldType(classfile.Constant, @tagName(tag)) {
        if (a.left.len == 0 or a.cf.constants[a.left[0]] != tag) return null;
        defer a.left = a.left[1..];
        return @field(a.cf.constants[a.left[0]], @tagName(tag));
    }

    fn methodType(a: *Arguments) ?[]const u8 {
        return a.cf.utf8(a.next(.method_type) orelse return null);
    }

    fn count(a: *Arguments) ?usize {
        return std.math.cast(usize, a.next(.integer) orelse return null);
    }
};

/// The method that has the code.
const Body = struct {
    kind: u8,
    in_interface: bool,
    method: Member,
    /// With the object that it is called for.
    takes: []const []const u8,
    gives: []const u8,

    fn of(arena: Allocator, cf: *const classfile.ClassFile, handle: classfile.MethodHandle) !?Body {
        const constant = cf.constants[handle.reference];
        const in_interface = constant == .interface_methodref;
        const method: Member = switch (constant) {
            .methodref, .interface_methodref => |ref| .of(cf, ref),
            else => return null,
        };
        // Arrays have methods too, but `javac` writes a lambda for those.
        if (method.class_name[0] == '[') return null;
        const class = try std.fmt.allocPrint(arena, "L{s};", .{method.class_name});
        const params = try bytecode.paramDescriptors(arena, method.descriptor);
        const with_object = try std.mem.concat(arena, []const u8, &.{ &.{class}, params });
        const gives = bytecode.resultDescriptor(method.descriptor);
        return switch (handle.kind) {
            invoke_static => .{ .kind = invoke_static, .in_interface = in_interface, .method = method, .takes = params, .gives = gives },
            new_invoke_special => .{ .kind = new_invoke_special, .in_interface = false, .method = method, .takes = params, .gives = class },
            invoke_special => {
                // Of another class, only a class with this one above it may.
                const found = cf.findMethod(method.name, method.descriptor) orelse return null;
                if (!std.mem.eql(u8, method.class_name, cf.thisName()) or found.access_flags & acc.private == 0) return null;
                return .{ .kind = if (in_interface) invoke_interface else invoke_virtual, .in_interface = in_interface, .method = method, .takes = with_object, .gives = gives };
            },
            invoke_virtual, invoke_interface => .{ .kind = handle.kind, .in_interface = in_interface, .method = method, .takes = with_object, .gives = gives },
            else => null,
        };
    }

    fn call(body: Body) Op {
        const m = body.method;
        return if (body.kind == invoke_interface)
            .{ .interface = .{ .class = m.class_name, .name = m.name, .descriptor = m.descriptor } }
        else
            .{ .call = .{ .opcode = switch (body.kind) {
                invoke_virtual => 0xb6,
                invoke_static => 0xb8,
                else => 0xb7,
            }, .class = m.class_name, .name = m.name, .descriptor = m.descriptor, .in_interface = body.in_interface } };
    }
};

/// The conditions of `LambdaMetafactory` for its arguments.
const Fits = struct {
    arena: Allocator,
    /// Those that depend on the classes of the program.
    pairs: std.ArrayList([2][]const u8) = .empty,

    /// `used` has the types that the source gives the method of the interface,
    /// and `descriptors` those that it has in the class files.
    fn all(f: *Fits, body: Body, captured: []const []const u8, used: []const u8, descriptors: []const []const u8) !bool {
        const params = try bytecode.paramDescriptors(f.arena, used);
        const gives = bytecode.resultDescriptor(used);
        if (body.takes.len != captured.len + params.len) return false;
        for (body.takes, 0..) |want, i| {
            const have = if (i < captured.len) captured[i] else params[i - captured.len];
            if (i == 0 and (body.kind == invoke_virtual or body.kind == invoke_interface)) {
                if (!try f.isSubtype(have, want)) return false;
            } else if (i < captured.len) {
                if (!std.mem.eql(u8, have, want)) return false;
            } else if (!try f.adapts(have, want, true)) return false;
        }
        if (gives[0] != 'V' and (body.gives[0] == 'V' or !try f.adapts(body.gives, gives, false))) return false;
        for (descriptors) |descriptor| {
            const wide = try bytecode.paramDescriptors(f.arena, descriptor);
            if (wide.len != params.len) return false;
            for (params, wide) |have, want| if (!try f.isSubtype(have, want)) return false;
            const wanted = bytecode.resultDescriptor(descriptor);
            if (gives[0] == 'V' or wanted[0] == 'V') {
                if (gives[0] != wanted[0]) return false;
            } else if (!try f.adapts(gives, wanted, true)) return false;
            // Java makes a class for these that it can not run.
            if (isPrimitive(wanted)) if (unboxed(body.gives)) |of| {
                const number = of != 'Z' and of != 'C';
                if (if (wanted[0] == 'Z' or wanted[0] == 'C') number else of == 'Z' and kindOf(wanted[0]) != 0) return false;
            };
        }
        return true;
    }

    fn isSubtype(f: *Fits, have: []const u8, want: []const u8) !bool {
        if (std.mem.eql(u8, have, want)) return true;
        if (isPrimitive(have) or isPrimitive(want)) return false;
        try f.pairs.append(f.arena, .{ have, want });
        return true;
    }

    /// What a method returns may turn out to be of a subclass.
    fn adapts(f: *Fits, have: []const u8, want: []const u8, strict: bool) !bool {
        if (isPrimitive(have) and isPrimitive(want)) return widens(have[0], want[0]);
        if (isPrimitive(have)) return f.isSubtype(try boxed(f.arena, have[0]), want);
        if (isPrimitive(want)) return if (unboxed(have)) |of| widens(of, want[0]) else !strict;
        return !strict or try f.isSubtype(have, want);
    }
};

/// The code of the method with this descriptor.
fn forward(arena: Allocator, body: Body, fields: []const classfile.Field, descriptor: []const u8, used: []const u8) ![]const Op {
    var ops: std.ArrayList(Op) = .empty;
    if (body.kind == new_invoke_special) try ops.appendSlice(arena, &.{ .{ .class = .{ .opcode = 0xbb, .name = body.method.class_name } }, dup });
    for (fields) |field| try ops.appendSlice(arena, &.{ aload_0, .{ .field = .{ .opcode = 0xb4, .name = field.name, .descriptor = field.descriptor } } });
    var slot: u8 = 1;
    for (try bytecode.paramDescriptors(arena, descriptor), try bytecode.paramDescriptors(arena, used), body.takes[fields.len..]) |have, is, want| {
        try load(arena, &ops, have[0], slot);
        slot += slotsOf(have[0]);
        try convert(arena, &ops, have, is, want);
    }
    try ops.append(arena, body.call());
    const gives = bytecode.resultDescriptor(descriptor);
    if (gives[0] == 'V') {
        if (body.gives[0] != 'V') try ops.append(arena, .{ .byte = if (isWide(body.gives[0])) 0x58 else 0x57 }); // pop2 or pop
        try ops.append(arena, .{ .byte = 0xb1 });
    } else {
        try convert(arena, &ops, body.gives, gives, gives);
        try ops.append(arena, .{ .byte = 0xac + kindOf(gives[0]) });
    }
    return ops.items;
}

/// Turns the value on the stack into one for a place of another type, as Java
/// does it: a reference is first known to be what the source says. A value of
/// a primitive type is made wider, put into an object or taken out of one.
fn convert(arena: Allocator, ops: *std.ArrayList(Op), have: []const u8, is: []const u8, want: []const u8) !void {
    if (isPrimitive(have)) {
        if (isPrimitive(want)) return widen(arena, ops, have[0], want[0]);
        const of = unboxed(want) orelse have[0];
        try widen(arena, ops, have[0], of);
        const box = library.boxOf(of);
        try ops.append(arena, .{ .call = .{ .opcode = 0xb8, .class = box, .name = "valueOf", .descriptor = try std.fmt.allocPrint(arena, "({c})L{s};", .{ of, box }) } });
        return cast(arena, ops, try boxed(arena, of), want);
    }
    const known = if (isPrimitive(is)) have else is;
    try cast(arena, ops, have, known);
    if (!isPrimitive(want)) return cast(arena, ops, known, want);
    const to = want[0];
    // Only a number can become another type on the way out.
    const from = if (unboxed(known)) |of| of else if (to == 'C' or to == 'Z') to else null;
    const box = if (from) |of| library.boxOf(of) else "java/lang/Number";
    if (unboxed(known) == null) try cast(arena, ops, known, try std.fmt.allocPrint(arena, "L{s};", .{box}));
    const out = if (from == 'C' or from == 'Z') from.? else to;
    try ops.append(arena, .{ .call = .{
        .opcode = 0xb6,
        .class = box,
        .name = try std.fmt.allocPrint(arena, "{s}Value", .{library.primitiveType(out)[1..]}),
        .descriptor = try std.fmt.allocPrint(arena, "(){c}", .{out}),
    } });
    try widen(arena, ops, out, to);
}

fn cast(arena: Allocator, ops: *std.ArrayList(Op), have: []const u8, want: []const u8) !void {
    if (std.mem.eql(u8, have, want) or std.mem.eql(u8, want, "Ljava/lang/Object;")) return;
    try ops.append(arena, .{ .class = .{ .opcode = 0xc0, .name = nameOf(want) } });
}

/// The constructor and what the instruction calls. Without fields there is one
/// object, which the instruction returns each time.
fn construct(arena: Allocator, methods: *std.ArrayList(library.Method), fields: []const classfile.Field, name: []const u8, descriptor: []const u8) !void {
    var init: std.ArrayList(Op) = .empty;
    var made: std.ArrayList(Op) = .empty;
    try init.appendSlice(arena, &.{ aload_0, .{ .call = .{ .opcode = 0xb7, .class = library.object, .name = "<init>", .descriptor = "()V" } } });
    try made.appendSlice(arena, &.{ .{ .class = .{ .opcode = 0xbb, .name = name } }, dup });
    var slot: u8 = 0;
    for (fields) |field| {
        try init.append(arena, aload_0);
        try load(arena, &init, field.descriptor[0], slot + 1);
        try init.append(arena, .{ .field = .{ .opcode = 0xb5, .name = field.name, .descriptor = field.descriptor } });
        try load(arena, &made, field.descriptor[0], slot);
        slot += slotsOf(field.descriptor[0]);
    }
    try init.append(arena, .{ .byte = 0xb1 });
    const takes = try std.mem.concat(arena, u8, &.{ descriptor[0 .. std.mem.indexOfScalar(u8, descriptor, ')').? + 1], "V" });
    try made.append(arena, .{ .call = .{ .opcode = 0xb7, .name = "<init>", .descriptor = takes } });
    try methods.append(arena, .{ .flags = acc.private, .name = "<init>", .descriptor = takes, .body = .{ .code = init.items } });
    const areturn: Op = .{ .byte = 0xb0 };
    if (fields.len != 0) {
        try made.append(arena, areturn);
        return methods.append(arena, .{ .flags = acc.static, .name = method_name, .descriptor = descriptor, .body = .{ .code = made.items } });
    }
    const of = bytecode.resultDescriptor(descriptor);
    try made.appendSlice(arena, &.{ .{ .field = .{ .opcode = 0xb3, .name = instance, .descriptor = of } }, .{ .byte = 0xb1 } });
    try methods.append(arena, .{ .flags = acc.static, .name = "<clinit>", .descriptor = "()V", .body = .{ .code = made.items } });
    const get: Op = .{ .field = .{ .opcode = 0xb2, .name = instance, .descriptor = of } };
    try methods.append(arena, .{ .flags = acc.static, .name = method_name, .descriptor = descriptor, .body = .{ .code = try arena.dupe(Op, &.{ get, areturn }) } });
}

fn load(arena: Allocator, ops: *std.ArrayList(Op), of: u8, slot: u8) !void {
    try ops.appendSlice(arena, &.{ .{ .byte = 0x15 + kindOf(of) }, .{ .byte = slot } });
}

/// `int`, `long`, `float`, `double` or a reference, in the order of opcodes.
fn kindOf(of: u8) u8 {
    return switch (of) {
        'J' => 1,
        'F' => 2,
        'D' => 3,
        'L', '[' => 4,
        else => 0,
    };
}

fn width(descriptors: []const []const u8) usize {
    var count: usize = 0;
    for (descriptors) |descriptor| count += slotsOf(descriptor[0]);
    return count;
}

fn slotsOf(of: u8) u8 {
    return if (isWide(of)) 2 else 1;
}

fn isPrimitive(descriptor: []const u8) bool {
    return kindOf(descriptor[0]) != 4;
}

/// Whether a value becomes one of the other type without a cast (JLS 5.1.2).
fn widens(have: u8, want: u8) bool {
    if (have == want) return true;
    return switch (want) {
        'S' => have == 'B',
        'I' => have == 'B' or have == 'S' or have == 'C',
        'J' => have == 'I' or widens(have, 'I'),
        'F' => have == 'J' or widens(have, 'J'),
        'D' => have == 'F' or widens(have, 'F'),
        else => false,
    };
}

fn widen(arena: Allocator, ops: *std.ArrayList(Op), have: u8, want: u8) !void {
    const from = kindOf(have);
    const to = kindOf(want);
    if (from == to) return;
    // i2l, i2f and i2d, then l2f and l2d, then f2d
    const opcode: u8 = switch (from) {
        0 => 0x85 + to - 1,
        1 => 0x89 + to - 2,
        else => 0x8d,
    };
    try ops.append(arena, .{ .byte = opcode });
}

fn boxed(arena: Allocator, of: u8) ![]const u8 {
    return std.fmt.allocPrint(arena, "L{s};", .{library.boxOf(of)});
}

fn unboxed(descriptor: []const u8) ?u8 {
    for ("ZBCSIJFD") |of| if (descriptor[0] == 'L' and std.mem.eql(u8, nameOf(descriptor), library.boxOf(of))) return of;
    return null;
}

/// The class that a descriptor of a reference names.
fn nameOf(descriptor: []const u8) []const u8 {
    return if (descriptor[0] == 'L') descriptor[1 .. descriptor.len - 1] else descriptor;
}

/// Java compares the last component first.
fn equalsOps(arena: Allocator, own: []const u8, components: []const Member) ![]const Op {
    var ops: std.ArrayList(Op) = .empty;
    const different = 0;
    const other = 1;
    try ops.appendSlice(arena, &.{
        aload_0,  aload_1, .{ .branch = .{ .opcode = 0xa6, .to = other } }, // if_acmpne
        iconst_1, ireturn, .{ .target = other },
        aload_1, .{ .class = .{ .opcode = 0xc1, .name = own } }, // instanceof
        .{ .branch = .{ .opcode = 0x99, .to = different } }, // ifeq
    });
    var left = std.mem.reverseIterator(components);
    while (left.next()) |component| {
        const of = component.descriptor;
        const primitive = of[0] != 'L' and of[0] != '[';
        const get = component.get();
        try ops.appendSlice(arena, &.{ aload_0, get, aload_1, .{ .class = .{ .opcode = 0xc0, .name = own } }, get });
        switch (of[0]) {
            'J' => try ops.append(arena, .{ .byte = 0x94 }), // lcmp
            'F', 'D' => try ops.append(arena, .{ .call = .{ .opcode = 0xb8, .class = library.boxOf(of[0]), .name = "compare", .descriptor = if (of[0] == 'F') "(FF)I" else "(DD)I" } }),
            'L', '[' => try ops.append(arena, .{ .call = .{ .opcode = 0xb8, .class = "java/util/Objects", .name = "equals", .descriptor = "(Ljava/lang/Object;Ljava/lang/Object;)Z" } }),
            else => {},
        }
        // if_icmpne, ifne or ifeq
        const opcode: u8 = if (!primitive) 0x99 else if (isWide(of[0]) or of[0] == 'F') 0x9a else 0xa0;
        try ops.append(arena, .{ .branch = .{ .opcode = opcode, .to = different } });
    }
    try ops.appendSlice(arena, &.{ iconst_1, ireturn, .{ .target = different }, iconst_0, ireturn });
    return ops.items;
}

fn hashOps(arena: Allocator, components: []const Member) ![]const Op {
    var ops: std.ArrayList(Op) = .empty;
    try ops.append(arena, iconst_0);
    for (components) |component| {
        const of = component.descriptor;
        // bipush 31, imul
        try ops.appendSlice(arena, &.{ .{ .byte = 0x10 }, .{ .byte = 31 }, .{ .byte = 0x68 }, aload_0, component.get() });
        try ops.append(arena, .{ .call = if (of[0] == 'L' or of[0] == '[')
            .{ .opcode = 0xb8, .class = "java/util/Objects", .name = "hashCode", .descriptor = "(Ljava/lang/Object;)I" }
        else
            .{ .opcode = 0xb8, .class = library.boxOf(of[0]), .name = "hashCode", .descriptor = try std.fmt.allocPrint(arena, "({s})I", .{of}) } });
        try ops.append(arena, .{ .byte = 0x60 }); // iadd
    }
    try ops.append(arena, ireturn);
    return ops.items;
}

/// Null if the names do not fit the components, or if Java or the instruction
/// for `+` would not take them as they are.
fn textOps(arena: Allocator, simple_name: []const u8, names: []const u8, components: []const Member) !?[]const Op {
    var ops: std.ArrayList(Op) = .empty;
    var recipe: std.ArrayList(u8) = .empty;
    var takes: std.ArrayList(u8) = .empty;
    if (std.mem.indexOfAny(u8, names, special) != null or std.mem.indexOfAny(u8, simple_name, special) != null) return null;
    try recipe.print(arena, "{s}[", .{simple_name});
    try takes.append(arena, '(');
    var left = std.mem.splitScalar(u8, names, ';');
    var slots: usize = 0;
    for (components, 0..) |component, i| {
        // One instruction takes no more than 200.
        if (slots > 190) {
            try ops.append(arena, .{ .text = .{ .recipe = try arena.dupe(u8, recipe.items), .takes = try arena.dupe(u8, takes.items) } });
            recipe.clearRetainingCapacity();
            takes.clearRetainingCapacity();
            try recipe.append(arena, 1);
            try takes.appendSlice(arena, "(" ++ text_type);
            slots = 1;
        }
        const name = left.next() orelse return null;
        if (name.len == 0) return null;
        try recipe.print(arena, "{s}{s}=\x01", .{ if (i == 0) "" else ", ", name });
        try ops.appendSlice(arena, &.{ aload_0, component.get() });
        const of = component.descriptor;
        if (of[0] == 'L' or of[0] == '[') {
            try ops.append(arena, .{ .call = .{ .opcode = 0xb8, .class = library.string, .name = "valueOf", .descriptor = "(Ljava/lang/Object;)" ++ text_type } });
            try takes.appendSlice(arena, text_type);
        } else try takes.appendSlice(arena, of);
        slots += if (isWide(of[0])) 2 else 1;
    }
    if (components.len == 0) {
        if (names.len != 0) return null;
    } else if (left.next() != null) return null;
    try recipe.append(arena, ']');
    try ops.appendSlice(arena, &.{ .{ .text = .{ .recipe = recipe.items, .takes = takes.items } }, .{ .byte = 0xb0 } }); // areturn
    return ops.items;
}

/// Java formats the text, and the other two stand for values in a recipe.
const special = "%\x01\x02";
const text_type = "L" ++ library.string ++ ";";

fn isWide(of: u8) bool {
    return of == 'J' or of == 'D';
}

const aload_0: Op = .{ .byte = 0x2a };
const aload_1: Op = .{ .byte = 0x2b };
const dup: Op = .{ .byte = 0x59 };
const iconst_0: Op = .{ .byte = 0x03 };
const iconst_1: Op = .{ .byte = 0x04 };
const ireturn: Op = .{ .byte = 0xac };

const TestRecord = struct {
    name: []const u8 = "toString",
    descriptor: []const u8 = "(LPoint;)Ljava/lang/String;",
    factory: []const u8 = "java/lang/runtime/ObjectMethods",
    factory_kind: u8 = invoke_static,
    of: []const u8 = "Point",
    names: []const u8 = "x;y",
    getter_kind: u8 = get_field,
    getter_class: []const u8 = "Point",
    arguments: []const u16 = &.{ 18, 20, 27, 27 },
};

fn testRecord(arena: Allocator, comptime with: TestRecord) !?classfile.ClassFile {
    var cf = try library.classOf(arena, .{ .name = "Point" });
    cf.this_class = 2;
    cf.constants = &.{
        .unused,
        .{ .utf8 = "Point" },
        .{ .class = 1 },
        .{ .utf8 = with.factory },
        .{ .class = 3 },
        .{ .utf8 = "bootstrap" },
        .{ .utf8 = record_bootstrap },
        .{ .name_and_type = .{ .name = 5, .descriptor = 6 } },
        .{ .methodref = .{ .class = 4, .name_and_type = 7 } },
        .{ .method_handle = .{ .kind = with.factory_kind, .reference = 8 } },
        .{ .utf8 = with.name },
        .{ .utf8 = with.descriptor },
        .{ .name_and_type = .{ .name = 10, .descriptor = 11 } },
        .{ .invoke_dynamic = .{ .bootstrap = 0, .name_and_type = 12 } },
        .unused,
        .unused,
        .unused,
        .{ .utf8 = with.of },
        .{ .class = 17 },
        .{ .utf8 = with.names },
        .{ .string = 19 },
        .{ .utf8 = with.getter_class },
        .{ .class = 21 },
        .{ .utf8 = "field" },
        .{ .utf8 = "J" },
        .{ .name_and_type = .{ .name = 23, .descriptor = 24 } },
        .{ .fieldref = .{ .class = 22, .name_and_type = 25 } },
        .{ .method_handle = .{ .kind = with.getter_kind, .reference = 26 } },
    };
    cf.bootstrap_methods = &.{.{ .method_ref = 9, .arguments = with.arguments }};
    const made = try classes(arena, &cf);
    try std.testing.expectEqual(made.len, cf.calls.len);
    if (made.len == 0) return null;
    try std.testing.expectEqual(@as(u16, 13), cf.calls[0].constant);
    try std.testing.expectEqualStrings(made[0].thisName(), cf.calls[0].class_name);
    return made[0];
}

test "the methods of a record" {
    var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    const equals: TestRecord = .{ .name = "equals", .descriptor = "(LPoint;Ljava/lang/Object;)Z" };
    inline for (.{ TestRecord{}, equals, TestRecord{ .name = "hashCode", .descriptor = "(LPoint;)I" } }) |with| {
        const made = (try testRecord(a, with)).?;
        try std.testing.expectEqualStrings("Point$$." ++ with.name, made.thisName());
        try std.testing.expectEqualStrings("Point", made.host.?);
        try std.testing.expectEqualStrings(with.descriptor, made.methods[0].descriptor);
    }
    // The names count only for the text.
    try std.testing.expect(try testRecord(a, .{ .name = "hashCode", .descriptor = "(LPoint;)I", .names = "" }) != null);
    inline for (.{
        TestRecord{ .factory = "Point" },
        TestRecord{ .factory_kind = 8 },
        TestRecord{ .name = "toText" },
        TestRecord{ .descriptor = "(LPoint;)I" },
        TestRecord{ .descriptor = "(Ljava/lang/Record;)Ljava/lang/String;" },
        TestRecord{ .of = "Other" },
        TestRecord{ .getter_kind = 2 },
        TestRecord{ .getter_class = "Other" },
        TestRecord{ .names = "x" },
        TestRecord{ .names = "x;y;z" },
        TestRecord{ .names = "x;" },
        TestRecord{ .names = "x;%" },
        TestRecord{ .names = "x;\x01" },
        TestRecord{ .names = "x", .arguments = &.{ 18, 20 } },
        TestRecord{ .arguments = &.{18} },
        TestRecord{ .arguments = &.{ 20, 20 } },
        TestRecord{ .arguments = &.{ 18, 18 } },
        TestRecord{ .arguments = &.{ 18, 20, 18, 27 } },
    }) |with| try std.testing.expect(try testRecord(a, with) == null);
}

const TestArgument = union(enum) {
    ty: []const u8,
    int: i32,
    class: []const u8,
    handle: struct { kind: u8, class: []const u8 = "Main", name: []const u8 = "code", descriptor: []const u8, in_interface: bool = false },
};

const TestFunction = struct {
    name: []const u8 = "run",
    descriptor: []const u8 = "()LRun;",
    factory: []const u8 = factory,
    method: []const u8 = "metafactory",
    takes: []const u8 = factory_descriptor,
    arguments: []const TestArgument,
};

fn testFunction(arena: Allocator, with: TestFunction) !?Written {
    var constants: std.ArrayList(classfile.Constant) = .empty;
    const add = struct {
        arena: Allocator,
        to: *std.ArrayList(classfile.Constant),

        fn one(a: @This(), constant: classfile.Constant) !u16 {
            try a.to.append(a.arena, constant);
            return @intCast(a.to.items.len - 1);
        }

        fn class(a: @This(), name: []const u8) !u16 {
            return a.one(.{ .class = try a.one(.{ .utf8 = name }) });
        }

        fn named(a: @This(), name: []const u8, descriptor: []const u8) !u16 {
            return a.one(.{ .name_and_type = .{ .name = try a.one(.{ .utf8 = name }), .descriptor = try a.one(.{ .utf8 = descriptor }) } });
        }

        fn handle(a: @This(), it: @FieldType(TestArgument, "handle")) !u16 {
            const ref: classfile.MemberRef = .{ .class = try a.class(it.class), .name_and_type = try a.named(it.name, it.descriptor) };
            const reference = try a.one(if (it.in_interface) .{ .interface_methodref = ref } else .{ .methodref = ref });
            return a.one(.{ .method_handle = .{ .kind = it.kind, .reference = reference } });
        }
    }{ .arena = arena, .to = &constants };
    var cf = try library.classOf(arena, .{ .name = "Main", .methods = &.{
        .{ .flags = acc.private, .name = "own", .descriptor = "()V", .body = .{ .code = &.{.{ .byte = 0xb1 }} } },
        .{ .name = "open", .descriptor = "()V", .body = .{ .code = &.{.{ .byte = 0xb1 }} } },
    } });
    // Its own constants stay where they are.
    try constants.appendSlice(arena, cf.constants);
    const method = try add.handle(.{ .kind = invoke_static, .class = with.factory, .name = with.method, .descriptor = with.takes });
    var arguments: std.ArrayList(u16) = .empty;
    for (with.arguments) |argument| try arguments.append(arena, switch (argument) {
        .ty => |descriptor| try add.one(.{ .method_type = try add.one(.{ .utf8 = descriptor }) }),
        .int => |value| try add.one(.{ .integer = value }),
        .class => |name| try add.class(name),
        .handle => |it| try add.handle(it),
    });
    _ = try add.one(.{ .invoke_dynamic = .{ .bootstrap = 0, .name_and_type = try add.named(with.name, with.descriptor) } });
    cf.constants = constants.items;
    cf.bootstrap_methods = &.{.{ .method_ref = method, .arguments = arguments.items }};
    const made = try classes(arena, &cf);
    return if (made.len == 0) null else .{ .class = made[0], .fits = cf.calls[0].fits };
}

test "the class of a lambda" {
    var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    const none: TestArgument = comptime .{ .ty = "()V" };
    const code: TestArgument = comptime .{ .handle = .{ .kind = invoke_static, .descriptor = "()V" } };
    const plain: []const TestArgument = comptime &.{ none, code, none };
    const many: [127]u8 = @splat('J');
    const ints: [253]u8 = @splat('I');

    const once = (try testFunction(a, .{ .arguments = plain })).?.class;
    try std.testing.expectEqualStrings("Main$$Lambda.0", once.thisName());
    try std.testing.expectEqualStrings("Main", once.host.?);
    try std.testing.expectEqualStrings(instance, once.fields[0].name);
    const holds = (try testFunction(a, .{ .descriptor = "(IJ)LRun;", .arguments = &.{ none, .{ .handle = .{ .kind = invoke_static, .descriptor = "(IJ)V" } }, none } })).?.class;
    try std.testing.expectEqual(2, holds.fields.len);

    const other: TestFunction = .{ .method = "altMetafactory", .takes = other_factory_descriptor, .arguments = plain ++ .{TestArgument{ .int = 0 }} };
    try std.testing.expect(try testFunction(a, other) != null);
    // An interface that is there already is not named twice.
    var marked = other;
    marked.arguments = plain ++ .{ TestArgument{ .int = 2 }, TestArgument{ .int = 3 }, TestArgument{ .class = "Run" }, TestArgument{ .class = "Mark" }, TestArgument{ .class = "Mark" } };
    try std.testing.expectEqual(2, (try testFunction(a, marked)).?.class.interfaces.len);
    // One that is Serializable, by the flag, a marker or both.
    var kept = other;
    for ([_][]const TestArgument{
        plain ++ .{TestArgument{ .int = 1 }},
        plain ++ .{ TestArgument{ .int = 2 }, TestArgument{ .int = 1 }, TestArgument{ .class = library.serializable } },
        plain ++ .{ TestArgument{ .int = 3 }, TestArgument{ .int = 1 }, TestArgument{ .class = library.serializable } },
    }) |arguments| {
        kept.arguments = arguments;
        const class = (try testFunction(a, kept)).?.class;
        try std.testing.expectEqual(2, class.interfaces.len);
        try std.testing.expectEqualStrings(library.serializable, class.className(class.interfaces[1]));
    }
    for ([_][]const TestArgument{
        plain,
        // A flag that Java does not know.
        plain ++ .{TestArgument{ .int = 8 }},
        plain ++ .{ TestArgument{ .int = 0 }, TestArgument{ .int = 0 } },
        plain ++ .{TestArgument{ .int = 2 }},
        plain ++ .{ TestArgument{ .int = 2 }, TestArgument{ .int = -1 } },
        plain ++ .{ TestArgument{ .int = 2 }, TestArgument{ .int = 1 } },
        plain ++ .{ TestArgument{ .int = 2 }, TestArgument{ .int = 1 }, none },
        plain ++ .{ TestArgument{ .int = 4 }, TestArgument{ .int = 1 } },
        plain ++ .{ TestArgument{ .int = 4 }, TestArgument{ .int = 1 }, TestArgument{ .class = "Run" } },
        // The same method twice, and one with an argument more.
        plain ++ .{ TestArgument{ .int = 4 }, TestArgument{ .int = 1 }, none },
        plain ++ .{ TestArgument{ .int = 4 }, TestArgument{ .int = 1 }, TestArgument{ .ty = "(I)V" } },
    }) |arguments| {
        var with = other;
        with.arguments = arguments;
        try std.testing.expect(try testFunction(a, with) == null);
    }

    for ([_]TestFunction{
        .{ .factory = "Main", .arguments = plain },
        .{ .method = "factory", .arguments = plain },
        .{ .takes = other_factory_descriptor, .arguments = plain },
        .{ .name = "<init>", .arguments = plain },
        .{ .name = "a.b", .arguments = plain },
        .{ .descriptor = "()I", .arguments = plain },
        .{ .descriptor = "()[LRun;", .arguments = plain },
        .{ .descriptor = "()V", .arguments = plain },
        .{ .descriptor = "(I)LRun;", .arguments = plain },
        .{ .arguments = plain[0..2] },
        .{ .arguments = plain ++ .{none} },
        .{ .arguments = &.{ code, code, none } },
        .{ .arguments = &.{ none, none, none } },
        .{ .arguments = &.{ .{ .ty = "(I)V" }, code, none } },
        .{ .arguments = &.{ none, code, .{ .ty = "(I)V" } } },
        // The method gives nothing, or the interface alone does.
        .{ .arguments = &.{ .{ .ty = "()I" }, code, .{ .ty = "()I" } } },
        .{ .arguments = &.{ .{ .ty = "()I" }, code, none } },
        .{ .arguments = &.{ none, .{ .handle = .{ .kind = invoke_static, .descriptor = "()I" } }, .{ .ty = "()I" } } },
        // The value of a field.
        .{ .arguments = &.{ none, .{ .handle = .{ .kind = get_field, .descriptor = "()V" } }, none } },
        .{ .descriptor = "([I)LRun;", .arguments = &.{ none, .{ .handle = .{ .kind = invoke_virtual, .class = "[I", .descriptor = "()V" } }, none } },
        // Not private, of another class, or not there.
        .{ .descriptor = "(LMain;)LRun;", .arguments = &.{ none, .{ .handle = .{ .kind = invoke_special, .descriptor = "()V" } }, none } },
        .{ .descriptor = "(LMain;)LRun;", .arguments = &.{ none, .{ .handle = .{ .kind = invoke_special, .name = "open", .descriptor = "()V" } }, none } },
        .{ .descriptor = "(LOther;)LRun;", .arguments = &.{ none, .{ .handle = .{ .kind = invoke_special, .class = "Other", .name = "own", .descriptor = "()V" } }, none } },
        // An int is no Main, and what the instruction gives stays as it is.
        .{ .descriptor = "(I)LRun;", .arguments = &.{ none, .{ .handle = .{ .kind = invoke_virtual, .descriptor = "()V" } }, none } },
        .{ .descriptor = "(I)LRun;", .arguments = &.{ none, .{ .handle = .{ .kind = invoke_static, .descriptor = "(J)V" } }, none } },
        .{ .descriptor = "(" ++ many ++ ")LRun;", .arguments = &.{ none, .{ .handle = .{ .kind = invoke_static, .descriptor = "(" ++ many ++ ")V" } }, none } },
        // More than a method handle takes.
        .{ .descriptor = "(" ++ ints ++ ")LRun;", .arguments = &.{ .{ .ty = "(II)V" }, .{ .handle = .{ .kind = invoke_static, .descriptor = "(" ++ ints ++ "II)V" } }, .{ .ty = "(II)V" } } },
    }) |with| try std.testing.expect(try testFunction(a, with) == null);
    try std.testing.expect(try testFunction(a, .{ .descriptor = "(" ++ ints ++ ")LRun;", .arguments = &.{ .{ .ty = "(I)V" }, .{ .handle = .{ .kind = invoke_static, .descriptor = "(" ++ ints ++ "I)V" } }, .{ .ty = "(I)V" } } }) != null);

    const own = (try testFunction(a, .{ .descriptor = "(LMain;)LRun;", .arguments = &.{ none, .{ .handle = .{ .kind = invoke_special, .name = "own", .descriptor = "()V" } }, none } })).?;
    try std.testing.expectEqual(1, own.class.fields.len);
    try std.testing.expectEqual(0, own.fits.len);
}

test "the types that LambdaMetafactory converts" {
    var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    // The types of the interface, of the source and of the method, and which
    // types need to be subtypes of which. Null if Java refuses it.
    for ([_]struct { []const u8, []const u8, []const u8, ?[]const []const u8 }{
        .{ "(I)V", "(I)V", "(J)V", &.{} },
        .{ "(J)V", "(J)V", "(I)V", null },
        .{ "(Ljava/lang/Object;)V", "(Ljava/lang/Integer;)V", "(J)V", &.{"Ljava/lang/Integer;<Ljava/lang/Object;"} },
        .{ "(Ljava/lang/Object;)V", "(Ljava/lang/Long;)V", "(I)V", null },
        // What an argument is has to be known, and a result can be asked.
        .{ "(Ljava/lang/Object;)V", "(Ljava/lang/Object;)V", "(I)V", null },
        .{ "()I", "()I", "()Ljava/lang/Object;", &.{} },
        .{ "()I", "()Ljava/lang/Object;", "()Ljava/lang/Integer;", null },
        .{ "(I)V", "(I)V", "(Ljava/lang/Number;)V", &.{"Ljava/lang/Integer;<Ljava/lang/Number;"} },
        .{ "()LTop;", "()LRight;", "()LLeft;", &.{"LRight;<LTop;"} },
        .{ "(LTop;)V", "(LLeft;)V", "(LRight;)V", &.{ "LLeft;<LRight;", "LLeft;<LTop;" } },
        // Java links these and then can not run them.
        .{ "()J", "()Ljava/lang/Long;", "()Ljava/lang/Boolean;", null },
        .{ "()Z", "()Ljava/lang/Boolean;", "()Ljava/lang/Integer;", null },
        .{ "()C", "()Ljava/lang/Character;", "()Ljava/lang/Integer;", null },
        .{ "()I", "()Ljava/lang/Integer;", "()Ljava/lang/Boolean;", &.{} },
        .{ "()I", "()I", "()V", null },
        .{ "()V", "()V", "()I", &.{} },
    }) |case| {
        const descriptor, const used, const body, const wanted = case;
        const with: TestFunction = .{ .arguments = &.{ .{ .ty = descriptor }, .{ .handle = .{ .kind = invoke_static, .descriptor = body } }, .{ .ty = used } } };
        errdefer std.debug.print("{s} {s} {s}\n", .{ descriptor, used, body });
        const made = try testFunction(a, with) orelse {
            try std.testing.expect(wanted == null);
            continue;
        };
        try std.testing.expectEqual((wanted orelse return error.TestUnexpectedResult).len, made.fits.len);
        for (made.fits, wanted.?) |pair, text| try std.testing.expectEqualStrings(text, try std.fmt.allocPrint(a, "{s}<{s}", .{ pair[0], pair[1] }));
    }
    // The object that the method is called for.
    const receiver = (try testFunction(a, .{ .descriptor = "(LLeft;)LRun;", .arguments = &.{ .{ .ty = "()V" }, .{ .handle = .{ .kind = invoke_virtual, .class = "Top", .descriptor = "()V" } }, .{ .ty = "()V" } } })).?;
    try std.testing.expectEqualStrings("LLeft;", receiver.fits[0][0]);
    try std.testing.expectEqualStrings("LTop;", receiver.fits[0][1]);
}
