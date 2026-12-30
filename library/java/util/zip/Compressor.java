package java.util.zip;

/**
 * Writes what RFC 1950 and RFC 1951 describe. There are many ways to compress the same bytes. This class looks for matches, ends the blocks and
 * chooses the codes as zlib does, the library that Java uses, so the result is the same to the byte.
 */
final class Compressor {
    static final int NONE = 0, SYNC = 2, FULL = 3, FINISH = 4, BLOCK = 5;
    private static final int SIZE = 32768, MASK = SIZE - 1;
    /** A match has 3 to 258 bytes. With so many bytes ahead there is a whole match and the start of the next one. */
    private static final int LEAST = 3, MOST = 258, AHEAD = MOST + LEAST + 1, FARTHEST = SIZE - AHEAD;
    /** A match of 3 bytes that is farther away than this costs more than the 3 bytes. */
    private static final int TOO_FAR = 4096;
    /** A block ends after so many symbols. */
    private static final int SYMBOLS = 16383;
    /** Of each level: with a match this good look less, with one this long do not look for a better one, stop at one this long, and how many places to look at. */
    private static final int[] GOOD = {0, 4, 4, 4, 4, 8, 8, 8, 32, 32};
    private static final int[] LAZY = {0, 4, 5, 6, 4, 16, 16, 32, 128, 258};
    private static final int[] NICE = {0, 8, 16, 32, 16, 32, 128, 128, 258, 258};
    private static final int[] CHAIN = {0, 4, 8, 32, 16, 32, 128, 256, 1024, 4096};
    /** What a run came to. */
    private static final int MORE = 0, DONE = 1, ENDING = 2, ENDED = 3;

    private final boolean raw;
    private int level, strategy;
    private boolean begun, ending, trailed;
    /** What was asked for last, or -1 if the output was full, or -2 at first. */
    private int asked = -2;
    int check = 1;

    private byte[] input;
    private int at, end;
    private byte[] output;
    private int to, stop;
    /** Bytes that are ready and had no room yet. */
    private byte[] ready = new byte[1024];
    private int first, size;
    private long held;
    private int count;

    private final byte[] window = new byte[2 * SIZE];
    /** The last place where 3 bytes with this hash stand, and of each place the one before it with the same hash. 0 is no place. */
    private final char[] heads = new char[SIZE], before = new char[SIZE];
    private int now, ahead, begin, missing;
    private int length = LEAST - 1, match;
    /** How long a match must at least be to be a better one. Levels 1 to 3 go on with what the others left here. */
    private int old = LEAST - 1;
    private boolean waiting;
    /** How often level 0 has dropped half of the window, up to 2. */
    private int slides;

    private final char[] distances = new char[SYMBOLS];
    private final byte[] symbols = new byte[SYMBOLS];
    private int used;
    private final Tree literals = new Tree(286, 257, Codes.LENGTH_BITS, 15, Codes.FIXED), places = new Tree(30, 0, Codes.DISTANCE_BITS, 15, FIVES),
        lengths = new Tree(19, 16, new byte[] {2, 3, 7}, 7, null);

    /** The lengths of the fixed codes for the distances. */
    private static final byte[] FIVES = new byte[30];
    private static final char[] FIXED_CODES = new char[288];
    private static final byte[] LENGTH_CODES = new byte[256], DISTANCE_CODES = new byte[512];

    static {
        codes(Codes.FIXED, 288, FIXED_CODES);
        for (int i = 0; i < 29; i++) {
            for (int length = Codes.LENGTHS[i], k = 1 << Codes.LENGTH_BITS[i]; k > 0 && length <= MOST; k--) LENGTH_CODES[length++ - 3] = (byte) i;
        }
        for (int i = 0; i < 30; i++) {
            FIVES[i] = 5;
            int distance = Codes.DISTANCES[i] - 1, count = 1 << Codes.DISTANCE_BITS[i];
            if (distance < 256) {
                while (count-- > 0) DISTANCE_CODES[distance++] = (byte) i;
            } else {
                for (; count > 0; count -= 128, distance += 128) DISTANCE_CODES[256 + (distance >> 7)] = (byte) i;
            }
        }
    }

    Compressor(boolean raw, int level, int strategy) {
        this.raw = raw;
        this.level = level < 0 ? 6 : level;
        this.strategy = strategy;
        literals.counts[256] = 1;
    }

    /** The codes of these lengths, each with its first bit last. */
    private static void codes(byte[] lengths, int size, char[] codes) {
        int[] counts = new int[16], next = new int[16];
        for (int i = 0; i < size; i++) counts[lengths[i]]++;
        counts[0] = 0;
        for (int i = 1; i < 16; i++) next[i] = next[i - 1] + counts[i - 1] << 1;
        for (int i = 0; i < size; i++) if (lengths[i] != 0) codes[i] = (char) (Integer.reverse(next[lengths[i]]++) >>> 32 - lengths[i]);
    }

    /** How often each symbol of an alphabet is used, and the code that is made from this. */
    private static final class Tree {
        final int symbols, extraFrom, most;
        final byte[] extra;
        final int[] counts;
        final byte[] lengths;
        final char[] codes;
        /** The lengths of the fixed codes, or null when there are none. */
        final byte[] fixedLengths;
        /** The bits of the block's symbols with these codes, and with the fixed ones. */
        int own, fixed;
        /** The last symbol that is used. */
        int last;

        Tree(int symbols, int extraFrom, byte[] extra, int most, byte[] fixedLengths) {
            this.symbols = symbols;
            this.extraFrom = extraFrom;
            this.extra = extra;
            this.most = most;
            this.fixedLengths = fixedLengths;
            counts = new int[2 * symbols + 1];
            lengths = new byte[2 * symbols + 1];
            codes = new char[symbols];
        }

        private int fixedLength(int symbol) {
            return fixedLengths == null ? 0 : fixedLengths[symbol];
        }

        private int[] heap;
        private int heaped;
        private byte[] depths;

        private boolean smaller(int a, int b) {
            return counts[a] < counts[b] || counts[a] == counts[b] && depths[a] <= depths[b];
        }

        private void sink(int place) {
            int node = heap[place];
            for (int child = 2 * place; child <= heaped; child *= 2) {
                if (child < heaped && smaller(heap[child + 1], heap[child])) child++;
                if (smaller(node, heap[child])) break;
                heap[place] = heap[child];
                place = child;
            }
            heap[place] = node;
        }

        /** Huffman's codes. Which of the best codes these are depends on the order in the heap. */
        void build() {
            heap = new int[2 * symbols + 1];
            depths = new byte[2 * symbols + 1];
            int[] parents = new int[2 * symbols + 1], order = new int[2 * symbols + 1];
            heaped = 0;
            last = -1;
            for (int i = 0; i < symbols; i++) {
                lengths[i] = 0;
                if (counts[i] != 0) heap[++heaped] = last = i;
            }
            // There are always two codes, so that each has a bit.
            while (heaped < 2) {
                int node = heap[++heaped] = last < 2 ? ++last : 0;
                counts[node] = 1;
                own--;
                fixed -= fixedLength(node);
            }
            for (int i = heaped / 2; i > 0; i--) sink(i);
            int node = symbols, placed = order.length;
            do {
                int one = heap[1];
                heap[1] = heap[heaped--];
                sink(1);
                int two = heap[1];
                order[--placed] = one;
                order[--placed] = two;
                counts[node] = counts[one] + counts[two];
                depths[node] = (byte) (Math.max(depths[one], depths[two]) + 1);
                parents[one] = parents[two] = node;
                heap[1] = node++;
                sink(1);
            } while (heaped > 1);
            order[--placed] = heap[1];
            measure(parents, order, placed);
            codes(lengths, last + 1, codes);
        }

        private void measure(int[] parents, int[] order, int root) {
            int[] sizes = new int[16];
            int over = 0;
            lengths[order[root]] = 0;
            for (int i = root + 1; i < order.length; i++) {
                int node = order[i], bits = lengths[parents[node]] + 1;
                if (bits > most) {
                    bits = most;
                    over++;
                }
                lengths[node] = (byte) bits;
                if (node > last) continue;
                sizes[bits]++;
                int more = extraOf(node);
                own += counts[node] * (bits + more);
                if (fixedLengths != null) fixed += counts[node] * (fixedLength(node) + more);
            }
            if (over == 0) return;
            for (; over > 0; over -= 2) {
                int bits = most - 1;
                while (sizes[bits] == 0) bits--;
                sizes[bits]--;
                sizes[bits + 1] += 2;
                sizes[most]--;
            }
            int from = order.length;
            for (int bits = most; bits > 0; bits--) {
                for (int left = sizes[bits]; left > 0; left--) {
                    int node = order[--from];
                    while (node > last) node = order[--from];
                    own += (bits - lengths[node]) * counts[node];
                    lengths[node] = (byte) bits;
                }
            }
        }

        private int extraOf(int symbol) {
            return symbol >= extraFrom ? extra[symbol - extraFrom] : 0;
        }

        void clear() {
            for (int i = 0; i < symbols; i++) counts[i] = 0;
            own = fixed = 0;
        }
    }

    // The output

    private void put(int value) {
        if (first + size == ready.length) {
            byte[] more = size * 2 > ready.length ? new byte[2 * ready.length] : ready;
            System.arraycopy(ready, first, more, 0, size);
            ready = more;
            first = 0;
        }
        ready[first + size++] = (byte) value;
    }

    private void bits(int value, int bits) {
        held |= (long) value << count;
        count += bits;
        while (count >= 8) {
            put((int) held);
            held >>>= 8;
            count -= 8;
        }
    }

    private void align() {
        if (count > 0) bits(0, 8 - count);
    }

    private void write() {
        int part = Math.min(size, stop - to);
        System.arraycopy(ready, first, output, to, part);
        to += part;
        size -= part;
        first = size == 0 ? 0 : first + part;
    }

    private boolean full() {
        return to == stop;
    }

    // The blocks

    private void headOfStored(int length, boolean last) {
        bits(last ? 1 : 0, 3);
        align();
        bits(length, 16);
        bits(~length & 0xFFFF, 16);
    }

    private void stored(int from, int length, boolean last) {
        headOfStored(length, last);
        for (int i = 0; i < length; i++) put(window[from + i]);
    }

    /** Counts a byte, or a match with its length less 3. Returns whether the block is full. */
    private boolean count(int distance, int symbol) {
        distances[used] = (char) distance;
        symbols[used++] = (byte) symbol;
        if (distance == 0) {
            literals.counts[symbol]++;
        } else {
            literals.counts[LENGTH_CODES[symbol] + 257]++;
            places.counts[placeOf(distance - 1)]++;
        }
        return used == SYMBOLS;
    }

    private static int placeOf(int distance) {
        return DISTANCE_CODES[distance < 256 ? distance : 256 + (distance >> 7)];
    }

    private void endBlock(boolean last) {
        int length = now - begin;
        literals.build();
        places.build();
        runs(literals, false);
        runs(places, false);
        lengths.build();
        int most = 18;
        while (most >= 3 && lengths.lengths[Codes.ORDER[most]] == 0) most--;
        int own = literals.own + places.own + lengths.own + 3 * (most + 1) + 14;
        int ownBytes = own + 10 >> 3, fixedBytes = literals.fixed + places.fixed + 10 >> 3;
        if (length + 4 <= Math.min(ownBytes, fixedBytes) && begin >= 0) {
            stored(begin, length, last);
        } else if (fixedBytes <= ownBytes) {
            bits(last ? 3 : 2, 3);
            symbols(FIXED_CODES, Codes.FIXED, null, null);
        } else {
            bits(last ? 5 : 4, 3);
            bits(literals.last - 256, 5);
            bits(places.last, 5);
            bits(most - 3, 4);
            for (int i = 0; i <= most; i++) bits(lengths.lengths[Codes.ORDER[i]], 3);
            runs(literals, true);
            runs(places, true);
            symbols(literals.codes, literals.lengths, places.codes, places.lengths);
        }
        clear();
        if (last) align();
        begin = now;
        write();
    }

    private void clear() {
        literals.clear();
        places.clear();
        lengths.clear();
        literals.counts[256] = 1;
        used = 0;
    }

    private void symbols(char[] codes, byte[] sizes, char[] farCodes, byte[] farSizes) {
        for (int i = 0; i < used; i++) {
            int symbol = symbols[i] & 255, distance = distances[i] - 1;
            if (distance < 0) {
                bits(codes[symbol], sizes[symbol]);
                continue;
            }
            int code = LENGTH_CODES[symbol];
            bits(codes[code + 257], sizes[code + 257]);
            bits(symbol + 3 - Codes.LENGTHS[code], Codes.LENGTH_BITS[code]);
            int place = placeOf(distance);
            if (farCodes == null) bits(Integer.reverse(place) >>> 27, 5);
            else bits(farCodes[place], farSizes[place]);
            bits(distance + 1 - Codes.DISTANCES[place], Codes.DISTANCE_BITS[place]);
        }
        bits(codes[256], sizes[256]);
    }

    /** Counts or writes the lengths of a code, with a symbol for the same length again. */
    private void runs(Tree tree, boolean write) {
        int previous = -1;
        for (int i = 0; i <= tree.last;) {
            int length = tree.lengths[i], times = 1;
            int most = length == 0 ? 138 : length != previous ? 7 : 6, least = length == 0 || length == previous ? 3 : 4;
            while (times < most && i + times <= tree.last && tree.lengths[i + times] == length) times++;
            i += times;
            if (times < least) {
                while (times-- > 0) run(length, 0, 0, write);
            } else if (length != 0) {
                if (length != previous) {
                    run(length, 0, 0, write);
                    times--;
                }
                run(16, times - 3, 2, write);
            } else if (times <= 10) {
                run(17, times - 3, 3, write);
            } else {
                run(18, times - 11, 7, write);
            }
            previous = length;
        }
    }

    private void run(int symbol, int more, int bits, boolean write) {
        if (write) {
            bits(lengths.codes[symbol], lengths.lengths[symbol]);
            bits(more, bits);
        } else {
            lengths.counts[symbol]++;
        }
    }

    // The window

    private void fill() {
        do {
            int room = window.length - ahead - now;
            if (now >= SIZE + FARTHEST) {
                System.arraycopy(window, SIZE, window, 0, SIZE);
                match -= SIZE;
                now -= SIZE;
                begin -= SIZE;
                missing = Math.min(missing, now);
                slideHashes();
                room += SIZE;
            }
            int part = Math.min(room, end - at);
            if (part == 0) return;
            System.arraycopy(input, at, window, now + ahead, part);
            if (!raw) check = Adler32.add(check, input, at, part);
            at += part;
            ahead += part;
            // The last places before a flush had no 3 bytes then.
            while (missing > 0 && ahead + missing >= LEAST) {
                insert(now - missing);
                missing--;
            }
        } while (ahead < AHEAD && at < end);
    }

    private void slideHashes() {
        for (int i = 0; i < SIZE; i++) {
            heads[i] = (char) Math.max(heads[i] - SIZE, 0);
            before[i] = (char) Math.max(before[i] - SIZE, 0);
        }
    }

    /** Notes the place of 3 bytes. Returns the last one with the same hash. */
    private int insert(int place) {
        int hash = ((window[place] & 255) << 10 ^ (window[place + 1] & 255) << 5 ^ window[place + 2] & 255) & MASK;
        int last = heads[hash];
        before[place & MASK] = (char) last;
        heads[hash] = (char) place;
        return last;
    }

    /** Looks for a match that is longer than `old` and starts at this place or at one before it. Returns its length, and notes where it is. */
    private int longest(int place) {
        byte[] window = this.window;
        int now = this.now, best = old, limit = Math.max(now - FARTHEST, 0), most = Math.min(MOST, ahead);
        int nice = Math.min(NICE[level], ahead), left = best >= GOOD[level] ? CHAIN[level] >> 2 : CHAIN[level];
        do {
            if (best >= most) break;
            if (window[place + best] != window[now + best] || window[place + best - 1] != window[now + best - 1] || window[place] != window[now] || window[place + 1] != window[now + 1]) continue;
            int length = 2;
            while (length < most && window[place + length] == window[now + length]) length++;
            if (length > best) {
                match = place;
                best = length;
                if (length >= nice) break;
            }
        } while ((place = before[place & MASK]) > limit && --left != 0);
        return Math.min(best, ahead);
    }

    /** Whether the bytes ahead are too few to go on. */
    private boolean lacks(int flush) {
        if (ahead < AHEAD) fill();
        return ahead < AHEAD && flush == NONE;
    }

    private int endRun(int flush) {
        missing = Math.min(now, LEAST - 1);
        if (flush == FINISH) {
            endBlock(true);
            return full() ? ENDING : ENDED;
        }
        if (used > 0) {
            endBlock(false);
            if (full()) return MORE;
        }
        return DONE;
    }

    /** Levels 1 to 3: takes the first match. */
    private int quick(int flush) {
        while (true) {
            if (lacks(flush)) return MORE;
            if (ahead == 0) return endRun(flush);
            int place = ahead >= LEAST ? insert(now) : 0;
            if (place != 0 && now - place <= FARTHEST) length = longest(place);
            boolean full;
            if (length >= LEAST) {
                full = count(now - match, length - LEAST);
                ahead -= length;
                if (length <= LAZY[level] && ahead >= LEAST) {
                    while (--length > 0) insert(++now);
                    now++;
                } else {
                    now += length;
                    length = 0;
                }
            } else {
                full = count(0, window[now++] & 255);
                ahead--;
            }
            if (full) {
                endBlock(false);
                if (full()) return MORE;
            }
        }
    }

    /** Levels 4 to 9: takes a match only if there is no longer one at the next byte. */
    private int slow(int flush) {
        while (true) {
            if (lacks(flush)) return MORE;
            if (ahead == 0) break;
            int place = ahead >= LEAST ? insert(now) : 0, oldMatch = match;
            old = length;
            length = LEAST - 1;
            if (place != 0 && old < LAZY[level] && now - place <= FARTHEST) {
                length = longest(place);
                if (length <= 5 && (strategy == 1 || length == LEAST && now - match > TOO_FAR)) length = LEAST - 1;
            }
            if (old >= LEAST && length <= old) {
                int last = now + ahead - LEAST;
                boolean full = count(now - 1 - oldMatch, old - LEAST);
                ahead -= old - 1;
                for (old -= 2; old > 0; old--) if (++now <= last) insert(now);
                now++;
                waiting = false;
                length = LEAST - 1;
                if (full) {
                    endBlock(false);
                    if (full()) return MORE;
                }
            } else {
                if (waiting && count(0, window[now - 1] & 255)) endBlock(false);
                now++;
                ahead--;
                if (waiting && full()) return MORE;
                waiting = true;
            }
        }
        if (waiting) count(0, window[now - 1] & 255);
        waiting = false;
        return endRun(flush);
    }

    /** Only the codes, and no matches. */
    private int plain(int flush) {
        while (true) {
            if (ahead == 0) {
                fill();
                if (ahead == 0) {
                    if (flush == NONE) return MORE;
                    int result = endRun(flush);
                    missing = 0;
                    return result;
                }
            }
            length = 0;
            ahead--;
            if (count(0, window[now++] & 255)) {
                endBlock(false);
                if (full()) return MORE;
            }
        }
    }

    /**
     * Level 0: blocks of bytes as they are, which go from the input to the output when a large one or all that is left has room there. The window keeps
     * the last bytes for the levels that may come later, and what is too little for a block.
     */
    private int store(int flush) {
        int start = at;
        boolean last = false;
        while (!last) {
            int head = count + 42 >> 3, left = now - begin;
            if (stop - to < head) break;
            int all = left + end - at, length = Math.min(Math.min(65535, all), stop - to - head);
            if (length < SIZE && (length == 0 && flush != FINISH || flush == NONE || length != all)) break;
            last = flush == FINISH && length == all;
            headOfStored(length, last);
            write();
            int part = Math.min(left, length);
            System.arraycopy(window, begin, output, to, part);
            begin += part;
            System.arraycopy(input, at, output, to + part, length - part);
            if (!raw) check = Adler32.add(check, input, at, length - part);
            at += length - part;
            to += length;
        }
        int taken = at - start;
        if (taken >= SIZE) {
            slides = 2;
            System.arraycopy(input, at - SIZE, window, 0, SIZE);
            now = missing = SIZE;
        } else if (taken > 0) {
            if (window.length - now <= taken) slide();
            System.arraycopy(input, at - taken, window, now, taken);
            now += taken;
            missing += Math.min(taken, SIZE - missing);
        }
        if (taken > 0) begin = now;
        if (last) return ENDED;
        if (flush != NONE && flush != FINISH && at == end && now == begin) return DONE;
        if (end - at > window.length - now && begin >= SIZE) {
            begin -= SIZE;
            slide();
        }
        int part = Math.min(window.length - now, end - at);
        System.arraycopy(input, at, window, now, part);
        if (!raw) check = Adler32.add(check, input, at, part);
        at += part;
        now += part;
        missing += Math.min(part, SIZE - missing);
        int room = Math.min(window.length - (count + 42 >> 3), 65535), left = now - begin;
        if (left >= Math.min(room, SIZE) || (left > 0 || flush == FINISH) && flush != NONE && at == end && left <= room) {
            int length = Math.min(left, room);
            last = flush == FINISH && at == end && length == left;
            stored(begin, length, last);
            begin += length;
            write();
        }
        return last ? ENDING : MORE;
    }

    /** Drops the first half of the window. The places of the hashes follow when they are needed. */
    private void slide() {
        now -= SIZE;
        System.arraycopy(window, SIZE, window, 0, now);
        slides = Math.min(slides + 1, 2);
        missing = Math.min(missing, now);
    }

    // What `Deflater` calls

    int position() {
        return at;
    }

    int written() {
        return to;
    }

    /** Whether this dictionary could be taken. */
    boolean dictionary(byte[] bytes, int off, int len) {
        if (raw ? ahead != 0 : begun) return false;
        if (!raw) check = Adler32.add(check, bytes, off, len);
        int kept = check;
        if (len >= SIZE) {
            if (raw) forget();
            off += len - SIZE;
            len = SIZE;
        }
        input = bytes;
        at = off;
        end = off + len;
        fill();
        while (ahead >= LEAST) {
            for (int i = ahead - 2; i > 0; i--) insert(now++);
            ahead = LEAST - 1;
            fill();
        }
        now += ahead;
        begin = now;
        missing = ahead;
        ahead = 0;
        length = old = LEAST - 1;
        waiting = false;
        check = kept;
        input = null;
        return true;
    }

    private void forget() {
        forgetHashes();
        now = begin = missing = 0;
    }

    private void forgetHashes() {
        for (int i = 0; i < SIZE; i++) heads[i] = 0;
    }

    /** Changes how to compress what comes. Returns false if there was no room to end what came before. */
    boolean change(int level, int strategy, byte[] input, int from, int end, byte[] output, int off, int len) {
        if (level < 0) level = 6;
        this.input = input;
        this.output = output;
        at = from;
        this.end = end;
        to = off;
        stop = off + len;
        if ((strategy != this.strategy || kind(level) != kind(this.level)) && asked != -2) {
            if (ending) throw new InternalError("stream error");
            run(BLOCK, input, from, end, output, off, len);
            if (at < end || now - begin + ahead != 0) return false;
        }
        if (level != this.level && this.level == 0) {
            if (slides == 1) slideHashes();
            else if (slides == 2) forgetHashes();
            slides = 0;
        }
        this.level = level;
        this.strategy = strategy;
        return true;
    }

    private static int kind(int level) {
        return level == 0 ? 0 : level < 4 ? 1 : 2;
    }

    private static int rank(int flush) {
        return flush * 2 - (flush > FINISH ? 9 : 0);
    }

    /** Compresses this input. Returns whether everything is written. */
    boolean run(int flush, byte[] input, int from, int end, byte[] output, int off, int len) {
        this.input = input;
        this.output = output;
        at = from;
        this.end = end;
        to = off;
        stop = off + len;
        if (len == 0) return false;
        int before = asked;
        asked = flush;
        if (size > 0) {
            write();
            if (full()) {
                asked = -1;
                return false;
            }
        } else if (at == end && rank(flush) <= rank(before) && flush != FINISH) {
            return false;
        }
        if (ending && at < end) return false;
        if (!raw && !begun) {
            int head = 0x7800 | (strategy >= 2 || level < 2 ? 0 : level < 6 ? 1 : level == 6 ? 2 : 3) << 6 | (now != 0 ? 32 : 0);
            head += 31 - head % 31;
            put(head >> 8);
            put(head);
            if (now != 0) for (int i = 24; i >= 0; i -= 8) put(check >> i);
            check = 1;
            begun = true;
            write();
            if (size > 0) {
                asked = -1;
                return false;
            }
        }
        begun = true;
        if (at < end || ahead != 0 || flush != NONE && !ending) {
            int result = level == 0 ? store(flush) : strategy == 2 ? plain(flush) : level < 4 ? quick(flush) : slow(flush);
            if (result >= ENDING) ending = true;
            if (result == MORE || result == ENDING) {
                if (full()) asked = -1;
                return false;
            }
            if (result == DONE) {
                if (flush != BLOCK) {
                    stored(0, 0, false);
                    if (flush == FULL) {
                        if (ahead == 0) forget();
                        else forgetHashes();
                    }
                }
                write();
                if (full()) {
                    asked = -1;
                    return false;
                }
            }
        }
        if (flush != FINISH) return false;
        if (raw || trailed) return size == 0;
        for (int i = 24; i >= 0; i -= 8) put(check >> i);
        write();
        trailed = true;
        return size == 0;
    }
}
