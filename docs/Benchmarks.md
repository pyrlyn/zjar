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

Apple M3 Max, macOS 27.0.1, Java 17.0.21.1+2, Zig 0.17.1, 2027-01-01. The computer had other light work.

| Program | Java, ms | `--opt none`, ms | `--opt speed`, ms | speed / Java |
| --- | ---: | ---: | ---: | ---: |
| `sieve` | 10.0 | 101.9 | 9.5 | 1.0 |
| `tree` | 1.8 | 54.2 | 4.8 | 2.6 |
| `matrix` | 2.9 | 48.6 | 3.9 | 1.3 |
| `map` | 7.1 | 174.3 | 17.2 | 2.4 |
| `words` | 24.8 | 307.0 | 46.0 | 1.9 |
| `list` | 11.2 | 260.5 | 27.7 | 2.5 |
| `streams` | 2.1 | 46.9 | 4.9 | 2.3 |
| `sort` | 31.6 | 254.9 | 41.8 | 1.3 |
| `shapes` | 4.0 | 43.8 | 3.4 | 0.8 |
| `fib` | 22.6 | 84.0 | 39.4 | 1.7 |
| `text` | 13.2 | 185.1 | 10.5 | 0.8 |
| start | 34.9 | 3.3 | 2.9 | |
| peak memory, MB | 639 | 97 | 78 | |

The same run built the program in 0.94 s at `none` (2,677,192 bytes) and in 2.74 s at `speed` (653,288 bytes).

What the numbers say:

- A loop over an array of numbers, text of ASCII characters and calls of methods that a few classes override are as fast as in Java.
- Code that makes and drops many small objects takes 2 to 3 times as long. Each object is counted and freed on its own, where the JVM only moves a pointer and drops all that is dead at once.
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

The steps of direct calls and checks that cannot fail came after that. These are milliseconds at `--opt speed` on 2027-01-01, the fastest of 55 rounds each. The programs of all steps ran by turns.

| Program | Java | Before | LLVM knows what each load and store accesses | It knows the contents of constants | Two possible methods are compared and called directly | Small objects are cleared and freed without a call |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `sieve` | 8.5 | 9.6 | 9.6 | 9.1 | 9.1 | 9.1 |
| `tree` | 1.3 | 5.1 | 5.1 | 5.1 | 5.2 | 4.5 |
| `matrix` | 2.4 | 4.2 | 3.8 | 3.8 | 3.8 | 3.8 |
| `map` | 5.7 | 20.8 | 20.5 | 20.6 | 20.2 | 16.8 |
| `words` | 18.8 | 45.6 | 45.4 | 45.4 | 45.2 | 44.9 |
| `list` | 8.8 | 31.7 | 31.5 | 28.9 | 28.8 | 27.0 |
| `streams` | 1.9 | 6.0 | 6.0 | 6.2 | 6.0 | 4.8 |
| `sort` | 23.8 | 40.8 | 41.1 | 41.0 | 40.8 | 40.9 |
| `shapes` | 3.5 | 7.3 | 7.2 | 8.6 | 3.3 | 3.3 |
| `fib` | 20.9 | 37.8 | 37.7 | 37.8 | 37.8 | 37.8 |
| `text` | 12.8 | 9.5 | 9.6 | 9.5 | 9.3 | 9.2 |
