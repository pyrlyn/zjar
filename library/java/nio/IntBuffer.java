package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
public abstract class IntBuffer extends Buffer implements Comparable<IntBuffer> {
    /** Null if there is no array for the program. */
    final int[] hb;
    /** Where the buffer starts in its storage. */
    final int offset;

    IntBuffer(int mark, int pos, int lim, int cap, int[] hb, int offset) {
        super(mark, pos, lim, cap);
        this.hb = hb;
        this.offset = offset;
    }

    final void writable() {
        if (isReadOnly()) throw new ReadOnlyBufferException();
    }

    /** Without a check. */
    abstract int at(int index);

    abstract void at(int index, int value);

    public static IntBuffer allocate(int capacity) {
        return IntStore.of(new int[size(capacity)], 0, capacity);
    }

    public static IntBuffer wrap(int[] array, int offset, int length) {
        return IntStore.of(array, offset, length);
    }

    public static IntBuffer wrap(int[] array) {
        return wrap(array, 0, array.length);
    }

    public abstract IntBuffer slice();

    public abstract IntBuffer slice(int index, int length);

    public abstract IntBuffer duplicate();

    public abstract IntBuffer asReadOnlyBuffer();

    public abstract int get();

    public abstract IntBuffer put(int value);

    public abstract int get(int index);

    public abstract IntBuffer put(int index, int value);

    public IntBuffer get(int[] dst, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, dst.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferUnderflowException();
        copyTo(pos, dst, offset, length);
        position(pos + length);
        return this;
    }

    public IntBuffer get(int[] dst) {
        return get(dst, 0, dst.length);
    }

    public IntBuffer get(int index, int[] dst, int offset, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, dst.length);
        copyTo(index, dst, offset, length);
        return this;
    }

    public IntBuffer get(int index, int[] dst) {
        return get(index, dst, 0, dst.length);
    }

    private void copyTo(int index, int[] dst, int offset, int length) {
        if (hb != null) {
            System.arraycopy(hb, this.offset + index, dst, offset, length);
        } else {
            for (int i = 0; i < length; i++) dst[offset + i] = at(index + i);
        }
    }

    private void copyFrom(int index, int[] src, int offset, int length) {
        if (hb != null) {
            System.arraycopy(src, offset, hb, this.offset + index, length);
        } else {
            for (int i = 0; i < length; i++) at(index + i, src[offset + i]);
        }
    }

    /** Both can have the same storage. */
    private void copyFrom(int index, IntBuffer src, int from, int length) {
        if (src.hb != null) {
            copyFrom(index, src.hb, src.offset + from, length);
        } else {
            int[] some = new int[length];
            src.copyTo(from, some, 0, length);
            copyFrom(index, some, 0, length);
        }
    }

    public IntBuffer put(IntBuffer src) {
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

    public IntBuffer put(int index, IntBuffer src, int offset, int length) {
        if (hb != null) writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.limit());
        writable();
        copyFrom(index, src, offset, length);
        return this;
    }

    public IntBuffer put(int[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(offset, length, src.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferOverflowException();
        copyFrom(pos, src, offset, length);
        position(pos + length);
        return this;
    }

    public final IntBuffer put(int[] src) {
        return put(src, 0, src.length);
    }

    public IntBuffer put(int index, int[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.length);
        copyFrom(index, src, offset, length);
        return this;
    }

    public IntBuffer put(int index, int[] src) {
        return put(index, src, 0, src.length);
    }

    public final boolean hasArray() {
        return hb != null && !isReadOnly();
    }

    public final int[] array() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return hb;
    }

    public final int arrayOffset() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return offset;
    }

    public final IntBuffer position(int newPosition) {
        super.position(newPosition);
        return this;
    }

    public final IntBuffer limit(int newLimit) {
        super.limit(newLimit);
        return this;
    }

    public final IntBuffer mark() {
        super.mark();
        return this;
    }

    public final IntBuffer reset() {
        super.reset();
        return this;
    }

    public final IntBuffer clear() {
        super.clear();
        return this;
    }

    public final IntBuffer flip() {
        super.flip();
        return this;
    }

    public final IntBuffer rewind() {
        super.rewind();
        return this;
    }

    public abstract IntBuffer compact();

    public abstract boolean isDirect();

    /** The name that Java's class has. */
    abstract String kind();

    public String toString() {
        return "java.nio." + kind() + "[pos=" + position() + " lim=" + limit() + " cap=" + capacity() + "]";
    }

    public int hashCode() {
        int hash = 1;
        int pos = position();
        for (int i = limit() - 1; i >= pos; i--) hash = 31 * hash + at(i);
        return hash;
    }

    public boolean equals(Object ob) {
        if (this == ob) return true;
        if (!(ob instanceof IntBuffer)) return false;
        IntBuffer that = (IntBuffer) ob;
        return remaining() == that.remaining() && mismatch(that) < 0;
    }

    public int compareTo(IntBuffer that) {
        int i = mismatch(that);
        if (i < 0 || i >= remaining() || i >= that.remaining()) return remaining() - that.remaining();
        int a = at(position() + i);
        int b = that.at(that.position() + i);
        return Integer.compare(a, b);
    }

    public int mismatch(IntBuffer that) {
        int pos = position();
        int other = that.position();
        int length = Math.min(limit() - pos, that.limit() - other);
        for (int i = 0; i < length; i++) {
            int a = at(pos + i);
            int b = that.at(other + i);
            if (a != b) return i;
        }
        return limit() - pos == that.limit() - other ? -1 : length;
    }

    public abstract ByteOrder order();

}
