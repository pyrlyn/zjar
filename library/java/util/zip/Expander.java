package java.util.zip;

/** Reads what RFC 1950 and RFC 1951 describe. It takes a byte only when it cannot go on without it, so what follows the data stays there. */
final class Expander {
    private static final int HEAD = 0, DICTIONARY = 1, BLOCK = 2, STORED = 3, COPY = 4, COUNTS = 5, ORDERED = 6, CODES = 7, SYMBOL = 8, LENGTH = 9, DISTANCE = 10,
        FAR = 11, MATCH = 12, LITERAL = 13, CHECK = 14, DONE = 15, BAD = 16, NAMED = 17;
    /** Codes up to this many bits are looked up at once. */
    private static final int QUICK = 10;

    private final boolean raw;
    private int step;
    private String wrong;
    private boolean last;
    int check;

    private byte[] input;
    private int at, end;
    private int held, count;

    private byte[] window;
    /** Where the next byte goes in the window, and how many there are. */
    private int next, kept;

    private final byte[] lengths = new byte[320];
    private int literals, distances, ordered, have, symbol, length, distance;
    private Code literalCode, distanceCode;
    private static Code fixedLiterals, fixedDistances;

    Expander(boolean raw) {
        this.raw = raw;
        step = raw ? BLOCK : HEAD;
        check = raw ? 0 : 1;
    }

    /** What the bits of a code mean. */
    private static final class Code {
        final char[] quick = new char[1 << QUICK];
        private final char[] counts = new char[16];
        private final char[] symbols;
        /** The bits after which a code that means nothing is known to do so. */
        private final int longest;
        /** Whether there are too few codes, or too many. */
        final boolean broken;

        Code(byte[] lengths, int from, int size, boolean ofLengths) {
            symbols = new char[size];
            int longest = 0;
            for (int i = 0; i < size; i++) {
                int length = lengths[from + i];
                counts[length]++;
                longest = Math.max(longest, length);
            }
            counts[0] = 0;
            int left = 1;
            boolean broken = false;
            char[] starts = new char[16];
            for (int i = 1; i < 16; i++) {
                left = left * 2 - counts[i];
                if (left < 0) {
                    broken = true;
                    left = 0;
                }
                if (i < 15) starts[i + 1] = (char) (starts[i] + counts[i]);
            }
            this.longest = Math.max(longest, 1);
            this.broken = broken || left > 0 && longest > 0 && (ofLengths || longest > 1);
            if (this.broken) return;
            for (int i = 0; i < size; i++) if (lengths[from + i] != 0) symbols[starts[lengths[from + i]]++] = (char) i;
            int code = 0;
            for (int length = 1, i = 0; length <= QUICK; length++) {
                for (int k = counts[length]; k > 0; k--) {
                    int entry = symbols[i++] << 4 | length;
                    for (int bits = Integer.reverse(code) >>> 32 - length; bits < 1 << QUICK; bits += 1 << length) quick[bits] = (char) entry;
                    code++;
                }
                code <<= 1;
            }
        }

        /** Of a code that is not in the table: the symbol and the bits, 0 if there are too few bits, or a number below 0 if there is no such code. */
        int find(int held, int count) {
            int code = 0, first = 0, index = 0;
            for (int length = 1; length <= longest; length++) {
                if (length > count) return 0;
                code |= held & 1;
                held >>>= 1;
                int here = counts[length];
                if (code - here < first) return symbols[index + code - first] << 4 | length;
                index += here;
                first = first + here << 1;
                code <<= 1;
            }
            return -longest;
        }
    }

    boolean done() {
        return step == DONE;
    }

    boolean needsDictionary() {
        return step == DICTIONARY;
    }

    /** What is wrong with the data, or null. */
    String wrong() {
        return wrong;
    }

    /** Where in the input the next byte to read stands. */
    int position() {
        return at;
    }

    /** Whether this dictionary could be taken. */
    boolean dictionary(byte[] bytes, int off, int len) {
        if (!raw && (step != DICTIONARY || Adler32.add(1, bytes, off, len) != check)) return false;
        keep(bytes, off, len);
        if (!raw) {
            check = 1;
            step = BLOCK;
        }
        return true;
    }

    private void keep(byte[] bytes, int off, int len) {
        if (window == null) window = new byte[32768];
        if (len > 32768) {
            off += len - 32768;
            len = 32768;
        }
        int part = Math.min(len, 32768 - next);
        System.arraycopy(bytes, off, window, next, part);
        System.arraycopy(bytes, off + part, window, 0, len - part);
        next = next + len & 32767;
        kept = Math.min(32768, kept + len);
    }

    /** Whether there are this many bits now. */
    private boolean need(int bits) {
        while (count < bits) {
            if (at == end) return false;
            held |= (input[at++] & 255) << count;
            count += 8;
        }
        return true;
    }

    private int take(int bits) {
        int value = held & (1 << bits) - 1;
        held >>>= bits;
        count -= bits;
        return value;
    }

    private void fail(String message) {
        wrong = message;
        step = BAD;
    }

    /** The next symbol, -1 if more bytes are needed, or -2 if there is no such code. */
    private int decode(Code code) {
        while (true) {
            int entry = code.quick[held & (1 << QUICK) - 1];
            if (entry == 0) entry = code.find(held, count);
            int bits = entry & 15;
            if (entry < 0) {
                take(-entry);
                return -2;
            }
            if (entry != 0 && bits <= count) {
                take(bits);
                return entry >> 4;
            }
            if (at == end) return -1;
            held |= (input[at++] & 255) << count;
            count += 8;
        }
    }

    /** Reads this input and writes what it says. Returns the number of bytes that were written. */
    int run(byte[] input, int from, int end, byte[] output, int off, int len) {
        this.input = input;
        this.at = from;
        this.end = end;
        int to = off, stop = off + len;
        steps:
        while (true) {
            switch (step) {
                case HEAD:
                    if (!need(16)) break steps;
                    if (((held & 255) << 8 | held >> 8) % 31 != 0) fail("incorrect header check");
                    else if ((held & 15) != 8) fail("unknown compression method");
                    else if ((held >> 4 & 15) > 7) fail("invalid window size");
                    else step = (held & 0x2000) != 0 ? NAMED : BLOCK;
                    if (step != BAD) take(16);
                    break;
                case NAMED:
                    if (!need(32)) break steps;
                    check = Integer.reverseBytes(held);
                    held = count = 0;
                    step = DICTIONARY;
                    break steps;
                case BLOCK:
                    if (last) {
                        take(count & 7);
                        step = CHECK;
                        break;
                    }
                    if (!need(3)) break steps;
                    last = take(1) != 0;
                    int kind = take(2);
                    if (kind == 0) {
                        take(count & 7);
                        step = STORED;
                    } else if (kind == 1) {
                        if (fixedLiterals == null) {
                            fixedDistances = new Code(Codes.FIXED, 288, 32, false);
                            fixedLiterals = new Code(Codes.FIXED, 0, 288, false);
                        }
                        literalCode = fixedLiterals;
                        distanceCode = fixedDistances;
                        step = SYMBOL;
                    } else if (kind == 2) {
                        step = COUNTS;
                    } else {
                        fail("invalid block type");
                    }
                    break;
                case STORED:
                    if (!need(32)) break steps;
                    if ((held & 0xFFFF) != (held >>> 16 ^ 0xFFFF)) {
                        fail("invalid stored block lengths");
                        break;
                    }
                    length = held & 0xFFFF;
                    held = count = 0;
                    step = COPY;
                    break;
                case COPY:
                    if (length == 0) {
                        step = BLOCK;
                        break;
                    }
                    int part = Math.min(length, Math.min(end - at, stop - to));
                    if (part == 0) break steps;
                    System.arraycopy(input, at, output, to, part);
                    at += part;
                    to += part;
                    length -= part;
                    break;
                case COUNTS:
                    if (!need(14)) break steps;
                    literals = take(5) + 257;
                    distances = take(5) + 1;
                    ordered = take(4) + 4;
                    have = 0;
                    if (literals > 286 || distances > 30) {
                        fail("too many length or distance symbols");
                        break;
                    }
                    for (int i = 0; i < 19; i++) lengths[i] = 0;
                    step = ORDERED;
                    break;
                case ORDERED:
                    while (have < ordered) {
                        if (!need(3)) break steps;
                        lengths[Codes.ORDER[have++]] = (byte) take(3);
                    }
                    literalCode = new Code(lengths, 0, 19, true);
                    if (literalCode.broken) {
                        fail("invalid code lengths set");
                        break;
                    }
                    have = 0;
                    symbol = -1;
                    step = CODES;
                    break;
                case CODES:
                    if (!lengths()) break steps;
                    if (step == BAD) break;
                    if (lengths[256] == 0) {
                        fail("invalid code -- missing end-of-block");
                        break;
                    }
                    literalCode = new Code(lengths, 0, literals, false);
                    if (literalCode.broken) {
                        fail("invalid literal/lengths set");
                        break;
                    }
                    distanceCode = new Code(lengths, literals, distances, false);
                    if (distanceCode.broken) {
                        fail("invalid distances set");
                        break;
                    }
                    step = SYMBOL;
                    break;
                case SYMBOL:
                    Code code = literalCode;
                    int symbol = decode(code);
                    while (symbol >= 0 && symbol < 256 && to < stop) {
                        output[to++] = (byte) symbol;
                        symbol = decode(code);
                    }
                    if (symbol == -1) break steps;
                    this.symbol = symbol;
                    if (symbol >= 0 && symbol < 256) step = LITERAL;
                    else if (symbol == 256) step = BLOCK;
                    else if (symbol < 0 || symbol > 285) fail("invalid literal/length code");
                    else step = LENGTH;
                    break;
                case LITERAL:
                    if (to == stop) break steps;
                    output[to++] = (byte) this.symbol;
                    step = SYMBOL;
                    break;
                case LENGTH:
                    int longer = Codes.LENGTH_BITS[this.symbol - 257];
                    if (!need(longer)) break steps;
                    length = Codes.LENGTHS[this.symbol - 257] + take(longer);
                    step = DISTANCE;
                    break;
                case DISTANCE:
                    int found = decode(distanceCode);
                    if (found == -1) break steps;
                    this.symbol = found;
                    if (found < 0 || found > 29) fail("invalid distance code");
                    else step = FAR;
                    break;
                case FAR:
                    int farther = Codes.DISTANCE_BITS[this.symbol];
                    if (!need(farther)) break steps;
                    distance = Codes.DISTANCES[this.symbol] + take(farther);
                    step = MATCH;
                    break;
                case MATCH:
                    if (to == stop) break steps;
                    if (distance > kept + (to - off)) {
                        fail("invalid distance too far back");
                        break;
                    }
                    int copied = Math.min(length, stop - to), back = distance - (to - off);
                    length -= copied;
                    for (; back > 0 && copied > 0; copied--) output[to++] = window[next - back-- & 32767];
                    for (int behind = to - distance; copied > 0; copied--) output[to++] = output[behind++];
                    if (length == 0) step = SYMBOL;
                    break;
                case CHECK:
                    if (!raw) {
                        if (!need(32)) break steps;
                        check = Adler32.add(check, output, off, to - off);
                        keep(output, off, to - off);
                        off = to;
                        if (Integer.reverseBytes(held) != check) {
                            fail("incorrect data check");
                            break;
                        }
                        held = count = 0;
                    }
                    step = DONE;
                    break;
                default:
                    break steps;
            }
        }
        int written = len - (stop - to);
        if (!raw) check = Adler32.add(check, output, off, to - off);
        if (to > off && step != DONE) keep(output, off, to - off);
        this.input = null;
        return written;
    }

    /** The lengths of both codes, which are written with a code of their own. Returns whether there was input enough. */
    private boolean lengths() {
        while (have < literals + distances) {
            if (symbol < 0) {
                symbol = decode(literalCode);
                if (symbol == -1) return false;
                // Without any code each bit stands for a length of 0.
                if (symbol == -2) symbol = 0;
            }
            if (symbol < 16) {
                lengths[have++] = (byte) symbol;
                symbol = -1;
                continue;
            }
            int bits = symbol == 16 ? 2 : symbol == 17 ? 3 : 7;
            if (!need(bits)) return false;
            if (symbol == 16 && have == 0) {
                fail("invalid bit length repeat");
                return true;
            }
            byte length = symbol == 16 ? lengths[have - 1] : 0;
            int times = take(bits) + (symbol == 18 ? 11 : 3);
            if (have + times > literals + distances) {
                fail("invalid bit length repeat");
                return true;
            }
            while (times-- > 0) lengths[have++] = length;
            symbol = -1;
        }
        return true;
    }
}
