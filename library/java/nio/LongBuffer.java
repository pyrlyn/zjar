package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
public abstract class LongBuffer extends Buffer implements Comparable<LongBuffer> {
    /** Null if there is no array for the program. */
    final long[] hb;
    /** Where the buffer starts in its storage. */
    final int offset;

    LongBuffer(int mark, int pos, int lim, int cap, long[] hb, int offset) {
        super(mark, pos, lim, cap);
        this.hb = hb;
        this.offset = offset;
    }

    final void writable() {
        if (isReadOnly()) throw new ReadOnlyBufferException();
    }

    /** Without a check. */
    abstract long at(int index);

    abstract void at(int index, long value);

    public static LongBuffer allocate(int capacity) {
        return LongStore.of(new long[size(capacity)], 0, capacity);
    }

    public static LongBuffer wrap(long[] array, int offset, int length) {
        return LongStore.of(array, offset, length);
    }

    public static LongBuffer wrap(long[] array) {
        return wrap(array, 0, array.length);
    }

    public abstract LongBuffer slice();

    public abstract LongBuffer slice(int index, int length);

    public abstract LongBuffer duplicate();

    public abstract LongBuffer asReadOnlyBuffer();

    public abstract long get();

    public abstract LongBuffer put(long value);

    public abstract long get(int index);

    public abstract LongBuffer put(int index, long value);

    public LongBuffer get(long[] dst, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, dst.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferUnderflowException();
        copyTo(pos, dst, offset, length);
        position(pos + length);
        return this;
    }

    public LongBuffer get(long[] dst) {
        return get(dst, 0, dst.length);
    }

    public LongBuffer get(int index, long[] dst, int offset, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, dst.length);
        copyTo(index, dst, offset, length);
        return this;
    }

    public LongBuffer get(int index, long[] dst) {
        return get(index, dst, 0, dst.length);
    }

    private void copyTo(int index, long[] dst, int offset, int length) {
        if (hb != null) {
            System.arraycopy(hb, this.offset + index, dst, offset, length);
        } else {
            for (int i = 0; i < length; i++) dst[offset + i] = at(index + i);
        }
    }

    private void copyFrom(int index, long[] src, int offset, int length) {
        if (hb != null) {
            System.arraycopy(src, offset, hb, this.offset + index, length);
        } else {
            for (int i = 0; i < length; i++) at(index + i, src[offset + i]);
        }
    }

    /** Both can have the same storage. */
    private void copyFrom(int index, LongBuffer src, int from, int length) {
        if (src.hb != null) {
            copyFrom(index, src.hb, src.offset + from, length);
        } else {
            long[] some = new long[length];
            src.copyTo(from, some, 0, length);
            copyFrom(index, some, 0, length);
        }
    }

    public LongBuffer put(LongBuffer src) {
        if (hb != null) writable();
        if (src == this) throw new IllegalArgumentException("The source buffer is this buffer");
        writable();
        int from = src.position();
        int length = src.limit() - from;
        int pos = position();
        if (length > limit() - pos) throw new BufferOverflowException();
        copyFrom(pos, src, from, length);
        position(pos + length);
        src.position(from + length);
        return this;
    }

    public LongBuffer put(int index, LongBuffer src, int offset, int length) {
        if (hb != null) writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.limit());
        writable();
        copyFrom(index, src, offset, length);
        return this;
    }

    public LongBuffer put(long[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(offset, length, src.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferOverflowException();
        copyFrom(pos, src, offset, length);
        position(pos + length);
        return this;
    }

    public final LongBuffer put(long[] src) {
        return put(src, 0, src.length);
    }

    public LongBuffer put(int index, long[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.length);
        copyFrom(index, src, offset, length);
        return this;
    }

    public LongBuffer put(int index, long[] src) {
        return put(index, src, 0, src.length);
    }

    public final boolean hasArray() {
        return hb != null && !isReadOnly();
    }

    public final long[] array() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return hb;
    }

    public final int arrayOffset() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return offset;
    }

    public final LongBuffer position(int newPosition) {
        super.position(newPosition);
        return this;
    }

    public final LongBuffer limit(int newLimit) {
        super.limit(newLimit);
        return this;
    }

    public final LongBuffer mark() {
        super.mark();
        return this;
    }

    public final LongBuffer reset() {
        super.reset();
        return this;
    }

    public final LongBuffer clear() {
        super.clear();
        return this;
    }

    public final LongBuffer flip() {
        super.flip();
        return this;
    }

    public final LongBuffer rewind() {
        super.rewind();
        return this;
    }

    public abstract LongBuffer compact();

    public abstract boolean isDirect();

    /** The name that Java's class has. */
    abstract String kind();

    public String toString() {
        return "java.nio." + kind() + "[pos=" + position() + " lim=" + limit() + " cap=" + capacity() + "]";
    }

    public int hashCode() {
        int hash = 1;
        int pos = position();
        for (int i = limit() - 1; i >= pos; i--) hash = 31 * hash + (int) at(i);
        return hash;
    }

    public boolean equals(Object ob) {
        if (this == ob) return true;
        if (!(ob instanceof LongBuffer)) return false;
        LongBuffer that = (LongBuffer) ob;
        return remaining() == that.remaining() && mismatch(that) < 0;
    }

    public int compareTo(LongBuffer that) {
        int i = mismatch(that);
        if (i < 0 || i >= remaining() || i >= that.remaining()) return remaining() - that.remaining();
        long a = at(position() + i);
        long b = that.at(that.position() + i);
        return Long.compare(a, b);
    }

    public int mismatch(LongBuffer that) {
        int pos = position();
        int other = that.position();
        int length = Math.min(limit() - pos, that.limit() - other);
        for (int i = 0; i < length; i++) {
            long a = at(pos + i);
            long b = that.at(other + i);
            if (a != b) return i;
        }
        return limit() - pos == that.limit() - other ? -1 : length;
    }

    public abstract ByteOrder order();

}
