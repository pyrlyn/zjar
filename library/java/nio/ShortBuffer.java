package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
public abstract class ShortBuffer extends Buffer implements Comparable<ShortBuffer> {
    /** Null if there is no array for the program. */
    final short[] hb;
    /** Where the buffer starts in its storage. */
    final int offset;

    ShortBuffer(int mark, int pos, int lim, int cap, short[] hb, int offset) {
        super(mark, pos, lim, cap);
        this.hb = hb;
        this.offset = offset;
    }

    final void writable() {
        if (isReadOnly()) throw new ReadOnlyBufferException();
    }

    /** Without a check. */
    abstract short at(int index);

    abstract void at(int index, short value);

    public static ShortBuffer allocate(int capacity) {
        return ShortStore.of(new short[size(capacity)], 0, capacity);
    }

    public static ShortBuffer wrap(short[] array, int offset, int length) {
        return ShortStore.of(array, offset, length);
    }

    public static ShortBuffer wrap(short[] array) {
        return wrap(array, 0, array.length);
    }

    public abstract ShortBuffer slice();

    public abstract ShortBuffer slice(int index, int length);

    public abstract ShortBuffer duplicate();

    public abstract ShortBuffer asReadOnlyBuffer();

    public abstract short get();

    public abstract ShortBuffer put(short value);

    public abstract short get(int index);

    public abstract ShortBuffer put(int index, short value);

    public ShortBuffer get(short[] dst, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, dst.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferUnderflowException();
        copyTo(pos, dst, offset, length);
        position(pos + length);
        return this;
    }

    public ShortBuffer get(short[] dst) {
        return get(dst, 0, dst.length);
    }

    public ShortBuffer get(int index, short[] dst, int offset, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, dst.length);
        copyTo(index, dst, offset, length);
        return this;
    }

    public ShortBuffer get(int index, short[] dst) {
        return get(index, dst, 0, dst.length);
    }

    private void copyTo(int index, short[] dst, int offset, int length) {
        if (hb != null) {
            System.arraycopy(hb, this.offset + index, dst, offset, length);
        } else {
            for (int i = 0; i < length; i++) dst[offset + i] = at(index + i);
        }
    }

    private void copyFrom(int index, short[] src, int offset, int length) {
        if (hb != null) {
            System.arraycopy(src, offset, hb, this.offset + index, length);
        } else {
            for (int i = 0; i < length; i++) at(index + i, src[offset + i]);
        }
    }

    /** Both can have the same storage. */
    private void copyFrom(int index, ShortBuffer src, int from, int length) {
        if (src.hb != null) {
            copyFrom(index, src.hb, src.offset + from, length);
        } else {
            short[] some = new short[length];
            src.copyTo(from, some, 0, length);
            copyFrom(index, some, 0, length);
        }
    }

    public ShortBuffer put(ShortBuffer src) {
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

    public ShortBuffer put(int index, ShortBuffer src, int offset, int length) {
        if (hb != null) writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.limit());
        writable();
        copyFrom(index, src, offset, length);
        return this;
    }

    public ShortBuffer put(short[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(offset, length, src.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferOverflowException();
        copyFrom(pos, src, offset, length);
        position(pos + length);
        return this;
    }

    public final ShortBuffer put(short[] src) {
        return put(src, 0, src.length);
    }

    public ShortBuffer put(int index, short[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.length);
        copyFrom(index, src, offset, length);
        return this;
    }

    public ShortBuffer put(int index, short[] src) {
        return put(index, src, 0, src.length);
    }

    public final boolean hasArray() {
        return hb != null && !isReadOnly();
    }

    public final short[] array() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return hb;
    }

    public final int arrayOffset() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return offset;
    }

    public final ShortBuffer position(int newPosition) {
        super.position(newPosition);
        return this;
    }

    public final ShortBuffer limit(int newLimit) {
        super.limit(newLimit);
        return this;
    }

    public final ShortBuffer mark() {
        super.mark();
        return this;
    }

    public final ShortBuffer reset() {
        super.reset();
        return this;
    }

    public final ShortBuffer clear() {
        super.clear();
        return this;
    }

    public final ShortBuffer flip() {
        super.flip();
        return this;
    }

    public final ShortBuffer rewind() {
        super.rewind();
        return this;
    }

    public abstract ShortBuffer compact();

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
        if (!(ob instanceof ShortBuffer)) return false;
        ShortBuffer that = (ShortBuffer) ob;
        return remaining() == that.remaining() && mismatch(that) < 0;
    }

    public int compareTo(ShortBuffer that) {
        int i = mismatch(that);
        if (i < 0 || i >= remaining() || i >= that.remaining()) return remaining() - that.remaining();
        short a = at(position() + i);
        short b = that.at(that.position() + i);
        return Short.compare(a, b);
    }

    public int mismatch(ShortBuffer that) {
        int pos = position();
        int other = that.position();
        int length = Math.min(limit() - pos, that.limit() - other);
        for (int i = 0; i < length; i++) {
            short a = at(pos + i);
            short b = that.at(other + i);
            if (a != b) return i;
        }
        return limit() - pos == that.limit() - other ? -1 : length;
    }

    public abstract ByteOrder order();

}
