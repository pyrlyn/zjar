# Read docs/support.md (checked against src/opcode.zig by zig build test),
# then javap -p -s -c of the generated JAR. Emit one label per printed result.
BEGIN {
    wide = (name ~ /^long-/)
    xy = wide ? " lload_0 lload_2" : " iload_0 iload_1"
    shift = wide ? " iload_4" : " iload_2"
    xshift = (wide ? " lload_0" : " iload_0") shift
    # Division probes get y, or 1 where y is 0: y + (((y | -y) >>> 31) ^ 1),
    # with 63 for long (Generate.java). fixtures/throws covers zero divisors.
    nonzero = xy (wide ? " lload_2 lload_2 lneg lor bipush_63 lushr lconst_1 lxor ladd" \
        : " iload_1 iload_1 ineg ior bipush_31 iushr iconst_1 ixor iadd")
    params = wide ? "(JJI)" : "(III)"
    main = "main:([Ljava/lang/String;)V"
    run = "run:" params "V"
    mix = "mix:" params (wide ? "J" : "I")
    required[mix] = (name ~ /-dense$/ ? "tableswitch" : "lookupswitch")
    if (!wide) required["op_iinc_w:(III)I"] = "iinc_w"
}

NR == FNR {
    # Arithmetic through integer comparisons, including the conversions.
    # The programs have no double or float; fixtures/doubles and
    # fixtures/floats cover the conversions to them.
    split($0, col, "`")
    op = col[4]
    if ($0 ~ /^\| `0x/ && col[2] >= "0x60" && col[2] <= "0xa4" &&
        substr(op, 1, 1) == (wide ? "l" : "i") && op !~ /2[df]$/) {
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
    # Normalize the explicit slot in iload 4 to the same form as iload_2.
    load = (op == "iload" || op == "bipush" ? op "_" $3 : op)
    if ((method in required) && !(method in first)) {
        if (op ~ /^[il]load(_[0-3])?$/) loads[method] = loads[method] " " load
        else first[method] = op
    }
    # Every printed helper must receive the same x, y, n that main supplied.
    if (method == run && op !~ /^(invokestatic|invokevirtual|return)$/)
        forwarded = forwarded " " load
    if (method != main && method != run) next
    # Both drivers must be straight-line code all the way to their return.
    if (returned[method] || op ~ /^(if|goto|jsr|ret$|athrow|tableswitch|lookupswitch)/)
        reject(method, op, "unexpected control flow")
    if (pending && op != "invokevirtual")
        reject(pending, required[pending], "result must be printed directly")
    # main pushes three literal arguments per call. Keep decimal text intact
    # for ldc2_w, including Long.MIN_VALUE.
    if (method == main && op != "invokestatic" && op != "return") {
        if (op == "iconst_m1") value = "-1"
        else if (op ~ /^[il]const_[0-5]$/) value = substr(op, 8)
        else if (op == "bipush" || op == "sipush") value = $3
        else if (op ~ /^ldc(_w|2_w)?$/) {
            value = $NF
            sub(/l$/, "", value)
        } else reject(main, op, "expected a constant argument")
        if (value !~ /^-?[0-9]+$/) reject(main, op, "bad constant " value)
        args[++argc] = value
    }
    if (op == "return") returned[method] = 1
    if (op == "invokestatic") {
        if (method == main) {
            if ($NF != run) reject(run, "invokestatic", "unexpected call from main")
            if (argc != 3) reject(main, op, "expected three arguments")
            print args[1], args[2], args[3] > inputs
            argc = 0
            calls++
        } else {
            if (!($NF in required)) reject(run, "invokestatic", "unexpected call " $NF)
            y = (required[$NF] ~ /^[il](div|rem)$/ ? nonzero : xy)
            if (forwarded != (" getstatic" y shift)) reject(run, op, "wrong arguments to " $NF)
            forwarded = ""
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
        op = required[m]
        if (first[m] != op) reject(m, op, "first operation was " first[m])
        if (op ~ /^([il](add|sub|mul|div|rem|and|or|xor)|lcmp|if_icmp)/ && loads[m] != xy)
            reject(m, op, "expected x,y operands")
        if (op ~ /^[il](shl|shr|ushr)$/ && loads[m] != xshift)
            reject(m, op, "expected x,shift operands")
    }
    for (i = 1; i <= calls; i++)
        for (j = 1; j <= n; j++) print labels[j], "input=" i
}
