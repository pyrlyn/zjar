---
title: Usage
tags:
  - zjar
  - guide
---

# Usage

There is no release and no installer. Build zjar from source as described in [[Build]]; the
executable is `zig-out/bin/zjar`. It runs on macOS on Apple Silicon.

## Commands

```text
usage: zjar inspect <app.jar> [--main-class <name>] [--ownership <file>]
                    [--reflect <file>]
                    [--class-path <file>:...] [--module-path <file>:...]
       zjar build <app.jar> -o <output> [--main-class <name>] [--ownership <file>]
                  [--class-path <file>:...] [--module-path <file>:...]
                  [--reflect <file>] [--opt none|speed] [--debug]
       zjar --version
       zjar --help
```

`-h` is accepted in place of `--help`. There is no configuration file and no environment
variable that zjar reads.

### inspect

`zjar inspect` reports what a JAR contains. It does not execute bytecode, run a linker or write
a file. The report goes to stdout. Nothing is written to stdout when inspection fails.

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

A successful inspection may carry notes about things `build` would refuse. It still exits with
status 0 and does not guarantee a successful build.

### build

`zjar build` compiles the JAR to an arm64 Mach-O executable.

| Option | Meaning |
| --- | --- |
| `-o <output>` | Path of the executable. Required. |
| `--main-class <name>` | Entry class, overriding the manifest's `Main-Class`. |
| `--ownership <file>` | Which fields are weak and which classes never form a cycle: [[support#Ownership file]]. |
| `--reflect <file>` | Classes that the program finds by names that are no strings in it: [[support#Reflection]]. |
| `--class-path <list>` | JARs and directories with the classes that the JAR needs, with `:` between them, in the order of `java -cp`. They come after those that `Class-Path` in the manifest names: [[support#Class path]]. |
| `--module-path <list>` | Compile the JAR as a module, with the modules that it needs from these JARs and directories: [[support#Modules]]. |
| `--opt none` | No optimization. This is the default. |
| `--opt speed` | Optimize with `-O2`. |
| `--debug` | Also write `<output>.dSYM`, from which a debugger knows the files, the lines and the methods of Java: [[Usage#Debugging]]. |

```bash
zjar build app.jar -o app
```

```bash
zjar build app.jar -o app --opt speed
```

```bash
zjar build app.jar -o app --class-path lib/a.jar:lib/b.jar
```

```bash
zjar build app.jar -o app --module-path lib
```

A failed build prints one error on stderr, creates no output file and leaves an existing one
unchanged. The same JAR, class path, module path, ownership file, zjar and toolchain give byte-identical executables.

### Debugging

```bash
zjar build app.jar -o app --debug
```

The program is the same as without the option, but for the identifier that it shares with `app.dSYM`. LLDB finds that directory next to the program. It needs the sources in the directories of their packages, so start it where `com/example/Main.java` is, or name that place with `settings set target.source-map . <directory>`.

```bash
lldb app
```

```text
(lldb) breakpoint set -f Main.java -l 16
(lldb) breakpoint set -n com.example.Main.main
(lldb) run
(lldb) bt
```

`bt`, `next`, `step` and `finish` work with the lines of Java. With `--opt speed` a method can be part of its caller, which LLDB marks with `[inlined]`, and lines can run in another order. The lines are those of the class files, so a JAR that was compiled with `-g:none` has methods without lines. Variables are not described: LLDB does not show their values. The option needs `dsymutil` and `strip` of the command line tools of Xcode.

## From a JAR to a running program

After `mise run test` has built the fixtures:

```bash
zig-out/bin/zjar build build/fixtures/m1/loop-branch-call/loop-branch-call.jar -o loop
```

```bash
./loop
```

It prints `95` and `3628800`, the same as `java -jar` on that JAR.

## What a JAR must look like

The JAR must have a `Main-Class` (or be given `--main-class`), contain only class files of Java 1.1 to 17
(versions 45 to 61), have its libraries on the class path, and keep all code reachable from `public static void main(String[])` inside the
supported subset. [[support#Input]] and [[support#Instructions]] give the exact boundary.

The compiled program differs from the JVM in three documented ways: it reads and writes
strings as UTF-8 whatever the locale, a lack of memory cannot be caught, and stack
traces leave out the methods of `java.base`.

## Exit codes

| Code | Failure |
| --- | --- |
| `0` | Success, including an `inspect` report with notes |
| `1` | Invalid command line or I/O error |
| `2` | Malformed input or invalid entry point |
| `3` | Unsupported input or incompatible class-file version |
| `4` | Compiler toolchain or linker failure |
| `5` | Unsupported target or host |
| `6` | Internal error |

These codes apply to `zjar` itself. A compiled program has its own exit status.
[[support#CLI exit codes]] has examples, and [[support#Errors]] lists the error texts.
