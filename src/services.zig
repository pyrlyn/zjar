//! Finds what the program has for `java.util.ServiceLoader`: the files in
//! `META-INF/services` and what modules provide. The JVM reads them while the
//! program runs. Here each service whose class the program has gets a class
//! with a method that makes its providers.

const std = @import("std");
const Allocator = std.mem.Allocator;
const classfile = @import("classfile.zig");
const classpath = @import("classpath.zig");
const library = @import("library.zig");
const modules = @import("modules.zig");
const acc = classfile.acc;
const Op = library.Op;

pub const loader = "java/util/ServiceLoader";
/// Its method `find` has the services of the program. In the library it finds
/// nothing.
pub const table = "java/util/ServiceTable";
pub const find = "find";
/// The service, the number of the provider, and what the method returns: the
/// class of the provider, a provider that it makes, or the text of the method
/// that makes one. Null if there is no provider with this number.
pub const descriptor = "(Ljava/lang/Class;II)Ljava/lang/Object;";

pub const directory = "META-INF/services/";

/// A class that the program names as a provider.
pub const Named = struct {
    name: []const u8,
    /// Whether a module provides it, and not a file.
    by_module: bool = false,
};

pub const Provider = struct {
    /// The class of the object, or what the method `provider` returns.
    type: []const u8,
    make: union(enum) {
        constructor: []const u8,
        /// `public static provider()`, with the text that Java has for it.
        method: struct { class: []const u8, descriptor: []const u8, in_interface: bool, text: []const u8 },
        /// An instance of this class with this message, or without.
        throw: struct { class: []const u8, message: ?[]const u8 = null },
    },
};

/// What asking for a provider gives.
pub const Found = union(enum) {
    provider: Provider,
    /// The message of an error, after the name of the service.
    wrong: []const u8,
    /// The class with this name has no public constructor without parameters.
    no_constructor: []const u8,

    /// After the check of the number.
    fn ops(found: Found, arena: Allocator) ![]const Op {
        const failure = "Ljava/util/ServiceConfigurationError;";
        const it = switch (found) {
            .wrong => |text| return arena.dupe(Op, &.{ aload_0, .{ .string = text }, call(loader, "failure", "(Ljava/lang/Class;Ljava/lang/String;)" ++ failure), athrow }),
            .no_constructor => |name| return arena.dupe(Op, &.{ aload_0, .{ .string = name }, call(loader, "noConstructor", "(Ljava/lang/Class;Ljava/lang/String;)" ++ failure), athrow }),
            .provider => |it| it,
        };
        var out: std.ArrayList(Op) = .empty;
        try out.appendSlice(arena, &.{
            iload_2,          branch(ifne, 1), .{ .class = .{ .opcode = ldc_w, .name = it.type } }, areturn,
            .{ .target = 1 }, iload_2,         iconst_1,                                            branch(if_icmpne, 2),
        });
        switch (it.make) {
            .constructor => |name| try out.appendSlice(arena, &.{ .{ .class = .{ .opcode = new, .name = name } }, dup, constructor(name, "()V"), areturn }),
            .method => |m| try out.appendSlice(arena, &.{ .{ .call = .{ .opcode = invokestatic, .class = m.class, .name = "provider", .descriptor = m.descriptor, .in_interface = m.in_interface } }, areturn }),
            .throw => |thrown| {
                try out.appendSlice(arena, &.{ .{ .class = .{ .opcode = new, .name = thrown.class } }, dup });
                if (thrown.message) |text| try out.append(arena, .{ .string = text });
                try out.appendSlice(arena, &.{ constructor(thrown.class, if (thrown.message == null) "()V" else "(Ljava/lang/String;)V"), athrow });
            },
        }
        try out.appendSlice(arena, &.{ .{ .target = 2 }, if (it.make == .method) .{ .string = it.make.method.text } else aconst_null, areturn });
        return out.items;
    }
};

/// Reads what the modules provide and then the files, for one service as
/// `com/example/Service`. Null if there are none.
pub fn named(arena: Allocator, path: *const classpath.ClassPath, service: []const u8, diag: *classpath.Diag) !?[]const Named {
    var out: std.ArrayList(Named) = .empty;
    var any = false;
    if (path.graph) |*g| for (g.modules) |*m| for (m.provides, m.providers) |provided, with| {
        if (!std.mem.eql(u8, provided, service)) continue;
        any = true;
        for (with) |name| try out.append(arena, .{ .name = name, .by_module = true });
    };
    const file = try std.mem.concat(arena, u8, &.{ directory, service });
    std.mem.replaceScalar(u8, file[directory.len..], '/', '.');
    const first_named = out.items.len;
    for (path.first..path.elements.len) |i| {
        const found = try path.readFrom(i, i + 1, file, diag) orelse continue;
        any = true;
        errdefer diag.at = path.location(i, found.name);
        var lines = std.mem.tokenizeAny(u8, found.data, "\r\n");
        next: while (lines.next()) |line| {
            const name = try classIn(arena, line) orelse continue;
            for (out.items[first_named..]) |known| if (std.mem.eql(u8, known.name, name)) continue :next;
            // Java passes over a class of a module.
            if (path.graph) |*g| if (g.homes.contains(modules.packageOf(name))) continue;
            try out.append(arena, .{ .name = name });
        }
    }
    return if (any) out.items else null;
}

/// The class that a line names, as `com/example/Provider`. Java throws an error
/// with the address of the file when it comes to a wrong line. The program does
/// not know that address.
fn classIn(arena: Allocator, line: []const u8) error{ BadServiceFile, OutOfMemory }!?[]const u8 {
    const text = line[0 .. std.mem.indexOfScalar(u8, line, '#') orelse line.len];
    var start: usize = 0;
    var end = text.len;
    while (start < end and text[start] <= ' ') start += 1;
    while (end > start and text[end - 1] <= ' ') end -= 1;
    if (start == end) return null;
    const name = try arena.dupe(u8, text[start..end]);
    for (name, 0..) |c, i| switch (c) {
        'a'...'z', 'A'...'Z', '_', '$', 0x80...0xff => {},
        '0'...'9' => if (i == 0) return error.BadServiceFile,
        '.' => if (i == 0) return error.BadServiceFile,
        else => return error.BadServiceFile,
    };
    std.mem.replaceScalar(u8, name, '.', '/');
    return name;
}

/// The name of the class for a service. No class in a JAR has a dot in its name.
pub fn className(arena: Allocator, service: []const u8) error{OutOfMemory}![]const u8 {
    return std.fmt.allocPrint(arena, "{s}.providers", .{service});
}

/// The class for a service. Each of its methods knows one provider and calls
/// the next one for the others.
pub fn providersClass(arena: Allocator, service: []const u8, all: []const Found) !classfile.ClassFile {
    const name = try className(arena, service);
    const methods = try arena.alloc(library.Method, @max(all.len, 1));
    if (all.len == 0) methods[0] = try methodOf(arena, 0, &.{ aconst_null, areturn });
    for (methods[0..all.len], all, 0..) |*method, found, i| {
        var ops: std.ArrayList(Op) = .empty;
        try ops.appendSlice(arena, &.{ iload_1, branch(ifne, 0) });
        try ops.appendSlice(arena, try found.ops(arena));
        try ops.append(arena, .{ .target = 0 });
        if (i + 1 == all.len) try ops.append(arena, aconst_null) else try ops.appendSlice(arena, &.{ aload_0, iload_1, iconst_m1, iadd, iload_2, try next(arena, name, i) });
        try ops.append(arena, areturn);
        method.* = try methodOf(arena, i, ops.items);
    }
    return classOf(arena, name, methods);
}

/// `ServiceTable` with these services.
pub fn tableClass(arena: Allocator, services: []const []const u8) !classfile.ClassFile {
    const methods = try arena.alloc(library.Method, services.len);
    for (methods, services, 0..) |*method, service, i| {
        const last = i + 1 == services.len;
        method.* = try methodOf(arena, i, &.{
            aload_0,                                              .{ .class = .{ .opcode = ldc_w, .name = service } },
            branch(if_acmpne, 0),                                 aload_0,
            iload_1,                                              iload_2,
            try next(arena, try className(arena, service), null), areturn,
            .{ .target = 0 },                                     if (last) aconst_null else aload_0,
            if (last) nop else iload_1,                           if (last) nop else iload_2,
            if (last) nop else try next(arena, table, i),         areturn,
        });
    }
    return classOf(arena, table, methods);
}

/// The name of the class with the `load` that module number `module` calls.
pub fn userName(arena: Allocator, module: usize) error{OutOfMemory}![]const u8 {
    return std.fmt.allocPrint(arena, "{d}.services", .{module});
}

/// The methods of `ServiceLoader` that ask which module calls them.
const loads = [_][2][]const u8{
    .{ "load", "(Ljava/lang/Class;)L" ++ loader ++ ";" },
    .{ "load", "(Ljava/lang/Class;Ljava/lang/ClassLoader;)L" ++ loader ++ ";" },
    .{ "loadInstalled", "(Ljava/lang/Class;)L" ++ loader ++ ";" },
};

pub fn isLoad(name: []const u8, of: []const u8) bool {
    return for (loads) |it| {
        if (std.mem.eql(u8, name, it[0]) and std.mem.eql(u8, of, it[1])) break true;
    } else false;
}

/// A module has to say which services it uses.
pub fn userClass(arena: Allocator, number: usize, module: *const modules.Module) !classfile.ClassFile {
    var uses: std.ArrayList(u8) = .empty;
    for (module.uses) |name| {
        try uses.append(arena, ' ');
        const at = uses.items.len;
        try uses.appendSlice(arena, name);
        std.mem.replaceScalar(u8, uses.items[at..], '/', '.');
    }
    try uses.append(arena, ' ');
    var methods: [loads.len]library.Method = undefined;
    for (&methods, loads) |*method, it| {
        var ops: std.ArrayList(Op) = .empty;
        try ops.appendSlice(arena, &.{ aload_0, .{ .string = module.name }, .{ .string = uses.items }, call(loader, "check", "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/String;)V"), aload_0 });
        if (std.mem.indexOf(u8, it[1], "ClassLoader") != null) try ops.append(arena, aload_1);
        try ops.appendSlice(arena, &.{ call(loader, it[0], it[1]), areturn });
        method.* = .{ .flags = acc.public | acc.static, .name = it[0], .descriptor = it[1], .body = .{ .code = ops.items } };
    }
    return classOf(arena, try userName(arena, number), &methods);
}

fn classOf(arena: Allocator, name: []const u8, methods: []const library.Method) !classfile.ClassFile {
    var out = try library.classOf(arena, .{ .name = name, .flags = acc.public | acc.super | acc.final | acc.synthetic, .methods = methods });
    out.host = loader;
    return out;
}

fn methodOf(arena: Allocator, number: usize, ops: []const Op) !library.Method {
    return .{ .flags = acc.public | acc.static, .name = try methodName(arena, number), .descriptor = descriptor, .body = .{ .code = try arena.dupe(Op, ops) } };
}

fn methodName(arena: Allocator, number: usize) ![]const u8 {
    return if (number == 0) find else std.fmt.allocPrint(arena, "{s}{d}", .{ find, number });
}

/// Calls the method after this one, or the first.
fn next(arena: Allocator, class: []const u8, after: ?usize) !Op {
    return call(class, try methodName(arena, if (after) |number| number + 1 else 0), descriptor);
}

fn call(class: []const u8, name: []const u8, of: []const u8) Op {
    return .{ .call = .{ .opcode = invokestatic, .class = class, .name = name, .descriptor = of } };
}

fn constructor(class: []const u8, of: []const u8) Op {
    return .{ .call = .{ .opcode = invokespecial, .class = class, .name = "<init>", .descriptor = of } };
}

fn branch(opcode: u8, to: u8) Op {
    return .{ .branch = .{ .opcode = opcode, .to = to } };
}

const ldc_w = 0x13;
const ifne = 0x9a;
const if_icmpne = 0xa0;
const if_acmpne = 0xa6;
const invokespecial = 0xb7;
const invokestatic = 0xb8;
const new = 0xbb;

const nop: Op = .{ .byte = 0x00 };
const aconst_null: Op = .{ .byte = 0x01 };
const iconst_m1: Op = .{ .byte = 0x02 };
const iconst_1: Op = .{ .byte = 0x04 };
const iload_1: Op = .{ .byte = 0x1b };
const iload_2: Op = .{ .byte = 0x1c };
const aload_0: Op = .{ .byte = 0x2a };
const aload_1: Op = .{ .byte = 0x2b };
const dup: Op = .{ .byte = 0x59 };
const iadd: Op = .{ .byte = 0x60 };
const areturn: Op = .{ .byte = 0xb0 };
const athrow: Op = .{ .byte = 0xbf };

test classIn {
    var arena: std.heap.ArenaAllocator = .init(std.testing.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    try std.testing.expectEqualStrings("a/B$C", (try classIn(a, " \ta.B$C  # text")).?);
    for ([_][]const u8{ "", "  ", "# a.B", "\t#" }) |line| try std.testing.expectEqual(null, try classIn(a, line));
    for ([_][]const u8{ "a.B c", "1a", ".a", "a-b", "a/B" }) |line| try std.testing.expectError(error.BadServiceFile, classIn(a, line));
}
