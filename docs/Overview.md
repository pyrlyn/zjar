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

Zjar is at an early stage of development (`zjar --version` prints `0.0.0-dev`), and nothing has been
released. It builds real programs that stay inside what [[support]] describes. It makes no claim to
run any Java program, and [[Benchmarks]] says where its programs are slower than a JVM.

## What works today

- **Input.** A JAR with class files of Java 1.1 to 17, its [[support#Class path|class path]],
  [[support#Modules|modules]] and [[support#Multi-release JARs|multi-release JARs]]. `zjar inspect`
  lists the methods that `main` can reach and what `build` would refuse.
- **The language.** Classes, interfaces, [[support#Enums|enums]], [[support#Records|records]],
  [[support#Lambdas|lambdas]], [[support#Exceptions|exceptions]] with stack traces, arrays and
  [[support#Strings|strings]]: what `javac` makes of Java 17, but for some
  [[matrix#Features|dynamic calls]]. [[support#Reflection|Reflection]] finds what was known when the
  program was built.
- **Memory.** Objects are counted and freed at once, without a garbage collector. A program whose
  objects could form a cycle is refused, unless an [[support#Ownership file]] says which fields are
  weak or that no cycle forms. [[arc-weak-policy]] has the rules.
- **The library.** zjar has its own classes for what programs use of `java.base`, `java.logging` and
  `java.net.http`: [[support#Collections|collections]], [[support#Streams|streams]],
  [[support#Dates and times|dates]], [[support#Formats|formats]], [[support#Patterns|patterns]],
  [[support#Files|files]], [[support#Sockets|sockets]], [[support#HTTPS and TLS|HTTPS]],
  [[support#Ciphers and keys|ciphers]] and more. [[matrix]] has a row for each group.
- **Threads.** [[support#Threads|Threads]], locks, pools and futures work. One thread runs code of the
  program at a time, so they do not make a program faster.
- **Output.** An arm64 Mach-O at `--opt none` (the default) or `--opt speed`, with
  [[Usage#Debugging|debug information]] on request. The same input gives the same bytes.

Input outside of this is refused with the JAR entry, the class, the method and the bytecode offset. A
failed build creates no output file and leaves an existing one unchanged. What can only be known when
the program runs ends it with a message that begins with `zjar: not supported`. There is no fallback
to a JVM or to another mode.

Each fixture runs in the reference JVM and as a native program, and stdout, stderr and the exit status
have to be equal. See [[Build#Tests]].

## What is not there

- Programs whose objects could form a cycle that no ownership file answers.
- JNI, `finalize`, virtual threads, and classes that are loaded or made while the program runs.
- Dynamic calls of compilers other than `javac`, and dynamic constants.
- XML, SQL, desktop programs, management beans and the other modules of the JDK.
- Of the network: servers with TLS, TLS 1.3, HTTP/2, WebSocket, UNIX sockets and asynchronous channels.
- Providers of `java.security`, signed JARs, and the algorithms that [[support#Ciphers and keys]] and
  [[support#Signatures and pairs of keys]] leave out.
- Calendars other than the ISO and the Gregorian one, and words of dates in languages other than English.
- Mapped files, watching of directories and attribute views.
- Threads that run at the same time.

[[matrix]] and [[support#Input]] are the complete lists.

## Planned

Everything below is a plan recorded in [plan.md](../plan.md), not an implemented feature.

- Section 3 of the plan lists the stages toward wider support. What is left of them is above, with
  incremental builds, caching and other targets than macOS on Apple Silicon.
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
