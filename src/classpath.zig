//! Where the classes of a program come from: the JAR, the files that its
//! `Class-Path` names, and `--class-path`. The order is that of
//! `java -cp app.jar:<class path>`: what a manifest names comes right after
//! its JAR, and the first file that has a class wins.

const std = @import("std");
const Allocator = std.mem.Allocator;
const Io = std.Io;
const zip = @import("zip.zig");
const manifest = @import("manifest.zig");
const diagnostic = @import("diagnostic.zig");

pub const Error = error{
    ClassPathUnsupported,
    ClassPathTooLong,
    UnsupportedHeader,
    SignedArchive,
};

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

const max_elements = 1000;
const max_bytes = 1 << 30;

pub const ClassPath = struct {
    arena: Allocator,
    /// The JAR comes first. Tests that have only a JAR need no `io`.
    io: ?Io = null,
    elements: []const Element,
    /// Files that a manifest names and that are not there. Java ignores them.
    missing: []const []const u8 = &.{},

    pub const Found = struct {
        element: usize,
        /// Where it was in the file.
        name: []const u8,
        data: []const u8,
    };

    /// The bytes of the first file `name`, as `com/example/Main.class`.
    pub fn read(p: *const ClassPath, name: []const u8, diag: *Diag) !?Found {
        for (p.elements, 0..) |*element, i| {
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

    /// What `Class.getResourceAsStream` can find, in the form that runtime.c
    /// reads: `resource` there says what the numbers are.
    pub fn resources(p: *const ClassPath, diag: *Diag) ![]const u8 {
        var all: Resources = .{ .path = p, .diag = diag };
        for (p.elements, 0..) |*element, i| {
            if (element.archive == null) try all.addDirectory(i, "", 0) else try all.addArchive(i);
        }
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
        try b.addJar(null, bytes, null);
        return .{ .arena = arena, .elements = b.elements.items };
    }
};

/// Opens the JAR `path` with the contents `bytes`, what it names and `extra`,
/// a list with `:` between the files.
pub fn open(arena: Allocator, io: Io, path: []const u8, bytes: []const u8, extra: ?[]const u8, diag: *Diag) !ClassPath {
    var b: Builder = .{ .arena = arena, .io = io, .diag = diag };
    const real = try Io.Dir.cwd().realPathFileAlloc(io, path, arena);
    try b.seen.put(arena, real, {});
    try b.addJar(null, bytes, std.fs.path.dirname(real).?);
    if (extra) |list| {
        var it = std.mem.splitScalar(u8, list, ':');
        while (it.next()) |file| {
            // Java takes an empty name for the current directory.
            if (file.len == 0) {
                diag.at = .{ .detail = "(an empty name)" };
                return error.ClassPathUnsupported;
            }
            try b.addFile(file);
        }
    }
    return .{ .arena = arena, .io = io, .elements = b.elements.items, .missing = b.missing.items };
}

const Resource = struct {
    /// As in runtime.c.
    kind: enum(i64) { stored, deflated, in_directory, directory },
    data: []const u8,
};

const Resources = struct {
    path: *const ClassPath,
    diag: *Diag,
    found: std.StringArrayHashMapUnmanaged(Resource) = .empty,
    bytes: usize = 0,

    /// The first file on the class path that has a name wins.
    fn add(r: *Resources, name: []const u8, resource: Resource) !void {
        const known = try r.found.getOrPut(r.path.arena, name);
        if (known.found_existing) return;
        known.value_ptr.* = resource;
        r.bytes += name.len + resource.data.len;
        if (r.bytes > max_bytes) return error.ClassPathTooLong;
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
            if (key.len == 0 or r.found.contains(key)) continue;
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
            } else if (stat.kind == .file and !std.mem.endsWith(u8, full, ".class") and !r.found.contains(full)) {
                r.diag.at = r.path.location(at, full);
                const limits: zip.Limits = .{};
                const data = dir.readFileAlloc(io, file.name, arena, .limited(limits.max_entry_bytes)) catch |err| switch (err) {
                    error.StreamTooLong => return error.EntryTooLarge,
                    else => return err,
                };
                try r.add(full, .{ .kind = .in_directory, .data = data });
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
        const table = 8 + 5 * 8 * r.found.count();
        var numbers: std.ArrayList(u8) = .empty;
        var bytes: std.ArrayList(u8) = .empty;
        try numbers.appendSlice(arena, &std.mem.toBytes(@as(i64, @intCast(r.found.count()))));
        for (r.found.keys(), r.found.values()) |name, resource| {
            const at = table + bytes.items.len;
            for ([_]usize{ at, name.len, at + name.len, resource.data.len, @intCast(@backingInt(resource.kind)) }) |number|
                try numbers.appendSlice(arena, &std.mem.toBytes(@as(i64, @intCast(number))));
            try bytes.appendSlice(arena, name);
            try bytes.appendSlice(arena, resource.data);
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

    /// A file of `--class-path`. Unlike Java, zjar wants it to be there.
    fn addFile(b: *Builder, file: []const u8) !void {
        b.diag.at = .{ .container = file };
        const cwd = Io.Dir.cwd();
        const real = try cwd.realPathFileAlloc(b.io, file, b.arena);
        if ((try cwd.statFile(b.io, real, .{})).kind == .directory) return b.addDirectory(file, real);
        if (try b.known(real)) return;
        try b.addJar(file, try b.readJar(real), std.fs.path.dirname(real).?);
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
    /// relative to `dir`. `label` is null for the JAR of the program.
    fn addJar(b: *Builder, label: ?[]const u8, bytes: []const u8, directory: ?[]const u8) anyerror!void {
        const manifest_name = "META-INF/MANIFEST.MF";
        var failed: ?[]const u8 = null;
        const archive = zip.open(b.arena, bytes, .{}, &failed) catch |err| {
            b.diag.at = .{ .entry = failed, .container = label };
            return err;
        };
        if (directory != null) for (archive.entries) |entry| if (isSignature(entry.name)) {
            b.diag.at = .{ .entry = entry.name, .container = label };
            return error.SignedArchive;
        };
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
                try b.addJar(path, try b.readJar(path), std.fs.path.dirname(path).?);
            }
        }
        b.diag.at = .{};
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
