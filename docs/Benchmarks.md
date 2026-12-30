---
title: Benchmarks
tags:
  - zjar
  - reference
---

# Benchmarks

`mise run bench` measures the programs in [benchmarks/](../benchmarks/src/com/example/Main.java) with the reference JVM and as built by `zjar build` at both levels ([scripts/bench.sh](../scripts/bench.sh)). It takes about half a minute. It fails if a program gives another result than in Java, and it judges no time: that depends on the computer, so it is not in CI.

Each program spends its time on one thing. The table has the fastest of five rounds in one process, so the JVM has compiled the hot code by then. `start` is the mean of 20 runs of a program that does nothing, and the peak memory is that of all programs in one process with the default settings of the JVM, which takes as much as the computer lets it.

## Results

Apple M3 Max, macOS 27.0.1, Java 17.0.21.1+2, Zig 0.17.1, 2026-12-27. The computer had other light work.

| Program | Java, ms | `--opt none`, ms | `--opt speed`, ms | speed / Java |
| --- | ---: | ---: | ---: | ---: |
| `sieve` | 9.7 | 102.3 | 10.1 | 1.0 |
| `tree` | 1.4 | 54.0 | 5.9 | 4.3 |
| `matrix` | 2.5 | 45.9 | 4.4 | 1.8 |
| `map` | 6.3 | 167.3 | 22.5 | 3.6 |
| `words` | 22.1 | 297.4 | 50.3 | 2.3 |
| `list` | 9.3 | 257.4 | 34.5 | 3.7 |
| `streams` | 2.2 | 44.5 | 6.1 | 2.8 |
| `sort` | 25.2 | 245.3 | 45.1 | 1.8 |
| `shapes` | 3.8 | 39.1 | 7.6 | 2.0 |
| `fib` | 21.4 | 91.5 | 41.4 | 1.9 |
| `text` | 13.0 | 188.2 | 10.3 | 0.8 |
| start | 40.6 | 3.7 | 3.5 | |
| peak memory, MB | 629 | 97 | 78 | |

The same run built the program in 1.10 s at `none` (2,554,808 bytes) and in 2.90 s at `speed` (685,048 bytes).

What the numbers say:

- A loop over an array of numbers and text of ASCII characters are as fast as in Java.
- Code that makes and drops many small objects takes 2 to 4 times as long. Each object is counted and freed on its own, where the JVM only moves a pointer and drops all that is dead at once.
- `fib` does nothing but call itself. Each call checks the [[support#Stack overflow|depth of the stack]], and each return if there is an [[support#Exceptions|exception]].
- `--opt none` is for finding defects. It checks the counts, and LLVM leaves the code as it is written.
- A program starts in a tenth of the time of the JVM and needs an eighth of its memory.

None of this says how fast another program is.

## What was measured before

These are the times at `--opt speed` divided by those of Java, before and after [plan.md](../plan.md) section 3.7 began. Each step was kept because the numbers got better.

| Program | Before | Methods borrow arguments | Pool for small objects, inline check of classes | Counts only where something can free | Text in ASCII |
| --- | ---: | ---: | ---: | ---: | ---: |
| `sieve` | 1.0 | 1.1 | 1.1 | 1.1 | 1.1 |
| `tree` | 8.9 | 7.1 | 4.0 | 4.0 | 4.2 |
| `matrix` | 3.1 | 3.1 | 3.1 | 1.6 | 1.8 |
| `map` | 8.6 | 6.6 | 4.7 | 4.0 | 3.5 |
| `words` | 2.1 | 2.6 | 2.6 | 2.3 | 2.5 |
| `list` | 7.8 | 4.4 | 4.5 | 3.5 | 3.7 |
| `streams` | 4.8 | 4.3 | 3.0 | 3.0 | 2.9 |
| `sort` | 2.4 | 1.7 | 1.5 | 1.6 | 1.9 |
| `shapes` | 5.9 | 2.4 | 2.0 | 2.4 | 2.2 |
| `fib` | 1.8 | 1.8 | 1.8 | 1.8 | 1.9 |
| `text` | 4.4 | 4.2 | 4.3 | 4.1 | 0.7 |

A difference of a few tenths is the noise of the computer.
