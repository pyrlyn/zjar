---
title: Build and test
tags:
  - zjar
  - guide
---

# Build and test

## Toolchain

[mise.toml](../mise.toml) pins the tools:

| Tool | Version | Used for |
| --- | --- | --- |
| Zig | 0.17.1 | Building zjar, and at run time for `zig clang` and `zig cc` |
| Java | Temurin 17.0.21.1+2 | Building the fixtures, running the reference JVM and rebuilding the [[#Library JAR]]; not needed by `zig build` or by compiled programs |
| CUE | 0.18.0 | Generating the CI workflow |

No separate LLVM installation is needed. `zjar build` uses the same Zig executable that built
zjar: `build.zig` records its path in the binary.

The host must be macOS on Apple Silicon. `zjar build` refuses any other host, and the fixture
script relies on `/usr/bin/sandbox-exec`, `otool` and `perl`.

```bash
mise install
```

## Build

```bash
mise run build
```

This runs `zig build` and installs the executable at `zig-out/bin/zjar`. `zig build run -- <args>`
builds and runs it.

## Library JAR

`java/lang/Iterable` and the collections are written in Java, in [library/](../library/)
([[support#Collections]]). `src/library.jar` has their classes. It is committed, and `zig build` embeds
it, so only a change of these sources needs the JDK. Commit the JAR with the sources:

```bash
mise run library:gen
```

```bash
mise run library:check
```

The class `Arrays` in it is only for the compiler: zjar has that class from `src/arrays.zig`, and the JAR has
only the lists of `Arrays.asList`.

Both run [scripts/library.sh](../scripts/library.sh), which compiles the sources with the pinned
`javac --release 17`, with every warning an error, and packs a JAR with a fixed date and order. The
same sources give the same bytes on every computer and in every time zone. `library:check` fails when
the committed JAR has other bytes. Both also compare the public classes with those of Java 17
([scripts/LibraryApi.java](../scripts/LibraryApi.java)): a method may be missing, as a call of it is
refused, but none may be there that Java does not have, or be inherited where Java has its own.

The sources are written for zjar, from what the documentation of Java says. Nothing is copied from
OpenJDK ([plan.md section 3.5](../plan.md#35-java-class-library-and-launcher)).

## Tests

| Task | Command it runs | What it does |
| --- | --- | --- |
| `mise run test:unit` | `zig build test --summary all` | Unit tests in the source files |
| `mise run test:fixtures` | `scripts/fixtures.sh` | Fixture JARs, the JVM oracle, `zjar inspect`, native builds and negative cases |
| `mise run test` | both tasks above | All tests |
| `mise run test:integers` | `scripts/fixtures.sh --integers` | Extended `int` and `long` differential run, with an optional seed |
| `mise run test:fuzz` | `zig build test --fuzz=15000` | Bounded fuzz smoke run |
| `mise run bench` | `scripts/bench.sh` | [[Benchmarks]] against the reference JVM. Not in CI, whose computers are shared |

`scripts/fixtures.sh` builds `zig-out/bin/zjar` in the mode ReleaseSafe, which keeps the checks at run
time and halves the time of a run; the unit tests and the fuzzer use a Debug build. It compiles each fixture with
`javac --release 17`, or the release in its file `release`, packs a repeatable JAR and records the stdout, stderr and exit status of
the JVM. It then builds a native binary at `--opt none` and `--opt speed` and runs each with an
empty environment in a sandbox that hides the JDK and lets it start no other program. A fixture with
the file `programs` may start those of the system, but no Java. The three results must match the JVM. For a
release before 7, which `javac` 17 does not know, `scripts/Older.java` changes the version of the class files. Each
process it runs under test has a 30 second limit. Output goes to
`build/fixtures/<suite>/<name>/`, or `build/integers/` for the extended run.

The extended run takes a seed in decimal or hex:

```bash
mise run test:integers -- 0x5eed17
```

One unit test compares the instruction tables in [[support#Instructions]] with the opcode table
in `src/opcode.zig`, so a change to the supported set has to update both. The fixture scripts
read the same tables.

[README.md](../README.md#build-and-test) describes the generated programs, the coverage checks
and the negative controls in detail. [[Modules#Test scripts]] lists the scripts.

## CI

The workflow is described in [ci/cue](../ci/cue), on top of the shared rules of
[pyrlyn/ci](https://github.com/pyrlyn/ci). `.github/workflows/ci.yml` and
`ci-command.yml` are generated from it and must not be edited by hand.

```bash
mise run ci:gen
```

```bash
mise run ci:check
```

`ci:gen` regenerates the YAML, `bash ci/cue/gen.sh update` takes the newest pyrlyn/ci first, and `ci:check` fails when the committed YAML differs from the CUE
source.

CI starts by itself once, when a pull request is opened or marked ready for review; drafts and
later pushes start nothing. Comment `/ci` or `run ci` on the pull request to run it for the last
commit, for example after merging `main` into the branch. It can also be started by manual dispatch.

`mise run ci:check` runs first, on Linux. Then two GitHub-hosted `macos-15` runners, each with a 60
minute limit, install the pinned tools through mise and share the checks. The first runs `mise run
library:check`, `mise run test:unit` and `mise run test:fixtures -- --part 1`, the second `mise run
test:fixtures -- --part 2` and `mise run test:fuzz`. Each positive fixture is in one part, and the
first part also has the fixtures that the later stages of the script use, and those stages. The last
step writes the commit, the host and the tool versions to the job summary. The required check
`macOS arm64` passes when all jobs passed.
