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
| Java | Temurin 17.0.21.1+2 | Building the fixtures and running the reference JVM; not needed by `zig build` or by compiled programs |
| CUE | 0.18.0 | Generating the CI workflow |

The JDK gets one more use when the collections are added: `javac` rebuilds the JAR of zjar's own
library classes, and CI compares it byte for byte with the committed one
([plan.md section 3.5](../plan.md#35-java-class-library-and-launcher)). That JAR does not exist yet.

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

## Tests

| Task | Command it runs | What it does |
| --- | --- | --- |
| `mise run test:unit` | `zig build test --summary all` | Unit tests in the source files |
| `mise run test:fixtures` | `scripts/fixtures.sh` | Fixture JARs, the JVM oracle, `zjar inspect`, native builds and negative cases |
| `mise run test` | both tasks above | All tests |
| `mise run test:integers` | `scripts/fixtures.sh --integers` | Extended `int` and `long` differential run, with an optional seed |
| `mise run test:fuzz` | `zig build test --fuzz=15000` | Bounded fuzz smoke run |

`scripts/fixtures.sh` uses the executable at `zig-out/bin/zjar`. It compiles each fixture with
`javac --release 17`, packs a repeatable JAR and records the stdout, stderr and exit status of
the JVM. It then builds a native binary at `--opt none` and `--opt speed` and runs each with an
empty environment in a sandbox that hides the JDK. The three results must match the JVM. Each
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

`mise run ci:check` runs first, on Linux. Then a GitHub-hosted `macos-15` runner, with a 30 minute
limit, installs the pinned tools through mise and runs `mise run test:unit`,
`mise run test:fixtures` and `mise run test:fuzz`. Its last step writes the commit, the host and the
tool versions to the job summary. The required check `macOS arm64` passes when both jobs passed.
