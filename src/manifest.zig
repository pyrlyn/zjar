//! Parser for the main section of `META-INF/MANIFEST.MF` (plan.md section 2).
//!
//! Follows the JAR File Specification: lines end in CRLF, LF or CR; a line
//! that starts with a single space continues the previous header; the main
//! section ends at the first blank line. A last line without a line end is
//! ignored, as Java ignores it. Header names are compared
//! case-insensitively. Duplicate names in the main section are refused rather
//! than resolved by guessing which one wins.

const std = @import("std");

pub const Error = error{
    InvalidHeader,
    InvalidHeaderName,
    ContinuationWithoutHeader,
    UnterminatedContinuation,
    DuplicateHeader,
    InvalidUtf8,
    OutOfMemory,
};

pub const Attribute = struct {
    name: []const u8,
    value: []const u8,
};

pub const Section = struct {
    about: []const u8,
    attributes: []const Attribute,
};

pub const Manifest = struct {
    arena: std.heap.ArenaAllocator,
    attributes: []const Attribute,
    /// The attributes of a section come in order, after the name of what it is about.
    sections: []const Section = &.{},
    /// Whether any section says that a package is sealed.
    sealed: bool = false,

    pub fn deinit(m: *Manifest) void {
        m.arena.deinit();
        m.* = undefined;
    }

    pub fn get(m: *const Manifest, name: []const u8) ?[]const u8 {
        for (m.attributes) |a| {
            if (std.ascii.eqlIgnoreCase(a.name, name)) return a.value;
        }
        return null;
    }

    /// What counts for a package, whose name has slashes: of several that say it, the last.
    pub fn ofPackage(m: *const Manifest, package: []const u8, name: []const u8) ?[]const u8 {
        var found = m.get(name);
        for (m.sections) |section| {
            const about = section.about;
            if (about.len != package.len + 1 or about[package.len] != '/' or !std.mem.startsWith(u8, about, package)) continue;
            for (section.attributes) |a| if (std.ascii.eqlIgnoreCase(a.name, name)) {
                found = a.value;
            };
        }
        return found;
    }

    /// `Main-Class` as the Java launcher uses it: without the whitespace
    /// and control characters around the name (`String.trim`).
    pub fn mainClass(m: *const Manifest) ?[]const u8 {
        var name = m.get("Main-Class") orelse return null;
        while (name.len != 0 and name[0] <= ' ') name = name[1..];
        while (name.len != 0 and name[name.len - 1] <= ' ') name = name[0 .. name.len - 1];
        return name;
    }
};

fn seals(name: []const u8, value: []const u8) bool {
    return std.ascii.eqlIgnoreCase(name, "Sealed") and !std.ascii.eqlIgnoreCase(value, "false");
}

fn validName(name: []const u8) bool {
    if (name.len == 0 or name.len > 70) return false;
    for (name) |c| {
        if (!(std.ascii.isAlphanumeric(c) or c == '-' or c == '_')) return false;
    }
    return true;
}

/// Splits `bytes` into logical lines (any of CRLF, LF, CR).
const LineIter = struct {
    bytes: []const u8,
    pos: usize = 0,
    line_no: usize = 0,
    /// Whether the last line returned had a line end.
    terminated: bool = true,

    fn next(it: *LineIter) ?[]const u8 {
        if (it.pos >= it.bytes.len) return null;
        const start = it.pos;
        while (it.pos < it.bytes.len and it.bytes[it.pos] != '\r' and it.bytes[it.pos] != '\n') it.pos += 1;
        const line = it.bytes[start..it.pos];
        it.terminated = it.pos < it.bytes.len;
        if (it.pos < it.bytes.len) {
            if (it.bytes[it.pos] == '\r' and it.pos + 1 < it.bytes.len and it.bytes[it.pos + 1] == '\n') it.pos += 1;
            it.pos += 1;
        }
        it.line_no += 1;
        return line;
    }
};

/// Parses the main section. On error, `err_line` (if given) receives the
/// 1-based line number of the problem.
pub fn parse(gpa: std.mem.Allocator, bytes: []const u8, err_line: ?*usize) Error!Manifest {
    var arena: std.heap.ArenaAllocator = .init(gpa);
    errdefer arena.deinit();
    const a = arena.allocator();

    if (!std.unicode.utf8ValidateSlice(bytes)) return error.InvalidUtf8;

    var attrs: std.ArrayList(Attribute) = .empty;
    var value: std.ArrayList(u8) = .empty;
    var it: LineIter = .{ .bytes = bytes };
    errdefer if (err_line) |l| {
        l.* = it.line_no;
    };

    while (it.next()) |line| {
        if (line.len == 0) break; // end of main section
        if (!it.terminated) {
            // Java 17 refuses the manifest only when the line continues another.
            if (line[0] == ' ') return error.UnterminatedContinuation;
            break;
        }
        if (line[0] == ' ') {
            if (attrs.items.len == 0) return error.ContinuationWithoutHeader;
            try value.appendSlice(a, line[1..]);
            attrs.items[attrs.items.len - 1].value = value.items;
            continue;
        }
        const colon = std.mem.indexOf(u8, line, ": ") orelse return error.InvalidHeader;
        const name = line[0..colon];
        if (!validName(name)) return error.InvalidHeaderName;
        for (attrs.items) |prev| {
            if (std.ascii.eqlIgnoreCase(prev.name, name)) return error.DuplicateHeader;
        }
        value = .empty;
        try value.appendSlice(a, line[colon + 2 ..]);
        try attrs.append(a, .{ .name = name, .value = value.items });
    }

    var sealed = false;
    for (attrs.items) |attr| sealed = sealed or seals(attr.name, attr.value);
    const main = try attrs.toOwnedSlice(a);
    var sections: std.ArrayList(Section) = .empty;
    var inside = false;
    var about: []const u8 = "";
    while (true) {
        const line = it.next() orelse "";
        if (line.len == 0 or !it.terminated) {
            if (inside) try sections.append(a, .{ .about = about, .attributes = try attrs.toOwnedSlice(a) });
            inside = false;
            if (it.pos >= bytes.len) break;
            continue;
        }
        if (line[0] == ' ') {
            if (!inside) return error.ContinuationWithoutHeader;
            try value.appendSlice(a, line[1..]);
            if (attrs.items.len == 0) about = value.items else attrs.items[attrs.items.len - 1].value = value.items;
            continue;
        }
        const colon = std.mem.indexOf(u8, line, ": ") orelse return error.InvalidHeader;
        const name = line[0..colon];
        if (!validName(name)) return error.InvalidHeaderName;
        value = .empty;
        try value.appendSlice(a, line[colon + 2 ..]);
        if (inside) {
            try attrs.append(a, .{ .name = name, .value = value.items });
        } else {
            if (!std.ascii.eqlIgnoreCase(name, "Name")) return error.InvalidHeader;
            inside = true;
            about = value.items;
        }
    }
    for (sections.items) |section| for (section.attributes) |attr| {
        sealed = sealed or seals(attr.name, attr.value);
    };
    return .{ .arena = arena, .attributes = main, .sections = try sections.toOwnedSlice(a), .sealed = sealed };
}

const t = std.testing;

test "CRLF manifest with folded Main-Class" {
    var m = try parse(t.allocator, "Manifest-Version: 1.0\r\nCreated-By: 17 (Eclipse Adoptium)\r\nMain-Class: com.example.very.long.pack\r\n age.Main\r\n\r\nName: x\r\nFoo: bar\r\n", null);
    defer m.deinit();
    try t.expectEqualStrings("com.example.very.long.package.Main", m.get("main-class").?);
    try t.expectEqualStrings("1.0", m.get("Manifest-Version").?);
    // Per-entry sections after the blank line are not part of the main section.
    try t.expect(m.get("Foo") == null);
    try t.expectEqual(@as(usize, 3), m.attributes.len);
}

test "LF and CR line endings" {
    var m1 = try parse(t.allocator, "Main-Class: A\nMulti-Release: true\n", null);
    defer m1.deinit();
    try t.expectEqualStrings("true", m1.get("Multi-Release").?);
    var m2 = try parse(t.allocator, "Main-Class: A\rClass-Path: lib/x.jar\r", null);
    defer m2.deinit();
    try t.expectEqualStrings("lib/x.jar", m2.get("class-path").?);
    try t.expectEqualStrings("A", m2.get("Main-Class").?);
}

test "a last line without a line end is ignored" {
    var m = try parse(t.allocator, "Created-By: x\nMain-Class: A", null);
    defer m.deinit();
    try t.expectEqualStrings("x", m.get("Created-By").?);
    try t.expect(m.mainClass() == null);
    var line: usize = 0;
    try t.expectError(error.UnterminatedContinuation, parse(t.allocator, "Main-Class: A\n B", &line));
    try t.expectEqual(@as(usize, 2), line);
    // Only the main section counts.
    var sections = try parse(t.allocator, "Main-Class: A\n\nName: x\n y", null);
    defer sections.deinit();
    try t.expectEqualStrings("A", sections.mainClass().?);
}

test "Main-Class is trimmed as the Java launcher trims it" {
    var m = try parse(t.allocator, "Main-Class:  com.example.Main \t\r\nCreated-By:  x \r\n", null);
    defer m.deinit();
    try t.expectEqualStrings("com.example.Main", m.mainClass().?);
    // Other headers keep their value as written.
    try t.expectEqualStrings(" x ", m.get("Created-By").?);
    var blank = try parse(t.allocator, "Main-Class:  \n", null);
    defer blank.deinit();
    try t.expectEqualStrings("", blank.mainClass().?);
    var none = try parse(t.allocator, "Created-By: x\n", null);
    defer none.deinit();
    try t.expect(none.mainClass() == null);
}

test "a section says more about a package" {
    var m = try parse(t.allocator, "A: main\nSealed: false\n\n\nName: com/\r\n b/\na: one\nA: t\n wo\n\nName: com/b\nA: no\n\nName: com/b/\nSealed: true\n", null);
    defer m.deinit();
    try t.expectEqualStrings("two", m.ofPackage("com/b", "A").?);
    try t.expectEqualStrings("true", m.ofPackage("com/b", "sealed").?);
    try t.expectEqualStrings("main", m.ofPackage("com/c", "A").?);
    try t.expect(m.ofPackage("com/b", "B") == null);
    try t.expect(m.sealed);
    // Java does not start such a JAR.
    for ([_][]const u8{ "garbage\n", "A: no name\n", "Name: a\ngarbage\n", "Name: a\nA:no space\n" }) |section| {
        const text = try std.mem.concat(t.allocator, u8, &.{ "A: main\n\n", section });
        defer t.allocator.free(text);
        if (parse(t.allocator, text, null)) |found| {
            var wrong = found;
            wrong.deinit();
            return error.TestUnexpectedResult;
        } else |_| {}
    }
}

test "multiple continuation lines are joined" {
    var m = try parse(t.allocator, "Class-Path: a.jar\n  b.jar\n  c.jar\n", null);
    defer m.deinit();
    try t.expectEqualStrings("a.jar b.jar c.jar", m.get("Class-Path").?);
}

test "malformed manifests are rejected with a line number" {
    var line: usize = 0;
    try t.expectError(error.InvalidHeader, parse(t.allocator, "Manifest-Version: 1.0\nno colon here\n", &line));
    try t.expectEqual(@as(usize, 2), line);
    try t.expectError(error.InvalidHeader, parse(t.allocator, "Main-Class:A\n", null));
    try t.expectError(error.InvalidHeaderName, parse(t.allocator, "Bad Name: x\n", null));
    try t.expectError(error.ContinuationWithoutHeader, parse(t.allocator, " x\n", null));
    try t.expectError(error.DuplicateHeader, parse(t.allocator, "Main-Class: A\nmain-class: B\n", &line));
    try t.expectEqual(@as(usize, 2), line);
    try t.expectError(error.InvalidUtf8, parse(t.allocator, "Main-Class: \xff\n", null));
}

test "empty manifest has no attributes" {
    var m = try parse(t.allocator, "", null);
    defer m.deinit();
    try t.expectEqual(@as(usize, 0), m.attributes.len);
    try t.expect(m.get("Main-Class") == null);
}
