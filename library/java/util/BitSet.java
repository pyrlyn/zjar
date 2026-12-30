package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

public class BitSet implements Cloneable, Serializable {
    private static final long serialVersionUID = 1;

    /** Bit i of the set is bit i % 64 of word i / 64. Its length is what {@code size} tells. */
    private long[] bits;
    /** The words up to the last one that is not 0. */
    private transient int used;
    /** Whether the program gave the size and it was enough so far. */
    private transient boolean sized;

    public BitSet() {
        bits = new long[1];
    }

    public BitSet(int nbits) {
        if (nbits < 0) throw new NegativeArraySizeException("nbits < 0: " + nbits);
        bits = new long[(nbits - 1 >> 6) + 1];
        sized = true;
    }

    private BitSet(long[] words) {
        bits = words;
        used = words.length;
    }

    public static BitSet valueOf(long[] longs) {
        int count = longs.length;
        while (count > 0 && longs[count - 1] == 0) count--;
        return new BitSet(Arrays.copyOf(longs, count));
    }

    public static BitSet valueOf(LongBuffer lb) {
        LongBuffer all = lb.slice();
        long[] longs = new long[all.remaining()];
        all.get(longs);
        return valueOf(longs);
    }

    public static BitSet valueOf(ByteBuffer bb) {
        ByteBuffer all = bb.slice();
        byte[] bytes = new byte[all.remaining()];
        all.get(bytes);
        return valueOf(bytes);
    }

    public static BitSet valueOf(byte[] bytes) {
        int count = bytes.length;
        while (count > 0 && bytes[count - 1] == 0) count--;
        long[] words = new long[(count + 7) / 8];
        for (int i = 0; i < count; i++) words[i >> 3] |= (bytes[i] & 0xffL) << (i << 3);
        return new BitSet(words);
    }

    public byte[] toByteArray() {
        byte[] bytes = new byte[length() + 7 >> 3];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) (bits[i >> 3] >>> (i << 3));
        return bytes;
    }

    public long[] toLongArray() {
        return Arrays.copyOf(bits, used);
    }

    private static void checkIndex(int bitIndex) {
        if (bitIndex < 0) throw new IndexOutOfBoundsException("bitIndex < 0: " + bitIndex);
    }

    private static void checkRange(int fromIndex, int toIndex) {
        if (fromIndex < 0) throw new IndexOutOfBoundsException("fromIndex < 0: " + fromIndex);
        if (toIndex < 0) throw new IndexOutOfBoundsException("toIndex < 0: " + toIndex);
        if (fromIndex > toIndex) throw new IndexOutOfBoundsException("fromIndex: " + fromIndex + " > toIndex: " + toIndex);
    }

    private void need(int count) {
        if (used >= count) return;
        if (bits.length < count) {
            bits = Arrays.copyOf(bits, Math.max(2 * bits.length, count));
            sized = false;
        }
        used = count;
    }

    private void trim() {
        while (used > 0 && bits[used - 1] == 0) used--;
    }

    /** The bits of word {@code i} that are in the range, which is not empty. */
    private static long mask(int i, int fromIndex, int toIndex) {
        long mask = -1;
        if (i == fromIndex >> 6) mask <<= fromIndex;
        if (i == toIndex - 1 >> 6) mask &= -1L >>> -toIndex;
        return mask;
    }

    public void flip(int bitIndex) {
        checkIndex(bitIndex);
        need((bitIndex >> 6) + 1);
        bits[bitIndex >> 6] ^= 1L << bitIndex;
        trim();
    }

    public void flip(int fromIndex, int toIndex) {
        checkRange(fromIndex, toIndex);
        if (fromIndex == toIndex) return;
        int last = toIndex - 1 >> 6;
        need(last + 1);
        for (int i = fromIndex >> 6; i <= last; i++) bits[i] ^= mask(i, fromIndex, toIndex);
        trim();
    }

    public void set(int bitIndex) {
        checkIndex(bitIndex);
        need((bitIndex >> 6) + 1);
        bits[bitIndex >> 6] |= 1L << bitIndex;
    }

    public void set(int bitIndex, boolean value) {
        if (value) set(bitIndex);
        else clear(bitIndex);
    }

    public void set(int fromIndex, int toIndex) {
        checkRange(fromIndex, toIndex);
        if (fromIndex == toIndex) return;
        int last = toIndex - 1 >> 6;
        need(last + 1);
        for (int i = fromIndex >> 6; i <= last; i++) bits[i] |= mask(i, fromIndex, toIndex);
    }

    public void set(int fromIndex, int toIndex, boolean value) {
        if (value) set(fromIndex, toIndex);
        else clear(fromIndex, toIndex);
    }

    public void clear(int bitIndex) {
        checkIndex(bitIndex);
        if (bitIndex >> 6 >= used) return;
        bits[bitIndex >> 6] &= ~(1L << bitIndex);
        trim();
    }

    public void clear(int fromIndex, int toIndex) {
        checkRange(fromIndex, toIndex);
        if (fromIndex == toIndex) return;
        for (int i = fromIndex >> 6; i <= toIndex - 1 >> 6 && i < used; i++) bits[i] &= ~mask(i, fromIndex, toIndex);
        trim();
    }

    public void clear() {
        while (used > 0) bits[--used] = 0;
    }

    public boolean get(int bitIndex) {
        checkIndex(bitIndex);
        return bitIndex >> 6 < used && (bits[bitIndex >> 6] & 1L << bitIndex) != 0;
    }

    public BitSet get(int fromIndex, int toIndex) {
        checkRange(fromIndex, toIndex);
        int end = Math.min(toIndex, length());
        if (end <= fromIndex) return new BitSet(0);
        BitSet part = new BitSet(end - fromIndex);
        int first = fromIndex >> 6;
        for (int i = 0; i < part.bits.length; i++) {
            long word = bits[first + i] >>> fromIndex;
            if ((fromIndex & 63) != 0 && first + i + 1 < used) word |= bits[first + i + 1] << -fromIndex;
            part.bits[i] = word;
        }
        int last = part.bits.length - 1;
        part.bits[last] &= -1L >>> -(end - fromIndex);
        part.used = last + 1;
        part.trim();
        return part;
    }

    public int nextSetBit(int fromIndex) {
        if (fromIndex < 0) throw new IndexOutOfBoundsException("fromIndex < 0: " + fromIndex);
        int i = fromIndex >> 6;
        if (i >= used) return -1;
        long word = bits[i] & -1L << fromIndex;
        while (word == 0) {
            if (++i == used) return -1;
            word = bits[i];
        }
        return i * 64 + Long.numberOfTrailingZeros(word);
    }

    public int nextClearBit(int fromIndex) {
        if (fromIndex < 0) throw new IndexOutOfBoundsException("fromIndex < 0: " + fromIndex);
        int i = fromIndex >> 6;
        if (i >= used) return fromIndex;
        long word = ~bits[i] & -1L << fromIndex;
        while (word == 0) {
            if (++i == used) return used * 64;
            word = ~bits[i];
        }
        return i * 64 + Long.numberOfTrailingZeros(word);
    }

    public int previousSetBit(int fromIndex) {
        if (fromIndex == -1) return -1;
        if (fromIndex < 0) throw new IndexOutOfBoundsException("fromIndex < -1: " + fromIndex);
        int i = fromIndex >> 6;
        if (i >= used) return length() - 1;
        long word = bits[i] & -1L >>> -(fromIndex + 1);
        while (word == 0) {
            if (i-- == 0) return -1;
            word = bits[i];
        }
        return i * 64 + 63 - Long.numberOfLeadingZeros(word);
    }

    public int previousClearBit(int fromIndex) {
        if (fromIndex == -1) return -1;
        if (fromIndex < 0) throw new IndexOutOfBoundsException("fromIndex < -1: " + fromIndex);
        int i = fromIndex >> 6;
        if (i >= used) return fromIndex;
        long word = ~bits[i] & -1L >>> -(fromIndex + 1);
        while (word == 0) {
            if (i-- == 0) return -1;
            word = ~bits[i];
        }
        return i * 64 + 63 - Long.numberOfLeadingZeros(word);
    }

    public int length() {
        return used == 0 ? 0 : used * 64 - Long.numberOfLeadingZeros(bits[used - 1]);
    }

    public boolean isEmpty() {
        return used == 0;
    }

    public boolean intersects(BitSet set) {
        for (int i = Math.min(used, set.used) - 1; i >= 0; i--) if ((bits[i] & set.bits[i]) != 0) return true;
        return false;
    }

    public int cardinality() {
        int count = 0;
        for (int i = 0; i < used; i++) count += Long.bitCount(bits[i]);
        return count;
    }

    public void and(BitSet set) {
        if (this == set) return;
        while (used > set.used) bits[--used] = 0;
        for (int i = 0; i < used; i++) bits[i] &= set.bits[i];
        trim();
    }

    public void or(BitSet set) {
        if (this == set) return;
        need(set.used);
        for (int i = 0; i < set.used; i++) bits[i] |= set.bits[i];
    }

    public void xor(BitSet set) {
        int count = set.used;
        need(count);
        for (int i = 0; i < count; i++) bits[i] ^= set.bits[i];
        trim();
    }

    public void andNot(BitSet set) {
        for (int i = Math.min(used, set.used) - 1; i >= 0; i--) bits[i] &= ~set.bits[i];
        trim();
    }

    public int hashCode() {
        long hash = 1234;
        for (int i = used - 1; i >= 0; i--) hash ^= bits[i] * (i + 1);
        return (int) (hash >> 32 ^ hash);
    }

    public int size() {
        return bits.length * 64;
    }

    public boolean equals(Object obj) {
        if (!(obj instanceof BitSet)) return false;
        BitSet set = (BitSet) obj;
        if (used != set.used) return false;
        for (int i = 0; i < used; i++) if (bits[i] != set.bits[i]) return false;
        return true;
    }

    public String toString() {
        StringBuilder text = new StringBuilder("{");
        for (int i = nextSetBit(0); i >= 0; i = i == Integer.MAX_VALUE ? -1 : nextSetBit(i + 1)) {
            if (text.length() > 1) text.append(", ");
            text.append(i);
        }
        return text.append('}').toString();
    }

    public IntStream stream() {
        return StreamSupport.intStream(new Bits(this), false);
    }

    private static final class Bits implements Spliterator.OfInt {
        private final BitSet set;
        /** The next one, or -1. It is looked for only when someone asks. */
        private int next;
        private int left = -1;

        Bits(BitSet set) {
            this.set = set;
        }

        private void start() {
            if (left >= 0) return;
            left = set.cardinality();
            next = set.nextSetBit(0);
        }

        public boolean tryAdvance(IntConsumer action) {
            if (action == null) throw new NullPointerException();
            start();
            if (next < 0) return false;
            int bit = next;
            left--;
            next = bit == Integer.MAX_VALUE ? -1 : set.nextSetBit(bit + 1);
            action.accept(bit);
            return true;
        }

        public Spliterator.OfInt trySplit() {
            return null;
        }

        public long estimateSize() {
            start();
            return left;
        }

        public int characteristics() {
            return SIZED | ORDERED | DISTINCT | SORTED;
        }

        public Comparator<? super Integer> getComparator() {
            return null;
        }
    }

    /** As in Java, this also gives up the bits that the set does not need. */
    public Object clone() {
        if (!sized && used != bits.length) bits = Arrays.copyOf(bits, used);
        try {
            BitSet copy = (BitSet) super.clone();
            copy.bits = bits.clone();
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        if (!sized && used != bits.length) bits = Arrays.copyOf(bits, used);
        s.defaultWriteObject();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        used = bits.length;
        trim();
        // As far as the stream tells.
        sized = bits.length > 0 && bits[bits.length - 1] == 0;
    }
}
