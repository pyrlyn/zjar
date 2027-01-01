---
title: What zjar compiles and what it refuses
tags:
  - zjar
  - reference
---

# What zjar compiles and what it refuses

This is the support table for what is done of [plan.md](../plan.md): milestone 1 and much of its section 3. "Supported" means: implemented and compared with the reference JVM by `mise run test`. It is not support for Java, Kotlin or Scala in general, nor for the JDK.

## From a JAR to a running program

```bash
mise install
```

```bash
mise run test
```

```bash
zig-out/bin/zjar build build/fixtures/m1/loop-branch-call/loop-branch-call.jar -o loop
```

```bash
./loop
```

It prints `95` and `3628800`, the same as `java -jar` on that JAR. The JDK is needed only to build the fixture and for the comparison.

## Input

| Item | Supported | Refused |
| --- | --- | --- |
| Host and target | macOS on Apple Silicon; arm64 Mach-O for macOS 15 or later | Any other host; there is no target option |
| Archive | One JAR and its [class path](#class-path); stored and deflated entries; at most 65534 entries, 64 MiB per entry, 256 MiB packed and 1 GiB unpacked | ZIP64, encryption, several disks, duplicate or overlapping entries, wrong CRC |
| Manifest | `Main-Class`, or `--main-class`, with `.` or `/` between the packages; [`Multi-Release`](#multi-release-jars) | `Launcher-Agent-Class` and `JavaFX-Application-Class`, with which `java -jar` starts something else |
| Class files | [Versions 45 to 61](#class-file-versions) (Java 1.1 to 17), every class in the JAR and every class that the program uses from the class path | Every other version, preview features |
| Entry point | `public static void main(String[])`, declared or inherited | Anything else |
| Reachable classes | Superclasses and interfaces from the class path or of the library. [Objects](#objects) of them with instance fields and constructors. Static fields and [static initializers](#static-fields-and-initialization) | Superclasses that the library does not have, final classes |
| Calls | Methods on the class path and those of the library that the sections below list: recursive, inherited, private between nestmates, in another package when accessible | Other methods of the JDK, native methods |
| Output | [`System.out` and `System.err`](#printing), `setOut`, streams of bytes, [`PrintStream` and writers](#writers-and-print-streams), [`printf` and `format`](#formats), [`java.text`](#formats-of-javatext) | Words of other languages than English |
| Logs | [`java.util.logging`](#logs) | Beans for management, log managers of the program |
| Other programs | [`ProcessBuilder`, `ProcessHandle`, `Runtime.exec`](#processes) | |
| Input | [`System.in`, streams of bytes](#streams-of-bytes), [readers](#readers) and [`Scanner`](#scanner), [files](#files), [paths](#paths) [sockets](#sockets), [datagrams](#datagrams-and-network-interfaces) and [their channels](#channels-of-sockets), [HTTP](#http) with `HttpURLConnection`, [HTTPS and TLS](#https-and-tls) for clients, [`java.net.http`](#javanethttp) | TLS for servers, HTTP/2, `WebSocket` |

The entry point is the `main` that `java -jar` runs: the public `main(String[])` of the class, or else of its nearest superclass that has one, and it must be static. The initializer of the named class still counts when it inherits `main`. As in Java 17, the last line of the manifest is ignored when it has no line end. zjar is stricter about duplicate headers, which Java resolves with a warning. It does not check the sections after the main one or the 512-byte limit of a line.

Only code reachable from `main` has to be in the subset. Other methods must still be well-formed class-file structures. The contents of the attributes that the JVM checks when it defines a class are checked in every method, field and class, reachable or not (JVMS 4.7): `ConstantValue`, `Exceptions`, `InnerClasses`, `EnclosingMethod`, `SourceFile`, `Signature`, `LineNumberTable`, `LocalVariableTable`, `LocalVariableTypeTable`, `Deprecated`, `Synthetic`, `NestHost`, `NestMembers`, `PermittedSubclasses`, `Record` and the length of `MethodParameters`. An attribute in a place or a class-file version where it has no meaning is ignored. The syntax of signatures and the contents of annotations are not checked. Dead code inside a reachable method is not compiled, but it is verified as in JVMS 4.10.1: it needs a stack map frame after a jump, a return, a switch or `athrow`, control must not run off the end of the code, and the types must match. An unsupported instruction there is not a refusal and ends the check of its block. `jsr`, `jsr_w` and `ret` are malformed input anywhere in a reachable method of a class file of version 51.0 or later (JVMS 4.9.1). [Older ones](#class-files-before-java-7) can have them, and there dead code is not verified, as in Java.

Differences from the JVM: [strings](#strings) are read and written as UTF-8 whatever the locale. [Stack traces](#stack-traces) leave out the methods of `java.base`. The memory for objects has no limit of its own, such as `-Xmx`.

### Class-file versions

`build` accepts the class files of Java 1.1 (45) to Java 17 (61.0), also in one program. Below version 56 the minor version has no meaning. From 56 on it must be 0 (JVMS 4.1), so classes with preview features are refused. The program behaves as in Java 17, whatever the versions are. These rules depend on the version of the class file:

- A static, default or private method of an interface, and a call of a static one, need version 52 (JVMS 4.6, 4.9.1).
- A nest counts from version 55 on and a record from version 60 on. In older classes these attributes mean nothing (JVMS 4.7).
- `ACC_STRICT` is allowed below version 61 and changes nothing, because every calculation is strict in Java 17 (JVMS 2.8).

Java 17 lets a class below version 53 set its own final fields in any of its methods. zjar refuses that in each version (`IllegalAccess`).

#### Class files before Java 7

Below version 51 the code can lack the types that the verifier needs where paths meet, and Java then infers them (JVMS 4.10.2). zjar always infers them there and does not read a `StackMapTable`. Where two paths have different classes, zjar keeps both of them, and the value fits where each of them does. Java takes the nearest common superclass and lets everything pass as an interface, which can fail later in the program. So zjar refuses such a class (`BadStack`) when one of the two does not implement the interface.

- **Subroutines**: old compilers wrote `finally` once and called it with `jsr`. zjar makes a copy of that code for each call, as if a newer `javac` had compiled it. The rules are those of Java: a call returns once, and an address is only stored and returned to. A subroutine that breaks them is refused with `UnsupportedOpcode`, and so is one that returns with the address of another one, which `javac` never wrote. When the copies do not fit in the 64 KB of a method, the method is refused in the same way.
- **Initializers**: `<clinit>` is static without the flag.
- **Flags**: before version 50 an interface need not have `ACC_ABSTRACT`. Before version 49 it can have `ACC_SUPER`, and an abstract method can be `synchronized` or `strictfp`.
- **Constants**: before version 49 there are none for classes. The compilers of that time wrote a method that calls `Class.forName` with a name that zjar does not know at build time, so class literals in such class files are refused ([[support#Class objects]]).

The tests are the [version fixtures](../fixtures/versions/) `java-3`, `java-5` and `java-6`, the refusals `old-*` in [fixtures/negative](../fixtures/negative/) and the unit tests in `src/bytecode.zig` and `src/classfile.zig`.

### Class path

A program can use the classes of other files: those that `Class-Path` in the manifest names, and those of `--class-path <list>`, with `:` between the files. In what follows, "in the JAR" means in one of them. `zjar build app.jar --class-path a.jar:b.jar` takes the classes in the order of `java -cp app.jar:a.jar:b.jar`: the first file that has a class wins, and what the manifest of a JAR names comes right after that JAR, also for the JARs of `--class-path` and of `Class-Path` itself. A file that comes a second time adds nothing. The executable needs none of the files.

| Item | Supported | Refused |
| --- | --- | --- |
| `Class-Path` | Relative URLs, from the directory of the JAR with symbolic links resolved: a JAR whatever its name, or a directory with `/` at the end; `.`, `..` and `%20`. As in Java, a file that is not there and a directory without `/` are ignored | URLs with a scheme, a host, a query or a fragment, `//` and wrong `%` escapes (`ClassPathUnsupported`) |
| `--class-path` | JARs and directories, with or without `/` | A file that is not there, which Java ignores; an empty name, which is the current directory for Java; `*` |
| A JAR on the class path | As the JAR of the program, without the need for a `Main-Class` | Signed JARs, because zjar checks no signatures (`SignedArchive`); a file that is not a JAR, which Java ignores |
| Sealed packages | A package in one file | A package of a sealed JAR (`Sealed` in any section of its manifest) with classes of another file in the program. Java throws a `SecurityException` (`SealedPackage`) |
| Size | 1000 files, 1 GiB in all | More (`ClassPathTooLong`) |

zjar reads from the other files the classes that the program can name: those in the class constants, the fields and the methods of a class that it has read. The rest of such a file may be damaged or of another version. All classes of the program's own JAR must be well formed and of a version from 51 to 61, as without a class path.

The packages of the JDK's own modules, such as `java.util` and `org.w3c.dom`, come from there only (`src/platform_packages.txt`). As in Java, a class of such a package in a file is never loaded.

`inspect` takes `--class-path` too. It lists the files after the first, and those of `Class-Path` that are not there. If `build` would refuse the class path, the report covers the JAR alone and says why in a note.

### JARs in a JAR

A JAR that Spring Boot packs has its classes in `BOOT-INF/classes/` and its libraries in `BOOT-INF/lib/`. Its `Main-Class` is a launcher, `org.springframework.boot.loader.JarLauncher` or `org.springframework.boot.loader.launch.JarLauncher`, which starts the class that `Start-Class` names. zjar does what the launcher does: the classes and the libraries come after the rest of the [class path](#class-path), in their order in the archive, and the program begins with `Start-Class`. The launcher itself is no part of the program, so it is not in stack traces, and an exception that leaves `main` is not in an `InvocationTargetException`. zjar reads only the classes that the program can name.

As with the launcher, a library in the JAR must not be compressed, `Class-Path` in its manifest has no meaning, and nothing is found in `BOOT-INF/classes/` if the archive has no entry for that directory. Refused are other launchers of Spring Boot, a JAR without `Start-Class`, one with `Multi-Release` or `Sealed` in its own manifest (`UnsupportedLayout`), and signed libraries (`SignedArchive`). To compile such a program, unpack it and name the libraries in `--class-path`.

JARs in a JAR without that launcher are [resources](#resources) and nothing else, as for `java -jar`. A JAR into which a tool has put the classes of all libraries needs nothing special.

The tests are a stage of [scripts/fixtures.sh](../scripts/fixtures.sh) with `fixtures/nested-jars`. Java runs the same files as a class path there. The launcher of Spring Boot is not part of the tests.

### Modules

`zjar build app.jar --module-path <list>` compiles a module and those that it needs, as `java --module-path app.jar:<list> --module <the module of app.jar>` runs them. The list has JARs, directories with JARs or with a directory for each module, and directories that are a module, with `:` between them. The main class is that of `--main-class` or else the one that the module names. Without `--module-path`, zjar ignores `module-info.class`, as `java -jar` does.

The modules of the program are found as in Java 17 (`java.lang.module`, JVMS 4.7.25):

- `requires` brings a module, and `requires static` does not. The modules of the JDK are known by name with what they require, export and use (`src/platform_modules.txt`).
- A module that provides a service which another one uses comes too ([Services](#services)).
- A JAR without a descriptor is an automatic module. It gets its name from `Automatic-Module-Name` or the file, exports all its packages, reads all other modules and brings the other automatic ones.
- In one directory no module may be there twice. Among the parts of the list the first one with a name wins.
- `Multi-Release` holds for the descriptor too.

A class can use the public classes of a package that its module reads and that is exported or opened to it (JVMS 5.4.4). Java throws an `IllegalAccessError` when it reaches any other use. zjar refuses the program (`IllegalAccess`).

`--class-path` can be combined with `--module-path`. Its classes belong to no module, and only automatic modules can use them. `Class-Path` and `Sealed` in the manifest of a module have no meaning, as in Java.

These are errors in the modules. Java does not start the program either, but for the one case that the table names:

| Error | Meaning |
| --- | --- |
| `BadModule` | A descriptor that contradicts itself or the files: a package that is not there, a name twice, no `java.base`, a class outside of a package, no valid name for an automatic module. Java accepts one class twice for the same service |
| `ModuleNotFound` | A module that another one requires, or one that exports a service to the module that uses it |
| `DuplicateModule`, `ModuleCycle`, `SplitPackage` | Two modules with one name in a directory, modules that require each other, one package in two modules of the program |

And these are refused, most of which Java can run:

- a module with a package of any module of the JDK, also one that the program does not have (`PlatformPackage`)
- the JAR of the program with the name of a module of the JDK, names that the Java language does not allow, descriptors with the attributes `ModuleHashes`, `ModuleTarget` or `ModuleResolution`, and a file on the module path that is no JAR (`UnsupportedModule`)
- a file on the module path that is not there, and signed JARs that the program needs (`SignedArchive`)

The message of a `ClassCastException` names the modules, as `class lib.Text is in module lib@2.0 of loader 'app'`, and a [stack trace](#stack-traces) does it for each method, as `at lib@2.0/lib.Text.run(Text.java:5)`. `inspect --module-path` lists the modules of the program in the order in which they were found.

[Resources](#resources) in a module are found by the classes of this module only, and by others if the package is open to them or if the directory is no package. A class outside of the modules, in a program that has some, stops the program when it looks for a resource. So does a class that finds a file in a module that is a directory.

Not supported: `Class.getModule`, `ModuleLayer` and Java's options `--add-modules`, `--add-exports`, `--add-opens`, `--add-reads`, `--patch-module` and `--limit-modules`.

The tests are in `fixtures/modules`: `cases.txt` has small modules for each of these rules, for which the output and the list of modules are the same as Java's, and there is a program with its own modules, an automatic one and a class path.

### Multi-release JARs

With `Multi-Release: true` in the main section of its manifest, a JAR can have classes for certain versions of Java in `META-INF/versions/<N>/`. zjar takes those that Java 17 takes: for each class the one with the highest `N` from 8 to 17, or else the one outside these directories. As in Java, `N` is written without zeros in front, `true` in any case and without a space after it. This holds for the program's own JAR and for each JAR on the [class path](#class-path).

`build` does not read the classes that Java 17 does not take, so they may be damaged or of another version. `inspect` counts them as `for other versions of Java`. Without the header, `META-INF/versions/9/a/B.class` is a class file stored under a wrong name.

### Resources

`Class.getResourceAsStream` finds the files on the [class path](#class-path) that are no class files. The name counts from the package of the class, or from the root if it starts with `/`, and an array is in the package of its elements. The first file on the class path that has the name wins, and [multi-release JARs](#multi-release-jars) give what they give to Java 17. If there is no file, the result is null, also for the classes of Java itself and for `int.class`, which Java looks up elsewhere.

If the program can call the method, `build` puts all these files into the executable, uncompressed. So the executable needs none of them later and does not see their changes. One file can have up to 64 MiB and all together 1 GiB (`EntryTooLarge`, `ClassPathTooLong`).

The streams do what those of Java 17 do, which depends on where the file comes from: from a JAR compressed, from a JAR as it is, or from a directory. That includes `skip` backwards, reading after `close` and the messages of exceptions. One thing differs: from 65,535 bytes on, Java's stream for a compressed file can give fewer bytes at a time than `read` asks for.

Where Java finds something that zjar does not have, the program stops with exit status 70 and a message on stderr, such as `zjar: cannot read the class file "com/example/Main.class" as a resource`. That happens for:

- names that end in `.class`, since Java also finds the class files of its own library
- a directory on the class path or in one, for which Java gives the list of its files
- a file of a module that is a directory, and any file for a class outside of the [modules](#modules)
- names with a character outside the basic plane, as an emoji, and, if a directory is on the class path, names with an empty part, `.` or `..`. For a name that still starts with `/`, such as `//top`, the result is null as in Java

With a directory on the class path, Java also finds `TEXT.TXT` for `text.txt` if the file system does. zjar compares names exactly. Java looks into its own modules first, and there are a few files that a program could ask for: `/META-INF/services/java.nio.file.spi.FileSystemProvider` and some of `jdk.javadoc`. zjar gives those of the class path, or null.

`ClassLoader.getResourceAsStream` and `getSystemResourceAsStream` find the same files. Their names count from the root and do not start with `/`.

`getResource` of both, and `getResources`, `getSystemResource` and `getSystemResources` of `ClassLoader`, give an [address](#addresses) of the file. `getResources` has one for each place on the class path that has the name, in their order. `openStream` and `openConnection` of it read the file that is part of the executable, and the length and the type are those of Java. Where the file was when the program was built says nothing about where the program runs, so what would name that place stops the program with exit status 70: the text and the path of the address, an address beside it, `toURI`, the JAR and its entry, the date, and the list of the header fields. The protocol is `jar` or `file` as in Java. Two such addresses are equal if they are of the same file.

The tests are in `fixtures/resources` and `scripts/fixtures.sh`.

### Class loaders

A program has all its classes from the start, so a class loader finds those classes, [resources](#resources) and [services](#services), and makes no new ones. There are the two loaders of Java, `app` for the classes of the program and `platform`, which has nothing here. `Class.getClassLoader`, `ClassLoader.getSystemClassLoader`, `getPlatformClassLoader`, `getParent`, `getName`, and `getContextClassLoader` and `setContextClassLoader` of `Thread` give them as Java 17 does. The class loader of a class that comes with Java is null. Java gives `platform` for the few that are not in `java.base`, such as those of `java.sql`, which zjar does not have.

A program can have subclasses of `ClassLoader`. They ask their parents, and may replace `getResourceAsStream`, `loadClass` and `findClass`, which `Class.forName` calls. What classes they can find is said in [reflection](#reflection). What makes or prepares classes, as `defineClass`, `resolveClass` and `findLoadedClass`, is refused (`UnresolvedMethod`), as are the packages, assertions and modules of a loader. `getResourceAsStream` of a program with [modules](#modules) stops the program, since Java looks into all of them. The tests are the library fixture `class-loaders`, `fixtures/resources` and `fixtures/services`, and the refusal `load-class`.

## Instructions

A unit test compares these lists with the table in `src/opcode.zig`. The instructions that are missing here are in [the support matrix](matrix.md#instructions).

### Milestone 1

| Opcode | Instruction | Note |
| --- | --- | --- |
| `0x00` | `nop` | |
| `0x02` | `iconst_m1` | |
| `0x03` | `iconst_0` | |
| `0x04` | `iconst_1` | |
| `0x05` | `iconst_2` | |
| `0x06` | `iconst_3` | |
| `0x07` | `iconst_4` | |
| `0x08` | `iconst_5` | |
| `0x10` | `bipush` | |
| `0x11` | `sipush` | |
| `0x12` | `ldc` | `int`, `float`, [string](#strings) and [class](#class-objects) constants, and those that are [found late](#bootstrap-methods) |
| `0x13` | `ldc_w` | as `ldc` |
| `0x15` | `iload` | |
| `0x1a` | `iload_0` | |
| `0x1b` | `iload_1` | |
| `0x1c` | `iload_2` | |
| `0x1d` | `iload_3` | |
| `0x36` | `istore` | |
| `0x3b` | `istore_0` | |
| `0x3c` | `istore_1` | |
| `0x3d` | `istore_2` | |
| `0x3e` | `istore_3` | |
| `0x60` | `iadd` | wraps |
| `0x64` | `isub` | wraps |
| `0x68` | `imul` | wraps |
| `0x74` | `ineg` | wraps |
| `0x78` | `ishl` | shift count masked with 31 |
| `0x7a` | `ishr` | shift count masked with 31 |
| `0x7c` | `iushr` | shift count masked with 31 |
| `0x7e` | `iand` | |
| `0x80` | `ior` | |
| `0x82` | `ixor` | |
| `0x84` | `iinc` | wraps |
| `0x99` | `ifeq` | |
| `0x9a` | `ifne` | |
| `0x9b` | `iflt` | |
| `0x9c` | `ifge` | |
| `0x9d` | `ifgt` | |
| `0x9e` | `ifle` | |
| `0x9f` | `if_icmpeq` | |
| `0xa0` | `if_icmpne` | |
| `0xa1` | `if_icmplt` | |
| `0xa2` | `if_icmpge` | |
| `0xa3` | `if_icmpgt` | |
| `0xa4` | `if_icmple` | |
| `0xa7` | `goto` | |
| `0xac` | `ireturn` | |
| `0xb1` | `return` | |
| `0xb2` | `getstatic` | see [Static fields](#static-fields-and-initialization). Of the library only [`System.out` and `System.err`](#printing) |
| `0xb6` | `invokevirtual` | see [Method calls](#method-calls) |
| `0xb8` | `invokestatic` | see "Static calls" above |
| `0xc8` | `goto_w` | |

### Added after milestone 1 (plan.md section 3.2)

| Opcode | Instruction | Note |
| --- | --- | --- |
| `0x57` | `pop` | |
| `0x58` | `pop2` | |
| `0x59` | `dup` | |
| `0x5a` | `dup_x1` | |
| `0x5b` | `dup_x2` | |
| `0x5c` | `dup2` | |
| `0x5d` | `dup2_x1` | |
| `0x5e` | `dup2_x2` | |
| `0x5f` | `swap` | |
| `0x91` | `i2b` | keeps the low 8 bits, sign-extended |
| `0x92` | `i2c` | keeps the low 16 bits, zero-extended |
| `0x93` | `i2s` | keeps the low 16 bits, sign-extended |
| `0xaa` | `tableswitch` | |
| `0xab` | `lookupswitch` | |
| `0xc4` | `wide` | with `iload`, `istore`, `lload`, `lstore`, `fload`, `fstore`, `dload`, `dstore`, `aload`, `astore` and `iinc` |
| `0x6c` | `idiv` | rounds toward zero; see [Division](#division) |
| `0x70` | `irem` | sign of the dividend; see [Division](#division) |
| `0x09` | `lconst_0` | |
| `0x0a` | `lconst_1` | |
| `0x14` | `ldc2_w` | `long` and `double` constants, and those that are [found late](#bootstrap-methods) |
| `0x16` | `lload` | |
| `0x1e` | `lload_0` | |
| `0x1f` | `lload_1` | |
| `0x20` | `lload_2` | |
| `0x21` | `lload_3` | |
| `0x37` | `lstore` | |
| `0x3f` | `lstore_0` | |
| `0x40` | `lstore_1` | |
| `0x41` | `lstore_2` | |
| `0x42` | `lstore_3` | |
| `0x61` | `ladd` | wraps |
| `0x65` | `lsub` | wraps |
| `0x69` | `lmul` | wraps |
| `0x6d` | `ldiv` | rounds toward zero; see [Division](#division) |
| `0x71` | `lrem` | sign of the dividend; see [Division](#division) |
| `0x75` | `lneg` | wraps |
| `0x79` | `lshl` | shift count masked with 63 |
| `0x7b` | `lshr` | shift count masked with 63 |
| `0x7d` | `lushr` | shift count masked with 63 |
| `0x7f` | `land` | |
| `0x81` | `lor` | |
| `0x83` | `lxor` | |
| `0x85` | `i2l` | |
| `0x88` | `l2i` | keeps the low 32 bits |
| `0x94` | `lcmp` | |
| `0xad` | `lreturn` | |
| `0x0e` | `dconst_0` | |
| `0x0f` | `dconst_1` | |
| `0x18` | `dload` | |
| `0x26` | `dload_0` | |
| `0x27` | `dload_1` | |
| `0x28` | `dload_2` | |
| `0x29` | `dload_3` | |
| `0x39` | `dstore` | |
| `0x47` | `dstore_0` | |
| `0x48` | `dstore_1` | |
| `0x49` | `dstore_2` | |
| `0x4a` | `dstore_3` | |
| `0x63` | `dadd` | IEEE 754, see [Floating point](#floating-point) |
| `0x67` | `dsub` | IEEE 754, see [Floating point](#floating-point) |
| `0x6b` | `dmul` | IEEE 754, see [Floating point](#floating-point) |
| `0x6f` | `ddiv` | IEEE 754, see [Floating point](#floating-point) |
| `0x73` | `drem` | exact, sign of the dividend; see [Floating point](#floating-point) |
| `0x77` | `dneg` | flips the sign, also of a zero |
| `0x87` | `i2d` | exact |
| `0x8a` | `l2d` | rounds to nearest, ties to even |
| `0x8e` | `d2i` | NaN gives 0, out of range gives the nearest limit |
| `0x8f` | `d2l` | NaN gives 0, out of range gives the nearest limit |
| `0x97` | `dcmpl` | -1 if an operand is NaN |
| `0x98` | `dcmpg` | 1 if an operand is NaN |
| `0xaf` | `dreturn` | |
| `0x0b` | `fconst_0` | |
| `0x0c` | `fconst_1` | |
| `0x0d` | `fconst_2` | |
| `0x17` | `fload` | |
| `0x22` | `fload_0` | |
| `0x23` | `fload_1` | |
| `0x24` | `fload_2` | |
| `0x25` | `fload_3` | |
| `0x38` | `fstore` | |
| `0x43` | `fstore_0` | |
| `0x44` | `fstore_1` | |
| `0x45` | `fstore_2` | |
| `0x46` | `fstore_3` | |
| `0x62` | `fadd` | IEEE 754, see [Floating point](#floating-point) |
| `0x66` | `fsub` | IEEE 754, see [Floating point](#floating-point) |
| `0x6a` | `fmul` | IEEE 754, see [Floating point](#floating-point) |
| `0x6e` | `fdiv` | IEEE 754, see [Floating point](#floating-point) |
| `0x72` | `frem` | exact, sign of the dividend; see [Floating point](#floating-point) |
| `0x76` | `fneg` | flips the sign, also of a zero |
| `0x86` | `i2f` | rounds to nearest, ties to even |
| `0x89` | `l2f` | rounds to nearest, ties to even, once |
| `0x8b` | `f2i` | NaN gives 0, out of range gives the nearest limit |
| `0x8c` | `f2l` | NaN gives 0, out of range gives the nearest limit |
| `0x8d` | `f2d` | exact |
| `0x90` | `d2f` | rounds to nearest, ties to even |
| `0x95` | `fcmpl` | -1 if an operand is NaN |
| `0x96` | `fcmpg` | 1 if an operand is NaN |
| `0xae` | `freturn` | |
| `0xb3` | `putstatic` | see [Static fields and initialization](#static-fields-and-initialization) |
| `0xb4` | `getfield` | see [Objects](#objects) |
| `0xb5` | `putfield` | see [Objects](#objects) |
| `0xb7` | `invokespecial` | constructors, see [Objects](#objects), and [private, superclass and interface methods](#method-calls) |
| `0xb9` | `invokeinterface` | see [Method calls](#method-calls) |
| `0xba` | `invokedynamic` | [`+` with a string](#text-of-values), [records](#records), [lambdas](#lambdas) and [any other bootstrap method](#bootstrap-methods) |
| `0xc0` | `checkcast` | see [Casts and instanceof](#casts-and-instanceof) |
| `0xc1` | `instanceof` | see [Casts and instanceof](#casts-and-instanceof) |
| `0xbb` | `new` | see [Objects](#objects); only for classes in the JAR and `java/lang/Object` |
| `0x01` | `aconst_null` | |
| `0x19` | `aload` | |
| `0x2a` | `aload_0` | |
| `0x2b` | `aload_1` | |
| `0x2c` | `aload_2` | |
| `0x2d` | `aload_3` | |
| `0x3a` | `astore` | |
| `0x4b` | `astore_0` | |
| `0x4c` | `astore_1` | |
| `0x4d` | `astore_2` | |
| `0x4e` | `astore_3` | |
| `0x2e` | `iaload` | see [Arrays](#arrays) |
| `0x2f` | `laload` | see [Arrays](#arrays) |
| `0x30` | `faload` | see [Arrays](#arrays) |
| `0x31` | `daload` | see [Arrays](#arrays) |
| `0x32` | `aaload` | see [Arrays](#arrays) |
| `0x33` | `baload` | see [Arrays](#arrays) |
| `0x34` | `caload` | see [Arrays](#arrays) |
| `0x35` | `saload` | see [Arrays](#arrays) |
| `0x4f` | `iastore` | see [Arrays](#arrays) |
| `0x50` | `lastore` | see [Arrays](#arrays) |
| `0x51` | `fastore` | see [Arrays](#arrays) |
| `0x52` | `dastore` | see [Arrays](#arrays) |
| `0x53` | `aastore` | see [Arrays](#arrays); the type of the value must be known to fit |
| `0x54` | `bastore` | see [Arrays](#arrays); keeps the low bit for a `boolean` |
| `0x55` | `castore` | see [Arrays](#arrays) |
| `0x56` | `sastore` | see [Arrays](#arrays) |
| `0xbc` | `newarray` | see [Arrays](#arrays) |
| `0xbd` | `anewarray` | see [Arrays](#arrays) |
| `0xc5` | `multianewarray` | see [Arrays](#arrays) |
| `0xbe` | `arraylength` | see [Arrays](#arrays) |
| `0xbf` | `athrow` | see [Exceptions](#exceptions) |
| `0xc2` | `monitorenter` | see [Monitors](#monitors) |
| `0xc3` | `monitorexit` | see [Monitors](#monitors) |
| `0xb0` | `areturn` | |
| `0xa5` | `if_acmpeq` | |
| `0xa6` | `if_acmpne` | |
| `0xc6` | `ifnull` | |
| `0xc7` | `ifnonnull` | |

The stack instructions work on `int`, `long`, `float`, `double` and references in every form of JVMS 6.5; separating the two slots of a `long` or a `double` is malformed input. A method that returns `byte`, `char`, `short` or `boolean` narrows its result, as `ireturn` does in JVMS 6.5.

### Floating point

`double` and `float` work in locals, arguments, results and constants, with addition, subtraction, multiplication, division, remainder, negation, all six comparisons and the conversions between them and from and to `int` and `long`. `print` and `println` print both. Fields and arrays can hold both.

`ddiv` and `fdiv` never throw in Java. Dividing by zero gives an infinity or NaN, so they need no zero-divisor check, unlike [integer division](#division). The operations become LLVM `fadd`, `fsub`, `fmul`, `fdiv` and `fneg` without fast-math flags, so a product is rounded before it is added to something. Subnormal results, the sign of a zero and NaN are the same as in Java in both optimization modes. A `float` operation is computed in single precision and rounded once, never in double precision.

`drem` and `frem` follow JVMS 6.5: the quotient is rounded toward zero, the result is exact and it has the sign of the dividend, also when it is zero. This is C `fmod`, not the IEEE 754 remainder of `Math.IEEEremainder`. An infinite dividend, a zero divisor or a NaN operand gives NaN, never an exception; an infinite divisor returns a finite dividend unchanged. They become LLVM `frem`: a call of `fmod` or `fmodf`, from Zig's runtime at `--opt none` and libSystem at `--opt speed`, or at `--opt speed` inline code when LLVM knows that the divisor is a power of two. The tests are [the double](../fixtures/doubles/remainder/src/com/example/Main.java) and [the float](../fixtures/floats/remainder/src/com/example/Main.java) fixture.

A comparison with NaN is false except `!=`. `dcmpl` and `dcmpg` differ only there, as do `fcmpl` and `fcmpg`, and each becomes a pair of LLVM comparisons of which one accepts an unordered pair. `-0.0` equals `0.0`; dividing by them gives infinities of different signs.

`d2i`, `d2l`, `f2i` and `f2l` saturate through `llvm.fptosi.sat`. Plain `fptosi` has no defined result for NaN or a value out of range. `l2f` is one LLVM `sitofp`, so the `long` is rounded once and not through a `double`. `d2f` is `fptrunc` and `f2d` is `fpext`. A `float` constant reaches LLVM as its 32 bits.

`println`, `String.valueOf` and `+` write what `Double.toString` and `Float.toString` of Java 17 return. That is not always the shortest decimal that reads back as the same value: `1.0E23` prints `9.999999999999999E22`, and 2^-44 prints `5.6843418860808015E-14`, one digit more than needed. Java 19 changed this ([JDK-4511638](https://bugs.openjdk.org/browse/JDK-4511638)), so a newer JVM prints other digits for some values. [src/runtime.c](../src/runtime.c) generates the digits with exact integers and repeats the points where Java 17's `int` and `long` arithmetic overflows. The tests are [the double](../fixtures/doubles/println/src/com/example/Main.java) and [the float](../fixtures/floats/println/src/com/example/Main.java) fixture.

Which NaN an operation produces is not specified here. No supported instruction can tell one from another.

### Static fields and initialization

Static fields of the eight primitive types, of [`String`](#strings), of [classes in the JAR](#objects), of the [wrapper classes](#wrapper-classes) and of [arrays](#arrays) of all of these work, also `volatile` ones: no [thread](#threads) sees a write late. A field of another type, as `Process`, is refused (`UnsupportedField`).

- A field is resolved as in JVMS 5.4.3.2: in the named class, then in its interfaces, then in its superclass. Access is checked as for methods (JVMS 5.4.4). A field that is not there is `UnresolvedField`, one that zjar does not have in a class of the JDK is `UnsupportedField`, and an instance field is malformed input (`BadFieldRef`).
- `putstatic` narrows a value for a `byte`, `char`, `short` or `boolean` field. Only the initializer of its own class can set a `final` field (JVMS 6.5).
- A `ConstantValue` attribute gives the first value, a number narrowed in the same way or a string, also of a field that is not `final`. Every other field starts as zero or null.

A class is initialized when `new` first makes an object of it, when `getstatic`, `putstatic` or `invokestatic` first uses a member that it declares, and the class with the entry point before `main` (JVMS 5.5). Reading a member through a subclass does not initialize the subclass, and constants that `javac` copied into the code initialize nothing. The superclass comes first, then the interfaces that declare a method which is neither abstract nor static, then `<clinit>`. Other interfaces wait until one of their own fields is used. While a class is being initialized, code that its initializer reaches sees it as it is, and another [thread](#threads) waits.

The native program keeps one mark for each class that has something to run. zjar leaves the check out where the class must have started already: in its own methods and in those of its subclasses.

An exception that leaves an initializer becomes the cause of an `ExceptionInInitializerError`. An `Error` leaves it as it is. A [handler](#exceptions) can catch either. The class can never be used after that: each later use throws a `NoClassDefFoundError` that names the class and the first exception, also in the methods of objects that the failed initializer has made. A class whose superclass failed gets the same treatment. Uncaught, the program prints what `java -jar` prints:

```text
Exception in thread "main" java.lang.ExceptionInInitializerError
Caused by: java.lang.ArithmeticException: / by zero
```

The tests are [the static fixtures](../fixtures/statics/) and two of the [failing programs](../fixtures/throws/).

### Arrays

Arrays of the eight primitive types, of the classes and interfaces in the JAR, of `java/lang/String`, of the [wrapper classes](#wrapper-classes) and of `java/lang/Object` work, with up to 255 dimensions: in locals, arguments, results and fields, with `null`, `==` and `!=`. An array of another class is refused (`UnsupportedType`), as `new Runtime[1][2]`. An array has the [methods of `Object`](#methods-of-object).

- `newarray` fills the array with zeros and `anewarray` with null. A negative size throws `NegativeArraySizeException`. `multianewarray` checks all of its sizes before it makes an array, so `new int[0][-1]` throws too.
- A load, a store and `arraylength` check for null first, then the index (JVMS 6.5). They throw `NullPointerException` and `ArrayIndexOutOfBoundsException`.
- A store keeps the low bits that fit the element, for a `boolean` the lowest bit. A load extends them again, for a `char` with zeros and for the others with the sign.
- A `Square[]` is a `Shape[]` and an `Object[]` too, but holds only objects of `Square` and its subclasses. A store of another object throws `ArrayStoreException` with its class. The check comes after the one of the index, and null always passes.
- `clone()` makes a new array of the same type with the same elements. The arrays or objects in it are not copied.
- `anewarray` and `multianewarray` do not initialize the class. A class that is not accessible is malformed input (`IllegalAccess`).
- Where a frame calls two different array types an `Object`, the reference can still be stored and compared.

A [handler](#exceptions) can catch these exceptions. If none does, the native program prints the first line of the JVM's report on stderr and exits with status 1. A `NullPointerException` has the message of Java 17, which names what was null:

```text
Exception in thread "main" java.lang.NullPointerException: Cannot load from int array because "<parameter2>" is null
```

The array can be an element of another one, `"rows[1]"`. The name of a local variable is there when the class was compiled with `-g`, as in Java. zjar writes these messages when it compiles, so a method that needs more than 4 MiB of them, or one with array accesses nested 1000 deep, is refused (`MethodTooLarge`).

An array is freed when the last reference to it goes away, and the arrays in it that nothing else refers to go with it. Each local, stack slot, static field and element that holds a reference counts, and there is no garbage collector. An array of a primitive type can be in no cycle. An array of objects can, as an object can with its fields, and is checked [with them](#objects). An `Object[]` could hold itself, so a program that can put one in itself late is refused. The program cannot see when an array is freed. A program built with `--opt none` also checks the counts: when `main` returns it prints a line for each array that no static field leads to and that was not freed, `zjar: leaked [I, count 1`. Such a line is a defect in zjar. The tests compare stderr with the JVM's, so it fails them.

Memory is a difference from the JVM. Java stops with `OutOfMemoryError` at the limit of its heap, and HotSpot never makes an array of more than `Integer.MAX_VALUE - 2` elements. The native program has neither limit. It prints `java.lang.OutOfMemoryError: Java heap space` and exits with status 1 when the system refuses the memory.

The tests are [the array fixtures](../fixtures/arrays/), [the object fixture](../fixtures/objects/) `object-arrays`, the array programs among the [failing ones](../fixtures/throws/) and [the control of the leak report](../fixtures/runtime/leaks.c).

### Objects

`new` makes objects of the classes in the JAR and of `java/lang/Object`, their constructors run, and `getfield` and `putfield` use their fields. The fields can have the eight primitive types, the classes and interfaces in the JAR, `Object`, [`String`](#strings) and [arrays](#arrays) of them.

- The verifier follows an object from `new` to the end of its constructor (JVMS 4.10.1.4, 4.10.1.9). Before that it cannot be read, stored or passed. A constructor must call another one of its class or its superclass on every path that returns. Before that call it can only set fields that its own class declares.
- An instance field is resolved and its access checked like a [static](#static-fields-and-initialization) one (JVMS 5.4.3.2, 5.4.4), with the rule for `protected` members of another package (JVMS 4.10.1.8). Only a constructor of its own class can set a `final` field. A constructor must be declared in the class that the instruction names (JVMS 6.5).
- Fields start as zero or null. `putfield` narrows a value for a `byte`, `char`, `short` or `boolean` field.
- `getfield` and `putfield` of null throw a `NullPointerException` with the message of Java 17, `Cannot read field "left" because "<local1>.top" is null`.
- An interface or an abstract class cannot be made. Java throws `InstantiationError` when it runs such a `new`, which `javac` never writes; here it is malformed input (`AbstractClass`).

These are refused:

- Some [method calls](#method-calls), see there.
- Objects of JDK classes that zjar does not have. `javac` writes a call of [`Objects.requireNonNull`](#math-and-objects) for `outer.new Inner()` and for a constant instance field, and that works.
- A value that is not known to implement an interface, where one is needed. The JVM's verifier accepts any object there and checks it later or not at all; here it is `UnsupportedType`.
- A reachable class whose objects could form a cycle, see below.

An object has a header of 16 bytes, its type and its count. The fields of the superclass follow, then those of the class in the order of the class file, each aligned to its size.

Objects are counted and freed [like arrays](#arrays), and what an object holds goes with it. A cycle of objects would never be freed. zjar finds the objects that can form one when it compiles, from what the code [writes to their fields](#what-a-field-can-hold) and to the elements of arrays. If such a chain of fields and elements returns to its start, the program is refused, as the [adopted policy](arc-weak-policy.md) says:

```text
unsupported input: PossibleCycle through com/example/Main$Node.next:Lcom/example/Main$Node;
```

This concerns lists and trees whose links change later, whether or not they ever form a cycle. The [ownership file](#ownership-file) answers it.

##### What a field can hold

A field of type `Object` can hold any object, but mostly the program puts only a few in it. zjar follows each object from the instruction that makes it through variables, arguments, results, fields and arrays, over the whole program. A field counts as holding only the objects that can get there. So these need no ownership file:

- a list of strings that keeps them in an `Object[]`
- a list of lists of numbers, if one `new` makes the outer list and another one the inner ones
- two nodes from two `new` instructions, of which the first refers to the second

The objects of one `new` instruction are not told apart, unless its method was called for different objects: the array of each list is another one. That is why the nodes of a list, made in a loop, can refer to each other. Those that a static method of the library makes, as `List.of`, are told apart by the place of the call, as if it were a `new`. All that the library makes for an object is told apart by the place where the program made that object, so the table of one `HashSet` is not the one of another. The order in which the program does things does not count either, nor do conditions, except that a cast lets only fitting objects pass. A copy that `clone` makes of an array counts as the array itself. Exceptions of one class are one object. In a program with very many objects and methods, all objects of a class count as one.

##### Fields that are set once

A chain does not count when every field and element in it is only set before anything but the code that makes the object or array knows it. An object must be known before another one can refer to it. So in a circle each object would have got its field before the one that refers to it did, and that cannot go round. For this reason these need no ownership file:

- immutable lists and trees, inner classes with their outer object and most [records](#records)
- a list whose nodes get their neighbour before the list gets them: `node.next = top; top = node;`
- an array with all its elements, `{a, b}`, or one that a method fills before it returns it, and the array of a call such as `Objects.hash(a, b)`

The objects are those that a method makes itself, and in a constructor also `this`. zjar follows them through the stack, the local variables and all paths of the method. `final` does not matter: zjar looks at all reachable code that writes the field.

Others know an object when it is stored in a field, a static field or an array, passed as an argument, or thrown. Calling a method on it, or its constructor, does so if the method does, or any method that overrides it. After that, each field that is written counts as one that changes. So does a field whose value may be the object itself, a field of an object that may be another one on some path, and one that a method writes in `this`, even if only a constructor calls it. The same goes for the elements of an array. Writing the constant `null` never counts, so `node.next = null` and `items[--size] = null` need no answer. A late store, or one with `System.arraycopy`, counts for all arrays that can [get there](#what-a-field-can-hold), unless it is within one array that only the method knows. Sorting an array only moves what it has. In a method with a very large number of instructions and local variables, every write counts as late.

#### Ownership file

`--ownership <file>` names a text file with one declaration on each line. Empty lines and lines that start with `#` are skipped.

```text
com/example/Tree.parent:Lcom/example/Tree; weak
acyclic com/example/Tree
acyclic [Ljava/lang/Object;
```

- **`weak`** says that a field does not keep its object. It names the class that declares the field, the field and its descriptor, as the `PossibleCycle` message does. It must be an instance field with a reference.
- **`acyclic`** says that no object of a class, its subclasses or the classes that implement an interface is ever part of a cycle. For the type of an array, it says so of the arrays that can be assigned to it. `java/lang/Object` alone is not accepted.

A program needs enough declarations that no possible cycle is left. A list whose nodes have only a `next` that changes needs one `acyclic`. With a `previous` too, that one has to be weak first: the two together are a cycle, and `acyclic` alone would be wrong. A declaration that does not fit the JAR is malformed input: `BadDeclaration`, `NoSuchClass`, `NoSuchField`, `StaticField` or `PrimitiveField`, with the line.

A wrong declaration shows when the program runs:

- A weak field whose object was freed stops the program when it is read, with exit status 70 and a message on stderr, at every `--opt`. Java would still have the object, so no value would be right, not even `null`. A field that the program itself set to `null` reads as `null`.

  ```text
  zjar: com/example/Tree.parent:Lcom/example/Tree; is weak in the ownership file, but is read after its object was freed
  ```

- Objects in a cycle that was declared not to exist are never freed. With `--opt none` they are reported at exit. So are [exceptions that hold each other](#exceptions), for which zjar itself declares this.

An object in a weak field gives its own references back when it is freed, but its memory stays until no weak field holds it. A program that uses a weak field needs 8 more bytes for each object, and other programs need none. Objects are freed one after the other, so a long list does not need a deep stack.

The tests are the object fixtures `weak-fields`, `acyclic`, `set-once` and `set-early`, the refusals `late-field`, `late-loop`, `late-argument`, `late-copy`, `array-cycle-record` and `suppressed-cycle-once`, [the wrong declarations](../fixtures/ownership/) and [a control of the memory](../fixtures/runtime/weak.c).

### Method calls

`invokevirtual` and `invokeinterface` call the methods of the classes and interfaces in the JAR, and `invokespecial` their private methods and those of a superclass or an interface.

- The method is looked up in the named class and its superclasses, then in their interfaces, and its access is checked (JVMS 5.4.3.3, 5.4.3.4, 5.4.4). An instruction that names an interface where the constant says class, or the other way round, is malformed input (`BadMethodRef`). A `protected` method of a superclass in another package needs an object of the calling class (JVMS 4.10.1.8). A static method is malformed input (`BadMethodRef`), and so is a class that overrides a `final` method (`OverriddenFinalMethod`, JVMS 4.10).
- `invokevirtual` runs the method that the class of the object selects (JVMS 5.4.6). A private method is never overridden. A method without `public` or `protected` is overridden only in its own package, or by a method that overrides one which does (JVMS 5.4.5).
- A method of an interface is selected in the class of the object and its superclasses first. If none of them has it, the default method of the most specific interface runs.
- `invokespecial` runs the resolved method for every object. For a superclass, the search starts at the direct superclass, also when the instruction names one above it (JVMS 6.5). `Interface.super.method()` can name only an interface that the class itself lists (JVMS 4.10.1.9).
- A static method of an interface is called with `invokestatic` and initializes the interface.
- The object comes before the arguments, and all of them are evaluated before a null object throws a `NullPointerException` with the message of Java 17, `Cannot invoke "com.example.Shape.area(int)" because "<local1>" is null`.

All classes are known when zjar compiles. It collects the classes that reachable code makes objects of, and the methods that these can select at each call. If that is one method, the call is direct. If they are two, the program compares the one in the table behind the type of the object with the first and calls either directly, so LLVM can make both a part of the caller. Otherwise the call goes through the table. No method runs that is not compiled, so a method that only an object which is never made would select is neither verified nor refused.

These are refused:

- An interface call for a value that is not known to implement the interface (`UnsupportedType`). The JVM's verifier accepts any object there and throws `IncompatibleClassChangeError` when it runs the call.
- Methods of JDK classes that this page does not name, and [some of `java/lang/Object`](#methods-of-object) (`UnsupportedInvoke`).
- A call that names an exception class of the program and finds only a default method of an interface of the program (`UnsupportedInvoke`): `Throwable` could have a method that zjar does not know, and Java would call that one. A call that names the interface works.
- A call that could select a method that is `abstract`, `native` or less visible than the one in the interface, or that finds two default methods of which neither is more specific (`MissingCode`). Java throws an error when it runs such a call.

The tests are [the object fixtures](../fixtures/objects/) `calls`, `special-calls`, `interfaces`, `interface-rules` and `two-versions`, and [the failing programs](../fixtures/throws/) `null-call*` and `null-interface-call`.

#### Methods of Object

`equals`, `hashCode` and `toString` of `java/lang/Object` are there. A class can override them and call them with `super`, and they can be called on every value: an object, an array, a string, an exception, or one whose type is an interface. An interface finds them after its own methods (JVMS 5.4.3.4), and an object runs the one of its class or `Object` even when an interface has a default method with the same name (JVMS 5.4.6).

`hashCode` of `Object` comes from the address of the object, which never changes. As in Java, the number is another one in each run and never negative, and `toString` has it in hexadecimal after the name of the class: `com.example.Main@1b2c3d4`. A program must not depend on it, or on two objects having different ones.

`getClass` returns a [class object](#class-objects). `notify`, `notifyAll` and `wait` are described with the [monitors](#monitors). A call of `finalize` is refused (`UnsupportedInvoke`), and nothing calls one that a class declares. Java does not promise that either.

`clone` makes an object of the same class whose fields have the same values, without a constructor. An object whose class does not implement `Cloneable` throws a `CloneNotSupportedException` with the name of the class. A constant of an [enum](#enums) and a [thread](#threads) throw one without a message, also when they are `Cloneable`. A [weak field](#ownership-file) is weak in the copy too. The compiler takes a copy for the object itself when it looks for [cycles](#objects), so an object with a field that can get its copy needs an answer.

The tests are the fixtures [`object-methods`](../fixtures/objects/object-methods/src/com/example/Main.java), [`interface-object-method`](../fixtures/objects/interface-object-method/src/com/example/Main.java) and [`strings/objects`](../fixtures/strings/objects/src/com/example/Main.java), for `clone` [`objects/clone`](../fixtures/objects/clone/src/com/example/Main.java), [`collections/clone`](../fixtures/collections/clone/src/com/example/Main.java) and [`objects/clone-weak`](../fixtures/objects/clone-weak/src/com/example/Main.java), and the refusal `clone-cycle`.

The tests are [the object fixtures](../fixtures/objects/), the `null-field` programs among the [failing ones](../fixtures/throws/) and the refusals in [fixtures/negative](../fixtures/negative/).

### Enums

An `enum` is a class below `java/lang/Enum` with a static field for each constant, and works like other classes: with fields, constructors, interfaces, methods, and constants that have a body. `values()` and a `switch` on a constant are bytecode that `javac` writes.

- `name`, `ordinal`, `toString`, `equals`, `hashCode` and `compareTo` of `java/lang/Enum` are there. `compareTo` throws a `ClassCastException` for a constant of another `enum`, as in Java.
- `valueOf` and `getDeclaringClass` are there, with the exceptions and messages of Java 17. As in Java, `valueOf` finds no constants while the initializer of the `enum` still runs. `EnumMap` and `EnumSet` are not there.
- `Enum` implements `Constable`, `Comparable` and `Serializable`. `describeConstable` of a constant [ends the program](#types-of-methods).
- An `enum` with a field that can hold one of its own constants can form a [cycle](#objects), unless the field is [set once](#fields-that-are-set-once).

The tests are the fixtures [`enums`](../fixtures/objects/enums/src/com/example/Main.java), [`enum-names`](../fixtures/objects/enum-names/src/com/example/Main.java) and [`arrays/clone`](../fixtures/arrays/clone/src/com/example/Main.java), the program [`enum-name`](../fixtures/throws/enum-name/src/com/example/Main.java), and the refusals `array-clone-*` and `array-method` in [fixtures/negative](../fixtures/negative/).

### Records

A record is a final class whose superclass is `java/lang/Record` (JVMS 4.7.30). `javac` writes its fields, constructor and accessors as in other classes. In `equals`, `hashCode` and `toString`, unless the program has its own, it writes an `invokedynamic` of `java/lang/runtime/ObjectMethods.bootstrap` (JVMS 6.5, `invokedynamic`; 4.7.23). The JVM makes the code for it while the program runs. zjar writes a class with that code when it compiles the program, and the instruction becomes a call of a static method there.

The results are those of Java 17:

- `equals` compares the last component first. Primitive values are compared with `==`, except `float` and `double`, for which `compare` decides: NaN equals NaN, and 0.0 does not equal -0.0. Objects are compared with `Objects.equals`.
- `hashCode` starts with 0, and each component from first to last makes it 31 times what it was plus the hash code of the component. The specification leaves this open. Java 17 does it.
- `toString` is the simple name of the class and each component with its name, as `Point[x=1, y=2]`.
- `Class.isRecord` is true for a final class with this superclass and a `Record` attribute.

Its fields are [set once](#fields-that-are-set-once), so a record can hold records of the same type without an ownership file. Only an array, or a field of another class that changes, can close a circle through it.

The instruction is refused (`UnsupportedOpcode`) when its arguments are not what `javac` writes: when a component is not read from a field of the record, or its name has a `%` or one of the characters U+0001 and U+0002. `getRecordComponents` is part of [reflection](#reflection).

The tests are `fixtures/objects/records`, `fixtures/objects/record-attributes`, `fixtures/negative/record-getter` and the unit tests in `src/dynamic.zig`.

### Lambdas

`javac` writes a lambda or a method reference as an `invokedynamic` of `java/lang/invoke/LambdaMetafactory` (JVMS 6.5, `invokedynamic`; 4.7.23), and the code of a lambda as a private method of the class around it. The JVM makes a class with the interface while the program runs. zjar writes that class when it compiles: a constructor and a field for each value that the lambda captures, and the method of the interface, which calls the one with the code. It does not run bootstrap methods.

- `metafactory` and `altMetafactory` are there, with more interfaces and bridge methods. The method can be static, of an object, of an interface, a constructor or a private method of the same class (JVMS 4.4.8, reference kinds 5 to 9).
- Arguments and results are converted as `LambdaMetafactory` specifies it: a primitive type to a wider one, into an object and out of it, and a cast to the type that the source gives. zjar refuses the types that Java refuses (`UnsupportedOpcode`), and also those for which Java makes a class that it can not run, as a `Boolean` that becomes a `long`.
- A lambda that captures nothing is one object, made when the instruction first runs. Any other is a new object each time, counted [like others](#objects). Instructions of a class that share one constant share the class and that object. The specification leaves the identity of these objects open (JLS 15.27.4).
- `getName` gives `com.example.Main$$Lambda.0`, with the number of the constant's class in `Main`, where Java puts other numbers that can change with each run. `isSynthetic` is true and `getCanonicalName` null. An error in the code of such a class names it, as `com/example/Main$$Lambda.0.apply`.
- A `NullPointerException` for the object of `object::method` has no message where Java gives none.
- A lambda can be `Serializable`, but a [stream of objects](#streams-of-objects) stops the program at one.
- A method reference to a method that zjar does not have is refused (`UnsupportedInvoke`), as `Integer::decode`.

These interfaces are there with all their methods: the 43 of `java/util/function`, `Runnable` and `java/util/Comparator`, and [`Collections.reverseOrder`](#collections). The JAR can have others.

A lambda in a field can hold the object that has the field, when it uses `this` or a variable that leads there. That is a possible cycle, refused as `PossibleCycle` unless the [fields are set once](#fields-that-are-set-once) or the [ownership file](#ownership-file) answers it. The classes of lambdas have no names there, so the answer is a `weak` field of the JAR or, when no object of that interface ever leads back to itself, a line as `acyclic java/lang/Runnable`.

The tests are [the lambda fixtures](../fixtures/lambdas/), the refusals `lambda*`, `comparator-cycle` and `function-cycle` in [fixtures/negative](../fixtures/negative/) and the unit tests in `src/dynamic.zig`. `conversions` has 506 combinations of types that together have each pair that Java takes.

### Class objects

`Main.class`, `int[].class`, `int.class` (which is the field `Integer.TYPE`) and `getClass` give the object of `java/lang/Class` (JVMS 4.4.1, 5.1 and 6.5, `ldc`). There is one for each class, array type and primitive type, so `==` compares them. The compiler writes them into the program as constants, only those that the program can get, and they are never freed. Loading one does not initialize its class (JVMS 5.5).

- The names are there: `getName`, `getSimpleName`, `getTypeName`, `getCanonicalName`, `getPackageName` and `toString`. So are `getSuperclass`, `getComponentType`, `componentType`, `isInterface`, `isArray`, `isPrimitive`, `isEnum`, `isAnnotation`, `isSynthetic`, `isMemberClass`, `isLocalClass`, `isAnonymousClass` and [`isRecord`](#records). What Java reads from the attributes `InnerClasses` and `EnclosingMethod` (JVMS 4.7.6 and 4.7.7) comes from there too.
- `isInstance`, `cast` and `getEnumConstants` work as in Java. `getEnumConstants` initializes the class.
- `isAssignableFrom`, `asSubclass`, `getInterfaces`, `getDeclaringClass`, `getEnclosingClass` and `getModifiers` do too, with `java.lang.reflect.Modifier`. The outer class need not be in the JAR: then the two that would give it throw the `NoClassDefFoundError` of Java. The classes of Java have the interfaces of Java, but `ConstantDesc` of `java.lang.constant` is missing from `String`, `Integer`, `Long`, `Float` and `Double`.
- `getResource` and `getResourceAsStream` find [resources](#resources), and `getClassLoader` gives one of the two [class loaders](#class-loaders).
- `desiredAssertionStatus` is always false, so `assert` is compiled and does nothing, as in Java without `-ea`.
- A class that zjar does not have is refused (`UnsupportedType`).
- `forName`, `newInstance` and what finds members, annotations, generic types, the classes inside a class and those that a sealed one permits are described in [reflection](#reflection).
- `descriptorString` is there, and `isHidden`, which is always false.
- `getPackage` gives a `Package` with its name, the texts of its section in the manifest (`Implementation-Version` and the others), `isCompatibleWith`, `isSealed()` and the annotations of its `package-info`. `Package.getPackage`, `Package.getPackages`, `isSealed(URL)` and the methods of `ClassLoader` for packages are refused: a program has only the classes that it uses, so the lists would be too short.
- Other methods are refused (`UnsupportedInvoke`), as `getModule` and those for annotated types.

Two things differ from Java for class files that `javac` does not write. The names of a class do not need its outer class in the JAR, where Java throws a `NoClassDefFoundError`. No method checks that the outer class lists the inner one, where Java throws an `IncompatibleClassChangeError`.

The tests are the fixtures [`classes`](../fixtures/objects/classes/src/com/example/Main.java) and [`class-attributes`](../fixtures/objects/class-attributes/Gen.java), `library/class-links`, which asks `isAssignableFrom` for each pair of 53 classes, and the refusals `class-*` in [fixtures/negative](../fixtures/negative/).

### Reflection

A native program has only the code that zjar compiled into it, so reflection finds the classes and members that were known then ([plan.md](../plan.md), section 3.6). A program that asks for something else, which Java would find, stops with exit status 70 and a line that says what is missing. It never gets a wrong answer:

```text
zjar: not supported: Class.forName of com.example.Plugin, because the program has the name in no string and no file of --reflect has it
```

**Members.** `getFields`, `getField`, `getDeclaredFields`, `getDeclaredField`, the same four for methods and for constructors, and `getRecordComponents` give the objects of `java.lang.reflect`. All members of the classes of the program are there without a declaration, in the order of the class file, with names, modifiers, types, declared exceptions, `toString` and, from the attribute `MethodParameters`, names of parameters. Java promises no order, and HotSpot can have another one.

- `Method.invoke`, `Constructor.newInstance`, `Class.newInstance` and the methods of `Field` that read and write do what they do in Java: they unpack and widen the arguments, look for the method that overrides, initialize the class, check who calls (JLS 6.6) and pack what a method throws in an `InvocationTargetException`. The messages of the exceptions are those of Java 17. `setAccessible`, `trySetAccessible` and `canAccess` work.
- A final field of an object can be written after `setAccessible`, as in Java. Code that has read it before can go on with the old value.
- A class of Java has a member here only if zjar has it, and it can be used only if the program has its name in a string and names the classes of its parameters, as `getMethod("substring", int.class)` does. Of `Object`, `Record`, `Comparable`, `Iterable`, `Runnable`, `Callable`, the common functions of `java/util/function` and a few others all public members are listed. For the other classes of Java the methods that return all of them stop the program, and so does one that zjar does not have.
- What `Field.set`, `Method.invoke`, `newInstance` and a proxy give to a field, a method or a handler counts for the search for [cycles](#objects), as if each could get what any of them gives. So `list.getClass().getMethod("add", Object.class)` can need `acyclic java/util/ArrayList` in the [ownership file](#ownership-file). The tests are `fixtures/negative/field-cycle` and `fixtures/reflect/members`.
- In a program with [modules](#modules) a class can use the members of its own module and of the classes of Java. Those of another module stop the program.

**Names.** `Class.forName` and `loadClass` find a class or an array whose name is a string constant of the program, wherever the string is. `com.example.Main$Inner` and `[Lcom.example.Main;` are such names. Names that the program puts together or reads need a file with the names of the classes, for `zjar build --reflect <file>` and `inspect`:

```text
# Lines that start with # and empty lines are skipped.
com.example.Plugin
[Lcom.example.Plugin;
com.example.plugins.*
```

The last line stands for all classes of that package, without those of the packages below. A line that is no name, or that names no class, is an error with its number. The classes can be in the other files of the [class path](#class-path): a string or a line of the file is enough to make them part of the program. A name that no class has throws the `ClassNotFoundException` of Java. The second parameter of `forName` decides whether the class is initialized.

**Annotations.** `getAnnotation`, `getAnnotations`, `getAnnotationsByType`, `isAnnotationPresent` and the same for declared ones work for classes, members, parameters and components of records, with `@Inherited`, containers of `@Repeatable` and default values. So do `getParameterAnnotations` and `getDefaultValue`. An annotation has the `equals`, `hashCode` and `toString` of Java 17. One whose class is not in the program is left out, as in Java.

- Each call gives new objects, which are equal to those of the call before. Java keeps them.
- The annotations of the classes of Java and of their members are not known, except those of annotation types. To ask for them stops the program, and so does asking for those of a type parameter.

**Generic types.** `getTypeParameters`, `getGenericSuperclass`, `getGenericInterfaces`, `getGenericType`, `getGenericReturnType`, `getGenericParameterTypes`, `getGenericExceptionTypes` and `toGenericString` read the attribute `Signature` (JVMS 4.7.9.1) when they are called, with `ParameterizedType`, `TypeVariable`, `WildcardType` and `GenericArrayType`. One that is wrong throws a `GenericSignatureFormatError`. The public classes of Java that zjar has give those of Java.

**Classes in classes.** `getClasses`, `getDeclaredClasses`, `getEnclosingMethod`, `getEnclosingConstructor`, `isSealed` and `getPermittedSubclasses` are there for the classes of the program.

**Proxies.** `Proxy.newProxyInstance` makes an object for one interface of the program, for a list that some method writes as an array of class literals, and for the list of interfaces that a class of the program implements. Another list stops the program, and so does one without interfaces. The numbers in the names of the classes can differ from those of Java. `InvocationHandler.invokeDefault` calls default methods (`reflect/defaults`). `getProxyClass` is missing.

**Arrays.** `java.lang.reflect.Array` has all its methods. `newInstance` makes an array of a type that the program has somewhere, or of one that has fewer dimensions. Another one stops the program.

Annotated types (`getAnnotatedType` and the others) are missing, so zjar refuses to build a program that calls them. `defineClass` cannot be there, since it makes classes out of bytes while the program runs.

`ClassValue` keeps a value for each class (`library/class-values`).

A program that never names these methods has no tables for them. The tests are `fixtures/reflect` and `fixtures/plugins`, whose plugins are in other files.

### Types of methods

`MethodType` of `java.lang.invoke` has all methods of Java 17, with the messages of their exceptions. As in Java there is one object for each type, so `==` compares them, and one that `ObjectInputStream` reads is that object too. `fromMethodDescriptorString` finds the classes that `Class.forName` [would find](#reflection): the strings of the program are read as descriptors for this.

`Constable` of `java.lang.constant` is there, but not the classes that describe constants. So `describeConstable` ends the program with `zjar: not supported` and exit code 70 where its result would hold one of them: that is all but `String`, `Integer`, `Long`, `Float` and `Double`.

The test is `fixtures/reflect/method-types`.

### Method handles

`java.lang.invoke` is written in Java ([[Build#Library JAR]]), on top of the tables of [reflection](#reflection). A handle is an object that gets its arguments in an array. So a call through one is much slower than a direct call, and than one in the JVM once that has compiled it.

- `MethodHandles.Lookup` has all its ways to find and unreflect methods, constructors, fields and special calls, `in`, `dropLookupMode`, `privateLookupIn`, `revealDirect`, `findClass` and `accessClass`, with the access rules and messages of Java. The program must name the members in its strings, as for reflection.
- `invokeExact` and `invoke` check and convert as in Java, with the texts of `WrongMethodTypeException` and `ClassCastException`. All combinators of `MethodHandles` are there, loops and `tryFinally` too.
- `VarHandle` has all its access modes for fields, static fields, arrays and views of `byte[]` and `ByteBuffer`.
- `ConstantCallSite`, `MutableCallSite`, `VolatileCallSite`, `SwitchPoint`, `MethodHandleProxies` and `ConstantBootstraps` are there.
- `StringConcatFactory`, `LambdaMetafactory` and `java.lang.runtime.ObjectMethods` can be called as methods. What `LambdaMetafactory` then makes is a [proxy](#reflection), and not a class like those of [lambdas](#lambdas). So `Proxy.isProxyClass` is true for it, its class has another name and is not hidden. Its interfaces must be a list that `Proxy` would take.

Some things differ:

- Missing are `defineClass`, `defineHiddenClass`, `classData` and `classDataAt`, which need classes that are made while the program runs, and `SerializedLambda`. `describeConstable` stops the program, except for the handles of `MethodHandles` that do not stand for a member, where it is empty as in Java.
- A constant of a class that zjar has in its own form, as `Integer.MAX_VALUE`, and `Object.clone` of an object that is no array stop the program when a handle is made for them. So does `revealDirect` of a few handles that Java makes out of others.
- The cause of an error of a lookup can have another text, since Java names there what its own classes did. A handle for `invokeExact` itself that is called for null gives a `NullPointerException`, and in Java an `UnsupportedOperationException`.
- A `MutableCallSite` whose target refers to the call site, as an inline cache does, is a [possible cycle](#objects), and zjar refuses to build it (`PossibleCycle`).

The tests are `fixtures/handles`.

#### Bootstrap methods

An `invokedynamic` that is not one of `+`, records or lambdas calls its bootstrap method when it first runs, and keeps the call site or the error (JVMS 5.4.3.6, 6.5). The same is true for the constants of `ldc` that are handles, types of methods or dynamic (`CONSTANT_MethodHandle`, `CONSTANT_MethodType`, `CONSTANT_Dynamic`). `javac` writes few of them, but other compilers do. For each of them zjar writes a small class next to the one that has the instruction.

An error that the JVM remembers is the same object each time. In Java its cause is a new one.

The tests are `fixtures/handles/instructions`, which writes such class files itself, and `fixtures/handles/joins`.

### Wrapper classes

`Integer`, `Long`, `Short`, `Byte`, `Float`, `Double`, `Character`, `Boolean` and their superclass `Number` are there. `javac` writes boxing as a call of `valueOf`, and unboxing as one of `intValue` and so on (JLS 5.1.7, 5.1.8), so a null that is unboxed throws a `NullPointerException` with Java's message.

- `valueOf` returns the same object each time for a `Boolean`, for a `Byte`, `Short`, `Integer` or `Long` from −128 to 127 and for a `Character` up to 127. `==` tells these from other boxes as in Java with its default cache size.
- All have the constructor from the primitive type, `equals`, `hashCode`, `toString`, `compareTo`, `compare` and the conversions of `Number`. A class of the program can extend `Number`.
- `Integer`, `Long`, `Short` and `Byte` have `decode`. `Integer` and `Long` have `parseInt` and `parseLong`, also of a part of a text, `parseUnsignedInt` and `parseUnsignedLong`, `valueOf` of a string, with and without a radix, `toString` with a radix, `toUnsignedString`, `toBinaryString`, `toOctalString`, `toHexString`, `sum`, `max`, `min`, `signum`, the unsigned `compare`, `divide` and `remainder`, and the methods for bits. `Short` and `Byte` have what reads a string and `toUnsignedInt` and `toUnsignedLong`, and `Short` has `reverseBytes`.
- `Double` and `Float` have `parseDouble` and `parseFloat`, `valueOf` of a string, `isNaN`, `isInfinite`, `isFinite`, `toHexString`, `sum`, `max`, `min` and the methods for the bits of a value.
- `Boolean` has `parseBoolean`, `valueOf` of a string and the logical methods. `Character` has `digit`, `forDigit` and the methods for [classes and cases](#characters).
- A string that is not a number throws a `NumberFormatException` with Java's message.
- `describeConstable` gives the value itself for `Integer`, `Long`, `Float` and `Double`. For the others it [ends the program](#types-of-methods).
- Every other method is refused (`UnsupportedInvoke`), as `resolveConstantDesc`. A constant such as `Integer.MAX_VALUE` works because `javac` copies its value. An instruction that reads the field is refused (`UnsupportedField`).
- They implement `Comparable`, `Constable` and `Serializable`, but not `ConstantDesc`.

The tests are the fixtures in [fixtures/boxes](../fixtures/boxes/) and the refusal [`library-field`](../fixtures/negative/library-field/src/com/example/Main.java).

### Characters

`Character` has these methods for a `char` and for an `int`, with the characters of Unicode 13 as in Java 17:

- `isLetter`, `isLetterOrDigit`, `isDigit`, `isAlphabetic`, `isIdeographic`, `isUpperCase`, `isLowerCase`, `isTitleCase`, `isDefined`, `isWhitespace`, `isSpaceChar`, `isISOControl` and `isMirrored`
- `isJavaIdentifierStart`, `isJavaIdentifierPart`, `isUnicodeIdentifierStart`, `isUnicodeIdentifierPart`, `isIdentifierIgnorable`, and the older `isJavaLetter` and `isJavaLetterOrDigit`
- `getType`, `getDirectionality` and `getNumericValue`
- `toUpperCase`, `toLowerCase` and `toTitleCase`

`String` has `toUpperCase`, `toLowerCase`, `equalsIgnoreCase`, `compareToIgnoreCase` and `regionMatches` with `ignoreCase`. One character can become up to three, as `ß` becomes `SS`. A `Σ` at the end of a word becomes `ς`, where zjar finds the end of the word as Java 17 does.

In Turkish, Azerbaijani and Lithuanian some letters have other cases: `"i".toUpperCase(new Locale("tr"))` is `İ`. Without a `Locale` the methods give the cases of all other languages ([locales](#locales)).

`getName` and `codePointOf` are there, and `Character.UnicodeBlock`, `Character.UnicodeScript` and `Character.Subset`, with the constants, names and codes of Java 17. Their texts are in the program only if it uses them: the names of all characters take about 300 KB.

#### Code points

A character above U+FFFF is a pair of two `char`s in a string.

- `String` and `StringBuilder` have `codePointAt`, `codePointBefore`, `codePointCount` and `offsetByCodePoints`, and `StringBuilder` has `appendCodePoint`.
- `Character` has the same four for a `CharSequence`, a `char[]` and a part of a `char[]`.
- `Character` also has `toChars`, `toString(int)`, `charCount`, `toCodePoint`, `highSurrogate`, `lowSurrogate`, `isValidCodePoint`, `isBmpCodePoint`, `isSupplementaryCodePoint`, `isSurrogate`, `isHighSurrogate`, `isLowSurrogate` and `isSurrogatePair`.

`Character.codePointCount` and `Character.offsetByCodePoints` read a `CharSequence` of the program once from its start to its end, or the asked part, where Java reads only the characters it needs, some of them twice. The test is [`strings/code-points`](../fixtures/strings/code-points/src/com/example/Main.java).

The tests of the other methods are the fixtures [`library/characters`](../fixtures/library/characters/src/com/example/Main.java), which asks everything about every character, [`strings/cases`](../fixtures/strings/cases/src/com/example/Main.java), [`library/locale-cases`](../fixtures/library/locale-cases/src/com/example/Main.java) and [`library/character-groups`](../fixtures/library/character-groups/src/com/example/Main.java).

### Locales

`java/util/Locale` has all its methods of Java 17: constructors, tags of BCP 47 (RFC 5646), `Builder`, extensions, ISO codes, defaults and names, and `LanguageRange` with the filters and lookups of RFC 4647. The languages and regions that `LanguageRange.parse` takes for the same come from the pinned Java (`scripts/LanguageEquivalents.java`). A program always begins with `Locale.US` as its default, whatever the language of the system, and `Locale.setDefault` changes it.

The program has a table of what the pinned Java (CLDR 39) knows about locales (`scripts/LocaleTable.java`). What it needs of other languages is only in part there:

| What | For which locales |
|---|---|
| Numbers, percents, money and the symbols of currencies, in `java.text`, `Formatter`, `Scanner` and `DecimalStyle` | All 1017 of Java, and unknown ones as in Java |
| The first day of the week, the currency of a country, small and big letters | All |
| Words: names of months, days, eras, zones, languages, countries and currencies, and the styles of dates | `Locale.ROOT`, `ENGLISH`, `US` and `UK` |

A program that asks for anything else stops with the exit code 70 and a line such as `zjar: not supported: words in the locale de_DE`. It never gets the words of another language. The same happens for:

- The Unicode extensions `ca`, `cf`, `cu`, `fw`, `hc`, `nu`, `rg` and `tz` where they would change the result, as `ar-u-nu-latn`, and the name of a locale with Unicode extensions.
- A default locale in Turkish, Azerbaijani or Lithuanian, because `toUpperCase()` does not look at it.
- In these languages, a dot above (U+0307) that follows other marks, and marks on the Lithuanian `I`, `J` and `Į`.
- Zeros in front of a number with groups in `en_US_POSIX`, which has no groups.

The message of a `NullPointerException` for a `null` argument can be another one, and `getAvailableLocales` has another order.

The tests are the library fixtures `locales`, `language-ranges`, `locale-names`, `locale-numbers` with every locale of Java, `locale-cases` and `locale-stops`.

### Math and Objects

`java/lang/Math` and `java/lang/StrictMath` have all their methods of Java 17:

- for `int` and `long`: `abs`, `max`, `min`, `floorDiv`, `floorMod`, `multiplyFull`, `multiplyHigh` and the methods whose names end in `Exact`. These throw an `ArithmeticException` with Java's message when the result does not fit.
- for `float` and `double`: `abs`, `max`, `min`, `signum`, `copySign`, `ulp`, `getExponent`, `nextAfter`, `nextUp`, `nextDown`, `scalb`, `fma` and `round`, and for `double` also `sqrt`, `ceil`, `floor`, `rint`, `IEEEremainder`, `toRadians` and `toDegrees`. `StrictMath.copySign` takes the sign of a NaN as positive, as in Java.
- `random` gives numbers from 0 up to but not including 1, from the random numbers of macOS. Java does not say which ones to expect.

- `sin`, `cos`, `tan`, `asin`, `acos`, `atan`, `atan2`, `sinh`, `cosh`, `tanh`, `exp`, `expm1`, `log`, `log10`, `log1p`, `pow`, `cbrt` and `hypot` give the results of fdlibm 5.3, bit for bit. Java requires that of `StrictMath`. The functions are in [src/fdlibm.c](../src/fdlibm.c), and only a program that uses one of them contains them.

`Math` has the same results as `StrictMath`. Java allows `Math` an error of one or two units in the last place in the functions of the last point, and a JVM can use that: Temurin 17 on arm64 gives another last digit for `Math.sin` or `Math.cos` for about 7 in 100 numbers, never more than one unit away. The other functions gave the same results there. So a program that prints `Math.sin(x)` in full can print another last digit than on a JVM; `StrictMath.sin(x)` prints the same.

`java/util/Objects` has `equals`, `hashCode`, `hash`, `toString`, `isNull`, `nonNull`, `requireNonNull` without and with a message or a `Supplier` of one, `requireNonNullElse`, `requireNonNullElseGet`, `compare`, and `checkIndex`, `checkFromToIndex` and `checkFromIndexSize` for `int` and `long`. `deepEquals` compares arrays as [`Arrays.deepEquals`](#methods-for-arrays) does.

The tests are the fixtures in [fixtures/library](../fixtures/library/) and the refusal `objects-hash` in [fixtures/negative](../fixtures/negative/).

### Random numbers

`java/util/Random` gives the numbers that Java gives for the same seed: `nextInt` and `nextLong` without and with a bound or a range, `nextBoolean`, `nextFloat`, `nextDouble`, `nextGaussian` and `nextBytes`. A subclass can override each of them, and also `setSeed` and `next`, which the others call as often and in the same order as in Java. `Random()` takes its seed from the random numbers of macOS.

`java/util/random/RandomGenerator` is the interface with the methods for bounds and ranges. A class or a lambda that gives `nextLong` gets the others from it.

`ints`, `longs` and `doubles` of both give [streams](#streams) of numbers. Those of a `Random` have the spliterators of Java and do not call the methods for ranges that a subclass overrides, as in Java.

`java/util/SplittableRandom` gives the numbers of Java too, also after `split` and in the streams of `splits`. `java/security/SecureRandom` takes each number from the random numbers of macOS: a seed adds nothing to them, and there are no algorithms or providers to choose.

These are refused:

- `nextExponential`, `nextGaussian(mean, stddev)`, and `nextGaussian` of a `RandomGenerator`, which is not the one of `Random`.
- `RandomGenerator.of` and `getDefault`, the interfaces `JumpableGenerator`, `LeapableGenerator` and `ArbitrarilyJumpableGenerator`, and the other generators of Java, as `L64X128MixRandom`.

The tests are the fixtures [`library/random`](../fixtures/library/random/src/com/example/Main.java), [`library/random-generators`](../fixtures/library/random-generators/src/com/example/Main.java), [`library/random-streams`](../fixtures/library/random-streams/src/com/example/Main.java), `splittable-random` and `secure-random`, and the refusal `random-gaussian` in [fixtures/negative](../fixtures/negative/).

### Big numbers

`java/math/BigInteger`, `BigDecimal`, `MathContext` and `RoundingMode` have all their methods of Java 17, with the same digits, scales and messages of exceptions. They are written in Java ([[Build#Library JAR]]). Long numbers are multiplied by the method of Karatsuba and divided in the simple way, so a quotient of two numbers with hundreds of thousands of digits takes longer than in Java.

These things differ from Java:

- `BigInteger.probablePrime`, and the constructor that makes a prime, give other primes than Java for the same `Random`. They have the length that the program asks for.
- `hashCode` of a `MathContext` is another one in each run, as in Java.
- When the scale of a `BigDecimal` is near the ends of `int`, as in `1E-2147483647`, some calculations of Java exceed `int` on the way. There the result or the message can differ: Java gives `3.16E-1073741825` as a square root of `1E+2147483647`.
- The message of a `NullPointerException` for a `null` argument can name another private field than the one in Java.

The tests are the library fixtures `big-integer`, `big-decimal` and `format-big`.

### Dates and times

`java.time` has all its classes and methods of Java 17 for the calendar of ISO 8601, with the same results, texts and messages of exceptions: `LocalDate`, `LocalTime`, `LocalDateTime`, `ZonedDateTime`, `OffsetDateTime`, `Instant`, `Duration`, `Period`, `Clock` and the others, `java.time.temporal`, and `DateTimeFormatter` with its builder, patterns, styles and strict, smart and lenient parsing. They are written in Java ([[Build#Library JAR]]), by zjar's own code. `TimeUnit` and `FileTime` have their methods for `Duration`, `ChronoUnit` and `Instant`.

The time zones and their names are in the program, as the pinned Java has them (tzdata 2026f, `scripts/ZoneTable.java` and `scripts/ZoneNames.java`). A program does not read those of the system, so it needs a new build for new rules, as Java needs an update. `ZoneId.systemDefault` is the zone of `TZ`, or else of `/etc/localtime`, and the offset of the system's clock when Java does not know that zone.

These things differ from Java:

- A formatter or calendar without a locale is in American English (`Locale.US`) until the program sets another default, so weeks begin on Sunday, whatever the language of the system. The words of other languages are [not there](#locales).
- `appendFraction` with `INSTANT_SECONDS` or another field that has more values than a fraction can tell apart can give other last digits.
- The message `Unable to obtain ... from TemporalAccessor: {...}` can list the fields that were parsed in another order. In Java the order can change from run to run, and so does `IsoChronology.hashCode`.
- The cause of an exception for a number in a `Period` or a `Duration` that is too long can have another message.

These are refused:

- The calendars `HijrahChronology`, `JapaneseChronology`, `MinguoChronology` and `ThaiBuddhistChronology`, with their dates. `Chronology.of` throws the exception for an unknown calendar for their names, too.

JVMS does not describe any of this, so the tests compare with Java 17 what many fixed and random values give. They are the library fixtures `time-dates`, `time-weeks`, `time-zones`, `time-format`, `time-parse` and `time-units`, and the refusal `time-calendar`.

#### Date and Calendar

`java/util/Date`, `Calendar` with its builder, `GregorianCalendar`, `TimeZone` and `SimpleTimeZone` have their methods of Java 17, with the same fields, texts and rules for lenient and strict calendars and for the change from the Julian calendar. A class of the program can extend them. The zones and their names are those of `java.time`. `Timer` and `Condition.awaitUntil` take a `Date`, and [formats](#formats) have `%t`.

These things differ from Java:

- `Calendar.getAvailableCalendarTypes` has only `gregory`. The Japanese and the Buddhist calendar are not there.
- `hashCode` of a `TimeZone` whose rules change gives another number.
- Dates at the ends of the range of `long`, a calendar whose change from the Julian calendar lies there or before the year 200, and a month that was set and then cleared together with only some of the other fields can give other results.
- The message of a `NullPointerException` for a `null` zone, locale or name can be another one.

The tests are the library fixtures `dates`, `calendars`, `calendar-changes` with random changes, `time-zone-names`, `time-zone-rules`, `simple-time-zones` and `format-dates`.

### Formats of java.text

These classes have their methods of Java 17, with the same texts, the same results of `parse` with its positions, and the same parts in a `FieldPosition` and in `formatToCharacterIterator`:

- `NumberFormat`, `DecimalFormat`, `DecimalFormatSymbols` and `ChoiceFormat`, with all patterns, also the localized ones, and `java/util/Currency` with the currencies of the pinned Java (`scripts/Currencies.java`).
- `DateFormat`, `SimpleDateFormat` and `DateFormatSymbols`, on the [calendars and zones](#date-and-calendar) that there are.
- `MessageFormat`, with formats in it.
- `Normalizer` with its four forms, for the characters of Unicode 13 as in Java 17 (`scripts/NormalizerTable.java`).
- `CompactNumberFormat`: the short and the long style in all locales (`scripts/CompactTable.java`), own patterns, plural rules, and `parse`. Java's surprises are kept: the plural of 10,000,000.0 is that of 0, and the first form of a power says for all of them by how much a number is divided. `hashCode` differs from Java's.
- `Collator`, `RuleBasedCollator`, `CollationKey` and `CollationElementIterator`: the order of all 166 locales (`scripts/CollationTable.java`) and own rules, with the same orders, keys, positions and errors. Java's surprises are kept: characters above U+3FFFF get the order of another one, and `setOffset` and `previous` can stop at places that `next` does not.
- `BreakIterator` for characters, words, lines and sentences (`scripts/BreakTable.java`), with the same breaks for each text. Java's surprises are kept: on the way back, and after a jump, it can find other sentences than when it goes on, and which ones depends on the call before. Iterators for Thai words and lines, for which Java has a dictionary, stop the program, and so does `following` for a place within a surrogate pair where the answer depends on how Java reads the halves.
- `Bidi` with the levels, runs and lines of texts in two directions, `requiresBidi` and `reorderVisually`. It follows Unicode Standard Annex 9 where Java does, and Java where it does not. The attributes for directions belong to `java.desktop`, so an `AttributedCharacterIterator` only gives its text. Three questions whose answer in Java follows no known rule stop the program: embeddings for a text with control characters or several paragraphs, `getRunLevel` of a line that has a level below its own because it is of several paragraphs, and `toString` for a bracket whose direction is overridden.
- `Format`, `FieldPosition`, `ParsePosition`, `ParseException`, `AttributedString`, `AttributedCharacterIterator`, `Annotation`, `CharacterIterator` and `StringCharacterIterator`. A class of the program can extend the abstract ones.

`DateTimeFormatter.toFormat` makes such a format from one of [`java.time`](#dates-and-times).

These things differ from Java:

- A format without a locale is in American English until the program sets another default. Numbers are right in all [locales](#locales), and words are there only in English.
- `SimpleDateFormat` can read another date from a year of ten digits, which is more than a calendar has.
- The message of a `NullPointerException` for a `null` locale can be another one.

A collator ends the program at run time in three cases: own rules with a character above U+FFFF, `getRules` of the collator of a locale, whose rules are another text here, and a `CharacterIterator` that does not begin at 0, with which Java 17 throws a wrong exception.

A compact pattern with a `{` inside its braces is refused at run time, and so is `parse` when the text around a number does not say whether it is negative: the decimal pattern has a text around positive numbers or after negative ones, or a compact form writes nothing before a negative number, or writes there what another one writes before a positive one.

The tests are the library fixtures `text-decimals`, `text-dates` and `text-attributes` with random patterns, numbers and texts, `text-patterns`, `text-numbers`, `text-date-styles`, `text-messages` and `text-time-format`, `text-normalizer` with every character, `text-compact` with random patterns and numbers, `collators`, `collator-rules` with random rules and texts, `collator-locales` with the characters in each locale, `breaks` and `bidi` with random texts, and the refusals `locale-stops`.

### Services

`java/util/ServiceLoader` finds the providers that Java finds: first those that the [modules](#modules) of the program provide, then those in the files `META-INF/services/<service>` of the [class path](#class-path), in its order. It has `load(Class)`, `load(Class, ClassLoader)`, `loadInstalled`, `iterator`, `stream` with `Provider`, `findFirst`, `forEach` and `reload`. As in Java, it makes a provider when the program asks for it, keeps those of `iterator`, and goes on after a wrong one.

A program loads no classes while it runs, so zjar reads the files and the descriptors when it builds one. If the program names `ServiceLoader`, the providers of each service whose class it has become part of it, with what they call. `src/services.zig` writes the class that makes them.

What is wrong with a provider is thrown when Java does it, as a `ServiceConfigurationError` with the message and the cause of Java 17: a class that is not there, is no subtype or has no public constructor without parameters, one that is not public or abstract, and what the constructor or the method `provider` of a module throws. A module that does not declare `uses` for a service gets the error of Java from `load`.

These things differ from Java:

- Java asks the modules in an order that can be another one in each run. zjar takes that of `inspect --module-path`.
- A file with a line that is no name of a class is an error in the input (`BadServiceFile`), if the program has the service. Java throws an error that names the address of the file.
- A file that names a class of the JDK which zjar does not have is refused (`UnsupportedProvider`).
- `load` does not check that the calling class can see the class of the service.

With the loader `platform`, or one that does not have `app` above it, no provider is found, and so with `loadInstalled`. As in Java, `load(Class)` takes the loader of the thread. `load` with a `ModuleLayer` is refused.

The tests are the library fixture `services`, the modules of `fixtures/services` with sixteen wrong providers, which also run from the class path, and the refusals `service-file` and `service-platform`.

### Resource bundles

`java/util/ResourceBundle`, `ListResourceBundle`, `PropertyResourceBundle` and `ResourceBundle.Control` work as in Java 17, by zjar's own code: the locales to try with the special cases of Norwegian and Chinese, the bundle of the default locale and the one without a locale, the parents, what is kept and for how long, `clearCache`, the messages and causes of errors, and files in UTF-8 or ISO-8859-1. A program can have its own subclass of `Control`: its methods are called in the order and with the arguments of Java.

A program names a bundle only in a text, so it cannot be known which ones it needs. If the program names `ResourceBundle`, all classes of the [class path](#class-path) that extend one of these classes become part of it, with what they call. `src/bundles.zig` finds them and writes the class that makes them. One of them that zjar refuses makes it refuse the program. Files with properties are [resources](#resources).

These things differ from Java:

- `needsReload` of `Control` is false. Java compares the time of the file, but the files are part of the program here.
- For a class that is no bundle, or whose file is broken, the `MissingResourceException` has no cause, or a later one. `Control.newBundle` gives null for it.
- A file with properties that is longer than 8192 bytes and is in ISO-8859-1 only after that is read as ISO-8859-1 as a whole. Java keeps what it has read before.
- The class loader is always `app`, if the call does not have one.
- In a program with [modules](#modules), `getBundle` and `Control.newBundle` are refused (`UnsupportedInvoke`), and so are the methods with a `Module` and `ResourceBundleProvider`.
- A bundle whose parents form a circle by `setParent` stays in memory.

The tests are the library fixture `bundles` and `fixtures/bundles`, with a JAR and a directory on the class path, and refused as a module.

### Addresses

`java/net/URI`, `URLEncoder`, `URLDecoder` and `URISyntaxException` have their methods of Java 17 and are written in Java ([[Build#Library JAR]]), by zjar's own code. `URI` follows RFC 2396 with the additions of its class description, as Java does: other characters than ASCII, addresses of IPv6 with a scope, authorities that name no server, and what `resolve`, `relativize`, `normalize` and `toASCIIString` do in unusual cases. `File.toURI`, `Path.toUri`, `Path.of(URI)`, `Paths.get(URI)` and `new File(URI)` turn paths into addresses and back.

Two things differ: the bytes of an escape in the address of a file that are no UTF-8, as `%ff`, become U+FFFD in a path, and only addresses with the scheme `file` name a path. Java has a `jar` file system too.

`URL` takes addresses apart and puts them together as Java 17.0.21 does, with the handlers `file`, `jar`, `http`, `https`, `ftp`, `mailto`, `jrt` and `jmod`, and those that a program has itself (`URLStreamHandler`, `URLStreamHandlerFactory`). `equals` and `hashCode` look hosts up, as in Java.

`openConnection` works for [HTTP](#http), [HTTPS](#https-and-tls), for files and for JARs in files, with their header fields, dates and types, `JarURLConnection`, and `URLConnection` as a superclass for a program's own. The types by name and by first bytes are the ones of Java. A program that connects with something else ends with exit status 70 and a message on stderr, such as `zjar: not supported: a connection with ftp`. So does one that reads the list of a directory. A program that only has such an address goes on.

`InetAddress`, `Inet4Address` and `Inet6Address` read and write addresses, and find hosts by name and names by address with the functions of the system. A result is not kept, where Java keeps it for 30 seconds.

The rest of `java.net` is refused, such as `URLClassLoader`, `ResponseCache` and `IDN`. [Sockets](#sockets) and [datagrams](#datagrams-and-network-interfaces) have their own sections.

`isReachable` does what Java does without the rights for ICMP: it tries the port of the echo service, and takes a refusal as an answer too.

The tests are the library fixtures `uris`, `url-encoding`, `urls` and `internet-addresses`, with random texts, `file-uris`, `url-connections`, `content-types` and `address-stops`.

### Sockets

`Socket`, `ServerSocket`, `InetSocketAddress`, `SocketOption`, `StandardSocketOptions`, `Proxy` and the exceptions of a connection have their methods of Java 17 and are written in Java ([[Build#Library JAR]]), over the functions of the system. A connection takes IPv4 and IPv6, as in Java.

- Time limits of `connect`, `accept` and `read` work, and the messages of the exceptions are those of Java.
- Other threads go on while one waits. If another thread closes the connection, the one that waits gets `SocketException: Socket closed`.
- Two threads that write to one connection do not mix their bytes.
- A socket that the program does not close stays open until the program ends. Java can close it when nothing refers to it any more.

These are refused when zjar builds:

- `SocketImpl` and the factories for it (`setSocketImplFactory`, `setSocketFactory`)
- The server side of TLS. The client side is [there](#https-and-tls)

A `Socket` goes through a proxy as in Java, and the proxy gets the same bytes:

- The `ProxySelector` is asked with `socket://` and the address, unless the `Socket` was made with a proxy. The first selector reads the system properties `socksProxyHost`, `socksProxyPort`, `socksProxyVersion` and `socksNonProxyHosts`.
- SOCKS 5 takes IPv4, IPv6 and names, which the proxy resolves. The `Authenticator` is asked for a password. A proxy that does not know version 5 gets version 4.
- A `Socket` with an HTTP proxy gets a tunnel with `CONNECT`.

Two things differ when the program runs. When a server sends data together with the answer of an HTTP proxy, a `Socket` with that proxy reads it, while Java can lose it. And `supportedOptions` does not have the options `TCP_KEEPIDLE`, `TCP_KEEPINTERVAL` and `TCP_KEEPCOUNT` of `jdk.net`.

The tests are the library fixtures `sockets`, with every method in each state of a connection, `socks`, where a proxy in the program writes down what it gets, `socket-addresses`, `socket-threads`, with many clients at the same time, and `address-stops`.

#### HTTP

`URL.openConnection` and `openStream` connect to addresses with `http`, and `HttpURLConnection`, `Authenticator`, `PasswordAuthentication`, `CookieHandler`, `CookieManager`, `CookieStore`, `CookiePolicy`, `HttpCookie` and `ProxySelector` have their methods of Java 17. They are written in Java ([[Build#Library JAR]]) over [sockets](#sockets), by zjar's own code. A server gets the same bytes as from Java: the same fields in the same order, with `User-Agent: Java/17…`.

- Connections stay open for the next request, five for each server, for 5 seconds. A request whose connection ends without an answer is sent once more.
- Redirects are followed up to 20 times, within one protocol. Other servers do not get `Authorization` and `Cookie`.
- Passwords are asked for with `Basic` and `Digest` (MD5 and SHA-256), for servers and proxies. Those that a server took are sent to the same directory without a question: for `Digest` to the same path, or to the places that `domain` names. After a redirect they are sent only when the server asks. Which of several passwords is sent, and when one is forgotten, is as in Java.
- Data is sent at once, with a length (`setFixedLengthStreamingMode`), or in chunks (`setChunkedStreamingMode`), also after `Expect: 100-continue`.
- A proxy comes from `openConnection(Proxy)` or the `ProxySelector`. The first selector reads the system properties `http.proxyHost`, `http.proxyPort`, `http.nonProxyHosts` and those like them, as in Java. It can also be a [SOCKS proxy](#sockets). The answer 305 of a server names a proxy for this one request, which does not get the passwords for the server.

Some things differ. `getPermission` is refused when zjar builds. The schemes `NTLM` and `Negotiate` are not known, so an answer that offers only them is what the program gets. A field `Proxy-Authorization` of the program goes only to a proxy that reads the request, while Java also sends it to some servers. And zjar uses an open connection again where Java sometimes opens another one.

The tests are the library fixtures `http`, where a server in the program writes down every request, `proxy-properties` and `cookies`.

#### HTTPS and TLS

Addresses with `https` give an `HttpsURLConnection`, with all of [HTTP](#http) inside of TLS. `SSLSocketFactory`, `SSLSocket`, `SSLContext`, `SSLSession`, `SSLParameters` and `HostnameVerifier` work for clients. The classes are zjar's own, and the TLS below them is that of macOS (Secure Transport), which the program looks up when the first connection needs it. [Ciphers](#ciphers-and-keys) are those of macOS as well.

- A connection needs a certificate that is trusted, valid now, and for the name in the address. A failure is the exception of Java, with its message and causes.
- A `HostnameVerifier` is asked only if the certificate is for another name, as in Java. An `SSLSocket` alone checks no name, as in Java, unless its `SSLParameters` say `HTTPS`.
- The system decides which authorities are trusted: those of macOS and those that its user or administrator added. Java has its own list. With the system property `javax.net.ssl.trustStore` only the authorities of that [key store](#key-stores-and-trust) are trusted, and `NONE` is a store without any. As in Java, a name without a file is as good as no property. `javax.net.ssl.trustStorePassword` checks the file and `javax.net.ssl.trustStoreType` says its type. If the file cannot be read, connections fail with the exceptions of Java.
- Time limits, threads and other sockets below (`createSocket(socket, host, port, autoClose)`) work as for [sockets](#sockets).
- A `TrustManager` of the program decides instead of the system, if it is an `X509TrustManager` or an `X509ExtendedTrustManager`. As in Java, zjar still checks the name for the first kind, and refuses signatures with MD2 or MD5, RSA keys below 1024 bits and EC keys below 224 bits.
- Through a proxy an address with `https` gets a tunnel with `CONNECT`, which has only the address, `User-Agent` and the password for the proxy. The tunnel is used again for the same server. As in Java, a proxy that asks for a password with `Basic` gets none, unless the system property `jdk.http.auth.tunneling.disabledSchemes` is empty. A proxy that refuses gives `Unable to tunnel through proxy`.
- `getServerCertificates`, `getPeerCertificates` and `getPeerPrincipal` give the certificates of the server.

What differs:

- The only version is TLS 1.2. The system has no newer one for programs in C, and zjar takes no older one. A server that only speaks TLS 1.3 gives `(protocol_version) Received fatal alert: protocol_version`. `getEnabledProtocols` names both, as Java does.
- macOS has more rules for certificates than Java, for example on their size and how long they are valid. If it refuses one for a reason that Java does not know, the message has the number of its error.
- A certificate chain has at most ten certificates, or as many as `jdk.tls.maxCertificateChainLength` says, as in Java.
- There is no resumption of sessions, so a `TrustManager` is asked for every connection. Java does not ask it again for a server that it knows.
- After a `connect()` that failed, for example since a proxy refused or the name in the certificate was another one, the next call connects again or throws. Java goes on with the connection that failed, and then a request can go to a proxy without TLS.
- The system does not connect to servers whose keys are of Ed25519 or RSA-PSS.
- A warning of the server that has no place in a handshake can give another message than in Java.
- These end the program with exit status 70 and a message: a server name with letters that are not of ASCII together with a `TrustManager`, another provider than `SunJSSE` in `javax.net.ssl.keyStoreProvider` or `javax.net.ssl.trustStoreProvider`, a private key of a `KeyManager` that does not give its encoding, and HTTPS with sockets of another class than those of `SSLContext`.
- These are refused when zjar builds: `SSLServerSocket`, `SSLEngine`, choosing the cipher suites, and protocols of the application (ALPN).

A client can say who it is, for servers that ask. The key and its certificates come from a `KeyManager` of the program, from a `KeyManagerFactory`, or, for the default context, from the key store that `javax.net.ssl.keyStore`, `keyStorePassword` and `keyStoreType` name. A `KeyManager` is asked for the same types and issuers as in Java with TLS 1.2, and `getLocalCertificates` and `getLocalPrincipal` of the session tell what the server got.

- The key is one of RSA or of EC on P-256, P-384 or P-521. macOS signs with ECDSA or with RSA in the way of PKCS #1. If a server takes only RSA-PSS, or only SHA-224, there is an `SSLHandshakeException` that says so. Java signs in these ways too, and prefers RSA-PSS if the server takes both.
- A key that does not belong to its certificate gives an `SSLHandshakeException`, where Java sends a signature that the server refuses.
- If a server needs a certificate and gets none, the exception has the message of the server. Java often says `Broken pipe`.
- After an error of its own, such as an exception of the `KeyManager`, the client ends the connection without telling the server why.
- A manager that has another manager in a field of the type `X509KeyManager` can be a cycle, which zjar refuses unless the ownership file says something about the field ([[arc-weak-policy]]).

The test is `fixtures/https`: a server in Java with certificates that are made for the test, and clients that give the same output as in Java. Among the certificates are one for another name, an old one, one of an unknown authority and one that is signed by a certificate that may not sign. A proxy in the client writes down what it is asked for.

#### Certificates

`CertificateFactory` reads certificates of the type X.509, as text (PEM) or bytes (DER), one or many. `X509Certificate` gives all their parts, `X500Principal` reads and writes names, and `java.security.interfaces` and `java.security.spec` have the public keys of RSA and EC. zjar reads them with its own classes. `verify` asks the system (Security.framework) about the signature: RSA, RSA-PSS and ECDSA on the curves P-256, P-384 and P-521.

What differs:

- The message about a damaged certificate can be another one. The class of the exception is that of Java.
- Java gives the same object for a certificate that it has read before. zjar gives a new one, which is equal.
- These end the program with exit status 70 and a message: `toString` of a certificate, a key that is not of RSA or EC when the program asks for it, a curve that zjar does not know, `verify` with a key of a class of the program or with a named provider, certificates in a message of PKCS #7, a critical extension of a known kind that zjar does not read, and the methods of `X509Certificate` that a subclass of the program does not have (`getSubjectX500Principal` and others).
- These are refused when zjar builds: `CertPath`, `CRL`, `CertPathValidator`, `CertificateFactory.getInstance` with a provider, `verify` with a `Provider`, and `Principal.implies`. A stream of objects cannot hold certificates, keys or principals.

The tests are the library fixtures `certificates` and `certificate-stops`.

#### Key stores and trust

`java/security/KeyStore` reads stores of the types JKS and PKCS12, each also under the name of the other type, as in Java. It has the certificates, chains, private keys, dates and names of the entries, checks the passwords, and can add and delete entries in memory. `KeyManagerFactory` makes a key manager from a store, of the kind `SunX509` or `PKIX`, which takes the same key as in Java. `TrustManagerFactory` makes a trust manager from a store, or without one from what connections trust that have no manager.

- Entries of PKCS #12 can be encrypted with AES (PBES2 with PBKDF2 and any SHA), triple DES or RC2. CommonCrypto, which is a part of macOS, does that, and the check of the file (SHA-1 or SHA-2).
- `PKIX` looks for a path from a certificate to one that is trusted. It checks signatures, times, who may sign and how deep, constraints for names, policies, critical extensions, algorithms and key sizes. `SunX509` takes the chain in the order in which it came. The paths, exceptions, messages and causes are those of Java 17.
- After that comes the purpose of the first certificate: key usage, extended key usage and the older extension of Netscape.
- As in Java, a trust manager that gets a socket or an engine of a connection checks the name too if `SSLParameters` say so.
- Without a store, macOS decides, with the rules that it has besides those of Java. `getAcceptedIssuers` then lists the authorities of macOS.

What differs:

- The message about a damaged file of PKCS #12 can be another one. The class of the exception is that of Java.
- If two trusted certificates have the same name, Java can take either one, since its order depends on where objects are in memory. zjar takes the first one of the order that Java has most often.
- These end the program with exit status 70 and a message: `getKey` for a secret key or a private key that is not of RSA or EC, `getAttributes` of an entry from a store of the type PKCS12, stores of the types JCEKS, DKS, CaseExactJKS and KeychainStore, stores that are encrypted with RC4 or with DES and MD5, and constraints for names of a rare kind.
- These are refused when zjar builds: `store`, `setKeyEntry` with bytes, `SecretKeyEntry` and `KeyStore.Builder`, `KeyStore.getInstance` with a provider or a file, `CertPathValidator`, `CertPathBuilder` and `PKIXParameters`. Nobody asks whether a certificate was revoked, which Java does not do either unless the program wants it.

The tests are the library fixtures `key-stores`, whose generator makes new stores and about 140 chains each time, `private-keys` and `key-store-stops`.

#### Ciphers and keys

`javax/crypto` has AES, RSA, codes for messages, keys from passwords and the agreement on a key. AES itself, the counter mode and PBKDF2 are those of CommonCrypto, a part of macOS. The hash of GCM is zjar's own, with instructions of the processor whose time does not depend on the data, and HMAC is made of [`MessageDigest`](#checksums-digests-and-compressed-files). Security.framework computes with the private keys of RSA and EC.

- `Cipher` knows AES with keys of 128, 192 and 256 bits, in the modes ECB, CBC, CTR and GCM, with `NoPadding` and `PKCS5Padding`, also by names like `AES_256/GCM/NoPadding` and by numbers. It takes arrays, buffers and more data for GCM (`updateAAD`), and wraps and unwraps keys. GCM refuses the same key and beginning twice, and gives nothing back before the tag was checked.
- `Cipher` knows RSA with `NoPadding`, `PKCS1Padding` and OAEP with MD5, SHA-1 and SHA-2, by name or by `OAEPParameterSpec`.
- `KeyAgreement` knows `ECDH` on the curves P-256, P-384 and P-521. It looks whether the public point is on the curve.
- `CipherInputStream`, `CipherOutputStream` and `SealedObject`.
- `Mac` knows HMAC with MD5, SHA-1, SHA-2 and SHA-3. `SecretKeyFactory` knows PBKDF2 with SHA-1 and SHA-2. `KeyGenerator` makes keys for AES and HMAC.
- `AlgorithmParameters` knows `AES`, `GCM` and `OAEP`, with their encoding.
- `SecretKeySpec`, `PBEKeySpec`, `IvParameterSpec`, `GCMParameterSpec`, `OAEPParameterSpec` and `PSource`.

Results, exceptions, messages and what is left after an error are those of Java 17. The provider can be named, but only as `SunJCE`, and for `KeyAgreement` as `SunEC`.

What differs:

- With GCM, Java damages the text if the place for the result overlaps that of the text in the same array in some ways, so nobody can decrypt it. zjar gives the right result. In the same way, a cipher with GCM can go on after a `ShortBufferException` for buffers, where Java then throws a `BufferOverflowException`.
- These end the program with exit status 70 and a message, since Java has them and zjar has not: other algorithms and modes, such as ChaCha20, DES, RC4, `AES/CFB8/NoPadding`, `AES/KW/NoPadding` and those with `PBE`, `KeyAgreement` with Diffie-Hellman, X25519 and X448, and an agreement with a private number that is negative or longer than the order of its curve. After `doPhase` refused a public key, Java computes a secret with it all the same if the program asks for one. zjar ends the program there too. A name that Java does not know either gives the exception of Java.
- These are refused when zjar builds: `getProvider` and providers as objects, `CipherSpi`, `MacSpi` and the like, `init` with a certificate, `KeyAgreementSpi` and `EncryptedPrivateKeyInfo`.

The tests are the library fixtures `ciphers`, `macs`, `rsa-cipher`, whose generator encrypts with Java, `key-agreement`, `sealed-objects` and `crypto-stops`.

#### Signatures and pairs of keys

`java/security` has `Signature`, `KeyPairGenerator` and `KeyFactory` for RSA and for EC on the curves P-256, P-384 and P-521. Security.framework, a part of macOS, does the work with private keys and makes the pairs. zjar makes those of RSA itself that macOS cannot make: with another exponent than 65537, or below 1024 or above 4096 bits. The forms around it are zjar's own: PKCS #1, PSS, the encoding of keys and signatures.

- `Signature` knows `withRSA` with MD2, MD5, SHA-1, SHA-2 and SHA-3, `withECDSA` and `withECDSAinP1363Format` with SHA-1, SHA-2 and SHA-3, `NONEwith` of each, and `RSASSA-PSS` with its parameters, also by numbers. It takes arrays and buffers. A class of the program can extend it.
- `KeyPairGenerator` makes pairs by size, exponent or name of the curve.
- `KeyFactory` makes keys from bytes (X.509 and PKCS #8) and from numbers, gives back both, and translates keys.
- `AlgorithmParameters` knows `EC` and `RSASSA-PSS`, with their encoding.

Results, exceptions, messages and what is left after an error are those of Java 17, also for damaged keys and signatures.

What differs:

- In a new pair of RSA the first prime is always the larger one. In Java it can be either.
- These end the program with exit status 70 and a message, since Java has them and zjar has not: DSA, EdDSA, ML-DSA, `MD5andSHA1withRSA`, keys for Diffie-Hellman, XDH, ML-KEM and only for PSS, other curves, a `SecureRandom` of a class of the program, and to sign with a key of EC that is 0. A name that Java does not know either gives the exception of Java.
- These are refused when zjar builds: `getProvider` and providers as objects.

The tests are the library fixtures `signatures`, whose generator signs with Java, `key-pairs` and `signature-stops`.

#### java.net.http

`HttpClient`, `HttpRequest` and `HttpResponse` have their methods of Java 17, with `send` and `sendAsync`, all body publishers, handlers and subscribers, and those that a program has itself. They are written in Java ([[Build#Library JAR]]) over [sockets](#sockets) and [TLS](#https-and-tls), by zjar's own code. A server gets the same fields in the same order as from Java, with `User-Agent: Java-http-client/17…`.

- Connections stay open for the next request, for 20 minutes, up to 50 of them. A `GET` or `HEAD` whose kept connection ends without an answer is sent once more.
- Redirects are followed as `followRedirects` says, up to 5 requests. Another server does not get `Authorization` and `Cookie`.
- An `Authenticator` is asked for `Basic`, for servers and proxies. An answer with another scheme is what the program gets. A password that was taken is sent to the same directory without a question.
- `connectTimeout` and the `timeout` of a request work, also while a server says nothing in the middle of TLS. A `CompletableFuture` that is cancelled ends its request.
- Code of the program, such as a `BodyHandler`, runs with the `executor` of the client if it has one. Without one, each exchange has a daemon thread, and it is used again.
- HTTPS works through a proxy, with `CONNECT`.
- `java.net.http` is a module of its own. A program with modules can use it if its module reads that one, as with [logs](#logs).

What differs:

- The only version is HTTP/1.1. A client with `HTTP_2`, which is what Java begins with, says so in `version()`, but does not ask the server for it. So the fields `Upgrade`, `Connection` and `HTTP2-Settings` are missing, and the `version()` of an answer is `HTTP_1_1`. A program must be ready for that in Java too, since a server can choose.
- `newWebSocketBuilder` is refused when zjar builds. A `PushPromiseHandler` is never called.
- What [HTTPS](#https-and-tls) does not support is not supported here either.

A program that has a class for a `Flow.Subscription` and one for a `Flow.Subscriber`, which know each other, needs a line in its [ownership file](#ownership-file). One with only a subscriber does not.

The tests are the library fixture `http-client`, where a server in the program writes down every request, and `fixtures/https`.

### Datagrams and network interfaces

`DatagramSocket`, `DatagramPacket`, `MulticastSocket`, `NetworkInterface` and `InterfaceAddress` have their methods of Java 17, with the same results, exceptions and messages. So have `Inet6Address.getScopedInterface` and `getByAddress` with an interface.

- One socket takes IPv4 and IPv6, and has the sizes and options that it has in Java. `StandardSocketOptions.IP_MULTICAST_IF` works too.
- `disconnect` keeps the address, the options and the groups of a socket, though macOS forgets them.
- `NetworkInterface` lists the interfaces that have addresses, in the order of Java. macOS has none inside of others, so `getSubInterfaces` is empty and `getParent` is null.
- macOS hides the addresses of devices from programs that it does not trust. In a program that zjar builds, `getHardwareAddress` of a real device then returns `02:00:00:00:00:00`, where Java returns the real one.

`DatagramSocketImpl` and its factory are refused.

The tests are the library fixtures `datagrams`, `multicasts` and `network-interfaces`. They only use the interface of the computer itself.

#### Channels of sockets

`SocketChannel`, `ServerSocketChannel`, `DatagramChannel` with `MembershipKey`, `Pipe`, `Selector` and `SelectionKey` have their methods of Java 17, with the same results, exceptions and messages. So have the sockets that `socket()` of a channel returns, and the classes of `java.nio.channels.spi`.

- With and without waiting, and with a selector, which waits with `kqueue`. `Selector.wakeup`, a time limit and an interrupt end its waiting.
- If another thread closes a channel that waits, it throws an `AsynchronousCloseException`. If another thread interrupts it, the channel is closed and it throws a `ClosedByInterruptException`.
- `DatagramChannel.join` with a sender works on a channel of `StandardProtocolFamily.INET`, and is an `UnsupportedOperationException` on others, as in Java on macOS. So is `MembershipKey.block`.
- A key holds its channel and a selector holds its keys, but a key does not hold its selector. So a selector that the program no longer refers to is gone, and `key.selector()` then returns null.
- An attachment that leads back to its key, or to the selector, is a cycle. If the program does that, name the field `weak` in the [ownership file](arc-weak-policy.md).

These differ:

- `StandardProtocolFamily.UNIX` ends the program with exit status 70 and a message that says what is missing.
- A channel that has a key is closed at once by `close`. Java waits for the next `select`.
- `supportedOptions` does not have the options of `jdk.net`, nor `SO_OOBINLINE` and `IP_DONTFRAGMENT`.
- `getClass` of a channel gives the name of a class of zjar, not one of `sun.nio.ch`.

`AbstractInterruptibleChannel.begin` and `end` are refused, for channels that the program writes itself. So are asynchronous channels.

The tests are the library fixtures `socket-channels`, `datagram-channels`, `pipes`, `selectors` and `channel-threads`.

### Checksums, digests and compressed files

These classes have their methods of Java 17, with the same results, exceptions and messages:

- `java/util/Base64`, `HexFormat` and `UUID`.
- `java/util/zip`: `CRC32`, `CRC32C` and `Adler32`, `Deflater` and `Inflater`, the streams that compress, expand or sum up, `GZIPInputStream` and `GZIPOutputStream`, and `ZipEntry`, `ZipInputStream`, `ZipOutputStream` and `ZipFile`. `Deflater` makes the choices of zlib 1.3.2, which the pinned Java has, so that the compressed bytes are the same ones, for each level and strategy.
- `java/security/MessageDigest` with `DigestInputStream` and `DigestOutputStream`. A class of the program can extend `MessageDigest`. `getInstance` knows MD2, MD5, SHA-1, SHA-2, SHA-3 and SHAKE by the names that Java has for them, also by their numbers, as `2.16.840.1.101.3.4.2.1`.
- `java/util/Observable` and `Observer`, `EventObject` and `EventListenerProxy`.

All of them are in Java, so nothing else is linked. A program built with `--opt speed` compresses in about twice the time of Java, expands and makes a SHA-256 in about three times, and with `--opt none` in ten times that.

These things differ from Java:

- `MessageDigest` has no providers, and its `toString` always names `SUN`, as Java's does.
- A `ZipFile` that was closed gives a `ZipException` where Java's streams can give a `NullPointerException` from the inside of its class.
- Base64 or hexadecimal text that is longer than an array can be ends in a `NegativeArraySizeException`, where Java throws an `OutOfMemoryError`.
- A damaged archive whose long numbers are negative can give another exception.

The tests are the library fixtures `base64`, `hex-format`, `uuids`, `digests`, `deflate`, `inflate`, `inflate-headers`, `compressed-streams`, `gzip-members`, `zip-streams`, `zip-files`, `zip-checks` and `observers`, most of them with random and damaged bytes.

### JAR files

`java/util/jar` is there: `JarFile`, `JarEntry`, `JarInputStream`, `JarOutputStream`, `Manifest`, `Attributes` with its `Name`, and `JarException`. Manifests are read and written byte for byte as in Java, with its limits for the length of a line and its exceptions. A `JarFile` with `Multi-Release: true` gives the entry of the version that the program asks for. These files are data for the program: it cannot load classes from them.

These things differ from Java:

- Signatures are not checked. A program that opens a signed JAR to check it, as is the default, stops when it reads an entry of a `JarFile` or gets to the signature in a `JarInputStream`, and says `zjar: not supported: the signature of a JAR file`. With `verify` as `false` it goes on as in Java.
- `JarEntry.getCertificates` and `getCodeSigners` are refused.
- Java writes a warning to the standard error output when a section of a manifest has a name twice. zjar only takes the last value, as Java does.

The tests are the library fixtures `jar-manifests`, with random manifests, `jar-files` and `jar-stops`, and the refusal `jar-certificates`.

### Collections

`java/util/ArrayList` has all its methods of Java 17. Its iterators, list iterators and sublists are there too, and so are the interfaces `Iterable`, `Iterator`, `ListIterator`, `Collection`, `List` and `RandomAccess`, and `AbstractCollection` and `AbstractList`, which a class of the program can extend. A loop `for (String s : list)` works for each of them. The exceptions have Java's messages, also a `ConcurrentModificationException`, and come when Java's come.

`List.of`, `List.copyOf` and `Arrays.asList` return lists of the same classes as in Java. Those of the first two have no `null` and refuse every change with an `UnsupportedOperationException`. The one of `asList` writes through to its array.

`java/util/HashMap` and `java/util/HashSet` have all their methods of Java 17, and so have `Map`, `Map.Entry`, `Set`, `AbstractMap` with its two classes of entries, and `AbstractSet`. The entries come in the order of Java, because the hash codes decide it and the table has the same size.

`java/util/LinkedHashMap` and `java/util/LinkedHashSet` keep the order in which the entries came, or with `accessOrder` the one in which they were used. A subclass can override `removeEldestEntry`, as a cache does.

`java/util/Collections` has the methods that sort, search, shuffle, turn, fill, copy and compare lists, `min`, `max`, `frequency`, `disjoint`, `addAll`, `nCopies`, `asLifoQueue`, `reverseOrder`, `enumeration`, `list` and `newSetFromMap`, the empty lists, sets, maps and iterators, those with one element, and the unmodifiable, synchronized and checked views of all collections and maps. `java/util/Enumeration` is there too.

A synchronized view locks itself, and the views that it gives, as `subList` and `keySet`, lock the one that they came from. An iterator or a stream of it locks nothing, as in Java: the program does that.

`java/util/ArrayDeque`, `java/util/LinkedList` and `java/util/PriorityQueue` have all their methods of Java 17, and so have `Queue`, `Deque`, `AbstractQueue` and `AbstractSequentialList`. A `PriorityQueue` keeps its elements in the same order as in Java, which a program sees when it prints one.

`java/util/TreeMap` and `java/util/TreeSet` have all their methods of Java 17, and so have `SortedMap`, `NavigableMap`, `SortedSet` and `NavigableSet`. The views of a part, as `subMap` and `headSet`, and those in the other direction work as in Java. The tree has the shape of Java's, so a comparator gets the same questions in the same order.

`java/util/EnumMap` and `java/util/EnumSet` have all their methods of Java 17, and go through the constants in their order. `java/util/Vector` and `java/util/Stack` have them too, also the capacity that a program can ask for. Their `synchronized` methods lock them.

`java/util/BitSet` has all its methods of Java 17. So have `java/util/Hashtable` and `java/util/Dictionary`, in the order of Java, and `java/util/IdentityHashMap`, whose order is another one in each run of Java and in zjar the one in which the keys came.

`java/util/Properties` reads files with `load` from bytes or characters, with all escapes, and has `list` and the methods for defaults. Its order is Java's. `store` and `save` write what Java writes, with the date in its second comment. `storeToXML` and `loadFromXML` (`library/properties-xml`) write and read the small part of XML that Java reads here, with its encodings, messages and mistakes: for instance, an entry ends with the first element in it.

`java/util/concurrent/ConcurrentHashMap` and `ConcurrentMap` have all their methods of Java 17, also `reduce`, `search` and `forEach` with a threshold. The entries come in the order of Java. An iterator sees the changes that it sees in Java, and a function that changes the map while it computes a value for it gets the same `IllegalStateException: Recursive update`. Two threads never compute a value for the same key at the same time. A `reduce`, `search` or `forEach` does all its work in the thread that calls it.

`Set.of`, `Set.copyOf`, `Map.of`, `Map.ofEntries`, `Map.copyOf` and `Map.entry` have no `null` and refuse every change. Their order is another one in each run of Java. In zjar it follows from the hash codes.

These classes are written in Java ([[Build#Library JAR]]) and compiled like those of the program. Some things follow from that:

- A list that is part of a possible cycle needs an answer in the [ownership file](#ownership-file). `java/util/ArrayList.elements:[Ljava/lang/Object;` in a `PossibleCycle` message is the array with the elements. zjar tells apart the lists that different instructions make, so a list of lists needs no answer. A tree whose nodes have a list of children and a `parent` needs `parent` weak and `acyclic` for the nodes. A list to which the program adds the list itself needs `acyclic [Ljava/lang/Object;`.
- The entries of a `HashMap` or a `TreeMap` do not refer to each other, so only the keys and values can lead back to the map: `java/util/HashMap$Node.key` and `value`, or `java/util/TreeMap$Node.key` and `value`, in the message. The same goes for `java/util/Hashtable$Node` and `java/util/concurrent/ConcurrentHashMap$Node`.
- Nor do the elements of a `LinkedList`, `ArrayDeque` or `PriorityQueue`. Their arrays are `java/util/LinkedList.items`, `java/util/ArrayDeque.elements` and `java/util/PriorityQueue.queue`.
- A stack trace leaves out their methods, like all of `java.base`.

These things differ from Java:

- A list that grows past the largest array ends in a `NegativeArraySizeException` or without memory, where Java throws an `OutOfMemoryError`.
- The order in a `HashMap` can be another one where Java makes a tree: when more than seven keys share one bucket of a table with 64 or more. It needs many keys with the same or nearly the same hash code.
- `keySet`, `values`, `entrySet` and `descendingMap` of a map return a new object in each call, and Java mostly the same one. They are equal, but not `==`.
- An iterator of an `ArrayDeque` that the program changes while it runs can return other elements than in Java. Neither promises a `ConcurrentModificationException`.
- The objects of `Set.of` and `Map.of` with one or two elements have the class of those with more, and an `EnumSet` of more than 64 constants the class of those with fewer.
- The memory that a list keeps for later elements can have another size. A program cannot see it.

These are refused: the methods named above, and all other collections and maps.

The tests are the fixtures in [fixtures/collections](../fixtures/collections/), the uncaught exceptions `list-index` and `list-changed`, and the refusals `list-tree`, `list-of-itself`, `as-list-of-itself` and `map-of-itself` in [fixtures/negative](../fixtures/negative/).

### Optional values and joined texts

`java/util/Optional`, `OptionalInt`, `OptionalLong` and `OptionalDouble` have all their methods of Java 17. `java/util/StringJoiner` and `java/util/StringTokenizer` are complete. Their exceptions have Java's messages. They are written in Java, like the [collections](#collections).

The tests are the fixtures [`collections/optional`](../fixtures/collections/optional/src/com/example/Main.java) and [`collections/joined-text`](../fixtures/collections/joined-text/src/com/example/Main.java).

### References

`java.lang.ref` has `WeakReference`, `SoftReference`, `PhantomReference`, `ReferenceQueue` and `Cleaner`, and `java/util/WeakHashMap` uses them. JLS 12.6.1 and 12.6.2 say when an object can go. zjar [counts references](#objects), so this happens earlier than on a JVM:

- An object is freed when nothing refers to it any more, and its references are cleared and in their queues at once, without `System.gc()`. That can be right after the last use of a local variable. `Reference.reachabilityFence` keeps the object until then, as in Java.
- A `SoftReference` goes at the same time as a weak one. A cache with soft references so keeps only what is in use elsewhere.
- A `Cleaner` runs an action in its thread, as in Java, soon after the object is freed. As in Java, the actions of objects that are still there when the program ends do not run.
- Constants, objects of `Class` and small boxed numbers never go.

`WeakHashMap` gives its entries in the order of Java. Only the place of the key `null` is another one in each run, there as here. As in Java, an entry whose value refers to its key stays.

An object with references in both directions is [no cycle](#ownership-file) if one of them is a `WeakReference`, so a program can also use one in place of a weak field.

A program without these classes pays nothing for them. The tests are the fixtures `library/references`, `collections/weak-hash-map` and `threads/cleaner`. They call `System.gc()` until an object is gone, since Java needs that.

### Atomic values

`java/util/concurrent/atomic` has all its classes of Java 17 with all their methods. The three field updaters find a field of a class of the program by its name, with the checks of Java; for a field of a class of Java they stop the program. Only one [thread](#threads) runs at a time, so a weak comparison never fails without a reason. The simple ones are also what a lambda can count with.

An `AtomicReference` that can hold an object that leads back to it needs an answer for `java/util/concurrent/atomic/AtomicReference.value` in the [ownership file](#ownership-file).

The tests are the fixtures [`library/atomics`](../fixtures/library/atomics/src/com/example/Main.java) and `reflect/field-updaters`.

### Streams

`java/util/stream` has `Stream`, `IntStream`, `LongStream`, `DoubleStream` and `BaseStream` with all their methods of Java 17, `StreamSupport`, `Collector` and `Collectors`. They come from collections, arrays, `Optional`, the methods `chars`, `codePoints` and `lines` of texts, `BufferedReader.lines`, and from `Spliterator`, `Spliterators` and `PrimitiveIterator`, which a class of the program can use and implement too. `IntSummaryStatistics` and those for `long` and `double` are complete. All are written in Java, like the [collections](#collections).

An element goes through the operations at the same time as in Java, so what `peek` prints and how many elements a `limit` or a `findFirst` asks for is the same. So are the sums of `double` values, the characteristics and sizes that a `Spliterator` tells, and the exceptions with their messages.

These things differ from Java:

- A parallel stream works in the thread that calls it and in the order of its elements. Java promises no order there, only that the result is the same.
- `trySplit` returns null for more spliterators: those of the maps and sets, and those of a stream with operations.
- The classes behind the interfaces have other names.

A `Collector` that many streams share, or a method of the program that passes every collector on, makes the search for [cycles](#ownership-file) less exact, as it does for any object.

The streams of `Pattern`, `Matcher` and `Random` are there too.

The tests are the fixtures in [fixtures/streams](../fixtures/streams/).

### Methods for arrays

`java/util/Arrays` has these methods. Where Java has a form for a part of the array, from an index to another, zjar has it too. The exceptions for wrong arguments have Java's messages and come in Java's order.

- For arrays of each primitive type: `toString`, `hashCode`, `equals`, `mismatch`, `compare`, `fill`, `copyOf` and `copyOfRange`. For all but `boolean[]` also `sort`, `parallelSort` and `binarySearch`, for `byte[]`, `short[]`, `int[]` and `long[]` also `compareUnsigned`, and for `int[]`, `long[]` and `double[]` also `setAll` and `parallelSetAll`.
- For arrays of objects: `toString`, `hashCode`, `equals`, `fill`, `copyOf`, `copyOfRange`, `sort`, `parallelSort` and `binarySearch` with and without a `Comparator`, `setAll`, `parallelSetAll`, `deepToString`, `deepHashCode` and `deepEquals`.

The methods whose names begin with `parallel` do their work in the thread that calls them. Java allows that.

Sorting objects is stable. Up to 31 elements, it compares the same elements in the same order as Java, so a comparator that prints or throws does so at the same time. With 32 or more, zjar sorts both halves and merges them, where Java looks for parts that are already sorted. The result is the same if the comparator keeps to its contract. These things can differ from Java then:

- the order in which the comparator is called, and so which of several exceptions comes first and where the elements are after it. None is lost.
- a comparator that contradicts itself gives some order. Java can throw an `IllegalArgumentException` with the message "Comparison method violates its general contract!", but does not promise to.

[`asList`](#collections), `stream` and `spliterator` are there too ([streams](#streams)).

`compare`, `mismatch` and `equals` for arrays of objects, with a `Comparator` and without, `copyOf` and `copyOfRange` with a class, and `parallelPrefix` are there too. `parallelPrefix` goes from the first element to the last in one thread, so a function that prints is called in another order than in Java.

`System.arraycopy` copies between any two arrays, also within one array. It throws what Java throws, with the same message, for null, for something that is no array, for types that do not fit and for places outside of the array. If an element does not fit the other array, those before it are copied (JLS 10.5 has the same check for one element). One message can differ: for arrays of two types where no object of the program has the one, zjar can say that an element does not fit where Java says that the types do not.

The tests are the fixtures [`library/arrays`](../fixtures/library/arrays/src/com/example/Main.java), [`library/array-parts`](../fixtures/library/array-parts/src/com/example/Main.java), [`library/array-sorting`](../fixtures/library/array-sorting/src/com/example/Main.java) and [`library/array-errors`](../fixtures/library/array-errors/src/com/example/Main.java), and the refusals `arrays-*` in [fixtures/negative](../fixtures/negative/).

### Casts and instanceof

`checkcast` and `instanceof` take a class or an interface in the JAR, `java/lang/Object`, `java/lang/String`, another class of the JDK that zjar has or an [array](#arrays) that zjar supports.

- Null passes every cast, and `instanceof` gives 0 for it (JVMS 6.5). An array of objects has the types of all arrays that can hold what it holds.
- An object that does not pass ends the program with the message of Java 17. It names both classes and their [modules](#modules). Without a module path these are those of `java -jar`:

```text
Exception in thread "main" java.lang.ClassCastException: class com.example.Base cannot be cast to class com.example.Derived (com.example.Base and com.example.Derived are in unnamed module of loader 'app')
```

- Neither instruction initializes the class. It is found and its access checked when zjar compiles, also where Java would not look because every object there is null. A class that is not accessible is malformed input (`IllegalAccess`).
- A cast to any other class, as `ModuleLayer` or `ModuleLayer[]`, is refused (`UnsupportedType`).

All classes are known when zjar compiles, so each check has a set with one bit for each class and each type of array that it makes. The type of an object holds the number of its bit. The type of an array points to the set of what it can hold.

The tests are [the object fixture](../fixtures/objects/) `casts`, [the failing programs](../fixtures/throws/) `cast-*` and the refusals `cast-*` and `instanceof-objects` in [fixtures/negative](../fixtures/negative/).

### System

`java/lang/System` has [`out`, `err`](#printing), [`in`](#streams-of-bytes), [`arraycopy`](#methods-for-arrays) and these methods:

- `exit` ends the program at once with the last eight bits of its argument as the exit code. As in Java, no `finally` block runs. Objects that are left then are not reported as leaks.
- `nanoTime` counts from the start of the computer and stands still while it sleeps, as in Java on macOS. `currentTimeMillis` is the time of the system clock.
- `identityHashCode` gives what `hashCode` of `Object` would, and 0 for null.
- `lineSeparator` gives `"\n"`.
- `gc` does nothing: an object is freed when the last reference to it goes.
- `getSecurityManager` gives null, and there is no `setSecurityManager`. A class of the program can extend `SecurityManager`, but its methods stop the program with exit status 70, all but `getThreadGroup`: Java would ask a policy, and there is none. `AccessController.doPrivileged` runs the action, without a context.
- `getenv` gives a variable of the environment, or all of them in a map that cannot be changed. It is the environment at the time of the first call. The map has the order of Java if the names are ASCII.
- `getProperty`, `setProperty`, `clearProperty`, `getProperties` and `setProperties` work as in Java, and so do `Integer.getInteger`, `Long.getLong` and `Boolean.getBoolean`.

A compiled program has no Java around it, so it has only these properties:

| Property | Value |
| --- | --- |
| `os.name`, `os.arch`, `os.version` | `Mac OS X`, `aarch64` and the version of macOS, as in Java |
| `user.name`, `user.home`, `user.dir`, `java.io.tmpdir` | As in Java: from the account and the system, not from `USER`, `HOME` and `TMPDIR` |
| `file.separator`, `path.separator`, `line.separator` | `/`, `:` and a line feed |
| `file.encoding`, `native.encoding` | `UTF-8` |
| `java.version`, `java.specification.version`, `java.vm.specification.version` | `17`: the version of Java that the program was written for |
| `java.class.version` | `61.0` |
| `java.vendor`, `java.vm.name` | `zjar` |
| `java.class.path` | Empty: the classes are in the program |

Every other one is null until the program sets it, also `java.home` and `user.language`, which Java always has. There is no option such as `-Dname=value`: all arguments go to `main`.

`Runtime` has `getRuntime`, `exit`, `halt`, `addShutdownHook`, `removeShutdownHook`, `gc`, `availableProcessors`, `maxMemory`, `totalMemory`, `freeMemory`, `runFinalization`, which does nothing, and `exec` ([processes](#processes)). `maxMemory` is the memory of the computer, as nothing else limits the program, and `totalMemory` is what the program has from the system. Java gives other numbers for these. `Runtime.version` is `17`, without the numbers of an update or a build, and `Runtime.Version` has all its methods.

`SIGTERM`, `SIGINT` (Ctrl-C) and `SIGHUP` end a program as in Java: its shutdown hooks run, in a thread named after the signal the program waits for them, the files of `deleteOnExit` go, and the exit status is 143, 130 or 129. A second signal changes nothing. A signal that was ignored when the program started, as with `nohup`, stays ignored. `halt` does none of this. `SIGQUIT` ends a program at once; Java prints the stacks of its threads and goes on.

`System.console` gives a `java/io/Console` when a terminal is both the input and the output, and otherwise null. It has all its methods. What someone types for `readPassword` is not shown, and a signal that ends the program then leaves the terminal as it was.

`System.getLogger` gives a [logger](#logs), `mapLibraryName` the name of a library on macOS, and `inheritedChannel` null. Every other method of the two, as `System.load` and `Runtime.load`, is refused (`UnsupportedInvoke` or `UnsupportedSignature`).

The tests are the fixtures [`library/system-properties`](../fixtures/library/system-properties/src/com/example/Main.java), `library/runtime-version`, with random texts of versions, `library/old-calls`, `library/system-methods` and `library/security-stops`, the programs `fixtures/console` and `fixtures/signals`, which `scripts/fixtures.sh` runs at a terminal and sends signals, and the refusals `system-method` and `runtime-load`.

#### Processes

A program can start other programs, talk to them and wait for them: `ProcessBuilder` with `startPipeline` and all kinds of `Redirect`, `Runtime.exec`, `Process`, `ProcessHandle` and `ProcessHandle.Info` have all their methods. They are written in Java ([[Build#Library JAR]]), by zjar's own code, and start a program with `posix_spawn`. There is no helper program as Java has it.

- The other program gets its three streams, the directory and the environment, and no other open file. A name without `/` is looked for in the `PATH` of the program that starts it, as Java does. The errors have the texts of Java, as `Cannot run program "x": error=2, No such file or directory`.
- What another program wrote stays readable after it ended.
- An exit value is that of the program, or 128 and the number of the signal that ended it.
- Threads go on while one waits for a process or reads what it writes. An interrupt ends `waitFor`. `onExit` has a thread that waits.
- `ProcessBuilder.environment()` and `System.getenv()` have the same order as in Java. The class of the first has another name.
- `ProcessHandle.Info` says of the processes of other users what macOS tells: their name, and not their command or arguments.
- A process that is still running when the program ends goes on, as in Java.

The tests are the library fixtures `processes`, `process-builders`, `process-errors`, `process-handles` and `process-threads`. Their sandbox allows the programs of the system and still no Java.

### Arrays and marker interfaces

`java/io/Serializable` and `java/lang/Cloneable` have no methods. The classes of [the library](#math-and-objects) that implement them in Java 17 do so here, and so does every array (JLS 10.7; JVMS 4.10.1.2 and 6.5, `checkcast`, `instanceof`, `aastore`).

- An array can be held where one of the two is wanted, and `int[][]` is also a `Serializable[]` and a `Cloneable[]`. So the elements of a `Serializable[]` can lead back to it: if they change [late](#fields-that-are-set-once), the array needs an answer in the [ownership file](#ownership-file) (`PossibleCycle`).

The tests are `fixtures/library/markers` and `fixtures/negative/marker-cycle`.

### Monitors

- `monitorenter` waits until no other thread has locked the object, and so does a `synchronized` method for its object or its class. Both throw a `NullPointerException` for null, with the message of Java 17.
- `monitorexit` throws an `IllegalMonitorStateException` for an object that the thread has not locked. An object can be locked more than once (JVMS 6.5).
- A locked object is not freed.
- The rules for structured locking (JVMS 2.11.10) are not enforced, which the specification allows. Java 17 throws an `IllegalMonitorStateException` when a method returns and has not unlocked an object, or unlocks one that its caller has locked. `javac` never produces such code.
- `wait`, `notify` and `notifyAll` work as in Java, also with a time and with an interrupt.

`synchronized (Main.class)` locks the [class object](#class-objects).

The tests are the fixtures [`monitors`](../fixtures/exceptions/monitors/src/com/example/Main.java), [`monitor-pairs`](../fixtures/exceptions/monitor-pairs/Gen.java) and [`threads`](../fixtures/threads/threads/src/com/example/Main.java).

### Threads

Each `java/lang/Thread` is a thread of the system, but only one of them runs code of the program at a time. It has the turn until it waits, sleeps or reads and writes, or until another one has waited for 5 to 10 milliseconds. Then it gives the turn away at the next round of a loop or the next call of a recursive method. So a program with threads is not faster than one without, but threads that wait for something do not hold up the others.

That keeps the [counts of references](arc-weak-policy.md) as simple as in one thread, and no thread sees the writes of another one late or in another order. This is more than the memory model of Java asks for (JLS 17.4). A program with a data race can so behave better than in Java, never worse. A program without `Thread` has no trace of all this.

These work with all their methods of Java 17 but those named below:

- `Thread` with names, priorities, groups, daemons, `join`, `interrupt`, states, stack traces of other threads, `getAllStackTraces` and handlers for uncaught exceptions; `ThreadGroup`, `ThreadLocal`, `InheritableThreadLocal`, and `Runtime.addShutdownHook`. The program ends when the last thread that is no daemon does.
- `java/util/concurrent/locks`: `ReentrantLock`, `ReentrantReadWriteLock`, `StampedLock`, `LockSupport`, `Condition`, `AbstractQueuedSynchronizer`, `AbstractQueuedLongSynchronizer`
- `java/util/concurrent/atomic`: [atomic values](#atomic-values), arrays of them, adders and accumulators
- Queues: `ArrayBlockingQueue`, `LinkedBlockingQueue`, `LinkedBlockingDeque`, `PriorityBlockingQueue`, `DelayQueue`, `SynchronousQueue`, `LinkedTransferQueue`, `ConcurrentLinkedQueue`, `ConcurrentLinkedDeque`
- Other collections: `ConcurrentHashMap`, `ConcurrentSkipListMap`, `ConcurrentSkipListSet`, `CopyOnWriteArrayList`, `CopyOnWriteArraySet`
- `Semaphore`, `CountDownLatch`, `CyclicBarrier`, `Phaser`, `Exchanger`
- `ThreadPoolExecutor`, `ScheduledThreadPoolExecutor`, `ForkJoinPool` with `RecursiveTask`, `RecursiveAction` and `CountedCompleter`, `Executors`, `ExecutorCompletionService`, `FutureTask`, `CompletableFuture`, `Flow`, `ThreadLocalRandom`, `TimeUnit`
- `java/util/Timer` and `TimerTask`

They are written in Java, like the [collections](#collections), and locks and queues wait in the order in which the threads came.

These can keep objects until the program ends, because [nothing looks for circles](arc-weak-policy.md). In Java they would be freed:

- A thread that is made but never started, if what it works for refers to it.
- A pool that is never shut down, a timer that is never cancelled, and a future that nobody completes, if their tasks refer to them.
- What a `ThreadLocal` holds, until the thread ends or calls `remove`.

A field that leads from a class of the program to a thread and back is a possible cycle and needs an answer in the [ownership file](#ownership-file), as any other. In the library a field does not count for that if it is emptied when the thread, task, lock or pool is done with it.

These things differ from Java:

- Which thread comes next is another choice than Java's. Neither promises one.
- `ConcurrentSkipListMap` is a tree with a lock. Its iterators see changes as Java's do.
- A `ForkJoinTask` that failed in another thread throws the same exception from `join`. Java often makes a second one of the same class, with the first as its cause.
- A `Reader` or `Writer` of the program that sets `lock` still locks itself in the methods that it inherits.
- The names of [lambda classes](#lambdas) differ, also in the text of a pool that refuses a task.
- An uncaught exception in a thread is reported with the thread's name and without the methods of `java.base`, like [any other](#stack-traces).

`ThreadGroup` has its old methods too: `destroy`, `list`, and what counts and lists groups (`threads/groups`).

These are refused: `stop`, `suspend` and `resume` of `Thread` and `ThreadGroup`, `SubmissionPublisher`, the constructor of `ForkJoinPool` with ten arguments and the methods of `Executors` for access control.

The tests are the fixtures in [fixtures/threads](../fixtures/threads/) and the refusals `thread-cycle` and `thread-stop`.

### Strings

A program can use string constants and the arguments of `main` as values of type `java/lang/String`: in locals, arguments, results, fields and arrays, with `==`, casts and `instanceof`, with `+` and in `println(String)`.

- `ldc` and `ldc_w` of the same characters give the same object in every class (JVMS 5.1, `CONSTANT_String_info`), and so does a `ConstantValue` attribute (JVMS 4.7.2).
- A string holds the UTF-16 units of the class file. A half of a surrogate pair stays as it is.
- `main` gets the arguments of the command line, without the name of the program. They are read as UTF-8, whatever the locale. Bytes that are not UTF-8 become U+FFFD, as many as in Java. The options of the `java` command, as `-D` or `-ea`, are arguments like others.

These methods of `String` are there, with the results and exceptions of Java 17:

- `length`, `isEmpty`, `isBlank`, `charAt`, `equals`, `hashCode`, `compareTo` and `toString`
- `indexOf`, `lastIndexOf`, `startsWith`, `endsWith`, `contains`, `contentEquals` and `regionMatches`
- `toUpperCase`, `toLowerCase`, `equalsIgnoreCase` and `compareToIgnoreCase` ([characters](#characters))
- `substring`, `subSequence`, `trim`, `strip`, `stripLeading`, `stripTrailing`, `concat`, `repeat`, `indent`, `stripIndent`, `translateEscapes`, `transform`, both forms of `replace` and `join` of a `CharSequence...` or of an `Iterable`, such as a list
- `toCharArray`, `getChars`, `copyValueOf` and [`valueOf`](#text-of-values) of a primitive type, an object or a `char[]`

Where Java 17 returns the string itself or the constant `""` instead of a new string, so does zjar, and `==` shows no difference. A character above U+FFFF is found as the pair of units that it is.

A `switch` on a string needs only `hashCode` and `equals`. The message of a `StringIndexOutOfBoundsException` from `charAt` depends on the string, as in Java: `String index out of range: 3`, or `index 3, length 2` if the string has a character above U+00FF.

`String` implements `java/lang/CharSequence` and `java/lang/Comparable`, and a class of the program can implement them too. `CharSequence` has all its methods.

These constructors of `String` are there: without arguments, and from a `String`, a `char[]`, a part of a `char[]`, a part of an `int[]` with code points, a [`StringBuilder` or `StringBuffer`](#stringbuilder), and a `byte[]` or a part of one, with or without a [charset](#bytes-and-charsets), or with the high half of all characters as an `int`. Each makes a new object, so `new String("a") == "a"` is false, as in Java. A program that compares the object with null or with another reference before its constructor has run is refused (`UnsupportedType`). That is valid bytecode, but `javac` does not produce it.

`split`, `matches`, `replaceAll` and `replaceFirst` take a [regular expression](#patterns).

`chars`, `codePoints` and `lines` give streams. `describeConstable` gives the string itself. Every other method and constructor of `String` is refused (`UnsupportedInvoke`), as `resolveConstantDesc`. `format` and `formatted` are [below](#formats). `String` implements `Comparable`, `CharSequence`, `Constable` and `Serializable`. Its interface `ConstantDesc` is not there: a method that takes one is refused (`UnsupportedSignature`). `CASE_INSENSITIVE_ORDER` is there, and orders as `compareToIgnoreCase` does.

`intern` returns the constant of the program with the same text, or else the first string with this text that it was called for and that is still in use. zjar has all constants from the start (JVMS 5.4 allows that), so `s.intern() == s` is false for a new string `s` whose text is a constant anywhere in the program. Java makes a constant when its instruction first runs, so there it can be true before that, and false for texts that only classes of the JDK contain.

### Patterns

`java/util/regex/Pattern`, `Matcher`, `MatchResult` and `PatternSyntaxException` have all their methods of Java 17. `matches`, `split`, `replaceAll` and `replaceFirst` of `String` use them, with any pattern. They are written in Java ([[Build#Library JAR]]), by zjar's own code: a pattern becomes a list of instructions, and a match keeps the places to go back to in an array. JVMS does not describe them, so the tests compare with Java 17: which patterns are right, the description and the index of an error, the matches and their groups, `hitEnd` and `requireEnd`, and which characters are in the classes with a name.

`\X` matches a grapheme as in Java, and `\N{...}` a character by its name. Only a program with a text that has `\N` has the names, which make it about 750 KB larger. In another program, `Pattern.compile` of such a pattern, for example from a file, throws an `UnsupportedOperationException`.

These are refused with the same exception when the program compiles the pattern: `\b{g}`, since in Java what it matches depends on what the matcher tried before, and the flag `CANON_EQ`. The fixture [`limits`](../fixtures/limits/src/com/example/Main.java) has them.

These things differ from Java:

- Java calls a method for each round of a group as `(?:a|b)*`, so a text with some thousand characters ends in a `StackOverflowError`. zjar finds the match.
- With transparent bounds, `^` or `\A` in a look behind can change what `start()` gives after `matches()` and `lookingAt()` in Java. zjar gives the begin of the region.
- When a repeated group is in another repeated group, as in `(.|(()){2})*`, a group can keep the text of another round than in Java. The match itself is the same, unless the pattern refers to that group. Tests with random patterns found that for one pattern of about 100 000.

A program that uses a pattern is about 400 KB larger, because of the names and tables for the characters of Unicode. A search takes up to 8 times as long as in Java after its compiler has worked on it, and to compile a short pattern takes about a microsecond.

The tests are the fixtures `strings/patterns` and `regex-syntax`, `regex-matching`, `regex-methods`, `regex-edits`, `regex-classes`, `regex-sets`, `regex-scripts` and `regex-more-scripts` in [fixtures/library](../fixtures/library/).

#### Bytes and charsets

`getBytes` and the constructors of `String` from a `byte[]` take a `Charset`, the name of one, or neither. Without one they use UTF-8, as Java 17 does on macOS unless the locale or `file.encoding` says otherwise. The results are those of Java 17 also for what is not valid:

- Half of a surrogate pair, and a character that the charset does not have, become `?`, or U+FFFD in the three forms of UTF-16. A whole pair becomes one `?`.
- Bytes that are not valid give U+FFFD, once or more often as in Java.
- `UTF_16` writes the mark for the order of the bytes (FE FF) in front, except for an empty string, and reads both orders. `UTF_16BE` and `UTF_16LE` take the mark as text.

`java/nio/charset/Charset` has `name`, `displayName`, `toString`, `hashCode`, `equals`, `compareTo`, `canEncode`, `isRegistered` and `defaultCharset`.

`Charset.forName`, `isSupported`, `aliases` and `contains` find and compare charsets by the names and aliases that Java has, in upper or lower case, and `availableCharsets` has all of them. Names work also in `getBytes(String)`, `new String(byte[], String)`, and the constructors of readers, writers, `PrintStream`, `Formatter` and `Scanner`. A name that Java does not have gives the exception of Java.

All 173 charsets of Java 17 on macOS are there, as `windows-1252`, `KOI8-R`, `GB18030`, `Shift_JIS`, the `ISO-2022` family, those of EBCDIC and `x-JISAutoDetect`. Their tables are made from the answers of Java by `scripts/CharsetTables.java`. A program that takes a charset by its name contains all of them, which makes it about 1 MB larger. With the constants of `StandardCharsets` alone it does not. Decoders and encoders work with [buffers](#buffers), [readers](#readers) and [writers](#writers-and-print-streams).

A program can have its own `Charset` with its own `CharsetDecoder` and `CharsetEncoder`, and use it wherever Java takes one. `forName` does not find it, as there is no `CharsetProvider`. Two things differ from Java:

- `Charset.decode` and `encode` make a new decoder or encoder for each call. Java keeps the last ones of each thread, which a program can only see in a charset of its own.
- `getClass` of a charset that is not in `StandardCharsets` is `java.nio.charset.OtherCharset`, not a class in `sun.nio.cs`.

The tests are the fixtures `strings/bytes`, `strings/charsets` and, of the library, `charset-names`, `named-charsets` with every charset, `charset-states` with wrong escape sequences and little room, `charset-users` with the classes that take a charset, and `own-charset`, and the refusal `charset-class`.

#### StringBuilder

`java/lang/StringBuilder` and `java/lang/StringBuffer` have their constructors and these methods, with the results and exceptions of Java 17:

- `append` and `insert` in every form, `appendCodePoint`
- `delete`, `deleteCharAt`, `replace`, `reverse`, `setCharAt`, `setLength`
- `length`, `isEmpty`, `charAt`, `getChars`, `substring`, `subSequence`, `indexOf`, `lastIndexOf`, `compareTo` and `toString`
- `capacity`, `ensureCapacity` and `trimToSize`. The capacity grows by the same steps as in Java

They implement `CharSequence` and `Comparable`, with `chars` and `codePoints`. The methods of `StringBuffer` lock the buffer, as in Java.

These things differ:

- When a program's own `CharSequence` is appended or inserted, zjar calls `charAt` once for each character before it changes the builder. Java changes it while it reads, and can read a character above U+00FF twice. A program sees this only if `charAt` throws in the middle of an `insert`, changes the same builder or counts its calls.
- `StringBuffer.toString` in Java keeps its result until the buffer changes. Appending or inserting an object whose `toString` calls the one of the same buffer, as `b.append((Object) b)` does, makes Java 17 forget the change: the next `toString` returns the old text. zjar returns the new one, which is what the documentation of `append` says.
- For an empty `StringBuffer`, each `toString` returns the constant `""`. In Java only the first one after a change does, and later ones return new strings.

#### Memory of strings

A constant is part of the program's data and is never freed. Its reference count is so high that no program can count it down. The arguments are on the heap and counted [like arrays](#arrays).

#### Text of values

`javac` writes `+` with a string as `invokedynamic` of `StringConcatFactory.makeConcatWithConstants` (JVMS 6.5, `invokedynamic`; 4.7.23). zjar knows this bootstrap method and compiles the instruction to code that puts the text together. It does not run bootstrap methods. The operands are of the eight primitive types, their [wrapper classes](#wrapper-classes) and `String`. For any other object `javac` calls `String.valueOf(Object)` first, which calls its [`toString`](#methods-of-object):

- Each has the text that `String.valueOf` gives in Java 17, and null is `null`.
- The result is always a new string, as in Java, also for `"" + s`.
- For `+=` on a variable of a type above `String`, such as `Object` or `CharSequence`, the call gives its text as this type.
- The instruction pops all operands before it makes text, so they are evaluated from left to right as in Java.

`StringConcatFactory.makeConcat`, which `javac` writes only with `-XDstringConcat=indy`, is compiled the same way. An instruction with other operands, or with more constants than `javac` writes, calls the method of the library as any other [bootstrap method](#bootstrap-methods) (`fixtures/handles/joins`).

#### Printing

`System.out` and `System.err` are objects of `java/io/PrintStream`. A program can keep them in variables, fields and arrays, pass them, compare and cast them. Their `print` and `println` take a primitive type, a `String`, a `char[]` or any other object, and `println` also nothing. When the `toString` of an object returns null, `println` writes `null` and `print` throws a `NullPointerException`, as in Java. `append` writes text too. After `close`, text for the stream is lost, also the report of an uncaught exception. `printf` and `format` are [below](#formats). `System.setOut` and `System.setErr` put [another stream](#writers-and-print-streams), or null, in place of `System.out` and `System.err`. The report of an uncaught exception goes to the stream that is `System.err` then, as in Java.

`write` writes bytes as they are, so the two are also [streams for bytes](#streams-of-bytes). As in Java, single bytes wait until there are 128 of them, or a line ends, or more text or an array of bytes comes, or `flush`. Those that still wait at the end of the program are never written.

A call on a null stream throws a `NullPointerException` with Java's message.

The output is UTF-8, with `?` for half of a surrogate pair. Java does this when the locale is UTF-8 or not set. In another locale, as `LC_ALL=C`, it writes other bytes, and zjar still writes UTF-8. If the first half is at the end of the text of a call, it waits for the next call on the same stream, as in Java: when that starts with the second half, both make one character. A first half that still waits at the end of the program is never written. One that waits in `System.err` when an exception is uncaught becomes `?` before the report.

Each other call writes its text before the program continues. A failed write is ignored, as in Java, also when nobody reads the pipe any more. `checkError` tells of it, and of text after `close`.

The tests are [the string fixtures](../fixtures/strings/), `cast-string`, `half-character`, `char-at*` and `null-string-*` in [the failing programs](../fixtures/throws/) and the refusals `string-*`, `stream-*` and `system-*` in [fixtures/negative](../fixtures/negative/).

#### Streams of bytes

These classes of `java.io` have the public and protected methods and fields of Java 17, apart from what is listed below:

- `InputStream`, `OutputStream`, `FilterInputStream` and `FilterOutputStream`
- `BufferedInputStream`, `BufferedOutputStream`, `ByteArrayInputStream` and `ByteArrayOutputStream`
- `Closeable`, `Flushable`, `IOException` and `EOFException`

They call the methods that a subclass can override as Java does: as often, in the same order and with the same arrays and lengths. So `read(byte[])` of a class that only has `read()` calls that for each byte, and an `IOException` after the first one ends the count instead of the call. `BufferedInputStream` reads as much at a time as in Java, and what `mark` keeps is the same.

A class of the program can extend each of the classes.

`System.in` is a `BufferedInputStream` for the [file](#files) `FileDescriptor.in`, the standard input, unless `System.setIn` puts another stream there. `available` gives the rest of a file and what is there of a pipe or a terminal, and `skip` in a pipe fails with `Illegal seek` if the buffer is empty, unless there is a mark. The messages of an `IOException` are those of the system. When the program starts without a standard input (`<&-`), each call fails with `Bad file descriptor`. Java gives the number to a file of its own then, and the program reads that.

The object that a `FilterInputStream` reads from is a [field that can form a cycle](#objects) only if the program changes `in` later, and so is `out` of a `FilterOutputStream`. `close` of a `BufferedInputStream` sets it to null, which does not count.

These are refused:

- `ObjectInputFilter`, `SerializablePermission` and `FilePermission`.

The tests are the library fixtures `streams`, `stream-sequences`, `stream-null`, `writers` and `standard-input`, which reads its file `input`, and the refusals `stream-*`.

#### Streams of objects

`ObjectOutputStream` writes the bytes that Java writes, and `ObjectInputStream` reads what either of them has written (Java Object Serialization Specification, protocol versions 1 and 2). `ObjectStreamClass`, `ObjectStreamField`, `Externalizable`, `ObjectInputValidation` and the exceptions are there too.

- All of a program's own classes can be in a stream: classes with fields of all types, enums, records, arrays, and those with `writeObject`, `readObject`, `readObjectNoData`, `writeReplace`, `readResolve`, `serialPersistentFields` or `Externalizable`. A class without a `serialVersionUID` gets the number that Java computes from its members.
- A class of the library has the fields of Java in the stream, also where zjar keeps other ones: the collections, big numbers, dates and times, exceptions with their causes, suppressed ones and stack traces, addresses, locks, atomic values and most others. The program stops at an object whose form zjar does not know, with exit code 70: `zjar: not supported: an object of java.text.SimpleDateFormat in a stream of objects`. Those are the lambdas, proxies, `ArrayBlockingQueue`, the tasks of a `ForkJoinPool`, the formats of `java.text`, calendars, `SecureRandom`, and the classes of other modules than `java.base`.
- `annotateClass`, `replaceObject`, `resolveClass`, `resolveObject`, `writeClassDescriptor`, `readClassDescriptor`, the headers, `reset`, unshared objects, `PutField`, `GetField` and `registerValidation` work as in Java.
- A stream that is damaged or ends too early gives the exception of Java, with its message and cause. If it names a class that Java may have and zjar has not, the program stops, as with [`Class.forName`](#reflection). A stream that asks for a huge array ends in an `OutOfMemoryError` in Java, but here in what comes after the length, as an `EOFException`.
- A `ConcurrentHashMap` with many keys in one place of its table can have them in another order after it was read. The order of Java depends on the trees that it makes of them.

An object from a stream can refer to any other one, so nothing in the program says whether a [circle](#objects) is possible. The program is compiled as if there were none, and looks for one itself: once it has opened a stream to read from, each instruction that could close a circle with such an object follows the references of the value first. If they lead back, the program stops: `zjar: not supported: a circle with objects from a stream or from reflection`. Objects that [reflection](#reflection) and [handles](#method-handles) store are checked in the same way. An object that refers to itself through others in the stream stops it as well (`a circle of objects in a stream of objects`). So nothing leaks unseen, but such a store takes as long as there are objects behind the value.

The tests are in [fixtures/serial](../fixtures/serial): `objects`, `values`, `collections`, `concurrent`, `times`, `exceptions`, `streams`, `damaged` with thousands of wrong streams, and `stops`.

#### Other streams

The rest of `java.io` is written in Java ([[Build#Library JAR]]), by zjar's own code:

- `DataInputStream` and `DataOutputStream` with `DataInput` and `DataOutput`, `PushbackInputStream`, `SequenceInputStream`, `LineNumberInputStream`, `StringBufferInputStream`
- `LineNumberReader`, `PushbackReader`, `CharArrayReader`, `CharArrayWriter`, `FilterReader`, `FilterWriter`, `StreamTokenizer`
- `PipedInputStream`, `PipedOutputStream`, `PipedReader` and `PipedWriter`, for two [threads](#threads)
- `RandomAccessFile`
- `InterruptedIOException`, `CharConversionException`, `UTFDataFormatException` and `IOError`

JVMS does not describe them, so the tests compare with Java 17 what a program sees: results, places, line numbers, exceptions with their messages, and the calls that the stream below gets. Two things differ:

- `DataInputStream.readLine` replaces the field `in` after a line that ends with `\r`, as in Java, but not by a `PushbackInputStream`.
- `readUTF` reads into an array of its own, and Java into one that can be longer.

The tests are the library fixtures `data-streams`, `random-access-file`, `more-streams` and `stream-tokenizer`, which reads 20,000 random texts with random settings, and `pipes` in [fixtures/threads](../fixtures/threads/).

#### Files

`java/io/File`, `FileInputStream`, `FileOutputStream`, `FileReader`, `FileWriter`, `FileDescriptor`, `FileFilter`, `FilenameFilter`, `FileNotFoundException` and `SyncFailedException` work as in Java 17 on macOS. They are written in Java ([[Build#Library JAR]]), by zjar's own code, over calls of the system in `src/runtime.c`. JVMS does not describe them, so the tests compare with Java 17 what a program sees: paths and their parts, results, and exceptions with their messages, which are those of the system, as `none (No such file or directory)`.

- `PrintStream`, `PrintWriter`, `Formatter` and [`Scanner`](#scanner) have their constructors with a `File` or the name of one.
- Names of files are UTF-8. A path with the character U+0000 is `Invalid file path`.
- A relative path begins at the directory where the program starts. A later change of the property `user.dir` changes nothing, as in Java.
- `FileDescriptor.in`, `out` and `err` are the standard input, output and error. What goes to a `FileOutputStream` for one of them is written at once.
- `getTotalSpace`, `getFreeSpace` and `getUsableSpace` ask the system, `listRoots` is `/`, and `toURL` is there too.
- `deleteOnExit` deletes when the program ends, also after an uncaught exception or [a signal](#system).

One thing differs: a stream that the program does not close keeps its file open until the program ends. Java closes it when it collects the stream.

The tests are the library fixtures `files`, `file-streams`, `scanner-files` and `strict-decoder`. `getChannel` is [below](#channels).

#### Paths

`java.nio.file` has `Path`, `Paths`, `Files`, `FileSystems.getDefault()` with its `FileSystem`, `PathMatcher` for `glob:` and `regex:`, `DirectoryStream`, `FileVisitor`, `FileStore`, the options and the exceptions. `java.nio.file.attribute` has all its types of Java 17. They work as in Java 17 on macOS, and are written in Java ([[Build#Library JAR]]), by zjar's own code. JVMS does not describe them, so the tests compare with Java 17 what a program sees: results, what is in the files and directories after each call, and exceptions with their messages.

- `Files` creates, deletes, copies and moves files, directories and links, also to another volume, reads and writes them whole, as lines or as streams, and walks through trees of them.
- A directory gives its files in the order of the system, as in Java.
- Names of files that are not ASCII go to the system with letters and marks apart, and come back with both in one, as Java does on macOS. zjar loads CoreFoundation for that, and only then.
- Attributes can be read and set by name, as `posix:permissions` and `unix:ino`, and through the views `basic`, `owner`, `posix`, `unix` and `user`, whose attributes are those that macOS keeps for a file. `getFileAttributeView` gives null for `DosFileAttributeView` and `AclFileAttributeView`, as Java does on macOS.
- `Files.probeContentType` asks macOS, as Java does. It stops the program with `not supported` if the user has a file `.mime.types`, which Java would read first.
- Texts are read and written strictly. What is no text, or what the charset does not have, throws a `CharacterCodingException`. For `readString` it gives the lengths that Java gives there, which are not those of its decoder.
- A stream that the program does not close keeps its file open until the program ends, as for [`File`](#files).

These are refused:

- `WatchService`.
- Other file systems, as one for a ZIP file.

The tests are the library fixtures `paths` for names and matchers, `file-times`, `time-units` for a `FileTime` as an `Instant`, `nio-files`, `nio-walk`, `nio-copy` with 784 copies and moves, `nio-options` with each pair of options, `nio-malformed` for bytes that are no text, `nio-streams` and `file-attributes`, and the refusal `path-uri`. `newByteChannel` is [below](#channels).

#### Buffers

`java.nio` has `ByteBuffer`, `CharBuffer`, `ShortBuffer`, `IntBuffer`, `LongBuffer`, `FloatBuffer`, `DoubleBuffer`, `Buffer`, `ByteOrder` and their exceptions, with all their methods of Java 17: buffers on the heap, of arrays and of text, slices, duplicates, views of bytes as other types, read-only ones, and both orders. They are written in Java ([[Build#Library JAR]]), by zjar's own code. `scripts/Buffers.java` writes the classes for the seven types from one template. JVMS does not describe them, so the tests compare with Java 17 what random calls give and leave, with the exceptions and their messages.

- `allocateDirect` gives a buffer that says that it is direct. Its bytes are in an array that the program cannot see, so it is not faster for files. `toString` names the class that Java has.
- `CharsetDecoder` and `CharsetEncoder` have their methods with buffers, with `CoderResult`, for each [charset](#bytes-and-charsets), and `Charset` has `decode` and `encode`. A program can extend the two classes.
- `MappedByteBuffer` is refused.

The tests are the library fixtures `buffers`, `charset-buffers`, `own-charset` and `buffer-users`.

#### Channels

`java.nio.channels` has `FileChannel`, `Channels`, the interfaces for channels of bytes and their exceptions. A channel comes from `FileChannel.open`, `Files.newByteChannel` or `getChannel` of a `FileInputStream`, a `FileOutputStream` or a `RandomAccessFile`. It has the place in the file in common with that stream, and closing one closes the other. `Channels` makes channels from streams, and streams, readers and writers from channels. [Sockets have channels too](#channels-of-sockets), and what follows is about those of files.

- A thread that is interrupted before it reads or writes gets a `ClosedByInterruptException`, and the channel is closed, as in Java.
- A call that the system lets wait, as a read from an empty pipe, does not end when another thread interrupts it or closes the channel. In Java it does.
- A channel that the program does not close keeps its file open until the program ends, as a stream does.
- `lock` and `tryLock` lock a file or a part of it with `fcntl`, as Java on macOS does, so the locks count between programs too, also between a program of zjar and one of Java. In one program a second lock of the same bytes throws an `OverlappingFileLockException`, whatever channel asks. A thread that waits in `lock` lets the others run. When another thread interrupts it or closes the channel, it waits on. In Java it does not.

These are refused:

- `map`
- Asynchronous channels

The tests are the library fixtures `channels`, with each set of options and random calls on six channels for two files, `file-locks` and `buffer-users`, and the refusals `file-channel` and `mapped-file`.

#### Readers

`java/io/Reader` and `java/io/Writer`, which a class of the program can extend, `InputStreamReader`, `BufferedReader` and `StringReader` work as in Java 17. As for the streams of bytes, that includes which methods they call, how often and with which arrays and lengths, what a mark keeps, and the messages of their exceptions.

`InputStreamReader` decodes with any [charset](#bytes-and-charsets), UTF-8 if the program names none. It asks for up to 8192 bytes at a time, so a second reader for the same stream misses what the first one has. Bytes that are no character give U+FFFD, and a character whose bytes come in parts waits for the rest.

A `CharsetDecoder` from `Charset.newDecoder` tells an `InputStreamReader` what else to do with bytes that are no character: `CodingErrorAction.REPORT`, which it has at first, throws a `MalformedInputException`, and `IGNORE` leaves them out. It has its methods with [buffers](#buffers) too, and the program can have its own. When the input ends inside a character, each later call throws the same exception. In Java it is an `IllegalStateException` then.

`java/lang/Appendable` has its three methods. `Writer`, `StringBuilder`, `StringBuffer` and `PrintStream` implement it.

`java/lang/Readable` has its method `read(CharBuffer)`, and so do all readers.

The field `lock` of `Reader` and `Writer` is the object that Java has there, and the readers and writers lock what Java locks. A class of the program can use it and change it. zjar keeps null for a reader or writer that is its own lock, as an object that refers to itself would never be freed, and gives the object when the field is read.

The tests are the library fixtures `readers`, `reader-buffers`, `reader-sequences`, `reader-lock`, `writer-lock`, `more-streams` for `nullReader` and `nullWriter`, `stream-locks` in [fixtures/threads](../fixtures/threads/), `standard-input-lines` and `appendable`, and the refusal `stream-cycle`.

#### Scanner

`java/util/Scanner` reads a `String`, an `InputStream`, a `Reader` or another `Readable`, a [`File`](#files), a [`Path`](#paths) or a [channel](#channels). In a `File`, bytes that are no character end the input, and `ioException` gives the `MalformedInputException`, as in Java. It has the methods of Java 17: tokens, lines, numbers in each radix, `findInLine`, `findWithinHorizon`, `skip`, delimiters that are [patterns](#patterns), `match`, and the streams `tokens` and `findAll`. It is written in Java ([[Build#Library JAR]]), by zjar's own code. JVMS does not describe it, so the tests compare with Java 17 what each call gives and leaves: the result or the exception with its message, the match, the delimiter, and with which lengths the source is read.

These things differ from Java:

- A scanner begins with the default [locale](#locales), which is `Locale.US` and not the one of the system.
- After a number, `match()` gives the text and its place, but no groups. Java shows there the groups of its own pattern (`groupCount()` is 35 for `nextInt`).
- Of 100,000 random programs of 14 calls, about 13 differ. In nearly all of those a spliterator of `tokens` or `findAll` is used again after it ended or after other calls: Java can then give one more empty match, or another exception.

To read 300,000 numbers of up to six digits with `nextInt` takes about 0.16 s, twice as long as in Java. `BufferedReader` is faster in both.

The tests are the fixtures `scanner`, `scanner-calls` (1,500 random programs of 14 calls), `scanner-input` and `buffer-users` in [fixtures/library](../fixtures/library/).

#### Writers and print streams

`OutputStreamWriter`, `BufferedWriter`, `StringWriter`, `PrintWriter` and `PrintStream` have the public and protected methods and fields of Java 17, apart from what is listed below. A class of the program can extend them. What was said of the [streams of bytes](#streams-of-bytes) is true here too: a stream or writer of the program gets the same calls in the same order, with the same arrays, offsets and lengths, also after one of its methods throws an exception, and `checkError` gives the same answers.

`OutputStreamWriter` encodes with any [charset](#bytes-and-charsets), UTF-8 if the program names none, and keeps up to 8192 bytes. The first half of a surrogate pair waits for the next call, and becomes what stands for a missing character at `close`. The mark for the order of the bytes comes before the first character of `UTF_16`.

A `CharsetEncoder` from `Charset.newEncoder` tells an `OutputStreamWriter` what else to do with half of a pair and with characters that the charset does not have: `CodingErrorAction.REPORT`, which it has at first, throws a `MalformedInputException` or an `UnmappableCharacterException`, and `IGNORE` leaves them out. `canEncode` says beforehand whether there are any. It has its methods with [buffers](#buffers) too, and the program can have its own.

A writer or stream that nobody flushes loses what it still has at the end of the program, as in Java.

The tests are the library fixtures `writers`, which prints each call that a stream or writer gets, `writer-sequences` with 2,000 sequences of calls on writers over each other, `charset-encoders`, `standard-output` for `setOut` and `setIn`, and `standard-output-errors` for wrong arguments and closed streams, also with both streams in one file, and the refusals `writer-cycle`, `stream-method` and `system-err`.

#### Logs

`System.getLogger` gives a `System.Logger` that writes to the logger of `java.util.logging` with its name, as in Java. A program with its own `System.LoggerFinder` is refused.

`java.util.logging` has all its classes but `LoggingMXBean`, `LoggingPermission` and the parts for them: loggers with their parents, levels, filters, the formatters `SimpleFormatter` and `XMLFormatter`, and the handlers for the console, files, streams, memory and sockets. They are written in Java ([[Build#Library JAR]]), by zjar's own code. The Java API documentation is the specification. Where it leaves something open, such as the texts of exceptions, the lines of a file with XML or the names of rotated files, zjar does what Java 17 does.

- The configuration is that of `logging.properties` in Java: a `ConsoleHandler` for the root logger, from `INFO` on. `java.util.logging.config.file` names another file, and `LogManager.readConfiguration` reads one. A configuration can name the handlers, formatters and filters of `java.util.logging`.
- Handlers are closed when the program ends, also after `System.exit`. A `FileHandler` writes its last lines then and deletes its lock file.
- A log line has the class and the method that logged, which zjar finds in the [stack trace](#stack-traces) as Java does.
- `java.util.logging` is in the module `java.logging`. A program with modules can use it if its module reads that one, also through another one such as `java.sql`. Otherwise `build` stops with `IllegalAccess`, where Java throws an `IllegalAccessError`.
- A logger that got a name lives until the program ends. Java can free it when nothing else knows it, and makes a new one with the settings of its parent when the program asks again. A program must not depend on that.
- A level that has a name in the language of the locale stops the program in the languages for which Java has texts, such as German and Japanese ([locales](#locales)).

These stop the program with `not supported`:

- A configuration that names a class of the program: a handler, a formatter, a filter or `config`
- `java.util.logging.config.class` and `java.util.logging.manager`

These are refused:

- `LogManager.getLoggingMXBean` and `updateConfiguration`
- The name of a resource bundle in a program with modules, as for `ResourceBundle.getBundle` ([resource bundles](#resource-bundles)). A `ResourceBundle` can be given.

The tests are the library fixtures `logging`, `logging-configuration`, `logging-handlers`, `logging-files`, `logging-bundles`, `logging-stops` and `system-logger`, the fixture `logging` for modules, and the refusals `logging-bean` and `logger-finder`.

#### Formats

`String.format`, `String.formatted`, `format` and `printf` of `PrintStream` and `PrintWriter`, and `java/util/Formatter` work as in Java 17, with every flag, width, precision and index of an argument, and each conversion, with those for [dates and times](#dates-and-times). So do `Formattable`, which a class of the program can implement, `FormattableFlags` and the exceptions for a wrong format, with their messages and in the order in which Java finds what is wrong. What a formatter writes to gets the same calls in the same order, and an `IOException` from it is kept for `ioException`.

Numbers have the digits of Java 17, which are not always those of the exact value: a `double` has the shortest digits that `Double.toString` gives, zeros after them, and rounding of a half upwards. `%a` rounds to even, as in Java. A [`BigInteger` or `BigDecimal`](#big-numbers) has all its digits; `%x` and `%o` show a negative `BigInteger` with a sign.

- A program has the code for `%t` and `%T` only if a text in its classes has such a conversion, or a `%` that ends the text or is followed by an inserted value. Otherwise a date in a format that the program makes or reads when it runs stops it with exit status 70 and a message on stderr, ``zjar: a format has %tY, but no text in the classes of the program has `%t` ``. This code has the zones and their names and adds 1.7 MB to the executable.
- A format without a locale is made for the default [locale](#locales), which is `Locale.US` and not the one of the system.

The tests are the library fixtures `format` for each conversion and each kind of wrong format, `format-random` with 30,000 random formats, `format-big` for big numbers, `format-dates` for `%t`, `format-argument` for a format from the command line, and `formatter` for the calls.

### Exceptions

`try`, `catch`, `finally` and `throw` work as in JVMS 2.10 and 6.5 (`athrow`), for the exceptions of a `throw` and for those that instructions throw. The first entry of the method's table that covers the instruction and matches the class wins. If none does, the frame's references are released and the exception goes to the caller.

A program can throw and catch its own subclasses and these classes of `java.base`:

- `java.lang`: `Throwable`, `Exception`, `CloneNotSupportedException`, `InterruptedException`, `RuntimeException`, `ArithmeticException`, `ArrayStoreException`, `ClassCastException`, `IllegalArgumentException`, `NumberFormatException`, `IllegalMonitorStateException`, `IllegalStateException`, `IndexOutOfBoundsException`, `ArrayIndexOutOfBoundsException`, `StringIndexOutOfBoundsException`, `NegativeArraySizeException`, `NullPointerException`, `UnsupportedOperationException`, `Error`, `AssertionError`, `LinkageError`, `ExceptionInInitializerError`, `IncompatibleClassChangeError`, `NoSuchFieldError`, `NoClassDefFoundError`, `VirtualMachineError`, `StackOverflowError`
- `java.io.IOException`, `java.io.EOFException`, `java.io.UncheckedIOException`, `java.util.NoSuchElementException` and `java.util.ConcurrentModificationException`, and those for [formats](#formats)
- The others of `java.lang`, as `ReflectiveOperationException` with its subclasses, `SecurityException`, `InternalError`, `OutOfMemoryError` and the errors of linking.
- `GeneralSecurityException`, `PrivilegedActionException`, `NoSuchAlgorithmException` and `DigestException` of `java.security`, `ZipException` and `DataFormatException` of `java.util.zip`, `JarException` of `java.util.jar`, `MissingResourceException`, `IllformedLocaleException`, `TooManyListenersException` and `ServiceConfigurationError` of `java.util`

They have the public and protected constructors of Java 17 that take nothing, a message, a cause, a message and a cause, or an index, those of `AssertionError` for an object and for primitive types, and the protected ones that take two `boolean`s. `getMessage`, `getLocalizedMessage`, `getCause` and `toString` give what they do in Java, also for the exceptions that instructions throw. A subclass can override each of them, and they are called where Java calls them: a constructor calls `fillInStackTrace` before it sets the message, the message of an exception that is made from a cause alone is what `toString` of the cause returns, and the report below calls `toString` and `getCause`. An exception holds its cause. That is one more way to form a [cycle](#objects), through a field of the program that can hold an exception.

`addSuppressed`, `getSuppressed` and `initCause` work as in Java, with its messages for an exception that gets itself, null or a second cause. So `try` with resources works, for classes that implement `java/lang/AutoCloseable` or `java/io/Closeable`, and for the streams [of text](#printing) and [of bytes](#streams-of-bytes).

With these methods, exceptions can hold each other in a circle without a field of the program: `a.addSuppressed(b); b.initCause(a)`. That is not refused, since each `try` with resources could do it, and hardly any does. Java prints such a circle and so does zjar, but its objects are never freed. With `--opt none` they are reported at exit, like [a wrong declaration](#ownership-file).

The verifier checks the table as in JVMS 4.7.3 and 4.10.1.6: each handler must accept the locals before every instruction that it covers, with only the exception on the stack, and catch a `Throwable` (`BadExceptionHandler`).

An exception that nothing catches runs the `finally` blocks on its way and then ends the program with exit status 1. The report has the lines of `java -jar`, with the message, the [stack trace](#stack-traces), the suppressed exceptions and the causes:

```text
Exception in thread "main" java.lang.NoClassDefFoundError: Could not initialize class com.example.Bad
	at com.example.Main.main(Main.java:14)
Caused by: java.lang.ExceptionInInitializerError: Exception java.lang.ArithmeticException: / by zero [in thread "main"]
	at com.example.Bad.<clinit>(Main.java:4)
	at com.example.Main.main(Main.java:11)
```

If a class that the program uses overrides one of the methods that the report calls, code of the program runs for it, as in Java. An exception that this code throws ends the report with the line `Exception: <class> thrown from the UncaughtExceptionHandler in thread "main"`, and a cause that was reported before gives `Caused by: [CIRCULAR REFERENCE: …]`. The exit status stays 1. Such a program, and one that calls `addSuppressed`, `initCause`, `setStackTrace` or `System.setErr`, returns exceptions from its functions as one with a handler does (see below).

These are refused:

- Every other method and constructor of the exception classes (`UnsupportedInvoke`).
- A `catch` of any other class (`UnsupportedType`).
- A handler in a constructor that covers the call of `this(…)` or `super(…)`, which `javac` never writes and the verifier of Java 17 refuses too (`UnsupportedExceptionHandler`).

A program can throw an `OutOfMemoryError` of its own and catch it. But when no memory is left the native program prints one and ends: no handler, also not one for `VirtualMachineError`, `Error` or `Throwable`, and no `finally` runs then, although they do in Java.

There are no landing pads. If no reachable method has a handler and the report is the simple one, a failed check ends the program at once. Otherwise each function returns the exception, or null, next to its result, and its caller looks at it. On Apple silicon at `--opt speed`, a recursive method with a division took as long with a handler in the program as without, and so did a loop over an array and one that calls a method of each object in an array.

### Stack overflow

Recursion that never ends throws a `StackOverflowError` that a program can catch, as in Java (JVMS 2.5.2). Each method that can call itself, directly or through others, compares the stack pointer with a limit before its first instruction. The stack has 16 MB, whatever `ulimit -s` says, and the last one is for the methods that do not compare and for the functions of the runtime. How deep a program gets depends on the size of its frames, so it differs from the JVM, as it does between two JVMs. The trace starts at the call that did not fit, as in Java code that HotSpot has compiled. In interpreted code HotSpot puts the method that was called first.

On Apple silicon at `--opt speed`, `fib(43)`, which does nothing but call itself, took 4 to 14 % longer with the comparison, and adding up a tree of two million objects took as long as before.

The tests are the fixtures [stack-overflow](../fixtures/exceptions/stack-overflow/src/com/example/Main.java) and its namesake among the [failing programs](../fixtures/throws/).

### Stack traces

`printStackTrace` with nothing, a `PrintStream` or a `PrintWriter`, `getStackTrace`, `setStackTrace`, `fillInStackTrace` and `java/lang/StackTraceElement` work as in Java 17. A subclass can override them, and what Java calls to report or print an exception is called. `StackTraceElement` has its two constructors, the getters, `isNativeMethod`, `equals`, `hashCode` and `toString`.

An exception gets its trace when it is made: up to 1024 methods, each with its class, the file of the `SourceFile` attribute and the line of the `LineNumberTable`, found as HotSpot does if entries are missing, repeated or in another order (JVMS 4.7.10, 4.7.12). A method of a [module](#modules) has its name and version too. The traces are the same at `--opt none` and `--opt speed`, also for methods that LLVM puts into their callers. As in Java, a trace does not show the constructors of the exception itself or the methods of the class that a lambda makes.

One thing is different: **the methods of `java.base` are left out**, as `at java.base/java.lang.Integer.parseInt(Integer.java:668)`. zjar has its own code for them, with other methods and lines. So `getStackTrace` gives fewer elements where the Java library threw the exception or called the program, and `... n more` counts only the methods of the program.

`StackWalker` gives the same methods as a stream, however many there are, with their classes if the program asks for `RETAIN_CLASS_REFERENCE`. It leaves out the methods of `java.base` too. So `getCallerClass` gives the class of the program from which the call came, also if a method of Java is between the two, where Java gives that of `ArrayList`, for instance. What `Thread.run` calls gets `Thread`, as in Java. `StackFrame` has no `getByteCodeIndex`, `getMethodType` and `getDescriptor`. The test is `fixtures/reflect/stack-walker`.

Each call that can throw has a record in the program, about 80 bytes, which LLVM writes as its stack map. Nothing reads them until the first exception is made. The code itself keeps the frame pointers that arm64 asks for, and got 2 to 4 % larger. No recursion becomes a loop any more, because its calls would be missing.

The tests are the fixtures [traces](../fixtures/exceptions/traces/src/com/example/Main.java), [trace-elements](../fixtures/exceptions/trace-elements/src/com/example/Main.java) and [trace-attributes](../fixtures/exceptions/trace-attributes/Gen.java), and `trace-*` and `system-err` among the [failing programs](../fixtures/throws/). All fixtures compare whole traces with the JVM, without its lines for `java.base`.

### Exception tests

The tests are [the exception fixtures](../fixtures/exceptions/), the programs that end in an uncaught exception among the [failing ones](../fixtures/throws/), and the refusals `catch-*`, `cause-cycle`, `suppressed-cycle`, `exception-*`, `handler-*` and `throw-object` in [fixtures/negative](../fixtures/negative/).

## Division

`idiv`, `irem`, `ldiv` and `lrem` follow JVMS 6.5 for `int` and `long` ([decision, 2026-12-16](../plan.md#12-ownership-and-decision-log)):

- The quotient rounds toward zero. A nonzero remainder has the sign of the dividend.
- `MIN_VALUE / -1` returns `MIN_VALUE` and `MIN_VALUE % -1` returns 0, without an exception.
- A zero divisor throws `ArithmeticException`, for division and for remainder.

If no [handler](#exceptions) catches it, the native program does what `java -jar` does for an uncaught exception in `main`. It flushes stdout, prints this line and the [stack trace](#stack-traces) on stderr and exits with status 1:

```text
Exception in thread "main" java.lang.ArithmeticException: / by zero
```

An exception in a static initializer [prints another line](#static-fields-and-initialization). Nothing after the failing instruction runs, in any frame.

The LLVM instructions `sdiv` and `srem` have undefined behavior for a zero divisor and for `MIN_VALUE / -1`, so zjar never gives them either case. It checks for zero first, then divides by 1 when the divisor is -1 and takes the wrapping negation of the dividend (for division) or 0 (for remainder). Both optimization modes run the same checks.

The tests are [the division fixture](../fixtures/ints/division/src/com/example/Main.java) (`MIN_VALUE` with -1, 1, `MIN_VALUE` and `MAX_VALUE`, all sign combinations), [the zero-divisor fixtures](../fixtures/throws/), the `div` and `rem` probes of the generated programs, and [the handlers around a division](../fixtures/exceptions/arithmetic/src/com/example/Main.java).

## Errors

`inspect` and `build` share diagnostic text. A successful inspection may include notes about why a build would fail. For example, a Java 16 class can produce a note from `inspect` and an incompatible version error from `build`.

```text
zjar: error: app.jar!/com/example/Main.class: com/example/Main.size(I)I: bytecode offset 1: unsupported input: UnsupportedType anewarray
```

| Text | Meaning |
| --- | --- |
| `malformed input` | The archive, manifest, class file, bytecode or ownership file is damaged, or classes do not fit together |
| `invalid entry point` | The main class name is invalid, the class is missing or it has no usable `main` |
| `incompatible class-file version` | Not Java 17, or preview features |
| `unsupported input` | Valid, but outside the tables above |
| `unsupported host` | Not macOS on Apple Silicon |
| `toolchain failure` | The Zig compiler or linker is missing or failed; its message follows |
| `I/O error` | The JAR, a file of `--class-path` or the ownership file cannot be read or the output cannot be written |
| `internal error` | A defect in zjar or a memory allocation failure |

The entry, class, method and offset are printed when they are known. For a class from the [class path](#class-path) the text starts with its file, as `lib.jar!/lib/A.class` or `classes/lib/A.class`. A failed build creates no output file and leaves an existing one unchanged.

The same JAR, class path, ownership file, zjar and toolchain give byte-identical executables.

## CLI exit codes

These codes apply to the `zjar` command. The generated executable has its own exit status.

| Code | Meaning | Examples |
| --- | --- | --- |
| `0` | Success | Help, version, a completed build or an inspection report, including one with notes |
| `1` | Invalid command line or I/O failure | Unknown option, invalid `--main-class` syntax, unreadable JAR, unwritable destination or an output that would replace the JAR, the ownership file or a JAR of the class path or module path |
| `2` | Malformed input or invalid entry point | Damaged ZIP, malformed class, missing `Main-Class` without an override, missing class or unusable `main` |
| `3` | Input outside the supported subset | Incompatible class-file version, preview features, unsupported bytecode or archive limits exceeded |
| `4` | Toolchain or linker failure | Missing Zig, compiler failure, linker timeout or invalid Mach-O output |
| `5` | Unsupported target | `build` on a host other than macOS arm64 |
| `6` | Internal failure | Invalid compiler IR or memory allocation failure |

For example, `--main-class com..example.Main` is a command-line error (`1`). The same invalid name in the manifest is an input error for `build` (`2`). A syntactically valid override naming a missing class also gives `2` on build. A successful `inspect` report about a missing class still gives `0`.
