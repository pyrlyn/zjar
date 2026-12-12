//! Bounded, read-only ZIP reader for JAR input (plan.md section 2, task 2).
//!
//! The whole archive is held in memory as an immutable byte slice. Nothing is
//! extracted to disk and nothing from the archive is executed. The central
//! directory is authoritative; every local header is cross-checked against it.
//!
//! Accepted ZIP features (anything else is refused with a distinct error):
//! - single-disk archives, no ZIP64, no encryption;
//! - compression methods 0 (stored) and 8 (deflated);
//! - data descriptors (general-purpose flag bit 3), because the central
//!   directory carries the sizes and CRC;
//! - no trailing bytes after the end-of-central-directory comment;
//! - entry names that are relative, contain no `..` segment, NUL or backslash,
//!   and are unique.

const std = @import("std");

pub const Limits = struct {
    /// Largest archive accepted, in bytes.
    max_archive_bytes: usize = 256 * 1024 * 1024,
    /// Largest number of central-directory entries.
    max_entries: u32 = 65_535,
    /// Largest declared uncompressed size of one entry.
    max_entry_bytes: u32 = 64 * 1024 * 1024,
    /// Largest sum of declared uncompressed sizes over all entries.
    max_total_bytes: u64 = 1024 * 1024 * 1024,
};

pub const Error = error{
    ArchiveTooLarge,
    NoEndOfCentralDirectory,
    TrailingData,
    MultiDiskUnsupported,
    Zip64Unsupported,
    TooManyEntries,
    CentralDirectoryOutOfBounds,
    BadCentralHeader,
    BadLocalHeader,
    LocalHeaderMismatch,
    EntryOutOfBounds,
    OverlappingEntries,
    EncryptedEntry,
    UnsupportedCompression,
    InvalidEntryName,
    DuplicateEntry,
    EntryTooLarge,
    TotalTooLarge,
    StoredSizeMismatch,
    SizeMismatch,
    CorruptDeflate,
    CrcMismatch,
    OutOfMemory,
};

pub const Method = enum(u16) { stored = 0, deflated = 8 };

pub const Entry = struct {
    name: []const u8,
    method: Method,
    crc32: u32,
    compressed_size: u32,
    uncompressed_size: u32,
    local_header_offset: u32,
    /// Offset of the first compressed byte, computed from the local header.
    data_offset: usize,

    pub fn isDirectory(e: Entry) bool {
        return e.name.len > 0 and e.name[e.name.len - 1] == '/';
    }
};

const eocd_sig: u32 = 0x06054b50;
const central_sig: u32 = 0x02014b50;
const local_sig: u32 = 0x04034b50;
const eocd_len = 22;
const central_len = 46;
const local_len = 30;
/// Largest end-of-central-directory comment, in bytes (u16 length field).
const max_comment_len = std.math.maxInt(u16);

// General-purpose flag bits (APPNOTE 4.4.4).
const flag_encrypted: u16 = 1 << 0;
const flag_strong_encryption: u16 = 1 << 6;
const flag_masked_values: u16 = 1 << 13;

pub const Archive = struct {
    bytes: []const u8,
    entries: []Entry,
    /// Set when an error is returned: the name of the offending entry, if any.
    /// Points into `bytes`.
    failed_entry: ?[]const u8 = null,

    pub fn deinit(a: *Archive, gpa: std.mem.Allocator) void {
        gpa.free(a.entries);
        a.* = undefined;
    }

    pub fn find(a: *const Archive, name: []const u8) ?*const Entry {
        for (a.entries) |*e| {
            if (std.mem.eql(u8, e.name, name)) return e;
        }
        return null;
    }

    /// Decompresses one entry into a new buffer owned by the caller, checking
    /// the exact declared size and the CRC-32.
    pub fn read(a: *const Archive, gpa: std.mem.Allocator, e: *const Entry) Error![]u8 {
        const data = a.bytes[e.data_offset..][0..e.compressed_size];
        const out = try gpa.alloc(u8, e.uncompressed_size);
        errdefer gpa.free(out);
        switch (e.method) {
            .stored => @memcpy(out, data),
            .deflated => {
                var in: std.Io.Reader = .fixed(data);
                var window: [std.compress.flate.max_window_len]u8 = undefined;
                var dec: std.compress.flate.Decompress = .init(&in, .raw, &window);
                dec.reader.readSliceAll(out) catch |err| return switch (err) {
                    error.EndOfStream => error.SizeMismatch,
                    error.ReadFailed => error.CorruptDeflate,
                };
                var extra: [1]u8 = undefined;
                if (dec.reader.readSliceShort(&extra)) |n| {
                    if (n != 0) return error.SizeMismatch;
                } else |_| return error.CorruptDeflate;
            },
        }
        if (std.hash.Crc32.hash(out) != e.crc32) return error.CrcMismatch;
        return out;
    }
};

fn u16At(b: []const u8, off: usize) u16 {
    return std.mem.readInt(u16, b[off..][0..2], .little);
}

fn u32At(b: []const u8, off: usize) u32 {
    return std.mem.readInt(u32, b[off..][0..4], .little);
}

fn validName(name: []const u8) bool {
    if (name.len == 0 or name[0] == '/') return false;
    if (std.mem.indexOfAny(u8, name, "\x00\\") != null) return false;
    if (name.len >= 2 and name[1] == ':') return false;
    var it = std.mem.splitScalar(u8, name, '/');
    while (it.next()) |seg| {
        if (std.mem.eql(u8, seg, "..")) return false;
    }
    return true;
}

fn lessByOffset(_: void, a: Entry, b: Entry) bool {
    return a.local_header_offset < b.local_header_offset;
}

/// Parses and validates the archive structure. `bytes` must outlive the
/// returned archive. On error, `diag` (if given) receives the offending entry
/// name when the error concerns one entry.
pub fn open(
    gpa: std.mem.Allocator,
    bytes: []const u8,
    limits: Limits,
    diag: ?*?[]const u8,
) Error!Archive {
    if (diag) |d| d.* = null;
    if (bytes.len > limits.max_archive_bytes) return error.ArchiveTooLarge;
    if (bytes.len < eocd_len) return error.NoEndOfCentralDirectory;

    // Find the end-of-central-directory record: it sits in the last
    // 22 + 65535 bytes, and its comment must end exactly at the end of file.
    // The comment may itself contain the record signature, so a candidate
    // counts only when its comment length matches the bytes after it; the
    // scan continues backwards past candidates that do not match.
    const search_start = bytes.len -| (eocd_len + max_comment_len);
    var pos: usize = bytes.len - eocd_len;
    var saw_signature = false;
    const eocd: usize = while (true) : (pos -= 1) {
        if (u32At(bytes, pos) == eocd_sig) {
            saw_signature = true;
            if (pos + eocd_len + u16At(bytes, pos + 20) == bytes.len) break pos;
        }
        if (pos == search_start)
            return if (saw_signature) error.TrailingData else error.NoEndOfCentralDirectory;
    };

    const disk = u16At(bytes, eocd + 4);
    const cd_disk = u16At(bytes, eocd + 6);
    const n_disk = u16At(bytes, eocd + 8);
    const n_total = u16At(bytes, eocd + 10);
    const cd_size = u32At(bytes, eocd + 12);
    const cd_offset = u32At(bytes, eocd + 16);
    if (n_total == 0xffff or cd_size == 0xffffffff or cd_offset == 0xffffffff) return error.Zip64Unsupported;
    if (disk != 0 or cd_disk != 0 or n_disk != n_total) return error.MultiDiskUnsupported;
    if (n_total > limits.max_entries) return error.TooManyEntries;
    if (@as(u64, cd_offset) + cd_size != eocd) return error.CentralDirectoryOutOfBounds;

    const entries = try gpa.alloc(Entry, n_total);
    errdefer gpa.free(entries);

    var seen: std.StringHashMapUnmanaged(void) = .empty;
    defer seen.deinit(gpa);
    try seen.ensureTotalCapacity(gpa, n_total);

    var total: u64 = 0;
    var off: usize = cd_offset;
    for (entries) |*e| {
        if (off + central_len > eocd or u32At(bytes, off) != central_sig) return error.BadCentralHeader;
        const flags = u16At(bytes, off + 8);
        const method_raw = u16At(bytes, off + 10);
        const name_len = u16At(bytes, off + 28);
        const extra_len = u16At(bytes, off + 30);
        const comment_len = u16At(bytes, off + 32);
        const next = off + central_len + name_len + extra_len + comment_len;
        if (next > eocd) return error.BadCentralHeader;
        const name = bytes[off + central_len ..][0..name_len];
        if (diag) |d| d.* = name;

        if (!validName(name)) return error.InvalidEntryName;
        if (seen.getOrPutAssumeCapacity(name).found_existing) return error.DuplicateEntry;
        if (flags & (flag_encrypted | flag_strong_encryption | flag_masked_values) != 0) return error.EncryptedEntry;
        const method = std.enums.fromInt(Method, method_raw) orelse return error.UnsupportedCompression;

        e.* = .{
            .name = name,
            .method = method,
            .crc32 = u32At(bytes, off + 16),
            .compressed_size = u32At(bytes, off + 20),
            .uncompressed_size = u32At(bytes, off + 24),
            .local_header_offset = u32At(bytes, off + 42),
            .data_offset = 0,
        };
        if (e.compressed_size == 0xffffffff or e.uncompressed_size == 0xffffffff or
            e.local_header_offset == 0xffffffff) return error.Zip64Unsupported;
        if (e.uncompressed_size > limits.max_entry_bytes) return error.EntryTooLarge;
        total += e.uncompressed_size;
        if (total > limits.max_total_bytes) return error.TotalTooLarge;
        if (method == .stored and e.compressed_size != e.uncompressed_size) return error.StoredSizeMismatch;

        // Cross-check the local header and locate the data.
        const lh: usize = e.local_header_offset;
        if (lh + local_len > cd_offset or u32At(bytes, lh) != local_sig) return error.BadLocalHeader;
        const l_name_len = u16At(bytes, lh + 26);
        const l_extra_len = u16At(bytes, lh + 28);
        if (u16At(bytes, lh + 8) != method_raw) return error.LocalHeaderMismatch;
        const data_offset = lh + local_len + l_name_len + l_extra_len;
        if (data_offset > cd_offset) return error.BadLocalHeader;
        if (!std.mem.eql(u8, bytes[lh + local_len ..][0..l_name_len], name)) return error.LocalHeaderMismatch;
        if (@as(u64, data_offset) + e.compressed_size > cd_offset) return error.EntryOutOfBounds;
        e.data_offset = data_offset;

        off = next;
    }
    if (off != eocd) return error.BadCentralHeader;
    if (diag) |d| d.* = null;

    // Entries must not share or overlap bytes (defends against archive
    // confusion such as overlapping "zip bomb" layouts).
    const sorted = try gpa.dupe(Entry, entries);
    defer gpa.free(sorted);
    std.mem.sort(Entry, sorted, {}, lessByOffset);
    var i: usize = 1;
    while (i < sorted.len) : (i += 1) {
        const prev_end = sorted[i - 1].data_offset + sorted[i - 1].compressed_size;
        if (sorted[i].local_header_offset < prev_end) {
            if (diag) |d| d.* = sorted[i].name;
            return error.OverlappingEntries;
        }
    }

    return .{ .bytes = bytes, .entries = entries };
}

// ---------------------------------------------------------------------------
// Tests. Archives are built byte by byte so every structural field is under
// the test's control.

pub const testing = struct {
    pub const TestEntry = struct {
        name: []const u8,
        data: []const u8,
        /// When set, written as the compressed payload with method 8, and
        /// `data` is the expected uncompressed content.
        deflated: ?[]const u8 = null,
        crc_override: ?u32 = null,
        local_name_override: ?[]const u8 = null,
        flags: u16 = 0,
    };

    /// Builds a minimal, well-formed ZIP from `items` into a new buffer.
    pub fn build(gpa: std.mem.Allocator, items: []const TestEntry, comment: []const u8) ![]u8 {
        var out: std.ArrayList(u8) = .empty;
        errdefer out.deinit(gpa);
        const offsets = try gpa.alloc(u32, items.len);
        defer gpa.free(offsets);

        for (items, offsets) |it, *o| {
            o.* = @intCast(out.items.len);
            const payload = it.deflated orelse it.data;
            const lname = it.local_name_override orelse it.name;
            try putU32(gpa, &out, local_sig);
            try putU16(gpa, &out, 20);
            try putU16(gpa, &out, it.flags);
            try putU16(gpa, &out, if (it.deflated != null) 8 else 0);
            try putU32(gpa, &out, 0); // time + date
            try putU32(gpa, &out, it.crc_override orelse std.hash.Crc32.hash(it.data));
            try putU32(gpa, &out, @intCast(payload.len));
            try putU32(gpa, &out, @intCast(it.data.len));
            try putU16(gpa, &out, @intCast(lname.len));
            try putU16(gpa, &out, 0);
            try out.appendSlice(gpa, lname);
            try out.appendSlice(gpa, payload);
        }
        const cd_start: u32 = @intCast(out.items.len);
        for (items, offsets) |it, o| {
            const payload = it.deflated orelse it.data;
            try putU32(gpa, &out, central_sig);
            try putU16(gpa, &out, 20);
            try putU16(gpa, &out, 20);
            try putU16(gpa, &out, it.flags);
            try putU16(gpa, &out, if (it.deflated != null) 8 else 0);
            try putU32(gpa, &out, 0);
            try putU32(gpa, &out, it.crc_override orelse std.hash.Crc32.hash(it.data));
            try putU32(gpa, &out, @intCast(payload.len));
            try putU32(gpa, &out, @intCast(it.data.len));
            try putU16(gpa, &out, @intCast(it.name.len));
            try putU16(gpa, &out, 0);
            try putU16(gpa, &out, 0);
            try putU16(gpa, &out, 0);
            try putU16(gpa, &out, 0);
            try putU32(gpa, &out, 0);
            try putU32(gpa, &out, o);
            try out.appendSlice(gpa, it.name);
        }
        const cd_size: u32 = @as(u32, @intCast(out.items.len)) - cd_start;
        try putU32(gpa, &out, eocd_sig);
        try putU16(gpa, &out, 0);
        try putU16(gpa, &out, 0);
        try putU16(gpa, &out, @intCast(items.len));
        try putU16(gpa, &out, @intCast(items.len));
        try putU32(gpa, &out, cd_size);
        try putU32(gpa, &out, cd_start);
        try putU16(gpa, &out, @intCast(comment.len));
        try out.appendSlice(gpa, comment);
        return out.toOwnedSlice(gpa);
    }

    fn putU16(gpa: std.mem.Allocator, out: *std.ArrayList(u8), v: u16) !void {
        var b: [2]u8 = undefined;
        std.mem.writeInt(u16, &b, v, .little);
        try out.appendSlice(gpa, &b);
    }

    fn putU32(gpa: std.mem.Allocator, out: *std.ArrayList(u8), v: u32) !void {
        var b: [4]u8 = undefined;
        std.mem.writeInt(u32, &b, v, .little);
        try out.appendSlice(gpa, &b);
    }
};

const t = std.testing;

fn expectOpenError(expected: Error, items: []const testing.TestEntry) !void {
    const bytes = try testing.build(t.allocator, items, "");
    defer t.allocator.free(bytes);
    try t.expectError(expected, open(t.allocator, bytes, .{}, null));
}

test "stored entries round-trip with CRC check" {
    const bytes = try testing.build(t.allocator, &.{
        .{ .name = "META-INF/", .data = "" },
        .{ .name = "META-INF/MANIFEST.MF", .data = "Manifest-Version: 1.0\r\n\r\n" },
        .{ .name = "a/B.class", .data = "\xca\xfe\xba\xbe" },
    }, "comment");
    defer t.allocator.free(bytes);
    var a = try open(t.allocator, bytes, .{}, null);
    defer a.deinit(t.allocator);
    try t.expectEqual(@as(usize, 3), a.entries.len);
    try t.expect(a.entries[0].isDirectory());
    const e = a.find("a/B.class") orelse return error.TestUnexpectedResult;
    const got = try a.read(t.allocator, e);
    defer t.allocator.free(got);
    try t.expectEqualStrings("\xca\xfe\xba\xbe", got);
    try t.expect(a.find("missing") == null);
}

test "deflated entry is decompressed and size-checked" {
    // Raw deflate of "hello hello hello\n" produced by zlib level 9, wbits = -15.
    const compressed = "\xcb\x48\xcd\xc9\xc9\x57\xc8\x40\x90\x5c\x00";
    const bytes = try testing.build(t.allocator, &.{
        .{ .name = "h.txt", .data = "hello hello hello\n", .deflated = compressed },
    }, "");
    defer t.allocator.free(bytes);
    var a = try open(t.allocator, bytes, .{}, null);
    defer a.deinit(t.allocator);
    const got = try a.read(t.allocator, &a.entries[0]);
    defer t.allocator.free(got);
    try t.expectEqualStrings("hello hello hello\n", got);
}

test "corrupt CRC is rejected on read" {
    const bytes = try testing.build(t.allocator, &.{
        .{ .name = "x", .data = "abc", .crc_override = 1 },
    }, "");
    defer t.allocator.free(bytes);
    var a = try open(t.allocator, bytes, .{}, null);
    defer a.deinit(t.allocator);
    try t.expectError(error.CrcMismatch, a.read(t.allocator, &a.entries[0]));
}

test "duplicate entry names are rejected and reported" {
    const bytes = try testing.build(t.allocator, &.{
        .{ .name = "A.class", .data = "1" },
        .{ .name = "A.class", .data = "2" },
    }, "");
    defer t.allocator.free(bytes);
    var failed: ?[]const u8 = null;
    try t.expectError(error.DuplicateEntry, open(t.allocator, bytes, .{}, &failed));
    try t.expectEqualStrings("A.class", failed.?);
}

test "path tricks in names are rejected" {
    try expectOpenError(error.InvalidEntryName, &.{.{ .name = "../evil", .data = "" }});
    try expectOpenError(error.InvalidEntryName, &.{.{ .name = "/abs", .data = "" }});
    try expectOpenError(error.InvalidEntryName, &.{.{ .name = "a\\b", .data = "" }});
    try expectOpenError(error.InvalidEntryName, &.{.{ .name = "C:x", .data = "" }});
    try expectOpenError(error.InvalidEntryName, &.{.{ .name = "", .data = "" }});
}

test "encrypted entries and local/central mismatches are rejected" {
    try expectOpenError(error.EncryptedEntry, &.{.{ .name = "x", .data = "", .flags = flag_encrypted }});
    try expectOpenError(error.EncryptedEntry, &.{.{ .name = "x", .data = "", .flags = flag_strong_encryption }});
    try expectOpenError(error.EncryptedEntry, &.{.{ .name = "x", .data = "", .flags = flag_masked_values }});
    try expectOpenError(error.LocalHeaderMismatch, &.{.{ .name = "x", .data = "", .local_name_override = "y" }});
}

test "truncated archives and trailing data are rejected" {
    const bytes = try testing.build(t.allocator, &.{.{ .name = "x", .data = "abc" }}, "");
    defer t.allocator.free(bytes);
    // Every proper prefix must fail to open, never crash.
    var n: usize = 0;
    while (n < bytes.len) : (n += 1) {
        if (open(t.allocator, bytes[0..n], .{}, null)) |a_| {
            var a = a_;
            a.deinit(t.allocator);
            return error.TestUnexpectedResult;
        } else |_| {}
    }
    const longer = try std.mem.concat(t.allocator, u8, &.{ bytes, "junk" });
    defer t.allocator.free(longer);
    try t.expectError(error.TrailingData, open(t.allocator, longer, .{}, null));
    try t.expectError(error.NoEndOfCentralDirectory, open(t.allocator, "PK", .{}, null));
}

test "a comment containing the end-of-central-directory signature is accepted" {
    // The signature inside the comment is followed by fewer than 22 bytes, so
    // it is not a candidate; a longer comment puts a full fake record in range.
    for ([_][]const u8{ "PK\x05\x06zz", "PK\x05\x06" ++ "abcdefghijklmnopqrstuvwxyz", "tail PK\x05\x06" ++ "0123456789abcdefghijkl" }) |comment| {
        const bytes = try testing.build(t.allocator, &.{.{ .name = "x", .data = "abc" }}, comment);
        defer t.allocator.free(bytes);
        var a = try open(t.allocator, bytes, .{}, null);
        defer a.deinit(t.allocator);
        try t.expectEqual(@as(usize, 1), a.entries.len);
        const got = try a.read(t.allocator, &a.entries[0]);
        defer t.allocator.free(got);
        try t.expectEqualStrings("abc", got);
    }
    // Trailing bytes after a comment that contains the signature are still refused.
    const bytes = try testing.build(t.allocator, &.{.{ .name = "x", .data = "abc" }}, "PK\x05\x06" ++ "abcdefghijklmnopqrstuvwxyz");
    defer t.allocator.free(bytes);
    const longer = try std.mem.concat(t.allocator, u8, &.{ bytes, "junk" });
    defer t.allocator.free(longer);
    try t.expectError(error.TrailingData, open(t.allocator, longer, .{}, null));
}

test "limits are enforced" {
    const bytes = try testing.build(t.allocator, &.{
        .{ .name = "a", .data = "12345" },
        .{ .name = "b", .data = "12345" },
    }, "");
    defer t.allocator.free(bytes);
    try t.expectError(error.ArchiveTooLarge, open(t.allocator, bytes, .{ .max_archive_bytes = 10 }, null));
    try t.expectError(error.TooManyEntries, open(t.allocator, bytes, .{ .max_entries = 1 }, null));
    try t.expectError(error.EntryTooLarge, open(t.allocator, bytes, .{ .max_entry_bytes = 4 }, null));
    try t.expectError(error.TotalTooLarge, open(t.allocator, bytes, .{ .max_total_bytes = 9 }, null));
}

test "single-byte corruption never crashes the reader" {
    const bytes = try testing.build(t.allocator, &.{
        .{ .name = "META-INF/MANIFEST.MF", .data = "Main-Class: a.B\r\n\r\n" },
        .{ .name = "a/B.class", .data = "\xca\xfe\xba\xbe\x00\x00\x00\x3d" },
    }, "");
    defer t.allocator.free(bytes);
    const copy = try t.allocator.dupe(u8, bytes);
    defer t.allocator.free(copy);
    for (0..copy.len) |i| {
        for ([_]u8{ 0x00, 0xff, copy[i] ^ 0x01 }) |v| {
            @memcpy(copy, bytes);
            copy[i] = v;
            var a = open(t.allocator, copy, .{}, null) catch continue;
            defer a.deinit(t.allocator);
            for (a.entries) |*e| {
                const data = a.read(t.allocator, e) catch continue;
                t.allocator.free(data);
            }
        }
    }
}
