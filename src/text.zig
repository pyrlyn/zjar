//! Printing of names that come from the input archive.

const std = @import("std");

/// Formats untrusted bytes for reports and diagnostics (`{f}`): control
/// characters become `\xNN`, so a name in a JAR can neither start a new
/// report line nor send escape sequences to a terminal.
pub const Safe = struct {
    bytes: []const u8,

    pub fn format(s: Safe, w: *std.Io.Writer) std.Io.Writer.Error!void {
        for (s.bytes) |c| {
            if (std.ascii.isControl(c)) try w.print("\\x{x:0>2}", .{c}) else try w.writeByte(c);
        }
    }
};

pub fn safe(bytes: []const u8) Safe {
    return .{ .bytes = bytes };
}

test "control characters are escaped, other bytes are kept" {
    var buf: [64]u8 = undefined;
    const out = try std.fmt.bufPrint(&buf, "{f}", .{safe("a\n\x1b[m\x7fБ")});
    try std.testing.expectEqualStrings("a\\x0a\\x1b[m\\x7fБ", out);
}
