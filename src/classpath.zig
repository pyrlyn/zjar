//! Where the classes of a program come from: the JAR, the files that its
//! `Class-Path` names, and `--class-path`. The order is that of
//! `java -cp app.jar:<class path>`: what a manifest names comes right after
//! its JAR, and the first file that has a class wins. With a module path they
//! come from the modules of `modules.zig` first.

const std = @import("std");
const Allocator = std.mem.Allocator;
const Io = std.Io;
const zip = @import("zip.zig");
const manifest = @import("manifest.zig");
const modules = @import("modules.zig");
const services = @import("services.zig");
const classfile = @import("classfile.zig");
const diagnostic = @import("diagnostic.zig");

pub const Error = error{
    ClassPathUnsupported,
    ClassPathTooLong,
    UnsupportedHeader,
    UnsupportedLayout,
    SignedArchive,
    DuplicateModule,
} || modules.Error;

pub const Diag = struct {
    /// Slices live as long as the arena given to `open`.
    at: diagnostic.Location = .{},
};

pub const Element = struct {
    /// How messages name the file.
    label: []const u8,
    /// None for a directory.
    archive: ?zip.Archive,
    manifest: ?manifest.Manifest = null,
    /// The class files by the name under which Java 17 finds them.
    files: std.StringHashMapUnmanaged(*const zip.Entry) = .empty,
    multi_release: bool = false,

    /// The name under which Java 17 finds this entry, if it does.
    pub fn nameOf(e: *const Element, entry: *const zip.Entry) ?[]const u8 {
        const name = if (e.multi_release) (split(entry.name) orelse return null).name else entry.name;
        return if (e.files.get(name) == entry) name else null;
    }
};

/// Takes `META-INF/versions/9/` from a name. The version is 0 if there is none.
fn split(name: []const u8) ?struct { version: u8, name: []const u8 } {
    const versions = "META-INF/versions/";
    if (!std.mem.startsWith(u8, name, versions)) return .{ .version = 0, .name = name };
    const slash = std.mem.indexOfScalarPos(u8, name, versions.len, '/') orelse return null;
    // Java takes 8 too, and neither 09 nor +9.
    for ([_][]const u8{ "8", "9", "10", "11", "12", "13", "14", "15", "16", "17" }, 8..) |text, version|
        if (std.mem.eql(u8, name[versions.len..slash], text)) return .{ .version = @intCast(version), .name = name[slash + 1 ..] };
    return null;
}

const launchers = "org.springframework.boot.loader.";
const nested_classes = "BOOT-INF/classes/";

const max_elements = 1000;
const max_bytes = 1 << 30;

pub const ClassPath = struct {
    arena: Allocator,
    /// The JAR comes first. Tests that have only a JAR need no `io`.
    io: ?Io = null,
    elements: []const Element,
    /// Files that a manifest names and that are not there. Java ignores them.
    missing: []const []const u8 = &.{},
    /// Those that the program has, if it has a module path.
    graph: ?modules.Graph = null,
    /// Where the class path begins in `elements`. Modules are before that.
    first: usize = 0,
    /// The class that the launcher of a JAR with JARs in it starts, if the
    /// program begins with that launcher. The classes are then in the JARs.
    start: ?[]const u8 = null,

    pub const Found = struct {
        element: usize,
        /// Where it was in the file.
        name: []const u8,
        data: []const u8,
    };

    /// The bytes of the first file `name`, as `com/example/Main.class`.
    pub fn read(p: *const ClassPath, name: []const u8, diag: *Diag) !?Found {
        // Java looks for a class in the module that has its package only.
        if (p.graph) |*g| if (g.homes.get(modules.packageOf(name))) |home| {
            const at = g.modules[home].element;
            return p.readFrom(at, at + 1, name, diag);
        };
        return p.readFrom(p.first, p.elements.len, name, diag);
    }

    /// Whether the JAR of the program is the place for a file.
    pub fn isInJar(p: *const ClassPath, name: []const u8) bool {
        const g = if (p.graph) |*graph| graph else return true;
        return g.homes.get(modules.packageOf(name)) == 0;
    }

    /// The name of the main class, as `com.example.Main`.
    pub fn mainClass(p: *const ClassPath) ?[]const u8 {
        if (p.graph) |*g| return g.modules[0].main_class;
        return if (p.elements[0].manifest) |mf| mf.mainClass() else null;
    }

    pub fn readFrom(p: *const ClassPath, from: usize, to: usize, name: []const u8, diag: *Diag) !?Found {
        for (p.elements[from..to], from..) |*element, i| {
            if (element.archive) |*archive| {
                const entry = element.files.get(name) orelse continue;
                errdefer diag.at = p.location(i, entry.name);
                return .{ .element = i, .name = entry.name, .data = try archive.read(p.arena, entry) };
            }
            const path = try std.fmt.allocPrint(p.arena, "{s}/{s}", .{ element.label, name });
            errdefer diag.at = p.location(i, name);
            const limits: zip.Limits = .{};
            const data = Io.Dir.cwd().readFileAlloc(p.io.?, path, p.arena, .limited(limits.max_entry_bytes)) catch |err| switch (err) {
                error.FileNotFound, error.NotDir, error.IsDir, error.NameTooLong, error.BadPathName => continue,
                error.StreamTooLong => return error.EntryTooLarge,
                else => return err,
            };
            return .{ .element = i, .name = name, .data = data };
        }
        return null;
    }

    /// The names of all class files. One can come more than once.
    pub fn classFiles(p: *const ClassPath, diag: *Diag) ![]const []const u8 {
        var out: std.ArrayList([]const u8) = .empty;
        for (p.elements, 0..) |*element, i| {
            if (element.archive == null) {
                try p.addClassFiles(&out, i, "", 0, diag);
                continue;
            }
            var names = element.files.keyIterator();
            while (names.next()) |name| if (std.mem.endsWith(u8, name.*, ".class")) try out.append(p.arena, name.*);
        }
        diag.at = .{};
        std.mem.sort([]const u8, out.items, {}, struct {
            fn lessThan(_: void, a: []const u8, b: []const u8) bool {
                return std.mem.lessThan(u8, a, b);
            }
        }.lessThan);
        return out.items;
    }

    fn addClassFiles(p: *const ClassPath, out: *std.ArrayList([]const u8), at: usize, name: []const u8, depth: usize, diag: *Diag) !void {
        diag.at = p.location(at, name);
        // A link can lead back to where it is.
        if (depth > 100) return error.ClassPathTooLong;
        const io = p.io.?;
        const label = p.elements[at].label;
        var dir = try Io.Dir.cwd().openDir(io, try std.fmt.allocPrint(p.arena, "{s}/{s}", .{ if (label.len == 0) "/" else label, name }), .{ .iterate = true });
        defer dir.close(io);
        var it = dir.iterate();
        while (try it.next(io)) |file| {
            const stat = dir.statFile(io, file.name, .{}) catch |err| switch (err) {
                error.FileNotFound => continue,
                else => return err,
            };
            const full = try std.fmt.allocPrint(p.arena, "{s}{s}{s}", .{ name, if (name.len == 0) "" else "/", file.name });
            if (stat.kind == .directory) try p.addClassFiles(out, at, full, depth + 1, diag) else if (std.mem.endsWith(u8, full, ".class")) try out.append(p.arena, full);
        }
    }

    /// What `Class.getResourceAsStream` can find, in the form that runtime.c
    /// reads: `resource` there says what the numbers are. With `same_names`,
    /// also those that another one on the class path hides.
    pub fn resources(p: *const ClassPath, same_names: bool, diag: *Diag) ![]const u8 {
        var all: Resources = .{ .path = p, .diag = diag, .same_names = same_names };
        if (p.graph) |*g| {
            for (g.modules, 0..) |*m, number| {
                all.module = number;
                try all.addElement(m.element);
            }
        } else for (0..p.elements.len) |i| try all.addElement(i);
        diag.at = .{};
        return all.write();
    }

    /// Names a file in an element. The caller of zjar knows the JAR.
    pub fn location(p: *const ClassPath, element: usize, name: []const u8) diagnostic.Location {
        const e = &p.elements[element];
        return .{ .entry = name, .container = if (element == 0) null else e.label, .directory = e.archive == null };
    }

    /// Only the JAR, whatever its manifest names.
    pub fn ofJar(arena: Allocator, bytes: []const u8, diag: *Diag) !ClassPath {
        var b: Builder = .{ .arena = arena, .io = undefined, .diag = diag };
        try b.addJar(null, bytes, null, .path);
        return .{ .arena = arena, .elements = b.elements.items };
    }
};

/// Opens the JAR `path` with the contents `bytes`, what it names and `extra`,
/// a list with `:` between the files. With a module path it is a module.
/// `main_class` is the one to start if not that of the manifest.
pub fn open(arena: Allocator, io: Io, path: []const u8, bytes: []const u8, extra: ?[]const u8, module_path: ?[]const u8, main_class: ?[]const u8, diag: *Diag) !ClassPath {
    if (module_path) |list| return openModules(arena, io, path, bytes, list, extra, diag);
    var b: Builder = .{ .arena = arena, .io = io, .diag = diag };
    const real = try Io.Dir.cwd().realPathFileAlloc(io, path, arena);
    try b.seen.put(arena, real, {});
    try b.addJar(null, bytes, std.fs.path.dirname(real).?, .path);
    if (extra) |list| try b.addFiles(list, Builder.addFile);
    const start = try b.addNested(main_class);
    return .{ .arena = arena, .io = io, .elements = b.elements.items, .missing = b.missing.items, .start = start };
}

fn openModules(arena: Allocator, io: Io, path: []const u8, bytes: []const u8, others: []const u8, extra: ?[]const u8, diag: *Diag) !ClassPath {
    var b: Builder = .{ .arena = arena, .io = io, .diag = diag };
    if (!std.mem.endsWith(u8, path, ".jar")) return error.UnsupportedModule;
    try b.addJar(null, bytes, null, .module);
    var all: std.ArrayList(modules.Module) = .empty;
    try all.append(arena, try b.moduleOf(0, std.fs.path.basename(path)));
    b.found = &all;
    try b.addFiles(others, Builder.addModules);
    const first = b.elements.items.len;
    diag.at = .{};
    const graph = try modules.resolve(arena, all.items, &diag.at.detail);
    for (graph.modules) |*m| {
        const element = &b.elements.items[m.element];
        if (element.archive) |*archive| try b.checkSignature(archive, if (m.element == 0) null else element.label);
    }
    if (extra) |list| try b.addFiles(list, Builder.addFile);
    return .{ .arena = arena, .io = io, .elements = b.elements.items, .missing = b.missing.items, .graph = graph, .first = first };
}

const Resource = struct {
    /// As in runtime.c.
    kind: enum(i64) { stored, deflated, in_directory, directory, in_module_directory },
    data: []const u8,
    /// A byte for each number of a module that asks (`Classes.moduleNumber`):
    /// whether it finds the file. Empty if all do.
    callers: []const u8 = "",
};

const Resources = struct {
    path: *const ClassPath,
    diag: *Diag,
    /// The module that has the files, if the program has modules.
    module: ?usize = null,
    /// By the number of the module and the name, in the order of the table.
    found: std.StringArrayHashMapUnmanaged(Resource) = .empty,
    bytes: usize = 0,
    same_names: bool,
    /// What this element of the class path has, if that matters.
    here: std.StringHashMapUnmanaged(void) = .empty,

    const number_size = 4;

    fn keyOf(r: *const Resources, name: []const u8) error{OutOfMemory}![]const u8 {
        var number: [number_size]u8 = undefined;
        std.mem.writeInt(u32, &number, if (r.module) |i| @intCast(i + 2) else 1, .big);
        return std.mem.concat(r.path.arena, u8, &.{ &number, name });
    }

    fn addElement(r: *Resources, at: usize) !void {
        r.here.clearRetainingCapacity();
        if (r.path.elements[at].archive == null) try r.addDirectory(at, "", 0) else try r.addArchive(at);
    }

    /// Whether a file with this name would not be found.
    fn has(r: *const Resources, name: []const u8) !bool {
        return if (r.same_names) r.here.contains(name) else r.found.contains(try r.keyOf(name));
    }

    /// The first file on the class path that has a name wins.
    fn add(r: *Resources, name: []const u8, resource: Resource) !void {
        var known = try r.found.getOrPut(r.path.arena, try r.keyOf(name));
        if (r.same_names and (try r.here.getOrPut(r.path.arena, name)).found_existing) return;
        var before: usize = 1;
        while (known.found_existing) : (before += 1) {
            if (!r.same_names) return;
            known = try r.found.getOrPut(r.path.arena, try r.keyOf(try std.fmt.allocPrint(r.path.arena, "{s}\x00{d}", .{ name, before })));
        }
        known.value_ptr.* = resource;
        known.value_ptr.callers = try r.callersOf(name);
        r.bytes += name.len + resource.data.len + known.value_ptr.callers.len;
        if (r.bytes > max_bytes) return error.ClassPathTooLong;
    }

    /// Other modules find a file in a package only if that is open to them.
    fn callersOf(r: *const Resources, name: []const u8) error{OutOfMemory}![]const u8 {
        const module = r.module orelse return "";
        const g = &r.path.graph.?;
        const package = modules.packageOf(name);
        if (std.mem.endsWith(u8, name, "/") or !g.modules[module].packages.contains(package)) return "";
        const callers = try r.path.arena.alloc(u8, g.modules.len + 2);
        for (callers, 0..) |*finds, number| finds.* = @intFromBool(g.opened(if (number < 2) null else number - 2, module, package));
        return callers;
    }

    fn addArchive(r: *Resources, at: usize) !void {
        const element = &r.path.elements[at];
        const entries = element.archive.?.entries;
        for (entries) |*entry| try r.addEntry(at, entry, false);
        // Java finds `images/` as `images` too, if nothing else has that name.
        for (entries) |*entry| if (std.mem.endsWith(u8, entry.name, "/")) try r.addEntry(at, entry, true);
    }

    fn addEntry(r: *Resources, at: usize, entry: *const zip.Entry, without_slash: bool) !void {
        const element = &r.path.elements[at];
        const versioned = element.nameOf(entry) orelse "";
        // Every entry has its own name too, and nothing in META-INF versions.
        const names = [_][]const u8{ versioned, if (element.multi_release and !std.mem.startsWith(u8, entry.name, "META-INF/")) "" else entry.name };
        for (names, 0..) |name, n| {
            if (name.len == 0 or std.mem.endsWith(u8, name, ".class")) continue;
            if (n == 0 and entry.name.ptr != name.ptr and std.mem.startsWith(u8, name, "META-INF/")) continue;
            const key = if (without_slash) name[0 .. name.len - 1] else name;
            if (key.len == 0 or try r.has(key)) continue;
            r.diag.at = r.path.location(at, entry.name);
            try r.add(key, .{ .kind = if (entry.method == .stored) .stored else .deflated, .data = try element.archive.?.read(r.path.arena, entry) });
        }
    }

    /// Java gives a list of the files for a directory, which zjar refuses when
    /// the program asks for it.
    fn addDirectory(r: *Resources, at: usize, name: []const u8, depth: usize) !void {
        const arena = r.path.arena;
        const io = r.path.io.?;
        const label = r.path.elements[at].label;
        r.diag.at = r.path.location(at, name);
        // A link can lead back to where it is.
        if (depth > 100) return error.ClassPathTooLong;
        try r.add(name, .{ .kind = .directory, .data = "" });
        if (name.len != 0) try r.add(try std.mem.concat(arena, u8, &.{ name, "/" }), .{ .kind = .directory, .data = "" });
        var dir = try Io.Dir.cwd().openDir(io, try std.fmt.allocPrint(arena, "{s}/{s}", .{ if (label.len == 0) "/" else label, name }), .{ .iterate = true });
        defer dir.close(io);
        var it = dir.iterate();
        while (try it.next(io)) |file| {
            const full = try std.fmt.allocPrint(arena, "{s}{s}{s}", .{ name, if (name.len == 0) "" else "/", file.name });
            // Java ignores a link to nothing.
            const stat = dir.statFile(io, file.name, .{}) catch |err| switch (err) {
                error.FileNotFound => continue,
                else => return err,
            };
            if (stat.kind == .directory) {
                try r.addDirectory(at, full, depth + 1);
            } else if (stat.kind == .file and !std.mem.endsWith(u8, full, ".class") and !try r.has(full)) {
                r.diag.at = r.path.location(at, full);
                const limits: zip.Limits = .{};
                const data = dir.readFileAlloc(io, file.name, arena, .limited(limits.max_entry_bytes)) catch |err| switch (err) {
                    error.StreamTooLong => return error.EntryTooLarge,
                    else => return err,
                };
                try r.add(full, .{ .kind = if (r.module == null) .in_directory else .in_module_directory, .data = data });
            }
        }
    }

    fn write(r: *Resources) error{OutOfMemory}![]const u8 {
        const arena = r.path.arena;
        const Names = struct {
            keys: []const []const u8,
            pub fn lessThan(names: @This(), a: usize, b: usize) bool {
                return std.mem.lessThan(u8, names.keys[a], names.keys[b]);
            }
        };
        r.found.sort(Names{ .keys = r.found.keys() });
        const table = 8 + 7 * 8 * r.found.count();
        var numbers: std.ArrayList(u8) = .empty;
        var bytes: std.ArrayList(u8) = .empty;
        try numbers.appendSlice(arena, &std.mem.toBytes(@as(i64, @intCast(r.found.count()))));
        for (r.found.keys(), r.found.values()) |key, resource| {
            const name = key[number_size..];
            const at = table + bytes.items.len;
            const callers = if (resource.callers.len == 0) 0 else at + name.len + resource.data.len;
            for ([_]usize{ std.mem.readInt(u32, key[0..number_size], .big), at, name.len, at + name.len, resource.data.len, @intCast(@backingInt(resource.kind)), callers }) |number|
                try numbers.appendSlice(arena, &std.mem.toBytes(@as(i64, @intCast(number))));
            for ([_][]const u8{ name, resource.data, resource.callers }) |part| try bytes.appendSlice(arena, part);
        }
        return std.mem.concat(arena, u8, &.{ numbers.items, bytes.items });
    }
};

const Builder = struct {
    arena: Allocator,
    io: Io,
    diag: *Diag,
    elements: std.ArrayList(Element) = .empty,
    missing: std.ArrayList([]const u8) = .empty,
    seen: std.StringHashMapUnmanaged(void) = .empty,
    bytes: usize = 0,
    /// The modules so far, those of the module path in its order.
    found: *std.ArrayList(modules.Module) = undefined,

    fn addFiles(b: *Builder, list: []const u8, comptime addOne: fn (*Builder, []const u8) anyerror!void) !void {
        var it = std.mem.splitScalar(u8, list, ':');
        while (it.next()) |file| {
            // Java takes an empty name for the current directory.
            if (file.len == 0) {
                b.diag.at = .{ .detail = "(an empty name)" };
                return error.ClassPathUnsupported;
            }
            try addOne(b, file);
        }
    }

    /// An element of the module path: a JAR, the directory of a module, or a
    /// directory that has those.
    fn addModules(b: *Builder, file: []const u8) anyerror!void {
        b.diag.at = .{ .container = file };
        const path = if (std.mem.eql(u8, file, "/")) file else std.mem.trimEnd(u8, file, "/");
        if (try b.addModule(path)) |m| return b.keep(m);
        var dir = Io.Dir.cwd().openDir(b.io, path, .{ .iterate = true }) catch |err| switch (err) {
            error.NotDir => return error.UnsupportedModule,
            else => return err,
        };
        defer dir.close(b.io);
        const before = b.found.items.len;
        var here: std.StringHashMapUnmanaged(void) = .empty;
        var it = dir.iterate();
        while (try it.next(b.io)) |one| {
            const label = try std.fmt.allocPrint(b.arena, "{s}/{s}", .{ path, one.name });
            const m = (try b.addModule(label)) orelse continue;
            if ((try here.getOrPut(b.arena, m.name)).found_existing) {
                b.diag.at = .{ .container = path, .detail = m.name };
                return error.DuplicateModule;
            }
            try b.keep(m);
        }
        // The file system has the files in any order.
        std.mem.sort(modules.Module, b.found.items[before..], {}, struct {
            fn lessThan(_: void, one: modules.Module, other: modules.Module) bool {
                return std.mem.lessThan(u8, one.name, other.name);
            }
        }.lessThan);
    }

    /// The first module with a name is the one that counts.
    fn keep(b: *Builder, m: modules.Module) !void {
        for (b.found.items) |*before| if (std.mem.eql(u8, before.name, m.name)) return;
        try b.found.append(b.arena, m);
    }

    /// The module that is at `path`, if there is one.
    fn addModule(b: *Builder, path: []const u8) !?modules.Module {
        const at = b.elements.items.len;
        b.diag.at = .{ .container = path };
        switch ((try Io.Dir.cwd().statFile(b.io, path, .{})).kind) {
            .directory => {
                if (!b.isKind(try std.fmt.allocPrint(b.arena, "{s}/module-info.class", .{path}), .file)) return null;
                try b.add(.{ .label = path, .archive = null });
            },
            .file => {
                if (!std.mem.endsWith(u8, path, ".jar")) return null;
                try b.addJar(path, try b.readJar(path), null, .module);
            },
            else => return null,
        }
        return try b.moduleOf(at, std.fs.path.basename(path));
    }

    fn moduleOf(b: *Builder, at: usize, file: []const u8) !modules.Module {
        const element = &b.elements.items[at];
        const p: ClassPath = .{ .arena = b.arena, .io = b.io, .elements = b.elements.items };
        var contents: modules.Contents = .{};
        b.diag.at = p.location(at, "module-info.class");
        const archive = if (element.archive) |*archive| archive else {
            var dir = try Io.Dir.cwd().openDir(b.io, element.label, .{ .iterate = true });
            defer dir.close(b.io);
            var walker = try dir.walk(b.arena);
            while (try walker.next(b.io)) |entry| {
                if (entry.kind == .file and entry.basename[0] != '.') try contents.add(b.arena, try b.arena.dupe(u8, entry.path));
            }
            return b.described(at, (try p.readFrom(at, at + 1, "module-info.class", b.diag)).?.data, &contents);
        };
        var names = element.files.keyIterator();
        const described_by = element.files.get("module-info.class");
        while (names.next()) |name| {
            // Of a JAR that has no descriptor, Java looks at the classes.
            const counts = if (described_by == null) std.mem.endsWith(u8, name.*, ".class") else !std.mem.endsWith(u8, name.*, "/");
            if (counts) try contents.add(b.arena, name.*);
        }
        if (described_by) |entry| return b.described(at, try archive.read(b.arena, entry), &contents);
        b.diag.at = .{ .container = if (at == 0) null else element.label };
        const mf = element.manifest;
        var m = try modules.automatic(b.arena, file, if (mf) |of| of.get("Automatic-Module-Name") else null, if (mf) |of| of.mainClass() else null, &contents);
        m.element = at;
        // The services that `META-INF/services` says it has.
        var provides: std.ArrayList([]const u8) = .empty;
        var providers: std.ArrayList([]const []const u8) = .empty;
        var files = element.files.iterator();
        while (files.next()) |file_of| {
            const name = file_of.key_ptr.*;
            if (!std.mem.startsWith(u8, name, services.directory)) continue;
            const service = try b.arena.dupe(u8, name[services.directory.len..]);
            if (!modules.isName(service, '.')) continue;
            std.mem.replaceScalar(u8, service, '.', '/');
            b.diag.at = p.location(at, name);
            const named = try modules.provides(b.arena, &m, try archive.read(b.arena, file_of.value_ptr.*));
            if (named.len == 0) continue;
            try provides.append(b.arena, service);
            try providers.append(b.arena, named);
        }
        m.provides = provides.items;
        m.providers = providers.items;
        return m;
    }

    fn described(b: *Builder, at: usize, data: []const u8, contents: *const modules.Contents) !modules.Module {
        var cdiag: classfile.Diagnostic = .{};
        const cf = classfile.parse(b.arena, data, &cdiag) catch |err| {
            b.diag.at.class_file_offset = cdiag.offset;
            return err;
        };
        var m = try modules.read(b.arena, &cf, contents);
        m.element = at;
        return m;
    }

    fn checkSignature(b: *Builder, archive: *const zip.Archive, label: ?[]const u8) !void {
        for (archive.entries) |entry| if (isSignature(entry.name)) {
            b.diag.at = .{ .entry = entry.name, .container = label };
            return error.SignedArchive;
        };
    }

    /// A file of `--class-path`. Unlike Java, zjar wants it to be there.
    fn addFile(b: *Builder, file: []const u8) anyerror!void {
        b.diag.at = .{ .container = file };
        const cwd = Io.Dir.cwd();
        const real = try cwd.realPathFileAlloc(b.io, file, b.arena);
        if ((try cwd.statFile(b.io, real, .{})).kind == .directory) return b.addDirectory(file, real);
        if (try b.known(real)) return;
        try b.addJar(file, try b.readJar(real), std.fs.path.dirname(real).?, .path);
    }

    fn addDirectory(b: *Builder, label: []const u8, real: []const u8) !void {
        if (try b.known(try std.mem.concat(b.arena, u8, &.{ real, "/" }))) return;
        try b.add(.{ .label = std.mem.trimEnd(u8, label, "/"), .archive = null });
    }

    fn known(b: *Builder, path: []const u8) !bool {
        return (try b.seen.getOrPut(b.arena, path)).found_existing;
    }

    fn add(b: *Builder, element: Element) !void {
        if (b.elements.items.len == max_elements) return error.ClassPathTooLong;
        try b.elements.append(b.arena, element);
    }

    fn indexFiles(b: *Builder, at: usize) !void {
        const e = &b.elements.items[at];
        for (e.archive.?.entries) |*entry| {
            if (!e.multi_release) {
                try e.files.put(b.arena, entry.name, entry);
                continue;
            }
            const file = split(entry.name) orelse continue;
            const kept = try e.files.getOrPut(b.arena, file.name);
            if (!kept.found_existing or split(kept.value_ptr.*.name).?.version < file.version) kept.value_ptr.* = entry;
        }
    }

    fn readJar(b: *Builder, path: []const u8) ![]u8 {
        const limits: zip.Limits = .{};
        const data = Io.Dir.cwd().readFileAlloc(b.io, path, b.arena, .limited(limits.max_archive_bytes)) catch |err| switch (err) {
            error.StreamTooLong => return error.ArchiveTooLarge,
            else => return err,
        };
        b.bytes += data.len;
        if (b.bytes > max_bytes) return error.ClassPathTooLong;
        return data;
    }

    /// Adds a JAR and then the files that its manifest names, which are
    /// relative to `dir`. `label` is null for the JAR of the program. For a
    /// module, what its manifest names does not count.
    fn addJar(b: *Builder, label: ?[]const u8, bytes: []const u8, directory: ?[]const u8, of: enum { path, module }) anyerror!void {
        const manifest_name = "META-INF/MANIFEST.MF";
        var failed: ?[]const u8 = null;
        const archive = zip.open(b.arena, bytes, .{}, &failed) catch |err| {
            b.diag.at = .{ .entry = failed, .container = label };
            return err;
        };
        if (directory != null) try b.checkSignature(&archive, label);
        const at = b.elements.items.len;
        try b.add(.{ .label = label orelse "", .archive = archive });
        const entry = archive.find(manifest_name) orelse return b.indexFiles(at);
        b.diag.at = .{ .entry = manifest_name, .container = label };
        const data = try archive.read(b.arena, entry);
        var line: usize = 0;
        const mf = manifest.parse(b.arena, data, &line) catch |err| {
            b.diag.at.line = line;
            return err;
        };
        b.elements.items[at].manifest = mf;
        // `openModules` looks for signatures when it knows which modules count.
        std.debug.assert(of == .path or directory == null);
        if (mf.get("Multi-Release")) |v| b.elements.items[at].multi_release = std.ascii.eqlIgnoreCase(v, "true");
        try b.indexFiles(at);
        const dir = directory orelse return;
        // `java -jar` starts something else before the main class, or instead.
        if (label == null) for ([_][]const u8{ "Launcher-Agent-Class", "JavaFX-Application-Class" }) |name| if (mf.get(name) != null) {
            b.diag.at.detail = name;
            return error.UnsupportedHeader;
        };
        const named = mf.get("Class-Path") orelse "";
        var it = std.mem.tokenizeAny(u8, named, " \t\n\r\x0c");
        while (it.next()) |url| {
            b.diag.at = .{ .entry = manifest_name, .container = label, .detail = url };
            const path = try resolve(b.arena, dir, url);
            if (path[path.len - 1] == '/') {
                if (b.isKind(path, .directory)) try b.addDirectory(path, path[0 .. path.len - 1]) else try b.missing.append(b.arena, path);
            } else if (!b.isKind(path, .file)) {
                try b.missing.append(b.arena, path);
            } else if (!try b.known(path)) {
                b.diag.at = .{ .container = path };
                try b.addJar(path, try b.readJar(path), std.fs.path.dirname(path).?, .path);
            }
        }
        b.diag.at = .{};
    }

    /// Adds what the launcher of Spring Boot takes from the JAR of the program,
    /// if the program starts with it: the directory with its classes and the
    /// JARs, in their order in the archive. Its class loader asks that of the
    /// class path first and does not look at `Class-Path` in those JARs.
    fn addNested(b: *Builder, main_class: ?[]const u8) !?[]const u8 {
        const mf = b.elements.items[0].manifest orelse return null;
        const launcher = main_class orelse mf.mainClass() orelse return null;
        if (!std.mem.startsWith(u8, launcher, launchers)) return null;
        b.diag.at = .{ .entry = "META-INF/MANIFEST.MF", .detail = launcher };
        if (!std.mem.eql(u8, launcher, launchers ++ "JarLauncher") and !std.mem.eql(u8, launcher, launchers ++ "launch.JarLauncher")) return error.UnsupportedLayout;
        const start = mf.get("Start-Class") orelse {
            b.diag.at.detail = "(no Start-Class)";
            return error.UnsupportedLayout;
        };
        if (mf.sealed or b.elements.items[0].multi_release) {
            b.diag.at.detail = if (mf.sealed) "Sealed" else "Multi-Release";
            return error.UnsupportedLayout;
        }
        const outer = b.elements.items[0].archive.?;
        for (outer.entries) |*entry| {
            b.diag.at = .{ .entry = entry.name };
            if (std.mem.eql(u8, entry.name, nested_classes)) {
                var inside: std.ArrayList(zip.Entry) = .empty;
                for (outer.entries) |one| {
                    if (one.name.len == nested_classes.len or !std.mem.startsWith(u8, one.name, nested_classes)) continue;
                    try inside.append(b.arena, one);
                    inside.items[inside.items.len - 1].name = one.name[nested_classes.len..];
                }
                try b.add(.{ .label = nested_classes[0 .. nested_classes.len - 1], .archive = .{ .bytes = outer.bytes, .entries = inside.items } });
                try b.indexFiles(b.elements.items.len - 1);
            } else if (std.mem.startsWith(u8, entry.name, "BOOT-INF/lib/") and !entry.isDirectory()) {
                // The launcher reads them where they are.
                if (entry.method != .stored) return error.UnsupportedLayout;
                b.bytes += entry.uncompressed_size;
                if (b.bytes > max_bytes) return error.ClassPathTooLong;
                const at = b.elements.items.len;
                try b.addJar(entry.name, try outer.read(b.arena, entry), null, .path);
                try b.checkSignature(&b.elements.items[at].archive.?, entry.name);
            }
        }
        b.diag.at = .{};
        return start;
    }

    fn isKind(b: *Builder, path: []const u8, kind: Io.File.Kind) bool {
        const stat = Io.Dir.cwd().statFile(b.io, path, .{}) catch return false;
        return stat.kind == kind;
    }
};

/// Java checks such a JAR against its signatures, which zjar does not do.
fn isSignature(name: []const u8) bool {
    const dir = "META-INF/";
    return name.len > dir.len and std.ascii.eqlIgnoreCase(name[0..dir.len], dir) and
        std.mem.indexOfScalar(u8, name[dir.len..], '/') == null and std.ascii.endsWithIgnoreCase(name, ".SF");
}

/// The path that a relative URL in `Class-Path` names, with `/` at the end
/// for a directory. `dir` is the directory of the JAR.
fn resolve(arena: Allocator, dir: []const u8, url: []const u8) ![]const u8 {
    // Java ignores most other URLs, and takes no file with a query.
    if (std.mem.indexOfAny(u8, url, ":?#\x00") != null or std.mem.indexOf(u8, url, "//") != null) return error.ClassPathUnsupported;
    var segments: std.ArrayList([]const u8) = .empty;
    if (url[0] != '/') {
        var it = std.mem.tokenizeScalar(u8, dir, '/');
        while (it.next()) |segment| try segments.append(arena, segment);
    }
    const base = segments.items.len;
    var last_is_directory = false;
    var it = std.mem.splitScalar(u8, if (url[0] == '/') url[1..] else url, '/');
    // The segments of `dir` are as in the file system, those of the URL not.
    var encoded = base;
    while (it.next()) |segment| {
        last_is_directory = true;
        if (std.mem.eql(u8, segment, "..")) {
            _ = segments.pop();
            encoded = @min(encoded, segments.items.len);
        } else if (segment.len != 0 and !std.mem.eql(u8, segment, ".")) {
            try segments.append(arena, segment);
            last_is_directory = false;
        }
    }
    var out: std.ArrayList(u8) = .empty;
    for (segments.items, 0..) |segment, i| {
        try out.append(arena, '/');
        try out.appendSlice(arena, if (i < encoded) segment else try decode(arena, segment));
    }
    if (last_is_directory or out.items.len == 0) try out.append(arena, '/');
    return out.items;
}

/// Replaces `%41` by `A`.
fn decode(arena: Allocator, segment: []const u8) ![]const u8 {
    var out: std.ArrayList(u8) = .empty;
    var rest = segment;
    while (rest.len != 0) {
        if (rest[0] != '%') {
            try out.append(arena, rest[0]);
            rest = rest[1..];
            continue;
        }
        if (rest.len < 3) return error.ClassPathUnsupported;
        var byte: [1]u8 = undefined;
        _ = std.fmt.hexToBytes(&byte, rest[1..3]) catch return error.ClassPathUnsupported;
        if (byte[0] == 0) return error.ClassPathUnsupported;
        try out.append(arena, byte[0]);
        rest = rest[3..];
    }
    if (!std.unicode.utf8ValidateSlice(out.items)) return error.ClassPathUnsupported;
    return out.items;
}

const t = std.testing;

test "URLs in Class-Path" {
    var arena_state: std.heap.ArenaAllocator = .init(t.allocator);
    defer arena_state.deinit();
    const arena = arena_state.allocator();
    for ([_][2][]const u8{
        .{ "a.jar", "/x/y%20/a.jar" },
        .{ "./a.jar", "/x/y%20/a.jar" },
        .{ "l/../a.jar", "/x/y%20/a.jar" },
        .{ "../a%20b.jar", "/x/a b.jar" },
        .{ "../y%2520/%41", "/x/y%20/A" },
        .{ "/lib/%C3%A9.jar", "/lib/\u{e9}.jar" },
        .{ "../../../../a.jar", "/a.jar" },
        .{ "lib/", "/x/y%20/lib/" },
        .{ "lib/.", "/x/y%20/lib/" },
        .{ "lib/..", "/x/y%20/" },
        .{ ".", "/x/y%20/" },
        .{ "../..", "/" },
        .{ "...", "/x/y%20/..." },
    }) |case| try t.expectEqualStrings(case[1], try resolve(arena, "/x/y%20", case[0]));
    for ([_][]const u8{ "http://h/a.jar", "file:a.jar", "//h/a.jar", "a//../b.jar", "a.jar?x", "a.jar#x", "%", "%4", "%zz", "%+1", "%00", "%E9" }) |url|
        try t.expectError(error.ClassPathUnsupported, resolve(arena, "/x", url));
}

test "names in a multi-release JAR" {
    for ([_]struct { []const u8, u8, []const u8 }{
        .{ "a/B.class", 0, "a/B.class" },
        .{ "META-INF/versions/8/a/B.class", 8, "a/B.class" },
        .{ "META-INF/versions/17/a/B.class", 17, "a/B.class" },
        .{ "META-INF/version/17/a", 0, "META-INF/version/17/a" },
    }) |case| {
        const got = split(case[0]).?;
        try t.expectEqual(case[1], got.version);
        try t.expectEqualStrings(case[2], got.name);
    }
    for ([_][]const u8{ "7", "18", "09", "017", "+9", "x", "", "170" }) |version| {
        var buffer: [64]u8 = undefined;
        try t.expect(split(try std.fmt.bufPrint(&buffer, "META-INF/versions/{s}/a/B.class", .{version})) == null);
    }
    try t.expect(split("META-INF/versions/9") == null);
}

test "signatures" {
    for ([_][]const u8{ "META-INF/A.SF", "meta-inf/a.sf" }) |name| try t.expect(isSignature(name));
    for ([_][]const u8{ "META-INF/A.RSA", "META-INF/x/A.SF", "A.SF", "META-INF/" }) |name| try t.expect(!isSignature(name));
}
