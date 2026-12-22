#!/bin/sh
# Generates .github/workflows/ci.yml from ci/ci.cue. With --check, fails when
# the committed YAML differs from what ci/ci.cue produces.
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
target="$root/.github/workflows/ci.yml"

generate() {
    echo "# Generated from ci/ci.cue by scripts/ci-gen.sh. Do not edit by hand."
    cue export "$root/ci/ci.cue" -e workflow --out yaml
}

if [ "${1:-}" = "--check" ]; then
    generate | diff -u "$target" - || {
        echo "ci-gen: $target is out of date; run: mise run ci:gen" >&2
        exit 1
    }
else
    # Generate first: a failed `cue export` must not truncate the workflow.
    yaml=$(generate)
    printf '%s\n' "$yaml" >"$target"
fi
