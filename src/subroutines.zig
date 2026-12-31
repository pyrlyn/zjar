//! Subroutines of old class files. Before Java 6 `javac` compiled `finally`
//! to one piece of code, which `jsr` calls and `ret` leaves. Here each call
//! gets a copy of that code, so that the rest of the compiler needs neither
//! (JVMS 4.10.2.5 has the rules that the copies stand for).
//!
//! In a copy `jsr` is `aconst_null` and a jump. The verifier takes that null
//! for the address, and each jump that was a `ret` for a use of it.

const std = @import("std");
const bytecode = @import("bytecode.zig");
const classfile = @import("classfile.zig");
const Allocator = std.mem.Allocator;
const Set = std.DynamicBitSetUnmanaged;

const jsr = 0xa8;
const ret = 0xa9;
const jsr_w = 0xc9;
/// How many places of instructions all copies of a method may have. A method
/// of ordinary size with a few `finally` in each other stays far below it.
const max_cells: usize = 16 * 1024 * 1024;

/// One call of a subroutine, or the method itself.
const Copy = struct {
    /// The first instruction.
    start: u32,
    parent: ?u32,
    /// The instruction after the call, and where its address is made.
    back: ?u32,
    address: u16,
    /// Where its instructions are in the new code. Those of a copy around it
    /// are not in it.
    at: []?u16,
    first: u16 = 0,
    end: u16 = 0,
    returns: bool = false,
};

/// A jump that has to be filled in, from the instruction at `from`.
const Jump = struct { from: u16, at: u16, wide: bool, copy: u32, to: u32 };

/// The code without subroutines. The same code if there is none, and also if
/// it breaks the rules or gets too long, which the verifier reports.
pub fn expand(arena: Allocator, code: classfile.Code) error{OutOfMemory}!classfile.Code {
    // Most code has none, and a wrong guess costs nothing else.
    if (std.mem.indexOfAny(u8, code.code, &.{ jsr, ret, jsr_w }) == null) return code;
    var spot: bytecode.Spot = .{};
    const raw, _ = bytecode.decode(arena, code.code, code.code_offset, true, &spot) catch |err| return if (err == error.OutOfMemory) error.OutOfMemory else code;
    for (raw) |in| {
        if (in.op == jsr or in.op == ret or in.op == jsr_w) break;
    } else return code;
    var e: Expander = .{ .arena = arena, .code = code, .raw = raw, .index = try arena.alloc(?u32, code.code.len + 1) };
    return e.run() catch |err| switch (err) {
        error.OutOfMemory => error.OutOfMemory,
        error.Refused => code,
    };
}

const Expander = struct {
    arena: Allocator,
    code: classfile.Code,
    raw: []const bytecode.Raw,
    /// The instruction at each offset.
    index: []?u32,
    /// The instructions of the method itself and of each subroutine, by the
    /// first one.
    parts: std.AutoArrayHashMapUnmanaged(u32, Set) = .empty,
    /// Those that more than one of them has.
    shared: Set = .{},
    copies: std.ArrayList(Copy) = .empty,
    out: std.ArrayList(u8) = .empty,
    jumps: std.ArrayList(Jump) = .empty,
    returns: std.ArrayList(classfile.Return) = .empty,
    cells: usize = 0,

    const Error = error{ OutOfMemory, Refused };

    fn run(e: *Expander) Error!classfile.Code {
        @memset(e.index, null);
        for (e.raw, 0..) |in, i| e.index[in.at] = @intCast(i);
        for (e.code.exception_table) |h| {
            if (e.index[h.start_pc] == null or e.index[h.handler_pc] == null or (h.end_pc != e.code.code.len and e.index[h.end_pc] == null)) return error.Refused;
        }
        // The method itself has no call, so it is under a key of its own.
        const whole: u32 = @intCast(e.raw.len);
        try e.parts.put(e.arena, whole, try e.reach(0));
        for (e.raw) |in| if (in.op == jsr or in.op == jsr_w) {
            const start = e.index[in.target.?].?;
            if (!e.parts.contains(start)) try e.parts.put(e.arena, start, try e.reach(start));
        };
        e.shared = try .initEmpty(e.arena, e.raw.len);
        var seen: Set = try .initEmpty(e.arena, e.raw.len);
        for (e.parts.values()) |part| {
            var both = try part.clone(e.arena);
            both.setIntersection(seen);
            e.shared.setUnion(both);
            seen.setUnion(part);
        }

        try e.add(whole, null, null, 0);
        var next: u32 = 0;
        while (next < e.copies.items.len) : (next += 1) try e.write(next);
        for (e.jumps.items) |one| {
            const to = e.copies.items[e.owner(one.copy, one.to) orelse return error.Refused].at[one.to] orelse return error.Refused;
            const by = @as(i32, to) - one.from;
            if (one.wide)
                std.mem.writeInt(i32, e.out.items[one.at..][0..4], by, .big)
            else
                std.mem.writeInt(i16, e.out.items[one.at..][0..2], std.math.cast(i16, by) orelse return error.Refused, .big);
        }

        var new = e.code;
        new.code = e.out.items;
        new.exception_table = try e.handlers();
        new.attributes = try e.attributes();
        new.stack_map_table = null;
        const addresses = try e.arena.alloc(u16, e.copies.items.len - 1);
        for (addresses, e.copies.items[1..]) |*at, copy| at.* = copy.address;
        new.subroutines = .{ .addresses = addresses, .returns = e.returns.items };
        return new;
    }

    /// The instructions that run from this one on, without those of the
    /// subroutines that they call.
    fn reach(e: *Expander, start: u32) Error!Set {
        e.cells += e.raw.len;
        if (e.cells > max_cells) return error.Refused;
        var set: Set = try .initEmpty(e.arena, e.raw.len);
        var stack: std.ArrayList(u32) = .empty;
        try stack.append(e.arena, start);
        while (true) {
            while (stack.pop()) |i| {
                if (set.isSet(i)) continue;
                set.set(i);
                const in = e.raw[i];
                if (in.@"switch") |s| {
                    try stack.append(e.arena, e.index[s.default].?);
                    for (s.targets) |to| try stack.append(e.arena, e.index[to].?);
                }
                if (in.target) |to| if (in.op != jsr and in.op != jsr_w) try stack.append(e.arena, e.index[to].?);
                if (in.op != ret and !bytecode.neverFallsThrough(in.op) and i + 1 < e.raw.len) try stack.append(e.arena, i + 1);
            }
            for (e.code.exception_table) |h| {
                const to = e.index[h.handler_pc].?;
                if (set.isSet(to)) continue;
                var i = e.index[h.start_pc].?;
                while (i < e.raw.len and e.raw[i].at < h.end_pc) : (i += 1) if (set.isSet(i)) {
                    try stack.append(e.arena, to);
                    break;
                };
            }
            if (stack.items.len == 0) return set;
        }
    }

    fn add(e: *Expander, start: u32, parent: ?u32, back: ?u32, address: u16) Error!void {
        e.cells += e.raw.len;
        if (e.cells > max_cells) return error.Refused;
        const at = try e.arena.alloc(?u16, e.raw.len);
        @memset(at, null);
        try e.copies.append(e.arena, .{ .start = start, .parent = parent, .back = back, .address = address, .at = at });
    }

    fn has(e: *const Expander, copy: u32, i: u32) bool {
        return e.parts.getPtr(e.copies.items[copy].start).?.isSet(i);
    }

    /// The copy with the instruction that runs for this one: itself, or the
    /// outermost one around it that has the instruction too, as code after a
    /// `finally` that a subroutine jumps to.
    fn owner(e: *const Expander, copy: u32, i: u32) ?u32 {
        if (!e.has(copy, i)) return null;
        var found = copy;
        if (!e.shared.isSet(i)) return found;
        var around = e.copies.items[copy].parent;
        while (around) |at| : (around = e.copies.items[at].parent) if (e.has(at, i)) {
            found = at;
        };
        return found;
    }

    fn here(e: *const Expander) Error!u16 {
        return std.math.cast(u16, e.out.items.len) orelse error.Refused;
    }

    /// Adds a jump instruction, or the four bytes of one in a switch.
    fn jump(e: *Expander, from: u16, wide: bool, copy: u32, to: u32) Error!void {
        try e.jumps.append(e.arena, .{ .from = from, .at = try e.here(), .wide = wide, .copy = copy, .to = to });
        try e.out.appendNTimes(e.arena, 0, if (wide) 4 else 2);
    }

    fn goto(e: *Expander, copy: u32, to: u32) Error!void {
        const from = try e.here();
        try e.out.append(e.arena, 0xa7);
        try e.jump(from, false, copy, to);
    }

    fn write(e: *Expander, number: u32) Error!void {
        e.copies.items[number].first = try e.here();
        for (e.raw, 0..) |in, place| {
            const i: u32 = @intCast(place);
            if (e.owner(number, i) != number) continue;
            const from = try e.here();
            e.copies.items[number].at[i] = from;
            switch (in.op) {
                jsr, jsr_w => {
                    const start = e.index[in.target.?].?;
                    var around: ?u32 = number;
                    while (around) |at| : (around = e.copies.items[at].parent) if (e.copies.items[at].start == start) return error.Refused;
                    try e.out.append(e.arena, 0x01);
                    try e.add(start, number, if (i + 1 < e.raw.len) i + 1 else null, from);
                    try e.goto(@intCast(e.copies.items.len - 1), start);
                    continue;
                },
                ret => {
                    // `number` is the outermost copy with it. Java lets a
                    // subroutine have one `ret`.
                    const copy = &e.copies.items[number];
                    if (copy.returns) return error.Refused;
                    copy.returns = true;
                    try e.returns.append(e.arena, .{ .at = from, .local = in.local.?, .address = copy.address, .start = copy.first });
                    try e.goto(copy.parent orelse return error.Refused, copy.back orelse return error.Refused);
                    continue;
                },
                0x99...0xa7, 0xc6, 0xc7 => {
                    try e.out.append(e.arena, in.op);
                    try e.jump(from, false, number, e.index[in.target.?].?);
                },
                0xc8 => {
                    try e.out.append(e.arena, in.op);
                    try e.jump(from, true, number, e.index[in.target.?].?);
                },
                0xaa, 0xab => {
                    const s = in.@"switch".?;
                    try e.out.append(e.arena, in.op);
                    while (e.out.items.len % 4 != 0) try e.out.append(e.arena, 0);
                    try e.jump(from, true, number, e.index[s.default].?);
                    if (in.op == 0xab) {
                        try e.int(@intCast(s.keys.len));
                    } else {
                        try e.int(s.keys[0]);
                        try e.int(s.keys[s.keys.len - 1]);
                    }
                    for (s.keys, s.targets) |key, to| {
                        if (in.op == 0xab) try e.int(key);
                        try e.jump(from, true, number, e.index[to].?);
                    }
                },
                else => try e.out.appendSlice(e.arena, e.code.code[in.at..][0..in.len]),
            }
            // The next one can be in a copy around this one.
            if (!bytecode.neverFallsThrough(in.op) and i + 1 < e.raw.len and e.owner(number, i + 1) != number) try e.goto(number, i + 1);
        }
        e.copies.items[number].end = try e.here();
    }

    fn int(e: *Expander, value: i32) Error!void {
        try e.out.appendSlice(e.arena, &std.mem.toBytes(std.mem.nativeToBig(i32, value)));
    }

    /// Where a copy has what is between two offsets of the old code.
    fn range(e: *const Expander, copy: Copy, start: usize, end: usize) ?[2]u16 {
        var from: ?u16 = null;
        var i = e.index[start] orelse return null;
        while (i < e.raw.len) : (i += 1) if (copy.at[i]) |at| {
            if (e.raw[i].at >= end) return if (from) |first| .{ first, at } else null;
            if (from == null) from = at;
        };
        return if (from) |first| .{ first, copy.end } else null;
    }

    fn handlers(e: *Expander) Error![]const classfile.ExceptionHandler {
        var all: std.ArrayList(classfile.ExceptionHandler) = .empty;
        for (e.copies.items, 0..) |copy, number| for (e.code.exception_table) |h| {
            const where = e.range(copy, h.start_pc, h.end_pc) orelse continue;
            const to = e.index[h.handler_pc].?;
            const target = e.copies.items[e.owner(@intCast(number), to) orelse return error.Refused].at[to] orelse return error.Refused;
            try all.append(e.arena, .{ .start_pc = where[0], .end_pc = where[1], .handler_pc = target, .catch_type = h.catch_type });
        };
        return all.items;
    }

    /// The lines and the names of the locals, which reports of exceptions have.
    fn attributes(e: *Expander) Error![]const classfile.Attribute {
        var all: std.ArrayList(classfile.Attribute) = .empty;
        var lines: std.ArrayList(u8) = .empty;
        var names: std.ArrayList(u8) = .empty;
        try e.halves(&lines, &.{0});
        try e.halves(&names, &.{0});
        for (e.copies.items) |copy| {
            var last: ?u16 = null;
            for (e.raw, copy.at) |in, maybe| {
                const at = maybe orelse continue;
                const line = e.code.line(in.at) orelse continue;
                if (line != last) try e.halves(&lines, &.{ at, line });
                last = line;
            }
            for (e.code.attributes) |a| {
                if (!std.mem.eql(u8, a.name, "LocalVariableTable")) continue;
                var at: usize = 2;
                while (at < a.data.len) : (at += 10) {
                    var entry: [5]u16 = undefined;
                    for (&entry, 0..) |*half, i| half.* = std.mem.readInt(u16, a.data[at + 2 * i ..][0..2], .big);
                    const where = e.range(copy, entry[0], @as(usize, entry[0]) + entry[1]) orelse continue;
                    try e.halves(&names, &.{ where[0], where[1] - where[0], entry[2], entry[3], entry[4] });
                }
            }
        }
        for ([_][]const u8{ "LineNumberTable", "LocalVariableTable" }, [_]*std.ArrayList(u8){ &lines, &names }, [_]usize{ 4, 10 }) |name, data, size| {
            const count = std.math.cast(u16, (data.items.len - 2) / size) orelse return error.Refused;
            if (count == 0) continue;
            std.mem.writeInt(u16, data.items[0..2], count, .big);
            try all.append(e.arena, .{ .name = name, .data = data.items, .offset = e.code.code_offset });
        }
        return all.items;
    }

    fn halves(e: *Expander, to: *std.ArrayList(u8), values: []const u16) Error!void {
        for (values) |value| try to.appendSlice(e.arena, &std.mem.toBytes(std.mem.nativeToBig(u16, value)));
    }
};

// ---------------------------------------------------------------------------
// Tests

const t = std.testing;

fn expanded(arena: Allocator, code: []const u8, handlers: []const classfile.ExceptionHandler) !classfile.Code {
    return expand(arena, .{ .max_stack = 4, .max_locals = 4, .code = code, .code_offset = 0, .exception_table = handlers, .attributes = &.{.{
        .name = "LineNumberTable",
        .data = "\x00\x02\x00\x00\x00\x05\x00\x07\x00\x09",
        .offset = 0,
    }}, .stack_map_table = null });
}

test "each call gets a copy of the subroutine" {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    // jsr L7; jsr L7; return; L7: astore_1; nop; ret 1
    const new = try expanded(arena.allocator(), "\xa8\x00\x07\xa8\x00\x04\xb1\x4c\x00\xa9\x01", &.{.{ .start_pc = 8, .end_pc = 9, .handler_pc = 6, .catch_type = 0 }});
    try t.expectEqualSlices(u8, "\x01\xa7\x00\x08" ++ // aconst_null; goto L9
        "\x01\xa7\x00\x09" ++ // L4: aconst_null; goto L14
        "\xb1" ++ // L8
        "\x4c\x00\xa7\xff\xf9" ++ // L9: astore_1; nop; goto L4
        "\x4c\x00\xa7\xff\xf8", new.code); // L14: the same; goto L8
    const s = new.subroutines.?;
    try t.expectEqualSlices(u16, &.{ 0, 4 }, s.addresses);
    try t.expectEqualDeep(&[_]classfile.Return{
        .{ .at = 11, .local = 1, .address = 0, .start = 9 },
        .{ .at = 16, .local = 1, .address = 4, .start = 14 },
    }, s.returns);
    try t.expectEqualDeep(&[_]classfile.ExceptionHandler{
        .{ .start_pc = 10, .end_pc = 11, .handler_pc = 8, .catch_type = 0 },
        .{ .start_pc = 15, .end_pc = 16, .handler_pc = 8, .catch_type = 0 },
    }, new.exception_table);
    for ([_]u16{ 0, 5, 8, 9, 14, 18 }, [_]u16{ 5, 5, 5, 9, 9, 9 }) |at, line| try t.expectEqual(@as(?u16, line), new.line(at));
}

test "code that breaks the rules stays as it is" {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    for ([_][]const u8{
        "\xa9\x01", // ret 1
        "\x00\xa8\x00\x04\xb1\x57\xa8\xff\xff\xb1", // nop; jsr L5; return; L5: pop; jsr L5; return
        "\xa8\x00\x04\xb1\x4c\x03\x99\x00\x05\xa9\x01\xa9\x01", // two ret
        "\xa7\x00\x06\x4c\xa9\x01\xa8\xff\xfd", // goto L6; L3: astore_1; ret 1; L6: jsr L3 at the end
        "\xb1\xa8", // damaged
    }) |code| {
        const same = try expanded(arena.allocator(), code, &.{});
        try t.expectEqual(code.ptr, same.code.ptr);
        try t.expectEqual(@as(?classfile.Subroutines, null), same.subroutines);
    }
}

test "copies that need too much room are refused" {
    var arena = std.heap.ArenaAllocator.init(t.allocator);
    defer arena.deinit();
    // Sixteen subroutines, each of which calls the next one twice.
    var code: std.ArrayList(u8) = .empty;
    try code.appendSlice(arena.allocator(), "\xa8\x00\x04\xb1");
    for (0..16) |_| try code.appendSlice(arena.allocator(), "\x4c\xa8\x00\x08\xa8\x00\x05\xa9\x01");
    try code.appendSlice(arena.allocator(), "\x4c\xa9\x01");
    const same = try expanded(arena.allocator(), code.items, &.{});
    try t.expectEqual(code.items.ptr, same.code.ptr);
}
