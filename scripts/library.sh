#!/bin/sh
# Compiles the Java sources of the library in library/ to src/library.jar, which `zig build` puts
# into zjar. With --check, fails when the committed JAR is not exactly what the sources produce.
# The pinned Java of mise.toml gives the same bytes on every computer. Both compare the classes
# with those of that Java (LibraryApi.java).
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
jar="$root/src/library.jar"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

cd "$root"
java scripts/PatternTables.java >"$work/GroupTable.java"
cmp "$work/GroupTable.java" library/sun/text/GroupTable.java || {
    echo "library: library/sun/text/GroupTable.java is not what scripts/PatternTables.java prints" >&2
    exit 1
}
java scripts/CharacterNames.java >"$work/NameTable.java"
cmp "$work/NameTable.java" library/sun/text/NameTable.java || {
    echo "library: library/sun/text/NameTable.java is not what scripts/CharacterNames.java prints" >&2
    exit 1
}
java scripts/CharsetNames.java >"$work/CharsetList.java"
cmp "$work/CharsetList.java" library/java/nio/charset/CharsetList.java || {
    echo "library: library/java/nio/charset/CharsetList.java is not what scripts/CharsetNames.java prints" >&2
    exit 1
}
java scripts/CharsetTables.java >"$work/CharsetTables.java"
cmp "$work/CharsetTables.java" library/java/nio/charset/CharsetTables.java || {
    echo "library: library/java/nio/charset/CharsetTables.java is not what scripts/CharsetTables.java prints" >&2
    exit 1
}
java scripts/NormalizerTable.java >"$work/NormalizerTable.java"
cmp "$work/NormalizerTable.java" library/java/text/NormalizerTable.java || {
    echo "library: library/java/text/NormalizerTable.java is not what scripts/NormalizerTable.java prints" >&2
    exit 1
}
java scripts/CollationTable.java >"$work/CollationTable.java"
cmp "$work/CollationTable.java" library/java/text/CollationTable.java || {
    echo "library: library/java/text/CollationTable.java is not what scripts/CollationTable.java prints" >&2
    exit 1
}
java scripts/BreakTable.java >"$work/BreakTable.java"
cmp "$work/BreakTable.java" library/sun/text/BreakTable.java || {
    echo "library: library/sun/text/BreakTable.java is not what scripts/BreakTable.java prints" >&2
    exit 1
}
java scripts/LanguageEquivalents.java >"$work/LanguageEquivalents.java"
cmp "$work/LanguageEquivalents.java" library/java/util/LanguageEquivalents.java || {
    echo "library: library/java/util/LanguageEquivalents.java is not what scripts/LanguageEquivalents.java prints" >&2
    exit 1
}
java scripts/ZoneTable.java >"$work/ZoneTable.java"
cmp "$work/ZoneTable.java" library/java/time/zone/ZoneTable.java || {
    echo "library: library/java/time/zone/ZoneTable.java is not what scripts/ZoneTable.java prints" >&2
    exit 1
}
java scripts/ZoneNames.java >"$work/ZoneNames.java"
cmp "$work/ZoneNames.java" library/sun/util/resources/ZoneNames.java || {
    echo "library: library/sun/util/resources/ZoneNames.java is not what scripts/ZoneNames.java prints" >&2
    exit 1
}
java scripts/Currencies.java >"$work/Currencies.java"
cmp "$work/Currencies.java" library/sun/util/resources/Currencies.java || {
    echo "library: library/sun/util/resources/Currencies.java is not what scripts/Currencies.java prints" >&2
    exit 1
}
java scripts/LocaleTable.java >"$work/LocaleTable.java"
cmp "$work/LocaleTable.java" library/sun/util/resources/LocaleTable.java || {
    echo "library: library/sun/util/resources/LocaleTable.java is not what scripts/LocaleTable.java prints" >&2
    exit 1
}
java scripts/CompactTable.java >"$work/CompactTable.java"
cmp "$work/CompactTable.java" library/sun/util/resources/CompactTable.java || {
    echo "library: library/sun/util/resources/CompactTable.java is not what scripts/CompactTable.java prints" >&2
    exit 1
}
java scripts/SerialForms.java >"$work/serial.txt"
cmp "$work/serial.txt" src/serial.txt || {
    echo "library: src/serial.txt is not what scripts/SerialForms.java prints" >&2
    exit 1
}
mkdir "$work/nio"
java scripts/Buffers.java "$work/nio"
for made in "$work"/nio/*; do
    cmp "$made" "library/java/nio/${made##*/}" || {
        echo "library: library/java/nio/${made##*/} is not what scripts/Buffers.java writes" >&2
        exit 1
    }
done
find library -name '*.java' | LC_ALL=C sort >"$work/sources"
# The names of variables are in the messages of a NullPointerException. All of it is compiled as one
# module, also what Java has in another one, as java.util.logging.
javac --release 17 -g -encoding UTF-8 -Xlint:all -Werror --limit-modules java.base --patch-module java.base=library -d "$work/classes" "@$work/sources"
cd "$work/classes"
# These are in src/arrays.zig, src/streams.zig and src/library.zig.
rm 'java/lang/invoke/VarHandle$VarHandleDesc.class' java/util/Arrays.class java/lang/Character.class java/lang/Resources.class java/lang/System.class
find . -name '*.class' | sed 's|^\./||' | LC_ALL=C sort >"$work/names"
jar --create --file "$work/library.jar" --no-manifest --no-compress --date 1980-01-01T00:00:02Z "@$work/names"
java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED "$root/scripts/LibraryApi.java" "$work/library.jar" "$root/src/signatures.txt"

if [ "${1:-}" = "--check" ]; then
    cmp "$work/library.jar" "$jar" || {
        echo "library: src/library.jar is out of date; run: mise run library:gen" >&2
        exit 1
    }
else
    cp "$work/library.jar" "$jar"
fi
