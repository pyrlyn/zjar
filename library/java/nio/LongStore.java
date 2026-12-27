package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
final class LongStore extends LongBuffer {
    /** Null if the values are in an array of their own type. */
    private final byte[] bytes;
    private final boolean big;
    private final boolean direct;
    private final boolean readOnly;

    LongStore(long[] hb, byte[] bytes, boolean big, boolean direct, boolean readOnly, int mark, int pos, int lim, int cap, int offset) {
        super(mark, pos, lim, cap, hb, offset);
        this.bytes = bytes;
        this.big = big;
        this.direct = direct;
        this.readOnly = readOnly;
    }

    static LongStore of(long[] buf, int off, int len) {
        if (off < 0 || len < 0 || len > buf.length - off) throw new IndexOutOfBoundsException();
        return new LongStore(buf, null, false, false, false, -1, off, off + len, buf.length, 0);
    }

    private LongStore with(int mark, int pos, int lim, int cap, int index, boolean readOnly) {
        return new LongStore(hb, bytes, big, direct, readOnly, mark, pos, lim, cap, offset + (hb != null ? index : index * 8));
    }

    long at(int index) {
        return hb != null ? hb[offset + index] : Numbers.getLong(bytes, offset + index * 8, big);
    }

    void at(int index, long value) {
        if (hb != null) hb[offset + index] = value;
        else Numbers.putLong(bytes, offset + index * 8, value, big);
    }

    public LongBuffer slice() {
        int length = remaining();
        return with(-1, 0, length, length, position(), readOnly);
    }

    public LongBuffer slice(int index, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        return with(-1, 0, length, length, index, readOnly);
    }

    public LongBuffer duplicate() {
        return with(markValue(), position(), limit(), capacity(), 0, readOnly);
    }

    public LongBuffer asReadOnlyBuffer() {
        return with(markValue(), position(), limit(), capacity(), 0, true);
    }

    public long get() {
        return at(nextGetIndex(1));
    }

    public long get(int index) {
        return at(checkIndex(index, 1));
    }

    public LongBuffer put(long value) {
        writable();
        at(nextPutIndex(1), value);
        return this;
    }

    public LongBuffer put(int index, long value) {
        writable();
        at(checkIndex(index, 1), value);
        return this;
    }

    public LongBuffer compact() {
        writable();
        int pos = position();
        int left = remaining();
        if (hb != null) System.arraycopy(hb, offset + pos, hb, offset, left);
        else System.arraycopy(bytes, offset + pos * 8, bytes, offset, left * 8);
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
        if (hb != null) return "HeapLongBuffer" + end;
        return direct ? "DirectLongBuffer" + end + (big ? "S" : "U") : "ByteBufferAsLongBuffer" + end + (big ? "B" : "L");
    }
}
