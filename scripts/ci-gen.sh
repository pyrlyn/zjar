#!/bin/sh
# Generates .github/workflows/ci.yml and ci-command.yml from ci/ci.cue. With --check, fails when
# the committed YAML differs from what ci/ci.cue produces.
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)

# generate <expression in ci/ci.cue>
generate() {
    echo "# Generated from ci/ci.cue by scripts/ci-gen.sh. Do not edit by hand."
    cue export "$root/ci/ci.cue" -e "$1" --out yaml
}

# emit <expression> <file> [--check]
emit() {
    target="$root/.github/workflows/$2"
    # Generate first: a failed `cue export` must not truncate the workflow or pass the check.
    yaml=$(generate "$1")
    if [ "${3:-}" = "--check" ]; then
        printf '%s\n' "$yaml" | diff -u "$target" - || {
            echo "ci-gen: $target is out of date; run: mise run ci:gen" >&2
            exit 1
        }
    else
        printf '%s\n' "$yaml" >"$target"
    fi
}

emit workflow ci.yml "${1:-}"
emit command ci-command.yml "${1:-}"
