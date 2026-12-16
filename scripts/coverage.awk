# Read docs/support.md (checked against src/opcode.zig by zig build test),
# then javap -p -s -c of the generated JAR. Emit one label per printed result.
BEGIN {
    wide = (name ~ /^long-/)
    params = wide ? "(JJI)" : "(III)"
    main = "main:([Ljava/lang/String;)V"
    run = "run:" params "V"
    mix = "mix:" params (wide ? "J" : "I")
    required[mix] = (name ~ /-dense$/ ? "tableswitch" : "lookupswitch")
    if (!wide) required["op_iinc_w:(III)I"] = "iinc_w"
}

NR == FNR {
    # Arithmetic through integer comparisons, including the conversions.
    split($0, col, "`")
    op = col[4]
    if ($0 ~ /^\| `0x/ && col[2] >= "0x60" && col[2] <= "0xa4" &&
        substr(op, 1, 1) == (wide ? "l" : "i")) {
        result = (op == "i2l" || (wide && op != "l2i" && op != "lcmp")) ? "J" : "I"
        required["op_" op ":" params result] = op
    }
    next
}

/^  [^ ]/ {
    split($0, header, "(")
    fields = split(header[1], words, " ")
    method = words[fields]
    next
}
$1 == "descriptor:" { method = method ":" $2; next }

function reject(target, opcode, reason) {
    print "method=" target " instruction=" opcode " " reason > "/dev/stderr"
    failed = 1
    exit 1
}

$1 ~ /^[0-9]+:$/ {
    op = $2
    if (method in required) {
        # Require the first operation after loading parameters. A later
        # occurrence in a conditional arm cannot satisfy this check.
        if (!(method in first) && op !~ /^[il]load(_[0-3])?$/) first[method] = op
    }
    if (method != main && method != run) next
    # Both drivers must be straight-line code all the way to their return.
    if (returned[method] || op ~ /^(if|goto|jsr|ret$|athrow|tableswitch|lookupswitch)/)
        reject(method, op, "unexpected control flow")
    if (pending && op != "invokevirtual")
        reject(pending, required[pending], "result must be printed directly")
    if (op == "return") returned[method] = 1
    if (op == "invokestatic") {
        if (method == main) {
            if ($NF != run) reject(run, "invokestatic", "unexpected call from main")
            calls++
        } else {
            if (!($NF in required)) reject(run, "invokestatic", "unexpected call " $NF)
            pending = $NF
        }
    } else if (method == run && op == "invokevirtual") {
        if (!pending || $NF !~ /^java\/io\/PrintStream[.]println:\([IJ]\)V$/)
            reject(run, op, "expected one println per probe")
        printed[pending]++
        labels[++n] = "method=" pending " instruction=" required[pending]
        pending = ""
    }
}

END {
    if (failed) exit 1
    if (!calls || !returned[main]) reject(main, "invokestatic", "missing call to " run)
    if (!returned[run] || pending) reject(run, "return", "incomplete driver")
    for (m in required) {
        if (printed[m] != 1) reject(m, required[m], "expected one call from " run)
        if (first[m] != required[m]) reject(m, required[m], "first operation was " first[m])
    }
    for (i = 1; i <= calls; i++)
        for (j = 1; j <= n; j++) print labels[j], "input=" i
}
