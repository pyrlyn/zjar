---
title: Remaining work
tags:
  - zjar
  - plan
---

# Remaining work

What is left to do, as of 2026-12-31. [plan.md](../plan.md) stays the record of scope and decisions; this note only says what is open, in what order, and when it is done. [[support]] is the exact boundary of what compiles today.

Milestone 1 is complete, and most of section 3 of the plan followed. Zjar compiles class files of Java 1.1 to 17 with objects, exceptions, lambdas, threads, reflection, serialization, modules and nested JARs, and it has its own collections, streams, `java.time`, files, sockets, HTTPS and more. The only target is macOS on Apple Silicon. There is no release; the version is `0.0.0-dev`.

## P1: next

- [ ] **Publish the first `0.x` release.** People can use Zjar without building it. Done when a tag from a green commit has an executable with checksums, the versions of the toolchain, the support matrix and the known limits. Source: [plan.md, section 11](../plan.md#11-rollout-release-and-versioning).

## P2: planned scope

- [ ] **Confirm the open ownership rules.** Some rules about cycles are in the code but not confirmed by the owner. Done when each is accepted or changed and recorded in the plan. Source: [[arc-weak-policy]].
- [ ] **Add debug information and make generated code faster.** Code with many small objects takes 2 to 4 times as long as in Java. Done when a debugger shows Java source lines, and devirtualization and the removal of bounds checks are measured. Source: [plan.md, section 3.7](../plan.md#37-code-generation-targets-and-developer-tooling), [[Benchmarks]].
- [ ] **Complete the class library.** HTTP/2, WebSocket, TLS servers, security providers, mapped files, `WatchService`, more charsets, calendars and languages. Done when each is supported or listed as out of scope. Source: [plan.md, section 3.2](../plan.md#32-bytecode-and-jvm-execution-semantics).
- [ ] **Run threads in parallel.** One thread runs code of the program at a time. Done when question 15 is decided and a program with several busy threads uses several cores. Source: [plan.md, section 3.4](../plan.md#34-concurrency-and-os-integration) and [section 13](../plan.md#13-open-questions-and-known-inconsistencies).

## P3: later

- [ ] **Add JNI and the rest of reflection.** Annotated types and members of other modules are open too. Source: [plan.md, section 3.6](../plan.md#36-dynamic-java-and-native-interoperability).
- [ ] **Decide on other inputs and `finalize`.** Signed JARs are refused until there is a policy. Source: [plan.md, section 3.1](../plan.md#31-inputs-resolution-and-packaging) and [section 3.3](../plan.md#33-objects-initialization-and-runtime).
- [ ] **Evaluate other targets.** macOS x86-64, Linux and Windows, each on its own. Source: [plan.md, section 3.7](../plan.md#37-code-generation-targets-and-developer-tooling).
- [ ] **Define the JIT variant.** Its milestones and its subset are open (question 12). Source: [[jit-next]].
- [ ] **Bring older notes up to date.** [[Overview]] and [[jit-next]] describe a smaller subset than Zjar has. Done when they agree with [[support]].

## In progress

- [#92](https://github.com/pyrlyn/zjar/pull/92): collators.
- [#93](https://github.com/pyrlyn/zjar/pull/93), draft: `BreakIterator`.
- [#94](https://github.com/pyrlyn/zjar/pull/94), draft: `Bidi`.
- [#68](https://github.com/pyrlyn/zjar/pull/68): the place of the logo in the README; it has conflicts.
- [#46](https://github.com/pyrlyn/zjar/pull/46): backup of a working copy with an experiment for CI.
