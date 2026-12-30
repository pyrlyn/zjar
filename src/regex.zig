//! The methods of `String` that take a regular expression (the syntax of
//! `java/util/regex/Pattern`), for the patterns that `isSupported` accepts: a
//! sequence of characters and sets, each with `?`, `*`, `+` or nothing after
//! it. The compiler looks at the pattern, so it has to be a constant. runtime.c
//! reads it again to match it, and relies on this check.

const std = @import("std");
const bytecode = @import("bytecode.zig");
const classfile = @import("classfile.zig");
const library = @import("library.zig");
const streams = @import("streams.zig");
const Op = library.Op;

const S = "Ljava/lang/String;";

pub const methods = [_]library.Method{
    code("matches", "(" ++ S ++ ")Z", &.{ a(0), a(1), static(library.string, "-whole", "(" ++ S ++ S ++ ")Z"), ireturn }),
    native("-whole", "(" ++ S ++ S ++ ")Z", "zjar_pattern_matches"),
    code("replaceFirst", "(" ++ S ++ S ++ ")" ++ S, &.{ a(0), a(1), a(2), iconst_1, empty, exchange, areturn }),
    code("replaceAll", "(" ++ S ++ S ++ ")" ++ S, &.{ a(0), a(1), a(2), iconst_0, empty, exchange, areturn }),
    native("-exchange", "(" ++ S ++ S ++ S ++ "I" ++ S ++ ")" ++ S, "zjar_pattern_replace"),
    code("split", "(" ++ S ++ ")[" ++ S, &.{ a(0), a(1), iconst_0, split, areturn }),
    code("split", "(" ++ S ++ "I)[" ++ S, &.{ a(0), a(1), i(2), split, areturn }),
    // The locals: the begin and the end of each part, the parts, and how many
    // are left.
    .{ .flags = classfile.acc.private | classfile.acc.static, .name = "-split", .descriptor = "(" ++ S ++ S ++ "I)[" ++ S, .locals = &.{ "[I", "[" ++ S, "I" }, .body = .{ .code = &.{
        a(0),    a(1),     i(2),      aconst_null,     parts,     istore(5),
        i(5),    iconst_2, imul,      newarray,        int,       astore(3),
        i(5),    strings,  astore(4), a(0),            a(1),      i(2),
        a(3),    parts,    pop,       target(0),       i(5),      branch(ifeq, 1),
        iinc,    slot(5),  slot(255), a(4),            i(5),      a(0),
        a(3),    i(5),     iconst_2,  imul,            iaload,    a(3),
        i(5),    iconst_2, imul,      iconst_1,        iadd,      iaload,
        empty,   cut,      aastore,   branch(goto, 0), target(1), a(4),
        areturn,
    } } },
    native("-parts", "(" ++ S ++ S ++ "I[I)I", "zjar_pattern_split"),
};

/// What may follow the pattern on the operand stack.
const Next = enum { nothing, int, plain_text };

fn takesPattern(call: *const bytecode.Call) ?Next {
    if (!std.mem.eql(u8, call.class_name, library.string)) return null;
    const Taker = struct { []const u8, []const u8, Next };
    for ([_]Taker{
        .{ "matches", "(" ++ S ++ ")Z", .nothing },
        .{ "split", "(" ++ S ++ ")[" ++ S, .nothing },
        .{ "split", "(" ++ S ++ "I)[" ++ S, .int },
        .{ "replaceAll", "(" ++ S ++ S ++ ")" ++ S, .plain_text },
        .{ "replaceFirst", "(" ++ S ++ S ++ ")" ++ S, .plain_text },
    }) |taker| {
        if (std.mem.eql(u8, call.method_name, taker[0]) and std.mem.eql(u8, call.descriptor, taker[1])) return taker[2];
    }
    return null;
}

/// Whether the last instruction is a call of a method above with something
/// else than a supported constant. Only the instructions right before the call
/// count, and nothing may jump between them.
pub fn refuses(insts: []const bytecode.Inst) bool {
    const last = insts.len - 1;
    if (insts[last].op != .call) return false;
    const next = takesPattern(&insts[last].op.call) orelse return false;
    const back: usize = if (next == .nothing) 1 else 2;
    if (last < back) return true;
    for (insts[last - back + 1 ..]) |in| {
        if (in.leader) return true;
    }
    switch (next) {
        .nothing => {},
        .int => if (insts[last - 1].op != .iconst and insts[last - 1].op != .load) return true,
        // `$` and `\` have a meaning in the replacement.
        .plain_text => {
            const op = insts[last - 1].op;
            if (op != .string or std.mem.findAny(u8, op.string.text, "$\\") != null) return true;
        },
    }
    const op = insts[last - back].op;
    return op != .string or !isSupported(op.string.text);
}

/// Reads one unit after the other. 0xffff is no part of a pattern that is
/// accepted, and stands for the end.
const Reader = struct {
    text: []const u8,
    at: usize = 0,

    const end = 0xffff;

    fn peek(r: Reader) u16 {
        var at = r.at;
        return if (at == r.text.len) end else classfile.nextUnit(r.text, &at);
    }

    fn next(r: *Reader) u16 {
        return if (r.at == r.text.len) end else classfile.nextUnit(r.text, &r.at);
    }

    /// A character that stands for itself or that follows a backslash. Null for
    /// a set as `\d`.
    fn character(r: *Reader, first: u16) error{Unsupported}!?u16 {
        if (first == end or first >= 0xd800 and first < 0xe000) return error.Unsupported;
        if (first != '\\') return first;
        return switch (r.next()) {
            't' => '\t',
            'n' => '\n',
            'r' => '\r',
            'f' => 0xc,
            's', 'S', 'd', 'D', 'w', 'W' => null,
            ' '...'/', ':'...'@', '['...'`', '{'...'~' => |escaped| escaped,
            else => error.Unsupported,
        };
    }

    /// After the `[`.
    fn set(r: *Reader) error{Unsupported}!void {
        if (r.peek() == '^') _ = r.next();
        if (r.peek() == ']') return error.Unsupported;
        while (true) {
            const first = r.next();
            if (first == ']') return;
            // Unions and intersections.
            if (first == '[' or first == '&' and r.peek() == '&') return error.Unsupported;
            const low = try r.character(first) orelse continue;
            if (r.peek() != '-') continue;
            var after = r.*;
            _ = after.next();
            if (after.peek() == ']') continue;
            const to = after.next();
            if (to == '[') return error.Unsupported;
            const high = try after.character(to) orelse return error.Unsupported;
            // Java looks at pairs in another way if surrogates are in between.
            if (high < low or low < 0xd800 and high >= 0xe000) return error.Unsupported;
            r.* = after;
        }
    }
};

/// `text` is modified UTF-8. Refuses each pattern that Java refuses, and valid
/// ones with groups, `|`, `^`, `$`, counts, other escapes, and with characters
/// above U+FFFF or a range across the surrogates.
pub fn isSupported(text: []const u8) bool {
    var r: Reader = .{ .text = text };
    while (r.at != text.len) {
        switch (r.next()) {
            '.' => {},
            '[' => r.set() catch return false,
            '?', '*', '+', '{', '(', ')', '|', '^', '$' => return false,
            else => |first| _ = r.character(first) catch return false,
        }
        switch (r.peek()) {
            // Another one means as few as possible, or never less. The loop
            // refuses that.
            '?', '*', '+' => _ = r.next(),
            else => {},
        }
    }
    return true;
}

const empty: Op = .{ .string = "" };
const strings: Op = .{ .class = .{ .opcode = 0xbd, .name = library.string } };
const exchange: Op = static(library.string, "-exchange", "(" ++ S ++ S ++ S ++ "I" ++ S ++ ")" ++ S);
const split: Op = static(library.string, "-split", "(" ++ S ++ S ++ "I)[" ++ S);
const parts: Op = static(library.string, "-parts", "(" ++ S ++ S ++ "I[I)I");
const cut: Op = static(library.string, "-cut", "(" ++ S ++ "II" ++ S ++ ")" ++ S);
const code = streams.code;
const native = streams.native;
const static = streams.static;
const slot = streams.slot;
const branch = streams.branch;
const target = streams.target;
const a = streams.a;
const i = streams.i;
const istore = streams.istore;
const astore = streams.astore;
const aconst_null = streams.aconst_null;
const iconst_0 = streams.iconst_0;
const iconst_1 = streams.iconst_1;
const iconst_2: Op = .{ .byte = 0x05 };
const iadd = streams.iadd;
const imul: Op = .{ .byte = 0x68 };
const iaload: Op = .{ .byte = 0x2e };
const aastore: Op = .{ .byte = 0x53 };
const newarray = streams.newarray;
const int: Op = .{ .byte = 10 };
const pop: Op = .{ .byte = 0x57 };
const iinc = streams.iinc;
const ireturn = streams.ireturn;
const areturn = streams.areturn;
const goto = streams.goto;
const ifeq = streams.ifeq;

test "supported patterns" {
    const t = std.testing;
    for ([_][]const u8{
        "",         ",",       "ab c",   "\\s+",      "\\\\",                "\\.",          "a?b*c+",    ".",
        "[abc]",    "[^a-z]*", "[a-]",   "[-a]",      "[+--]",               "[\\w-]",       "[\\w.-]+",  "[a^]",
        "[\\]\\[]", "[a-b-c]", "}",      "]",         "\\{\\}",              "\\t\\n\\r\\f", "[\\t-\\r]", "&&",
        "[&]",      "[a&b]",   "\\_\\ ", "#a",        "\\+?",                "[.*?+(|]",     "\\D\\S\\W", "\\d\\s\\w",
        "\\~\\@",   "\\`\\:",  "\\!\\/", "\xc3\xa9*", "[\xc3\xa0-\xc3\xbf]", "\xc0\x80",     "[a-a]",
    }) |text| t.expect(isSupported(text)) catch |err| {
        std.debug.print("{s}\n", .{text});
        return err;
    };
    for ([_][]const u8{
        "(a)",          "a|b",              "^a",                       "a$",             "a{2}",             "{",       "*",
        "a**",          "a+?",              "a?+",                      "a++",            "a*{",              "[a",      "[",
        "[^",           "[]",               "[]a]",                     "[^]a]",          "[a[b]]",           "[a&&b]",  "[b-a]",
        "[a-",          "[a-[b]]",          "\\",                       "a\\",            "\\Qa",             "\\bword", "\\1",
        "\\h",          "\\p{L}",           "\\x41",                    "\\u0041",        "[a-\\d]",          "[\\b]",   "[a\\",
        "\\\xc3\xa9",   "[\\\xc3\xa9]",     "\xed\xa0\xbd\xed\xb8\x80", "[\xed\xa0\xbd]", "[a-\xed\xbf\xbf]", "[a-\\",   "[a-\xef\xbc\x80]",
        "\xed\xa0\x80", "[a-\xee\x80\x80]",
    }) |text| t.expect(!isSupported(text)) catch |err| {
        std.debug.print("{s}\n", .{text});
        return err;
    };
}
