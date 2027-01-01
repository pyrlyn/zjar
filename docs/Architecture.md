---
title: Architecture
tags:
  - zjar
  - architecture
---

# Architecture

Zjar is one executable built from `src/main.zig`. Its two commands share a front end: `inspect`
stops after verification and prints a report, and `build` continues to LLVM IR and the linker.
[[Modules]] describes each file.

## Pipeline

```mermaid
flowchart TD
    jar[JAR bytes in memory] --> zip[zip.zig: bounded ZIP reader]
    zip --> manifest[manifest.zig: main section]
    zip --> classfile[classfile.zig: class-file parser]
    manifest --> program[program.zig: reachable methods from main]
    classfile --> program
    program --> bytecode[bytecode.zig: decoder and verifier]
    opcode[opcode.zig: opcode table] --> bytecode
    bytecode --> program
    program --> inspect[inspect.zig: report on stdout]
    program --> lower[lower.zig: SSA IR]
    lower --> emit[llvm_emit.zig: textual LLVM IR]
    emit --> link[link.zig: zig clang, zig cc]
    link --> exe[arm64 Mach-O]
```

`build` (`src/compile.zig`) runs these steps in order:

1. Check the host. Anything other than macOS arm64 fails with `WrongHost` before any other work.
2. `classpath.open` opens the archive, the files that `Class-Path` names and those of
   `--class-path` ([[support#Class path]]), or finds the modules of `--module-path` ([[support#Modules]]). The main class is that of `--main-class`, the
   manifest's `Main-Class` or that of the module. From a [[support#Multi-release JARs|multi-release JAR]] come the classes that Java 17 takes.
3. `program.load` parses the classes of the JAR and those that they name in the other files, finds `main` and verifies every method reachable from it
   through `invokestatic`. `build` passes a policy that accepts the [[support#Class-file versions|class-file versions]] 45 to 61.
4. `lower.lower` turns the verified instructions into a small SSA IR.
5. `llvm_emit.emit` writes that IR as textual LLVM IR.
6. `link.link` compiles the IR with `zig clang`, compiles `src/runtime.c` (and `src/fdlibm.c` and `src/characters.c` if needed) and links with
   `zig cc`, then moves the result to the output path. With `--debug`, `debug.annotate` adds the places in the Java sources to the IR first, and the
   debug information goes to a `.dSYM` next to the output.

`inspect` (`src/inspect.zig`) uses the same class path, manifest parser, class-file parser
and `program.load`, without the Java 17 policy, and buffers its report so that nothing reaches
stdout when inspection fails.

## Design decisions

- **The front end does not know about LLVM.** The class-file parser checks the format only. The
  verifier produces typed instructions. Only `llvm_emit.zig` and `link.zig` know the target.
- **Input is untrusted.** The archive is held in memory as an immutable slice, nothing is
  extracted to disk and nothing from it is executed. The ZIP reader enforces limits on the
  archive size, the entry count and the unpacked sizes. The verifier bounds the type states it
  keeps per method, so a forged `max_locals` or frame list cannot exhaust memory. Names taken
  from the archive are escaped before printing (`src/text.zig`).
- **Malformed and unsupported are different errors.** The decoder knows the length of every JVM
  opcode, so a truncated instruction is not confused with an unsupported one. A byte that is not
  an opcode is malformed input. A real opcode outside the subset is unsupported input.
- **Only reachable code has to be in the subset.** Verification walks the code reachable from
  the method entry. Unreachable instructions must still decode, but an unsupported opcode there
  is not a refusal.
- **Stack map frames are checked, not synthesized.** At each reachable branch target the
  inferred locals and stack must be assignable to the `StackMapTable` frame. A missing or
  inconsistent frame is an error. [[support#Class files before Java 7|Older class files]] need none,
  so there the types of all paths to a target are merged until nothing changes.
- **Java semantics are defined before LLVM sees the code.** Arithmetic wraps and is emitted
  without `nsw` or `nuw`. Shift counts are masked with 31 or 63 in the IR. Floating-point
  instructions carry no fast-math flags. `sdiv` and `srem` never receive a zero divisor or
  `MIN_VALUE / -1`: a zero divisor throws, and a divisor of -1 is handled without dividing. The
  details are in [[support#Division]] and [[support#Floating point]].
- **An exception is a value.** Each check that fails jumps to a block that releases what the
  frame holds and goes to a handler or returns the exception to the caller, next to the result.
  There are no landing pads and no unwind tables. A program without a handler has none of this:
  its first exception ends it ([[support#Exceptions]]).
- **Method parameters enter through a block of their own.** Bytecode may branch back to offset
  0, and an LLVM entry block must not have predecessors.
- **The toolchain is the Zig that built zjar.** `build.zig` records the path of the Zig
  executable in the binary. `link.zig` runs `zig clang` and `zig cc` from it, without a shell,
  in a new scratch directory next to the output, each with a 60 second limit. No separate LLVM
  installation is needed.
- **A failed build leaves no artifact.** The linked file replaces the output path by a rename,
  and only after it has been checked to be a 64-bit arm64 Mach-O executable. The scratch
  directory is removed either way.
- **Builds are repeatable.** The runtime and object are linked with `-g0`, which keeps paths and
  timestamps of the build machine out of the executable. With `--debug` they are removed after the debug information is in its own file.
- **No silent fallback.** Nothing selects a JVM, a JIT or another mode because compilation
  failed.

## Runtime of a compiled program

There is no runtime library beyond [src/runtime.c](../src/runtime.c), which `link.zig` compiles
into every executable. It defines `main`, which calls the compiled entry point `zjar_entry`, the
functions that write a value as text for `println` and `+`, with the digits of Java 17 for `float` and `double`, and the
functions that make and free objects and arrays, that make the exceptions of failed checks, that
find the methods of a [[support#Stack traces|stack trace]], and that report an uncaught exception and exit with status 1.
[src/fdlibm.c](../src/fdlibm.c) has `sin`, `exp`, `pow` and the like, for the programs that use them
([[support#Math and Objects]]).
[src/characters.c](../src/characters.c) has the classes and cases of characters, with the tables in
[src/character_tables.h](../src/character_tables.h), for the programs that ask for them
([[support#Characters]]).
[src/threads.c](../src/threads.c) has the threads and the locks, for the programs that use
`java/lang/Thread` ([[support#Threads]]). One thread at a time has the turn. At each round of a loop
and at the start of each recursive method the emitted code looks at one number, whether another
thread wants the turn; the methods of `java/util/concurrent` do not (`isAtomic` in `library.zig`), so
nothing interrupts them unless they wait or call the program.
Counting references and checking an array access are small functions in the emitted LLVM IR, so
that LLVM can inline them. The fixture tests check that the executable links only `libSystem`.

## Diagnostics

`src/diagnostic.zig` maps every error of the compiler to one kind (malformed input, invalid
entry point, incompatible class-file version, unsupported input, unsupported host, toolchain
failure, I/O error, internal error) and each kind to an exit code. `inspect` and `build` print a
problem with the same text: the JAR entry, the manifest line, the class and method, the offset,
then the kind. The tables are in [[support#Errors]] and [[support#CLI exit codes]].
