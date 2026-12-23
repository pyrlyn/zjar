#!/bin/sh
# Builds every fixture JAR from source, records the reference JVM run (the
# oracle: stdout, stderr, exit status) and checks `zjar inspect` on it.
#
# Output goes to build/fixtures/<suite>/<name>/. Fixture JARs are never
# checked in (plan.md section 2, task 8). Positive fixtures are also compiled
# with `zjar build` and compared with the JVM oracle. A fixture with an
# `expected.exception` file ends in an uncaught exception: that file holds the
# first stderr line of `java -jar`, and the exit status must be 1. Stack traces
# are compared without the methods of java.base, which zjar leaves out. Negative
# fixtures must fail without leaving an output file.
set -eu

root=$(cd "$(dirname "$0")/.." && pwd -P)
out="$root/build/some"
seed=0x5eed17
extra=0
repeat="mise run test:fixtures"
if [ "${1-}" = --integers ]; then
    out="$root/build/integers"
    seed=${2:-$seed}
    extra=256
    repeat="mise run test:integers -- $seed"
fi
zjar="$root/zig-out/bin/zjar"
# A line of a stack trace for a method that zjar leaves out.
java_frame='^		*at java\.base/'
timeout_s=30
# Fixed timestamp so repeated JAR builds are byte-identical.
jar_date=2026-01-01T00:00:00Z

# Runs a command with a wall-clock limit (macOS has no coreutils `timeout`).
# `mise` ignores SIGPIPE, and a program would inherit that.
bounded() {
    perl -e '$SIG{PIPE} = "DEFAULT"; alarm shift; exec @ARGV or die "exec: $!"' "$timeout_s" "$@"
}

fail() {
    echo "fixtures: FAIL: $*" >&2
    if [ "${suite-}" = seeded ]; then
        echo "seed=$seed fixture=$name ${context-}" >&2
        echo "repeat: $repeat" >&2
    fi
    exit 1
}

# Hide the oracle JDK and block launchers and JVM libraries from other JDKs.
# Only the binary under test may be executed.
properties=$(java -XshowSettings:properties -version 2>&1)
echo "$properties" | grep -q ' java.specification.version = 17$' || fail "Java 17 required for the oracle"
java_home=$(echo "$properties" | sed -n 's/^ *java.home = //p')
[ -x "$java_home/bin/java" ] || fail "cannot find the JDK of 'java'"
java_home=$(cd "$java_home" && pwd -P)
no_java='(version 1)(allow default)
    (deny file-read* (subpath (param "JDK")) (regex #"/(bin/java|lib/modules|libjvm[.]dylib)$"))
    (deny process-exec*)
    (allow process-exec* (literal (param "BIN")))'
# The allocator overwrites what the program frees, so a late use shows.
sandboxed() {
    bounded env -i MallocScribble=1 /usr/bin/sandbox-exec -D "JDK=$java_home" -D "BIN=$1" -p "$no_java" "$@"
}
sandboxed /usr/bin/true || fail "sandbox-exec does not work on this host"
if sandboxed "$java_home/bin/java" -version >/dev/null 2>&1; then
    fail "the sandbox does not hide the JDK"
fi

# $1 is an arm64 Mach-O that needs only the system library; $2 is its label.
check_binary() {
    file "$1" | grep -q 'Mach-O 64-bit executable arm64' || fail "$2: not an arm64 Mach-O: $(file "$1")"
    [ "$(lipo -archs "$1")" = arm64 ] || fail "$2: lipo reports $(lipo -archs "$1")"
    libs=$(otool -L "$1" | tail -n +2 | awk '{print $1}')
    [ "$libs" = /usr/lib/libSystem.B.dylib ] || fail "$2: links more than libSystem: $libs"
    if nm -u "$1" | grep -Eqi 'jvm|java|JNI'; then
        fail "$2: undefined JVM symbol"
    fi
    codesign --verify "$1" 2>/dev/null || fail "$2: invalid code signature"
}

# Compiles the fixture in $1 and packs $2/$3.jar. Gen.java, if there is one,
# first writes classes with bytecode that javac does not produce. It uses the
# copy of ASM inside the pinned JDK. The file release has the version of Java
# to compile for, if it is not 17.
fixture_jar() {
    release=17
    [ ! -f "$1/release" ] || release=$(cat "$1/release")
    mkdir -p "$2/classes"
    if [ -f "$1/Gen.java" ]; then
        java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED "$1/Gen.java" "$2/classes"
    fi
    # shellcheck disable=SC2046
    javac --release "$release" -Xlint:-options -encoding UTF-8 -cp "$2/classes" -d "$2/classes" $(find "$1/src" -name '*.java' | sort)
    jar --create --file "$2/$3.jar" --date "$jar_date" \
        --main-class com.example.Main -C "$2/classes" .
}

javac_major=$(javac -version 2>&1 | sed -E 's/^javac ([0-9]+).*/\1/')
[ "$javac_major" = 17 ] || fail "javac 17 required (found: $(javac -version 2>&1)); run inside mise"



coverage() {
    bounded javap -p -s -c -classpath "$1" com.example.Main >"$2/javap.txt" || return 1
    awk -v name="$name" -v inputs="$2/inputs" -f "$root/scripts/coverage.awk" \
        "$root/docs/support.md" "$2/javap.txt" || return 1
    awk -v name="$name" -v extended="$extra" -f "$root/scripts/check-inputs.awk" \
        "$root/fixtures/boundaries.txt" "$2/inputs"
}

# Recompile the real source with iadd removed only from its probe. mix
# still contains iadd, so a class-wide search would accept this mutant.
control() {
    mutant="$out/control"
    mkdir -p "$mutant"
    sed '/static int op_iadd(/s/return x + y;/return x;/' "$work/src/com/example/Main.java" >"$mutant/Main.java"
    bounded javac --release 17 -d "$mutant" "$mutant/Main.java"
    if coverage "$mutant" "$mutant" >"$mutant/results" 2>"$mutant/error"; then
        fail "coverage accepted a missing iadd"
    fi
    grep -qF 'method=op_iadd:(III)I instruction=iadd first operation was ireturn' "$mutant/error" \
        || fail "unexpected control failure: $(cat "$mutant/error")"
    echo "fixtures: ok: coverage rejected the missing iadd in op_iadd"
}

# Replace one argument in a real call without changing the number of rows.
# In extended mode the missing combinations exist only in the cross products.
input_control() {
    mutant="$out/control-$1"
    mkdir -p "$mutant"
    sed "s/$2/$3/" "$work/src/com/example/Main.java" >"$mutant/Main.java"
    bounded javac --release 17 -d "$mutant" "$mutant/Main.java"
    if coverage "$mutant" "$mutant" >"$mutant/results" 2>"$mutant/error"; then
        fail "coverage accepted a missing $1"
    fi
    grep -qF "missing long $1 x=9223372036854775807 $4" "$mutant/error" \
        || fail "unexpected $1 control failure: $(cat "$mutant/error")"
    echo "fixtures: ok: rejected missing long $1"
}

input_controls() {
    max=9223372036854775807
    if [ "$extra" = 0 ]; then
        input_control pair "run(${max}L, -1L, 0)" "run(${max}L, 1L, 0)" "y=-1"
        input_control shift "run(${max}L, -1L, 0)" "run(${max}L, -1L, -1)" "n=0"
    else
        input_control pair "run(${max}L, 9223372036854775806L, 0)" "run(${max}L, ${max}L, 0)" "y=9223372036854775806"
        input_control shift "run(${max}L, 0L, 17)" "run(${max}L, 0L, 18)" "n=17"
    fi
}

# The first five lines of stack-ops must expose the exact lcmp results.
# Recompile a caller that preserves the sign but doubles the magnitude.
check_lcmp() {
    head -n 5 "$1" | cmp -s "$work/lcmp.expected" -
}

lcmp_control() {
    sequence=$(awk '$1 == "method=Ops.rawLcmp:(JJ)I" {sub(/^instruction=/, "", $2); print $2}' "$work/hits" | paste -sd ' ' -)
    [ "$sequence" = "lload_0 lload_2 lcmp ireturn" ] \
        || fail "method=Ops.rawLcmp:(JJ)I instruction=lcmp unexpected sequence $sequence"
    printf '%s\n' -1 0 1 -1 1 >"$work/lcmp.expected"
    check_lcmp "$work/oracle.stdout" || fail "method=Ops.rawLcmp:(JJ)I instruction=lcmp wrong Java result"
    mutant="$out/control-lcmp"
    mkdir -p "$mutant"
    sed 's/println(Ops.rawLcmp(/println(2 * Ops.rawLcmp(/' "$dir/src/com/example/Main.java" >"$mutant/Main.java"
    bounded javac --release 17 -cp "$work/classes" -d "$mutant" "$mutant/Main.java"
    bounded java -Xint -cp "$mutant:$work/classes" com.example.Main >"$mutant/stdout"
    head -n 5 "$mutant/stdout" >"$mutant/prefix"
    printf '%s\n' -2 0 2 -2 2 | cmp -s - "$mutant/prefix" || fail "unexpected lcmp control result"
    if check_lcmp "$mutant/stdout"; then fail "accepted a doubled lcmp result"; fi
    echo "fixtures: ok: rejected doubled lcmp results"
}

# Bind offsets from the exact JAR to interpreter breakpoints, including
# instructions inside loops and methods in the ASM-generated Ops class.
trace_fixture() {
    trace_jar=$1
    trace_dir=$2
    shift 2
    bounded javap -p -s -c -classpath "$trace_jar" com.example.Main "$@" >"$trace_dir/javap.txt" || return 1
    bounded java -cp "$out/tools" Trace "$dir/coverage.txt" "$trace_dir" "$trace_jar" >"$trace_dir/hits"
}

# Keep both the call and the expected output (23 * 2 - 7), but skip the
# call at runtime. Only the missing interpreter hits should fail the test.
trace_control() {
    skipped="$out/skipped"
    mkdir -p "$skipped/classes"
    cp -R "$work/classes/com" "$skipped/classes/"
    cp "$work/oracle.stdout" "$work/oracle.stderr" "$skipped/"
    sed '/Ops.jumps(/s/println(Ops.jumps(23))/println(args.length > 0 ? Ops.jumps(23) : 39)/' \
        "$dir/src/com/example/Main.java" >"$skipped/Main.java"
    bounded javac --release 17 -cp "$skipped/classes" -d "$skipped/classes" "$skipped/Main.java"
    jar --create --file "$skipped/test.jar" --main-class com.example.Main -C "$skipped/classes" .
    if trace_fixture "$skipped/test.jar" "$skipped" com.example.Ops 2>"$skipped/error"; then
        fail "coverage accepted an unexecuted jump"
    fi
    grep -qF 'Method com/example/Ops.jumps:(I)I' "$skipped/javap.txt" || fail "control lost the jump call"
    grep -q 'never executed: .*method=Ops.jumps:(I)I instruction=goto_w' "$skipped/error" \
        || fail "unexpected trace control failure: $(cat "$skipped/error")"
    echo "fixtures: ok: coverage rejected the skipped call to Ops.jumps"
}

# Guard against accidentally dropping a selector or an argument from the plan.
increment_count() {
    awk '
        $1 ~ /^method=Ops[.](increments|highIncrements):/ && $2 ~ /^instruction=iinc(_w)?$/ &&
        $5 ~ /^arg=(-2147483648|2147483647)$/ && !seen[$4,$5]++ { count++ }
        END { print count + 0 }
    ' "$1/hits"
}

# Both calls and all 24 instruction offsets survive. Only the pairing of
# MAX with iinc_w 256,0 disappears, leaving the printed values unchanged.
increment_control() {
    count_hits=$(increment_count "$work")
    [ "$count_hits" = 48 ] || fail "expected 48 distinct iinc operand/argument combinations, got $count_hits"
    mutant="$out/skipped-increment"
    mkdir -p "$mutant/classes"
    cp -R "$work/classes/com" "$mutant/classes/"
    cp "$work/oracle.stdout" "$work/oracle.stderr" "$mutant/"
    bounded java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED \
        "$dir/Gen.java" "$mutant/classes" --skip-zero
    jar --create --file "$mutant/test.jar" --main-class com.example.Main -C "$mutant/classes" .
    if trace_fixture "$mutant/test.jar" "$mutant" com.example.Ops 2>"$mutant/error"; then
        fail "coverage accepted a skipped increment for Integer.MAX_VALUE"
    fi
    grep -Eq '^never executed: method=Ops.increments:\(I\)V instruction=iinc_w offset=[0-9]+ operand=256,0 arg=2147483647$' \
        "$mutant/error" || fail "unexpected increment control failure: $(cat "$mutant/error")"
    [ "$(increment_count "$mutant")" = 47 ] || fail "increment control must miss exactly one combination"
    echo "fixtures: ok: 48 iinc combinations, rejected missing iinc_w 256,0 for Integer.MAX_VALUE"
}

rm -rf "$out"
bounded java "$root/fixtures/Generate.java" "$out/seeded" "$seed" "$extra" \
    || fail "generation failed (seed=$seed, repeat: $repeat)"
dirs=; for f do dirs="$dirs $root/fixtures/$f/"; done; set -- $dirs
check_fixture() {
    dir=$1
    dir=${dir%/}
    name=$(basename "$dir")
    suite=$(basename "$(dirname "$dir")")
    work="$out/$suite/$name"
    context="method=main instruction=invokestatic"
    # The class that declares main, when Main inherits it.
    entry=com/example/Main
    if [ -f "$dir/entry.txt" ]; then entry=$(cat "$dir/entry.txt"); fi
    exception=
    input=/dev/null
    if [ -f "$dir/input" ]; then input="$dir/input"; fi
    # The answers to possible cycles, as options of zjar.
    set --
    if [ -f "$dir/ownership" ]; then set -- --ownership "$dir/ownership"; fi
    if [ -f "$dir/expected.exception" ]; then
        exception=$(cat "$dir/expected.exception")
        [ -n "$exception" ] || fail "$suite/$name: empty expected.exception"
    fi
    fixture_jar "$dir" "$work" "$name"
    if [ "$suite" = seeded ]; then
        if ! coverage "$work/$name.jar" "$work" >"$work/results" 2>"$work/coverage.stderr"; then
            context=$(cat "$work/coverage.stderr")
            fail "bytecode coverage failed"
        fi
        if [ "$name" = int-dense ]; then control; fi
        if [ "$name" = long-dense ]; then input_controls; fi
    fi

    status=0
    bounded env LC_ALL=en_US.UTF-8 java -Xint -jar "$work/$name.jar" <"$input" >"$work/oracle.stdout" 2>"$work/oracle.stderr" || status=$?
    echo "$status" >"$work/oracle.status"
    for stream in stdout stderr; do
        LC_ALL=C grep -aq "$java_frame" "$work/oracle.$stream" || continue
        mv "$work/oracle.$stream" "$work/oracle.whole"
        LC_ALL=C grep -av "$java_frame" "$work/oracle.whole" >"$work/oracle.$stream" || true
    done
    if [ -n "$exception" ]; then
        [ "$status" = 1 ] || fail "$suite/$name: Java exited $status, expected 1 for an uncaught exception"
        [ "$(head -n 1 "$work/oracle.stderr")" = "$exception" ] \
            || fail "$suite/$name: JVM stderr does not start with expected.exception: $(head -n 1 "$work/oracle.stderr")"
    fi
    if [ "$suite" = seeded ]; then
        [ "$status" = 0 ] || fail "Java exited $status: $(cat "$work/oracle.stderr")"
        [ "$(wc -l <"$work/oracle.stdout")" -eq "$(wc -l <"$work/results")" ] \
            || fail "incomplete Java output"
    fi

    if [ -f "$dir/coverage.txt" ]; then
        [ "$status" = 0 ] || fail "$name: Java exited $status"
        # Gen.java writes the class Ops.
        if [ -f "$dir/Gen.java" ]; then
            trace_fixture "$work/$name.jar" "$work" com.example.Ops || fail "$name: execution coverage failed"
        else
            trace_fixture "$work/$name.jar" "$work" || fail "$name: execution coverage failed"
        fi
        if [ "$name" = stack-ops ]; then
            lcmp_control
            trace_control
            increment_control
        fi
    fi

    bounded "$zjar" inspect "$work/$name.jar" "$@" >"$work/inspect.stdout" 2>"$work/inspect.stderr" \
        || fail "$suite/$name: zjar inspect failed: $(cat "$work/inspect.stderr")"
    grep -qx 'main-class: com.example.Main' "$work/inspect.stdout" \
        || fail "$suite/$name: inspect did not report the main class"
    grep -qxF "entry-point: $entry.main([Ljava/lang/String;)V" "$work/inspect.stdout" \
        || fail "$suite/$name: inspect did not report the entry point"
    grep -qxF "  $entry.main([Ljava/lang/String;)V" "$work/inspect.stdout" \
        || fail "$suite/$name: inspect did not reach main: $(sed -n '/^reachable:/,/^methods:/p' "$work/inspect.stdout")"
    if [ "$name" = loop-branch-call ]; then
        for method in 'com/example/Util.isEven(I)Z' 'com/example/Util.square(I)I' 'com/example/Util.factorial(I)I'; do
            grep -qxF "  $method" "$work/inspect.stdout" \
                || fail "$suite/$name: inspect did not reach $method"
        done
    fi
    grep -Eqx "  $((release + 44))\.0: [0-9]+ class\(es\)" "$work/inspect.stdout" \
        || fail "$suite/$name: inspect did not report class-file version $((release + 44)).0"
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
        bounded "$zjar" build "$work/$name.jar" -o "$native" --opt "$opt" "$@" \
            >"$work/build.stdout" 2>"$work/build.stderr" \
            || fail "$suite/$name: zjar build --opt $opt failed: $(cat "$work/build.stderr")"
        [ ! -s "$work/build.stdout" ] || fail "$suite/$name: zjar build wrote to stdout"
        nstatus=0
        sandboxed "$native" <"$input" >"$native.stdout" 2>"$native.stderr" || nstatus=$?
        echo "$nstatus" >"$native.status"
        if [ "$name" = stack-ops ]; then
            check_lcmp "$native.stdout" || fail "method=Ops.rawLcmp:(JJ)I instruction=lcmp wrong result (--opt $opt)"
        fi
        if ! cmp -s "$work/oracle.stdout" "$native.stdout"; then
            if [ "$suite" = seeded ]; then
                context=$(awk -v oracle="$work/oracle.stdout" -v actual="$native.stdout" '
                    { if ((getline a < oracle) != 1 || (getline b < actual) != 1 ||
                          ("x" a) != ("x" b)) { print; exit } }
                ' "$work/results")
                context=${context:-method=run instruction=invokevirtual}
            fi
            fail "$suite/$name: native stdout (--opt $opt) differs from the JVM"
        fi
        cmp -s "$work/oracle.stderr" "$native.stderr" \
            || fail "$suite/$name: native stderr (--opt $opt) differs from the JVM: $(cat "$native.stderr")"
        [ "$nstatus" = "$status" ] || fail "$suite/$name: native exit $nstatus, JVM exit $status (--opt $opt)"

        # Repeatability: the same JAR gives the same bytes under another name.
        bounded "$zjar" build "$work/$name.jar" -o "$work/again-$opt" --opt "$opt" "$@" \
            || fail "$suite/$name: second zjar build --opt $opt failed"
        cmp -s "$native" "$work/again-$opt" || fail "$suite/$name: native build --opt $opt is not repeatable"
        check_binary "$native" "$suite/$name --opt $opt"
    done
    echo "fixtures: ok: $suite/$name (oracle exit $status, native matches at --opt none and speed)"
}

# side_by_side <function> <directory>... calls the function for each directory,
# in at most one process per processor. Each call has its own log; logs are
# printed in order, and every exit status counts. Sets `count`.
max_jobs=$(sysctl -n hw.ncpu)
collect_oldest() {
    # shellcheck disable=SC2086
    set -- $pids
    pid=$1
    shift
    pids=$*
    count=$((count + 1))
    status=0
    wait "$pid" || status=$?
    cat "$logs/$count"
    if [ "$status" != 0 ]; then
        echo "fixtures: FAIL: $check $count of $started exited $status" >&2
        failed=$((failed + 1))
    fi
}
side_by_side() {
    check=$1
    shift
    logs="$out/logs/$check"
    mkdir -p "$logs"
    pids=
    started=0
    count=0
    failed=0
    for dir do
        started=$((started + 1))
        "$check" "$dir" >"$logs/$started" 2>&1 &
        pids="$pids $!"
        [ $((started - count)) -lt "$max_jobs" ] || collect_oldest
    done
    while [ "$count" -lt "$started" ]; do collect_oldest; done
    [ "$count" -gt 0 ] || fail "$check: no fixtures found"
    [ "$failed" = 0 ] || fail "$check: $failed of $count failed"
}

side_by_side check_fixture "$@"

neg="$out/neg"; rm -rf "$neg"; mkdir -p "$neg"
first_jar="$out/m1/loop-branch-call/loop-branch-call.jar"
first_dir=$(dirname "$first_jar")
expect_failure() {
    wanted=$1
    shift
    actual=0
    bounded "$zjar" "$@" >"$neg/stdout" 2>"$neg/stderr" || actual=$?
    [ "$actual" = "$wanted" ] || fail "zjar $*: exit $actual, expected $wanted: $(cat "$neg/stderr")"
    [ ! -s "$neg/stdout" ] || fail "zjar $* wrote to stdout"
    [ -s "$neg/stderr" ] || fail "zjar $* gave no diagnostic"
}
refuse_build() {
    expected_status=$1
    label=$2
    jar=$3
    needle=$4
    shift 4
    dest="$neg/dest"
    rm -rf "$dest"
    mkdir -p "$dest"
    echo previous >"$dest/existing"
    for target in "$dest/fresh" "$dest/existing"; do
        expect_failure "$expected_status" build "$jar" -o "$target" "$@"
        grep -qF -- "$needle" "$neg/stderr" || fail "$label: error does not contain '$needle': $(cat "$neg/stderr")"
    done
    [ "$(ls -A "$dest")" = existing ] || fail "$label: the refused build left files: $(ls -A "$dest")"
    [ "$(cat "$dest/existing")" = previous ] || fail "$label: the refused build changed an existing file"
}
# Packs $1.jar from the classes of the first fixture with Main.class passed
# through the perl program $2.
damaged_jar() {
    rm -rf "$neg/classes"
    cp -R "$first_dir/classes" "$neg/classes"
    perl -0777 -pe "$2" "$first_dir/classes/com/example/Main.class" >"$neg/classes/com/example/Main.class"
    cmp -s "$first_dir/classes/com/example/Main.class" "$neg/classes/com/example/Main.class" \
        && fail "$1: the class was not changed"
    jar --create --file "$neg/$1.jar" --date "$jar_date" --main-class com.example.Main -C "$neg/classes" .
}

# Same structure, but the verifier no longer finds the frames it needs.
damaged_jar no-frames 's/StackMapTable/StackMapTablf/'
refuse_build 2 no-frames "$neg/no-frames.jar" 'malformed input: MissingStackMap'
# A version too old for the reader fails even during inspection.
damaged_jar ancient 'substr($_, 7, 1) = "\x2c"'
expect_failure 3 inspect "$neg/ancient.jar"
grep -qF 'UnsupportedClassVersion' "$neg/stderr" || fail "inspect did not report the unsupported version"
# Minor version 65535 marks preview features; major 50 is Java 6.
damaged_jar preview 'substr($_, 4, 2) = "\xff\xff"'
refuse_build 3 preview "$neg/preview.jar" 'incompatible class-file version: UnsupportedClassVersion'
damaged_jar minor 'substr($_, 4, 4) = "\x00\x01\x00\x38"'
refuse_build 3 minor "$neg/minor.jar" 'incompatible class-file version: UnsupportedClassVersion'
damaged_jar java-18 'substr($_, 7, 1) = "\x3e"'
refuse_build 3 java-18 "$neg/java-18.jar" 'incompatible class-file version: UnsupportedClassVersion'
damaged_jar java-6 'substr($_, 7, 1) = "\x32"'
bounded "$zjar" inspect "$neg/java-6.jar" >"$neg/stdout" 2>"$neg/stderr" \
    || fail "inspect failed on Java 6: $(cat "$neg/stderr")"
[ ! -s "$neg/stderr" ] || fail "inspect wrote a Java 6 note to stderr"
grep -qxF '  - class-file version 50.0 (build accepts 51.0 to 61.0)' "$neg/stdout" \
    || fail "inspect did not explain the version of Java 6: $(cat "$neg/stdout")"
refuse_build 3 java-6 "$neg/java-6.jar" 'com/example/Main.class: com/example/Main: class-file offset 6: incompatible class-file version'

# Changes the version of Main.class in the fixture versions/$1.
older_jar() {
    rm -rf "$neg/classes"
    cp -R "$out/versions/$1/classes" "$neg/classes"
    perl -0777 -pe "substr(\$_, 4, 4) = pack('n2', $3, $2)" "$out/versions/$1/classes/com/example/Main.class" \
        >"$neg/classes/com/example/Main.class"
    jar --create --file "$neg/$1-$2.jar" --date "$jar_date" --main-class com.example.Main -C "$neg/classes" .
}
# Before version 56 any minor version is good.
older_jar java-8 52 3
bounded "$zjar" build "$neg/java-8-52.jar" -o "$neg/java-8" 2>"$neg/stderr" || fail "version 52.3: $(cat "$neg/stderr")"
bounded "$neg/java-8" | cmp -s - "$out/versions/java-8/oracle.stdout" || fail "version 52.3: other output"
# Nests begin with version 55, static methods of interfaces with version 52.
older_jar java-11 54 0
refuse_build 2 no-nest "$neg/java-11-54.jar" 'IllegalAccess'
older_jar java-8 51 0
refuse_build 2 no-interface-static "$neg/java-8-51.jar" 'malformed input'

echo done
