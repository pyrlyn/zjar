package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
final class CharStore extends CharBuffer {
    /** Null if the values are in an array of their own type. */
    private final byte[] bytes;
    private final boolean big;
    private final boolean direct;
    private final boolean readOnly;

    CharStore(char[] hb, byte[] bytes, boolean big, boolean direct, boolean readOnly, int mark, int pos, int lim, int cap, int offset) {
        super(mark, pos, lim, cap, hb, offset);
        this.bytes = bytes;
        this.big = big;
        this.direct = direct;
        this.readOnly = readOnly;
    }

    static CharStore of(char[] buf, int off, int len) {
        if (off < 0 || len < 0 || len > buf.length - off) throw new IndexOutOfBoundsException();
        return new CharStore(buf, null, false, false, false, -1, off, off + len, buf.length, 0);
    }

    private CharStore with(int mark, int pos, int lim, int cap, int index, boolean readOnly) {
        return new CharStore(hb, bytes, big, direct, readOnly, mark, pos, lim, cap, offset + (hb != null ? index : index * 2));
    }

    char at(int index) {
        return hb != null ? hb[offset + index] : Numbers.getChar(bytes, offset + index * 2, big);
    }

    void at(int index, char value) {
        if (hb != null) hb[offset + index] = value;
        else Numbers.putChar(bytes, offset + index * 2, value, big);
    }

    public CharBuffer slice() {
        int length = remaining();
        return with(-1, 0, length, length, position(), readOnly);
    }

    public CharBuffer slice(int index, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        return with(-1, 0, length, length, index, readOnly);
    }

    public CharBuffer duplicate() {
        return with(markValue(), position(), limit(), capacity(), 0, readOnly);
    }

    public CharBuffer asReadOnlyBuffer() {
        return with(markValue(), position(), limit(), capacity(), 0, true);
    }

    public CharBuffer subSequence(int start, int end) {
        int pos = position();
        Objects.checkFromToIndex(start, end, limit() - pos);
        return with(-1, pos + start, pos + end, capacity(), 0, readOnly);
    }

    String toString(int start, int end) {
        if (hb != null) return new String(hb, offset + start, end - start);
        char[] text = new char[end - start];
        for (int i = start; i < end; i++) text[i - start] = at(i);
        return new String(text);
    }

    public char get() {
        return at(nextGetIndex(1));
    }

    public char get(int index) {
        return at(checkIndex(index, 1));
    }

    public CharBuffer put(char value) {
        writable();
        at(nextPutIndex(1), value);
        return this;
    }

    public CharBuffer put(int index, char value) {
        writable();
        at(checkIndex(index, 1), value);
        return this;
    }

    public CharBuffer compact() {
        writable();
        int pos = position();
        int left = remaining();
        if (hb != null) System.arraycopy(hb, offset + pos, hb, offset, left);
        else System.arraycopy(bytes, offset + pos * 2, bytes, offset, left * 2);
        position(left);
        limit(capacity());
        discardMark();
        return this;
    }

    public boolean isDirect() {
        return direct;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public ByteOrder order() {
        return hb == null && big ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
    }

}
