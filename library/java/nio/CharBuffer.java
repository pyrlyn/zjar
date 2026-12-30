package java.nio;

import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

/** Made by scripts/Buffers.java. Do not edit. */
public abstract class CharBuffer extends Buffer implements Comparable<CharBuffer>, Appendable, CharSequence, Readable {
    /** Null if there is no array for the program. */
    final char[] hb;
    /** Where the buffer starts in its storage. */
    final int offset;

    CharBuffer(int mark, int pos, int lim, int cap, char[] hb, int offset) {
        super(mark, pos, lim, cap);
        this.hb = hb;
        this.offset = offset;
    }

    final void writable() {
        if (isReadOnly()) throw new ReadOnlyBufferException();
    }

    /** Without a check. */
    abstract char at(int index);

    abstract void at(int index, char value);

    public static CharBuffer allocate(int capacity) {
        return CharStore.of(new char[size(capacity)], 0, capacity);
    }

    public static CharBuffer wrap(char[] array, int offset, int length) {
        return CharStore.of(array, offset, length);
    }

    public static CharBuffer wrap(char[] array) {
        return wrap(array, 0, array.length);
    }

    public int read(CharBuffer target) throws java.io.IOException {
        int size = target.remaining();
        int left = remaining();
        if (left == 0) return -1;
        int count = Math.min(left, size);
        int end = limit();
        if (size < left) limit(position() + count);
        try {
            if (count > 0) target.put(this);
        } finally {
            limit(end);
        }
        return count;
    }

    public static CharBuffer wrap(CharSequence csq, int start, int end) {
        return CharsOfText.of(csq, start, end);
    }

    public static CharBuffer wrap(CharSequence csq) {
        return wrap(csq, 0, csq.length());
    }

    public abstract CharBuffer slice();

    public abstract CharBuffer slice(int index, int length);

    public abstract CharBuffer duplicate();

    public abstract CharBuffer asReadOnlyBuffer();

    public abstract char get();

    public abstract CharBuffer put(char value);

    public abstract char get(int index);

    public abstract CharBuffer put(int index, char value);

    public CharBuffer get(char[] dst, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, dst.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferUnderflowException();
        copyTo(pos, dst, offset, length);
        position(pos + length);
        return this;
    }

    public CharBuffer get(char[] dst) {
        return get(dst, 0, dst.length);
    }

    public CharBuffer get(int index, char[] dst, int offset, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, dst.length);
        copyTo(index, dst, offset, length);
        return this;
    }

    public CharBuffer get(int index, char[] dst) {
        return get(index, dst, 0, dst.length);
    }

    private void copyTo(int index, char[] dst, int offset, int length) {
        if (hb != null) {
            System.arraycopy(hb, this.offset + index, dst, offset, length);
        } else {
            for (int i = 0; i < length; i++) dst[offset + i] = at(index + i);
        }
    }

    private void copyFrom(int index, char[] src, int offset, int length) {
        if (hb != null) {
            System.arraycopy(src, offset, hb, this.offset + index, length);
        } else {
            for (int i = 0; i < length; i++) at(index + i, src[offset + i]);
        }
    }

    /** Both can have the same storage. */
    private void copyFrom(int index, CharBuffer src, int from, int length) {
        if (src.hb != null) {
            copyFrom(index, src.hb, src.offset + from, length);
        } else {
            char[] some = new char[length];
            src.copyTo(from, some, 0, length);
            copyFrom(index, some, 0, length);
        }
    }

    public CharBuffer put(CharBuffer src) {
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

    public CharBuffer put(int index, CharBuffer src, int offset, int length) {
        if (hb != null) writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.limit());
        writable();
        copyFrom(index, src, offset, length);
        return this;
    }

    public CharBuffer put(char[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(offset, length, src.length);
        int pos = position();
        if (length > limit() - pos) throw new BufferOverflowException();
        copyFrom(pos, src, offset, length);
        position(pos + length);
        return this;
    }

    public final CharBuffer put(char[] src) {
        return put(src, 0, src.length);
    }

    public CharBuffer put(int index, char[] src, int offset, int length) {
        writable();
        Objects.checkFromIndexSize(index, length, limit());
        Objects.checkFromIndexSize(offset, length, src.length);
        copyFrom(index, src, offset, length);
        return this;
    }

    public CharBuffer put(int index, char[] src) {
        return put(index, src, 0, src.length);
    }

    public CharBuffer put(String src, int start, int end) {
        if (hb != null) writable();
        Objects.checkFromIndexSize(start, end - start, src.length());
        writable();
        int pos = position();
        if (end - start > limit() - pos) throw new BufferOverflowException();
        for (int i = start; i < end; i++) at(pos++, src.charAt(i));
        position(pos);
        return this;
    }

    public final CharBuffer put(String src) {
        return put(src, 0, src.length());
    }

    public final boolean hasArray() {
        return hb != null && !isReadOnly();
    }

    public final char[] array() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return hb;
    }

    public final int arrayOffset() {
        if (hb == null) throw new UnsupportedOperationException();
        if (isReadOnly()) throw new ReadOnlyBufferException();
        return offset;
    }

    public final CharBuffer position(int newPosition) {
        super.position(newPosition);
        return this;
    }

    public final CharBuffer limit(int newLimit) {
        super.limit(newLimit);
        return this;
    }

    public final CharBuffer mark() {
        super.mark();
        return this;
    }

    public final CharBuffer reset() {
        super.reset();
        return this;
    }

    public final CharBuffer clear() {
        super.clear();
        return this;
    }

    public final CharBuffer flip() {
        super.flip();
        return this;
    }

    public final CharBuffer rewind() {
        super.rewind();
        return this;
    }

    public abstract CharBuffer compact();

    public abstract boolean isDirect();

    public int hashCode() {
        int hash = 1;
        int pos = position();
        for (int i = limit() - 1; i >= pos; i--) hash = 31 * hash + (int) at(i);
        return hash;
    }

    public boolean equals(Object ob) {
        if (this == ob) return true;
        if (!(ob instanceof CharBuffer)) return false;
        CharBuffer that = (CharBuffer) ob;
        return remaining() == that.remaining() && mismatch(that) < 0;
    }

    public int compareTo(CharBuffer that) {
        int i = mismatch(that);
        if (i < 0 || i >= remaining() || i >= that.remaining()) return remaining() - that.remaining();
        char a = at(position() + i);
        char b = that.at(that.position() + i);
        return Character.compare(a, b);
    }

    public int mismatch(CharBuffer that) {
        int pos = position();
        int other = that.position();
        int length = Math.min(limit() - pos, that.limit() - other);
        for (int i = 0; i < length; i++) {
            char a = at(pos + i);
            char b = that.at(other + i);
            if (a != b) return i;
        }
        return limit() - pos == that.limit() - other ? -1 : length;
    }

    public String toString() {
        return toString(position(), limit());
    }

    abstract String toString(int start, int end);

    public final int length() {
        return remaining();
    }

    public final boolean isEmpty() {
        return remaining() == 0;
    }

    public final char charAt(int index) {
        return get(position() + checkIndex(index, 1));
    }

    public abstract CharBuffer subSequence(int start, int end);

    public CharBuffer append(CharSequence csq) {
        return csq == null ? put("null") : put(csq.toString());
    }

    public CharBuffer append(CharSequence csq, int start, int end) {
        CharSequence cs = csq == null ? "null" : csq;
        return put(cs.subSequence(start, end).toString());
    }

    public CharBuffer append(char c) {
        return put(c);
    }

    public IntStream chars() {
        return StreamSupport.intStream(() -> IntStream.range(position(), limit()).map(this::at).spliterator(), 0, false);
    }

    public abstract ByteOrder order();

}
