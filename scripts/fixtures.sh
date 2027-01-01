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
out="$root/build/fixtures"
seed=0x5eed17
extra=0
repeat="mise run test:fixtures"
if [ "${1-}" = --integers ]; then
    out="$root/build/integers"
    seed=${2:-$seed}
    extra=256
    repeat="mise run test:integers -- $seed"
fi
# CI shares the work between two computers: `--part 1` and `--part 2`.
part=
if [ "${1-}" = --part ]; then
    part=${2-}
    case $part in 1 | 2) ;; *) echo "fixtures: --part takes 1 or 2" >&2; exit 1 ;; esac
fi
zjar="$root/zig-out/bin/zjar"
# A line of a stack trace for a method that zjar leaves out.
java_frame='^		*at java\.[a-z]*/'
# Java interprets every instruction, so its longest programs need most of a minute.
timeout_s=120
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
# For a program that starts others: also those of the system and its own, in
# the directory for temporary files, but still no `java`.
programs="$no_java"'
    (allow process-exec* (subpath "/bin") (subpath "/usr/bin") (regex #"^/private/var/folders/.*/zjar-[^/]*/[^/]*$"))
    (deny process-exec* (regex #"/java$"))'
# The allocator overwrites what the program frees, so a late use shows.
sandboxed() {
    bounded env -i MallocScribble=1 /usr/bin/sandbox-exec -D "JDK=$java_home" -D "BIN=$1" -p "${profile:-$no_java}" "$@"
}
sandboxed /usr/bin/true || fail "sandbox-exec does not work on this host"
if sandboxed "$java_home/bin/java" -version >/dev/null 2>&1; then
    fail "the sandbox does not hide the JDK"
fi
if (profile=$programs && sandboxed /bin/sh -c '"$0" -version || /usr/bin/java -version' "$java_home/bin/java" >/dev/null 2>&1); then
    fail "the sandbox for programs that start others does not hide the JDK"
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
    javac --release "$((release < 7 ? 7 : release))" -Xlint:-options -encoding UTF-8 -cp "$2/classes" -d "$2/classes" $(find "$1/src" -name '*.java' | sort)
    if [ "$release" -lt 7 ]; then
        java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED "$root/scripts/Older.java" "$2/classes" "$((release + 44))"
    fi
    manifest=/dev/null
    [ ! -f "$1/manifest" ] || manifest=$1/manifest
    jar --create --file "$2/$3.jar" --date "$jar_date" --manifest "$manifest" \
        --main-class com.example.Main -C "$2/classes" .
}

javac_major=$(javac -version 2>&1 | sed -E 's/^javac ([0-9]+).*/\1/')
[ "$javac_major" = 17 ] || fail "javac 17 required (found: $(javac -version 2>&1)); run inside mise"

# The unit tests and the fuzzer use a Debug build. This one has the same checks at run time and takes half the time.
(cd "$root" && zig build -Doptimize=ReleaseSafe)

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
set -- "$out"/seeded/int-dense/ "$out"/seeded/int-sparse/ "$out"/seeded/long-dense/ "$out"/seeded/long-sparse/
if [ "$extra" = 0 ]; then
    bounded javac --release 17 -d "$out/tools" "$root/scripts/Trace.java"
    set -- "$@" "$root"/fixtures/m1/*/ "$root"/fixtures/ints/*/ "$root"/fixtures/doubles/*/ "$root"/fixtures/floats/*/ "$root"/fixtures/statics/*/ "$root"/fixtures/arrays/*/ "$root"/fixtures/objects/*/ "$root"/fixtures/lambdas/*/ "$root"/fixtures/collections/*/ "$root"/fixtures/streams/*/ "$root"/fixtures/threads/*/ "$root"/fixtures/boxes/*/ "$root"/fixtures/library/*/ "$root"/fixtures/exceptions/*/ "$root"/fixtures/strings/*/ "$root"/fixtures/throws/*/ "$root"/fixtures/versions/*/ "$root"/fixtures/reflect/*/ "$root"/fixtures/serial/*/
fi
# Every positive fixture is in one of the two parts. The first has those that a later stage uses, so
# the ones with coverage or stops and the ones that this script names, and it alone has the later stages.
# So it gets only a quarter of the others, and both take about as long.
if [ -n "$part" ]; then
    turn=0
    for dir do
        shift
        its_part=1
        if [ ! -f "$dir/coverage.txt" ] && [ ! -f "$dir/expected.stops" ] \
            && ! grep -qwF -e "$(basename "$dir")" "$root/scripts/fixtures.sh"; then
            turn=$((turn + 1))
            [ $((turn % 4)) = 0 ] || its_part=2
        fi
        [ "$its_part" != "$part" ] || set -- "$@" "$dir"
    done
fi
# Checks the fixture in $1. It writes only below its own directory and, for the
# negative controls, directories that no other fixture uses.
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
    # It starts other programs.
    profile=
    if [ -f "$dir/programs" ]; then profile=$programs; fi
    # The answers to possible cycles, as options of zjar.
    set --
    if [ -f "$dir/ownership" ]; then set -- --ownership "$dir/ownership"; fi
    # The classes that it finds by names which are not in its strings.
    if [ -f "$dir/reflect" ]; then set -- "$@" --reflect "$dir/reflect"; fi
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
    bounded env LC_ALL=en_US.UTF-8 java -Xint -Duser.language=en -Duser.country=US -jar "$work/$name.jar" <"$input" >"$work/oracle.stdout" 2>"$work/oracle.stderr" || status=$?
    echo "$status" >"$work/oracle.status"
    [ "$status" != 142 ] || fail "$suite/$name: Java reached the limit of $timeout_s seconds"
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
    jar --create --file "$work/again.jar" --date "$jar_date" --manifest "$manifest" \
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
            # The first lines that differ, since a computer of CI keeps no files.
            fail "$suite/$name: native stdout (--opt $opt) differs from the JVM (<): $(diff -a "$work/oracle.stdout" "$native.stdout" | head -c 1500)"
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
passed=$count
if [ "$extra" != 0 ]; then
    echo "fixtures: $passed passed (seed=$seed)"
    exit 0
fi
if [ "$part" = 2 ]; then
    echo "fixtures: $passed passed (part 2, the other fixtures and the later stages are in part 1)"
    exit 0
fi

awk -f "$root/scripts/check-coverage.awk" "$root/docs/support.md" "$out"/seeded/*/results \
    "$out/ints/stack-ops/hits" "$out/ints/wide-locals/hits" "$out"/doubles/*/hits "$out"/floats/*/hits \
    "$out"/statics/*/hits "$out"/arrays/elements/hits "$out"/arrays/nested/hits "$out"/objects/fields/hits "$out"/objects/construction/hits "$out"/objects/calls/hits "$out"/objects/special-calls/hits "$out"/objects/interfaces/hits "$out"/objects/interface-rules/hits "$out"/objects/casts/hits "$out"/objects/object-arrays/hits "$out"/exceptions/handlers/hits "$out"/exceptions/unusual/hits "$out"/exceptions/monitor-pairs/hits "$out"/strings/literals/hits "$out"/strings/constant-value/hits "$out"/strings/concat/hits || fail "incomplete instruction coverage"

# The same program with arguments: none, empty, longer than one byte per
# character, and bytes that are not UTF-8, which become U+FFFD.
work="$out/strings/arguments"
broken=$(printf 'a\377b\300\200\355\240\200\342\202')
long=$(printf '\340\200\200\360\200\200\200\364\220\200\200')
euro=$(printf '\303\251\342\202\254\360\237\230\200')
while IFS= read -r list; do
    eval "set -- $list"
    bounded env LC_ALL=en_US.UTF-8 java -jar "$work/arguments.jar" "$@" >"$work/args.oracle" || fail "strings/arguments: Java exited $?"
    [ "$(head -n 1 "$work/args.oracle")" = "$#" ] || fail "strings/arguments: Java did not get $# arguments"
    for opt in none speed; do
        sandboxed "$work/native-$opt" "$@" >"$work/args.stdout" 2>"$work/args.stderr" || fail "strings/arguments: native exit $? ($list)"
        cmp -s "$work/args.oracle" "$work/args.stdout" || fail "strings/arguments: wrong stdout for $list (--opt $opt)"
        [ ! -s "$work/args.stderr" ] || fail "strings/arguments: $(cat "$work/args.stderr")"
    done
done <<'EOF'
''
one
one two three
"$euro" "$broken" "$long" -version '' ' a  b '
EOF

# Output into a pipe that nobody reads.
work="$out/strings/streams"
mkfifo "$work/pipe"
exec 3<>"$work/pipe" 4>"$work/pipe" 3>&-
# The program ends with 3 if `checkError` told it so.
code=0
bounded java -jar "$work/streams.jar" >&4 2>&4 || code=$?
[ "$code" = 3 ] || fail "strings/streams: Java exited $code without a reader"
for opt in none speed; do
    code=0
    sandboxed "$work/native-$opt" >&4 2>&4 || code=$?
    [ "$code" = 3 ] || fail "strings/streams: native exit $code without a reader (--opt $opt)"
done
exec 4>&-

# Both streams in one file, which shows their order.
work="$out/library/standard-output-errors"
bounded java -jar "$work/standard-output-errors.jar" >"$work/both.oracle" 2>&1 || fail "library/standard-output-errors: Java exited $?"
for opt in none speed; do
    sandboxed "$work/native-$opt" >"$work/both.native" 2>&1 || fail "library/standard-output-errors: native exit $? (--opt $opt)"
    cmp -s "$work/both.oracle" "$work/both.native" || fail "library/standard-output-errors: another order (--opt $opt)"
done
echo "fixtures: ok: main gets the arguments of the command line"

# A date in a format that the compiler does not see. All that is before it is
# written.
work="$out/library/format-argument"
for opt in none speed; do
    code=0
    sandboxed "$work/native-$opt" 'before %d ' >"$work/date.stdout" || fail "library/format-argument: exit $? without a date"
    printf 'before 0 ' | cmp - "$work/date.stdout" || fail "library/format-argument: wrong stdout without a date"
    sandboxed "$work/native-$opt" 'before %tY' >"$work/date.stdout" 2>"$work/date.stderr" || code=$?
    [ "$code" = 70 ] || fail "library/format-argument: exit $code instead of 70 for a date"
    printf 'before ' | cmp - "$work/date.stdout" || fail "library/format-argument: wrong stdout before a date"
    # shellcheck disable=SC2016
    printf 'zjar: a format has %%tY, but no text in the classes of the program has `%%t`\n' | cmp - "$work/date.stderr" || fail "library/format-argument: stopped with $(cat "$work/date.stderr")"
done
echo "fixtures: ok: a date in an unknown format stops the program"

# What zjar does not know about a locale, a JAR, a policy, a cipher, a signature, a member or an object in a stream. A program never gets a wrong answer.
for name in library/locale-stops library/jar-stops library/security-stops library/certificate-stops library/key-store-stops library/crypto-stops library/signature-stops library/address-stops library/logging-stops reflect/stops serial/stops; do
    work="$out/$name"
    while read -r argument message; do
        for opt in none speed; do
            code=0
            sandboxed "$work/native-$opt" "$argument" >"$work/stop.stdout" 2>"$work/stop.stderr" || code=$?
            [ "$code" = 70 ] || fail "$name: exit $code instead of 70 for $argument"
            echo before | cmp - "$work/stop.stdout" || fail "$name: wrong stdout for $argument"
            echo "zjar: not supported: $message" | cmp - "$work/stop.stderr" || fail "$name: $argument stopped with $(cat "$work/stop.stderr")"
        done
    done <"$root/fixtures/$name/expected.stops"
done
echo "fixtures: ok: what zjar does not know about a locale, a JAR, a policy, an address, a cipher, a signature, a class for logs, a member or an object in a stream stops the program"

# Patterns that Java takes and zjar refuses when the program runs.
work="$out/library/regex-syntax"
for opt in none speed; do
    sandboxed "$work/native-$opt" '\b{g}' '(?c)a' 'a' >"$work/refused.stdout" || fail "library/regex-syntax: exit $? for a pattern that is refused (--opt $opt)"
    printf 'zjar does not support %s in a pattern\n' '\b{g}' CANON_EQ | { cat; echo a; } | cmp - "$work/refused.stdout" \
        || fail "library/regex-syntax: refused patterns gave $(cat "$work/refused.stdout")"
done
echo "fixtures: ok: patterns that zjar does not know are refused"

# With debug information a debugger finds methods and lines, also of methods
# that are part of others. The program does the same, and its two files depend
# on the input alone.
name=debug
debug="$out/debug"
mkdir -p "$debug/again"
fixture_jar "$root/fixtures/debug" "$debug" debug
code=0
bounded java -Xint -jar "$debug/debug.jar" >"$debug/java.txt" 2>&1 || code=$?
[ "$code" = 1 ] || fail "debug: Java exited $code"
main_line=$(grep -n 'new ArrayList' "$root/fixtures/debug/src/com/example/Main.java" | cut -d: -f1)
part_line=$(grep -n 'size \* 2' "$root/fixtures/debug/src/com/example/Main.java" | cut -d: -f1)
for opt in none speed; do
    for binary in "$debug/$opt" "$debug/again/$opt"; do
        bounded "$zjar" build "$debug/debug.jar" -o "$binary" --opt "$opt" --debug || fail "debug: build failed at --opt $opt"
    done
    check_binary "$debug/$opt" debug
    cmp "$debug/$opt" "$debug/again/$opt" || fail "debug: two builds differ at --opt $opt"
    diff -r "$debug/$opt.dSYM" "$debug/again/$opt.dSYM" || fail "debug: the symbols of two builds differ at --opt $opt"
    code=0
    sandboxed "$debug/$opt" >"$debug/native.txt" 2>&1 || code=$?
    [ "$code" = 1 ] && cmp "$debug/java.txt" "$debug/native.txt" || fail "debug: exit $code or other output at --opt $opt"
    bounded lldb --batch --no-lldbinit -o "breakpoint set -n com.example.Main.main" -o "breakpoint set -n twice" -o "breakpoint set -f Main.java -l $part_line" "$debug/$opt" >"$debug/lldb.txt" 2>&1 </dev/null || fail "debug: lldb exited $?: $(cat "$debug/lldb.txt")"
    for place in "com.example.Main.main(String\[\]).* at Main.java:$main_line," "1: .*Main.java:$main_line," "2: .*com.example.Main\$Part.twice(int).* at Main.java:$part_line," "3: .*com.example.Main\$Part.twice(int).* at Main.java:$part_line,"; do
        grep -q "$place" "$debug/lldb.txt" || fail "debug: lldb does not find $place at --opt $opt: $(cat "$debug/lldb.txt")"
    done
    if grep -aq "$debug" "$debug/$opt" "$debug/$opt.dSYM/Contents/Resources/DWARF/$opt"; then fail "debug: the path of the build is in the files at --opt $opt"; fi
done
echo "fixtures: ok: a debugger finds the methods and the lines of Java"

# Some of the objects that this program makes stay, and no field leads to them.
# Without the option the runtime says nothing.
for leaks in -DZJAR_REPORT_LEAKS -UZJAR_REPORT_LEAKS; do
    bounded zig cc -target aarch64-macos.15.0 "$leaks" "$root/src/runtime.c" "$root/fixtures/runtime/leaks.c" \
        -o "$out/leaks$leaks" || fail "the leak control does not compile"
    sandboxed "$out/leaks$leaks" 2>"$out/leaks$leaks.stderr" || fail "the leak control exited $?"
done
printf 'zjar: leaked %s, count 1\n' Sub 'java/lang/Object' 'byte[]' 'byte[][]' 'char[]' 'long[]' | cmp -s - "$out/leaks-DZJAR_REPORT_LEAKS.stderr" \
    || fail "wrong leak report: $(cat "$out/leaks-DZJAR_REPORT_LEAKS.stderr")"
[ ! -s "$out/leaks-UZJAR_REPORT_LEAKS.stderr" ] || fail "a leak report without the option"
echo "fixtures: ok: leaked objects are reported"
for leaks in -DZJAR_REPORT_LEAKS -UZJAR_REPORT_LEAKS; do
    bounded zig cc -target aarch64-macos.15.0 "$leaks" "$root/fixtures/runtime/weak.c" -o "$out/weak$leaks" \
        || fail "the control of weak fields does not compile"
    sandboxed "$out/weak$leaks" || fail "the control of weak fields exited $?"
done
echo "fixtures: ok: weak fields keep memory only as long as they hold it"

# Wrong answers in an ownership file. The program does what Java does until a
# weak field has lost its object, or leaves a cycle that --opt none reports.
for dir in "$root"/fixtures/ownership/*/; do
    dir=${dir%/}
    name=$(basename "$dir")
    work="$out/ownership/$name"
    fixture_jar "$dir" "$work" "$name"
    bounded java -jar "$work/$name.jar" >"$work/oracle.stdout" || fail "ownership/$name: Java exited $?"
    head -n "$(wc -l <"$dir/native.stdout")" "$work/oracle.stdout" | cmp -s - "$dir/native.stdout" \
        || fail "ownership/$name: Java does not start with native.stdout"
    for opt in none speed; do
        bounded "$zjar" build "$work/$name.jar" -o "$work/$opt" --opt "$opt" --ownership "$dir/ownership" \
            || fail "ownership/$name: zjar build --opt $opt failed"
        status=0
        sandboxed "$work/$opt" >"$work/$opt.stdout" 2>"$work/$opt.stderr" || status=$?
        [ "$status" = "$(cat "$dir/native.status")" ] || fail "ownership/$name: native exit $status (--opt $opt)"
        cmp -s "$dir/native.stdout" "$work/$opt.stdout" || fail "ownership/$name: wrong stdout (--opt $opt)"
        cmp -s "$dir/$opt.stderr" "$work/$opt.stderr" \
            || fail "ownership/$name: wrong stderr (--opt $opt): $(cat "$work/$opt.stderr")"
    done
done
echo "fixtures: ok: wrong answers in an ownership file show"

# What zjar refuses only when the program runs. All of it works in Java.
limits="$out/limits"
fixture_jar "$root/fixtures/limits" "$limits" limits
bounded java -jar "$limits/limits.jar" >"$limits/oracle.stdout" || fail "limits: Java exited $?"
if grep -v ' works$' "$limits/oracle.stdout"; then fail "limits: Java refuses it too"; fi
for opt in none speed; do
    bounded "$zjar" build "$limits/limits.jar" -o "$limits/$opt" --opt "$opt" || fail "limits: zjar build --opt $opt failed"
    sandboxed "$limits/$opt" >"$limits/$opt.stdout" 2>"$limits/$opt.stderr" || fail "limits: native exit $? (--opt $opt)"
    cmp "$root/fixtures/limits/native.stdout" "$limits/$opt.stdout" || fail "limits: another answer (--opt $opt)"
    [ ! -s "$limits/$opt.stderr" ] || fail "limits: $(cat "$limits/$opt.stderr")"
done
echo "fixtures: ok: what is refused at run time says so"

# Check the exact process status. A crash or timeout must never count as a refusal.
neg="$out/negative"
mkdir -p "$neg"
expect_failure() {
    wanted=$1
    shift
    actual=0
    bounded "$zjar" "$@" >"$neg/stdout" 2>"$neg/stderr" || actual=$?
    [ "$actual" = "$wanted" ] || fail "zjar $*: exit $actual, expected $wanted: $(cat "$neg/stderr")"
    [ ! -s "$neg/stdout" ] || fail "zjar $* wrote to stdout"
    [ -s "$neg/stderr" ] || fail "zjar $* gave no diagnostic"
}

first_jar="$out/m1/loop-branch-call/loop-branch-call.jar"
for option in --help --version; do
    bounded "$zjar" "$option" >"$neg/stdout" 2>"$neg/stderr" || fail "$option failed"
    [ -s "$neg/stdout" ] && [ ! -s "$neg/stderr" ] || fail "unexpected output for $option"
done
expect_failure 1 --unknown
expect_failure 1 build "$first_jar" --opt invalid -o "$neg/invalid"
expect_failure 1 inspect "$neg/missing.jar"
grep -qF "$neg/missing.jar" "$neg/stderr" || fail "inspect error does not name the missing file"
head -c 100 "$first_jar" >"$neg/truncated.jar"
printf 'not a zip' >"$neg/garbage.jar"
for bad in "$neg/truncated.jar" "$neg/garbage.jar"; do
    expect_failure 2 inspect "$bad"
    grep -qF "$bad" "$neg/stderr" || fail "inspect error does not name $bad"
done
# A damaged class inside a valid JAR: stderr names the entry and the
# class-file offset, stdout stays empty.
first_dir=$(dirname "$first_jar")
rm -rf "$neg/classes"
cp -R "$first_dir/classes" "$neg/classes"
head -c 40 "$first_dir/classes/com/example/Main.class" >"$neg/classes/com/example/Main.class"
jar --create --file "$neg/bad-class.jar" --date "$jar_date" \
    --main-class com.example.Main -C "$neg/classes" .
expect_failure 2 inspect "$neg/bad-class.jar"
grep -qF 'bad-class.jar!/com/example/Main.class: class-file offset ' "$neg/stderr" \
    || fail "truncated class error does not name the entry and offset: $(cat "$neg/stderr")"

# An invalid --main-class value is a command-line error.
expect_failure 1 inspect "$first_jar" --main-class com..example.Main
grep -q BadMainClassName "$neg/stderr" || fail "bad --main-class not reported: $(cat "$neg/stderr")"
# Both streams continue a file that they share with other programs.
{
    echo first
    "$zjar" --version
    "$zjar" build "$neg/missing.jar" -o "$neg/none" || :
    "$zjar" --version
} >"$neg/shared" 2>&1
[ "$(cut -d ' ' -f 1 "$neg/shared" | tr '\n' ' ')" = "first zjar zjar: zjar " ] \
    || fail "the output is not in order: $(cat "$neg/shared")"

echo "fixtures: ok: negative CLI checks"

# A refused build neither creates the output file nor touches one that exists,
# and leaves no scratch directory.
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

refuse_build 2 truncated-class "$neg/bad-class.jar" 'malformed input: TruncatedClassFile'
refuse_build 2 truncated-archive "$neg/truncated.jar" 'malformed input: NoEndOfCentralDirectory'
refuse_build 2 missing-class "$first_jar" 'com/example/Gone.class: com.example.Gone: invalid entry point: EntryNotFound' \
    --main-class com.example.Gone
refuse_build 1 missing-archive "$neg/missing.jar" 'I/O error: cannot read archive: FileNotFound'

refuse_build 1 bad-override "$first_jar" 'BadMainClassName' --main-class com..example.Main

# Make the pinned Zig fail in the child process without changing the installation.
(
    export ZIG_LIB_DIR="$neg/missing-zig-lib"
    refuse_build 4 toolchain "$first_jar" 'toolchain failure: ToolchainFailed'
)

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
# Minor version 65535 marks preview features.
damaged_jar preview 'substr($_, 4, 2) = "\xff\xff"'
refuse_build 3 preview "$neg/preview.jar" 'incompatible class-file version: UnsupportedClassVersion'
damaged_jar minor 'substr($_, 4, 4) = "\x00\x01\x00\x38"'
refuse_build 3 minor "$neg/minor.jar" 'incompatible class-file version: UnsupportedClassVersion'
damaged_jar java-18 'substr($_, 7, 1) = "\x3e"'
refuse_build 3 java-18 "$neg/java-18.jar" 'com/example/Main.class: com/example/Main: class-file offset 6: incompatible class-file version: UnsupportedClassVersion'
bounded "$zjar" inspect "$neg/java-18.jar" >"$neg/stdout" 2>"$neg/stderr" \
    || fail "inspect failed on Java 18: $(cat "$neg/stderr")"
[ ! -s "$neg/stderr" ] || fail "inspect wrote a Java 18 note to stderr"
grep -qxF '  - class-file version 62.0 (build accepts 45.0 to 61.0)' "$neg/stdout" \
    || fail "inspect did not explain the version of Java 18: $(cat "$neg/stdout")"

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

# A manifest without Main-Class.
printf 'Created-By: test\n' >"$neg/manifest.txt"
jar --create --file "$neg/no-main-class.jar" --date "$jar_date" --manifest "$neg/manifest.txt" -C "$first_dir/classes" .
refuse_build 2 no-main-class "$neg/no-main-class.jar" 'invalid entry point: MainClassMissing'

# Builds the fixture in $1 in its own directory and checks each refusal.
check_refusal() {
    dir=${1%/}
    name=$(basename "$dir")
    neg="$neg/$name"
    fixture_jar "$dir" "$neg" "$name"
    while IFS= read -r needle; do
        case $needle in
        *'invalid entry point'* | *'malformed input'*) code=2 ;;
        *'unsupported input'*) code=3 ;;
        *) fail "$name: no expected exit code for $needle" ;;
        esac
        refuse_build "$code" "$name" "$neg/$name.jar" "$needle"
        # `inspect` explains the refusal with the same words, as a note.
        bounded "$zjar" inspect "$neg/$name.jar" >"$neg/stdout" 2>"$neg/stderr" \
            || fail "$name: inspect failed: $(cat "$neg/stderr")"
        case $needle in
        *'invalid entry point'*) grep -q '^  - Main-Class ' "$neg/stdout" ;;
        *) grep -F -- "$needle" "$neg/stdout" | grep -q '^  - ' ;;
        esac || fail "$name: inspect does not note '$needle': $(cat "$neg/stdout")"
    done <"$dir/expected.stderr"
}
side_by_side check_refusal "$root"/fixtures/negative/*/
echo "fixtures: ok: $count negative fixtures"

# Declarations are checked against the JAR, on the line where they are.
owned="$out/objects/weak-fields/weak-fields.jar"
while IFS='|' read -r error declaration; do
    printf '# A comment\n\n%s\n' "$declaration" >"$neg/ownership"
    refuse_build 2 "$declaration" "$owned" "zjar: error: $neg/ownership:3: malformed input: $error" --ownership "$neg/ownership"
    bounded "$zjar" inspect "$owned" --ownership "$neg/ownership" >"$neg/stdout" || fail "inspect failed for '$declaration'"
    grep -qF -- "  - $neg/ownership:3: malformed input: $error" "$neg/stdout" || fail "inspect does not note '$declaration'"
done <<'EOF'
BadDeclaration|weak
BadDeclaration|com/example/Main$Node.previous:Lcom/example/Main$Node;
BadDeclaration|acyclic [Lcom/example/Main$Node
NoSuchClass|com/example/Gone.previous:Lcom/example/Main$Node; weak
NoSuchClass|acyclic java/lang/Object
NoSuchClass|acyclic [Ljava/lang/ModuleLayer;
NoSuchField|com/example/Main$Node.previous:Lcom/example/Main$Tree; weak
NoSuchField|com/example/Main$Root.parent:Lcom/example/Main$Tree; weak
StaticField|com/example/Main.kept:Lcom/example/Main$Tree; weak
PrimitiveField|com/example/Main$Node.value:I weak
PrimitiveField|acyclic [[I
EOF
# One answer of the two that the program needs.
sed '/^acyclic.*Tree/d' "$root/fixtures/objects/weak-fields/ownership" >"$neg/ownership"
refuse_build 3 one-answer "$owned" 'unsupported input: PossibleCycle through com/example/Main$Tree.children:[Lcom/example/Main$Tree;' \
    --ownership "$neg/ownership"
refuse_build 1 no-ownership "$owned" "zjar: error: $neg/gone: I/O error: cannot read ownership file: FileNotFound" --ownership "$neg/gone"
echo "fixtures: ok: ownership files are checked against the JAR"

while IFS='|' read -r error declaration; do
    printf '# A comment\n\n%s\n' "$declaration" >"$neg/reflect"
    refuse_build 2 "$declaration" "$owned" "zjar: error: $neg/reflect:3: malformed input: $error" --reflect "$neg/reflect"
    bounded "$zjar" inspect "$owned" --reflect "$neg/reflect" >"$neg/stdout" || fail "inspect failed for '$declaration'"
    grep -qF -- "  - $neg/reflect:3: malformed input: $error" "$neg/stdout" || fail "inspect does not note '$declaration'"
done <<'EOF'
BadDeclaration|com.example.Main all
BadDeclaration|com/example/Main
BadDeclaration|[com.example.Main
NoSuchClass|com.example.Gone
NoSuchClass|com.example.gone.*
NoSuchClass|[Lcom.example.Gone;
EOF
refuse_build 1 no-reflect "$owned" "zjar: error: $neg/gone: I/O error: cannot read reflection file: FileNotFound" --reflect "$neg/gone"
echo "fixtures: ok: reflection files are checked against the JAR"

# A malformed name from the manifest is an input error, unlike a bad CLI override.
printf 'Main-Class: com..example.Main\n' >"$neg/manifest.txt"
jar --create --file "$neg/bad-name.jar" --date "$jar_date" --manifest "$neg/manifest.txt" -C "$first_dir/classes" .
refuse_build 2 bad-name "$neg/bad-name.jar" 'BadMainClassName'

# `java -jar` takes a name with slashes too, and ignores a last line without a
# line end. The jar tool rewrites manifests, so perl writes this entry.
manifest_jar() {
    perl -MIO::Compress::Zip=:all -e '
        my ($out, $text, $class) = @ARGV;
        open my $f, "<:raw", $class or die; local $/; my $bytes = <$f>;
        my $z = IO::Compress::Zip->new($out, Name => "META-INF/MANIFEST.MF") or die;
        $z->print($text); $z->newStream(Name => "com/example/Main.class") or die;
        $z->print($bytes); $z->close or die;
    ' "$neg/$1.jar" "$2" "$out/m1/entry-loop/classes/com/example/Main.class" || fail "$1: no jar"
}
slashes='Main-Class: com/example/Main
'
manifest_jar slashes "$slashes"
bounded java -jar "$neg/slashes.jar" >"$neg/slashes.java" || fail "java refused slashes in Main-Class"
bounded "$zjar" build "$neg/slashes.jar" -o "$neg/slashes" || fail "zjar refused slashes in Main-Class"
sandboxed "$neg/slashes" | cmp -s "$neg/slashes.java" - || fail "slashes: native stdout differs from the JVM"
manifest_jar no-line-end 'Main-Class: com.example.Main'
if bounded java -jar "$neg/no-line-end.jar" >/dev/null 2>&1; then fail "java took a Main-Class without a line end"; fi
refuse_build 2 no-line-end "$neg/no-line-end.jar" 'invalid entry point: MainClassMissing'
echo "fixtures: ok: Main-Class as java -jar reads it"

# The manifest is checked even when --main-class names the entry class.
for header in 'Class-Path: http://127.0.0.1/lib.jar' \
    'Launcher-Agent-Class: com.example.Main' 'JavaFX-Application-Class: com.example.Main'; do
    printf '%s\n' "$header" >"$neg/manifest.txt"
    jar --create --file "$neg/manifest.jar" --date "$jar_date" --manifest "$neg/manifest.txt" -C "$first_dir/classes" .
    refuse_build 3 "$header" "$neg/manifest.jar" 'META-INF/MANIFEST.MF: unsupported input: ' --main-class com.example.Main
done

# The class path: fixtures/classpath/cases.txt says what each case has in
# Class-Path and in --class-path. Every app.jar has a directory of its own.
paths="$out/classpath"
sources="$root/fixtures/classpath"
jars="$paths/jars"
mkdir -p "$jars" "$paths/links" "$paths/deep/down" "$paths/bad-classes/lib"
for part in first second platform; do
    # shellcheck disable=SC2046
    javac --release 17 -d "$paths/$part" $(find "$sources/$part" -name '*.java')
done
# shellcheck disable=SC2046
javac --release 17 -cp "$paths/first" -d "$paths/app" $(find "$sources/app" -name '*.java')
javac --release 17 -cp "$paths/first" -d "$paths/own" "$sources/own/own/Start.java"
cp -R "$paths/first" "$paths/classes"

# library_jar <name> <directory> [<manifest line>...] packs one of the libraries.
library_jar() {
    file=$1
    from=$2
    shift 2
    printf 'Manifest-Version: 1.0\n' >"$paths/manifest.txt"
    for line do printf '%s\n' "$line" >>"$paths/manifest.txt"; done
    jar --create --no-compress --file "$jars/$file" --date "$jar_date" --manifest "$paths/manifest.txt" -C "$from" .
}
mkdir -p "$paths/nothing" "$paths/part/lib" "$paths/signed/META-INF" "$paths/platform/org/w3c/dom" "$paths/wrong"
cp "$paths/first/lib/More.class" "$paths/part/lib/"
cp -R "$paths/first/." "$paths/signed/"
echo 'Signature-Version: 1.0' >"$paths/signed/META-INF/T.SF"
library_jar first.jar "$paths/first"
library_jar second.jar "$paths/second"
cp "$jars/first.jar" "$jars/a b.jar"
cp "$jars/first.jar" "$jars/é.jar"
cp "$jars/first.jar" "$jars/first"
library_jar chain.jar "$paths/nothing" 'Class-Path: second.jar'
library_jar circle.jar "$paths/nothing" 'Class-Path: circle.jar ../jars/circle.jar first.jar'
# Each class for another set of versions. Java 17 takes the newest up to 17 and
# never reads those that are damaged here.
cp -R "$paths/second" "$paths/multi"
version() {
    mkdir -p "$paths/multi/META-INF/versions/$1/lib"
    perl -0777 -pe "$3" "$paths/first/lib/$2.class" >"$paths/multi/META-INF/versions/$1/lib/$2.class"
}
version 8 More 's/\x04more/\x04mor8/'
version 8 Named 's/hello/hi  8/'
version 9 Named 's/hello/hi  9/'
version 9 Holder 's/Holder starts/Holder in 9  /'
version 10 Holder 's/Holder starts/Holder in 10 /'
version 16 Answer 's/first/in 16/g'
version 17 Answer 's/first/in 17/g'
for other in 7 18 09 017 x; do version $other Answer '$_ = ""'; done
library_jar single.jar "$paths/multi" 'Multi-Release: true '
echo damaged >"$paths/multi/lib/Holder.class"
library_jar multi.jar "$paths/multi" 'multi-release: TRUE'
echo damaged >"$paths/multi/META-INF/versions/17/lib/Answer.class"
library_jar bad-multi.jar "$paths/multi" 'Multi-Release: true'
library_jar unsealed.jar "$paths/first" 'Sealed: false' 'Launcher-Agent-Class: lib.Gone'
library_jar sealed-lib.jar "$paths/first" 'Sealed: true'
library_jar sealed-part.jar "$paths/part" '' 'Name: lib/' 'Sealed: true'
library_jar signed.jar "$paths/signed"
ln -s ../jars/first.jar "$paths/links/first.jar"
ln -s ../jars/chain.jar "$paths/links/chain.jar"
head -c 200 "$jars/first.jar" >"$jars/broken.jar"
perl -0777 -pe 's/seen in first/seen in third/' "$jars/first.jar" >"$jars/bad-crc.jar"
head -c 40 "$paths/first/lib/Answer.class" >"$paths/bad-classes/lib/Answer.class"
library_jar bad-class.jar "$paths/bad-classes"
# As javac wrote them for Java 8. For Java 6 only the version differs.
# shellcheck disable=SC2046
javac --release 8 -d "$paths/java-8" $(find "$sources/first" -name '*.java')
library_jar java-8.jar "$paths/java-8"
cp -R "$paths/first" "$paths/old"
perl -0777 -pe 'substr($_, 7, 1) = "\x32"' "$paths/java-8/lib/Answer.class" >"$paths/old/lib/Answer.class"
library_jar old.jar "$paths/old"
library_jar sealed-own.jar "$paths/own" 'Sealed: true'
library_jar sealed-app.jar "$paths/app" 'Main-Class: com.example.Main' 'Sealed: true'
# And two that are too new.
cp -R "$paths/first" "$paths/new"
perl -0777 -pe 'substr($_, 7, 1) = "\x3e"' "$paths/first/lib/Answer.class" >"$paths/new/lib/Answer.class"
library_jar new.jar "$paths/new"
cp -R "$paths/first" "$paths/new-named"
perl -0777 -pe 'substr($_, 7, 1) = "\x3e"' "$paths/first/lib/OnlyMethod.class" >"$paths/new-named/lib/OnlyMethod.class"
library_jar new-named.jar "$paths/new-named"
cp -R "$paths/first" "$paths/wrong/lib"
cp "$paths/first/lib/More.class" "$paths/wrong/lib/Answer.class"
library_jar wrong-name.jar "$paths/wrong"
# javac does not compile a class into a package of a module.
perl -0777 -pe 's{org/w3c/dim}{org/w3c/dom}g' "$paths/platform/org/w3c/dim/Answer.class" >"$paths/platform/org/w3c/dom/Answer.class"
mkdir -p "$paths/platform/java/dim"
perl -0777 -pe 's{\x12org/w3c/dim/Answer}{\x0fjava/dim/Answer}g' "$paths/platform/org/w3c/dim/Answer.class" >"$paths/platform/java/dim/Answer.class"
library_jar platform.jar "$paths/platform"
mkdir -p "$paths/bad-platform/org/w3c/dom"
head -c 40 "$paths/platform/org/w3c/dom/Answer.class" >"$paths/bad-platform/org/w3c/dom/Answer.class"
library_jar bad-platform.jar "$paths/bad-platform"
perl -MIO::Compress::Zip=:all -e '
    my $z = IO::Compress::Zip->new($ARGV[0], Name => "META-INF/MANIFEST.MF") or die;
    $z->print("Manifest-Version: 1.0\nbroken\n"); $z->close or die;
' "$jars/bad-manifest.jar"

check_path() {
    name=${1##*/case-}
    IFS='|' read -r _ header option expected main <<EOF
$(grep "^$name|" "$sources/cases.txt")
EOF
    cd "$1"
    printf 'Manifest-Version: 1.0\nMain-Class: com.example.Main\n' >manifest.txt
    [ -z "$header" ] || printf 'Class-Path: %s\n' "$header" >>manifest.txt
    jar --create --file app.jar --date "$jar_date" --manifest manifest.txt -C "$paths/app" .
    [ "$name" != multi-app ] || cp "$jars/multi.jar" app.jar
    if [ "$name" = symlink ]; then
        mv app.jar "$paths/deep/down/app.jar"
        ln -s ../deep/down/app.jar app.jar
    fi
    set -- -jar app.jar
    [ -z "$option$main" ] || set -- -cp "app.jar${option:+:$option}" "${main:-com.example.Main}"
    code=0
    bounded java -Xint "$@" >oracle.stdout 2>oracle.stderr || code=$?
    set --
    [ -z "$option" ] || set -- "$@" --class-path "$option"
    [ -z "$main" ] || set -- "$@" --main-class "$main"
    if [ "$expected" = java ]; then
        [ "$code" = 0 ] && [ ! -s oracle.stderr ] || fail "$name: Java failed: $(cat oracle.stderr)"
        bounded "$zjar" inspect app.jar "$@" >inspect.txt || fail "$name: inspect failed"
        grep -q '^reachable:$' inspect.txt || fail "$name: inspect did not follow the class path: $(cat inspect.txt)"
        for level in none speed; do
            bounded "$zjar" build app.jar -o "native-$level" --opt "$level" "$@" 2>error || fail "$name: build failed: $(cat error)"
            check_binary "native-$level" "$name"
            sandboxed "$PWD/native-$level" >stdout 2>stderr || fail "$name: exit $?: $(cat stderr)"
            cmp oracle.stdout stdout && cmp oracle.stderr stderr || fail "$name: output differs from the JVM at --opt $level"
        done
    else
        neg=$PWD
        refuse_build "${expected%% *}" "$name" app.jar "${expected#* }" "$@"
        case $expected in
        *SealedPackage) grep -q SecurityException oracle.stderr || fail "$name: Java took the sealed package" ;;
        esac
        case $expected in
        3*)
            bounded "$zjar" inspect app.jar "$@" >inspect.txt || fail "$name: inspect failed"
            needle=${expected#* }
            needle=${needle#app.jar: }
            grep -F -- "${needle#app.jar!/}" inspect.txt | grep -q '^  - ' || fail "$name: inspect does not note the refusal: $(cat inspect.txt)"
            [ "$(grep -c '^  - ' inspect.txt)" = 1 ] || fail "$name: inspect has other notes: $(cat inspect.txt)"
            ;;
        esac
    fi
}
set --
for name in $(sed -n 's/^\([^#|]*\)|.*/\1/p' "$sources/cases.txt"); do
    mkdir "$paths/case-$name"
    set -- "$@" "$paths/case-$name"
done
side_by_side check_path "$@"
sed -n '/^class path:$/,/^main-class/p' "$paths/case-listing/inspect.txt" >"$paths/listing"
cat <<EOF | cmp - "$paths/listing" || fail "inspect lists another class path: $(cat "$paths/listing")"
class path:
  $jars/circle.jar
  $jars/first.jar
  $paths/classes/
  ../jars/second.jar
  $paths/case-listing/gone.jar (not found)
  $paths/gone/ (not found)
  $paths/classes (not found)
main-class: com.example.Main
EOF
refuse_build 2 platform "$jars/platform.jar" 'org/w3c/dom/Answer.class: org/w3c/dom/Answer: invalid entry point: WrongClassName' \
    --main-class org.w3c.dom.Answer
if java -cp "$jars/sealed-app.jar:$jars/first.jar" com.example.Main >/dev/null 2>&1; then fail "Java took the package of a sealed app"; fi
grep -qx 'for other versions of Java: 12 class(es)' "$paths/case-multi-app/inspect.txt" ||
    fail "multi-app: inspect does not count the other versions"
# Without the header the versions are classes under wrong names.
refuse_build 2 single "$jars/single.jar" 'META-INF/versions/' --main-class lib.Holder
refuse_build 3 sealed-app "$jars/sealed-app.jar" 'unsupported input: SealedPackage' --class-path "$jars/first.jar"
# The program's own JAR may not have one, even if no code uses it.
refuse_build 3 new-own "$jars/new-named.jar" 'lib/OnlyMethod.class: lib/OnlyMethod: class-file offset 6: incompatible class-file version' \
    --main-class lib.Holder
echo "fixtures: ok: $count class paths"

# JARs in a JAR, as Spring Boot packs them. Java runs the same files as a class
# path in the order in which that launcher takes them, and zjar never reads the
# launcher. `nested_jar <name> <launcher> <manifest line> <JAR>...` packs one.
nested="$out/nested-jars"
loader=org/springframework/boot/loader
mkdir -p "$nested/in/BOOT-INF/lib" "$nested/in/$loader/launch"
javac --release 17 -cp "$paths/first" -d "$nested/in/BOOT-INF/classes" "$root/fixtures/nested-jars/src/com/example/Main.java"
mkdir -p "$nested/in/BOOT-INF/classes/META-INF/services" "$nested/library/lib"
echo 'com.example.Main$Own' >"$nested/in/BOOT-INF/classes/META-INF/services/java.util.function.Supplier"
echo 'next to the class' >"$nested/in/BOOT-INF/classes/com/example/text"
echo 'in the classes' >"$nested/in/BOOT-INF/classes/both"
echo 'in the outer JAR' >"$nested/in/outer"
echo 'in a library' | tee "$nested/library/both" >"$nested/library/lib/both"
echo damaged | tee "$nested/in/$loader/JarLauncher.class" >"$nested/in/$loader/launch/JarLauncher.class"
library_jar texts.jar "$nested/library" 'Class-Path: second.jar'
for library in texts first second multi signed; do cp "$jars/$library.jar" "$nested/in/BOOT-INF/lib/"; done
nested_jar() {
    name=$1
    printf 'Manifest-Version: 1.0\nMain-Class: org.springframework.boot.loader.%s\n%s\n' "$2" "$3" >"$nested/manifest.txt"
    shift 3
    entries="$loader BOOT-INF/classes outer"
    for library do entries="$entries BOOT-INF/lib/$library.jar"; done
    # shellcheck disable=SC2046,SC2086
    jar --create ${compress---no-compress} --file "$nested/$name.jar" --date "$jar_date" --manifest "$nested/manifest.txt" $(printf -- "-C $nested/in %s " $entries)
}
check_nested() {
    name=$1
    shift
    nested_jar "$name" "$@"
    shift 2
    files="$nested/$name.jar:$nested/in/BOOT-INF/classes"
    for library do files="$files:$nested/in/BOOT-INF/lib/$library.jar"; done
    code=0
    bounded java -Xint -cp "$files" com.example.Main one two >"$nested/oracle.stdout" 2>"$nested/oracle.stderr" || code=$?
    [ "$code" = 1 ] || fail "$name: Java exited $code: $(cat "$nested/oracle.stderr")"
    for level in none speed; do
        bounded "$zjar" build "$nested/$name.jar" -o "$nested/native" --opt "$level" 2>"$nested/error" || fail "$name: build failed: $(cat "$nested/error")"
        code=0
        sandboxed "$nested/native" one two >"$nested/stdout" 2>"$nested/stderr" || code=$?
        [ "$code" = 1 ] || fail "$name: exit $code: $(cat "$nested/stderr")"
        cmp "$nested/oracle.stdout" "$nested/stdout" && cmp "$nested/oracle.stderr" "$nested/stderr" || fail "$name: output differs from the JVM at --opt $level"
    done
}
start='Start-Class: com.example.Main'
check_nested launch launch.JarLauncher "$start" first second texts
check_nested old-name JarLauncher "$start" texts second first
check_nested multi launch.JarLauncher "$start" multi texts first
bounded "$zjar" inspect "$nested/launch.jar" >"$nested/inspect.txt" || fail "inspect of nested JARs failed"
sed -n '/^class path:$/,/^main-class/p' "$nested/inspect.txt" >"$nested/listing"
cat <<EOF | cmp - "$nested/listing" || fail "inspect lists other nested JARs: $(cat "$nested/listing")"
class path:
  BOOT-INF/classes
  BOOT-INF/lib/first.jar
  BOOT-INF/lib/second.jar
  BOOT-INF/lib/texts.jar
main-class: com.example.Main (from Start-Class)
EOF
neg=$nested
layout='META-INF/MANIFEST.MF: unsupported input: UnsupportedLayout '
nested_jar war launch.WarLauncher "$start" first
refuse_build 3 war "$nested/war.jar" "${layout}org.springframework.boot.loader.launch.WarLauncher"
nested_jar startless launch.JarLauncher 'Start-Clas: com.example.Main' first
refuse_build 3 startless "$nested/startless.jar" "$layout(no Start-Class)"
nested_jar versions launch.JarLauncher "$start
Multi-Release: true" first
refuse_build 3 versions "$nested/versions.jar" "${layout}Multi-Release"
nested_jar unknown launch.JarLauncher 'Start-Class: com.example.Gone' first
refuse_build 2 unknown "$nested/unknown.jar" 'com/example/Gone.class: com.example.Gone: invalid entry point: EntryNotFound'
nested_jar signed launch.JarLauncher "$start" signed
refuse_build 3 signed "$nested/signed.jar" 'BOOT-INF/lib/signed.jar!/META-INF/T.SF: unsupported input: SignedArchive'
compress='' nested_jar packed launch.JarLauncher "$start" first
refuse_build 3 packed "$nested/packed.jar" 'BOOT-INF/lib/first.jar: unsupported input: UnsupportedLayout'
neg="$out/negative"
echo "fixtures: ok: JARs in a JAR"

# HTTPS and TLS: the same client in Java and as a binary, with a server that
# runs in Java. Its certificates are new each time, since they end some day.
https="$out/https"
mkdir -p "$https"
sh "$root/fixtures/https/stores.sh" "$https/stores" || fail "https: no certificates: $(cat "$https/stores/keytool.txt")"
javac --release 17 -Xlint:-options -d "$https/server" --add-modules jdk.httpserver "$root/fixtures/https/Server.java"
fixture_jar "$root/fixtures/https" "$https" client
javac --release 17 -d "$https/one" "$root/fixtures/https/One.java"
javac --release 17 -d "$https/keys" "$root/fixtures/https/Keys.java"
jar --create --file "$https/keys.jar" --date "$jar_date" --main-class Keys -C "$https/keys" .
jar --create --file "$https/one.jar" --date "$jar_date" --main-class One -C "$https/one" .
# It ends when this script does, since that closes its input.
mkfifo "$https/end"
java -cp "$https/server" Server "$https/stores" "$https/ports" <"$https/end" >"$https/server.txt" 2>&1 &
exec 8>"$https/end"
for _ in $(seq 300); do [ -f "$https/ports" ] || sleep 0.1; done
[ -f "$https/ports" ] || fail "https: no server: $(cat "$https/server.txt")"
trust="$https/stores/trust.jks"
ports=$(cat "$https/ports")
# shellcheck disable=SC2086
bounded java -Xint -jar "$https/client.jar" "$trust" $ports >"$https/oracle.stdout" 2>"$https/oracle.stderr" || fail "https: Java failed: $(cat "$https/oracle.stderr")"
grep -qx 'text: GET /a/b ' "$https/oracle.stdout" || fail "https: Java got no answer: $(cat "$https/oracle.stdout")"
for level in none speed; do
    bounded "$zjar" build "$https/client.jar" -o "$https/client-$level" --opt "$level" || fail "https: build failed"
    check_binary "$https/client-$level" https
    # shellcheck disable=SC2086
    sandboxed "$https/client-$level" "$trust" $ports >"$https/stdout" 2>"$https/stderr" || fail "https: exit $?: $(cat "$https/stderr")"
    diff "$https/oracle.stdout" "$https/stdout" && [ ! -s "$https/stderr" ] || fail "https: output differs from the JVM at --opt $level: $(cat "$https/stderr")"
done
bounded "$zjar" build "$https/one.jar" -o "$https/one-none" --opt none || fail "https: build failed"
# one_https <expected line> <status> <argument>... The line is on stderr if the status is 70.
one_https() {
    wanted=$1
    status=$2
    shift 2
    code=0
    sandboxed "$https/one-none" "$@" >"$https/stdout" 2>"$https/stderr" || code=$?
    [ "$code" = "$status" ] && cat "$https/stdout" "$https/stderr" | grep -qxF -- "$wanted" || fail "https: $*: exit $code: $(cat "$https/stdout" "$https/stderr")"
}
# as_java_https <argument>... has the same line as Java.
as_java_https() {
    one_https "$(bounded java -jar "$https/one.jar" "$@")" 0 "$@"
}
# shellcheck disable=SC2086
set -- $ports
good=$1
newest=${11}
echo damaged >"$https/other"
nobody='javax.net.ssl.SSLHandshakeException: (certificate_unknown) PKIX path building failed: sun.security.provider.certpath.SunCertPathBuilderException: unable to find valid certification path to requested target'
one_https 200 0 get "$good" "$trust" password
# macOS does not know the authority, and Java neither.
one_https "$nobody" 0 get "$good"
[ "$(bounded java -jar "$https/one.jar" get "$good")" = "$nobody" ] || fail "https: Java trusts the authority"
as_java_https get "$good" "$https/no-such-file"
as_java_https socket "${8}" "$https/no-such-file"
one_https 120 0 socket "${8}" "$trust"
as_java_https get "$good" "$trust" other
one_https 200 0 get "$good" "$https/stores/trust.p12" password
as_java_https get "$good" "$https/stores/trust.p12" other
as_java_https get "$good" "$https/other"
as_java_https proxy "$good" "$trust"
one_https 'javax.net.ssl.SSLHandshakeException: (protocol_version) Received fatal alert: protocol_version' 0 socket "$newest" "$trust"
client="$https/stores/client.p12"
bounded java -Xint -jar "$https/keys.jar" "$trust" "$client" "${12}" "${13}" >"$https/oracle.stdout" 2>"$https/oracle.stderr" || fail "https: Java failed: $(cat "$https/oracle.stderr")"
grep -qx 'rsa: 2 CN=rsa CN=rsa CN=rsa false CN=rsa' "$https/oracle.stdout" || fail "https: Java is not known: $(cat "$https/oracle.stdout")"
for level in none speed; do
    bounded "$zjar" build "$https/keys.jar" -o "$https/keys-$level" --opt "$level" || fail "https: build failed"
    sandboxed "$https/keys-$level" "$trust" "$client" "${12}" "${13}" >"$https/stdout" 2>"$https/stderr" || fail "https: exit $?: $(cat "$https/stderr")"
    diff "$https/oracle.stdout" "$https/stdout" && [ ! -s "$https/stderr" ] || fail "https: keys differ from the JVM at --opt $level: $(cat "$https/stderr")"
done
as_java_https who "${12}" "$trust" password "$client" password
as_java_https who "${13}" "$trust" password "$client" password
one_https nobody 0 who "${13}" "$trust" password
as_java_https who "${12}" "$trust" password "$client" other
as_java_https who "${12}" "$trust" password "$https/no-such-file" password
exec 8>&-
wait
echo "fixtures: ok: HTTPS"

# A terminal, where type.exp answers the program, and signals, which send.pl sends.
for name in console signals; do
    mkdir -p "$out/$name/classes"
    javac --release 17 -encoding UTF-8 -d "$out/$name/classes" "$root/fixtures/$name/src/com/example/Main.java"
    jar --create --file "$out/$name/app.jar" --date "$jar_date" --main-class com.example.Main -C "$out/$name/classes" .
    for level in none speed; do
        bounded "$zjar" build "$out/$name/app.jar" -o "$out/$name/$level" --opt "$level" || fail "$name: build failed"
        check_binary "$out/$name/$level" "$name"
    done
done
# One of these starts the program, in the sandbox of the program.
drivers="$no_java"'
    (allow process-exec* (subpath "/bin") (subpath "/usr/bin") (literal (param "PROGRAM")))'
# driven <label> <driver and its arguments, then PROGRAM>... compares with Java.
driven() {
    label=$1
    shift
    here=$(printf '%s' "$*" | sed "s|PROGRAM|java -Xint -jar $out/$label/app.jar|")
    # shellcheck disable=SC2086
    LC_ALL=en_US.UTF-8 bounded $here >"$out/$label/oracle" 2>"$out/$label/error" || fail "$label: Java failed: $(cat "$out/$label/error")"
    for level in none speed; do
        here=$(printf '%s' "$*" | sed "s|PROGRAM|$out/$label/$level|")
        # shellcheck disable=SC2086
        bounded env -i /usr/bin/sandbox-exec -D "JDK=$java_home" -D "BIN=/usr/bin/true" -D "PROGRAM=$out/$label/$level" -p "$drivers" \
            $here >"$out/$label/stdout" 2>"$out/$label/error" || fail "$label: exit $?: $(cat "$out/$label/error")"
        diff -a "$out/$label/oracle" "$out/$label/stdout" && [ ! -s "$out/$label/error" ] || fail "$label: $*: differs from the JVM at --opt $level: $(cat "$out/$label/error")"
    done
}
driven console /usr/bin/expect "$root/fixtures/console/type.exp" PROGRAM
for way in 'TERM plain' 'INT plain' 'HUP plain' 'TERM hook' 'INT hook' 'HUP hook' 'TERM hook-read' 'TERM read' 'TERM hook-busy' 'TERM busy' \
    'TERM,TERM slow' 'TERM,INT slow' '-HUP,TERM plain' '-INT,TERM hook' 'TERM exit-hook' 'TERM halt-hook'; do
    rm -f "$out/signals/left"
    driven signals /usr/bin/perl "$root/fixtures/signals/send.pl" "${way% *}" PROGRAM "${way#* }" "$out/signals/left"
    left=no
    if [ -e "$out/signals/left" ]; then left=yes; fi
    case $way in
    *halt*) [ "$left" = yes ] || fail "signals: halt removed the file" ;;
    *) [ "$left" = no ] || fail "signals: $way left the file" ;;
    esac
done
echo "fixtures: ok: a terminal and signals"

# Resources: the program reads the files that its arguments name, from JARs
# with and without compression, from directories and in any order.
files="$out/resources"
mkdir -p "$files/classes" "$files/app/com/example/sub" "$files/other/com/example" "$files/multi/META-INF"
javac --release 17 -d "$files/classes" "$root/fixtures/resources/src/com/example/Main.java"
echo 'next to the class' >"$files/app/com/example/text.txt"
echo 'deeper' >"$files/app/com/example/sub/text.txt"
echo 'at the root' >"$files/app/top"
: >"$files/app/empty"
echo 'odd name' >"$files/app/a b%20#é"
awk 'BEGIN { for (i = 0; i < 4000; i++) print i, i * i % 1009 }' >"$files/app/numbers"
cp -R "$files/app/." "$files/multi/"
cp -R "$files/classes/." "$files/app/"
echo 'also at the root, from the other place' >"$files/other/top"
echo 'only in the other place' >"$files/other/com/example/other.txt"
echo 'root' >"$files/multi/META-INF/notes"
for version in 9 13 18; do
    mkdir -p "$files/multi/META-INF/versions/$version/com/example/new" "$files/multi/META-INF/versions/$version/META-INF"
    echo "top for $version" >"$files/multi/META-INF/versions/$version/top"
    echo "text for $version" >"$files/multi/META-INF/versions/$version/com/example/text.txt"
    echo "new in $version" >"$files/multi/META-INF/versions/$version/com/example/new/$version"
    echo "never seen for $version" >"$files/multi/META-INF/versions/$version/META-INF/notes"
done
echo 'top for 13 only' >"$files/multi/META-INF/versions/13/only"
printf 'Multi-Release: true\n' >"$files/manifest.txt"
jar --create --file "$files/app.jar" --date "$jar_date" --main-class com.example.Main -C "$files/app" .
jar --create --no-compress --file "$files/stored.jar" --date "$jar_date" --main-class com.example.Main -C "$files/app" .
jar --create --file "$files/classes.jar" --date "$jar_date" -C "$files/classes" .
jar --create --file "$files/other.jar" --date "$jar_date" -C "$files/other" .
# jar refuses to update such a JAR for a version it does not know, but not to make one.
jar --create --no-compress --file "$files/multi.jar" --date "$jar_date" --manifest "$files/manifest.txt" -C "$files/multi" .

# Here the files for a version come after the others.
jar --create --file "$files/late.jar" --date "$jar_date" --manifest "$files/manifest.txt" -C "$files/multi" top -C "$files/multi" com -C "$files/multi" META-INF/versions

# read_resources <JAR> <--class-path or nothing> <name>... The label is the
# place in the list below.
read_resources() {
    label=$1
    file=$2
    option=$3
    shift 3
    code=0
    bounded java -Xint -cp "$file${option:+:$option}" com.example.Main loaders "$@" >"$label.java" 2>"$label.error" || code=$?
    [ "$code" = 0 ] && [ ! -s "$label.error" ] || fail "$label: Java failed: $(cat "$label.error")"
    for level in none speed; do
        bounded "$zjar" build "$file" -o "$label-$level" --main-class com.example.Main --opt "$level" ${option:+--class-path "$option"} || fail "$label: build failed"
        check_binary "$label-$level" "$label"
        sandboxed "$PWD/$label-$level" loaders "$@" >"$label.stdout" 2>"$label.stderr" || fail "$label: exit $?: $(cat "$label.stderr")"
        cmp "$label.java" "$label.stdout" && [ ! -s "$label.stderr" ] || fail "$label: output differs from the JVM at --opt $level"
    done
}
names='text.txt sub/text.txt /com/example/text.txt /top top empty /empty /numbers numbers other.txt /com/example/other.txt com/example/text.txt com/example/other.txt nothing /nothing /top/ //top TEXT.TXT /META-INF/notes new/9 new/13 new/18 /only /META-INF/versions/9/top /META-INF/versions/13/com/example/text.txt /META-INF/versions/18/top null'
cd "$files"
set -f
# shellcheck disable=SC2086
{
    read_resources deflated app.jar '' $names /META-INF/MANIFEST.MF sub sub/ /com '' / '/a b%20#é' ./text.txt sub//text.txt sub/../text.txt
    read_resources stored stored.jar '' $names /META-INF/MANIFEST.MF sub sub/ /com '' / '/a b%20#é' ./text.txt sub//text.txt sub/../text.txt
    read_resources first app.jar other.jar:multi.jar $names /META-INF/MANIFEST.MF
    read_resources late classes.jar late.jar $names
    read_resources last classes.jar multi.jar:other.jar:app.jar $names new new/ /META-INF/versions/9/ /META-INF/versions/13/com
}
names='text.txt sub/text.txt /com/example/text.txt com/example/text.txt /top top //top /empty /numbers other.txt nothing /nothing /.a /a. /..a'
# shellcheck disable=SC2086
{
    read_resources directory classes.jar app $names '/a b%20#é'
    read_resources mixed classes.jar other:app.jar:multi $names sub sub/
}
set +f
# stop_resource <what> <binary> <argument> <name from the root> is for what Java finds and zjar does
# not have.
stop_resource() {
    code=0
    sandboxed "$PWD/$2" "$3" >stop.stdout 2>stop.stderr || code=$?
    [ "$code" = 70 ] || fail "resources: exit $code instead of 70 for $3"
    printf 'zjar: cannot read the %s "%s" as a resource\n' "$1" "$4" | cmp - stop.stderr || fail "resources: stopped with $(cat stop.stderr)"
}
stop_resource 'class file' deflated-none Main.class 'com/example/Main.class'
stop_resource 'class file' deflated-speed /java/lang/String.class 'java/lang/String.class'
stop_resource 'directory' directory-none sub 'com/example/sub'
stop_resource 'directory' directory-speed sub/ 'com/example/sub/'
stop_resource 'directory' directory-none / ''
stop_resource 'unusual name' directory-none ./text.txt 'com/example/./text.txt'
stop_resource 'unusual name' directory-none sub/../text.txt 'com/example/sub/../text.txt'
stop_resource 'unusual name' directory-speed sub//text.txt 'com/example/sub//text.txt'
stop_resource 'unusual name' directory-speed /top/ 'top/'
stop_resource 'unusual name' stored-none /😀 '😀'
# The address of a resource does not say where the file was.
for binary in deflated-none directory-speed; do
    case $binary in
    deflated*) hidden=$(printf '%s the JAR of a resource\n' jar date) ;;
    *) hidden='date the file of a resource' ;;
    esac
    while read -r use message; do
        code=0
        sandboxed "$PWD/$binary" address "$use" >stop.stdout 2>stop.stderr || code=$?
        [ "$code" = 70 ] && [ ! -s stop.stdout ] || fail "resources: exit $code instead of 70 for $use of an address"
        echo "zjar: not supported: $message" | cmp - stop.stderr || fail "resources: $use of an address stopped with $(cat stop.stderr)"
    done <<END
text the address of a resource
path the address of a resource
beside an address beside a resource
$hidden
END
done
cd "$root"
# Only a program that asks for resources has them.
if grep -q 'next to the class' "$paths/case-two/native-none"; then fail "a program without resources has them"; fi
grep -q 'next to the class' "$files/directory-none" || fail "a program with resources does not have them"
echo "fixtures: ok: resources from JARs and directories"

# Modules. First the small ones of cases.txt, for which Make.java writes the
# descriptors. The list of modules is what Java's launcher shows.
sources="$root/fixtures/modules"
mods="$out/modules"
mkdir -p "$mods"
java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED "$sources/Make.java" "$sources/cases.txt" "$mods/cases"
check_module() {
    name=${1##*/}
    IFS='|' read -r _ module_path _ class_path expected <<EOF
$(grep "^$name|" "$sources/cases.txt")
EOF
    cd "$1"
    set -- --module-path "${module_path:-app.jar}" ${class_path:+--class-path "$class_path"}
    code=0
    bounded java -Xint -XX:-UsePerfData --show-module-resolution --module-path "app.jar${module_path:+:$module_path}" ${class_path:+-cp "$class_path"} -m app >oracle.txt 2>oracle.stderr || code=$?
    if [ "$expected" = java ]; then
        [ "$code" = 0 ] || fail "modules/$name: Java exited $code: $(cat oracle.stderr)"
        grep ' in ' oracle.txt >java.txt || fail "modules/$name: Java printed nothing"
        # Lines as "root app file:///..." and "app requires m file:///... automatic".
        sed -n 's/^\(.* \)*\([^ ]*\) file:.*$/\2/p' oracle.txt | sort -u >java-modules.txt
        for opt in none speed; do
            bounded "$zjar" build app.jar -o "native-$opt" --opt "$opt" "$@" || fail "modules/$name: build failed (--opt $opt)"
            check_binary "native-$opt" "modules/$name"
            sandboxed "$PWD/native-$opt" >"native-$opt.txt" 2>&1 || fail "modules/$name: native exit $? (--opt $opt)"
            cmp java.txt "native-$opt.txt" || fail "modules/$name: output differs from the JVM (--opt $opt)"
        done
        bounded "$zjar" inspect app.jar "$@" >inspect.txt || fail "modules/$name: inspect failed"
        sed -n '/^modules:$/,/^[^ ]/s/^  \([^ @]*\)[ @].*$/\1/p' inspect.txt | sort >native-modules.txt
        cmp java-modules.txt native-modules.txt || fail "modules/$name: other modules than Java's"
        return
    fi
    if [ "${expected#only }" = "$expected" ]; then
        [ "$code" != 0 ] || fail "modules/$name: Java runs it"
    else
        [ "$code" = 0 ] || fail "modules/$name: Java exited $code: $(cat oracle.stderr)"
        expected=${expected#only }
    fi
    code=0
    bounded "$zjar" build app.jar -o native "$@" >stdout 2>stderr || code=$?
    [ "$code" = "${expected%% *}" ] || fail "modules/$name: build exited $code: $(cat stderr)"
    grep -qF -- "${expected#* }" stderr || fail "modules/$name: another message: $(cat stderr)"
    [ ! -e native ] && [ -z "$(find . -name 'native.zjar-*')" ] || fail "modules/$name: build left output"
}
set -- "$mods"/cases/*
side_by_side check_module "$@"
echo "fixtures: ok: $count module graphs"

# A program of three modules, a JAR without a descriptor and a class path,
# which says what its classes are and what resources each finds.
cd "$mods"
mkdir -p jars old plain
javac --release 17 -d old "$sources/old/old/Old.java"
javac --release 17 -cp old -d plain "$sources/plain/plain/Bridge.java"
# `with_text <directory>...` has a file in each.
with_text() {
    for dir do
        mkdir -p "$dir"
        echo "$dir" >"$dir/text"
    done
}
with_text plain/plain
jar --create --file jars/plain-1.5.jar --date "$jar_date" -C plain .
jar --create --file old.jar --date "$jar_date" -C old .
javac --release 17 --module-source-path "$sources" --module-path jars -d open -m app,lib,base
with_text open/app open/app/app open/base/base open/lib open/lib/META-INF open/lib/lib/api open/lib/lib/inner open/lib/lib/hidden open/lib/lib/open \
    open/lib/lib/no-package open/lib/lib/files
jar --create --file app.jar --module-version 1.2 --main-class app.Main --date "$jar_date" -C open/app .
jar --create --no-compress --file jars/lib.jar --module-version 2.0-rc+1 --date "$jar_date" -C open/lib .
jar --create --file jars/base.jar --date "$jar_date" -C open/base .
run_modules() {
    label=$1
    file=$2
    module=$3
    module_path=$4
    class_path=$5
    shift 5
    bounded java -Xint --module-path "$file:$module_path" ${class_path:+-cp "$class_path"} -m "$module" "$@" >"$label.java" 2>"$label.error" || fail "modules/$label: Java exited $?: $(cat "$label.error")"
    [ ! -s "$label.error" ] || fail "modules/$label: Java says $(cat "$label.error")"
    main=
    case $module in */*) main=${module#*/} ;; esac
    for level in none speed; do
        bounded "$zjar" build "$file" -o "$label-$level" --opt "$level" --module-path "$module_path" ${class_path:+--class-path "$class_path"} ${main:+--main-class "$main"} ||
            fail "modules/$label: build failed"
        check_binary "$label-$level" "modules/$label"
        sandboxed "$PWD/$label-$level" "$@" >"$label.stdout" 2>"$label.stderr" || fail "modules/$label: exit $?: $(cat "$label.stderr")"
        cmp "$label.java" "$label.stdout" && [ ! -s "$label.stderr" ] || fail "modules/$label: output differs from the JVM at --opt $level"
    done
}
names='text /text /app/text /META-INF/text /base/text /lib/api/text /lib/inner/text /lib/hidden/text /lib/open/text /lib/no-package/text /lib/files/text /plain/text /old/Old /gone /lib /lib/hidden /lib/hidden/ /META-INF/MANIFEST.MF'
set -f
# shellcheck disable=SC2086
{
    run_modules files app.jar app jars/lib.jar:jars/base.jar:jars/plain-1.5.jar old.jar $names
    run_modules directory app.jar app jars old $names
}
run_modules exploded app.jar app/app.Main open:jars/plain-1.5.jar old
# The program that reads resources, as a module. Its streams have other classes.
mkdir -p res
cp -R "$files/classes/." res/
echo 'module res { }' >module-info.java
javac --release 17 -d res --patch-module "res=$files/classes" module-info.java
names='text.txt sub/text.txt /com/example/text.txt /top top empty /empty /numbers numbers other.txt nothing /nothing /top/ //top TEXT.TXT null sub sub/ /com / ./text.txt sub//text.txt sub/../text.txt'
cp -R "$files"/app/. res/
jar --create --file res.jar --date "$jar_date" -C res .
jar --create --no-compress --file res-stored.jar --date "$jar_date" -C res .
# shellcheck disable=SC2086
{
    run_modules res-deflated res.jar res/com.example.Main jars '' $names
    run_modules res-stored res-stored.jar res/com.example.Main jars '' $names
}
set +f
# Services: what modules, a JAR without a descriptor and the class path provide.
# After javac has seen that they fit, some classes of `bad` change. `jar` would
# find that too, so that module stays a directory.
mkdir -p services/jars services/auto services/old
cd services
sources="$root/fixtures/services"
javac --release 17 --module-source-path "$sources" -d open -m main,api,one,bad
rm open/bad/bad/Gone.class
javac --release 17 --module-path open -d open/bad --patch-module "bad=$sources/changed" "$sources"/changed/bad/*.java
javac --release 17 -cp open/api -d auto "$sources/auto/auto/Found.java"
javac --release 17 -cp open/api -d old "$sources/old/old/Old.java"
mkdir -p auto/META-INF/services old/META-INF/services
echo auto.Found >auto/META-INF/services/api.Service
printf '# of the class path\none.Plain\r\n\n  old.Old\t# text\nold.Old\nold.Gone' >old/META-INF/services/api.Service
echo one.Another >old/META-INF/services/api.Other
for module in api one; do
    jar --create --file "jars/$module.jar" --date "$jar_date" -C "open/$module" .
done
jar --create --file jars/auto-1.jar --date "$jar_date" -C auto .
jar --create --file main.jar --main-class main.Main --date "$jar_date" -C open/main .
run_modules services main.jar main jars:open/bad old
run_modules services-without main.jar main jars/api.jar ''
run_modules services-exploded main.jar main/main.Main open:jars/auto-1.jar old
grep -q 'old of class old.Old' services.java || fail "services: $(cat services.java)"
# Without modules only the files count.
bounded java -Xint -cp main.jar:jars/api.jar:old:auto:open/one main.Main >path.java
for level in none speed; do
    bounded "$zjar" build main.jar -o "path-$level" --opt "$level" --class-path jars/api.jar:old:auto:open/one || fail "services: build failed"
    sandboxed "$PWD/path-$level" >path.stdout 2>&1 || fail "services: exit $?: $(cat path.stdout)"
    cmp path.java path.stdout || fail "services: output differs from the JVM at --opt $level"
done
mkdir -p wrong/META-INF/services
echo 'old.Old and more' >wrong/META-INF/services/api.Service
refuse_build 2 services-wrong main.jar 'wrong/META-INF/services/api.Service: malformed input: BadServiceFile' --class-path jars/api.jar:wrong
# Bundles in the other files of the class path, a JAR and a directory.
sources="$root/fixtures/bundles"
mkdir -p "$mods/bundles"
cd "$mods/bundles"
javac --release 17 -d main "$sources/main/main/Main.java"
javac --release 17 -d lib "$sources"/lib/lib/*.java
javac --release 17 -cp lib -d other "$sources"/other/lib/*.java
head -c 100 lib/lib/Broken.class >broken && mv broken lib/lib/Broken.class
cp lib/lib/Texts.class lib/lib/Renamed.class
echo 'a = of the other file' >other/words_de.properties
echo 'a = of the first file' | tee lib/lib/Words.properties >words.properties
jar --create --file lib.jar --date "$jar_date" -C lib .
jar --create --file main.jar --main-class main.Main --date "$jar_date" -C main .
bounded java -Xint -Duser.language=en -Duser.country=US -cp main.jar:lib.jar:other:. main.Main >java.txt
for level in none speed; do
    bounded "$zjar" build main.jar -o "native-$level" --opt "$level" --class-path lib.jar:other:. || fail "bundles: build failed"
    sandboxed "$PWD/native-$level" >native.txt 2>&1 || fail "bundles: exit $?: $(cat native.txt)"
    cmp java.txt native.txt || fail "bundles: output differs from the JVM at --opt $level"
done
grep -q 'of the first file' java.txt || fail "bundles: $(cat java.txt)"
echo 'module main { }' >module-info.java
javac --release 17 -d main --patch-module main=main module-info.java
jar --create --file module.jar --main-class main.Main --date "$jar_date" -C main .
refuse_build 3 bundles-module module.jar 'unsupported input: UnsupportedInvoke invokestatic' --module-path module.jar
# Classes in the other files that only a string or a line of --reflect names.
sources="$root/fixtures/plugins"
mkdir -p "$mods/plugins"
cd "$mods/plugins"
javac --release 17 -d api "$sources"/api/api/*.java
for part in main other named; do
    javac --release 17 -cp api -d "$part" "$sources/$part/$part"/*.java
done
jar --create --file other.jar --date "$jar_date" -C other .
jar --create --file main.jar --main-class main.Main --date "$jar_date" -C main .
printf 'named.Third\n# and the others\nnamed.*\n' >names
bounded java -Xint -cp main.jar:api:other.jar:named main.Main named.Third named.Fourth gone.Gone >java.txt
for level in none speed; do
    bounded "$zjar" build main.jar -o "native-$level" --opt "$level" --class-path api:other.jar:named --reflect names || fail "plugins: build failed"
    sandboxed "$PWD/native-$level" named.Third named.Fourth gone.Gone >native.txt 2>&1 || fail "plugins: exit $?: $(cat native.txt)"
    cmp java.txt native.txt || fail "plugins: output differs from the JVM at --opt $level"
done
bounded "$zjar" build main.jar -o unnamed --class-path api:other.jar:named || fail "plugins: build failed"
code=0
sandboxed "$PWD/unnamed" named.Third >native.txt 2>&1 || code=$?
[ "$code" = 70 ] && grep -q 'Class.forName of named.Third, because' native.txt || fail "plugins: exit $code: $(cat native.txt)"
# Logs, which are in a module of their own. javac gets the one that `silent` does not read as an option.
sources="$root/fixtures/logging"
mkdir -p "$mods/logging"
cd "$mods/logging"
for module in main silent named; do
    reads=
    if [ "$module" = silent ]; then reads='--add-modules java.logging --add-reads silent=java.logging'; fi
    # shellcheck disable=SC2086
    javac --release 17 $reads --module-source-path "$sources" -d open -m "$module"
    jar --create --file "$module.jar" --main-class "$module.Main" --date "$jar_date" -C "open/$module" .
done
run_modules logging main.jar main main.jar ''
refuse_build 2 logging-silent silent.jar 'malformed input: IllegalAccess invokestatic' --module-path silent.jar
refuse_build 3 logging-named named.jar 'unsupported input: UnsupportedInvoke invokestatic' --module-path named.jar
cd "$mods"
set +f
stop_resource 'class file' files-none /lib/hidden/Deep.class 'lib/hidden/Deep.class'
stop_resource 'file of a module in a directory' exploded-none text 'lib/api/text'
bounded "$zjar" inspect app.jar --module-path jars --class-path old:old.jar >inspect.txt || fail "modules: inspect failed"
sed -n '/^modules:$/,/^main-class/p' inspect.txt >listing
cat <<EOF | cmp - listing || fail "inspect lists other modules: $(cat listing)"
modules:
  app@1.2 app.jar
  lib@2.0-rc+1 jars/lib.jar
  plain@1.5 (automatic) jars/plain-1.5.jar
  base jars/base.jar
class path:
  old/
  old.jar
main-class: app.Main
EOF
bounded "$zjar" inspect "$mods/cases/no-main/app.jar" --module-path "$mods/cases/no-main/app.jar" >inspect.txt || fail "modules: inspect failed"
grep -qFx 'main-class: none (the module does not name it; pass --main-class)' inspect.txt || fail "inspect: $(cat inspect.txt)"
refuse_build 3 module-file "$mods/app.jar" 'old/old/Old.class: unsupported input: UnsupportedModule' --module-path "$mods/old/old/Old.class"
refuse_build 3 no-module-name "$mods/app.jar" 'unsupported input: ClassPathUnsupported (an empty name)' --module-path "$mods/jars:"
cd "$root"
echo "fixtures: ok: modules, their resources and names"

# Publishing the output fails after linking. This is a filesystem error.
mkdir -p "$neg/occupied/inside"
expect_failure 1 build "$first_jar" -o "$neg/occupied"
[ -d "$neg/occupied/inside" ] || fail "build removed a directory at the output path"
[ -z "$(find "$neg" -maxdepth 1 -name 'occupied.zjar-*')" ] || fail "build left its scratch directory"

# The JAR itself is no output, whatever path leads to it.
cp "$first_jar" "$neg/input.jar"
ln -sf input.jar "$neg/link.jar"
for pair in input.jar:input.jar input.jar:link.jar link.jar:input.jar link.jar:link.jar input.jar:../negative/./input.jar; do
    expect_failure 1 build "$neg/${pair%:*}" -o "$neg/${pair#*:}"
    grep -qF 'I/O error: the output would replace this input' "$neg/stderr" || fail "$pair: $(cat "$neg/stderr")"
done
[ -L "$neg/link.jar" ] && cmp "$first_jar" "$neg/input.jar" || fail "build changed its input"

# Nor is any other file that the build reads.
cp "$first_jar" "$neg/other.jar"
echo '# nothing' >"$neg/ownership.txt"
printf 'Main-Class: com.example.Main\nClass-Path: other.jar\n' >"$neg/manifest.txt"
jar --create --file "$neg/names-other.jar" --date "$jar_date" --manifest "$neg/manifest.txt" -C "$first_dir/classes" .
keep() {
    kept=$1
    shift
    before=$(cksum <"$kept")
    expect_failure 1 build "$@" -o "$kept"
    grep -qF "$kept: I/O error: the output would replace this input" "$neg/stderr" || fail "$kept: $(cat "$neg/stderr")"
    [ "$(cksum <"$kept")" = "$before" ] || fail "build changed $kept"
}
keep "$neg/ownership.txt" "$first_jar" --ownership "$neg/ownership.txt"
keep "$neg/ownership.txt" "$first_jar" --reflect "$neg/ownership.txt"
keep "$neg/other.jar" "$first_jar" --class-path "$neg/no-line-end.jar:$neg/other.jar"
keep "$neg/other.jar" "$neg/names-other.jar"
keep "$mods/jars/lib.jar" "$mods/app.jar" --module-path "$mods/jars"
echo "fixtures: ok: negative builds leave no output"
echo "fixtures: $passed passed"
