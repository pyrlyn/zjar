---
title: Modules
tags:
  - zjar
  - module
---

# Modules

The compiler is a single Zig module rooted at `src/main.zig`, with no package dependencies. Each
file below is one stage of the pipeline in [[Architecture]]. Unit tests live in the same files
and run through `zig build test`.

## Compiler sources

### main.zig

[src/main.zig](../src/main.zig) is the command-line entry point. It parses the arguments of
`inspect` and `build`, reads the JAR into memory, opens the class path, prints errors on stderr and turns them into
exit codes. It depends on `inspect.zig`, `compile.zig`, `classpath.zig`, `link.zig`, `zip.zig` and
`diagnostic.zig`, and on the `build_options` module that carries the path of the Zig executable.

### zip.zig

[src/zip.zig](../src/zip.zig) is the bounded, read-only ZIP reader. `open` reads the central
directory and cross-checks every local header against it. `Archive.find` and `Archive.read`
return entries, inflating and CRC-checking them. `Limits` holds the size and count limits. It
accepts single-disk archives with stored and deflated entries and data descriptors, and refuses
ZIP64, encryption, duplicate or overlapping entries and unsafe entry names. It depends only on
the standard library.

### manifest.zig

[src/manifest.zig](../src/manifest.zig) parses the main section of `META-INF/MANIFEST.MF`:
CRLF, LF or CR line ends, continuation lines, case-insensitive header names. Duplicate headers
are refused. `Manifest.sealed` also looks at the sections after it. The entry points are `parse` and `Manifest.get`.

### classpath.zig

[src/classpath.zig](../src/classpath.zig) finds classes by name ([[support#Class path]]). `open` reads the JAR of
the program, follows `Class-Path` and adds the files of `--class-path` and the [[support#JARs in a JAR|JARs in the JAR]]; `ClassPath.read` gives the first class file
with a name, and `ClassPath.location` says where it was. `ClassPath.resources` writes the table of all other files for
the runtime ([[support#Resources]]). `ofJar` opens a JAR alone. It depends on `zip.zig`,
`manifest.zig`, `modules.zig`, `classfile.zig` and `diagnostic.zig`.

### modules.zig

[src/modules.zig](../src/modules.zig) knows the modules of a module path ([[support#Modules]]). `read` checks a
descriptor, `automatic` names a JAR without one, `resolve` finds the modules that the program has, and `Graph` says
which packages of them a module can use. `classpath.zig` finds the files. What the modules of the JDK require, export
and use is in [src/platform_modules.txt](../src/platform_modules.txt). It depends on `classfile.zig`.

### services.zig

[src/services.zig](../src/services.zig) finds the providers of a service ([[support#Services]]). `named` lists them
from the modules and from the files of the class path. `providersClass`, `tableClass` and `userClass` write the class
files that `java/util/ServiceLoader` uses to make them. `program.zig` checks the providers and adds these classes when
the program names `ServiceLoader`.

### reflection.zig

[src/reflection.zig](../src/reflection.zig) writes what a program with reflection needs ([[support#Reflection]]).
`membersClass` writes for each class one that lists its fields, methods and constructors and uses each of them by a
number, and `namesClass` the one in which `Class.forName` looks. `program.zig` adds them when the program names a method
or a class of reflection, and reads the file of `--reflect`. The class with the members also gives the annotations, as values,
and the generic types, as the text of the class file. [src/signatures.txt](../src/signatures.txt) has the generic types
of the classes in `library.zig`, which have no class file. The rest is Java, in `library/java/lang/reflect`.

### bundles.zig

[src/bundles.zig](../src/bundles.zig) finds the classes of the class path that are resource bundles
([[support#Resource bundles]]). `named` lists them, and `tableClass` writes the class with which
`java/util/ResourceBundle` makes them. `program.zig` adds both when the program names `ResourceBundle`.

### classfile.zig

[src/classfile.zig](../src/classfile.zig) is the class-file reader. `parse` checks the format:
bounded reads, constant-pool references checked for range and kind, modified UTF-8, names,
descriptors, access flags, attribute lengths and the contents of the standard attributes. It does not decode instructions. `findMain`
selects `public static void main(String[])`, and `entryForBinaryName` maps a main class name to
its JAR entry. The file also holds a class builder used by tests.

### opcode.zig

[src/opcode.zig](../src/opcode.zig) classifies every opcode byte: name, form, length and whether
`build` may compile it. `describe` returns that record. A unit test in this file compares the
supported set with the tables in [[support#Instructions]].

### bytecode.zig

[src/bytecode.zig](../src/bytecode.zig) decodes and verifies one method. `verify` checks
instruction bounds, branch targets, local indexes and the operand stack, compares the inferred
state with the `StackMapTable` frames or merges it for old class files, and returns typed instructions (`Inst`). `acceptsDescriptor`
decides which method signatures are in the subset. It depends on `classfile.zig`, `npe.zig` and
`opcode.zig`.

### subroutines.zig

[src/subroutines.zig](../src/subroutines.zig) replaces `jsr` and `ret` in the code of old class files
([[support#Class files before Java 7]]). `expand` gives each call its own copy of the subroutine, with its handlers,
lines and names of locals. `program.zig` calls it for each method that it parses, so no other module knows
subroutines, except that the verifier checks the addresses. It depends on `bytecode.zig` and `classfile.zig`.

### npe.zig

[src/npe.zig](../src/npe.zig) finds the message of each possible `NullPointerException`.
`addMessages` follows which instruction pushed each stack slot of a verified method and names what
it read, as Java 17 does. It depends on `bytecode.zig` and `classfile.zig`.

### library.zig

[src/library.zig](../src/library.zig) lists the classes of `java.base` that a program can use, with
their fields and methods, and makes a class file for each: `Object`, `String` and its
interfaces, `StringBuilder`, `StringBuffer`, `Enum`, `Number` and the wrapper classes, `Math`, `StrictMath`, `Objects`, `Locale`, `System`,
`Record`, what `try` closes, and the exceptions ([[support#Exceptions]]). A method is bytecode or a function of
`src/runtime.c`, `src/characters.c`, `src/tls.c` or `src/fdlibm.c`. `Thrown` names those that the
machine throws by itself, in an order that `src/runtime.c` shares. It depends on `classfile.zig`.

### library.jar

`src/library.jar` has the classes of `java.base` that are written in Java, compiled from [library/](../library/)
([[Build#Library JAR]]). `program.zig` reads them like classes of the program and treats them like those of
`library.zig`: what they do not have is refused, and a stack trace leaves them out.

### functions.zig

[src/functions.zig](../src/functions.zig) has the entries of `library.zig` for the interfaces that lambdas use: those of
`java/util/function`, `Runnable`, `Callable` and `Comparator`, and the comparators that they make, without those of `Collections`, which are in the library JAR. It depends on
`classfile.zig` and `library.zig`.

### arrays.zig

[src/arrays.zig](../src/arrays.zig) has the entry of `library.zig` for `java/util/Arrays`
([[support#Methods for arrays]]) and those of its hidden helper classes. It depends on `classfile.zig` and `library.zig`.

### streams.zig

[src/streams.zig](../src/streams.zig) has the entries of `library.zig` for the streams of bytes that read, those that write
to an array, `System.in` ([[support#Streams of bytes]]), readers ([[support#Readers]]) and the streams of resources ([[support#Resources]]). It depends on
`classfile.zig`, `library.zig` and `arrays.zig`, whose names for instructions it uses.

### writers.zig

[src/writers.zig](../src/writers.zig) has the entries of `library.zig` for the writers, `PrintStream` and the streams of bytes
with a buffer or a filter that write ([[support#Writers and print streams]]). `System.out` and `System.err` are print
streams whose hidden target is a pair of functions of `src/runtime.c`; every other one has a writer. It depends on
`classfile.zig`, `library.zig`, `streams.zig` and `formatter.zig`.

### formatter.zig

[src/formatter.zig](../src/formatter.zig) has the entries of `library.zig` for `java/util/Formatter` and the exceptions for a
wrong format, and the methods `format`, `printf` and `formatted` of other classes ([[support#Formats]]). `src/runtime.c` reads a
format into numbers, six for each part, and makes the text of a number, for a `BigInteger` or `BigDecimal` from what its `toString` gives. The text of a date
for `%t` comes from `library/sun/util/calendar/Times.java`, which only a program with a text that has `%t` gets. It depends on `classfile.zig`, `library.zig`,
`arrays.zig`, `streams.zig` and `writers.zig`.

### traces.zig

[src/traces.zig](../src/traces.zig) has the entries of `library.zig` for `java/lang/StackTraceElement`, and the methods of
`Throwable` that print, give and change a stack trace ([[support#Stack traces]]). `src/runtime.c` finds the methods that run. It
depends on `classfile.zig`, `library.zig`, `arrays.zig`, `streams.zig` and `writers.zig`.

### dynamic.zig

[src/dynamic.zig](../src/dynamic.zig) writes a class for each `invokedynamic` constant that asks for a method of
a record ([[support#Records]]) or for the object of a lambda ([[support#Lambdas]]), with the parts that `library.zig` makes its classes from. For any other bootstrap method, and for a constant that is found late ([[support#Bootstrap methods]]), it writes one that calls `java.lang.invoke.LateConstant` of the library. `classes` returns them
and notes in the class with the instruction which one belongs to which constant. `bytecode.zig` then
decodes the instruction as a static call. It depends on `bytecode.zig`, `classfile.zig`, `library.zig` and `program.zig`.

### construction.zig

[src/construction.zig](../src/construction.zig) finds the fields and arrays that can be written once others know the object
([[support#Fields that are set once]]). `changing` follows `this` through the constructors, and each object that a method
makes through that method and the methods it calls on it. `program.zig` needs no answer for a cycle of others. It depends on `bytecode.zig`, `library.zig`, `npe.zig` and
`program.zig`.

### flow.zig

[src/flow.zig](../src/flow.zig) finds which objects can get into each field and array of the program
([[support#What a field can hold]]). `follow` goes through the methods once for each object that they can run for, starting with
`main`, and returns the objects that it tells apart with those that each can refer to. `program.zig` looks for cycles among
them. It depends on `bytecode.zig`, `classfile.zig`, `construction.zig`, `library.zig`, `npe.zig` and `program.zig`.

### serial.zig

[src/serial.zig](../src/serial.zig) writes a class `<name>.form` for each class that can be in a [[support#Streams of objects|stream of objects]], with what
Java finds out by reflection, and the code that makes such an object and uses its private members. `formClass` refuses a class of the library
whose fields and methods are not those of Java in `src/serial.txt`. `flow.zig` keeps apart what the library fills in, and
`program.zig` lists the writes that look for a circle. It depends on `classfile.zig`, `library.zig`, `modules.zig` and `reflection.zig`.

### program.zig

[src/program.zig](../src/program.zig) loads the classes of a class path that the program can name and verifies the methods reachable from
`main`. `load` returns a `Program` with the verified methods, the static fields they use and what
initializing each class runs (`ClassInit`), the layout and the method
tables of the classes it makes objects of (`Class`), and where a virtual call finds its method
(`Selector`, [[support#Method calls]]). It resolves methods and fields
in them, checks access and superclasses, reads the ownership file, refuses classes whose objects could form a cycle that it does not answer ([[arc-weak-policy]]), and records the location of a failure in its
`Diag`. `Policy.require_java_17` is set by `build` and left unset by `inspect`. It depends on
`classpath.zig`, `zip.zig`, `classfile.zig`, `bytecode.zig`, `library.zig` and `diagnostic.zig`. The packages that only the JDK
has are in [src/platform_packages.txt](../src/platform_packages.txt).

### lower.zig

[src/lower.zig](../src/lower.zig) turns verified stack bytecode into a small SSA IR: functions,
blocks, phis, effects and terminators. `lower` is the entry point. Shift masking is made
explicit here, and so is the reference counting of [[support#Arrays|arrays]] and [[support#Objects|objects]]: a method borrows its arguments from its caller, a load borrows the
reference of its local, and what was read from a field or an array gets a count only before something could free it (`mayFree` lists the instructions). A retain is added where a reference stays. Each effect that can throw has an exit to a block that releases what the frame holds and finds the handler ([[support#Exceptions]]), and a line for the [[support#Stack traces|stack trace]]. Division stays one operation, and `llvm_emit.zig` adds the checks around it. It
depends on `bytecode.zig`, `classfile.zig` and `program.zig`.

### llvm_emit.zig

[src/llvm_emit.zig](../src/llvm_emit.zig) writes the IR as textual LLVM IR. `emit` is the entry
point. Each call that can throw has an operand bundle with the method and the line, so LLVM writes a stack map. Loads and stores say what they access: a field, an element, a static field, a length or a type. So LLVM knows that a store into an array changes no length, and that an object keeps its type, from which it finds the method of a call and drops checks of an index that cannot fail. The file holds the target triple (`arm64-apple-macosx15.0.0`) and the data layout. It
depends on `lower.zig`, `bytecode.zig`, `program.zig` and `text.zig`.

### debug.zig

[src/debug.zig](../src/debug.zig) adds the metadata for debuggers to the LLVM IR, for `--debug` ([[Usage#Debugging]]). `llvm_emit.zig` marks where each line of Java begins, and `annotate` gives each instruction after a mark its file, line and method. It depends on `lower.zig` and `npe.zig`, which writes the names of methods.

### link.zig

[src/link.zig](../src/link.zig) produces the executable. `link` writes the IR and
[src/runtime.c](../src/runtime.c), the C code of every executable, to a scratch directory, with
[src/fdlibm.c](../src/fdlibm.c),
[src/characters.c](../src/characters.c), [src/tls.c](../src/tls.c) and [src/threads.c](../src/threads.c) if the program uses a function of them, and the resources if it can ask for them, runs `zig clang` and `zig cc`, checks that the result is an arm64 Mach-O
executable and renames it to the output path. `hostSupported` is the host check. `Level` is the
optimization level (`none` is `-O0`, `speed` is `-O2`). Of LLVM's instruction selectors it takes the one that writes stack maps. With `none` the runtime also reports
leaked objects. With `--debug` it moves the debug information from the object file to `<output>.dSYM` and gives both files an identifier that depends on the input alone.

At `speed`, `runtime.c` keeps the memory of objects up to 256 bytes in a pool of its own: blocks of 64 KiB, each for one size, and a list of freed places for each size. There an object without references goes back at once, without the list of the objects that wait to be freed. It needs no lock, because one [[support#Threads|thread]] runs at a time. At `none`, and in a program with [[support#Ownership file|weak fields]], all memory comes from `calloc`, so that `MallocScribble` shows a late use. [[Benchmarks]] has the measurements.

### compile.zig

[src/compile.zig](../src/compile.zig) is `zjar build`. `compile` runs the whole pipeline and
collects the location of a failure and the toolchain's stderr in its `Diag`.

### inspect.zig

[src/inspect.zig](../src/inspect.zig) is `zjar inspect`. `run` writes the report: entries, main
class, entry point, reachable methods, method and bytecode counts, class-file versions and
notes. A method the subset cannot compile is a note here, not an error.

### diagnostic.zig

[src/diagnostic.zig](../src/diagnostic.zig) defines the error kinds (`Kind`), the exit codes
(`ExitCode`), `kindOf`, which assigns every error to a kind, and `write`, which prints a
location and an error in the form both commands use.

### text.zig

[src/text.zig](../src/text.zig) escapes names taken from the archive before they are printed.

## Build and CI files

| Path | Role |
| --- | --- |
| [build.zig](../build.zig) | Builds the `zjar` executable and the unit tests; embeds `docs/support.md` for the opcode test |
| [build.zig.zon](../build.zig.zon) | Package manifest: no dependencies, minimum Zig 0.17.1 |
| [mise.toml](../mise.toml) | Pinned tools and the tasks in [[Build]] |
| [ci/cue/](../ci/cue) | Source of the CI workflows; the shared rules come from [pyrlyn/ci](https://github.com/pyrlyn/ci) |
| [ci/cue/gen.sh](../ci/cue/gen.sh) | Generates `.github/workflows/*.yml` from the CUE source, or compares them with `check` |

## Test scripts

| Path | Role |
| --- | --- |
| [scripts/fixtures.sh](../scripts/fixtures.sh) | Builds the fixture JARs from source, records the JVM run, checks `zjar inspect`, builds and runs the native binaries and the negative cases |
| [scripts/Trace.java](../scripts/Trace.java) | Uses the Java Debug Interface to check which bytecode offsets a fixture executes against its `coverage.txt` |
| [scripts/coverage.awk](../scripts/coverage.awk) | Checks the generated programs against the instruction rows of [[support]] and the `javap` output |
| [scripts/check-inputs.awk](../scripts/check-inputs.awk) | Checks the inputs of the generated programs against `fixtures/boundaries.txt` |
| [scripts/check-coverage.awk](../scripts/check-coverage.awk) | Requires an executed instance of every supported instruction form |
| [scripts/bench.sh](../scripts/bench.sh) | Measures the programs in `benchmarks/` with Java and as built by zjar ([[Benchmarks]]) |
| [scripts/library.sh](../scripts/library.sh) | Compiles `library/` to `src/library.jar`, or with `--check` compares the two |
| [scripts/LibraryApi.java](../scripts/LibraryApi.java) | Compares the public classes in that JAR with those of the pinned Java |
| [scripts/PatternTables.java](../scripts/PatternTables.java) | Prints `library/sun/text/GroupTable.java`: the scripts and blocks of Unicode and what each character is in a grapheme, from what `Character` and `Pattern` of the pinned Java say. `library.sh` compares the two |
| [scripts/CharacterNames.java](../scripts/CharacterNames.java) | Prints `library/sun/text/NameTable.java`: the names of all characters, from what `Character.getName` of the pinned Java says. `library.sh` compares the two |
| [scripts/Buffers.java](../scripts/Buffers.java) | Writes the 14 classes of `library/java/nio` for the buffers of seven types from its templates. `library.sh` compares the two |
| [scripts/CharsetNames.java](../scripts/CharsetNames.java) | Prints `library/java/nio/charset/CharsetList.java`: the names of all charsets that Java has. `library.sh` compares the two |
| [scripts/CharsetTables.java](../scripts/CharsetTables.java) | Prints `library/java/nio/charset/CharsetTables.java`: the characters of each charset, from what the decoders and encoders of the pinned Java say. `library.sh` compares the two |
| [scripts/CharacterTables.java](../scripts/CharacterTables.java) | Prints `src/character_tables.h` from the answers of the pinned Java: `mise exec -- java scripts/CharacterTables.java > src/character_tables.h` |
| [scripts/CompactTable.java](../scripts/CompactTable.java) | Prints `library/sun/util/resources/CompactTable.java`: how each locale writes short numbers, from the patterns that `NumberFormat.getCompactNumberInstance` of the pinned Java has. `library.sh` compares the two |
| [scripts/NormalizerTable.java](../scripts/NormalizerTable.java) | Prints `library/java/text/NormalizerTable.java`: what the characters are made of, from what `Normalizer` of the pinned Java says. `library.sh` compares the two |
| [scripts/BreakTable.java](../scripts/BreakTable.java) | Prints `library/sun/text/BreakTable.java`: the classes of characters and the machines that find the ends of characters, words, lines and sentences, learned from what the iterators of the pinned Java answer. `library.sh` compares the two |
| [scripts/CollationTable.java](../scripts/CollationTable.java) | Prints `library/java/text/CollationTable.java`: rules that give the order of the characters in each locale, from what the collators of the pinned Java answer. `library.sh` compares the two |
| [scripts/ZoneTable.java](../scripts/ZoneTable.java) | Prints `library/java/time/zone/ZoneTable.java`: the rules of all time zones of the pinned Java. `library.sh` compares the two |
| [scripts/Currencies.java](../scripts/Currencies.java) | Prints `library/sun/util/resources/Currencies.java`: the currencies of the pinned Java. `library.sh` compares the two |
| [scripts/ZoneNames.java](../scripts/ZoneNames.java) | Prints `library/sun/util/resources/ZoneNames.java`: what the pinned Java calls the zones in English. `library.sh` compares the two |
| [scripts/SerialForms.java](../scripts/SerialForms.java) | Prints `src/serial.txt`: which fields and methods each `Serializable` class of the pinned Java has in a stream. `library.sh` compares the two |
| [scripts/PlatformPackages.java](../scripts/PlatformPackages.java) | Prints `src/platform_packages.txt`, the packages of the modules that the pinned Java starts with: `mise exec -- java scripts/PlatformPackages.java > src/platform_packages.txt` |
| [scripts/PlatformModules.java](../scripts/PlatformModules.java) | Prints `src/platform_modules.txt`, what each module of the pinned Java requires, exports, uses and provides: `mise exec -- java scripts/PlatformModules.java > src/platform_modules.txt` |

## Fixtures

Fixture JARs are never checked in. They are built from the Java sources under
[fixtures/](../fixtures/) at test time.

| Path | Contents |
| --- | --- |
| `fixtures/m1/` | Milestone 1 programs: loops, branches, static calls, integer edge cases |
| `fixtures/ints/` | Stack instructions, narrowing, wide locals, switches, `long`, division |
| `fixtures/doubles/` | `double` arithmetic, division, remainder, comparisons, conversions and printing |
| `fixtures/floats/` | `float` arithmetic, remainder, comparisons, conversions and printing |
| `fixtures/statics/` | Static fields and the order in which classes are initialized |
| `fixtures/boxes/` | `Integer` and the other wrapper classes, and what their methods read and write |
| `fixtures/library/` | `Math`, `StrictMath`, `Objects` and `Random`, and what `Character` says about each character |
| `fixtures/arrays/` | Arrays of primitive types with one dimension and more, and when each one is freed |
| `fixtures/objects/` | Instance fields, constructors, method calls, and when each object is freed |
| `fixtures/lambdas/` | Lambdas and method references, the interfaces of `java/util/function` and comparators |
| `fixtures/streams/` | The operations of `java/util/stream`, collectors, spliterators, and sources that the program writes |
| `fixtures/collections/` | `ArrayList`, classes of the program that extend `AbstractList` and the like, and lists in a tree |
| `fixtures/exceptions/` | Programs that throw and catch exceptions, also with tables that `javac` does not write |
| `fixtures/throws/` | Programs that end in an uncaught exception, each with its `expected.exception` |
| `fixtures/debug/` | A program with `--debug`, in which LLDB has to find methods and lines |
| `fixtures/limits/` | What works in Java and is refused when the program runs, with the messages |
| `fixtures/ownership/` | Programs with a wrong ownership file, and what they print and return |
| `fixtures/runtime/` | C programs that check the leak report of the runtime, and when it gives up the memory that weak fields hold |
| `fixtures/versions/` | Programs compiled for an older Java: the file `release` says which |
| `fixtures/nested-jars/` | A program for a JAR that has its libraries in it |
| `fixtures/console/` | A program that asks questions at a terminal, and `type.exp`, which answers |
| `fixtures/signals/` | A program that waits for a signal, and `send.pl`, which sends it |
| `fixtures/https/` | Clients of TLS and HTTPS, their server and the certificates |
| `fixtures/classpath/` | A program with libraries. Each line of `cases.txt` is a `Class-Path` and a `--class-path`, with the same output as Java or a refusal |
| `fixtures/modules/` | `cases.txt` has programs of small modules, which `Make.java` writes with the ASM of the JDK, and what Java and zjar do with them. The other directories are the modules of one program |
| `fixtures/services/` | Modules that provide services to a program, and wrong providers. They run from the module path and from the class path |
| `fixtures/negative/` | Programs `build` must refuse, each with its `expected.stderr` |
| `fixtures/Generate.java` | Generator of the seeded `int` and `long` programs |
| `fixtures/boundaries.txt` | Independent list of boundary inputs for the generated programs |
