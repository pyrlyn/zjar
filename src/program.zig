//! Loads one JAR and verifies the methods reachable from `main`.
//!
//! The class-file parser is unchanged: this layer only reads `ClassFile`.
//! A malformed method and a valid method outside the milestone 1 subset are
//! different errors. Either one names the JAR entry, the class, the method
//! and the bytecode offset. Nothing here writes an executable.

const std = @import("std");
const Allocator = std.mem.Allocator;
const classfile = @import("classfile.zig");
const zip = @import("zip.zig");
const classpath = @import("classpath.zig");
const modules = @import("modules.zig");
const bytecode = @import("bytecode.zig");
const diagnostic = @import("diagnostic.zig");
const opcode = @import("opcode.zig");
const lower = @import("lower.zig");
const library = @import("library.zig");
const bundles = @import("bundles.zig");
const services = @import("services.zig");
const reflection = @import("reflection.zig");
const serial = @import("serial.zig");
const construction = @import("construction.zig");
const flow = @import("flow.zig");
const formatter = @import("formatter.zig");
const subroutines = @import("subroutines.zig");
const dynamic = @import("dynamic.zig");
const safe = @import("text.zig").safe;

/// The class files up to Java 17.
pub const min_major: u16 = 45;
pub const max_major: u16 = 61;

pub const Policy = struct {
    /// `build` refuses the versions that `versionSupported` does not have.
    /// `inspect` leaves this false and reports them as notes.
    check_versions: bool = false,
    ownership: ?Declarations = null,
    reflect: ?Declarations = null,
};

/// A file in which the user answers possible cycles (docs/arc-weak-policy.md),
/// or names the classes that the program finds by name.
pub const Declarations = struct {
    path: []const u8,
    text: []const u8,
};

pub const Diag = struct {
    container: ?[]u8 = null,
    /// `container` is a directory.
    directory: bool = false,
    entry: ?[]u8 = null,
    class_name: ?[]u8 = null,
    method_name: ?[]u8 = null,
    method_descriptor: ?[]u8 = null,
    bytecode_offset: ?u16 = null,
    class_file_offset: ?usize = null,
    /// Opcode mnemonic. A string literal, not owned.
    opcode_name: ?[]const u8 = null,
    /// The fields of a possible cycle, escaped.
    fields: ?[]u8 = null,
    /// Set when `entry` is the ownership file.
    ownership_line: ?usize = null,

    pub fn deinit(d: *Diag, gpa: Allocator) void {
        if (d.fields) |s| gpa.free(s);
        if (d.container) |s| gpa.free(s);
        if (d.entry) |s| gpa.free(s);
        if (d.class_name) |s| gpa.free(s);
        if (d.method_name) |s| gpa.free(s);
        if (d.method_descriptor) |s| gpa.free(s);
        d.* = .{};
    }

    pub fn location(d: *const Diag) diagnostic.Location {
        return .{
            .container = d.container,
            .directory = d.directory,
            .entry = d.entry,
            .outside = d.ownership_line != null,
            .line = d.ownership_line,
            .class_name = d.class_name,
            .member_name = d.method_name,
            .member_descriptor = d.method_descriptor,
            .bytecode_offset = d.bytecode_offset,
            .class_file_offset = d.class_file_offset,
            .detail = d.opcode_name orelse d.fields,
        };
    }
};

/// Indices into `Program.methods`, as `Plan.addThreads` says.
pub const Threads = struct { enter: usize, finish: usize };

pub const VerifiedMethod = struct {
    entry_name: []const u8,
    class_name: []const u8,
    method_name: []const u8,
    descriptor: []const u8,
    /// Has `this` as a parameter before those in the descriptor.
    receiver: bool = false,
    /// None if it is `native`.
    insts: []const bytecode.Inst,
    native: ?library.Native = null,
    /// What a call that can only reach this method does instead.
    direct: ?library.Native = null,
    /// llvm_emit.zig writes it.
    written: ?library.Written = null,
    /// Whether it can run again before it returns.
    recursive: bool = false,
    /// Null if stack traces leave the method out.
    trace: ?Trace = null,
    library: bool = false,
    /// What a `synchronized` method locks.
    locks: enum { nothing, this, class } = .nothing,
    /// The offset of a field: with `.this` it locks what is there if that is not null.
    locks_field: ?u32 = null,

    pub const Trace = struct { code: *const classfile.Code, file: ?[]const u8 };
};

/// A class that the program makes objects of, or a superclass of one.
pub const Class = struct {
    name: []const u8,
    /// Index into `Program.classes`. Null only for `java/lang/Object`.
    super: ?usize,
    /// Of an object, with its header and the fields of the superclasses.
    size: u32,
    /// Offsets of the fields that this class declares and that hold references.
    references: []const u32,
    /// The same for its weak fields, which are not in `references`.
    weak: []const u32 = &.{},
    /// Indices into `Program.methods` for `Selector.target`. Null for a method
    /// that no object of exactly this class has.
    table: []const ?usize = &.{},
    /// Index into `Program.class_objects`.
    object: ?usize = null,
};

/// A package of a module of the program.
pub const Package = struct {
    name: []const u8,
    /// As Java names it: `app@1.0`.
    module: []const u8,
};

/// An object of `java/lang/Class`. Its first fields are those that library.zig
/// declares.
pub const ClassObject = struct {
    /// Of a class or an array, or one that `library.primitiveType` gives.
    name: []const u8,
    /// Index into `Program.classes` of `Class`.
    type: usize,
    /// Indices into `Program.strings`: what `getName`, `getSimpleName`,
    /// `getTypeName`, `getCanonicalName` and `getPackageName` return.
    texts: [5]?usize,
    /// Indices into `Program.class_objects`.
    super: ?usize,
    component: ?usize,
    /// A bit for each of `library.class_questions`, and from
    /// `library.module_shift` on `Classes.moduleNumber`.
    flags: u32,
    /// Index into `Program.tests`, if the program can ask for its instances
    /// and it is not primitive.
    instances: ?usize = null,
    /// What library/java/lang/ClassLinks.java asks for, if the program can.
    links: ?ClassLinks = null,
    /// Of an enum class whose constants the program can ask for: indices into
    /// `Program.inits` and `Program.methods`.
    constants: ?struct { init: ?usize, values: usize } = null,
    /// What library/java/lang/reflect/Members.java asks for, if the program can.
    members: ?Members = null,
    /// Of a class whose initialization the program can ask for: index into
    /// `Program.inits`, or null if it has nothing to do.
    init: ?usize = null,
    /// The same for all classes of a nest.
    nest: usize = 0,
    /// Of arrays of it, if the program can make one through the object: index
    /// into `Program.arrays`.
    array: ?usize = null,
    /// What makes its `serial.form`: index into `Program.methods`.
    form: ?usize = null,
};

/// Indices into `Program.methods`.
pub const Members = struct {
    /// These make the arrays, in the order of `reflection.lists`. Null for one
    /// that the program cannot ask for.
    lists: [reflection.lists.len]?usize = @splat(null),
    /// A field has a number below zero.
    accesses: []const Access = &.{},
    makes_proxy: ?usize = null,
    /// In the order of `reflection.answers`.
    answers: [reflection.answers.len][]const Access = @splat(&.{}),

    pub const Access = struct { number: i32, method: usize };
};

pub const ClassLinks = struct {
    modifiers: u16,
    /// The class that this one is a member of, and the one that it is in.
    declaring: ?Outer = null,
    enclosing: ?Outer = null,
    /// Indices into `Program.class_objects`.
    interfaces: []const usize = &.{},

    pub const Outer = union(enum) {
        /// Index into `Program.class_objects`.
        class: usize,
        /// Index into `Program.strings`: its name, if the JAR does not have it.
        missing: usize,
    };
};

/// Where the last field of `ClassObject` is: its index.
pub const class_number_offset = 92;

/// What a cast or `instanceof` asks of an object that is not null.
pub const Test = struct {
    /// Of a class or an array.
    name: []const u8,
    /// The types of the objects that pass. The program makes no others that
    /// would. In ascending order; an index into `Program.classes` or, after
    /// those, one into `Program.arrays`.
    types: []const usize,
};

/// The type of an array that the program makes.
pub const Array = struct {
    name: []const u8,
    /// Index into `Program.arrays` of the type of the arrays in it, if one
    /// instruction makes both.
    component: ?usize,
    /// Index into `Program.tests`: what it can hold. Null for a primitive type.
    holds: ?usize,
    /// Index into `Program.class_objects`.
    object: ?usize = null,
};

/// A method that objects of different classes may have different versions of.
pub const Selector = struct {
    /// Where the call finds the one to run. The first slot, which is not read,
    /// when the program makes no object that has the method: then the object
    /// is always null.
    target: lower.Target,
};

/// Every object starts with its type and its count (llvm_emit.zig).
const header_size = 16;

/// Storage of one static field. Every class has at most one copy of its
/// fields, so this is one global.
pub const StaticField = struct {
    class_name: []const u8,
    name: []const u8,
    ty: bytecode.Prim,
    /// The value of its `ConstantValue` attribute, or 0. No instruction can
    /// see that it is there before the class is initialized.
    bits: u64,
    /// The same for a string: index into `Program.strings`.
    string: ?usize = null,
};

/// What initializing one class runs (JVMS 5.5), once, on the first use.
/// Classes that run nothing have none.
pub const ClassInit = struct {
    class_name: []const u8,
    /// Indices into `Program.inits`: the superclass and then interfaces.
    before: []const usize,
    /// Index into `Program.methods` of `<clinit>`.
    clinit: ?usize,
};

pub const Program = struct {
    arena: std.heap.ArenaAllocator,
    /// The first one is `main`.
    methods: []VerifiedMethod,
    fields: []const StaticField = &.{},
    /// The first one is `java/lang/Object`.
    classes: []const Class = &.{},
    selectors: []const Selector = &.{},
    arrays: []const Array = &.{},
    /// Of each array, as `Class.table`.
    array_table: []const ?usize = &.{},
    tests: []const Test = &.{},
    /// The string constants, in modified UTF-8. No two are the same.
    strings: []const []const u8 = &.{},
    class_objects: []const ClassObject = &.{},
    /// The packages of the modules.
    packages: []const Package = &.{},
    /// What the runtime makes for `main`.
    args: ?Args = null,
    /// The weak fields that code reads or writes, as the ownership file names
    /// them.
    weak: []const []const u8 = &.{},
    inits: []const ClassInit = &.{},
    /// Runs before `main`. Index into `inits`.
    main_init: ?usize = null,
    /// Indices into `classes` of what the runtime throws, by `library.Thrown`.
    thrown: Thrown = @splat(null),
    /// Something has to look at exceptions: a handler in reachable code, or
    /// `report`.
    catches: bool = false,
    /// Index into `methods` of what prints an exception that nothing caught,
    /// if that calls methods of the program.
    report: ?usize = null,
    threads: ?Threads = null,
    /// The writes that look for a circle through objects from streams.
    circles: construction.Changing = .{},
    /// The entry class has a version that `build` refuses, so the subset was not checked.
    skipped: bool = false,

    pub fn deinit(p: *Program) void {
        p.arena.deinit();
    }
};

pub const Args = struct {
    /// Index into `Program.arrays` of `String[]`.
    array: usize,
    /// Index into `Program.classes` of `String`.
    string: usize,
};

pub const Thrown = [std.enums.values(library.Thrown).len]?usize;

const Loaded = struct {
    entry_name: []const u8,
    /// The name under which the JVM finds it, with `.class`.
    file: []const u8 = "",
    /// Where on the class path it was, unless in the JAR of the program.
    container: ?[]const u8 = null,
    directory: bool = false,
    element: usize = 0,
    /// Comes from library.zig and not from the JAR.
    library: bool = false,
    cf: classfile.ClassFile,
    /// Number of the superclass walk that checked this class; 0 is none.
    walk: usize = 0,
    /// Whether what initializing it runs is known. If it runs anything, `init`
    /// is the index into `Plan.inits`.
    planned: bool = false,
    init: ?usize = null,
    supers: ?*const Supers = null,
    /// Index into `Plan.classes`, and the offset of each field in `cf.fields`.
    class: ?usize = null,
    offsets: []const u32 = &.{},
    /// For each field in `cf.fields`, unless none is weak.
    weak: []bool = &.{},
    /// No object of this class or its subclasses is ever in a cycle, as the
    /// ownership file says.
    acyclic: bool = false,
    /// The program makes objects of exactly this class.
    instantiated: bool = false,

    pub fn isWeak(l: *const Loaded, field: usize) bool {
        return l.weak.len != 0 and l.weak[field] or l.isReferent(field);
    }

    /// Whether the library says that the field is weak, and not the ownership
    /// file.
    fn isReferent(l: *const Loaded, field: usize) bool {
        return l.library and std.mem.eql(u8, l.cf.thisName(), library.reference) and std.mem.eql(u8, l.cf.fields[field].name, "referent");
    }
};

/// The classes and interfaces of the JAR that a class can be assigned to.
const Supers = struct {
    /// Indices into `Classes.list`, with the class itself.
    set: std.DynamicBitSetUnmanaged,
    /// One of them extends a class that is not in the JAR, so there are more.
    open: bool = false,
};

const object_name = library.object;

/// The classes the JVM could load from the JAR, by internal name. An entry
/// that declares another class is not loadable and is left out.
pub const Classes = struct {
    arena: Allocator,
    list: []Loaded,
    by_name: std.StringHashMapUnmanaged(usize) = .empty,
    /// Names of the types of arrays that the ownership file calls acyclic.
    acyclic_arrays: std.ArrayList([]const u8) = .empty,
    /// The modules of the program, if it has some.
    graph: ?*const modules.Graph = null,
    /// A text of the program can be a format with a date.
    has_dates: bool = false,
    /// A text of the program can be a pattern with the name of a character.
    has_names: bool = false,

    pub fn find(c: *const Classes, name: []const u8) ?usize {
        return c.by_name.get(name);
    }

    /// The module of a class of the program. Null is the unnamed one.
    fn moduleOf(c: *const Classes, index: usize) ?usize {
        return if (c.graph) |g| g.ofElement(c.list[index].element) else null;
    }

    /// The number that `Class` keeps in its flags: 0 for a class of Java, 1
    /// for the unnamed module, and then the modules.
    fn moduleNumber(c: *const Classes, index: usize) u32 {
        if (comesWithZjar(c, index)) return 0;
        return if (c.moduleOf(index)) |module| @intCast(module + 2) else 1;
    }

    /// Whether the program can have objects of a type other than an array.
    pub fn has(c: *const Classes, name: []const u8) bool {
        return std.mem.eql(u8, name, object_name) or c.find(name) != null;
    }

    pub fn supersOf(c: *const Classes, index: usize) error{OutOfMemory}!*const Supers {
        const class = &c.list[index];
        if (class.supers) |known| return known;
        const out = try c.arena.create(Supers);
        out.* = .{ .set = try .initEmpty(c.arena, c.list.len) };
        var pending: std.ArrayList(usize) = .empty;
        try pending.append(c.arena, index);
        while (pending.pop()) |i| {
            if (out.set.isSet(i)) continue;
            out.set.set(i);
            const cf = &c.list[i].cf;
            if (cf.superName()) |name| {
                if (c.find(name)) |next| try pending.append(c.arena, next) else out.open = true;
            }
            for (cf.interfaces) |iface| {
                if (c.find(cf.className(iface))) |next| try pending.append(c.arena, next) else out.open = true;
            }
        }
        class.supers = out;
        return out;
    }

    /// Whether an object of class `have` can be used as a `want`, which is
    /// another class. Neither is an array, and `want` is not `Object`.
    ///
    /// The JVM treats an interface as `Object` here (JVMS 4.10.1.2), and
    /// finds out when a method is called. The answer is `unknown` then: where
    /// objects are kept, the compiler relies on the declared type.
    pub fn fits(c: *const Classes, have: []const u8, want: []const u8) error{OutOfMemory}!bytecode.Fit {
        const to = c.find(want) orelse return .unknown;
        const is_interface = c.list[to].cf.access_flags & classfile.acc.interface != 0;
        if (std.mem.eql(u8, have, object_name)) return if (is_interface) .unknown else .no;
        const supers = try c.supersOf(c.find(have) orelse return .unknown);
        if (supers.set.isSet(to)) return .yes;
        return if (is_interface or supers.open) .unknown else .no;
    }

    /// Whether code of class `cf` may use this field only in objects of its
    /// own class: a protected one of a superclass in another package (JVMS
    /// 4.10.1.8). False also for a field that does not exist.
    pub fn onlyInOwn(c: *const Classes, cf: *const classfile.ClassFile, class_name: []const u8, name: []const u8, descriptor: []const u8) error{OutOfMemory}!bool {
        const named = c.superclass(cf, class_name) orelse return false;
        const found = (try findField(c, named, name, descriptor)) orelse return false;
        const owner = &c.list[found.class_index].cf;
        return isForeignProtected(cf, owner, owner.fields[found.field_index].access_flags);
    }

    /// The same for a method.
    pub fn methodOnlyInOwn(c: *const Classes, cf: *const classfile.ClassFile, class_name: []const u8, name: []const u8, descriptor: []const u8) bool {
        const named = c.superclass(cf, class_name) orelse return false;
        const found = findMethod(c, named, name, descriptor) orelse return false;
        const owner = &c.list[found.class_index].cf;
        return isForeignProtected(cf, owner, owner.methods[found.method_index].access_flags);
    }

    /// The same for a constructor of the class.
    pub fn onlyByOwn(c: *const Classes, cf: *const classfile.ClassFile, class_name: []const u8, descriptor: []const u8) bool {
        const owner = &c.list[c.superclass(cf, class_name) orelse return false].cf;
        const at = methodIndex(owner, "<init>", descriptor) orelse return false;
        return isForeignProtected(cf, owner, owner.methods[at].access_flags);
    }

    /// Whether this is the name of `cf` or of an interface in its own list.
    pub fn directInterface(c: *const Classes, cf: *const classfile.ClassFile, name: []const u8) bool {
        if (std.mem.eql(u8, name, cf.thisName())) return true;
        for (cf.interfaces) |iface| {
            if (std.mem.eql(u8, name, cf.className(iface))) return c.has(name);
        }
        return false;
    }

    /// The class with this name, if it is `cf` or a superclass.
    pub fn superclass(c: *const Classes, cf: *const classfile.ClassFile, name: []const u8) ?usize {
        const named = c.find(name) orelse return null;
        return if (isSubclass(c, c.find(cf.thisName()) orelse return null, named)) named else null;
    }
};

fn isForeignProtected(cf: *const classfile.ClassFile, owner: *const classfile.ClassFile, flags: u16) bool {
    return flags & classfile.acc.protected != 0 and !samePackage(cf.thisName(), owner.thisName());
}

const Job = struct { class_index: usize, method_index: usize };
const FieldAt = bytecode.FieldAt;

/// A method that is called for objects of some classes.
pub const Called = struct {
    /// What the instruction names. Its objects can be assigned to the class.
    const Key = struct { method: Job, class: usize };

    key: Key,
    /// The first call.
    from: Job,
    at: u16,
    /// What objects of exactly this class run, for each class that the program
    /// makes objects of. `class` is null for all arrays. `func` is null when
    /// there is no code to run.
    versions: std.ArrayList(Version) = .empty,

    const Version = struct { class: ?usize, func: ?usize };
};

/// What the reachable code needs, in the order in which it was found.
const Plan = struct {
    arena: Allocator,
    circles: construction.Changing = .{},
    /// Parallel to `Program.methods`.
    jobs: std.ArrayList(Job) = .empty,
    job_at: std.AutoHashMapUnmanaged(Job, usize) = .empty,
    fields: std.ArrayList(StaticField) = .empty,
    field_at: std.AutoHashMapUnmanaged(FieldAt, usize) = .empty,
    inits: std.ArrayList(ClassInit) = .empty,
    classes: std.ArrayList(Class) = .empty,
    /// Indices into `Classes.list` of the classes with objects.
    instantiated: std.ArrayList(usize) = .empty,
    called: std.ArrayList(Called) = .empty,
    called_at: std.AutoHashMapUnmanaged(Called.Key, usize) = .empty,
    test_at: std.StringArrayHashMapUnmanaged(void) = .empty,
    arrays: std.ArrayList(Array) = .empty,
    /// Names of the weak fields, for `Program.weak`.
    weak: std.ArrayList([]const u8) = .empty,
    array_at: std.StringArrayHashMapUnmanaged(usize) = .empty,
    string_at: std.StringArrayHashMapUnmanaged(void) = .empty,
    class_objects: std.StringArrayHashMapUnmanaged(ClassObject) = .empty,
    walks: usize = 0,
    catches: bool = false,
    /// As in `Program`.
    report: ?usize = null,
    threads: ?Threads = null,

    /// Lays out what the runtime throws. The program sees these objects only
    /// if it catches any.
    fn addThrown(p: *Plan, world: *const Classes) !Thrown {
        var out: Thrown = @splat(null);
        for (std.enums.values(library.Thrown), &out) |thrown, *class| {
            if ((thrown == .initializer or thrown == .no_class) and (p.inits.items.len == 0 or !p.catches)) continue;
            const index = world.find(thrown.className()).?;
            class.* = try p.addClass(world, index);
            if (p.catches) try p.addObjects(world, index);
        }
        return out;
    }

    /// Adds the version of each method that the program calls for objects of
    /// this class.
    fn addObjects(p: *Plan, world: *const Classes, index: usize) !void {
        if (world.list[index].instantiated) return;
        world.list[index].instantiated = true;
        try p.instantiated.append(p.arena, index);
        for (p.called.items) |*called| try p.addVersion(world, called, index);
    }

    /// Adds a method that is called for an object, with its versions in the
    /// classes that have objects.
    fn addCalled(p: *Plan, world: *const Classes, key: Called.Key, from: Job, at: u16) !usize {
        const known = try p.called_at.getOrPut(p.arena, key);
        if (!known.found_existing) {
            known.value_ptr.* = p.called.items.len;
            try p.called.append(p.arena, .{ .key = key, .from = from, .at = at });
            const called = &p.called.items[known.value_ptr.*];
            // The array of the arguments of `main` is always there. No array
            // has a method of its own.
            if (std.mem.eql(u8, world.list[key.class].cf.thisName(), object_name))
                try called.versions.append(p.arena, .{ .class = null, .func = try p.addMethod(key.method) });
            for (p.instantiated.items) |index| try p.addVersion(world, called, index);
        }
        return known.value_ptr.*;
    }

    fn addVersion(p: *Plan, world: *const Classes, called: *Called, index: usize) !void {
        if (!(try world.supersOf(index)).set.isSet(called.key.class)) return;
        const found = try select(world, index, called.key.method);
        try called.versions.append(p.arena, .{ .class = index, .func = if (found) |job| try p.addMethod(job) else null });
    }

    /// Decides where each call finds its method, when all are known.
    fn selectors(p: *Plan, world: *const Classes, array_table: *[]const ?usize) ![]const Selector {
        const out = try p.arena.alloc(Selector, p.called.items.len);
        // The last one is of the arrays.
        const tables = try p.arena.alloc(std.ArrayList(?usize), p.classes.items.len + 1);
        @memset(tables, .empty);
        for (p.called.items, out, 0..) |called, *selector, i| {
            const versions = called.versions.items;
            const same = for (versions) |v| {
                if (v.func != versions[0].func) break false;
            } else versions.len != 0;
            selector.target = if (same) .{ .func = versions[0].func.? } else .{ .slot = 0 };
            if (same) continue;
            var slot: usize = 0;
            for (versions) |v| slot = @max(slot, tables[p.tableOf(world, v.class)].items.len);
            for (versions) |v| {
                const table = &tables[p.tableOf(world, v.class)];
                try table.appendNTimes(p.arena, null, slot - table.items.len);
                try table.append(p.arena, v.func);
            }
            selector.target = if (twoOf(versions)) |funcs| .{ .either = .{ .selector = i, .slot = slot, .funcs = funcs } } else .{ .slot = slot };
        }
        for (p.classes.items, tables[0..p.classes.items.len]) |*class, table| class.table = table.items;
        array_table.* = tables[p.classes.items.len].items;
        return out;
    }

    /// The functions of these versions if there are two.
    fn twoOf(versions: []const Called.Version) ?[2]usize {
        if (versions.len == 0) return null;
        const first = versions[0].func orelse return null;
        var second: ?usize = null;
        for (versions) |v| {
            const func = v.func orelse return null;
            if (func == first or func == second) continue;
            if (second != null) return null;
            second = func;
        }
        return .{ first, second orelse return null };
    }

    fn tableOf(p: *const Plan, world: *const Classes, class: ?usize) usize {
        return if (class) |index| world.list[index].class.? else p.classes.items.len;
    }

    fn addString(p: *Plan, text: []const u8) !usize {
        return (try p.string_at.getOrPut(p.arena, text)).index;
    }

    /// Adds the object of `java/lang/Class` for a class that `link` has
    /// checked, for an array or for a primitive type.
    fn addClassObject(p: *Plan, world: *const Classes, name: []const u8) error{OutOfMemory}!usize {
        if (p.class_objects.getIndex(name)) |known| return known;
        const class = world.find(library.class).?;
        const ty = try p.addClass(world, class);
        try p.addObjects(world, class);
        const is_array = name[0] == '[';
        const cf = if (is_array) null else if (world.find(name)) |index| &world.list[index].cf else null;
        const super: ?[]const u8 = if (is_array) object_name else if (cf) |it| if (it.access_flags & classfile.acc.interface != 0) null else it.superName() else null;
        const component: ?[]const u8 = if (!is_array) null else if (bytecode.Elem.ofArray(name) == .ref) bytecode.componentOf(name) else library.primitiveType(name[1]);
        const object: ClassObject = .{
            .name = name,
            .type = ty,
            .texts = undefined,
            .super = if (super) |it| try p.addClassObject(world, it) else null,
            .component = if (component) |it| try p.addClassObject(world, it) else null,
            .flags = undefined,
        };
        const known = try p.class_objects.getOrPutValue(p.arena, name, object);
        const names = try describe(world, name);
        for (names.texts, &known.value_ptr.texts) |text, *index| index.* = if (text) |it| try p.addString(it) else null;
        known.value_ptr.flags = names.flags;
        return known.index;
    }

    /// The number of this method of the library, or null if the program does not call it.
    fn methodOf(p: *const Plan, world: *const Classes, class_name: []const u8, name: []const u8) ?usize {
        const class = world.find(class_name) orelse return null;
        for (world.list[class].cf.methods, 0..) |m, i| {
            if (std.mem.eql(u8, m.name, name)) return p.job_at.get(.{ .class_index = class, .method_index = i });
        }
        return null;
    }

    /// Whether the program can call this method of the library.
    fn reaches(p: *const Plan, world: *const Classes, class_name: []const u8, name: []const u8) bool {
        const class = world.find(class_name).?;
        for (world.list[class].cf.methods, 0..) |m, i| {
            if (std.mem.eql(u8, m.name, name)) return p.job_at.contains(.{ .class_index = class, .method_index = i });
        }
        return false;
    }

    /// The objects of `java/lang/Class` that the program can get without
    /// naming the class, and what it can do with all of them.
    fn finishClassObjects(p: *Plan, gpa: Allocator, diag: *Diag, world: *const Classes) !void {
        if (p.reaches(world, object_name, library.class_of)) {
            // The first one makes `Class` one of them.
            var i: usize = 0;
            while (i < p.instantiated.items.len) : (i += 1) _ = try p.addClassObject(world, world.list[p.instantiated.items[i]].cf.thisName());
            for (p.arrays.items) |array| _ = try p.addClassObject(world, array.name);
        }
        if (world.find(library.forms) != null) try p.finishForms(world);
        if (world.find(library.class_links) != null and (p.reaches(world, library.class_links, "link") or p.reaches(world, library.class_links, "modifiers"))) {
            // They add others.
            var i: usize = 0;
            while (i < p.class_objects.count()) : (i += 1) {
                if (p.class_objects.values()[i].links != null) continue;
                const links = try p.linksOf(gpa, diag, world, p.class_objects.keys()[i]);
                p.class_objects.values()[i].links = links;
            }
        }
        try p.finishMembers(gpa, diag, world);
        if (p.reaches(world, library.members, @tagName(library.Written.array))) {
            var i: usize = 0;
            while (i < p.class_objects.count()) : (i += 1) {
                const name = p.class_objects.keys()[i];
                if (p.class_objects.values()[i].array != null) continue;
                const array = if (name[0] == '.')
                    library.arrayOfPrimitive(name) orelse continue
                else if (name[0] == '[') of_array: {
                    // There is one more of these for each, without end.
                    for ([_][]const []const u8{ p.test_at.keys(), p.array_at.keys(), p.class_objects.keys() }) |known| for (known) |deeper| {
                        if (deeper.len > name.len and deeper[0] == '[' and std.mem.endsWith(u8, deeper, name)) break :of_array try std.mem.concat(p.arena, u8, &.{ "[", name });
                    };
                    continue;
                } else try std.fmt.allocPrint(p.arena, "[L{s};", .{name});
                const index = try p.addArray(array, 1);
                p.class_objects.values()[i].array = index;
                _ = try p.addClassObject(world, array);
            }
        }
        if (p.reaches(world, library.class, library.is_instance)) {
            for (p.class_objects.values()) |*object| {
                if (object.instances == null and !library.isPrimitive(object.name)) object.instances = try p.addTest(object.name);
            }
        }
        if (!p.reaches(world, library.class, library.constants_of)) return;
        p.catches = true;
        for (p.class_objects.values()) |*object| {
            if (object.constants != null or object.flags & library.enum_flag == 0) continue;
            const class = world.find(object.name).?;
            const descriptor = try std.fmt.allocPrint(p.arena, "()[L{s};", .{object.name});
            const method = methodIndex(&world.list[class].cf, "values", descriptor) orelse continue;
            const m = &world.list[class].cf.methods[method];
            const wanted = classfile.acc.public | classfile.acc.static;
            if (m.access_flags & wanted != wanted or m.code == null) continue;
            try initialize(gpa, diag, world, p, class);
            object.constants = .{ .init = world.list[class].init, .values = try p.addMethod(.{ .class_index = class, .method_index = method }) };
        }
    }

    /// What writes and reads the objects of the classes in streams.
    fn finishForms(p: *Plan, world: *const Classes) !void {
        if (p.reaches(world, library.forms, "known")) {
            // A stream can name any of these. Of the library those that the program
            // names itself, and what is in most streams.
            var named: std.StringHashMapUnmanaged(void) = .empty;
            for (serial.usual) |name| try named.put(p.arena, name, {});
            for (world.list) |*class| if (!class.library) for (class.cf.constants) |constant| {
                if (constant == .class) try named.put(p.arena, class.cf.constants[constant.class].utf8, {});
            };
            for (world.list, 0..) |*class, i| {
                const name = class.cf.thisName();
                if (class.library and !named.contains(name) or class.cf.host != null or world.find(name) != i) continue;
                if (world.find(try serial.className(p.arena, name)) != null) _ = try p.addClassObject(world, name);
            }
        }
        if (!p.reaches(world, library.forms, "form")) return;
        p.catches = true;
        for (p.class_objects.values()) |*object| {
            if (object.form != null or object.name[0] == '[' or object.name[0] == '.') continue;
            const own = world.find(library.forms).?;
            const at: Job = if (methodIndex(&world.list[own].cf, try serial.ownName(p.arena, object.name), serial.make_descriptor)) |method|
                .{ .class_index = own, .method_index = method }
            else if (world.find(try serial.className(p.arena, object.name))) |class|
                .{ .class_index = class, .method_index = methodIndex(&world.list[class].cf, serial.make, serial.make_descriptor).? }
            else
                continue;
            object.form = try p.addMethod(at);
        }
    }

    /// What the program can ask of the members of the classes whose objects it
    /// can get.
    fn finishMembers(p: *Plan, gpa: Allocator, diag: *Diag, world: *const Classes) !void {
        if (p.reaches(world, library.members, @tagName(library.Written.initialize))) {
            p.catches = true;
            for (p.class_objects.values()) |*object| {
                if (object.init != null) continue;
                const class = world.find(object.name) orelse continue;
                try initialize(gpa, diag, world, p, class);
                object.init = world.list[class].init;
            }
        }
        const calls = p.reaches(world, library.members, @tagName(library.Written.call));
        const fields = p.reaches(world, library.members, @tagName(library.Written.field));
        var lists: [reflection.lists.len]bool = undefined;
        for (reflection.lists, &lists) |name, *reached| reached.* = p.reaches(world, library.members, name);
        const proxies = p.reaches(world, library.members, reflection.makes_proxy);
        var answers: [reflection.answers.len]bool = undefined;
        for (reflection.answers, &answers) |name, *reached| reached.* = p.reaches(world, library.members, name);
        if (!calls and !fields and !proxies and std.mem.indexOfScalar(bool, &(lists ++ answers), true) == null) return;
        p.catches = true;
        for (p.class_objects.values()) |*object| {
            const index = world.find(object.name) orelse continue;
            object.nest = world.find(nestHost(world, &world.list[index].cf)).?;
            const class = world.find(try reflection.className(p.arena, object.name)) orelse continue;
            const methods = world.list[class].cf.methods;
            var members: Members = object.members orelse .{};
            for (methods, 0..) |*method, i| {
                for (reflection.lists, lists, &members.lists) |name, reached, *list| {
                    if (reached and std.mem.eql(u8, method.name, name)) list.* = try p.addMethod(.{ .class_index = class, .method_index = i });
                }
            }
            {
                var accesses: std.ArrayList(Members.Access) = .empty;
                for (methods, 0..) |*method, i| if (reflection.accessNumber(method)) |number| {
                    if (!(if (number < 0) fields else calls)) continue;
                    try accesses.append(p.arena, .{ .number = number, .method = try p.addMethod(.{ .class_index = class, .method_index = i }) });
                };
                members.accesses = accesses.items;
            }
            if (proxies and members.makes_proxy == null) for (methods, 0..) |*method, i| {
                if (std.mem.eql(u8, method.name, reflection.makes_proxy)) members.makes_proxy = try p.addMethod(.{ .class_index = class, .method_index = i });
            };
            for (answers, &members.answers, 0..) |reached, *list, kind| {
                if (!reached or list.len != 0) continue;
                var all: std.ArrayList(Members.Access) = .empty;
                for (methods, 0..) |*method, i| if (reflection.answerNumber(method, kind)) |number| {
                    try all.append(p.arena, .{ .number = number, .method = try p.addMethod(.{ .class_index = class, .method_index = i }) });
                };
                list.* = all.items;
            }
            object.members = members;
        }
    }

    fn linksOf(p: *Plan, gpa: Allocator, diag: *Diag, world: *const Classes, name: []const u8) !ClassLinks {
        const acc = classfile.acc;
        if (library.isPrimitive(name)) return .{ .modifiers = acc.public | acc.final | acc.abstract };
        if (name[0] == '[') {
            const leaf = bytecode.leafClass(name) orelse return .{ .modifiers = acc.public | acc.final | acc.abstract };
            const held = modifiersOf(&world.list[world.find(leaf).?]);
            return .{ .modifiers = held & (acc.public | acc.private | acc.protected) | acc.final | acc.abstract };
        }
        const class = &world.list[world.find(name).?];
        var interfaces: std.ArrayList(usize) = .empty;
        for (class.cf.interfaces) |index| {
            const above = class.cf.className(index);
            // Some hold a constant in library.zig.
            if (class.library and std.mem.indexOfScalar(u8, above, '-') != null) continue;
            try interfaces.append(p.arena, try p.addClassObject(world, above));
        }
        const declaring = if (innerClass(&class.cf, class.library).outer) |outer| try p.outerClass(gpa, diag, world, outer) else null;
        const around = if (class.cf.attribute(.EnclosingMethod)) |data| classConstant(&class.cf, std.mem.readInt(u16, data[0..2], .big)) else null;
        return .{
            .modifiers = modifiersOf(class),
            .declaring = declaring,
            .enclosing = if (around) |outer| try p.outerClass(gpa, diag, world, outer) else declaring,
            .interfaces = interfaces.items,
        };
    }

    fn outerClass(p: *Plan, gpa: Allocator, diag: *Diag, world: *const Classes, name: []const u8) !ClassLinks.Outer {
        const index = world.find(name) orelse return .{ .missing = try p.addString(name) };
        try link(gpa, diag, world, p, index);
        return .{ .class = try p.addClassObject(world, name) };
    }

    fn addTest(p: *Plan, name: []const u8) !usize {
        return (try p.test_at.getOrPut(p.arena, name)).index;
    }

    fn typeTests(p: *Plan, world: *const Classes) ![]const Test {
        const out = try p.arena.alloc(Test, p.test_at.count());
        for (p.test_at.keys(), out) |name, *check| {
            const wanted: bytecode.Ty = .{ .object = name };
            var passing: std.ArrayList(usize) = .empty;
            for (p.instantiated.items) |index| {
                const have: bytecode.Ty = .{ .object = world.list[index].cf.thisName() };
                if (try bytecode.fits(world, have, wanted) == .yes) try passing.append(p.arena, world.list[index].class.?);
            }
            for (p.arrays.items, p.classes.items.len..) |array, number| {
                if (try bytecode.fits(world, .{ .object = array.name }, wanted) == .yes) try passing.append(p.arena, number);
            }
            std.mem.sortUnstable(usize, passing.items, {}, std.sort.asc(usize));
            check.* = .{ .name = name, .types = passing.items };
        }
        return out;
    }

    /// Adds the type of an array, and those of the arrays in it that the same
    /// instruction makes.
    fn addArray(p: *Plan, name: []const u8, sizes: usize) !usize {
        const component = if (sizes > 1) try p.addArray(name[1..], sizes - 1) else null;
        const known = try p.array_at.getOrPut(p.arena, name);
        if (!known.found_existing) {
            known.value_ptr.* = p.arrays.items.len;
            const holds = if (bytecode.Elem.ofArray(name) == .ref) try p.addTest(bytecode.componentOf(name)) else null;
            try p.arrays.append(p.arena, .{ .name = name, .component = null, .holds = holds });
        }
        const array = &p.arrays.items[known.value_ptr.*];
        if (component != null) array.component = component;
        return known.value_ptr.*;
    }

    fn addMethod(p: *Plan, job: Job) !usize {
        const known = try p.job_at.getOrPut(p.arena, job);
        if (!known.found_existing) {
            known.value_ptr.* = p.jobs.items.len;
            try p.jobs.append(p.arena, job);
        }
        return known.value_ptr.*;
    }

    /// The report of the runtime calls nothing of the program, and knows only
    /// causes that end.
    fn addReport(p: *Plan, world: *const Classes) !void {
        p.catches = true;
        if (p.threads != null) return;
        p.report = try p.addMethod(findMethod(world, world.find(library.throwable).?, library.report, "(Ljava/lang/Throwable;)V").?);
    }

    /// The program uses a method of `Thread`. So where it begins a thread, ends
    /// one, or ends itself, the runtime calls these.
    fn addThreads(p: *Plan, world: *const Classes) !void {
        if (p.threads != null) return;
        p.catches = true;
        const thread = world.find(library.thread).?;
        p.report = try p.addMethod(findMethod(world, thread, "failed", "(Ljava/lang/Throwable;)V").?);
        p.threads = .{
            .enter = try p.addMethod(findMethod(world, thread, "enter", "(Ljava/lang/Thread;)V").?),
            .finish = try p.addMethod(findMethod(world, thread, "finish", "()V").?),
        };
    }

    fn addField(p: *Plan, world: *const Classes, at: FieldAt) !usize {
        const known = try p.field_at.getOrPut(p.arena, at);
        if (!known.found_existing) {
            known.value_ptr.* = p.fields.items.len;
            const cf = &world.list[at.class_index].cf;
            const field = &cf.fields[at.field_index];
            try p.fields.append(p.arena, .{
                .class_name = cf.thisName(),
                .name = field.name,
                .ty = bytecode.Elem.ofDescriptor(field.descriptor).prim(),
                .bits = 0,
            });
            const made = &p.fields.items[known.value_ptr.*];
            switch (initialValue(cf, field) orelse return known.value_ptr.*) {
                .bits => |bits| made.bits = bits,
                .string => |text| made.string = try p.addString(text),
            }
        }
        return known.value_ptr.*;
    }

    /// The number of a weak field in the messages of the runtime.
    fn addWeak(p: *Plan, class: *const Loaded, index: usize) !usize {
        if (class.isReferent(index)) return library.referent;
        const field = &class.cf.fields[index];
        const name = try std.fmt.allocPrint(p.arena, "{s}.{s}:{s}", .{ class.cf.thisName(), field.name, field.descriptor });
        for (p.weak.items, 0..) |known, i| if (std.mem.eql(u8, known, name)) return i;
        try p.weak.append(p.arena, name);
        return p.weak.items.len - 1;
    }

    /// Lays out the objects of a class whose superclasses `link` has checked:
    /// first the fields of the superclass, then its own.
    fn addClass(p: *Plan, world: *const Classes, index: usize) !usize {
        var chain: std.ArrayList(usize) = .empty;
        var at: ?usize = index;
        while (at) |i| {
            if (world.list[i].class != null) break;
            try chain.append(p.arena, i);
            at = world.find(world.list[i].cf.superName().?);
        }
        while (chain.pop()) |i| {
            const class = &world.list[i];
            const cf = &class.cf;
            const super = world.list[world.find(cf.superName().?).?].class.?;
            var size = p.classes.items[super].size;
            var references: std.ArrayList(u32) = .empty;
            var weak: std.ArrayList(u32) = .empty;
            const offsets = try p.arena.alloc(u32, cf.fields.len);
            for (cf.fields, offsets, 0..) |field, *offset, at_field| {
                offset.* = 0;
                if (field.access_flags & classfile.acc.static != 0) continue;
                const elem = bytecode.Elem.ofDescriptor(field.descriptor);
                offset.* = std.mem.alignForward(u32, size, elem.size());
                size = offset.* + elem.size();
                // The runtime sees to that of a `Reference`.
                if (elem == .ref and !class.isReferent(at_field)) try (if (class.isWeak(at_field)) &weak else &references).append(p.arena, offset.*);
            }
            class.offsets = offsets;
            class.class = p.classes.items.len;
            try p.classes.append(p.arena, .{ .name = cf.thisName(), .super = super, .size = size, .references = references.items, .weak = weak.items });
        }
        return world.list[index].class.?;
    }
};

const Loc = struct {
    /// Gives the entry and the name of the class.
    class: ?*const Loaded = null,
    entry: []const u8 = "",
    class_name: []const u8 = "",
    method_name: ?[]const u8 = null,
    method_descriptor: ?[]const u8 = null,
    bytecode_offset: ?u16 = null,
    class_file_offset: ?usize = null,
    opcode_name: ?[]const u8 = null,
};

pub fn load(
    gpa: Allocator,
    path: *const classpath.ClassPath,
    main_binary_name: []const u8,
    policy: Policy,
    diag: *Diag,
) !Program {
    var arena = std.heap.ArenaAllocator.init(gpa);
    if (loadInner(gpa, &arena, path, main_binary_name, policy, diag)) |result| {
        return .{
            .arena = arena,
            .methods = result.methods,
            .fields = result.fields,
            .classes = result.classes,
            .selectors = result.selectors,
            .arrays = result.arrays,
            .array_table = result.array_table,
            .tests = result.tests,
            .strings = result.strings,
            .class_objects = result.class_objects,
            .packages = result.packages,
            .args = result.args,
            .weak = result.weak,
            .inits = result.inits,
            .main_init = result.main_init,
            .thrown = result.thrown,
            .catches = result.catches,
            .report = result.report,
            .threads = result.threads,
            .circles = result.circles,
            .skipped = result.skipped,
        };
    } else |err| {
        arena.deinit();
        return err;
    }
}

fn parseClass(gpa: Allocator, arena: Allocator, data: []const u8, of: Loaded, diag: *Diag) !Loaded {
    var class = of;
    var cdiag: classfile.Diagnostic = .{};
    class.cf = classfile.parse(arena, try arena.dupe(u8, data), &cdiag) catch |err| {
        try publish(gpa, diag, .{
            .entry = class.entry_name,
            .method_name = cdiag.member_name,
            .method_descriptor = cdiag.member_descriptor,
            .class_file_offset = cdiag.offset,
        });
        if (class.container) |c| diag.container = try gpa.dupe(u8, c);
        diag.directory = class.directory;
        return err;
    };
    // From version 51 on there are none (JVMS 4.9.1).
    if (class.cf.major < 51) {
        const methods = try arena.dupe(classfile.Method, class.cf.methods);
        for (methods) |*method| if (method.code) |code| {
            method.code = try subroutines.expand(arena, code);
        };
        class.cf.methods = methods;
    }
    return class;
}

/// Adds the classes of the other files of the class path that `main_path` or
/// a class added before names, or that a string or a line of `reflect` names, so
/// the program can load no others.
fn addReferenced(gpa: Allocator, arena: Allocator, path: *const classpath.ClassPath, classes: *std.ArrayList(Loaded), main_path: []const u8, reflect: ?Declarations, diag: *Diag) !void {
    if (path.elements.len == 1 and path.start == null) return;
    var names: std.StringArrayHashMapUnmanaged(void) = .empty;
    try names.put(arena, main_path[0 .. main_path.len - ".class".len], {});
    var next_name: usize = 0;
    var next_class: usize = 0;
    var next_service: usize = 0;
    // Of the classes whose annotations and generic types the program can get.
    var next_asked: usize = 0;
    var next_text: usize = 0;
    var texts: std.StringArrayHashMapUnmanaged(void) = .empty;
    if (reflect) |file| {
        var lines = std.mem.splitScalar(u8, file.text, '\n');
        while (lines.next()) |raw| {
            const it = std.mem.trim(u8, raw, " \t\r");
            if (it.len == 0 or it[0] == '#') continue;
            if (!std.mem.endsWith(u8, it, ".*")) {
                try addNamed(arena, &names, it);
                continue;
            }
            const package = try arena.dupe(u8, it[0 .. it.len - ".*".len]);
            std.mem.replaceScalar(u8, package, '.', '/');
            var pdiag: classpath.Diag = .{};
            const files = path.classFiles(&pdiag) catch |err| {
                try publishFile(gpa, diag, pdiag.at, "");
                return err;
            };
            for (files) |name| if (std.mem.eql(u8, modules.packageOf(name), package)) try names.put(arena, name[0 .. name.len - ".class".len], {});
        }
    }
    var has_bundles = path.graph != null;
    while (true) {
        while (next_name < names.count()) : (next_name += 1) {
            const name = names.keys()[next_name];
            if (isPlatform(name)) continue;
            const file = try std.mem.concat(arena, u8, &.{ name, ".class" });
            if (path.start == null and path.isInJar(file) and path.elements[0].files.contains(file)) continue; // added already
            var pdiag: classpath.Diag = .{};
            const found = path.read(file, &pdiag) catch |err| {
                try publishFile(gpa, diag, pdiag.at, file);
                return err;
            } orelse continue;
            const at = path.location(found.element, found.name);
            try classes.append(arena, try parseClass(gpa, arena, found.data, .{ .entry_name = found.name, .file = file, .container = at.container, .directory = at.directory, .element = found.element, .cf = undefined }, diag));
        }
        if (next_class == classes.items.len) {
            if (next_asked != classes.items.len and usesReflection(classes.items)) {
                const context: Named = .{ .arena = arena, .names = &names };
                if (usesPackages(classes.items)) {
                    for (classes.items) |*class| if (try packageInfo(arena, class.cf.thisName())) |name| try names.put(arena, name, {});
                }
                for (classes.items[next_asked..]) |*class| {
                    const cf = &class.cf;
                    try reflection.namedIn(cf, cf.attributes, context);
                    for (cf.fields) |field| try reflection.namedIn(cf, field.attributes, context);
                    for (cf.methods) |method| try reflection.namedIn(cf, method.attributes, context);
                }
                next_asked = classes.items.len;
                continue;
            }
            if (next_text != texts.count() and usesNames(classes.items)) {
                for (texts.keys()[next_text..]) |text| try addNamed(arena, &names, text);
                next_text = texts.count();
                continue;
            }
            if (!has_bundles and usesBundles(classes.items)) {
                has_bundles = true;
                var pdiag: classpath.Diag = .{};
                const all = bundles.named(gpa, arena, path, &pdiag) catch |err| {
                    try publishFile(gpa, diag, pdiag.at, "");
                    return err;
                };
                for (all) |name| try names.put(arena, name, {});
                continue;
            }
            if (next_service == names.count() or !namesClass(classes.items, services.loader)) return;
            // They get into a program with the class of the service.
            const all = try servicesOf(gpa, arena, path, names.keys()[next_service], diag);
            next_service += 1;
            for (all orelse &.{}) |provider| try names.put(arena, provider.name, {});
            continue;
        }
        const cf = &classes.items[next_class].cf;
        next_class += 1;
        for (cf.constants) |constant| switch (constant) {
            .class => |i| {
                const name = cf.utf8(i);
                if (name[0] == '[') try addNames(arena, &names, name) else try names.put(arena, name, {});
            },
            .string => |i| try texts.put(arena, cf.utf8(i), {}),
            else => {},
        };
        // The member that a constant names has the same descriptor.
        for (cf.fields) |field| try addNames(arena, &names, field.descriptor);
        for (cf.methods) |method| try addNames(arena, &names, method.descriptor);
    }
}

const Named = struct {
    arena: Allocator,
    names: *std.StringArrayHashMapUnmanaged(void),

    pub fn see(context: Named, name: []const u8) !void {
        try context.names.put(context.arena, name, {});
    }
};

/// Adds the class that a text names as `Class.forName` reads it, if it does.
fn addNamed(arena: Allocator, names: *std.StringArrayHashMapUnmanaged(void), text: []const u8) !void {
    for (try reflection.namesIn(arena, text)) |of| {
        const name = try reflection.classIn(arena, of) orelse continue;
        if (name[0] == '[') try addNames(arena, names, name) else try names.put(arena, name, {});
    }
}

fn namesClass(classes: []const Loaded, name: []const u8) bool {
    for (classes) |*class| for (class.cf.constants) |constant| {
        if (constant == .class and std.mem.eql(u8, class.cf.utf8(constant.class), name)) return true;
    };
    return false;
}

const logging = "java/util/logging/";
const logger = logging ++ "Logger";
/// How the parameters of `logrb` start if one is the name of a bundle.
const logrb = "(L" ++ logging ++ "Level;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;";

/// Whether the classes can ask for a bundle, also through a logger that has the
/// name of one, or a level of their own.
fn usesBundles(classes: []const Loaded) bool {
    if (namesClass(classes, bundles.bundle)) return true;
    for (classes) |*class| {
        if (class.cf.superName()) |super| if (std.mem.eql(u8, super, logger) or std.mem.eql(u8, super, logging ++ "Level")) return true;
        for (class.cf.constants) |constant| if (constant == .utf8) {
            const text = constant.utf8;
            if (std.mem.eql(u8, text, "getAnonymousLogger") or std.mem.startsWith(u8, text, logrb) or
                std.mem.eql(u8, text, "(Ljava/lang/String;Ljava/lang/String;)L" ++ logger ++ ";")) return true;
        };
    }
    return false;
}

fn usesReflection(classes: []const Loaded) bool {
    for (classes) |*class| for (class.cf.constants) |constant| if (reflection.uses(constant)) return true;
    return false;
}

fn usesClasses(classes: []const Loaded) bool {
    for (classes) |*class| for (class.cf.constants) |constant| if (reflection.usesClasses(constant)) return true;
    return false;
}

fn usesPackages(classes: []const Loaded) bool {
    for (classes) |*class| for (class.cf.constants) |constant| if (reflection.usesPackages(constant)) return true;
    return false;
}

/// The name of the class file that has the annotations of a package.
fn packageInfo(arena: Allocator, name: []const u8) !?[]const u8 {
    const package = modules.packageOf(name);
    return if (package.len == 0) null else try std.mem.concat(arena, u8, &.{ package, "/package-info" });
}

const no_texts = "\x01\x01\x01\x01\x01\x01\x01";

/// What the manifests say about the packages of the classes, for PackageNotes.java:
/// each has a name with a space on both sides, and then the seven texts that it asks for.
/// Each of these ends with U+0001, and begins with a `=` if it is there.
fn packageVersions(arena: Allocator, path: *const classpath.ClassPath, world: *const Classes, in_path: usize) ![]const u8 {
    var all: std.ArrayList(u8) = .empty;
    var seen: std.StringHashMapUnmanaged([]const u8) = .empty;
    for (world.list[0..in_path], 0..) |*class, i| {
        const package = modules.packageOf(class.cf.thisName());
        if (package.len == 0 or class.library or world.moduleNumber(i) != 1) continue;
        const manifest = path.elements[class.element].manifest;
        var texts: std.ArrayList(u8) = .empty;
        if (manifest) |*mf| for ([_][]const u8{
            "Specification-Title",    "Specification-Version", "Specification-Vendor", "Implementation-Title",
            "Implementation-Version", "Implementation-Vendor", "Sealed",
        }) |name| {
            if (mf.ofPackage(package, name)) |value| {
                try texts.append(arena, '=');
                try texts.appendSlice(arena, value);
            }
            try texts.append(arena, 1);
        } else try texts.appendSlice(arena, no_texts);
        const known = try seen.getOrPut(arena, package);
        if (!known.found_existing) known.value_ptr.* = texts.items;
        // It depends on the class that the program uses first.
        if (known.found_existing and !std.mem.eql(u8, known.value_ptr.*, texts.items)) known.value_ptr.* = "?";
    }
    var packages = seen.iterator();
    var names: std.ArrayList([]const u8) = .empty;
    while (packages.next()) |it| {
        if (std.mem.eql(u8, it.value_ptr.*, no_texts)) continue;
        const name = try std.mem.concat(arena, u8, &.{ " ", it.key_ptr.*, " ", it.value_ptr.* });
        std.mem.replaceScalar(u8, name[0 .. it.key_ptr.len + 2], '/', '.');
        try names.append(arena, name);
    }
    // The same order for each build.
    std.mem.sort([]const u8, names.items, {}, struct {
        fn lessThan(_: void, a: []const u8, b: []const u8) bool {
            return std.mem.lessThan(u8, a, b);
        }
    }.lessThan);
    for (names.items) |name| try all.appendSlice(arena, name);
    return all.items;
}

/// Whether the classes can ask for a class with a name.
fn usesNames(classes: []const Loaded) bool {
    for (classes) |*class| for (class.cf.constants) |constant| if (reflection.usesNames(constant)) return true;
    return false;
}

/// Adds what reflection.zig makes: the members of each class, and the classes
/// whose names the program has as strings or, already in `found`, in the file of
/// `--reflect`.
fn addReflection(gpa: Allocator, arena: Allocator, path: *const classpath.ClassPath, world: *const Classes, classes: *std.ArrayList(Loaded), in_path: usize, in_program: usize, found: *std.StringArrayHashMapUnmanaged([]const u8), diag: *Diag) !void {
    var named: reflection.Named = .{};
    for (world.list[0..in_program]) |*class| try named.add(arena, &class.cf);
    if (usesNames(world.list[0..in_path])) {
        var strings = named.strings.keyIterator();
        while (strings.next()) |text| for (try reflection.namesIn(arena, text.*)) |of| {
            const name = try reflection.classIn(arena, of) orelse continue;
            const element = if (name[0] == '[') bytecode.leafClass(name) else name;
            if (element) |it| if (!world.has(it)) continue;
            try found.put(arena, of, name);
        };
    }
    const uses_packages = usesPackages(world.list[0..in_path]);
    if (uses_packages) for (world.list[0..in_path]) |*class| {
        const name = try packageInfo(arena, class.cf.thisName()) orelse continue;
        if (!world.has(name)) continue;
        const dotted = try arena.dupe(u8, name);
        std.mem.replaceScalar(u8, dotted, '/', '.');
        try found.put(arena, dotted, name);
    };
    for (found.values()) |name| try named.types.put(arena, name, {});
    // The same order for each build.
    const Order = struct {
        keys: []const []const u8,
        pub fn lessThan(order: @This(), a: usize, b: usize) bool {
            return std.mem.lessThan(u8, order.keys[a], order.keys[b]);
        }
    };
    found.sort(Order{ .keys = found.keys() });
    const all = try arena.alloc(reflection.Found, found.count());
    for (all, found.keys(), found.values()) |*it, name, class| it.* = .{ .name = name, .class = class };

    var each_class: std.ArrayList(reflection.Found) = .empty;
    if (usesClasses(world.list[0..in_path])) for (world.list[0..in_path], 0..) |*class, i| {
        const name = class.cf.thisName();
        if (world.find(name) != i or class.cf.host != null) continue;
        const dotted = try arena.dupe(u8, name);
        std.mem.replaceScalar(u8, dotted, '/', '.');
        try each_class.append(arena, .{ .name = dotted, .class = name });
    };

    var others: std.ArrayList(u8) = .empty;
    try others.append(arena, ' ');
    var pdiag: classpath.Diag = .{};
    const files = path.classFiles(&pdiag) catch |err| {
        try publishFile(gpa, diag, pdiag.at, "");
        return err;
    };
    for (files) |file| {
        const name = try arena.dupe(u8, file[0 .. file.len - ".class".len]);
        if (isPlatform(name)) continue;
        std.mem.replaceScalar(u8, name, '/', '.');
        if (found.contains(name)) continue;
        try others.appendSlice(arena, name);
        try others.append(arena, ' ');
    }
    var module_names: std.ArrayList(u8) = .empty;
    if (world.graph) |g| for (g.modules) |*m| {
        try module_names.appendSlice(arena, m.name);
        try module_names.append(arena, ' ');
    };
    const packages = try arena.dupe(u8, modules.platform_packages);
    for (packages) |*c| c.* = switch (c.*) {
        '/' => '.',
        '\n' => ' ',
        else => c.*,
    };
    var proxies: reflection.Proxies = .{ .arena = arena };
    var uses_proxies = false;
    for (world.list[0..in_path]) |*class| if (try proxies.isUsed(&class.cf)) {
        uses_proxies = true;
    };
    for (world.list, 0..) |*class, i| {
        if (world.find(class.cf.thisName()) != i) continue;
        // Annotations are proxies.
        if (class.cf.access_flags & classfile.acc.annotation != 0) try proxies.add(world, &.{class.cf.thisName()});
        if (uses_proxies and i < in_path) try proxies.addFrom(world, &class.cf);
    }
    const has_special = proxies.is_listed or for (world.list[0..in_program]) |*class| {
        if (for (class.cf.constants) |constant| {
            if (reflection.usesSpecial(constant)) break true;
        } else false) break true;
    } else false;
    var made: std.ArrayList(classfile.ClassFile) = .empty;
    for (proxies.list.items) |of| if (try reflection.proxyClass(arena, world, of)) |cf| try made.append(arena, cf);
    for (world.list, 0..) |*class, i| {
        const name = class.cf.thisName();
        if (world.find(name) != i or class.cf.host != null) continue;
        errdefer publish(gpa, diag, .{ .class = class }) catch {};
        try made.append(arena, try reflection.membersClass(arena, world, &class.cf, class.library, &named, &proxies, has_special));
    }
    // `world.list` is the list that these make longer.
    try classes.append(arena, .{ .entry_name = "java.base", .library = true, .cf = try reflection.namesClass(arena, all, each_class.items, others.items, module_names.items, try std.mem.concat(arena, u8, &.{ " ", packages, " " }), if (uses_packages) try packageVersions(arena, path, world, in_path) else "") });
    for (made.items) |cf| try classes.append(arena, .{ .entry_name = "java.base", .cf = cf });
}

/// Reads the lines of a file for `--reflect`:
///
///     com.example.Plugin
///     com.example.plugins.*
///
/// `line` is where it failed, from 1.
fn declareReflection(arena: Allocator, world: *const Classes, text: []const u8, in_path: usize, found: *std.StringArrayHashMapUnmanaged([]const u8), line: *usize) !void {
    var lines = std.mem.splitScalar(u8, text, '\n');
    while (lines.next()) |raw| {
        line.* += 1;
        const it = std.mem.trim(u8, raw, " \t\r");
        if (it.len == 0 or it[0] == '#') continue;
        if (std.mem.endsWith(u8, it, ".*")) {
            const package = try arena.dupe(u8, it[0 .. it.len - ".*".len]);
            std.mem.replaceScalar(u8, package, '.', '/');
            var any = false;
            for (world.list[0..in_path], 0..) |*class, i| {
                const name = class.cf.thisName();
                if (world.find(name) != i or class.cf.host != null or !std.mem.eql(u8, modules.packageOf(name), package)) continue;
                const shown = try arena.dupe(u8, name);
                std.mem.replaceScalar(u8, shown, '/', '.');
                try found.put(arena, shown, name);
                any = true;
            }
            if (!any) return error.NoSuchClass;
            continue;
        }
        const name = try reflection.classIn(arena, it) orelse return error.BadDeclaration;
        const element = if (name[0] == '[') bytecode.leafClass(name) else name;
        if (element) |of| if (!world.has(of)) return error.NoSuchClass;
        try found.put(arena, it, name);
    }
}

fn servicesOf(gpa: Allocator, arena: Allocator, path: *const classpath.ClassPath, service: []const u8, diag: *Diag) !?[]const services.Named {
    var pdiag: classpath.Diag = .{};
    return services.named(arena, path, service, &pdiag) catch |err| {
        try publishFile(gpa, diag, pdiag.at, "");
        return err;
    };
}

/// Java asks a class of the program for the loggers of `System` if there is one.
fn checkLoggers(gpa: Allocator, arena: Allocator, path: *const classpath.ClassPath, diag: *Diag) !void {
    const finder = library.logger_interface ++ "Finder";
    const all = try servicesOf(gpa, arena, path, finder, diag) orelse return;
    if (all.len == 0) return;
    try publish(gpa, diag, .{ .entry = services.directory ++ finder, .class_name = all[0].name });
    return error.UnsupportedProvider;
}

/// Adds the classes that `services.zig` makes, for a program that names
/// `ServiceLoader`.
fn addServices(gpa: Allocator, arena: Allocator, path: *const classpath.ClassPath, world: *const Classes, classes: *std.ArrayList(Loaded), diag: *Diag) !void {
    const of: Loaded = .{ .entry_name = "java.base", .cf = undefined };
    var found: std.ArrayList([]const u8) = .empty;
    for (world.list, 0..) |*class, i| {
        const service = class.cf.thisName();
        if (world.find(service) != i or class.cf.host != null) continue;
        const all = try servicesOf(gpa, arena, path, service, diag) orelse continue;
        var providers: std.ArrayList(services.Found) = .empty;
        for (all) |provider| {
            // Java passes over a class of a module that a file names.
            if (!provider.by_module and isPlatform(provider.name)) {
                if (world.find(provider.name) != null) continue;
                try publish(gpa, diag, .{ .entry = try std.mem.concat(arena, u8, &.{ services.directory, try binaryName(arena, service) }), .class_name = provider.name });
                return error.UnsupportedProvider;
            }
            try providers.append(arena, try findProvider(world, i, provider));
        }
        var made = of;
        made.cf = try services.providersClass(arena, service, providers.items);
        try classes.append(arena, made);
        try found.append(arena, service);
    }
    if (found.items.len != 0) {
        var made = of;
        made.cf = try services.tableClass(arena, found.items);
        try classes.append(arena, made);
    }
    if (world.graph) |g| for (g.modules, 0..) |*m, i| {
        if (m.automatic) continue;
        var made = of;
        made.cf = try services.userClass(arena, i, m);
        try classes.append(arena, made);
    };
}

/// Adds the table that `ResourceBundle` asks for the bundles that are classes.
fn addBundles(arena: Allocator, world: *const Classes, classes: *std.ArrayList(Loaded)) !void {
    const base = world.find(bundles.bundle).?;
    var found: std.ArrayList(bundles.Found) = .empty;
    for (world.list, 0..) |*class, i| {
        const cf = &class.cf;
        const name = cf.thisName();
        if (class.library or world.find(name) != i or try extends(world, name, base) != .yes) continue;
        const constructor = methodIndex(cf, "<init>", "()V") orelse continue;
        try found.append(arena, .{
            .name = name,
            // In this order.
            .state = if (cf.methods[constructor].access_flags & classfile.acc.public == 0) .closed else if (cf.access_flags & classfile.acc.abstract != 0) .abstract else .open,
        });
    }
    if (found.items.len != 0) try classes.append(arena, .{ .entry_name = "java.base", .library = true, .cf = try bundles.tableClass(arena, found.items) });
}

/// What Java says about a class that is named as a provider.
fn findProvider(world: *const Classes, service: usize, named: services.Named) !services.Found {
    const arena = world.arena;
    const name = try binaryName(arena, named.name);
    const index = world.find(named.name) orelse return .{ .wrong = try std.fmt.allocPrint(arena, "Provider {s} not found", .{name}) };
    const cf = &world.list[index].cf;
    const abstract = cf.access_flags & classfile.acc.abstract != 0;
    if (named.by_module) {
        const flags = innerClass(cf, world.list[index].library).flags orelse cf.access_flags;
        const kind = if (cf.access_flags & classfile.acc.interface != 0) "interface" else "class";
        if (flags & classfile.acc.public == 0) return .{ .wrong = try std.fmt.allocPrint(arena, "{s} {s} is not public", .{ kind, name }) };
        if (!world.graph.?.modules[world.moduleOf(index).?].automatic) for (cf.methods) |*m| {
            const wanted = classfile.acc.public | classfile.acc.static;
            if (m.access_flags & wanted != wanted or !std.mem.eql(u8, m.name, "provider") or !std.mem.startsWith(u8, m.descriptor, "()")) continue;
            const result = bytecode.resultDescriptor(m.descriptor);
            const text = try methodText(arena, cf, m);
            const returns = if (result[0] == 'L') result[1 .. result.len - 1] else if (result[0] == '[') result else null;
            const fit: bytecode.Fit = if (returns) |it| try extends(world, it, service) else .no;
            if (fit == .no) return .{ .wrong = try std.fmt.allocPrint(arena, "{s} return type not a subtype", .{text}) };
            return .{ .provider = .{ .type = returns.?, .make = .{ .method = .{
                .class = named.name,
                .descriptor = m.descriptor,
                .in_interface = cf.access_flags & classfile.acc.interface != 0,
                .text = text,
            } } } };
        };
    }
    if (try extends(world, named.name, service) == .no) return .{ .wrong = try std.fmt.allocPrint(arena, "{s} not a subtype", .{name}) };
    const constructor = methodIndex(cf, "<init>", "()V");
    if (constructor == null or cf.methods[constructor.?].access_flags & classfile.acc.public == 0) return .{ .no_constructor = name };
    return .{
        .provider = .{
            .type = named.name,
            // In this order.
            .make = if (cf.access_flags & classfile.acc.public == 0) .{ .throw = .{
                .class = "java/lang/IllegalAccessException",
                .message = try std.fmt.allocPrint(arena, "class java.util.ServiceLoader$ProviderImpl (in module java.base) cannot access a member of class {s} with modifiers \"public\"", .{name}),
            } } else if (abstract) .{ .throw = .{ .class = "java/lang/InstantiationException" } } else .{ .constructor = named.name },
        },
    };
}

/// Whether objects of a type are of a class. It is not known when a superclass
/// is missing. Then the program cannot be built.
fn extends(world: *const Classes, name: []const u8, class: usize) !bytecode.Fit {
    if (std.mem.eql(u8, world.list[class].cf.thisName(), object_name)) return .yes;
    if (name[0] == '[') return .no;
    const supers = try world.supersOf(world.find(name) orelse return .unknown);
    return if (supers.set.isSet(class)) .yes else if (supers.open) .unknown else .no;
}

/// A public static method without parameters as Java writes it.
fn methodText(arena: Allocator, cf: *const classfile.ClassFile, method: *const classfile.Method) ![]const u8 {
    var out: std.ArrayList(u8) = .empty;
    try out.appendSlice(arena, "public static ");
    for ([_]u16{ classfile.acc.final, classfile.acc.synchronized, classfile.acc.native, classfile.acc.strict }, [_][]const u8{ "final ", "synchronized ", "native ", "strictfp " }) |flag, word| {
        if (method.access_flags & flag != 0) try out.appendSlice(arena, word);
    }
    const result = bytecode.resultDescriptor(method.descriptor);
    const held = std.mem.trimStart(u8, result, "[");
    try out.appendSlice(arena, if (held[0] == 'L') try binaryName(arena, held[1 .. held.len - 1]) else library.primitiveType(held[0])[1..]);
    for (0..result.len - held.len) |_| try out.appendSlice(arena, "[]");
    try out.print(arena, " {s}.{s}()", .{ try binaryName(arena, cf.thisName()), method.name });
    for (method.attributes) |a| if (std.mem.eql(u8, a.name, "Exceptions")) {
        for (1..a.data.len / 2) |i| try out.print(arena, "{s}{s}", .{ if (i == 1) " throws " else ",", try binaryName(arena, cf.className(std.mem.readInt(u16, a.data[2 * i ..][0..2], .big))) });
    };
    return out.items;
}

/// Adds the classes in a descriptor.
fn addNames(arena: Allocator, names: *std.StringArrayHashMapUnmanaged(void), text: []const u8) !void {
    var rest = text;
    while (std.mem.indexOfScalar(u8, rest, 'L')) |start| {
        const end = std.mem.indexOfScalarPos(u8, rest, start, ';') orelse return;
        try names.put(arena, rest[start + 1 .. end], {});
        rest = rest[end + 1 ..];
    }
}

/// Whether the JVM looks for the class only in its own modules.
fn isPlatform(name: []const u8) bool {
    return modules.isPlatformPackage(modules.packageOf(name));
}

/// Adds the classes of the library that are written in Java. `scripts/library.sh`
/// makes the JAR from the sources in `library`.
fn addJava(gpa: Allocator, arena: Allocator, classes: *std.ArrayList(Loaded)) !void {
    var archive = try zip.open(gpa, @embedFile("library.jar"), .{}, null);
    defer archive.deinit(gpa);
    for (archive.entries) |*e| {
        var diag: classfile.Diagnostic = .{};
        try classes.append(arena, .{ .entry_name = "java.base", .library = true, .cf = try classfile.parse(arena, try archive.read(arena, e), &diag) });
    }
}

/// All classes of the library, with those that `dynamic.zig` makes for them.
/// Nothing changes them, so they are read once, however many programs a test loads.
fn libraryClasses(gpa: Allocator) ![]const Loaded {
    const once = struct {
        var arena: std.heap.ArenaAllocator = .init(std.heap.page_allocator);
        var classes: []const Loaded = &.{};
    };
    if (once.classes.len != 0) return once.classes;
    const arena = once.arena.allocator();
    var classes: std.ArrayList(Loaded) = .empty;
    for (try library.classes(arena)) |cf| try classes.append(arena, .{ .entry_name = "java.base", .library = true, .cf = cf });
    try addJava(gpa, arena, &classes);
    try addDynamic(arena, &classes);
    once.classes = classes.items;
    return once.classes;
}

/// Adds the classes that `dynamic.zig` makes for those in the list.
fn addDynamic(arena: Allocator, classes: *std.ArrayList(Loaded)) !void {
    for (0..classes.items.len) |i| for (try dynamic.classes(arena, &classes.items[i].cf)) |cf| {
        var class = classes.items[i];
        class.cf = cf;
        // Its name does not say that it is in another class.
        class.library = false;
        try classes.append(arena, class);
    };
}

/// A sealed package may have classes in one file only.
fn checkSealed(gpa: Allocator, arena: Allocator, path: *const classpath.ClassPath, classes: []const Loaded, diag: *Diag) !void {
    for (path.elements) |*e| {
        if (e.manifest != null and e.manifest.?.sealed) break;
    } else return;
    const Home = struct { class: *const Loaded, element: usize };
    var homes: std.StringHashMapUnmanaged(Home) = .empty;
    for (classes) |*class| {
        const name = class.cf.thisName();
        const home = try homes.getOrPut(arena, name[0 .. std.mem.lastIndexOfScalar(u8, name, '/') orelse 0]);
        if (!home.found_existing) home.value_ptr.* = .{ .class = class, .element = class.element };
        const first = home.value_ptr.element;
        if (first == class.element) continue;
        for ([_]usize{ first, class.element }) |i| if (path.elements[i].manifest) |mf| if (mf.sealed) return refuseClass(gpa, diag, class, error.SealedPackage);
    }
}

const Inner = struct {
    methods: []VerifiedMethod = &.{},
    fields: []const StaticField = &.{},
    classes: []const Class = &.{},
    selectors: []const Selector = &.{},
    arrays: []const Array = &.{},
    /// Of each array, as `Class.table`.
    array_table: []const ?usize = &.{},
    tests: []const Test = &.{},
    strings: []const []const u8 = &.{},
    class_objects: []const ClassObject = &.{},
    /// The packages of the modules.
    packages: []const Package = &.{},
    args: ?Args = null,
    weak: []const []const u8 = &.{},
    inits: []const ClassInit = &.{},
    main_init: ?usize = null,
    thrown: Thrown = @splat(null),
    catches: bool = false,
    report: ?usize = null,
    threads: ?Threads = null,
    circles: construction.Changing = .{},
    skipped: bool = false,
};

fn loadInner(
    gpa: Allocator,
    arena_state: *std.heap.ArenaAllocator,
    path: *const classpath.ClassPath,
    main_binary_name: []const u8,
    policy: Policy,
    diag: *Diag,
) !Inner {
    const arena = arena_state.allocator();
    const archive = &path.elements[0].archive.?;
    var classes: std.ArrayList(Loaded) = .empty;
    // With a launcher the JAR has only that and other JARs.
    if (path.start == null) for (archive.entries) |*e| {
        if (e.isDirectory() or !std.mem.endsWith(u8, e.name, ".class")) continue;
        const file = path.elements[0].nameOf(e) orelse continue;
        if (!path.isInJar(file)) continue;
        const data = archive.read(gpa, e) catch |err| {
            try publish(gpa, diag, .{ .entry = e.name });
            return err;
        };
        defer gpa.free(data);
        try classes.append(arena, try parseClass(gpa, arena, data, .{ .entry_name = try arena.dupe(u8, e.name), .file = try arena.dupe(u8, file), .cf = undefined }, diag));
    };
    const main_path = classfile.entryForBinaryName(arena, main_binary_name) catch |err| return err;
    try addReferenced(gpa, arena, path, &classes, main_path, policy.reflect, diag);
    try checkSealed(gpa, arena, path, classes.items, diag);
    const in_path = classes.items.len;
    try addDynamic(arena, &classes);
    // Those of `dynamic.zig` name members too.
    const in_program = classes.items.len;
    try classes.appendSlice(arena, try libraryClasses(gpa));
    var world: Classes = .{ .arena = arena, .list = classes.items, .graph = if (path.graph) |*g| g else null };
    world.has_dates = for (classes.items[0..in_path]) |*c| {
        if (for (c.cf.constants) |constant| {
            // Each message of a log has a date.
            if (constant == .utf8 and (formatter.hasDate(constant.utf8) or std.mem.startsWith(u8, constant.utf8, logging) or std.mem.eql(u8, constant.utf8, library.logger_interface))) break true;
        } else false) break true;
    } else false;
    world.has_names = for (classes.items[0..in_path]) |*c| {
        if (for (c.cf.constants) |constant| {
            if (constant == .utf8 and std.mem.find(u8, constant.utf8, "\\N") != null) break true;
        } else false) break true;
    } else false;
    for (classes.items, 0..) |*c, i| {
        const name = c.cf.thisName();
        if (i >= in_path) {
            try world.by_name.put(arena, name, i);
            continue;
        }
        if (isPlatform(name)) continue;
        if (std.mem.eql(u8, c.file[0 .. c.file.len - ".class".len], name)) try world.by_name.put(arena, name, i);
    }
    if (namesClass(classes.items[0..in_path], library.logger_interface)) try checkLoggers(gpa, arena, path, diag);
    const has_services = namesClass(classes.items[0..in_path], services.loader);
    const has_bundles = world.graph == null and usesBundles(classes.items[0..in_path]);
    const has_reflection = usesReflection(classes.items[in_path..in_program]) or for (classes.items[0..in_path]) |*c| {
        if (for (c.cf.constants) |constant| {
            // A stream has names of classes.
            if (reflection.uses(constant) or serial.uses(constant)) break true;
        } else false) break true;
    } else false;
    // The lines are checked in a program without reflection too.
    var found: std.StringArrayHashMapUnmanaged([]const u8) = .empty;
    if (policy.reflect) |file| {
        var line: usize = 0;
        declareReflection(arena, &world, file.text, in_path, &found, &line) catch |err| {
            if (err == error.OutOfMemory) return err;
            diag.entry = try gpa.dupe(u8, file.path);
            diag.ownership_line = line;
            return err;
        };
    }
    if (has_services or has_bundles or has_reflection) {
        const known = classes.items.len;
        if (has_services) try addServices(gpa, arena, path, &world, &classes, diag);
        if (has_bundles) try addBundles(arena, &world, &classes);
        if (has_reflection) try addReflection(gpa, arena, path, &world, &classes, in_path, in_program, &found, diag);
        world.list = classes.items;
        // The answers so far do not have the new classes.
        for (world.list) |*class| class.supers = null;
        for (world.list[known..], known..) |*class, i| try world.by_name.put(arena, class.cf.thisName(), i);
    }
    var loaded = classes.items;

    if (policy.check_versions) {
        // The classes of the other files count when the program uses them.
        for (loaded) |*c| if (c.container == null) try checkVersion(gpa, diag, c);
    }

    if (policy.ownership) |file| {
        var line: usize = 0;
        declare(&world, file.text, &line) catch |err| {
            if (err == error.OutOfMemory) return err;
            diag.entry = try gpa.dupe(u8, file.path);
            diag.ownership_line = line;
            return err;
        };
    }
    // The fields that the file above calls weak are not like others here.
    const has_streams = for (loaded[0..in_path]) |*c| {
        if (for (c.cf.constants) |constant| {
            if (serial.uses(constant)) break true;
        } else false) break true;
    } else false;
    if (has_streams) {
        const known = classes.items.len;
        const above = world.find(library.serializable).?;
        for (0..known) |i| {
            const class = &world.list[i];
            if (world.find(class.cf.thisName()) != i or !(try world.supersOf(i)).set.isSet(above)) continue;
            const cf = try serial.formClass(arena, &world, i, class.library, modifiersOf(class)) orelse continue;
            // `world.list` is the list that these make longer.
            try classes.append(arena, .{ .entry_name = "java.base", .cf = cf });
            world.list = classes.items;
        }
        loaded = classes.items;
        for (loaded) |*class| class.supers = null;
        for (loaded[known..], known..) |*class, i| try world.by_name.put(arena, class.cf.thisName(), i);
    }

    const entry_index: usize = find: {
        // The main class of a module is in it.
        if (path.isInJar(main_path)) for (loaded, 0..) |c, i| if (std.mem.eql(u8, c.file, main_path)) break :find i;
        try publish(gpa, diag, .{ .entry = main_path, .class_name = main_binary_name });
        return error.EntryNotFound;
    };
    if (!versionSupported(&loaded[entry_index].cf)) {
        return .{ .skipped = true };
    }
    if (world.find(loaded[entry_index].cf.thisName()) != entry_index) {
        try publish(gpa, diag, .{
            .class = &loaded[entry_index],
        });
        return error.WrongClassName;
    }

    const main = findMain(&world, entry_index) catch |err| {
        try publish(gpa, diag, .{
            .class = &loaded[entry_index],
            .method_name = classfile.main_name,
            .method_descriptor = classfile.main_descriptor,
        });
        return err;
    };
    const main_class = &loaded[main.class_index];
    const main_method = &main_class.cf.methods[main.method_index];
    if (main_method.code == null) {
        try publish(gpa, diag, .{
            .class = main_class,
            .method_name = main_method.name,
            .method_descriptor = main_method.descriptor,
        });
        return error.MissingCode;
    }

    var plan: Plan = .{ .arena = arena };
    world.list[world.find(object_name).?].class = 0;
    try plan.classes.append(arena, .{ .name = object_name, .super = null, .size = header_size, .references = &.{} });
    _ = try plan.addMethod(main);
    // `main` gets an array of strings, and a constant is one too.
    const string = world.find(library.string).?;
    const args: Args = .{
        .string = try plan.addClass(&world, string),
        .array = try plan.addArray("[L" ++ library.string ++ ";", 1),
    };
    try plan.addObjects(&world, string);
    // The launcher initializes the class it was given, also when that class
    // inherits main.
    try initialize(gpa, diag, &world, &plan, entry_index);
    var methods: std.ArrayList(VerifiedMethod) = .empty;
    var thrown: Thrown = undefined;
    var ji: usize = 0;
    while (true) : (ji += 1) {
        if (ji == plan.jobs.items.len) {
            // The program may call methods of these.
            thrown = try plan.addThrown(&world);
            if (plan.threads != null) for (methods.items) |method| {
                if (method.locks == .class) _ = try plan.addClassObject(&world, method.class_name);
            };
            try plan.finishClassObjects(gpa, diag, &world);
            if (ji == plan.jobs.items.len) break;
        }
        const job = plan.jobs.items[ji];
        const class = &loaded[job.class_index];
        const method = &class.cf.methods[job.method_index];
        const native = nativeOf(&world, job);
        var spot: bytecode.Spot = .{};
        const written = writtenOf(&world, job);
        const insts: []bytecode.Inst = if (native != null or written != null) &.{} else bytecode.verify(arena, &world, &class.cf, method, &spot) catch |err| {
            try publish(gpa, diag, .{
                .class = class,
                .method_name = method.name,
                .method_descriptor = method.descriptor,
                .bytecode_offset = spot.bytecode_offset,
                .class_file_offset = spot.class_file_offset,
                .opcode_name = spot.opcode_name,
            });
            return err;
        };
        try methods.append(arena, .{
            .entry_name = class.entry_name,
            .class_name = class.cf.thisName(),
            .method_name = method.name,
            .descriptor = method.descriptor,
            .receiver = method.access_flags & classfile.acc.static == 0,
            .locks = if (method.access_flags & classfile.acc.synchronized == 0) .nothing else if (method.access_flags & classfile.acc.static == 0) .this else .class,
            .locks_field = if (class.library) lockField(&world, class.cf.thisName(), method.name) else null,
            .library = class.library,
            .insts = insts,
            .native = native,
            .written = written,
            .direct = if (class.library) library.direct(class.cf.thisName(), method.name, method.descriptor) orelse native else null,
            // Java hides the classes that it makes itself. The lines of its
            // library are not those of library.zig.
            .trace = if (class.library or class.cf.host != null) null else .{
                .code = &method.code.?,
                .file = if (class.cf.attribute(.SourceFile)) |file| class.cf.utf8(std.mem.readInt(u16, file[0..2], .big)) else null,
            },
        });
        if (class.library and library.changesReport(class.cf.thisName(), method.name)) try plan.addReport(&world);
        if (class.library and std.mem.eql(u8, class.cf.thisName(), library.thread)) try plan.addThreads(&world);
        for (insts) |*in| {
            if (in.handlers.len != 0) plan.catches = true;
            for (in.handlers) |handler| {
                const name = handler.class_name orelse continue;
                if (handler.index != null) continue;
                handler.index = try plan.addTest(name);
                const target = namedClass(&world, job, name) catch |err| return refuseInst(gpa, diag, &world, job, handler.target, err);
                try link(gpa, diag, &world, &plan, target.?.class_index);
            }
            const target = resolveInst(&world, &plan, job, in) catch |err| {
                if (err == error.OutOfMemory) return err;
                return refuseInst(gpa, diag, &world, job, in.at, err);
            } orelse continue;
            switch (in.op) {
                .get_field, .put_field => |*field| {
                    try link(gpa, diag, &world, &plan, target.class_index);
                    _ = try plan.addClass(&world, target.class_index);
                    const declares = &loaded[target.class_index];
                    field.declared = .{ .class_index = target.class_index, .field_index = target.member_index };
                    field.offset = declares.offsets[target.member_index];
                    if (declares.isWeak(target.member_index)) field.weak = try plan.addWeak(declares, target.member_index);
                    continue;
                },
                else => {},
            }
            // There is an object of the class, so it was initialized, or the
            // instruction does not need that.
            const uninitialized = switch (in.op) {
                .class, .check_cast, .instance_of, .new_array => true,
                .call => |call| call.how == .special or call.how == .virtual,
                else => false,
            };
            if (uninitialized) {
                try link(gpa, diag, &world, &plan, target.class_index);
                continue;
            }
            try initialize(gpa, diag, &world, &plan, target.class_index);
            // While a method of a class runs, the initialization of the class
            // and its superclasses has started, and one thread never waits for
            // its own (JVMS 5.5, step 3). A constructor runs after the `new`
            // or the constructor of a subclass that started it.
            const needed: ?bytecode.Init = if (loaded[target.class_index].init) |init| .{
                .index = init,
                .started = isSubclass(&world, job.class_index, target.class_index),
            } else null;
            switch (in.op) {
                .call => |*call| if (call.how == .static) {
                    call.init = needed;
                },
                .get_static, .put_static => |*field| field.init = needed,
                .new_object => |*new| {
                    new.init = needed;
                    new.index = try plan.addClass(&world, target.class_index);
                    try plan.addObjects(&world, target.class_index);
                },
                else => unreachable,
            }
        }
    }
    for (plan.called.items) |called| for (called.versions.items) |version| {
        if (version.func == null) return refuseInst(gpa, diag, &world, called.from, called.at, error.MissingCode);
    };
    if (try possibleCycle(&world, &plan, methods.items)) |cycle| {
        try publish(gpa, diag, .{ .class = cycle.class });
        diag.fields = try gpa.dupe(u8, cycle.fields);
        return error.PossibleCycle;
    }
    try markRecursive(arena, methods.items, plan.called.items);
    var array_table: []const ?usize = &.{};
    const selectors = try plan.selectors(&world, &array_table);
    for (plan.classes.items) |*class| class.object = plan.class_objects.getIndex(class.name);
    for (plan.arrays.items) |*array| array.object = plan.class_objects.getIndex(array.name);
    return .{
        .methods = methods.items,
        .selectors = selectors,
        .arrays = plan.arrays.items,
        .array_table = array_table,
        .tests = try plan.typeTests(&world),
        .strings = plan.string_at.keys(),
        .class_objects = plan.class_objects.values(),
        .packages = if (world.graph) |g| try packagesOf(arena, g) else &.{},
        .args = args,
        .weak = plan.weak.items,
        .fields = plan.fields.items,
        .classes = plan.classes.items,
        .inits = plan.inits.items,
        .main_init = loaded[entry_index].init,
        .thrown = thrown,
        .catches = plan.catches,
        .report = plan.report,
        .threads = plan.threads,
        .circles = plan.circles,
    };
}

/// Names an instruction of a reachable method.
fn refuseInst(gpa: Allocator, diag: *Diag, world: *const Classes, job: Job, at: u16, err: anyerror) anyerror {
    const class = &world.list[job.class_index];
    const method = &class.cf.methods[job.method_index];
    const code = method.code.?;
    try publish(gpa, diag, .{
        .class = class,
        .method_name = method.name,
        .method_descriptor = method.descriptor,
        .bytecode_offset = at,
        .class_file_offset = code.code_offset + at,
        .opcode_name = opcode.describe(code.code[at]).name,
    });
    return err;
}

/// The `main` that the Java launcher runs for class `index`, its own or an
/// inherited one.
fn findMain(world: *const Classes, index: usize) classfile.MainError!Job {
    var result: classfile.MainError = error.MainMethodNotFound;
    var at = index;
    for (0..world.list.len) |_| {
        const cf = &world.list[at].cf;
        if (classfile.findMain(cf)) |m| {
            return .{ .class_index = at, .method_index = methodIndex(cf, m.name, m.descriptor).? };
        } else |err| if (result == error.MainMethodNotFound) {
            result = err;
        }
        if (!classfile.inheritsMain(cf)) break;
        at = world.find(cf.superName() orelse break) orelse break;
    }
    return result;
}

const Target = struct { class_index: usize, member_index: usize = 0 };

/// The class of the JAR that an instruction names, also as what an array holds.
fn namedClass(world: *const Classes, user: Job, name: []const u8) !?Target {
    const index = world.find(bytecode.leafClass(name) orelse return null) orelse return null;
    if (!classAccessible(world, user.class_index, index)) return error.IllegalAccess;
    return .{ .class_index = index };
}

/// The class whose `load` a call in a module has instead of that of
/// `ServiceLoader`.
fn usesServices(world: *const Classes, user: Job, call: *const bytecode.Call) !?[]const u8 {
    const g = world.graph orelse return null;
    if (!std.mem.eql(u8, call.class_name, services.loader) or !services.isLoad(call.method_name, call.descriptor) or
        comesWithZjar(world, user.class_index)) return null;
    const module = world.moduleOf(user.class_index) orelse return null;
    return if (g.modules[module].automatic) null else try services.userName(world.arena, module);
}

/// Java looks for a bundle in the module that calls, and in others that provide
/// it, which is not done here.
fn asksForBundle(world: *const Classes, user: Job, call: *const bytecode.Call) bool {
    if (world.graph == null or comesWithZjar(world, user.class_index)) return false;
    for ([_][2][]const u8{ .{ bundles.bundle, "getBundle" }, .{ bundles.control, "newBundle" } }) |it| {
        if (std.mem.eql(u8, call.class_name, it[0]) and std.mem.eql(u8, call.method_name, it[1])) return true;
    }
    // These have the name of a bundle.
    if (!std.mem.startsWith(u8, call.class_name, logging)) return false;
    return std.mem.eql(u8, call.descriptor, "(Ljava/lang/String;Ljava/lang/String;)L" ++ logger ++ ";") or
        std.mem.eql(u8, call.method_name, "getAnonymousLogger") and call.descriptor[1] != ')' or
        std.mem.startsWith(u8, call.descriptor, logrb) or
        std.mem.eql(u8, call.method_name, "<init>") and (std.mem.eql(u8, call.descriptor, "(Ljava/lang/String;Ljava/lang/String;)V") or
            std.mem.eql(u8, call.descriptor, "(Ljava/lang/String;ILjava/lang/String;)V"));
}

/// Finds what an instruction names, and adds a method or a static field to the
/// plan. Null for an instruction that needs no class of the JAR.
fn resolveInst(world: *const Classes, plan: *Plan, user: Job, in: *bytecode.Inst) !?Target {
    const op = &in.op;
    switch (op.*) {
        .call => |*call| {
            if (try usesServices(world, user, call)) |name| call.class_name = name;
            if (asksForBundle(world, user, call)) return error.UnsupportedInvoke;
            const found = try resolve(world, user.class_index, call.*);
            // What it finds depends on who asks.
            if (world.graph != null and found.class_index == world.find(library.class).? and std.mem.startsWith(u8, call.method_name, "getResource"))
                call.caller = world.moduleNumber(user.class_index);
            if (library.asksCaller(world.list[found.class_index].cf.thisName(), call.method_name) and !world.list[user.class_index].library) {
                const caller = &world.list[user.class_index].cf;
                call.caller = @intCast(try plan.addClassObject(world, caller.host orelse caller.thisName()));
            }
            const flags = world.list[found.class_index].cf.methods[found.method_index].access_flags;
            const ran = switch (call.how) {
                .static, .constructor => found,
                .special => try selectSpecial(world, user.class_index, call.*),
                .virtual => if (flags & classfile.acc.private != 0) found else {
                    call.target = .{ .selector = try plan.addCalled(world, .{ .method = found, .class = world.find(call.class_name).? }, user, in.at) };
                    return .{ .class_index = found.class_index };
                },
            };
            if (withCode(world, ran) == null) return error.MissingCode;
            call.target = .{ .method = try plan.addMethod(ran) };
            return .{ .class_index = found.class_index };
        },
        .get_static, .put_static => |*field| {
            const found = try resolveField(world, user, field.class_name, field.name, field.descriptor, true, op.* == .put_static);
            if (library.typeOf(world.list[found.class_index].cf.thisName(), field.name)) |name| {
                op.* = .{ .class = .{ .class_name = name, .index = try plan.addClassObject(world, name) } };
                return null;
            }
            field.index = try plan.addField(world, found);
            return .{ .class_index = found.class_index };
        },
        .get_field, .put_field => |field| {
            const found = try resolveField(world, user, field.class_name, field.name, field.descriptor, false, op.* == .put_field);
            const holder = &world.list[found.class_index].cf;
            const asker = world.list[user.class_index].cf.methods[user.method_index].name;
            if (op.* == .get_field and library.isLock(holder.thisName(), field.name) and !std.mem.eql(u8, asker, library.lock_method)) {
                const lock: Job = .{ .class_index = found.class_index, .method_index = methodIndex(holder, library.lock_method, "()Ljava/lang/Object;").? };
                op.* = .{ .call = .{
                    .class_name = holder.thisName(),
                    .method_name = library.lock_method,
                    .descriptor = "()Ljava/lang/Object;",
                    .how = .special,
                    .target = .{ .method = try plan.addMethod(lock) },
                    .message = field.message,
                } };
                return .{ .class_index = found.class_index };
            }
            return .{ .class_index = found.class_index, .member_index = found.field_index };
        },
        .check_cast, .instance_of => |*cast| {
            cast.index = try plan.addTest(cast.class_name);
            return namedClass(world, user, cast.class_name);
        },
        .string => |*string| {
            string.index = try plan.addString(string.text);
            return null;
        },
        .class => |*class| {
            class.index = try plan.addClassObject(world, class.class_name);
            return namedClass(world, user, class.class_name);
        },
        .text => |text| {
            for (text.parts) |*part| if (part.* == .constant) {
                part.constant.index = try plan.addString(part.constant.text);
            };
            return null;
        },
        .new_array => |*new| {
            new.index = try plan.addArray(new.class_name, new.sizes);
            return namedClass(world, user, new.class_name);
        },
        .new_object => |new| {
            const index = world.find(new.class_name).?; // the verifier found it
            const cf = &world.list[index].cf;
            if (!isTrusted(world, user.class_index) and !classAccessible(world, user.class_index, index)) return error.IllegalAccess;
            if (cf.access_flags & (classfile.acc.abstract | classfile.acc.interface) != 0) return error.AbstractClass;
            return .{ .class_index = index };
        },
        else => return null,
    }
}

/// Checks the classes that the JVM loads to initialize class `index`, and
/// plans what it runs then (JVMS 5.5): the initializers of the superclasses,
/// of some interfaces and of the class. A class that was planned stays so.
fn initialize(gpa: Allocator, diag: *Diag, world: *const Classes, plan: *Plan, index: usize) !void {
    try link(gpa, diag, world, plan, index);
    var chain: std.ArrayList(usize) = .empty;
    defer chain.deinit(gpa);
    var at: ?usize = index;
    while (at) |i| {
        if (world.list[i].planned) break;
        try chain.append(gpa, i);
        at = world.find(world.list[i].cf.superName() orelse "");
    }
    while (chain.pop()) |i| try planInit(world, plan, i);
}

/// Checks the superclasses and the interfaces of a class.
fn link(gpa: Allocator, diag: *Diag, world: *const Classes, plan: *Plan, index: usize) !void {
    plan.walks += 1;
    var at: ?usize = index;
    while (at) |i| {
        const class = &world.list[i];
        if (class.walk == plan.walks) return refuseClass(gpa, diag, class, error.BadSuperclass); // its own superclass
        if (class.walk != 0) break; // checked for an earlier class
        class.walk = plan.walks;
        try checkVersion(gpa, diag, class);
        for (class.cf.interfaces) |iface| {
            try checkInterfaces(gpa, diag, world, class, class.cf.className(iface));
            if (!classAccessible(world, i, world.find(class.cf.className(iface)).?)) return refuseClass(gpa, diag, class, error.BadSuperclass);
        }
        const super = class.cf.superName() orelse break;
        at = world.find(super) orelse return refuseClass(gpa, diag, class, error.UnsupportedSuperclass);
        const above = &world.list[at.?].cf;
        if (above.access_flags & (classfile.acc.interface | classfile.acc.final) != 0 or !classAccessible(world, i, at.?))
            return refuseClass(gpa, diag, class, error.BadSuperclass);
    }
    // The classes above are known not to return to their start.
    at = index;
    while (at) |i| {
        const class = &world.list[i];
        if (class.walk != plan.walks) break;
        const super = class.cf.superName() orelse break;
        at = world.find(super);
        var above = at;
        while (above) |a| : (above = world.find(world.list[a].cf.superName() orelse break)) {
            if (overridesFinal(&class.cf, &world.list[a].cf)) return refuseClass(gpa, diag, class, error.OverriddenFinalMethod);
        }
        const throwable = world.find(library.throwable).?;
        if (class.library or !isSubclass(world, i, throwable)) continue;
        for (class.cf.methods) |m| {
            if (m.access_flags & (classfile.acc.static | classfile.acc.private) != 0) continue;
            if (library.isInReport(m.name, m.descriptor)) try plan.addReport(world);
        }
    }
}

/// Whether the class overrides a final method of this superclass (JVMS 4.10).
fn overridesFinal(cf: *const classfile.ClassFile, above: *const classfile.ClassFile) bool {
    for (above.methods) |m| {
        if (m.access_flags & classfile.acc.final == 0 or m.access_flags & (classfile.acc.static | classfile.acc.private) != 0) continue;
        if (m.access_flags & (classfile.acc.public | classfile.acc.protected) == 0 and !samePackage(cf.thisName(), above.thisName())) continue;
        const own = methodIndex(cf, m.name, m.descriptor) orelse continue;
        if (cf.methods[own].access_flags & (classfile.acc.static | classfile.acc.private) == 0) return true;
    }
    return false;
}

/// Sets `init` of a class that was checked and whose superclass is planned.
fn planInit(world: *const Classes, plan: *Plan, index: usize) !void {
    const class = &world.list[index];
    if (class.planned) return; // an interface of an earlier class
    class.planned = true;
    var before: std.ArrayList(usize) = .empty;
    if (class.cf.access_flags & classfile.acc.interface == 0) {
        if (world.find(class.cf.superName() orelse "")) |super| {
            if (world.list[super].init) |init| try before.append(plan.arena, init);
        }
        try planInterfaces(world, plan, class, &before);
    }
    const clinit: ?usize = if (methodIndex(&class.cf, "<clinit>", "()V")) |method_index| run: {
        const code = class.cf.methods[method_index].code.?; // the parser requires a body
        if (code.exception_table.len == 0 and std.mem.eql(u8, code.code, "\xb1")) break :run null;
        break :run try plan.addMethod(.{ .class_index = index, .method_index = method_index });
    } else null;
    if (before.items.len == 0 and clinit == null) return;
    class.init = plan.inits.items.len;
    try plan.inits.append(plan.arena, .{ .class_name = class.cf.thisName(), .before = before.items, .clinit = clinit });
}

/// JVMS 5.5, step 7: an interface of a class is initialized with it when it
/// declares a method that is neither abstract nor static. Those above an
/// interface come before it, in the order of the `interfaces` tables.
fn planInterfaces(world: *const Classes, plan: *Plan, class: *const Loaded, before: *std.ArrayList(usize)) error{OutOfMemory}!void {
    const Step = struct { index: usize, leaving: bool };
    var steps: std.ArrayList(Step) = .empty;
    var seen: std.AutoHashMapUnmanaged(usize, void) = .empty;
    const direct = class.cf.interfaces;
    for (0..direct.len) |i| {
        const index = world.find(class.cf.className(direct[direct.len - 1 - i])).?; // checkInterfaces found them all
        try steps.append(plan.arena, .{ .index = index, .leaving = false });
    }
    while (steps.pop()) |step| {
        const cf = &world.list[step.index].cf;
        if (step.leaving) {
            for (cf.methods) |m| {
                if (m.access_flags & (classfile.acc.abstract | classfile.acc.static) == 0) break;
            } else continue;
            try planInit(world, plan, step.index);
            if (world.list[step.index].init) |init| try before.append(plan.arena, init);
            continue;
        }
        if ((try seen.getOrPut(plan.arena, step.index)).found_existing) continue;
        try steps.append(plan.arena, .{ .index = step.index, .leaving = true });
        for (0..cf.interfaces.len) |i| {
            const index = world.find(cf.className(cf.interfaces[cf.interfaces.len - 1 - i])).?;
            try steps.append(plan.arena, .{ .index = index, .leaving = false });
        }
    }
}

fn isSubclass(world: *const Classes, index: usize, of: usize) bool {
    var at = index;
    for (0..world.list.len) |_| {
        if (at == of) return true;
        at = world.find(world.list[at].cf.superName() orelse return false) orelse return false;
    }
    return false;
}

fn checkInterfaces(gpa: Allocator, diag: *Diag, world: *const Classes, user: *const Loaded, name: []const u8) !void {
    // Superinterfaces of the interface come with it; `walk` is not used
    // here, so a chain is followed at most as far as there are classes.
    var pending: std.ArrayList(usize) = .empty;
    defer pending.deinit(gpa);
    var seen: std.AutoHashMapUnmanaged(usize, void) = .empty;
    defer seen.deinit(gpa);
    try pending.append(gpa, world.find(name) orelse return refuseClass(gpa, diag, user, error.UnsupportedSuperclass));
    while (pending.pop()) |i| {
        if ((try seen.getOrPut(gpa, i)).found_existing) continue;
        const class = &world.list[i];
        if (class.cf.access_flags & classfile.acc.interface == 0) return refuseClass(gpa, diag, user, error.BadSuperclass);
        try checkVersion(gpa, diag, class);
        for (class.cf.interfaces) |next| {
            try pending.append(gpa, world.find(class.cf.className(next)) orelse return refuseClass(gpa, diag, class, error.UnsupportedSuperclass));
        }
    }
}

const Cycle = struct { class: *const Loaded, fields: []const u8 };

/// Marks what the lines of an ownership file declare:
///
///     com/example/Node.parent:Lcom/example/Tree; weak
///     acyclic com/example/Node
///
/// A name in a class file can have spaces, but no dot, so a dot tells the two
/// apart. `line` is where it failed, from 1.
fn declare(world: *Classes, text: []const u8, line: *usize) !void {
    var lines = std.mem.splitScalar(u8, text, '\n');
    while (lines.next()) |raw| {
        line.* += 1;
        const it = std.mem.trim(u8, raw, " \t\r");
        if (it.len == 0 or it[0] == '#') continue;
        if (std.mem.indexOfScalar(u8, it, '.')) |dot| {
            const suffix = " weak";
            if (!std.mem.endsWith(u8, it, suffix)) return error.BadDeclaration;
            const wanted = std.mem.trimEnd(u8, it[dot + 1 .. it.len - suffix.len], " \t");
            const class = &world.list[world.find(it[0..dot]) orelse return error.NoSuchClass];
            const index = for (class.cf.fields, 0..) |f, i| {
                if (wanted.len == f.name.len + 1 + f.descriptor.len and std.mem.startsWith(u8, wanted, f.name) and
                    wanted[f.name.len] == ':' and std.mem.endsWith(u8, wanted, f.descriptor)) break i;
            } else return error.NoSuchField;
            if (class.library) return error.NoSuchField;
            const field = &class.cf.fields[index];
            if (field.access_flags & classfile.acc.static != 0) return error.StaticField;
            if (bytecode.Elem.ofDescriptor(field.descriptor) != .ref) return error.PrimitiveField;
            if (class.weak.len == 0) {
                class.weak = try world.arena.alloc(bool, class.cf.fields.len);
                @memset(class.weak, false);
            }
            class.weak[index] = true;
            continue;
        }
        const prefix = "acyclic ";
        if (!std.mem.startsWith(u8, it, prefix)) return error.BadDeclaration;
        const name = std.mem.trimStart(u8, it[prefix.len..], " \t");
        if (name.len != 0 and name[0] == '[') {
            if (!classfile.isFieldDescriptor(name)) return error.BadDeclaration;
            const leaf = bytecode.leafClass(name) orelse return error.PrimitiveField;
            if (!world.has(leaf)) return error.NoSuchClass;
            try world.acyclic_arrays.append(world.arena, try world.arena.dupe(u8, name));
        } else if (std.mem.eql(u8, name, object_name)) {
            return error.NoSuchClass; // would allow any cycle
        } else world.list[world.find(name) orelse return error.NoSuchClass].acyclic = true;
    }
}

/// Objects that refer to each other in a circle keep their counts and are
/// never freed. A program in which that could happen is refused, unless its
/// ownership file answers it (docs/arc-weak-policy.md, rule 3).
///
/// The graph has a node for each object that flow.zig tells apart, which leads
/// to those that its fields or elements can hold. A strongly connected component
/// is a possible cycle if something in it can change once others know the
/// object: a field or an array that is written late, or what `addSuppressed`
/// and `initCause` write. The result names the fields in the first one.
///
/// What only objects from streams or reflection make possible is not refused: `Plan.circles` gets
/// the writes that could close such a cycle, and those look for one.
fn possibleCycle(world: *const Classes, plan: *Plan, methods: []const VerifiedMethod) !?Cycle {
    const arena = world.arena;
    const changing = try construction.changing(arena, methods, plan.called.items);
    const owners = try arena.alloc(usize, plan.jobs.items.len);
    for (owners, plan.jobs.items) |*owner, job| owner.* = job.class_index;
    var calls: std.ArrayList(usize) = .empty;
    var fields: std.ArrayList(usize) = .empty;
    var proxies: std.ArrayList(usize) = .empty;
    for (plan.class_objects.values()) |object| if (object.members) |members| {
        for (members.accesses) |access| try (if (access.number < 0) &fields else &calls).append(arena, access.method);
        // Annotations have texts, numbers and classes, and lead to nothing.
        if (members.makes_proxy) |maker| if (world.list[world.find(object.name).?].cf.access_flags & classfile.acc.annotation == 0) try proxies.append(arena, maker);
    };
    var input: flow.Input = .{
        .world = world,
        .methods = methods,
        .owners = owners,
        .called = plan.called.items,
        .arrays = plan.arrays.items,
        .statics = plan.fields.items,
        .report = plan.report,
        .calls = calls.items,
        .fields = fields.items,
        .proxies = proxies.items,
        .changing = &changing,
    };
    const objects = try flow.follow(arena, input);
    const edges = try edgesOf(world, plan, objects);
    // The cause that a constructor takes was known before the new object.
    const links_late = changing.links;
    const component = try components(arena, edges);
    const possible = try possibleIn(world, objects, edges, component, links_late);
    // Any object from a stream can be in any other one, as far as is known here, and
    // so can what a program stores by reflection. Without them the program must have
    // no possible cycle, and what could close one with them looks for it when it runs.
    const streamed = try arena.alloc(bool, component.len);
    @memset(streamed, false);
    for (objects.objects, component) |is, in| streamed[in] = streamed[in] or is.streamed;
    const filler = plan.methodOf(world, "java/lang/reflect/Array", "put");
    const reflects = calls.items.len + fields.items.len != 0 or filler != null;
    for (possible, streamed) |is, with| {
        if (is and (with or reflects)) break;
    } else return nameCycle(world, owners[0], objects, component, possible);
    const circles = &plan.circles;
    var arrays = false;
    for (objects.held, 0..) |all, i| if (possible[component[i]] and (streamed[component[i]] or reflects)) for (all) |held| {
        // The library fills in an object that others may know already.
        if (!held.late and !objects.objects[i].streamed) continue;
        if (held.field) |field| try circles.fields.put(arena, field, {}) else arrays = true;
    };
    // `initCause` and `addSuppressed` write these.
    if (links_late) for ([_][]const u8{ library.throwable, library.suppressed }) |name| {
        const class = world.find(name) orelse continue;
        for (world.list[class].cf.fields, 0..) |*field, i| {
            if (bytecode.leafClass(field.descriptor) != null) try circles.fields.put(arena, .{ .class_index = class, .field_index = i }, {});
        }
    };
    if (arrays) {
        var stores = changing.stores.keyIterator();
        while (stores.next()) |at| try circles.stores.put(arena, at.*, {});
        for (methods, 0..) |*method, i| if (serial.fills(method.class_name, method.method_name, method.descriptor)) for (0..method.insts.len) |at| {
            try circles.stores.put(arena, .{ .method = i, .inst = at }, {});
        };
    }
    input.without = .{ .stores = filler };
    const others = if (reflects) try flow.follow(arena, input) else objects;
    const between = if (reflects) try edgesOf(world, plan, others) else edges;
    for (others.objects, between) |from, *to| {
        var kept: usize = 0;
        for (to.items) |j| if (!from.streamed and !others.objects[j].streamed) {
            to.items[kept] = j;
            kept += 1;
        };
        to.shrinkRetainingCapacity(kept);
    }
    const apart = try components(arena, between);
    return nameCycle(world, owners[0], others, apart, try possibleIn(world, others, between, apart, links_late));
}

/// Where what each object can refer to leads, by number.
fn edgesOf(world: *const Classes, plan: *const Plan, objects: flow.Flow) ![]std.ArrayList(usize) {
    const arena = world.arena;
    const edges = try arena.alloc(std.ArrayList(usize), objects.objects.len);
    @memset(edges, .empty);
    for (objects.held, edges, 0..) |all, *to, i| {
        // What cannot be in a cycle needs no edge to anything.
        if (try isAcyclic(world, objects.objects[i])) continue;
        for (all) |held| if (counts(world, held)) try to.appendSlice(arena, held.objects);
    }
    const throwable = world.find(library.throwable).?;
    var links = false;
    for (world.list[throwable].cf.methods, 0..) |*method, i| {
        if (!plan.job_at.contains(.{ .class_index = throwable, .method_index = i })) continue;
        if (library.links(method.name, method.descriptor)) links = true;
    }
    for (objects.objects, edges) |from, *to| {
        if (!isThrown(world, from) or try isAcyclic(world, from)) continue;
        for (objects.objects, 0..) |other, j| {
            if (isThrown(world, other) and (links or wraps(world, from.class.?, other.class.?))) try to.append(arena, j);
        }
    }
    return edges;
}

/// Which components are possible cycles.
fn possibleIn(world: *const Classes, objects: flow.Flow, edges: []const std.ArrayList(usize), component: []const usize, links_late: bool) ![]const bool {
    const possible = try world.arena.alloc(bool, component.len);
    @memset(possible, false);
    for (objects.held, 0..) |all, i| for (all) |held| {
        if (!held.late or edges[i].items.len == 0 or !counts(world, held)) continue;
        for (held.objects) |to| if (component[i] == component[to]) {
            // Without the objects from streams a component of one has an edge only if it is
            // to itself.
            if (i != to or std.mem.findScalar(usize, edges[i].items, to) != null) possible[component[i]] = true;
        };
    };
    if (links_late) for (objects.objects, 0..) |from, i| {
        // An edge leads to each exception, and so to itself.
        if (isThrown(world, from) and edges[i].items.len != 0) possible[component[i]] = true;
    };
    return possible;
}

/// Names what can be a cycle.
fn nameCycle(world: *const Classes, entry: usize, objects: flow.Flow, component: []const usize, possible: []const bool) !?Cycle {
    var found: ?usize = null;
    var first: ?*const Loaded = null;
    var named: usize = 0;
    var text: std.Io.Writer.Allocating = .init(world.arena);
    for (world.list, 0..) |*class, class_index| for (class.cf.fields, 0..) |*field, field_index| {
        const at: FieldAt = .{ .class_index = class_index, .field_index = field_index };
        const in = for (objects.held, 0..) |all, i| {
            if (!possible[component[i]] or (found != null and component[i] != found.?)) continue;
            const inside = for (all) |held| {
                if (held.field == null or !std.meta.eql(held.field.?, at) or !counts(world, held)) continue;
                break for (held.objects) |to| {
                    if (component[to] == component[i]) break true;
                } else false;
            } else false;
            if (inside) break component[i];
        } else continue;
        found = in;
        if (first == null) first = class;
        named += 1;
        if (named > max_named) continue;
        text.writer.print("{s}{f}.{f}:{f}", .{
            if (named == 1) "through " else ", ", safe(class.cf.thisName()), safe(field.name), safe(field.descriptor),
        }) catch return error.OutOfMemory;
    };
    if (named > max_named) text.writer.print(" and {d} more", .{named - max_named}) catch return error.OutOfMemory;
    if (first) |class| return .{ .class = class, .fields = text.written() };
    // An array of `Object` can hold itself without any field.
    for (objects.objects, component) |is, in| {
        if (!is.array or !possible[in]) continue;
        text.writer.print("through the elements of {f}", .{safe(is.name)}) catch return error.OutOfMemory;
        return .{ .class = &world.list[is.class orelse entry], .fields = text.written() };
    }
    return null;
}

/// Whether what a field or an array holds has a count for it. Java has more in
/// some fields of the library than the runtime, or the runtime sees to them.
fn counts(world: *const Classes, held: flow.Flow.Held) bool {
    const at = held.field orelse return true;
    const class = &world.list[at.class_index];
    if (class.library and library.endsWithThread(class.cf.thisName(), class.cf.fields[at.field_index].name)) return false;
    return !class.isWeak(at.field_index) and (!class.library or library.holds(class.cf.thisName()));
}

/// Whether the ownership file or the library says that the object is in no
/// cycle.
fn isAcyclic(world: *const Classes, object: flow.Object) !bool {
    if (object.array) {
        for (world.acyclic_arrays.items) |wide| {
            if (try bytecode.fits(world, .{ .object = object.name }, .{ .object = wide }) == .yes) return true;
        }
        return false;
    }
    var types = (try world.supersOf(object.class.?)).set.iterator(.{});
    while (types.next()) |ty| if (world.list[ty].acyclic) return true;
    return false;
}

fn isThrown(world: *const Classes, object: flow.Object) bool {
    return !object.array and isSubclass(world, object.class.?, world.find(library.throwable).?);
}

/// Whether the runtime can make an exception of the first class with one of the
/// second as its cause. It never wraps an `Error` that an initializer throws.
///
/// A cause is there before the exception and never changes, so causes alone
/// make no cycle. Only a field of the JAR can close one, and that one is
/// named.
fn wraps(world: *const Classes, class: usize, cause: usize) bool {
    const initializer = world.find(library.Thrown.initializer.className()) orelse return false;
    if (world.find(library.Thrown.no_class.className())) |no_class| if (isSubclass(world, class, no_class)) return cause == initializer;
    return isSubclass(world, class, initializer) and !isSubclass(world, cause, world.find("java/lang/Error").?);
}

/// Finds the methods that can call themselves, directly or not. A static
/// initializer runs once, so what it calls repeats nothing.
fn markRecursive(arena: Allocator, methods: []VerifiedMethod, called: []const Called) !void {
    const edges = try arena.alloc(std.ArrayList(usize), methods.len);
    @memset(edges, .empty);
    for (methods, edges) |method, *to| for (method.insts) |in| switch (in.op) {
        .call => |call| switch (call.target) {
            .method => |target| try to.append(arena, target),
            .selector => |selector| for (called[selector].versions.items) |version| try to.append(arena, version.func.?),
        },
        else => {},
    };
    const component = try components(arena, edges);
    const sizes = try arena.alloc(usize, methods.len);
    @memset(sizes, 0);
    for (component) |in| sizes[in] += 1;
    for (methods, component, edges, 0..) |*method, in, to, i| {
        method.recursive = sizes[in] > 1 or std.mem.findScalar(usize, to.items, i) != null;
    }
}

/// How many fields of a possible cycle the message lists.
const max_named = 8;

/// The strongly connected component of each node (Tarjan's algorithm, with
/// the calls on a stack of its own).
fn components(arena: Allocator, edges: []const std.ArrayList(usize)) ![]const usize {
    const none = std.math.maxInt(usize);
    const out = try arena.alloc(usize, edges.len);
    const order = try arena.alloc(usize, edges.len);
    const low = try arena.alloc(usize, edges.len);
    @memset(out, none);
    @memset(order, none);
    var visited: usize = 0;
    var open: std.ArrayList(usize) = .empty;
    var calls: std.ArrayList(struct { node: usize, next: usize = 0 }) = .empty;
    for (0..edges.len) |root| {
        if (order[root] != none) continue;
        try calls.append(arena, .{ .node = root });
        while (calls.items.len != 0) {
            const call = &calls.items[calls.items.len - 1];
            const node = call.node;
            if (call.next == 0) {
                order[node] = visited;
                low[node] = visited;
                visited += 1;
                try open.append(arena, node);
            }
            if (call.next < edges[node].items.len) {
                const to = edges[node].items[call.next];
                call.next += 1;
                if (order[to] == none) {
                    try calls.append(arena, .{ .node = to });
                } else if (out[to] == none) low[node] = @min(low[node], order[to]);
                continue;
            }
            _ = calls.pop();
            if (calls.items.len != 0) {
                const caller = calls.items[calls.items.len - 1].node;
                low[caller] = @min(low[caller], low[node]);
            }
            if (low[node] != order[node]) continue;
            while (true) {
                const member = open.pop().?;
                out[member] = node;
                if (member == node) break;
            }
        }
    }
    return out;
}

fn refuseClass(gpa: Allocator, diag: *Diag, class: *const Loaded, err: anyerror) anyerror {
    try publish(gpa, diag, .{ .class = class });
    return err;
}

fn checkVersion(gpa: Allocator, diag: *Diag, class: *const Loaded) !void {
    if (!versionSupported(&class.cf)) {
        try publish(gpa, diag, .{
            .class = class,
            .class_file_offset = 6,
        });
        return error.UnsupportedClassVersion;
    }
}

/// The value of a static field before `<clinit>` runs, as stored: narrowed
/// and as the bits of its type (JVMS 4.7.2).
fn initialValue(cf: *const classfile.ClassFile, field: *const classfile.Field) ?union(enum) { bits: u64, string: []const u8 } {
    const data = for (field.attributes) |a| {
        if (std.mem.eql(u8, a.name, "ConstantValue")) break a.data;
    } else return null;
    const bits: u64 = switch (cf.constants[std.mem.readInt(u16, data[0..2], .big)]) { // the parser checked the kind
        .integer => |v| @as(u32, @bitCast(if (bytecode.Narrow.ofResult(field.descriptor)) |to| to.of(v) else v)),
        .long => |v| @bitCast(v),
        .float => |bits| bits,
        .double => |bits| bits,
        .string => |text| return .{ .string = cf.utf8(text) },
        else => unreachable,
    };
    return .{ .bits = bits };
}

/// Resolves a field (JVMS 5.4.3.2): the class itself, then its interfaces,
/// then its superclass, each in the same way.
fn resolveField(world: *const Classes, user: Job, class_name: []const u8, name: []const u8, descriptor: []const u8, static: bool, put: bool) !FieldAt {
    const cf = &world.list[user.class_index].cf;
    const named = world.find(class_name) orelse return error.UnresolvedField;
    const trusted = isTrusted(world, user.class_index);
    if (!trusted and !classAccessible(world, user.class_index, named)) return error.IllegalAccess;
    // Java has more of them than library.zig.
    const found = (try findField(world, named, name, descriptor)) orelse return if (world.list[named].library) error.UnsupportedField else error.UnresolvedField;
    const owner = &world.list[found.class_index].cf;
    const flags = owner.fields[found.field_index].access_flags;
    if ((flags & classfile.acc.static != 0) != static) return error.BadFieldRef;
    if (!trusted and !memberAccessible(world, cf, owner, flags)) return error.IllegalAccess;
    // Only the initializer of its own class can set a final field. Java's
    // `System.setOut` is not bytecode.
    if (!trusted and put and flags & classfile.acc.final != 0 and
        (found.class_index != user.class_index or !std.mem.eql(u8, cf.methods[user.method_index].name, if (static) "<clinit>" else "<init>")))
        return error.IllegalAccess;
    return found;
}

/// The version of a method that objects of exactly class `index` run (JVMS
/// 5.4.6). The method is not private. Null when Java throws an error instead,
/// and for a method of `Object` that library.zig does not have.
fn select(world: *const Classes, index: usize, method: Job) !?Job {
    const owner = &world.list[method.class_index].cf;
    const wanted = &owner.methods[method.method_index];
    if (owner.access_flags & classfile.acc.interface == 0) return withCode(world, try selectInClass(world, index, method, wanted));
    // The methods of an interface that are not private are public, so each
    // instance method overrides them that is not private itself.
    var at = index;
    while (findMethod(world, at, wanted.name, wanted.descriptor)) |found| {
        const cf = &world.list[found.class_index].cf;
        const flags = cf.methods[found.method_index].access_flags;
        if (flags & classfile.acc.public != 0 and flags & classfile.acc.static == 0) return withCode(world, found);
        if (flags & (classfile.acc.private | classfile.acc.static) == 0) return null; // not accessible
        at = world.find(cf.superName() orelse break) orelse break;
    }
    if (isFinalize(wanted.name, wanted.descriptor)) return null;
    return (try findInInterfaces(world, index, wanted.name, wanted.descriptor)).only;
}

fn withCode(world: *const Classes, job: Job) ?Job {
    return if (world.list[job.class_index].cf.methods[job.method_index].code != null or nativeOf(world, job) != null or writtenOf(world, job) != null) job else null;
}

fn writtenOf(world: *const Classes, job: Job) ?library.Written {
    const class = &world.list[job.class_index];
    const method = &class.cf.methods[job.method_index];
    if (!class.library) return null;
    const written = library.written(class.cf.thisName(), method.name) orelse return null;
    // One in library.zig has code that stands for it.
    return if (written == .constants or method.code == null) written else null;
}

fn nativeOf(world: *const Classes, job: Job) ?library.Native {
    const class = &world.list[job.class_index];
    const method = &class.cf.methods[job.method_index];
    if (!class.library) return null;
    if (!world.has_dates) if (formatter.withoutDates(class.cf.thisName(), method.name)) |it| return it;
    if (!world.has_names) if (library.withoutNames(class.cf.thisName(), method.name)) |it| return it;
    return library.native(class.cf.thisName(), method.name, method.descriptor);
}

/// The same for a method of a class.
fn selectInClass(world: *const Classes, index: usize, method: Job, wanted: *const classfile.Method) !Job {
    const arena = world.arena;
    var chain: std.ArrayList(usize) = .empty;
    defer chain.deinit(arena);
    var at = index;
    while (at != method.class_index) : (at = world.find(world.list[at].cf.superName().?).?) try chain.append(arena, at);
    // From the top: a method overrides the first one when it overrides one
    // that does (JVMS 5.4.5).
    var overriding: std.ArrayList(Job) = .empty;
    defer overriding.deinit(arena);
    try overriding.append(arena, method);
    while (chain.pop()) |class_index| {
        const cf = &world.list[class_index].cf;
        const own: Job = .{ .class_index = class_index, .method_index = methodIndex(cf, wanted.name, wanted.descriptor) orelse continue };
        if (cf.methods[own.method_index].access_flags & (classfile.acc.private | classfile.acc.static) != 0) continue;
        for (overriding.items) |above| {
            const owner = &world.list[above.class_index].cf;
            if (owner.methods[above.method_index].access_flags & (classfile.acc.public | classfile.acc.protected) != 0 or
                samePackage(owner.thisName(), cf.thisName())) break;
        } else continue;
        try overriding.append(arena, own);
    }
    return overriding.getLast();
}

/// What `invokespecial` runs for a method (JVMS 6.5): the one in the named
/// class or the next above it, but for a superclass from the direct one up.
/// After that the interfaces are searched.
fn selectSpecial(world: *const Classes, caller_index: usize, call: bytecode.Call) !Job {
    const caller = &world.list[caller_index].cf;
    const start = if (call.interface or caller.is_trusted or std.mem.eql(u8, call.class_name, caller.thisName()))
        world.find(call.class_name).?
    else
        world.find(caller.superName().?).?;
    var at = start;
    while (findMethod(world, at, call.method_name, call.descriptor)) |found| {
        const cf = &world.list[found.class_index].cf;
        if (cf.methods[found.method_index].access_flags & classfile.acc.static == 0) return found;
        at = world.find(cf.superName() orelse break) orelse break;
    }
    if (isFinalize(call.method_name, call.descriptor)) return error.UnsupportedInvoke;
    return (try findInInterfaces(world, start, call.method_name, call.descriptor)).only orelse error.MissingCode;
}

/// The instance method of `java.lang.Object` that library.zig does not have. It
/// comes before those of the interfaces.
fn isFinalize(name: []const u8, descriptor: []const u8) bool {
    return std.mem.eql(u8, name, "finalize") and std.mem.eql(u8, descriptor, "()V");
}

/// The maximally-specific methods in the interfaces of a class (JVMS
/// 5.4.3.3): `only` is the one that is not abstract, if there is exactly one,
/// and `any` is one of them.
fn findInInterfaces(world: *const Classes, index: usize, name: []const u8, descriptor: []const u8) !struct { only: ?Job = null, any: ?Job = null } {
    const arena = world.arena;
    var candidates: std.ArrayList(Job) = .empty;
    defer candidates.deinit(arena);
    var supers = (try world.supersOf(index)).set.iterator(.{});
    while (supers.next()) |i| {
        const cf = &world.list[i].cf;
        if (cf.access_flags & classfile.acc.interface == 0) continue;
        const method_index = methodIndex(cf, name, descriptor) orelse continue;
        if (cf.methods[method_index].access_flags & (classfile.acc.private | classfile.acc.static) != 0) continue;
        try candidates.append(arena, .{ .class_index = i, .method_index = method_index });
    }
    var only: ?Job = null;
    var count: usize = 0;
    for (candidates.items) |job| {
        for (candidates.items) |other| {
            if (other.class_index != job.class_index and (try world.supersOf(other.class_index)).set.isSet(job.class_index)) break;
        } else if (withCode(world, job) != null) {
            only = job;
            count += 1;
        }
    }
    return .{ .only = if (count == 1) only else null, .any = if (candidates.items.len != 0) candidates.items[0] else null };
}

/// Looks for a method in a class and its superclasses.
fn findMethod(world: *const Classes, start: usize, name: []const u8, descriptor: []const u8) ?Job {
    var at = start;
    for (0..world.list.len) |_| {
        const cf = &world.list[at].cf;
        if (methodIndex(cf, name, descriptor)) |i| return .{ .class_index = at, .method_index = i };
        at = world.find(cf.superName() orelse return null) orelse return null;
    }
    return null;
}

/// Resolves a call (JVMS 5.4.3.3, 5.4.3.4): the method may be declared in a
/// superclass or an interface of the named class, unless it is a constructor,
/// and both must be accessible to the caller.
fn resolve(world: *const Classes, caller_index: usize, call: bytecode.Call) !Job {
    if (call.made != null) {
        const arguments = call.descriptor[0 .. call.descriptor.len - 1];
        const descriptor = try std.mem.concat(world.arena, u8, &.{ arguments, "Ljava/lang/String;" });
        return findMethod(world, world.find(library.string).?, library.make_string, descriptor) orelse error.UnsupportedInvoke;
    }
    if (call.class_name[0] == '[' and call.how == .virtual) {
        _ = try namedClass(world, .{ .class_index = caller_index, .method_index = 0 }, call.class_name);
        return findMethod(world, world.find(library.object).?, library.clone_array, "(Ljava/lang/Object;)Ljava/lang/Object;").?;
    }
    const caller = &world.list[caller_index].cf;
    const class_index = world.find(call.class_name) orelse return error.UnresolvedMethod;
    const named = &world.list[class_index].cf;
    const trusted = isTrusted(world, caller_index);
    if (!trusted and !classAccessible(world, caller_index, class_index)) return error.IllegalAccess;
    if ((named.access_flags & classfile.acc.interface != 0) != call.interface) return error.BadMethodRef;
    const found = findMethod(world, class_index, call.method_name, call.descriptor) orelse found: {
        // Java has more of them than library.zig, which has all that an
        // interface inherits.
        const misses = missesMethods(world, class_index, call.how == .constructor);
        if (call.how == .constructor) return if (misses) error.UnsupportedInvoke else error.UnresolvedMethod;
        if (isFinalize(call.method_name, call.descriptor)) return error.UnsupportedInvoke;
        const above = try findInInterfaces(world, class_index, call.method_name, call.descriptor);
        const inherited = above.only orelse above.any orelse return if (misses) error.UnsupportedInvoke else error.UnresolvedMethod;
        // A test in library.zig says which classes do not have their own one.
        if (misses and !call.interface and !world.list[inherited.class_index].library) return error.UnsupportedInvoke;
        break :found inherited;
    };
    if (call.how == .constructor and found.class_index != class_index) return error.UnresolvedMethod;
    const cf = &world.list[found.class_index].cf;
    const flags = cf.methods[found.method_index].access_flags;
    // Java does not have the helpers in library.zig.
    if (call.method_name[0] == '-' and world.list[found.class_index].library and !trusted) return error.UnsupportedInvoke;
    if (!trusted and !memberAccessible(world, caller, cf, flags)) return error.IllegalAccess;
    if ((flags & classfile.acc.static == 0) != call.receiver()) return error.BadMethodRef;
    return found;
}

/// Whether the class is of the library, or a lambda in one that is.
pub fn comesWithZjar(world: *const Classes, index: usize) bool {
    const class = &world.list[index];
    return class.library or if (class.cf.host) |host| world.list[world.find(host).?].library else false;
}

/// Whether the class can use all that it names: Java checks for itself what a
/// program does with the members that a class of reflection.zig uses.
pub fn isTrusted(world: *const Classes, index: usize) bool {
    return comesWithZjar(world, index) or world.list[index].cf.is_trusted;
}

fn missesMethods(world: *const Classes, index: usize, constructor: bool) bool {
    if (constructor or world.list[index].library) return world.list[index].library;
    return isSubclass(world, index, world.find(library.throwable).?);
}

/// `null` also when the search leaves the JAR.
fn findField(world: *const Classes, start: usize, name: []const u8, descriptor: []const u8) error{OutOfMemory}!?FieldAt {
    const arena = world.arena;
    var pending: std.ArrayList(usize) = .empty;
    var seen: std.AutoHashMapUnmanaged(usize, void) = .empty;
    try pending.append(arena, start);
    while (pending.pop()) |index| {
        if ((try seen.getOrPut(arena, index)).found_existing) continue;
        const cf = &world.list[index].cf;
        for (cf.fields, 0..) |f, field_index| {
            if (std.mem.eql(u8, f.name, name) and std.mem.eql(u8, f.descriptor, descriptor))
                return .{ .class_index = index, .field_index = field_index };
        }
        // The last one appended is searched first.
        if (world.find(cf.superName() orelse "")) |super| try pending.append(arena, super);
        for (0..cf.interfaces.len) |i| {
            if (world.find(cf.className(cf.interfaces[cf.interfaces.len - 1 - i]))) |next| try pending.append(arena, next);
        }
    }
    return null;
}

/// JVMS 5.4.4. All classes of Java that are there are in packages that it exports.
fn classAccessible(world: *const Classes, from: usize, to: usize) bool {
    const cf = &world.list[to].cf;
    if (samePackage(world.list[from].cf.thisName(), cf.thisName())) return true;
    if (world.list[from].cf.is_trusted) return true;
    // `ServiceLoader` can use all classes.
    if (world.list[from].cf.host) |host| if (std.mem.eql(u8, host, services.loader)) return true;
    if (cf.access_flags & classfile.acc.public == 0) return false;
    const g = world.graph orelse return true;
    if (comesWithZjar(world, from)) return true;
    // Most of what Java has is in `java.base`, which every module reads.
    if (comesWithZjar(world, to)) return g.readsJava(world.moduleOf(from), cf.thisName());
    return g.exported(world.moduleOf(from), world.moduleOf(to), modules.packageOf(cf.thisName()));
}

fn memberAccessible(world: *const Classes, from: *const classfile.ClassFile, to: *const classfile.ClassFile, flags: u16) bool {
    if (flags & classfile.acc.public != 0) return true;
    if (flags & classfile.acc.private != 0)
        return std.mem.eql(u8, nestHost(world, from), nestHost(world, to));
    if (samePackage(from.thisName(), to.thisName())) return true;
    if (flags & classfile.acc.protected == 0) return false;
    var cf = from;
    for (0..world.list.len) |_| {
        if (std.mem.eql(u8, cf.thisName(), to.thisName())) return true;
        const super = world.find(cf.superName() orelse return false) orelse return false;
        cf = &world.list[super].cf;
    }
    return false;
}

/// Nest host of `cf` (JVMS 5.4.4). A claimed host counts only when it is in
/// the same package and lists `cf` as a member; otherwise `cf` is its own.
fn nestHost(world: *const Classes, cf: *const classfile.ClassFile) []const u8 {
    if (cf.host) |host| return nestHost(world, &world.list[world.find(host).?].cf);
    const own = cf.thisName();
    const claim = cf.attribute(.NestHost) orelse return own;
    if (claim.len != 2) return own;
    const host = classConstant(cf, std.mem.readInt(u16, claim[0..2], .big)) orelse return own;
    if (!samePackage(own, host)) return own;
    const host_cf = &world.list[world.find(host) orelse return own].cf;
    const members = host_cf.attribute(.NestMembers) orelse return own;
    if (members.len < 2 or members.len != 2 + 2 * @as(usize, std.mem.readInt(u16, members[0..2], .big))) return own;
    var i: usize = 2;
    while (i < members.len) : (i += 2) {
        const member = classConstant(host_cf, std.mem.readInt(u16, members[i..][0..2], .big)) orelse continue;
        if (std.mem.eql(u8, member, own)) return host;
    }
    return own;
}

const Names = struct { texts: [5]?[]const u8, flags: u32 };

fn publishFile(gpa: Allocator, diag: *Diag, at: diagnostic.Location, name: []const u8) !void {
    try publish(gpa, diag, .{ .entry = at.entry orelse name });
    if (at.container) |c| diag.container = try gpa.dupe(u8, c);
    diag.directory = at.directory;
}

/// `ClassPath.resources` with the place of an error in `diag`.
pub fn resources(gpa: Allocator, path: *const classpath.ClassPath, same_names: bool, diag: *Diag) ![]const u8 {
    var pdiag: classpath.Diag = .{};
    return path.resources(same_names, &pdiag) catch |err| {
        try publishFile(gpa, diag, pdiag.at, "");
        return err;
    };
}

fn packagesOf(arena: Allocator, g: *const modules.Graph) error{OutOfMemory}![]const Package {
    var list: std.ArrayList(Package) = .empty;
    for (g.modules) |*m| {
        const text = try std.mem.concat(arena, u8, &.{ m.name, if (m.version != null) "@" else "", m.version orelse "" });
        for (m.packages.keys()) |name| try list.append(arena, .{ .name = try arena.dupe(u8, name), .module = text });
    }
    return list.items;
}

/// What `java/lang/Class` says about a class, an array or a primitive type.
fn describe(world: *const Classes, name: []const u8) error{OutOfMemory}!Names {
    const arena = world.arena;
    if (library.isPrimitive(name)) {
        const text = name[1..];
        return .{ .texts = .{ text, text, text, text, "java.lang" }, .flags = library.primitive_flag };
    }
    const full = try binaryName(arena, name);
    if (name[0] == '[') {
        const held = try describe(world, if (bytecode.Elem.ofArray(name) == .ref) bytecode.componentOf(name) else library.primitiveType(name[1]));
        var texts = held.texts;
        for (texts[1..4]) |*text| if (text.*) |it| {
            text.* = try std.mem.concat(arena, u8, &.{ it, "[]" });
        };
        texts[0] = full;
        return .{ .texts = texts, .flags = library.array_flag | (held.flags >> library.module_shift << library.module_shift) };
    }
    const class = &world.list[world.find(name).?];
    const cf = &class.cf;
    const inner = innerClass(cf, class.library);
    const local = cf.attribute(.EnclosingMethod) != null;
    const package = try binaryName(arena, packageOf(name));
    const access = inner.flags orelse cf.access_flags;
    var flags: u32 = 0;
    for ([_]bool{
        cf.access_flags & classfile.acc.interface != 0,
        false,
        false,
        access & classfile.acc.@"enum" != 0 and std.mem.eql(u8, cf.superName() orelse "", library.enumeration),
        access & classfile.acc.annotation != 0,
        access & classfile.acc.synthetic != 0,
        !local and inner.outer != null,
        local and inner.name != null,
        local and inner.name == null,
        access & classfile.acc.final != 0 and std.mem.eql(u8, cf.superName() orelse "", library.record) and cf.attribute(.Record) != null,
    }, 0..) |is, bit| flags |= @as(u32, @intFromBool(is)) << @intCast(bit);
    flags |= world.moduleNumber(world.find(name).?) << library.module_shift;
    return .{ .texts = .{ full, try simpleName(arena, cf, class.library), full, if (cf.host == null) try canonicalName(world, name) else null, package }, .flags = flags };
}

/// Without the classes that it is in. Empty for an anonymous class.
pub fn simpleName(arena: Allocator, cf: *const classfile.ClassFile, in_library: bool) error{OutOfMemory}![]const u8 {
    const inner = innerClass(cf, in_library);
    if (inner.outer != null or cf.attribute(.EnclosingMethod) != null) return inner.name orelse "";
    const name = cf.thisName();
    const package = packageOf(name);
    return binaryName(arena, name[if (package.len == 0) 0 else package.len + 1..]);
}

/// Null for a class in a method, and for what is in one. An outer class need
/// not be in the JAR.
fn canonicalName(world: *const Classes, name: []const u8) error{OutOfMemory}!?[]const u8 {
    var parts: std.ArrayList([]const u8) = .empty;
    defer parts.deinit(world.arena);
    var at = name;
    for (0..world.list.len) |_| {
        const class = &world.list[world.find(at) orelse break];
        if (class.cf.attribute(.EnclosingMethod) != null) return null;
        const inner = innerClass(&class.cf, class.library);
        at = inner.outer orelse break;
        try parts.append(world.arena, inner.name orelse "");
    }
    try parts.append(world.arena, try binaryName(world.arena, at));
    std.mem.reverse([]const u8, parts.items);
    return try std.mem.join(world.arena, ".", parts.items);
}

/// As Java writes it.
fn binaryName(arena: Allocator, name: []const u8) error{OutOfMemory}![]const u8 {
    const out = try arena.dupe(u8, name);
    std.mem.replaceScalar(u8, out, '/', '.');
    return out;
}

const Nested = struct { outer: ?[]const u8 = null, name: ?[]const u8 = null, flags: ?u16 = null };

/// What `Class.getModifiers` returns.
fn modifiersOf(class: *const Loaded) u16 {
    return (innerClass(&class.cf, class.library).flags orelse class.cf.access_flags) & ~classfile.acc.super;
}

/// What the class says about itself as a member of another one. For a class of
/// library.zig its name says it.
fn innerClass(cf: *const classfile.ClassFile, in_library: bool) Nested {
    if (in_library and cf.attribute(.InnerClasses) == null) {
        const at = std.mem.lastIndexOfScalar(u8, cf.thisName(), '$') orelse return .{};
        return .{ .outer = cf.thisName()[0..at], .name = cf.thisName()[at + 1 ..] };
    }
    const data = cf.attribute(.InnerClasses) orelse return .{};
    var i: usize = 2;
    while (i + 8 <= data.len) : (i += 8) {
        const at = std.mem.readInt(u16, data[i..][0..2], .big);
        if (!std.mem.eql(u8, classConstant(cf, at) orelse continue, cf.thisName())) continue;
        const name = std.mem.readInt(u16, data[i + 4 ..][0..2], .big);
        return .{
            .outer = classConstant(cf, std.mem.readInt(u16, data[i + 2 ..][0..2], .big)),
            .name = if (name == 0) null else cf.utf8(name),
            .flags = std.mem.readInt(u16, data[i + 6 ..][0..2], .big),
        };
    }
    return .{};
}

fn classConstant(cf: *const classfile.ClassFile, index: u16) ?[]const u8 {
    if (index >= cf.constants.len or cf.constants[index] != .class) return null;
    return cf.className(index);
}

fn samePackage(a: []const u8, b: []const u8) bool {
    return std.mem.eql(u8, packageOf(a), packageOf(b));
}

fn packageOf(internal: []const u8) []const u8 {
    const slash = std.mem.lastIndexOfScalar(u8, internal, '/') orelse return "";
    return internal[0..slash];
}

/// Where the object has the `lock` that this method of the library uses.
fn lockField(world: *const Classes, class_name: []const u8, method_name: []const u8) ?u32 {
    const holder = &world.list[world.find(library.lockHolder(class_name, method_name) orelse return null).?];
    for (holder.cf.fields, holder.offsets) |field, offset| if (library.isLock(holder.cf.thisName(), field.name)) return offset;
    unreachable;
}

fn methodIndex(cf: *const classfile.ClassFile, name: []const u8, descriptor: []const u8) ?usize {
    for (cf.methods, 0..) |m, i| {
        if (std.mem.eql(u8, m.name, name) and std.mem.eql(u8, m.descriptor, descriptor)) return i;
    }
    return null;
}

/// Before version 56 a minor version means nothing (JVMS 4.1).
pub fn versionSupported(cf: *const classfile.ClassFile) bool {
    return cf.major >= min_major and cf.major <= max_major and (cf.major < 56 or cf.minor == 0);
}

fn publish(gpa: Allocator, diag: *Diag, loc: Loc) !void {
    errdefer diag.deinit(gpa);
    if (loc.class) |class| {
        if (class.container) |c| diag.container = try gpa.dupe(u8, c);
        diag.directory = class.directory;
        diag.entry = try gpa.dupe(u8, class.entry_name);
        diag.class_name = try gpa.dupe(u8, class.cf.thisName());
    } else {
        diag.entry = try gpa.dupe(u8, loc.entry);
        if (loc.class_name.len != 0) diag.class_name = try gpa.dupe(u8, loc.class_name);
    }
    if (loc.method_name) |m| diag.method_name = try gpa.dupe(u8, m);
    if (loc.method_descriptor) |d| diag.method_descriptor = try gpa.dupe(u8, d);
    diag.bytecode_offset = loc.bytecode_offset;
    diag.class_file_offset = loc.class_file_offset;
    diag.opcode_name = loc.opcode_name;
}

const t = std.testing;
const CT = classfile.testing;

/// Loads from a JAR in memory. What it returns does not need the JAR.
pub fn loadJar(bytes: []const u8, main: []const u8, policy: Policy, diag: *Diag) !Program {
    var arena: std.heap.ArenaAllocator = .init(t.allocator);
    defer arena.deinit();
    var pdiag: classpath.Diag = .{};
    const path = classpath.ClassPath.ofJar(arena.allocator(), bytes, &pdiag) catch |err| {
        if (pdiag.at.entry) |entry| diag.entry = try t.allocator.dupe(u8, entry);
        return err;
    };
    return load(t.allocator, &path, main, policy, diag);
}

test "a failure in main names the method and the bytecode offset" {
    const bytes = try jarWithMain(t.allocator, "\x04\x05\xc2\xb1", 2, 1, null);
    defer t.allocator.free(bytes);
    var diag: Diag = .{};
    defer diag.deinit(t.allocator);
    // An int has no monitor.
    try t.expectError(error.BadStack, loadJar(bytes, "com.example.Main", .{}, &diag));
    try t.expectEqual(@as(?u16, 2), diag.bytecode_offset);
    try t.expectEqualStrings("monitorenter", diag.opcode_name.?);
    try t.expect(std.mem.indexOf(u8, diag.entry.?, "com/example/Main.class") != null);
    try t.expectEqualStrings("main", diag.method_name.?);
}

test "two versions of a method are told apart from one and from more" {
    const V = Called.Version;
    try t.expectEqual(null, Plan.twoOf(&.{}));
    try t.expectEqual(null, Plan.twoOf(&.{.{ .class = 1, .func = 5 }}));
    try t.expectEqual([2]usize{ 5, 6 }, Plan.twoOf(&.{ V{ .class = 1, .func = 5 }, .{ .class = 2, .func = 5 }, .{ .class = 3, .func = 6 }, .{ .class = 4, .func = 5 } }));
    try t.expectEqual(null, Plan.twoOf(&.{ V{ .class = 1, .func = 5 }, .{ .class = 2, .func = 6 }, .{ .class = 3, .func = 7 } }));
    // One of them has no code.
    try t.expectEqual(null, Plan.twoOf(&.{ V{ .class = 1, .func = 5 }, .{ .class = 2, .func = null }, .{ .class = 3, .func = 6 } }));
}

test "the library has each class once" {
    var arena: std.heap.ArenaAllocator = .init(t.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    var java: std.ArrayList(Loaded) = .empty;
    try addJava(t.allocator, a, &java);
    try t.expect(java.items.len > 0);
    var names: std.StringHashMapUnmanaged(void) = .empty;
    for (try library.classes(a)) |cf| try names.putNoClobber(a, cf.thisName(), {});
    for (java.items) |class| {
        const name = class.cf.thisName();
        try t.expect(class.library);
        try t.expect(isPlatform(name));
        try t.expect(!(try names.getOrPut(a, name)).found_existing);
    }
}

test "only the library calls the helpers in the library" {
    var arena: std.heap.ArenaAllocator = .init(t.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    var list: std.ArrayList(Loaded) = .empty;
    var world: Classes = .{ .arena = a, .list = &.{} };
    for (try library.classes(a), 0..) |cf, i| {
        try list.append(a, .{ .entry_name = "", .library = true, .cf = cf });
        try world.by_name.put(a, cf.thisName(), i);
    }
    // Stands for a class of the JAR.
    const own = list.items.len;
    try list.append(a, .{ .entry_name = "", .cf = list.items[world.find("java/lang/System").?].cf });
    world.list = list.items;
    const stream = "java/io/PrintStream";
    const helper: bytecode.Call = .{ .class_name = stream, .method_name = "-standard", .descriptor = "(Z)L" ++ stream ++ ";", .how = .static, .interface = false };
    _ = try resolve(&world, world.find("java/lang/System").?, helper);
    try t.expectError(error.UnsupportedInvoke, resolve(&world, own, helper));
}

test "the methods that can call themselves" {
    var arena: std.heap.ArenaAllocator = .init(t.allocator);
    defer arena.deinit();
    const a = arena.allocator();
    // Per method what it calls, and whether it can call itself.
    const methods = [_]struct { []const bytecode.Call.Target, bool }{
        .{ &.{ .{ .method = 1 }, .{ .method = 2 }, .{ .method = 4 }, .{ .selector = 1 } }, false },
        .{ &.{ .{ .method = 6 }, .{ .method = 1 } }, true },
        // Through each other.
        .{ &.{.{ .method = 3 }}, true },
        .{ &.{ .{ .method = 6 }, .{ .method = 2 } }, true },
        // Through one of the methods that objects have.
        .{ &.{.{ .selector = 0 }}, true },
        .{ &.{.{ .method = 4 }}, true },
        // Is called twice, by some that repeat.
        .{ &.{}, false },
        // Only an object has it.
        .{ &.{.{ .selector = 1 }}, true },
    };
    var called: [2]Called = @splat(.{ .key = undefined, .from = undefined, .at = 0 });
    try called[0].versions.appendSlice(a, &.{ .{ .class = 0, .func = 6 }, .{ .class = 1, .func = 5 } });
    try called[1].versions.append(a, .{ .class = null, .func = 7 });
    var verified: [methods.len]VerifiedMethod = undefined;
    for (methods, &verified) |method, *out| {
        const insts = try a.alloc(bytecode.Inst, method[0].len + 1);
        for (method[0], insts[0..method[0].len], 0..) |target, *in, i| in.* = .{ .at = @intCast(i), .leader = i == 0, .op = .{ .call = .{ .class_name = "A", .method_name = "m", .descriptor = "()V", .how = .static, .target = target } } };
        insts[method[0].len] = .{ .at = @intCast(method[0].len), .leader = method[0].len == 0, .op = .ret };
        out.* = .{ .entry_name = "", .class_name = "A", .method_name = "m", .descriptor = "()V", .insts = insts };
    }
    try markRecursive(a, &verified, &called);
    for (methods, verified) |method, out| try t.expectEqual(method[1], out.recursive);
}

test "an array that can hold itself is refused" {
    // iconst_1 anewarray Object; dup; dup; iconst_0; swap; aastore; pop; return,
    // the same for Main, and an array of Object without the store.
    for ([_]struct { []const u8, bool, []const u8 }{
        .{ "\x04\xbd\x00\x04\x59\x59\x03\x5f\x53\x57\xb1", true, "[Ljava/lang/Object;" },
        .{ "\x04\xbd\x00\x02\x59\x59\x03\x5f\x53\x57\xb1", false, "[Lcom/example/Main;" },
        .{ "\x04\xbd\x00\x04\x57\xb1", false, "[Ljava/lang/Object;" },
    }) |case| {
        const bytes = try jarWithMain(t.allocator, case[0], 4, 1, null);
        defer t.allocator.free(bytes);
        var diag: Diag = .{};
        defer diag.deinit(t.allocator);
        if (loadJar(bytes, "com.example.Main", .{}, &diag)) |program| {
            var p = program;
            defer p.deinit();
            try t.expect(!case[1]);
            // The first array type is that of main's arguments.
            try t.expectEqual(2, p.arrays.len);
            try t.expectEqualStrings(case[2], p.arrays[1].name);
        } else |err| {
            try t.expect(case[1]);
            try t.expectEqual(error.PossibleCycle, err);
            try t.expectEqualStrings("through the elements of [Ljava/lang/Object;", diag.fields.?);
        }
    }
}

test "a field in an ownership file is found by its whole name" {
    // Two fields that differ only in where the name ends, and one that has a
    // colon and a space in its name, which the JVM allows.
    const bytes = try jarWithFields(t.allocator, &.{ .{ "a", "LMain;" }, .{ "a:LMain", "[I" }, .{ "b :c", "LMain;" }, .{ "d", "J" } });
    defer t.allocator.free(bytes);
    for ([_]struct { []const u8, ?anyerror, usize }{
        .{ "Main.a:LMain; weak", null, 1 },
        .{ "\n# x. weak\n\tMain.b :c:LMain; weak \r\nacyclic  Main", null, 4 },
        .{ "Main.a:LMain:[I weak\nMain.a:[I weak", error.NoSuchField, 2 },
        .{ "Main.d:J weak", error.PrimitiveField, 1 },
        .{ "Main.a:LMain;weak", error.BadDeclaration, 1 },
        .{ "acyclic Main weak", error.NoSuchClass, 1 },
        .{ "acyclic", error.BadDeclaration, 1 },
        .{ "acyclic [Main", error.BadDeclaration, 1 },
        .{ "acyclic [LGone;", error.NoSuchClass, 1 },
        .{ "Main. weak", error.NoSuchField, 1 },
    }) |case| {
        var diag: Diag = .{};
        defer diag.deinit(t.allocator);
        // The class has no main, so a file without an error gets that far.
        const got = loadJar(bytes, "Main", .{ .ownership = .{ .path = "o", .text = case[0] } }, &diag);
        try t.expectError(case[1] orelse error.MainMethodNotFound, got);
        try t.expectEqual(if (case[1] == null) null else @as(?usize, case[2]), diag.ownership_line);
        if (case[1] != null) try t.expectEqualStrings("o", diag.location().entry.?);
    }
}

test "a JAR damaged anywhere is refused with a known error" {
    try std.testing.fuzz({}, fuzzLoad, .{});
}

fn fuzzLoad(_: void, smith: *std.testing.Smith) !void {
    var code = "\x10\x07\x3c\x84\x01\xff\x1b\x9d\xff\xfc\xb1".*;
    var smt = "\x00\x01\xfc\x00\x03\x01".*;
    const bytes = try jarWithMain(t.allocator, CT.mutate(smith, &code), 1, 2, CT.mutate(smith, &smt));
    defer t.allocator.free(bytes);
    var diag: Diag = .{};
    defer diag.deinit(t.allocator);
    var declaration = "acyclic com/example/Main\r\nacyclic [Lcom/example/Main;".*;
    const ownership: Declarations = .{ .path = "ownership", .text = CT.mutate(smith, &declaration) };
    if (loadJar(bytes, "com.example.Main", .{ .check_versions = true, .ownership = ownership }, &diag)) |program| {
        var p = program;
        defer p.deinit();
        var arena = std.heap.ArenaAllocator.init(t.allocator);
        defer arena.deinit();
        // Whatever verifies must also lower.
        _ = try @import("lower.zig").lower(arena.allocator(), &p);
    } else |err| switch (err) {
        error.OutOfMemory => return err,
        else => switch (diagnostic.kindOf(err)) {
            .malformed, .unsupported => {},
            else => return err,
        },
    }
}

fn jarWithMain(
    gpa: Allocator,
    code_bytes: []const u8,
    max_stack: u16,
    max_locals: u16,
    smt: ?[]const u8,
) ![]u8 {
    var arena = std.heap.ArenaAllocator.init(gpa);
    defer arena.deinit();
    const a = arena.allocator();
    const cp = [_][]const u8{
        CT.utf8("com/example/Main"),
        CT.class(1),
        CT.utf8("java/lang/Object"),
        CT.class(3),
        CT.utf8("main"),
        CT.utf8(classfile.main_descriptor),
        CT.utf8("Code"),
        CT.utf8("StackMapTable"),
    };
    var code_attrs: [1]CT.AttrSpec = undefined;
    var n: usize = 0;
    if (smt) |s| {
        code_attrs[0] = .{ .name = 8, .data = s };
        n = 1;
    }
    const body = try CT.code(a, max_stack, max_locals, code_bytes, &.{}, code_attrs[0..n]);
    const attrs = [_]CT.AttrSpec{.{ .name = 7, .data = body }};
    const methods = [_]CT.MemberSpec{.{
        .access = classfile.acc.public | classfile.acc.static,
        .name = 5,
        .descriptor = 6,
        .attributes = &attrs,
    }};
    const class_bytes = try CT.build(a, .{
        .constants = &cp,
        .this_class = 2,
        .super_class = 4,
        .methods = &methods,
    });
    return zip.testing.build(gpa, &.{
        .{ .name = "com/example/Main.class", .data = class_bytes },
    }, "");
}

test "an entry that cannot be read is named" {
    const bytes = try zip.testing.build(t.allocator, &.{
        .{ .name = "com/example/Main.class", .data = "\xca\xfe\xba\xbe", .crc_override = 1 },
    }, "");
    defer t.allocator.free(bytes);
    var diag: Diag = .{};
    defer diag.deinit(t.allocator);
    try t.expectError(error.CrcMismatch, loadJar(bytes, "com.example.Main", .{}, &diag));
    try t.expectEqualStrings("com/example/Main.class", diag.entry.?);
}

/// `Main.class` with these fields, a name and a descriptor each, and no method.
fn jarWithFields(gpa: Allocator, comptime fields: []const [2][]const u8) ![]u8 {
    const all = comptime all: {
        var cp: []const []const u8 = &.{ CT.utf8("Main"), CT.class(1), CT.utf8(object_name), CT.class(3) };
        var members: []const CT.MemberSpec = &.{};
        for (fields) |field| {
            members = members ++ [_]CT.MemberSpec{.{ .access = 0, .name = cp.len + 1, .descriptor = cp.len + 2 }};
            cp = cp ++ [_][]const u8{ CT.utf8(field[0]), CT.utf8(field[1]) };
        }
        break :all .{ cp, members };
    };
    const class = try CT.build(gpa, .{ .constants = all[0], .this_class = 2, .super_class = 4, .fields = all[1] });
    defer gpa.free(class);
    return zip.testing.build(gpa, &.{.{ .name = "Main.class", .data = class }}, "");
}
