package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
public abstract class FloatBuffer extends Buffer implements Comparable<FloatBuffer> {
    /** Null if there is no array for the program. */
    final float[] hb;
    /** Where the buffer starts in its storage. */
    final int offset;

    FloatBuffer(int mark, int pos, int lim, int cap, float[] hb, int offset) {
        super(mark, pos, lim, cap);
        this.hb = hb;
        this.offset = offset;
    }

    final void writable() {
        if (isReadOnly()) throw new ReadOnlyBufferException();
    }

    /** Without a check. */
    abstract float at(int index);

    abstract void at(int index, float value);

    public static FloatBuffer allocate(int capacity) {
        return FloatStore.of(new float[size(capacity)], 0, capacity);
    }

    public static FloatBuffer wrap(float[] array, int offset, int length) {
        return FloatStore.of(array, offset, length);
    }

    public static FloatBuffer wrap(float[] array) {
        return wrap(array, 0, array.length);
    }

    public abstract FloatBuffer slice();

    public abstract FloatBuffer slice(int index, int length);

    public abstract FloatBuffer duplicate();

    public abstract FloatBuffer asReadOnlyBuffer();

    public abstract float get();

    public abstract FloatBuffer put(float value);

    public abstract float get(int index);

    public abstract FloatBuffer put(int index, float value);

    public FloatBuffer get(float[] dst, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, dst.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferUnderflowException();
        copyTo(pos, dst, offset, length);
        position(pos + length);
        return this;
    }

    public FloatBuffer get(float[] dst) {
        return get(dst, 0, dst.length);
    }

    public FloatBuffer get(int index, float[] dst, int offset, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, dst.length);
        copyTo(index, dst, offset, length);
        return this;
    }

    public FloatBuffer get(int index, float[] dst) {
        return get(index, dst, 0, dst.length);
    }

    private void copyTo(int index, float[] dst, int offset, int length) {
        if (hb != null) {
            System.arraycopy(hb, this.offset + index, dst, offset, length);
        } else {
            for (int i = 0; i < length; i++) dst[offset + i] = at(index + i);
        }
    }

    private void copyFrom(int index, float[] src, int offset, int length) {
        if (hb != null) {
            System.arraycopy(src, offset, hb, this.offset + index, length);
        } else {
            for (int i = 0; i < length; i++) at(index + i, src[offset + i]);
        }
    }

    /** Both can have the same storage. */
    private void copyFrom(int index, FloatBuffer src, int from, int length) {
        if (src.hb != null) {
            copyFrom(index, src.hb, src.offset + from, length);
        } else {
            float[] some = new float[length];
            src.copyTo(from, some, 0, length);
            copyFrom(index, some, 0, length);
        }
    }

    public FloatBuffer put(FloatBuffer src) {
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

    public FloatBuffer put(int index, FloatBuffer src, int offset, int length) {
        if (hb != null) writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.limit());
        writable();
        copyFrom(index, src, offset, length);
        return this;
    }

    public FloatBuffer put(float[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(offset, length, src.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferOverflowException();
        copyFrom(pos, src, offset, length);
        position(pos + length);
        return this;
    }

    public final FloatBuffer put(float[] src) {
        return put(src, 0, src.length);
    }

    public FloatBuffer put(int index, float[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.length);
        copyFrom(index, src, offset, length);
        return this;
    }

    public FloatBuffer put(int index, float[] src) {
        return put(index, src, 0, src.length);
    }

    public final boolean hasArray() {
        return hb != null && !isReadOnly();
    }

    public final float[] array() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return hb;
    }

    public final int arrayOffset() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return offset;
    }

    public final FloatBuffer position(int newPosition) {
        super.position(newPosition);
        return this;
    }

    public final FloatBuffer limit(int newLimit) {
        super.limit(newLimit);
        return this;
    }

    public final FloatBuffer mark() {
        super.mark();
        return this;
    }

    public final FloatBuffer reset() {
        super.reset();
        return this;
    }

    public final FloatBuffer clear() {
        super.clear();
        return this;
    }

    public final FloatBuffer flip() {
        super.flip();
        return this;
    }

    public final FloatBuffer rewind() {
        super.rewind();
        return this;
    }

    public abstract FloatBuffer compact();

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
        if (!(ob instanceof FloatBuffer)) return false;
        FloatBuffer that = (FloatBuffer) ob;
        return remaining() == that.remaining() && mismatch(that) < 0;
    }

    public int compareTo(FloatBuffer that) {
        int i = mismatch(that);
        if (i < 0 || i >= remaining() || i >= that.remaining()) return remaining() - that.remaining();
        float a = at(position() + i);
        float b = that.at(that.position() + i);
        return a < b ? -1 : a > b ? 1 : Float.isNaN(a) ? 1 : -1;
    }

    public int mismatch(FloatBuffer that) {
        int pos = position();
        int other = that.position();
        int length = Math.min(limit() - pos, that.limit() - other);
        for (int i = 0; i < length; i++) {
            float a = at(pos + i);
            float b = that.at(other + i);
            if (a != b && !(Float.isNaN(a) && Float.isNaN(b))) return i;
        }
        return limit() - pos == that.limit() - other ? -1 : length;
    }

    public abstract ByteOrder order();

}
