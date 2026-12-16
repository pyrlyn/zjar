#!/bin/sh
# Builds every fixture JAR from source, records the reference JVM run (the
# oracle: stdout, stderr, exit status) and checks `zjar inspect` on it.
#
# Output goes to build/fixtures/<suite>/<name>/. Fixture JARs are never
# checked in (plan.md section 2, task 8). Once `zjar build` exists this script
# also runs the native executable and compares it with the oracle.
set -eu

root=$(cd "$(dirname "$0")/.." && pwd)
out="$root/build/fixtures"
zjar="$root/zig-out/bin/zjar"
timeout_s=30
# Fixed timestamp so repeated JAR builds are byte-identical.
jar_date=2026-01-01T00:00:00Z

# Runs a command with a wall-clock limit (macOS has no coreutils `timeout`).
bounded() {
    perl -e 'alarm shift; exec @ARGV or die "exec: $!"' "$timeout_s" "$@"
}

fail() {
    echo "fixtures: FAIL: $*" >&2
    exit 1
}

javac_major=$(javac -version 2>&1 | sed -E 's/^javac ([0-9]+).*/\1/')
[ "$javac_major" = 17 ] || fail "javac 17 required (found: $(javac -version 2>&1)); run inside mise"

(cd "$root" && zig build)

rm -rf "$out"
count=0
for dir in "$root"/fixtures/*/*/; do
    dir=${dir%/}
    name=$(basename "$dir")
    suite=$(basename "$(dirname "$dir")")
    work="$out/$suite/$name"
    mkdir -p "$work/classes"

    srcs=$(find "$dir/src" -name '*.java' | sort)
    # shellcheck disable=SC2086
    javac --release 17 -encoding UTF-8 -d "$work/classes" $srcs
    jar --create --file "$work/$name.jar" --date "$jar_date" \
        --main-class com.example.Main -C "$work/classes" .

    status=0
    bounded java -jar "$work/$name.jar" >"$work/oracle.stdout" 2>"$work/oracle.stderr" || status=$?
    echo "$status" >"$work/oracle.status"

    bounded "$zjar" inspect "$work/$name.jar" >"$work/inspect.stdout" 2>"$work/inspect.stderr" \
        || fail "$suite/$name: zjar inspect failed: $(cat "$work/inspect.stderr")"
    grep -qx 'main-class: com.example.Main' "$work/inspect.stdout" \
        || fail "$suite/$name: inspect did not report the main class"
    grep -qxF 'entry-point: com/example/Main.main([Ljava/lang/String;)V' "$work/inspect.stdout" \
        || fail "$suite/$name: inspect did not report the entry point"
    grep -Eqx '  61\.0: [0-9]+ class\(es\)' "$work/inspect.stdout" \
        || fail "$suite/$name: inspect did not report class-file version 61.0"
    if grep -q '^  - ' "$work/inspect.stdout"; then
        fail "$suite/$name: unexpected inspect notes: $(grep '^  - ' "$work/inspect.stdout")"
    fi

    if [ -f "$dir/expected.stdout" ]; then
        cmp -s "$dir/expected.stdout" "$work/oracle.stdout" \
            || fail "$suite/$name: JVM stdout differs from expected.stdout (toolchain drift?)"
    fi

    # Repeatability: a second JAR build must be byte-identical.
    jar --create --file "$work/again.jar" --date "$jar_date" \
        --main-class com.example.Main -C "$work/classes" .
    cmp -s "$work/$name.jar" "$work/again.jar" || fail "$suite/$name: JAR build is not repeatable"

    echo "fixtures: ok: $suite/$name (oracle exit $status)"
    count=$((count + 1))
done

[ "$count" -gt 0 ] || fail "no fixtures found"

# CLI negative checks: a damaged archive fails with a non-zero status, names
# the input on stderr and writes nothing to stdout.
neg="$out/negative"
mkdir -p "$neg"
first_jar=$(find "$out" -name '*.jar' ! -name again.jar | sort | head -n 1)
head -c 100 "$first_jar" >"$neg/truncated.jar"
printf 'not a zip' >"$neg/garbage.jar"
for bad in "$neg/truncated.jar" "$neg/garbage.jar" "$neg/missing.jar"; do
    if bounded "$zjar" inspect "$bad" >"$neg/stdout" 2>"$neg/stderr"; then
        fail "inspect accepted $bad"
    fi
    [ ! -s "$neg/stdout" ] || fail "inspect wrote to stdout for $bad"
    grep -q "$bad" "$neg/stderr" || fail "inspect error does not name $bad"
done
# A damaged class inside a valid JAR: stderr names the entry and the
# class-file offset, stdout stays empty.
first_dir=$(dirname "$first_jar")
rm -rf "$neg/classes"
cp -R "$first_dir/classes" "$neg/classes"
head -c 40 "$first_dir/classes/com/example/Main.class" >"$neg/classes/com/example/Main.class"
jar --create --file "$neg/bad-class.jar" --date "$jar_date" \
    --main-class com.example.Main -C "$neg/classes" .
if bounded "$zjar" inspect "$neg/bad-class.jar" >"$neg/stdout" 2>"$neg/stderr"; then
    fail "inspect accepted a truncated class"
fi
[ ! -s "$neg/stdout" ] || fail "inspect wrote to stdout for a truncated class"
grep -qF 'bad-class.jar!/com/example/Main.class: class-file offset ' "$neg/stderr" \
    || fail "truncated class error does not name the entry and offset: $(cat "$neg/stderr")"

# An invalid --main-class value is a command-line error.
if bounded "$zjar" inspect "$first_jar" --main-class com/example/Main >"$neg/stdout" 2>"$neg/stderr"; then
    fail "inspect accepted --main-class com/example/Main"
fi
grep -q BadMainClassName "$neg/stderr" || fail "bad --main-class not reported: $(cat "$neg/stderr")"
echo "fixtures: ok: negative CLI checks"
echo "fixtures: $count passed; native comparison skipped: zjar build not implemented"
