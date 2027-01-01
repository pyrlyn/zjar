---
title: "Next slice: JIT"
tags:
  - zjar
  - research
---

# Next slice: JIT

This note is the following slice. It is not a decision, and it does not implement anything.

Standalone AOT stays the primary path. It uses reference counting with weak references and no garbage collector ([[support#Objects]], [[arc-weak-policy]]).

JIT is a separate variant: LLVM together with [ZJIT](https://github.com/pyrlyn/zjit) and [ZGC](https://github.com/pyrlyn/zgc). On that path a garbage collector is added. It does not replace AOT. Nothing selects AOT, JIT, or a JVM because another mode failed. The choice has to be explicit.

plan.md open question 12 is still open: the JIT milestones, and whether the JIT starts with everything that AOT supports. Until that boundary is chosen, this slice does not add a mode flag, a dependency, or a test. The parity test, once the boundary exists, is the same corpus as the AOT fixtures: stdout, stderr, and exit status against `java -jar`.

## What ZJIT offers today

Checked on 2026-12-16 against ZJIT commit `5ba4be44a197bead53db430e8dfe85c347ac515b` (version 0.4.0, Apache 2.0, no dependencies, Zig 0.17).

- It has its own compiler: a text IR with a parser, a verifier and an interpreter, register allocation, an optimizer, and an AArch64 backend. Executable memory follows W^X (`MAP_JIT` on Apple silicon).
- The integer type of the IR is `i64` only. A Java `int` has to be kept sign-extended, with `shl 32` and `sar 32` after each operation that can wrap. A shift count has to be masked by zjar, as in the AOT path.
- A JIT function calls another function by its absolute address. Calls by symbol are for object files. Mutual recursion needs a table of addresses or stubs.
- LLVM is not needed for any of this. ZJIT can use LLVM only through its optional `bc2jit` backend, which takes ZJIT's own KXBC bytecode and needs an external `libLLVM`. mise.toml does not pin one.

A throwaway program outside this repository used ZJIT as a Zig package with Zig 0.17.1 on macOS arm64. It compiled one function with a loop, a branch, wrapping `int` arithmetic and calls to a print function, and gave the expected values in Debug and ReleaseFast. This shows that the pieces fit. It is not an implementation, and no JAR was involved.

## What the owner has to decide first

1. **Subset** (open question 12): does the JIT start from everything that AOT supports ([[support]]), or from the integers and static calls of [plan.md](../plan.md) section 2? Sharing it would let both use one decoder, one verifier (`src/bytecode.zig`) and one IR (`src/lower.zig`).
2. **The role of LLVM.** ZJIT alone can compile the subset. The plan says "LLVM together with ZJIT". Is LLVM a second, optimizing tier, a reference to test against, or not part of the first slice? The first two need a pinned `libLLVM`.
3. **The command.** The mode has to be explicit and marked as experimental, for example `zjar run --jit app.jar`. The name is not chosen.
4. **The garbage collector.** Programs allocate now, so a JIT for all of them needs ZGC from the start. Only a slice with the integers and static calls of section 2 could do without.

If the answers are "section 2 first" and "ZJIT alone first", the first slice is a backend that turns the existing IR into ZJIT's IR, plus the fixtures in `fixtures/m1` run through it.
