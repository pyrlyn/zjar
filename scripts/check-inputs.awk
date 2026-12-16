# Compare the disassembled run calls with an independent operand inventory.
# Never do arithmetic on long operands. Prefix keys to keep adjacent values
# above 2^53 distinct even in an awk with floating-point numbers.
BEGIN {
    wide = (name ~ /^long-/)
    type = wide ? "long" : "int"
    width = wide ? 64 : 32
    split("-2147483648 -65 -64 -33 -32 -1 0 1 31 32 33 63 64 65 2147483647", edges, " ")
    for (i in edges) counts[edges[i]] = 1
}
NR == FNR {
    if ($1 != type) next
    x = "v" $2
    y = "v" $3
    values[x] = values[y] = 1
    counts[$4] = 1
    pairs[x,y] = shifts[x,$4] = 1
    fixed++
    next
}
{
    x = "v" $1
    y = "v" $2
    seenPair[x,y] = seenShift[x,$3] = seenCount[$3] = 1
}

function missing(reason) {
    print "method=main instruction=invokestatic missing " type " " reason > "/dev/stderr"
    exit 1
}

END {
    if (fixed != (wide ? 32 : 29)) missing("boundary definitions")
    if (extended) {
        for (i = 0; i < width; i++) counts[i] = 1
        for (x in values) {
            for (y in values) pairs[x,y] = 1
            for (n in counts) shifts[x,n] = 1
        }
    }
    for (key in pairs) {
        if (key in seenPair) continue
        split(key, p, SUBSEP)
        missing("pair x=" substr(p[1], 2) " y=" substr(p[2], 2))
    }
    for (key in shifts) {
        if (key in seenShift) continue
        split(key, p, SUBSEP)
        missing("shift x=" substr(p[1], 2) " n=" p[2])
    }
    for (n in counts) if (!(n in seenCount)) missing("shift count n=" n)
}
