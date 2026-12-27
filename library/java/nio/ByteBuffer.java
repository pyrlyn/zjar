package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
public abstract class ByteBuffer extends Buffer implements Comparable<ByteBuffer> {
    /** Null if there is no array for the program. */
    final byte[] hb;
    /** Where the buffer starts in its storage. */
    final int offset;
    boolean bigEndian = true;

    ByteBuffer(int mark, int pos, int lim, int cap, byte[] hb, int offset) {
        super(mark, pos, lim, cap);
        this.hb = hb;
        this.offset = offset;
    }

    final void writable() {
        if (isReadOnly()) throw new ReadOnlyBufferException();
    }

    /** Without a check. */
    abstract byte at(int index);

    abstract void at(int index, byte value);

    public static ByteBuffer allocateDirect(int capacity) {
        return new ByteStore(new byte[size(capacity)], true, false, -1, 0, capacity, capacity, 0);
    }

    public static ByteBuffer allocate(int capacity) {
        return ByteStore.of(new byte[size(capacity)], 0, capacity);
    }

    public static ByteBuffer wrap(byte[] array, int offset, int length) {
        return ByteStore.of(array, offset, length);
    }

    public static ByteBuffer wrap(byte[] array) {
        return wrap(array, 0, array.length);
    }

    public abstract ByteBuffer slice();

    public abstract ByteBuffer slice(int index, int length);

    public abstract ByteBuffer duplicate();

    public abstract ByteBuffer asReadOnlyBuffer();

    public abstract byte get();

    public abstract ByteBuffer put(byte value);

    public abstract byte get(int index);

    public abstract ByteBuffer put(int index, byte value);

    public ByteBuffer get(byte[] dst, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, dst.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferUnderflowException();
        copyTo(pos, dst, offset, length);
        position(pos + length);
        return this;
    }

    public ByteBuffer get(byte[] dst) {
        return get(dst, 0, dst.length);
    }

    public ByteBuffer get(int index, byte[] dst, int offset, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, dst.length);
        copyTo(index, dst, offset, length);
        return this;
    }

    public ByteBuffer get(int index, byte[] dst) {
        return get(index, dst, 0, dst.length);
    }

    private void copyTo(int index, byte[] dst, int offset, int length) {
        if (hb != null) {
            System.arraycopy(hb, this.offset + index, dst, offset, length);
        } else {
            for (int i = 0; i < length; i++) dst[offset + i] = at(index + i);
        }
    }

    private void copyFrom(int index, byte[] src, int offset, int length) {
        if (hb != null) {
            System.arraycopy(src, offset, hb, this.offset + index, length);
        } else {
            for (int i = 0; i < length; i++) at(index + i, src[offset + i]);
        }
    }

    /** Both can have the same storage. */
    private void copyFrom(int index, ByteBuffer src, int from, int length) {
        if (src.hb != null) {
            copyFrom(index, src.hb, src.offset + from, length);
        } else {
            byte[] some = new byte[length];
            src.copyTo(from, some, 0, length);
            copyFrom(index, some, 0, length);
        }
    }

    public ByteBuffer put(ByteBuffer src) {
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

    public ByteBuffer put(int index, ByteBuffer src, int offset, int length) {
        if (hb != null) writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.limit());
        writable();
        copyFrom(index, src, offset, length);
        return this;
    }

    public ByteBuffer put(byte[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(offset, length, src.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferOverflowException();
        copyFrom(pos, src, offset, length);
        position(pos + length);
        return this;
    }

    public final ByteBuffer put(byte[] src) {
        return put(src, 0, src.length);
    }

    public ByteBuffer put(int index, byte[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.length);
        copyFrom(index, src, offset, length);
        return this;
    }

    public ByteBuffer put(int index, byte[] src) {
        return put(index, src, 0, src.length);
    }

    public final boolean hasArray() {
        return hb != null && !isReadOnly();
    }

    public final byte[] array() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return hb;
    }

    public final int arrayOffset() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return offset;
    }

    public ByteBuffer position(int newPosition) {
        super.position(newPosition);
        return this;
    }

    public ByteBuffer limit(int newLimit) {
        super.limit(newLimit);
        return this;
    }

    public ByteBuffer mark() {
        super.mark();
        return this;
    }

    public ByteBuffer reset() {
        super.reset();
        return this;
    }

    public ByteBuffer clear() {
        super.clear();
        return this;
    }

    public ByteBuffer flip() {
        super.flip();
        return this;
    }

    public ByteBuffer rewind() {
        super.rewind();
        return this;
    }

    public abstract ByteBuffer compact();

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
        if (!(ob instanceof ByteBuffer)) return false;
        ByteBuffer that = (ByteBuffer) ob;
        return remaining() == that.remaining() && mismatch(that) < 0;
    }

    public int compareTo(ByteBuffer that) {
        int i = mismatch(that);
        if (i < 0 || i >= remaining() || i >= that.remaining()) return remaining() - that.remaining();
        byte a = at(position() + i);
        byte b = that.at(that.position() + i);
        return Byte.compare(a, b);
    }

    public int mismatch(ByteBuffer that) {
        int pos = position();
        int other = that.position();
        int length = Math.min(limit() - pos, that.limit() - other);
        for (int i = 0; i < length; i++) {
            byte a = at(pos + i);
            byte b = that.at(other + i);
            if (a != b) return i;
        }
        return limit() - pos == that.limit() - other ? -1 : length;
    }

    public final ByteOrder order() {
        return bigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
    }

    public final ByteBuffer order(ByteOrder bo) {
        bigEndian = bo == ByteOrder.BIG_ENDIAN;
        return this;
    }

    public final int alignmentOffset(int index, int unitSize) {
        if (index < 0) throw new IllegalArgumentException("Index less than zero: " + index);
        if (unitSize < 1 || (unitSize & unitSize - 1) != 0) throw new IllegalArgumentException("Unit size not a power of two: " + unitSize);
        if (unitSize > 8 && !isDirect()) throw new UnsupportedOperationException("Unit size unsupported for non-direct buffers: " + unitSize);
        return offset + index & unitSize - 1;
    }

    public final ByteBuffer alignedSlice(int unitSize) {
        int pos = position();
        int lim = limit();
        int before = alignmentOffset(pos, unitSize);
        int from = before > 0 ? pos + (unitSize - before) : pos;
        int to = lim - alignmentOffset(lim, unitSize);
        return from > lim || to < pos ? slice(pos, 0) : slice(from, to - from);
    }

    public abstract char getChar();

    public abstract ByteBuffer putChar(char value);

    public abstract char getChar(int index);

    public abstract ByteBuffer putChar(int index, char value);

    public abstract CharBuffer asCharBuffer();

    public abstract short getShort();

    public abstract ByteBuffer putShort(short value);

    public abstract short getShort(int index);

    public abstract ByteBuffer putShort(int index, short value);

    public abstract ShortBuffer asShortBuffer();

    public abstract int getInt();

    public abstract ByteBuffer putInt(int value);

    public abstract int getInt(int index);

    public abstract ByteBuffer putInt(int index, int value);

    public abstract IntBuffer asIntBuffer();

    public abstract long getLong();

    public abstract ByteBuffer putLong(long value);

    public abstract long getLong(int index);

    public abstract ByteBuffer putLong(int index, long value);

    public abstract LongBuffer asLongBuffer();

    public abstract float getFloat();

    public abstract ByteBuffer putFloat(float value);

    public abstract float getFloat(int index);

    public abstract ByteBuffer putFloat(int index, float value);

    public abstract FloatBuffer asFloatBuffer();

    public abstract double getDouble();

    public abstract ByteBuffer putDouble(double value);

    public abstract double getDouble(int index);

    public abstract ByteBuffer putDouble(int index, double value);

    public abstract DoubleBuffer asDoubleBuffer();
}
