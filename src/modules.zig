//! The modules of a module path: what each of them says about itself, which
//! of them a program has, and what they may use of one another. All of it is
//! as with `java --module-path`, for one module as the root (JVMS 4.7.25,
//! 5.4.4). Packages have their internal names, as `com/example`.

const std = @import("std");
const Allocator = std.mem.Allocator;
const classfile = @import("classfile.zig");

pub const Error = error{ BadModule, ModuleNotFound, ModuleCycle, SplitPackage, PlatformPackage, UnsupportedModule };

pub const Names = std.StringArrayHashMapUnmanaged(void);

pub const Module = struct {
    name: []const u8,
    version: ?[]const u8 = null,
    /// Index into `ClassPath.elements`.
    element: usize = 0,
    /// From a JAR without a descriptor. It exports all its packages.
    automatic: bool = false,
    /// It opens all its packages.
    open: bool = false,
    requires: []const Requires = &.{},
    exports: []const Given = &.{},
    opens: []const Given = &.{},
    /// The names of services, as `com/example/Service`.
    uses: []const []const u8 = &.{},
    provides: []const []const u8 = &.{},
    /// For each of these services, the names of the classes that do it.
    providers: []const []const []const u8 = &.{},
    /// It comes with Java. Only what decides about the others is known.
    platform: bool = false,
    /// As `com.example.Main`.
    main_class: ?[]const u8 = null,
    packages: Names = .empty,
};

const Requires = struct { name: []const u8, transitive: bool, static: bool };

/// A package for the modules with these names, or for all.
const Given = struct { package: []const u8, to: ?[]const []const u8 };

fn givenTo(list: []const Given, package: []const u8, name: ?[]const u8) bool {
    for (list) |given| if (std.mem.eql(u8, given.package, package)) return given.to == null or name != null and contains(given.to.?, name.?);
    return false;
}

fn contains(list: []const []const u8, name: []const u8) bool {
    for (list) |known| if (std.mem.eql(u8, known, name)) return true;
    return false;
}

/// The package of a class or a file, empty for the unnamed one.
pub fn packageOf(name: []const u8) []const u8 {
    return name[0 .. std.mem.lastIndexOfScalar(u8, name, '/') orelse 0];
}

/// What Java has outside of `java.base`, which every module reads.
const java_parts = [_]struct { module: []const u8, package: []const u8 }{
    .{ .module = "java.logging", .package = "java/util/logging/" },
    .{ .module = "java.net.http", .package = "java/net/http/" },
};

/// The modules that the program has.
pub const Graph = struct {
    /// The first is that of the main class.
    modules: []const Module,
    /// For each module, those that it reads.
    reads: []const std.DynamicBitSetUnmanaged,
    /// The module of each package.
    homes: std.StringHashMapUnmanaged(usize),
    /// For each of `java_parts`, those that read it. The last is for the unnamed module.
    parts: [java_parts.len]std.DynamicBitSetUnmanaged,

    /// The module of an element of the class path. Null is the unnamed module.
    pub fn ofElement(g: *const Graph, element: usize) ?usize {
        for (g.modules, 0..) |*m, i| if (m.element == element) return i;
        return null;
    }

    /// Whether module `from` can use the public classes in a package of `to`.
    /// Java exports the open packages too when the program starts.
    pub fn exported(g: *const Graph, from: ?usize, to: ?usize, package: []const u8) bool {
        if (from == to) return true;
        const user = if (from) |f| &g.modules[f] else null;
        const owner = &g.modules[to orelse return user.?.automatic];
        if (user != null and !g.reads[from.?].isSet(to.?)) return false;
        return g.opened(from, to.?, package) or givenTo(owner.exports, package, if (user) |u| u.name else null);
    }

    /// Whether module `from` reads the one that has this class of Java.
    pub fn readsJava(g: *const Graph, from: ?usize, class_name: []const u8) bool {
        for (java_parts, &g.parts) |part, *readers| if (std.mem.startsWith(u8, class_name, part.package)) return readers.isSet(from orelse g.modules.len);
        return true;
    }

    /// Whether module `from` finds the resources in a package of `to`.
    pub fn opened(g: *const Graph, from: ?usize, to: usize, package: []const u8) bool {
        const owner = &g.modules[to];
        return from == to or owner.automatic or owner.open or givenTo(owner.opens, package, if (from) |f| g.modules[f].name else null);
    }
};

/// The files that a JAR or a directory has.
pub const Contents = struct {
    packages: Names = .empty,
    /// A class outside of a package, which no module may have.
    unnamed: ?[]const u8 = null,

    pub fn add(c: *Contents, arena: Allocator, file: []const u8) error{OutOfMemory}!void {
        const package = packageOf(file);
        if (package.len != 0) {
            if (isName(package, '/')) try c.packages.put(arena, package, {});
        } else if (std.mem.endsWith(u8, file, ".class") and !std.mem.eql(u8, file, "module-info.class")) c.unnamed = file;
    }
};

/// Whether the parts of a name are identifiers of Java. Of characters that
/// are not ASCII, all are taken for letters.
pub fn isName(name: []const u8, separator: u8) bool {
    const reserved = [_][]const u8{
        "abstract",  "assert",   "boolean",  "break",    "byte",    "case",         "catch",     "char",       "class",
        "const",     "continue", "default",  "do",       "double",  "else",         "enum",      "extends",    "final",
        "finally",   "float",    "for",      "goto",     "if",      "implements",   "import",    "instanceof", "int",
        "interface", "long",     "native",   "new",      "package", "private",      "protected", "public",     "return",
        "short",     "static",   "strictfp", "super",    "switch",  "synchronized", "this",      "throw",      "throws",
        "transient", "try",      "void",     "volatile", "while",   "true",         "false",     "null",       "_",
    };
    var parts = std.mem.splitScalar(u8, name, separator);
    while (parts.next()) |part| {
        if (part.len == 0 or std.ascii.isDigit(part[0]) or contains(&reserved, part)) return false;
        for (part) |c| if (c < 0x80 and !std.ascii.isAlphanumeric(c) and c != '_' and c != '$') return false;
    }
    return true;
}

const Items = struct {
    cf: *const classfile.ClassFile,
    data: []const u8,

    fn number(r: *Items) error{BadModule}!u16 {
        if (r.data.len < 2) return error.BadModule;
        defer r.data = r.data[2..];
        return std.mem.readInt(u16, r.data[0..2], .big);
    }

    /// A name of the kind `tag`. Null for index 0.
    fn optional(r: *Items, comptime tag: std.meta.Tag(classfile.Constant)) error{ BadModule, UnsupportedModule }!?[]const u8 {
        const index = try r.number();
        if (index == 0) return null;
        if (index >= r.cf.constants.len) return error.BadModule;
        const text = switch (r.cf.constants[index]) {
            tag => |of| if (tag == .utf8) return of else r.cf.utf8(of),
            else => return error.BadModule,
        };
        // Such names are not in the Java language.
        return if (isName(text, if (tag == .module) '.' else '/')) text else error.UnsupportedModule;
    }

    fn name(r: *Items, comptime tag: std.meta.Tag(classfile.Constant)) error{ BadModule, UnsupportedModule }![]const u8 {
        return (try r.optional(tag)) orelse error.BadModule;
    }

    /// A list of names, none of them twice.
    fn names(r: *Items, arena: Allocator, comptime tag: std.meta.Tag(classfile.Constant)) error{ BadModule, UnsupportedModule, OutOfMemory }![]const []const u8 {
        const list = try arena.alloc([]const u8, try r.number());
        for (list, 0..) |*one, i| {
            one.* = try r.name(tag);
            if (contains(list[0..i], one.*)) return error.BadModule;
        }
        return list;
    }

    fn given(r: *Items, arena: Allocator) error{ BadModule, UnsupportedModule, OutOfMemory }![]const Given {
        const list = try arena.alloc(Given, try r.number());
        for (list, 0..) |*one, i| {
            one.package = try r.name(.package);
            for (list[0..i]) |before| if (std.mem.eql(u8, before.package, one.package)) return error.BadModule;
            _ = try r.number(); // flags
            const to = try r.names(arena, .module);
            one.to = if (to.len == 0) null else to;
        }
        return list;
    }
};

const open_flag = 0x20;
const transitive_flag = 0x20;
const static_flag = 0x40;

/// Reads the `module-info.class` of a module that has these files.
pub fn read(arena: Allocator, cf: *const classfile.ClassFile, contents: *const Contents) error{ BadModule, UnsupportedModule, UnsupportedClassVersion, OutOfMemory }!Module {
    if (cf.access_flags != classfile.acc.module or cf.major < 53) return error.BadModule;
    if (cf.major > 61) return error.UnsupportedClassVersion;
    var attribute: ?[]const u8 = null;
    var packages: ?[]const []const u8 = null;
    var main_class: ?[]const u8 = null;
    for (cf.attributes) |a| {
        var r: Items = .{ .cf = cf, .data = a.data };
        if (std.mem.eql(u8, a.name, "Module")) {
            if (attribute != null) return error.BadModule;
            attribute = a.data;
        } else if (std.mem.eql(u8, a.name, "ModulePackages")) {
            if (packages != null) return error.BadModule;
            packages = try r.names(arena, .package);
            if (r.data.len != 0) return error.BadModule;
        } else if (std.mem.eql(u8, a.name, "ModuleMainClass")) {
            if (main_class != null) return error.BadModule;
            main_class = try r.name(.class);
            if (r.data.len != 0) return error.BadModule;
        } else for ([_][]const u8{ "ModuleHashes", "ModuleTarget", "ModuleResolution" }) |other| {
            // The JDK's own. They can keep a module from being used.
            if (std.mem.eql(u8, a.name, other)) return error.UnsupportedModule;
        }
    }
    var r: Items = .{ .cf = cf, .data = attribute orelse return error.BadModule };
    var m: Module = .{ .name = try r.name(.module) };
    m.open = try r.number() & open_flag != 0;
    m.version = try r.optional(.utf8);
    const requires = try arena.alloc(Requires, try r.number());
    var base = false;
    for (requires, 0..) |*one, i| {
        one.name = try r.name(.module);
        for (requires[0..i]) |before| if (std.mem.eql(u8, before.name, one.name)) return error.BadModule;
        const flags = try r.number();
        one.transitive = flags & transitive_flag != 0;
        one.static = flags & static_flag != 0;
        _ = try r.optional(.utf8);
        if (std.mem.eql(u8, one.name, "java.base")) {
            if (cf.major >= 54 and (one.transitive or one.static)) return error.BadModule;
            base = true;
        } else if (std.mem.eql(u8, one.name, m.name)) return error.BadModule;
    }
    if (!base) return error.BadModule;
    m.requires = requires;
    m.exports = try r.given(arena);
    m.opens = try r.given(arena);
    if (m.open and m.opens.len != 0) return error.BadModule;
    m.uses = try r.names(arena, .class);
    const services = try arena.alloc([]const u8, try r.number());
    const providers = try arena.alloc([]const []const u8, services.len);
    var needed: Names = .empty;
    for (services, 0..) |*one, i| {
        one.* = try r.name(.class);
        if (contains(services[0..i], one.*)) return error.BadModule;
        const with = try r.names(arena, .class);
        providers[i] = with;
        if (with.len == 0) return error.BadModule;
        for (with) |class| try needed.put(arena, packageOf(class), {});
    }
    m.provides = services;
    m.providers = providers;
    if (r.data.len != 0) return error.BadModule;
    if (main_class) |class| {
        try needed.put(arena, packageOf(class), {});
        m.main_class = try withDots(arena, class);
    }
    for (m.exports) |one| try needed.put(arena, one.package, {});
    for (m.opens) |one| try needed.put(arena, one.package, {});
    if (packages) |list| {
        for (list) |package| try m.packages.put(arena, package, {});
    } else {
        if (contents.unnamed != null) return error.BadModule;
        m.packages = contents.packages;
    }
    for (needed.keys()) |package| if (!m.packages.contains(package)) return error.BadModule;
    return m;
}

fn withDots(arena: Allocator, name: []const u8) error{OutOfMemory}![]const u8 {
    const out = try arena.dupe(u8, name);
    std.mem.replaceScalar(u8, out, '/', '.');
    return out;
}

/// The module that a JAR without a descriptor is. `file` ends with `.jar`.
/// The caller adds what it provides.
pub fn automatic(arena: Allocator, file: []const u8, given_name: ?[]const u8, main_class: ?[]const u8, contents: *const Contents) error{ BadModule, OutOfMemory }!Module {
    if (contents.unnamed != null) return error.BadModule;
    var stem = file[0 .. file.len - ".jar".len];
    var m: Module = .{ .name = undefined, .automatic = true, .packages = contents.packages, .requires = &.{.{ .name = "java.base", .transitive = false, .static = false }} };
    if (findVersion(stem)) |at| {
        const version = stem[at + 1 ..];
        if (isVersion(version)) m.version = version;
        stem = stem[0..at];
    }
    m.name = given_name orelse name: {
        // Each run of other characters becomes a dot, but not at the ends.
        var out: std.ArrayList(u8) = .empty;
        var parts = std.mem.tokenizeAny(u8, stem, others);
        while (parts.next()) |part| {
            if (out.items.len != 0) try out.append(arena, '.');
            try out.appendSlice(arena, part);
        }
        break :name out.items;
    };
    if (!isName(m.name, '.')) return error.BadModule;
    if (main_class) |class| {
        const name = try arena.dupe(u8, class);
        std.mem.replaceScalar(u8, name, '.', '/');
        if (isName(class, '.') and m.packages.contains(packageOf(name))) m.main_class = class;
    }
    return m;
}

/// The classes that a file of `META-INF/services` names. All of them have to be
/// in the module.
pub fn provides(arena: Allocator, m: *const Module, text: []const u8) error{ BadModule, OutOfMemory }![]const []const u8 {
    var named: std.ArrayList([]const u8) = .empty;
    var lines = std.mem.tokenizeAny(u8, text, "\r\n");
    while (lines.next()) |line| {
        const name = std.mem.trim(u8, line[0 .. std.mem.indexOfScalar(u8, line, '#') orelse line.len], " \t");
        if (name.len == 0) continue;
        const class = try arena.dupe(u8, name);
        std.mem.replaceScalar(u8, class, '.', '/');
        if (!isName(class, '/') or !m.packages.contains(packageOf(class))) return error.BadModule;
        try named.append(arena, class);
    }
    return named.items;
}

/// All that is no letter or digit of ASCII.
const others = others: {
    var list: []const u8 = "";
    for (0..256) |c| if (!std.ascii.isAlphanumeric(c)) {
        list = list ++ [_]u8{c};
    };
    break :others list;
};

/// Where `-`, digits and then a dot or the end are.
fn findVersion(stem: []const u8) ?usize {
    for (stem, 0..) |c, at| {
        if (c != '-') continue;
        var end = at + 1;
        while (end < stem.len and std.ascii.isDigit(stem[end])) end += 1;
        if (end > at + 1 and (end == stem.len or stem[end] == '.')) return at;
    }
    return null;
}

/// Neither the part after the first `-` or `+` nor that after the next `+` may be missing.
fn isVersion(text: []const u8) bool {
    const first = std.mem.indexOfAny(u8, text, "-+") orelse return true;
    const second = std.mem.indexOfScalarPos(u8, text, first + 1, '+') orelse first;
    return first + 1 != text.len and second + 1 != text.len;
}

/// One on each line.
pub const platform_packages = @embedFile("platform_packages.txt");

/// Whether the package is one of the modules that Java starts with.
pub fn isPlatformPackage(package: []const u8) bool {
    if (std.mem.eql(u8, package, "java") or std.mem.startsWith(u8, package, "java/")) return true;
    var it = std.mem.tokenizeScalar(u8, platform_packages, '\n');
    while (it.next()) |known| if (std.mem.eql(u8, known, package)) return true;
    return false;
}

/// The modules that come with Java.
fn platformModules(arena: Allocator) error{OutOfMemory}![]const Module {
    var list: std.ArrayList(Module) = .empty;
    var lines = std.mem.tokenizeScalar(u8, @embedFile("platform_modules.txt"), '\n');
    while (lines.next()) |line| {
        var words = std.mem.tokenizeScalar(u8, line, ' ');
        var requires: std.ArrayList(Requires) = .empty;
        var exports: std.ArrayList(Given) = .empty;
        var uses: std.ArrayList([]const u8) = .empty;
        var given: std.ArrayList([]const u8) = .empty;
        const own = words.next().?;
        while (words.next()) |word| {
            const colon = std.mem.indexOfScalar(u8, word, ':').?;
            const value = word[colon + 1 ..];
            switch (std.meta.stringToEnum(enum { requires, transitive, exports, uses, provides }, word[0..colon]).?) {
                .requires, .transitive => |kind| try requires.append(arena, .{ .name = value, .transitive = kind == .transitive, .static = false }),
                .exports => try exports.append(arena, .{ .package = value, .to = null }),
                .uses => try uses.append(arena, value),
                .provides => try given.append(arena, value),
            }
        }
        try list.append(arena, .{ .name = own, .platform = true, .requires = requires.items, .exports = exports.items, .uses = uses.items, .provides = given.items });
    }
    return list.items;
}

const Resolver = struct {
    arena: Allocator,
    all: []const Module,
    /// Indices into `all`.
    chosen: std.AutoArrayHashMapUnmanaged(usize, void) = .empty,
    why: *?[]const u8,

    fn find(r: *const Resolver, name: []const u8) ?usize {
        for (r.all, 0..) |*m, i| if (std.mem.eql(u8, m.name, name)) return i;
        return null;
    }

    /// The place in `chosen` of a module that `requires` names.
    fn place(r: *const Resolver, name: []const u8) ?usize {
        return r.chosen.getIndex(r.find(name) orelse return null);
    }

    fn fail(r: *Resolver, err: Error, comptime format: []const u8, args: anytype) (Error || error{OutOfMemory}) {
        r.why.* = try std.fmt.allocPrint(r.arena, format, args);
        return err;
    }

    /// Adds what the modules need, and then what gives them services.
    fn choose(r: *Resolver) !void {
        try r.chosen.put(r.arena, 0, {});
        var next: usize = 0;
        while (next < r.chosen.count()) {
            while (next < r.chosen.count()) : (next += 1) {
                const m = &r.all[r.chosen.keys()[next]];
                for (m.requires) |one| {
                    if (one.static) continue;
                    const i = r.find(one.name) orelse return r.fail(error.ModuleNotFound, "{s}, which {s} requires", .{ one.name, m.name });
                    try r.chosen.put(r.arena, i, {});
                }
                // One of these brings all of them.
                if (m.automatic) for (r.all, 0..) |*other, i| if (other.automatic) try r.chosen.put(r.arena, i, {});
            }
            for (r.all, 0..) |*m, i| for (m.provides) |service| {
                if (r.isUsed(service)) try r.chosen.put(r.arena, i, {});
            };
        }
    }

    fn isUsed(r: *const Resolver, service: []const u8) bool {
        for (r.chosen.keys()) |i| if (contains(r.all[i].uses, service)) return true;
        return false;
    }

    fn checkCycles(r: *Resolver) !void {
        // A module is done when all that it requires are.
        var done: std.DynamicBitSetUnmanaged = try .initEmpty(r.arena, r.chosen.count());
        while (done.count() != r.chosen.count()) {
            const before = done.count();
            var left: []const u8 = "";
            next: for (r.chosen.keys(), 0..) |i, at| {
                if (done.isSet(at)) continue;
                left = r.all[i].name;
                for (r.all[i].requires) |one| if (r.place(one.name)) |other| if (!done.isSet(other)) continue :next;
                done.set(at);
            }
            if (done.count() == before) return r.fail(error.ModuleCycle, "{s} is part of it or needs it", .{left});
        }
    }

    /// `requires transitive` hands on what a module reads.
    fn readsOf(r: *Resolver, at: usize) !std.DynamicBitSetUnmanaged {
        var out: std.DynamicBitSetUnmanaged = try .initEmpty(r.arena, r.chosen.count());
        var open: std.ArrayList(usize) = .empty;
        const m = &r.all[r.chosen.keys()[at]];
        if (m.automatic) out.setRangeValue(.{ .start = 0, .end = r.chosen.count() }, true);
        for (m.requires) |one| if (r.place(one.name)) |other| try open.append(r.arena, other);
        while (open.pop()) |other| {
            if (out.isSet(other)) continue;
            out.set(other);
            const through = &r.all[r.chosen.keys()[other]];
            for (through.requires) |one| if (one.transitive) if (r.place(one.name)) |next| try open.append(r.arena, next);
            if (through.automatic) for (r.chosen.keys(), 0..) |i, next| if (r.all[i].automatic) try open.append(r.arena, next);
        }
        return out;
    }

    /// Each service has to be in a package that the module can use. Java does
    /// not ask this of an automatic module.
    fn checkServices(r: *Resolver, m: *const Module, reads: *const std.DynamicBitSetUnmanaged) !void {
        if (m.automatic) return;
        for ([_][]const []const u8{ m.uses, m.provides }) |list| for (list) |service| {
            const package = packageOf(service);
            if (m.packages.contains(package)) continue;
            for (r.chosen.keys(), 0..) |i, at| {
                const other = &r.all[i];
                if (reads.isSet(at) and (givenTo(other.exports, package, m.name) or other.automatic and other.packages.contains(package))) break;
            } else return r.fail(error.ModuleNotFound, "one that exports {s} to {s}", .{ package, m.name });
        };
    }
};

/// Finds the modules that the first of `own` needs. No two have one name.
/// `why` gets what is wrong.
pub fn resolve(arena: Allocator, own: []const Module, why: *?[]const u8) !Graph {
    // Java's modules come first when there are two with one name.
    var all: std.ArrayList(Module) = .empty;
    try all.append(arena, own[0]);
    const platform = try platformModules(arena);
    try all.appendSlice(arena, platform);
    next: for (own, 0..) |*m, i| {
        for (platform) |*known| if (std.mem.eql(u8, known.name, m.name)) {
            if (i != 0) continue :next;
            why.* = m.name;
            return error.UnsupportedModule;
        };
        if (i != 0) try all.append(arena, m.*);
    }
    var r: Resolver = .{ .arena = arena, .all = all.items, .why = why };
    try r.choose();
    try r.checkCycles();
    // Those that come with Java are of no use from here on.
    var user: std.ArrayList(usize) = .empty;
    for (r.chosen.keys(), 0..) |i, at| if (!all.items[i].platform) try user.append(arena, at);
    const modules = try arena.alloc(Module, user.items.len);
    const reads = try arena.alloc(std.DynamicBitSetUnmanaged, modules.len);
    var g: Graph = .{ .modules = modules, .reads = reads, .homes = .empty, .parts = undefined };
    var places: [java_parts.len]?usize = undefined;
    for (java_parts, &places, &g.parts) |part, *place, *readers| {
        place.* = r.place(part.module);
        readers.* = try .initEmpty(arena, modules.len + 1);
        // Java starts with all of its modules if the main one has no descriptor.
        readers.setValue(modules.len, place.* != null or own[0].automatic);
    }
    for (user.items, modules, reads, 0..) |at, *m, *of, number| {
        m.* = all.items[r.chosen.keys()[at]];
        const known = try r.readsOf(at);
        try r.checkServices(m, &known);
        for (places, &g.parts) |place, *readers| readers.setValue(number, if (place) |it| known.isSet(it) else m.automatic and own[0].automatic);
        of.* = try .initEmpty(arena, modules.len);
        for (user.items, 0..) |other, to| if (known.isSet(other)) of.set(to);
        for (m.packages.keys()) |package| {
            if (isPlatformPackage(package)) return r.fail(error.PlatformPackage, "{s} in {s}", .{ package, m.name });
            const home = try g.homes.getOrPut(arena, package);
            if (home.found_existing) return r.fail(error.SplitPackage, "{s} in {s} and {s}", .{ package, modules[home.value_ptr.*].name, m.name });
            home.value_ptr.* = number;
        }
    }
    return g;
}

// ---------------------------------------------------------------------------
// Tests

const testing = std.testing;

test "names of modules and packages" {
    for ([_][]const u8{ "a", "a.b1.$c", "é", "À", "java.base", "record", "a.b_" }) |name| try testing.expect(isName(name, '.'));
    for ([_][]const u8{ "", ".", "a.", ".a", "a..b", "1a", "a.1", "a-b", "a b", "class", "a.true.b", "_", "a/b", "a\x00" }) |name| try testing.expect(!isName(name, '.'));
}

test "names and versions of JARs without a descriptor" {
    var arena_state: std.heap.ArenaAllocator = .init(testing.allocator);
    defer arena_state.deinit();
    const arena = arena_state.allocator();
    // As `java --list-modules` gives them.
    const cases = [_]struct { []const u8, ?[]const u8, ?[]const u8 }{
        .{ "foo", "foo", null },
        .{ "foo-1.0-SNAPSHOT", "foo", "1.0-SNAPSHOT" },
        .{ "foo_bar--baz-1.2.3", "foo.bar.baz", "1.2.3" },
        .{ "foo-1", "foo", "1" },
        .{ "foo-01..2", "foo", "01..2" },
        .{ "foo-1.0-", "foo", null },
        .{ "foo-1.0+", "foo", null },
        .{ "foo-1.0+5+", "foo", null },
        .{ "foo-1.0--", "foo", "1.0--" },
        .{ "foo-1.0-+5", "foo", "1.0-+5" },
        .{ "foo-1.0-a+b+", "foo", "1.0-a+b+" },
        .{ ".hid", "hid", null },
        .{ "foo-", "foo", null },
        .{ "foo-.x", "foo.x", null },
        .{ "a b_", "a.b", null },
        .{ "foo-1x", null, null },
        .{ "foo-2-3", null, null },
        .{ "foo.1", null, null },
        .{ "class", null, null },
        .{ "-1", null, null },
        .{ "", null, null },
    };
    for (cases) |case| {
        const file = try std.mem.concat(arena, u8, &.{ case[0], ".jar" });
        const m = automatic(arena, file, null, null, &.{}) catch |err| {
            try testing.expectEqual(error.BadModule, err);
            try testing.expect(case[1] == null);
            continue;
        };
        try testing.expectEqualStrings(case[1] orelse return error.TestUnexpectedResult, m.name);
        if (case[2]) |version| try testing.expectEqualStrings(version, m.version.?) else try testing.expectEqual(null, m.version);
    }
}

test "files of META-INF/services" {
    var arena_state: std.heap.ArenaAllocator = .init(testing.allocator);
    defer arena_state.deinit();
    const arena = arena_state.allocator();
    var m: Module = .{ .name = "m" };
    try m.packages.put(arena, "m/in", {});
    const named = try provides(arena, &m, "# text\r\n\r\n \tm.in.A # more\nm.in.B");
    try testing.expectEqual(2, named.len);
    try testing.expectEqualStrings("m/in/A", named[0]);
    try testing.expectEqualStrings("m/in/B", named[1]);
    try testing.expectEqual(0, (try provides(arena, &m, "\n# m.in.A\n  \n")).len);
    for ([_][]const u8{ "m.A", "A", "m.in.A m.in.B", "m.in.A\ngone.B", "m.in.1" }) |text| try testing.expectError(error.BadModule, provides(arena, &m, text));
}

test "who reads and uses what" {
    var arena_state: std.heap.ArenaAllocator = .init(testing.allocator);
    defer arena_state.deinit();
    const arena = arena_state.allocator();
    const S = struct {
        fn module(a: Allocator, name: []const u8, requires: []const Requires) !Module {
            var m: Module = .{ .name = name, .requires = requires, .exports = try a.dupe(Given, &.{.{ .package = name, .to = null }}) };
            try m.packages.put(a, name, {});
            return m;
        }
    };
    var own = [_]Module{
        try S.module(arena, "app", &.{.{ .name = "a", .transitive = false, .static = false }}),
        try S.module(arena, "a", &.{ .{ .name = "b", .transitive = true, .static = false }, .{ .name = "c", .transitive = false, .static = false }, .{ .name = "gone", .transitive = false, .static = true } }),
        try S.module(arena, "b", &.{}),
        try S.module(arena, "c", &.{}),
        try S.module(arena, "unused", &.{}),
    };
    own[2].opens = &.{.{ .package = "b", .to = &.{"c"} }};
    own[3].open = true;
    var why: ?[]const u8 = null;
    const g = try resolve(arena, &own, &why);
    try testing.expectEqual(4, g.modules.len);
    for ([_][]const u8{ "app", "a", "b", "c" }, g.modules) |name, m| try testing.expectEqualStrings(name, m.name);
    try testing.expect(g.exported(0, 1, "a") and g.exported(0, 2, "b") and g.exported(1, 3, "c"));
    try testing.expect(!g.exported(0, 3, "c") and !g.exported(2, 1, "a") and !g.exported(0, 1, "other"));
    // The unnamed module sees what is exported to all, but only automatic modules see it.
    try testing.expect(g.exported(null, 3, "c") and !g.exported(0, null, "old"));
    try testing.expect(g.opened(3, 2, "b") and !g.opened(0, 2, "b") and g.opened(0, 3, "c") and g.opened(2, 2, "b"));

    // Logs are in a module of their own, which `java.sql` hands on.
    const logger = "java/util/logging/Logger";
    const client = "java/net/http/HttpClient";
    try testing.expect(!g.readsJava(0, logger) and !g.readsJava(null, logger) and g.readsJava(0, "java/net/URL"));
    own[1].requires = &.{ .{ .name = "b", .transitive = true, .static = false }, .{ .name = "c", .transitive = false, .static = false }, .{ .name = "java.sql", .transitive = false, .static = false } };
    const logs = try resolve(arena, &own, &why);
    try testing.expectEqualStrings("a", logs.modules[1].name);
    try testing.expect(logs.readsJava(1, logger) and logs.readsJava(null, logger) and !logs.readsJava(0, logger) and !logs.readsJava(2, logger) and !logs.readsJava(1, client));
    var old = try S.module(arena, "old", &.{});
    old.automatic = true;
    const all = try resolve(arena, &.{old}, &why);
    try testing.expect(all.readsJava(0, logger) and all.readsJava(0, client));

    own[2].requires = &.{.{ .name = "app", .transitive = false, .static = false }};
    try testing.expectError(error.ModuleCycle, resolve(arena, &own, &why));
    own[2].requires = &.{.{ .name = "lost", .transitive = false, .static = false }};
    try testing.expectError(error.ModuleNotFound, resolve(arena, &own, &why));
    try testing.expectEqualStrings("lost, which b requires", why.?);
    own[2].requires = &.{};
    try own[2].packages.put(arena, "c", {});
    try testing.expectError(error.SplitPackage, resolve(arena, &own, &why));
}

test "a descriptor with any one byte changed" {
    // module m { requires transitive java.sql; exports p; exports q to n, o;
    // opens q; uses Runnable; provides Runnable with p.C; }
    const hex = "cafebabe0000003d001907000201000b6d6f64756c652d696e666f01000a536f7572636546696c650100106d6f64756c652d696e666f2e6a6176610100064d6f64756c65" ++
        "1300070100016d1300090100096a6176612e6261736501000931372e302e32312e3113000c0100086a6176612e73716c14000e010001701400100100017113001201" ++
        "00016e1300140100016f0700160100126a6176612f6c616e672f52756e6e61626c65070018010003702f43800000010000000000000000000200030000000200040005" ++
        "0000003a000600000000000200088000000a000b0020000a0002000d00000000000f00000002001100130001000f00000000000100150001001500010017";
    var bytes: [hex.len / 2]u8 = undefined;
    _ = try std.fmt.hexToBytes(&bytes, hex);
    var arena_state: std.heap.ArenaAllocator = .init(testing.allocator);
    defer arena_state.deinit();
    const arena = arena_state.allocator();
    const contents: Contents = contents: {
        var c: Contents = .{};
        try c.add(arena, "p/C.class");
        try c.add(arena, "q/D.class");
        try c.add(arena, "META-INF/MANIFEST.MF");
        try c.add(arena, "module-info.class");
        break :contents c;
    };
    var diag: classfile.Diagnostic = .{};
    const cf = try classfile.parse(arena, &bytes, &diag);
    const m = try read(arena, &cf, &contents);
    try testing.expectEqualStrings("m", m.name);
    try testing.expect(!m.open and m.version == null and m.requires.len == 2 and m.requires[1].transitive and !m.requires[0].transitive);
    try testing.expect(m.exports.len == 2 and m.exports[0].to == null and m.exports[1].to.?.len == 2 and m.opens.len == 1);
    try testing.expectEqualStrings("java/lang/Runnable", m.uses[0]);
    try testing.expectEqualStrings("java/lang/Runnable", m.provides[0]);

    var other_file = cf;
    other_file.major = 52;
    try testing.expectError(error.BadModule, read(arena, &other_file, &contents));
    other_file.major = 62;
    try testing.expectError(error.UnsupportedClassVersion, read(arena, &other_file, &contents));
    other_file = cf;
    other_file.access_flags = 0;
    try testing.expectError(error.BadModule, read(arena, &other_file, &contents));
    // Only Java 9 allows flags for `java.base`.
    const attribute = for (cf.attributes) |a| {
        if (std.mem.eql(u8, a.name, "Module")) break a;
    } else return error.TestUnexpectedResult;
    const data = try arena.dupe(u8, attribute.data);
    other_file = cf;
    other_file.attributes = &.{.{ .name = "Module", .data = data, .offset = 0 }};
    for ([_]u8{ 0, transitive_flag, static_flag }) |flag| {
        data[11] = flag;
        for ([_]u16{ 53, 54, 61 }) |major| {
            other_file.major = major;
            if (major == 53 or flag == 0) {
                _ = try read(arena, &other_file, &contents);
            } else try testing.expectError(error.BadModule, read(arena, &other_file, &contents));
        }
    }
    data[11] = 0;
    std.mem.writeInt(u16, data[0..2], @intCast(cf.constants.len), .big);
    try testing.expectError(error.BadModule, read(arena, &other_file, &contents));

    var refused: usize = 0;
    for (0..bytes.len) |at| for ([_]u8{ 1, 0x20, 0xff }) |bits| {
        var changed = bytes;
        changed[at] ^= bits;
        const other = classfile.parse(arena, &changed, &diag) catch {
            refused += 1;
            continue;
        };
        _ = read(arena, &other, &contents) catch {
            refused += 1;
        };
    };
    try testing.expect(refused > bytes.len);
}
