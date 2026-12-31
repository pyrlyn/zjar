---
title: Zjar documentation
tags:
  - zjar
  - moc
---

# Zjar documentation

Zjar is an ahead-of-time compiler, written in Zig, that turns the JVM bytecode of an application
JAR into a native arm64 Mach-O executable through LLVM. This note is the map of the vault.

## Start here

- [[Overview]]: what the project is, what works today and what is only planned.
- [[Usage]]: the `zjar` commands, their options, exit codes and an example run.
- [[Build]]: the pinned toolchain, the build and test tasks and what CI runs.
- [[remaining-work|Remaining work]]: what is still open, by priority, with links to its source.

## How it works

- [[Architecture]]: the pipeline from a JAR to an executable and the decisions behind it.
- [[Modules]]: one section per source file, script and fixture suite.

## Reference

- [[matrix|Support matrix]]: every instruction, attribute, feature, packaging mode and target with its
  level.
- [[support|What zjar compiles and what it refuses]]: the supported input, the instruction table,
  floating-point and division semantics, error kinds and CLI exit codes. A unit test and the
  fixture scripts read its instruction tables.

- [[Benchmarks]]: what programs cost in time and memory, next to the reference JVM.

## Decisions

- [[arc-weak-policy|Policy: weak fields and cycles under ARC]]: how the AOT path will treat weak
  fields and reference cycles. Adopted and implemented, but for
  the declarations of library classes, which zjar does not have yet.

## Research

- [[jit-next|Next slice: JIT]]: notes on the separate JIT variant. Nothing in it is implemented.

## Root files

- [README.md](../README.md): status, test harness description and repository layout.
- [plan.md](../plan.md): roadmap, scope, decision log and open questions.
- [AGENTS.md](../AGENTS.md): rules for working in this repository.
- [LICENSE](../LICENSE): Apache License 2.0.
