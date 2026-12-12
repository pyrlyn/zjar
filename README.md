# Zjar

Zjar is a planned ahead-of-time compiler, written in Zig, that turns the JVM bytecode of an application JAR into a native executable through LLVM. The first target is macOS on Apple Silicon (arm64 Mach-O). The produced executable must not start, embed or link a JVM.

**Status:** early development. `zjar build` does not exist yet, and no compatibility or performance claim is made. The roadmap, scope and decisions are in [plan.md](plan.md).

## What works today

- `zjar inspect app.jar` reads a JAR with a bounded, read-only ZIP reader (stored and deflated entries, CRC-checked, size limits, no ZIP64, no extraction to disk), parses the main section of `META-INF/MANIFEST.MF` and reports entries, `Main-Class`, class-file versions and the things milestone 1 refuses (multi-release JARs, `Class-Path`, versions other than the Java 17 baseline, preview classes).
- Errors name the input file, the JAR entry and, for the manifest, the line; nothing is written to stdout when inspection fails.
- Two milestone 1 fixtures are built from Java source at test time and run on the reference JVM to record the oracle output.

```text
$ zjar inspect build/fixtures/m1/loop-branch-call/loop-branch-call.jar
archive: build/fixtures/m1/loop-branch-call/loop-branch-call.jar
entries: 6 (classes 2, directories 3, other 1)
main-class: com.example.Main
class-file versions:
  61.0: 2 class(es)
notes:
  none
```

Exit status is provisional: `0` on success, `1` on any failure, until the exit codes in plan.md open question 4 are decided.

## Build and test

Tools are pinned in [mise.toml](mise.toml): Zig 0.17.1, Temurin JDK 17 (fixtures and oracle only) and CUE (CI generation).

```bash
mise install
```

```bash
mise run build
```

```bash
mise run test
```

`mise run test` runs the unit tests (`zig build test`) and `scripts/fixtures.sh`, which compiles every fixture under `fixtures/` with `javac --release 17`, packs a repeatable JAR, records the JVM's stdout, stderr and exit status under `build/fixtures/`, checks `zjar inspect` on it and checks that damaged archives are refused. `mise run test:fuzz` runs a bounded fuzz smoke run of the inspect path; `zig build test --fuzz` fuzzes without a bound.

## Layout

| Path | Contents |
| --- | --- |
| `src/zip.zig` | Bounded ZIP reader and its tests |
| `src/manifest.zig` | Manifest main-section parser and its tests |
| `src/inspect.zig` | `zjar inspect` report |
| `src/main.zig` | Command-line entry point |
| `fixtures/<suite>/<name>/` | Java sources of a fixture and the expected JVM stdout |
| `scripts/fixtures.sh` | Builds fixtures and records the JVM oracle |
| `ci/ci.cue` | Source of `.github/workflows/ci.yml`; regenerate with `mise run ci:gen` |

## CI

CI runs on pull requests and manual dispatch on a GitHub-hosted macOS arm64 runner. It checks that the workflow YAML matches `ci/ci.cue`, runs the unit tests, the fixture tests and a bounded fuzz smoke run, and writes the commit, host, toolchain versions and skipped coverage to the job summary.

## License

No license has been chosen yet (plan.md open question 19).
