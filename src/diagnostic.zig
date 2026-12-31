//! What went wrong and where, in one form for `inspect` and `build`.
//!
//! Every error of the compiler belongs to one `Kind`, so a damaged file, a
//! wrong entry point, another Java version, valid code outside the subset
//! and a toolchain failure can be told apart. The CLI groups these kinds
//! into the exit codes documented in docs/support.md.

const std = @import("std");
const Io = std.Io;
const safe = @import("text.zig").safe;

pub const ExitCode = enum(u8) {
    success = 0,
    usage_or_io = 1,
    invalid_input = 2,
    unsupported = 3,
    toolchain = 4,
    host = 5,
    internal = 6,
};

pub const Kind = enum {
    /// The archive, the manifest, a class file or its bytecode is damaged or
    /// breaks a JVM rule.
    malformed,
    /// No usable `public static void main(String[])` in the named class.
    entry_point,
    /// A class file of another Java version, or with preview features.
    version,
    /// A valid input that this version does not compile.
    unsupported,
    /// The machine zjar runs on cannot be the target.
    host,
    /// `zig clang` or `zig cc` is missing or failed.
    toolchain,
    /// Reading the input or writing the output failed.
    io,
    /// An internal compiler failure, including failure to lower verified code.
    internal,

    pub fn exitCode(k: Kind) ExitCode {
        return switch (k) {
            .io => .usage_or_io,
            .malformed, .entry_point => .invalid_input,
            .version, .unsupported => .unsupported,
            .toolchain => .toolchain,
            .host => .host,
            .internal => .internal,
        };
    }

    pub fn label(k: Kind) []const u8 {
        return switch (k) {
            .malformed => "malformed input",
            .entry_point => "invalid entry point",
            .version => "incompatible class-file version",
            .unsupported => "unsupported input",
            .host => "unsupported host",
            .toolchain => "toolchain failure",
            .io => "I/O error",
            .internal => "internal error",
        };
    }
};

pub fn kindOf(err: anyerror) Kind {
    return switch (err) {
        // Archive (zip.zig)
        error.NoEndOfCentralDirectory,
        error.TrailingData,
        error.CentralDirectoryOutOfBounds,
        error.BadCentralHeader,
        error.BadLocalHeader,
        error.LocalHeaderMismatch,
        error.EntryOutOfBounds,
        error.OverlappingEntries,
        error.InvalidEntryName,
        error.DuplicateEntry,
        error.StoredSizeMismatch,
        error.SizeMismatch,
        error.CorruptDeflate,
        error.CrcMismatch,
        // Ownership file (program.zig)
        error.BadDeclaration,
        error.NoSuchClass,
        error.NoSuchField,
        error.StaticField,
        error.PrimitiveField,
        // Manifest (manifest.zig)
        error.InvalidHeader,
        error.InvalidHeaderName,
        error.ContinuationWithoutHeader,
        error.UnterminatedContinuation,
        error.DuplicateHeader,
        error.InvalidUtf8,
        // Class file (classfile.zig)
        error.TruncatedClassFile,
        error.BadClassMagic,
        error.TrailingClassBytes,
        error.UnknownConstantTag,
        error.ConstantTagNotAllowed,
        error.BadConstantIndex,
        error.WrongConstantKind,
        error.BadModifiedUtf8,
        error.BadClassName,
        error.BadMemberName,
        error.DuplicateMember,
        error.BadFieldDescriptor,
        error.BadMethodDescriptor,
        error.BadMethodHandle,
        error.BadBootstrapMethod,
        error.BadAccessFlags,
        error.BadAttributeLength,
        error.BadAttribute,
        error.DuplicateAttribute,
        error.MissingCodeAttribute,
        error.UnexpectedCodeAttribute,
        error.BadCodeAttribute,
        error.TooManyArgumentSlots,
        // Bytecode (bytecode.zig)
        error.TruncatedInstruction,
        error.BadOpcode,
        error.BadBranchTarget,
        error.BadSwitch,
        error.BadWide,
        error.FallOffCode,
        error.BadLocalIndex,
        error.BadStack,
        error.StackOverflow,
        error.MissingStackMap,
        error.InconsistentStackMap,
        error.BadStackMap,
        error.BadReturn,
        error.BadConstant,
        error.BadVariableRange,
        error.BadArrayType,
        error.BadExceptionHandler,
        // Linkage between classes (program.zig)
        error.IllegalAccess,
        error.BadMethodRef,
        error.BadFieldRef,
        error.BadSuperclass,
        error.OverriddenFinalMethod,
        error.AbstractClass,
        // Modules (modules.zig, classpath.zig)
        error.BadModule,
        error.DuplicateModule,
        error.ModuleNotFound,
        error.ModuleCycle,
        error.SplitPackage,
        // Services (services.zig)
        error.BadServiceFile,
        => .malformed,

        error.BadMainClassName,
        error.MainClassMissing,
        error.EntryNotFound,
        error.WrongClassName,
        error.MainMethodNotFound,
        error.MainMethodNotPublicStatic,
        => .entry_point,

        error.UnsupportedClassVersion,
        => .version,

        error.ArchiveTooLarge,
        error.TooManyEntries,
        error.EntryTooLarge,
        error.TotalTooLarge,
        error.MultiDiskUnsupported,
        error.Zip64Unsupported,
        error.EncryptedEntry,
        error.UnsupportedCompression,
        error.ClassPathUnsupported,
        error.ClassPathTooLong,
        error.UnsupportedHeader,
        error.UnsupportedLayout,
        error.SignedArchive,
        error.SealedPackage,
        error.PlatformPackage,
        error.UnsupportedModule,
        error.UnsupportedOpcode,
        error.UnsupportedConstant,
        error.UnsupportedField,
        error.UnsupportedInvoke,
        error.UnsupportedSignature,
        error.UnsupportedExceptionHandler,
        error.UnsupportedType,
        error.MethodTooLarge,
        error.UnresolvedMethod,
        error.UnresolvedField,
        error.MissingCode,
        error.UnsupportedSuperclass,
        error.PossibleCycle,
        error.UnsupportedProvider,
        => .unsupported,

        error.WrongHost => .host,
        error.ToolchainMissing, error.ToolchainFailed, error.BadMachO => .toolchain,
        error.BadIr, error.OutOfMemory => .internal,
        else => .io,
    };
}

/// Where in the input. Slices are owned by whoever filled it in.
pub const Location = struct {
    /// The JAR or directory of the class path that has `entry`, unless it is
    /// the JAR of the program.
    container: ?[]const u8 = null,
    directory: bool = false,
    entry: ?[]const u8 = null,
    /// `entry` is a file next to the archive, not in it.
    outside: bool = false,
    /// 1-based line, for the manifest and the ownership file.
    line: ?usize = null,
    class_name: ?[]const u8 = null,
    member_name: ?[]const u8 = null,
    member_descriptor: ?[]const u8 = null,
    bytecode_offset: ?u16 = null,
    /// Used when there is no bytecode offset.
    class_file_offset: ?usize = null,
    /// The instruction or attribute at the offset.
    detail: ?[]const u8 = null,
};

/// `[<container>!/]<entry>[:line]: <class>.<member>: <offset>: <kind>: <error> [detail]`,
/// leaving out what is not known. Names from the JAR are escaped.
pub fn write(w: *Io.Writer, at: Location, err: anyerror) Io.Writer.Error!void {
    if (at.container) |c| {
        try w.print("{f}", .{safe(c)});
        try w.writeAll(if (at.entry == null) ": " else if (at.directory) "/" else "!/");
    }
    if (at.entry) |e| {
        try w.print("{f}", .{safe(e)});
        if (at.line) |l| try w.print(":{d}", .{l});
        try w.writeAll(": ");
    }
    if (at.class_name != null or at.member_name != null) {
        if (at.class_name) |c| try w.print("{f}", .{safe(c)});
        if (at.class_name != null and at.member_name != null) try w.writeAll(".");
        if (at.member_name) |m| try w.print("{f}{f}", .{ safe(m), safe(at.member_descriptor orelse "") });
        try w.writeAll(": ");
    }
    if (at.bytecode_offset) |o| {
        try w.print("bytecode offset {d}: ", .{o});
    } else if (at.class_file_offset) |o| {
        try w.print("class-file offset {d}: ", .{o});
    }
    try w.print("{s}: {t}", .{ kindOf(err).label(), err });
    if (at.detail) |d| try w.print(" {s}", .{d});
}

const t = std.testing;

test "compiler errors have stable CLI exit codes" {
    try t.expectEqual(0, @backingInt(ExitCode.success));
    const Case = struct { anyerror, u8 };
    for ([_]Case{
        .{ error.FileNotFound, 1 },
        .{ error.OutputDirMissing, 1 },
        .{ error.TruncatedClassFile, 2 },
        .{ error.MainMethodNotFound, 2 },
        .{ error.UnsupportedOpcode, 3 },
        .{ error.UnsupportedClassVersion, 3 },
        .{ error.ToolchainMissing, 4 },
        .{ error.ToolchainFailed, 4 },
        .{ error.BadMachO, 4 },
        .{ error.WrongHost, 5 },
        .{ error.BadIr, 6 },
        .{ error.OutOfMemory, 6 },
    }) |case| {
        try t.expectEqual(case[1], @backingInt(kindOf(case[0]).exitCode()));
    }
}

fn expectText(expected: []const u8, at: Location, err: anyerror) !void {
    var w: Io.Writer.Allocating = .init(t.allocator);
    defer w.deinit();
    try write(&w.writer, at, err);
    try t.expectEqualStrings(expected, w.written());
}

test "diagnostic text" {
    try expectText("a/B.class: a/B.f(I)I: bytecode offset 2: unsupported input: UnsupportedOpcode newarray", .{
        .entry = "a/B.class",
        .class_name = "a/B",
        .member_name = "f",
        .member_descriptor = "(I)I",
        .bytecode_offset = 2,
        .class_file_offset = 99,
        .detail = "newarray",
    }, error.UnsupportedOpcode);
    try expectText("META-INF/MANIFEST.MF:3: malformed input: InvalidHeader", .{ .entry = "META-INF/MANIFEST.MF", .line = 3 }, error.InvalidHeader);
    try expectText("invalid entry point: MainClassMissing", .{}, error.MainClassMissing);
    try expectText("lib/a.jar!/p/A.class: malformed input: BadClassMagic", .{ .container = "lib/a.jar", .entry = "p/A.class" }, error.BadClassMagic);
    try expectText("lib/p/A.class: malformed input: BadClassMagic", .{ .container = "lib", .directory = true, .entry = "p/A.class" }, error.BadClassMagic);
    try expectText("lib/a.jar: malformed input: TrailingData", .{ .container = "lib/a.jar" }, error.TrailingData);
}

test "every input error has a kind of its own" {
    const Input = @import("zip.zig").Error || @import("manifest.zig").Error || @import("classfile.zig").Error ||
        @import("classfile.zig").MainError || @import("bytecode.zig").VerifyError || @import("classpath.zig").Error;
    inline for (@typeInfo(Input).error_set.error_names.?) |name| {
        const err = @field(anyerror, name);
        if (err == error.OutOfMemory) continue;
        // `.io` is the fallback of kindOf.
        if (kindOf(err) == .io) {
            std.debug.print("no kind for {t}\n", .{err});
            return error.TestUnexpectedResult;
        }
    }
}
