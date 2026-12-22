# Join seeded results and interpreter hits. Expand the single wide prefix
# from docs/support.md into the supported javap mnemonics.
NR == FNR {
    if ($0 ~ /^\| `0x/) {
        split($0, fields, "`")
        if (fields[4] == "wide") {
            split("iload_w istore_w lload_w lstore_w fload_w fstore_w dload_w dstore_w aload_w astore_w iinc_w", forms, " ")
            for (i in forms) required[forms[i]] = 1
        } else required[fields[4]] = 1
    }
    next
}
$2 ~ /^instruction=/ {
    sub(/^instruction=/, "", $2)
    seen[$2] = 1
}
END {
    for (op in required) {
        if (!(op in seen)) {
            print "missing execution coverage for " op > "/dev/stderr"
            failed = 1
        }
        count++
    }
    if (failed || !count) exit 1
    print "fixtures: ok: " count " supported instruction forms covered"
}
