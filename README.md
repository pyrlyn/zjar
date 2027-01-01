> [!WARNING]
> **In development.** This project has no stable release yet.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.svg">
    <img src="assets/logo.svg" alt="zjar logo" width="96" height="96">
  </picture>
</p>

# Zjar

Zjar is an ahead-of-time compiler, written in Zig, that turns the JVM bytecode of an application JAR into a native executable through LLVM. The first target is macOS on Apple Silicon (arm64 Mach-O). The produced executable must not start, embed or link a JVM.

**Status:** early development, nothing is released. `zjar build` compiles programs for Java 17 that stay inside the supported part of Java and of its library to an arm64 Mach-O. [docs/Overview.md](docs/Overview.md) says in short what works and what is missing. [docs/support.md](docs/support.md) lists what is supported, what is refused, and the commands from a JAR to a running program. No general Java compatibility or performance claim is made. The roadmap, scope and decisions are in [plan.md](plan.md).

The documentation is an Obsidian vault that starts at [docs/Home.md](docs/Home.md).

## What works today

- `zjar inspect app.jar [--main-class <name>] [--ownership <file>] [--reflect <file>] [--class-path <list>] [--module-path <list>]` reads a JAR with a bounded, read-only ZIP reader (stored and deflated entries, CRC-checked, size limits, no ZIP64, no extraction to disk) and parses the main section of `META-INF/MANIFEST.MF`.
- Every `.class` entry goes through the class-file parser (`src/classfile.zig`): bounded reads, constant-pool indices and kinds checked, modified UTF-8, class and member names, field and method descriptors, access flags, `Code` attributes, `BootstrapMethods` and attribute lengths.
- From `main`, `inspect` and `build` decode bytecode and verify the supported subset: instruction bounds, branch targets, local indexes, stack merges against `StackMapTable`, and `invokestatic` targets in the JAR and its class path. Missing or inconsistent frames at reachable branch targets are errors. For class files before Java 7, which need no frames, it infers the types. `inspect` lists the reachable methods. A malformed method and a valid but unsupported instruction are different errors.
- The classes of a program can be in several files: JARs and directories that `Class-Path` or `--class-path` names, in the order in which Java searches them ([class path](docs/support.md#class-path)). A JAR that Spring Boot packs has them [in itself](docs/support.md#jars-in-a-jar). With `--module-path` they are modules, which see of each other what Java 17 lets them see ([modules](docs/support.md#modules)). From a multi-release JAR come the classes for Java 17.
- `zjar build app.jar -o app` lowers that subset to LLVM IR and produces an arm64 Mach-O. `--opt speed` is `-O2`; the default is unoptimized. A failed build does not create or replace the output file. There is no fallback to a JVM, to a JIT, or to another mode.
- The report lists entries, the entry point (`public static void main(String[])` of `Main-Class` or `--main-class`), methods, class-file versions and the things milestone 1 refuses (class files newer than Java 17, preview classes) or cannot load (a class stored under another name, a missing or non-static `main`).
- `inspect` and `build` describe a problem with the same words: the JAR entry, the manifest line, the class and method, the bytecode or class-file offset, then the kind of error (damaged input, invalid entry point, incompatible class-file version, unsupported input, unsupported host, toolchain failure, I/O error). Nothing is written to stdout when inspection fails.
- The fixtures are built from Java source at test time. Their native builds are compared with the reference JVM (stdout, stderr, exit status).

```text
$ zjar inspect build/fixtures/m1/loop-branch-call/loop-branch-call.jar
archive: build/fixtures/m1/loop-branch-call/loop-branch-call.jar
entries: 6 (classes 2, directories 3, other 1)
main-class: com.example.Main
entry-point: com/example/Main.main([Ljava/lang/String;)V
reachable:
  com/example/Main.main([Ljava/lang/String;)V
  com/example/Util.isEven(I)Z
  com/example/Util.square(I)I
  com/example/Util.factorial(I)I
methods: 6 (bytecode 100 bytes)
class-file versions:
  61.0: 2 class(es)
notes:
  none
```

### CLI exit codes

`zjar` returns `0` on success, including `inspect` reports with notes. A successful inspection does not guarantee a successful build.

| Code | Failure |
| --- | --- |
| `1` | Invalid command line or I/O error |
| `2` | Malformed input or invalid entry point |
| `3` | Unsupported input or incompatible class-file version |
| `4` | Compiler toolchain or linker failure |
| `5` | Unsupported target or host |
| `6` | Internal error |

See [CLI exit codes](docs/support.md#cli-exit-codes) for examples. These codes apply to `zjar` itself. Generated executables keep their own exit status.

## Build and test

[mise.toml](mise.toml) pins Zig 0.17.1, Temurin JDK 17 (fixtures, oracle and [the library JAR](docs/Build.md#library-jar); neither `zig build` nor a compiled program needs it) and CUE (CI generation).

AOT builds need no separate LLVM installation. `zjar build` uses the same Zig 0.17.1 executable that built zjar. `zig clang` compiles textual LLVM IR into an arm64 object. `zig cc` compiles the C entry shim and links the Mach-O executable.

```bash
mise install
```

```bash
mise run build
```

```bash
mise run test
```

`mise run test` runs the unit tests (`zig build test`) and `scripts/fixtures.sh`. The script compiles the fixtures under `fixtures/m1/`, `fixtures/ints/`, `fixtures/doubles/`, `fixtures/floats/`, `fixtures/statics/`, `fixtures/arrays/`, `fixtures/objects/`, `fixtures/lambdas/`, `fixtures/collections/`, `fixtures/boxes/`, `fixtures/exceptions/` and `fixtures/throws/` and the generated programs with `javac --release 17`, packs a repeatable JAR, records the JVM's stdout, stderr and exit status, checks `zjar inspect`, then builds a native binary at `--opt none` and `--opt speed`, runs it with an empty environment in a sandbox that hides the JDK, and compares those three results with the JVM. A fixture with an `expected.exception` file ends in an uncaught exception: `java -jar` must exit with status 1 and print that line first on stderr, and the native binary must exit with 1 and print exactly that line. Stack traces are compared without the methods of `java.base`. It checks that each binary is an arm64 Mach-O that links only `libSystem`, and that a second build gives the same bytes. The fixtures under `fixtures/negative/`, and JARs the script damages on purpose, must be refused with the expected text (`expected.stderr` of the fixture); a refused build must not create an output file or change an existing one. `mise run test:fuzz` runs a bounded fuzz smoke run; `zig build test --fuzz` fuzzes without a bound.

[Generate.java](fixtures/Generate.java) builds four programs covering `int` and `long` with dense and sparse switches. The default run combines fixed inputs with 15 seeded cases per program (seed `0x5eed17`). The fixed pairs cover signed extrema in both orders, the last square that fits and the first that wraps, shifts of the sign bit, complementary masks, negative narrowing boundaries and the values around 2³¹ and 2³². The Java 17 oracle runs with `-Xint`.

The extended run takes every ordered pair of values in the fixed inputs. It also pairs each value with every effective shift count (0–31 or 0–63) and the out-of-range counts, then adds 256 seeded cases per program. Pass a seed in decimal or hex.

```bash
mise run test:integers -- 0x5eed17
```

[The coverage check](scripts/coverage.awk) reads the arithmetic, conversion and comparison rows of [the support table](docs/support.md) and checks `javap -p -s -c` on each JAR. It follows straight-line calls from `main` through `run` to each printed helper result. Each helper must execute the expected instruction immediately after loading its parameters. A control recompiles one program without the addition in `op_iadd` and requires rejection even though `mix` still adds.

[The input check](scripts/check-inputs.awk) reads the actual `run(x, y, n)` arguments decoded from each JAR into `inputs`. It checks the ordered pairs `(x, y)` and shifts `(x, n)` against [an independent list](fixtures/boundaries.txt) and verifies that the helpers receive and use the intended operands. The extended run requires 21 × 21 pairs and 21 × 45 shifts for `int`, and 24 × 24 pairs and 24 × 74 shifts for `long`. Two controls replace a required pair or shift while keeping the number of calls unchanged.

The first five lines of `stack-ops` print the result of `Ops.rawLcmp` directly. The interpreter must execute `lload_0`, `lload_2`, `lcmp`, `ireturn` in order. Java and both native runs must print −1, 0, 1, −1, 1. A control doubles each result to check that a correct sign alone cannot pass.

The first two lines for each pair in `divide-compare` print `Ops.rawDcmpl` and `Ops.rawDcmpg` in the same way. With NaN they must be −1 and 1. Operands reach `ddiv` as arguments, so `javac` cannot compute the result. Dividing 1.0 by a result shows the sign of a zero, and halving 1.0 until it is zero takes 1075 steps only if subnormals are kept. `arithmetic` prints each result exactly, as a whole number and a power of two.

[Trace.java](scripts/Trace.java) uses the Java Debug Interface to check each fixture with a `coverage.txt` file. Each row names a method with its JVM descriptor. An opcode requires a hit at its first `javap` offset. An operand filter such as `iload_w:256` or `iinc:255,-128` selects the first matching instruction in that method. A `*` requires every instruction offset in that method to execute, including separate arms of nested branches. Each `arg=N` on a row requires every selected offset to execute in a call whose first integer argument was `N` at entry. The trace records that value by thread and call depth, so a loop that changes slot zero or a recursive call cannot change the recorded input. Separate rows can require different paths for different arguments. For example, `down(6)` must execute both the decrement and the return, while `down(5)` must execute the comparison and return.

In `Ops.jumps`, `goto_w:far-forward` and `goto_w:far-backward` require the target minus the opcode offset to exceed 32767 or fall below −32768, respectively. The local variable tests cross slots 255/256 and 32767/32768 and reach the last legal starting slots for `int` (65534) and `long` (65533). The 24 `iinc` and `iinc_w` operands each require hits for both integer extremes, giving 48 distinct combinations. A negative control skips only `iinc_w 256,0` for `Integer.MAX_VALUE`. The output stays identical and the trace must report the missing combination.

The plans cover [stack operations](fixtures/ints/stack-ops/coverage.txt), [wide locals](fixtures/ints/wide-locals/coverage.txt), [nested conditions](fixtures/m1/entry-loop/coverage.txt), [mutual recursion](fixtures/m1/static-resolution/coverage.txt), [switches](fixtures/ints/switch/coverage.txt), [long loops and conversions](fixtures/ints/long/coverage.txt), [double division and comparisons](fixtures/doubles/divide-compare/coverage.txt), [double arithmetic and conversions](fixtures/doubles/arithmetic/coverage.txt) and [float](fixtures/floats/arithmetic/coverage.txt). A second interpreter run must match the ordinary oracle. The negative control skips a call to `Ops.jumps` while preserving the call site and output. See `build/fixtures/<suite>/<case>/javap.txt` and `hits` for the disassembly and observed offsets.

[The combined check](scripts/check-coverage.awk) requires coverage for every supported opcode, counting the seven supported forms of `wide` separately. This checks at least one execution per instruction form. It does not measure every possible operand, branch path or bytecode offset.

Look in `build/fixtures/seeded/<case>/` or `build/integers/seeded/<case>/` for the source, JAR, disassembly, and separate stdout, stderr and status files for Java and both binaries. Each line of `results` identifies the method, instruction and input behind the corresponding output line.

```bash
zjar build app.jar -o app
```

```bash
zjar build app.jar -o app --opt speed
```

## What is supported and what is not

The supported instructions are the ones marked in `src/opcode.zig` and listed in [docs/support.md](docs/support.md#instructions): integer constants, integer loads and stores, `iinc`, wrapping `iadd`/`isub`/`imul`/`ineg`, [`idiv`/`irem`](docs/support.md#division) with Java semantics, masked `ishl`/`ishr`/`iushr`, `iand`/`ior`/`ixor`, the stack instructions (`pop`, `dup`, `swap` and their variants), `i2b`/`i2c`/`i2s`, `wide` forms of the integer instructions, integer branches, `tableswitch`/`lookupswitch`, `goto`, `ireturn`/`return`, the `long` forms of all of these, `i2l`/`l2i`, `double` constants, loads, stores, `dadd`/`dsub`/`dmul`/`ddiv`/`drem`/`dneg`, `dcmpl`/`dcmpg`, `i2d`/`l2d`/`d2i`/`d2l` and `dreturn`, the `float` forms of all of these (`ldc` for the constants), `f2d`/`d2f`, arrays of primitive types with any number of dimensions (`newarray`, `anewarray`, `multianewarray`, their loads and stores, `arraylength`) with `aload`/`astore`/`areturn`, `aconst_null` and the comparisons of references, `invokestatic` with parameters and a result of a primitive type or such an array (or `void`) in the same JAR (also a method inherited from a superclass, a private method of a nestmate, and an accessible method of another package), `invokedynamic` for [`+` with a string](docs/support.md#text-of-values), [records](docs/support.md#records) and [lambdas](docs/support.md#lambdas), and [`System.out.print` and `println`](docs/support.md#printing) of a primitive type or a string. Shift counts are masked with 31, or 63 for `long`, before LLVM sees them. Arithmetic has no `nsw`/`nuw` and no fast-math flags.

The [milestone 1 decisions](plan.md#12-ownership-and-decision-log) still apply to current builds.

- `build` accepts [class files of Java 1.1 to 17](docs/support.md#class-file-versions) (versions 45 to 61). `inspect` can report other readable versions.
- The host and target are macOS arm64. There is no `--target` option.
- [Strings](docs/support.md#strings) are constants and the arguments of `main`. They can be stored, passed, compared with `==`, cast, printed and put together with `+`. Many [methods of `String`](docs/support.md#strings) work, as `substring`, `indexOf`, `replace` and `join`, and so do `switch` and [`StringBuilder` and `StringBuffer`](docs/support.md#stringbuilder). So do the constructors of `String`.
- An [`enum`](docs/support.md#enums) works.
- [`Integer` and the other wrapper classes](docs/support.md#wrapper-classes) work, with boxing and with the methods that read and write numbers.
- [Upper and lower case and the classes of characters](docs/support.md#characters) work, as in Java without the rules of one language.
- [`Math` and `Objects`](docs/support.md#math-and-objects) work. `Math.sin` and `Math.cos` can print another last digit than a JVM, as Java allows.

[`double` and `float`](docs/support.md#floating-point) have arithmetic, comparisons and conversions between them and from and to `int` and `long`. `println` prints them as Java 17 does.

A zero divisor in [integer division or remainder](docs/support.md#division) throws an `ArithmeticException`. [Exceptions](docs/support.md#exceptions) can be thrown and caught, with messages and causes, also by `try` with resources, and have [stack traces](docs/support.md#stack-traces) without the methods of `java.base`. An uncaught one ends the program with status 1 and the JVM's report. A class whose static method or field is used must have only superclasses and interfaces from the same JAR or among [those of the JDK](docs/support.md#exceptions) that zjar has. [Static fields](docs/support.md#static-fields-and-initialization) work, and classes are initialized on first use as in the JVM. [Objects](docs/support.md#objects) of the classes in the JAR have fields, constructors and [methods](docs/support.md#method-calls), and [casts](docs/support.md#casts-and-instanceof) work. [Arrays](docs/support.md#arrays) of primitive types and of these classes and all objects are freed by reference counting, without a garbage collector, and a program whose objects could form a cycle is refused; a null reference, an index outside an array and a negative size throw like a zero divisor, with the message of Java 17. [Collections](docs/support.md#collections), [streams](docs/support.md#streams), [files](docs/support.md#files), [dates and times](docs/support.md#dates-and-times) and [threads](docs/support.md#threads) work, too. One thread runs code of the program at a time, so threads do not make a program faster. The [feature matrix](docs/matrix.md) lists the classes of the JDK that zjar has. [Reflection](docs/support.md#reflection) finds the classes and members that were known when zjar built the program. There is no JNI and no general JDK. The adopted policy for weak fields and cycles under ARC is in [docs/arc-weak-policy.md](docs/arc-weak-policy.md). The JIT slice is described in [docs/jit-next.md](docs/jit-next.md) and is not implemented.

## Layout

| Path | Contents |
| --- | --- |
| `src/zip.zig` | Bounded ZIP reader and its tests |
| `src/manifest.zig` | Manifest main-section parser and its tests |
| `src/classfile.zig` | Class-file parser, entry-point selection, a test class builder and their tests |
| `src/opcode.zig` | Opcode table |
| `src/bytecode.zig` | Instruction decoder and verifier |
| `src/program.zig` | Reachable methods from `main` |
| `src/npe.zig` | The messages of null pointer exceptions |
| `src/library.zig` | The classes and methods of `java.base` that programs can use |
| `src/lower.zig` | Stack bytecode to SSA, including masked shifts and reference counts |
| `src/llvm_emit.zig` | Textual LLVM IR |
| `src/debug.zig` | Files, lines and methods of Java for debuggers |
| `src/link.zig` | Compile LLVM IR with `zig clang` and link an arm64 Mach-O with `zig cc` |
| `src/compile.zig` | `zjar build` |
| `src/text.zig` | Escaping of names taken from the archive |
| `src/diagnostic.zig` | Kinds of errors and the text shared by `inspect` and `build` |
| `src/inspect.zig` | `zjar inspect` report |
| `src/main.zig` | Command-line entry point |
| `fixtures/<suite>/<name>/` | Java sources of a fixture, the expected JVM stdout and, for an uncaught exception, the first stderr line |
| `scripts/fixtures.sh` | Builds fixtures and records the JVM oracle |
| `benchmarks/`, `scripts/bench.sh` | Programs that measure the compiled code, and what runs them ([docs/Benchmarks.md](docs/Benchmarks.md)) |
| `docs/support.md` | Supported input and instructions, refusals, error kinds |
| `docs/matrix.md` | Level of every instruction, attribute, feature and target |
| `docs/arc-weak-policy.md` | Adopted policy, implemented for the classes of the application: how fields become weak under ARC and what happens to cycles |
| `ci/cue/` | Source of `.github/workflows/ci.yml` and `ci-command.yml`; regenerate with `mise run ci:gen` |

## CI

Minimal CI started with the first implementation step and expanded as milestone 1 progressed. CI runs once when a pull request is opened or marked ready for review, on a `/ci` comment and on manual dispatch. It checks on Linux that the workflow YAML matches `ci/cue`, then runs, on a GitHub-hosted macOS arm64 runner, the unit tests, the fixture tests and a bounded fuzz smoke run, and writes the commit, host, toolchain versions and skipped coverage to the job summary.

## License

Zjar is licensed under the [Apache License 2.0](LICENSE).
