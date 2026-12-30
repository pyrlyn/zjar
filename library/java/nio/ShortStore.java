package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
final class ShortStore extends ShortBuffer {
    /** Null if the values are in an array of their own type. */
    private final byte[] bytes;
    private final boolean big;
    private final boolean direct;
    private final boolean readOnly;

    ShortStore(short[] hb, byte[] bytes, boolean big, boolean direct, boolean readOnly, int mark, int pos, int lim, int cap, int offset) {
        super(mark, pos, lim, cap, hb, offset);
        this.bytes = bytes;
        this.big = big;
        this.direct = direct;
        this.readOnly = readOnly;
    }

    static ShortStore of(short[] buf, int off, int len) {
        if (off < 0 || len < 0 || len > buf.length - off) throw new IndexOutOfBoundsException();
        return new ShortStore(buf, null, false, false, false, -1, off, off + len, buf.length, 0);
    }

    private ShortStore with(int mark, int pos, int lim, int cap, int index, boolean readOnly) {
        return new ShortStore(hb, bytes, big, direct, readOnly, mark, pos, lim, cap, offset + (hb != null ? index : index * 2));
    }

    short at(int index) {
        return hb != null ? hb[offset + index] : Numbers.getShort(bytes, offset + index * 2, big);
    }

    void at(int index, short value) {
        if (hb != null) hb[offset + index] = value;
        else Numbers.putShort(bytes, offset + index * 2, value, big);
    }

    public ShortBuffer slice() {
        int length = remaining();
        return with(-1, 0, length, length, position(), readOnly);
    }

    public ShortBuffer slice(int index, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        return with(-1, 0, length, length, index, readOnly);
    }

    public ShortBuffer duplicate() {
        return with(markValue(), position(), limit(), capacity(), 0, readOnly);
    }

    public ShortBuffer asReadOnlyBuffer() {
        return with(markValue(), position(), limit(), capacity(), 0, true);
    }

    public short get() {
        return at(nextGetIndex(1));
    }

    public short get(int index) {
        return at(checkIndex(index, 1));
    }

    public ShortBuffer put(short value) {
        writable();
        at(nextPutIndex(1), value);
        return this;
    }

    public ShortBuffer put(int index, short value) {
        writable();
        at(checkIndex(index, 1), value);
        return this;
    }

    public ShortBuffer compact() {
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

    String kind() {
        String end = readOnly ? "R" : "";
        if (hb != null) return "HeapShortBuffer" + end;
        return direct ? "DirectShortBuffer" + end + (big ? "S" : "U") : "ByteBufferAsShortBuffer" + end + (big ? "B" : "L");
    }
}
