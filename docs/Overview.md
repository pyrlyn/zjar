---
title: Overview
tags:
  - zjar
  - overview
---

# Overview

Zjar is an ahead-of-time compiler written in Zig. It reads an application JAR, verifies the JVM
bytecode reachable from `main`, lowers it to LLVM IR and produces a native executable. The
executable does not start, embed or link a JVM. The only target is macOS on Apple Silicon
(arm64 Mach-O, macOS 15 or later).

Zjar is not a Java source compiler and not a JAR launcher. It consumes bytecode, so the source
language does not matter, but a program compiles only if every reachable instruction is inside
the supported subset.

## Who it is for

Today the project is at an early development stage (`zjar --version` prints `0.0.0-dev`) and is
useful to people working on the compiler itself. It makes no general Java compatibility or
performance claim. [[support]] is the exact boundary of what compiles.

## What works today

Milestone 1 of [plan.md](../plan.md) is complete, and parts of its section 3.2 have been added
since.

- `zjar inspect` reads a JAR with a bounded ZIP reader, parses the manifest and every class
  file, selects the entry point and lists the methods reachable from `main`, with notes about
  anything `build` would refuse.
- `zjar build` compiles the supported subset to an arm64 Mach-O at `--opt none` (the default) or
  `--opt speed`.
- The subset covers `int`, `long`, `float` and `double` locals, arguments and results; integer
  and floating-point arithmetic; integer division and remainder with JVM semantics; shifts, bitwise
  operations, conversions, comparisons, branches, switches and loops; static calls inside the
  same JAR; and `System.out.println` of an `int`, `long`, `float` or `double`. The full list is in
  [[support#Instructions]].
- Input outside the subset is refused with a diagnostic that names the JAR entry, class, method
  and bytecode offset. A failed build creates no output file and leaves an existing one
  unchanged. There is no fallback to a JVM or to another mode.
- Native builds of the fixtures are compared with the reference JVM on stdout, stderr and exit
  status. See [[Build#Tests]].

## What is not there

These are refused today: objects that could
form a cycle that no ownership file answers, strings, exception messages, `invokedynamic`, library calls other than the `println` pattern, JNI, reflection
and threads. The executable ignores its command-line arguments. [[support#Input]] lists the refusals precisely.

## Planned

Everything below is a plan recorded in [plan.md](../plan.md), not an implemented feature.

- Section 3 of the plan lists the stages toward wider support: inputs and packaging, the rest of
  the bytecode set, objects and the runtime, concurrency, the class library, dynamic features
  and further targets. The arithmetic of section 3.2 is complete; its other parts need objects.
- The AOT path manages memory with reference counting and weak references, without a garbage
  collector. Arrays and objects are counted today ([[support#Objects]]), and programs whose objects
  could form a cycle are refused unless the user answers for them. [[arc-weak-policy]] is the adopted policy for weak fields and
  cycles; an [[support#Ownership file]] declares them.
- A separate JIT variant is planned. [[jit-next]] describes its first slice.
- The provisional CLI in the plan includes `zjar build --emit-llvm`. The current command does
  not accept that option.

The open questions of the plan (section 13) belong to the repository owner. Questions 8 and
15 are open, questions 12 and 14 are partly resolved, and the rest are resolved or resolved for
milestone 1.

## Relation to other pyrlyn projects

Zjar has no package dependencies: `build.zig.zon` declares none, and the build uses only the Zig
toolchain. The plan names [ZJIT](https://github.com/pyrlyn/zjit) and
[ZGC](https://github.com/pyrlyn/zgc) as the libraries of the planned JIT variant. Neither is
used by the current code.
