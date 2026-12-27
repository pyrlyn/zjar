//! Writes a class for each `invokedynamic` instruction whose bootstrap method
//! zjar knows, except for `+`, which bytecode.zig reads itself. The instruction
//! becomes a call of a static method of that class. The JVM makes such classes
//! while the program runs.

const std = @import("std");
const Allocator = std.mem.Allocator;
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
    for (cf.constants, 0..) |constant, index| {
        if (constant != .invoke_dynamic) continue;
        const site = Site.of(cf, constant.invoke_dynamic) orelse continue;
        const written = try recordMethod(arena, cf, site) orelse continue;
        try calls.append(arena, .{ .constant = @intCast(index), .class_name = written.thisName() });
        try made.append(arena, written);
    }
    cf.calls = calls.items;
    return made.items;
}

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

    fn calls(site: Site, class_name: []const u8, name: []const u8, descriptor: []const u8) bool {
        return std.mem.eql(u8, site.bootstrap_class, class_name) and std.mem.eql(u8, site.bootstrap_name, name) and
            std.mem.eql(u8, site.bootstrap_descriptor, descriptor);
    }
};

const get_field = 1;
const invoke_static = 6;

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
        try textOps(arena, try program.simpleName(arena, cf), cf.utf8(names.string), components) orelse return null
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
