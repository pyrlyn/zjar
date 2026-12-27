#!/bin/sh
# Measures the programs in benchmarks/ with the reference JVM and as built by
# `zjar build` at both levels, and prints a table. It fails if a result differs
# from the JVM's. Run it on a computer that does nothing else
# (docs/Benchmarks.md).
set -eu

root=$(cd "$(dirname "$0")/.." && pwd -P)
out="$root/build/benchmarks"
zjar="$root/zig-out/bin/zjar"
rm -rf "$out"
mkdir -p "$out/classes"
javac --release 17 -d "$out/classes" "$root/benchmarks/src/com/example/Main.java"
jar --create --file "$out/bench.jar" --main-class com.example.Main -C "$out/classes" .
cd "$out"

# Prints the seconds and the peak memory of a command, in bytes.
used() {
    /usr/bin/time -l "$@" 2>&1 >/dev/null | awk '/ real / { s = $1 } /maximum resident/ { m = $1 } END { print s, m }'
}
# Of 20 runs that measure nothing, in milliseconds.
start_of() {
    perl -MTime::HiRes=time -e '$n = 20; $t = time; system(@ARGV) == 0 or exit 1 for 1 .. $n; printf "%.1f\n", (time - $t) * 1000 / $n' "$@" none
}

echo "$(sysctl -n machdep.cpu.brand_string), macOS $(sw_vers -productVersion), $(java -version 2>&1 | sed -n 's/^OpenJDK Runtime.*(build \(.*\))$/Java \1/p'), Zig $(zig version)"
java -jar bench.jar >java.out 2>java.times
levels="none speed"
for level in $levels; do
    # shellcheck disable=SC2046 # two words
    set -- $(used "$zjar" build bench.jar -o "$level" --opt "$level")
    echo "zjar build --opt $level: $1 s, $(wc -c <"$level" | tr -d ' ') bytes"
    "./$level" >"$level.out" 2>"$level.times"
    cmp java.out "$level.out" || { echo "bench: FAIL: --opt $level gives other results than Java" >&2; exit 1; }
done
echo
echo "| Program | Java, ms | \`--opt none\`, ms | \`--opt speed\`, ms | speed / Java |"
echo "| --- | ---: | ---: | ---: | ---: |"
paste java.times none.times speed.times |
    awk '{ printf "| `%s` | %.1f | %.1f | %.1f | %.1f |\n", $1, $2 / 1000, $4 / 1000, $6 / 1000, $6 / $2 }'
echo "| start | $(start_of java -jar bench.jar) | $(start_of ./none) | $(start_of ./speed) | |"
# shellcheck disable=SC2046 # two words each
set -- $(used java -jar bench.jar) $(used ./none) $(used ./speed)
echo "| peak memory, MB | $(($2 / 1000000)) | $(($4 / 1000000)) | $(($6 / 1000000)) | |"
