#!/bin/sh
# Builds every fixture JAR from source, records the reference JVM run (the
# oracle: stdout, stderr, exit status) and checks `zjar inspect` on it.
#
# Output goes to build/fixtures/<suite>/<name>/. Fixture JARs are never
# checked in (plan.md section 2, task 8). Positive fixtures are also compiled
# with `zjar build` and compared with the JVM oracle. Negative fixtures must
# fail without leaving an output file.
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
for dir in "$root"/fixtures/m1/*/; do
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
    grep -qxF '  com/example/Main.main([Ljava/lang/String;)V' "$work/inspect.stdout" \
        || fail "$suite/$name: inspect did not reach main: $(sed -n '/^reachable:/,/^methods:/p' "$work/inspect.stdout")"
    if [ "$name" = loop-branch-call ]; then
        for method in 'com/example/Util.isEven(I)Z' 'com/example/Util.square(I)I' 'com/example/Util.factorial(I)I'; do
            grep -qxF "  $method" "$work/inspect.stdout" \
                || fail "$suite/$name: inspect did not reach $method"
        done
    fi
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

    for opt in none speed; do
        native="$work/native-$opt"
        rm -f "$native"
        bounded "$zjar" build "$work/$name.jar" -o "$native" --opt "$opt" \
            >"$work/build.stdout" 2>"$work/build.stderr" \
            || fail "$suite/$name: zjar build --opt $opt failed: $(cat "$work/build.stderr")"
        [ ! -s "$work/build.stdout" ] || fail "$suite/$name: zjar build wrote to stdout"
        nstatus=0
        bounded "$native" >"$work/native.stdout" 2>"$work/native.stderr" || nstatus=$?
        cmp -s "$work/oracle.stdout" "$work/native.stdout" \
            || fail "$suite/$name: native stdout (--opt $opt) differs from the JVM"
        cmp -s "$work/oracle.stderr" "$work/native.stderr" \
            || fail "$suite/$name: native stderr (--opt $opt) differs from the JVM"
        [ "$nstatus" = "$status" ] || fail "$suite/$name: native exit $nstatus, JVM exit $status (--opt $opt)"
    done
    file "$work/native-none" | grep -q 'Mach-O 64-bit executable arm64' \
        || fail "$suite/$name: native binary is not arm64 Mach-O: $(file "$work/native-none")"
    lipo -info "$work/native-none" | grep -q 'arm64' \
        || fail "$suite/$name: lipo did not report arm64"
    if otool -L "$work/native-none" | grep -Eqi 'jvm|java'; then
        fail "$suite/$name: native binary links a JVM library"
    fi
    if nm -u "$work/native-none" | grep -Eqi 'jvm|java'; then
        fail "$suite/$name: native binary has an undefined JVM symbol"
    fi

    echo "fixtures: ok: $suite/$name (oracle exit $status, native matches at --opt none and speed)"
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

# A refused build must not create the output file.
refuse_build() {
    label=$1
    jar=$2
    needle=$3
    dest="$neg/should-not-exist-$label"
    rm -f "$dest"
    if bounded "$zjar" build "$jar" -o "$dest" >"$neg/stdout" 2>"$neg/stderr"; then
        fail "build accepted $label"
    fi
    [ ! -s "$neg/stdout" ] || fail "build wrote stdout for $label"
    [ ! -e "$dest" ] || fail "build left an output file after refusing $label"
    grep -q "$needle" "$neg/stderr" || fail "$label: error does not match '$needle': $(cat "$neg/stderr")"
}

refuse_build truncated-class "$neg/bad-class.jar" 'com/example/Main.class'

idiv_work="$neg/idiv"
mkdir -p "$idiv_work/classes"
# shellcheck disable=SC2046
javac --release 17 -encoding UTF-8 -d "$idiv_work/classes" $(find "$root/fixtures/negative/idiv/src" -name '*.java' | sort)
jar --create --file "$idiv_work/idiv.jar" --date "$jar_date" \
    --main-class com.example.Main -C "$idiv_work/classes" .
refuse_build idiv "$idiv_work/idiv.jar" 'com/example/Main.div(II)I'
grep -q 'bytecode offset' "$neg/stderr" || fail "idiv error has no bytecode offset: $(cat "$neg/stderr")"
grep -q 'idiv' "$neg/stderr" || fail "idiv error does not name idiv: $(cat "$neg/stderr")"

nomain_work="$neg/no-main"
mkdir -p "$nomain_work/classes"
# shellcheck disable=SC2046
javac --release 17 -encoding UTF-8 -d "$nomain_work/classes" $(find "$root/fixtures/negative/no-main/src" -name '*.java' | sort)
jar --create --file "$nomain_work/no-main.jar" --date "$jar_date" \
    --main-class com.example.Main -C "$nomain_work/classes" .
refuse_build no-main "$nomain_work/no-main.jar" 'MainMethodNotFound'
echo "fixtures: ok: negative builds leave no output"
echo "fixtures: $count passed"
