package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
final class DoubleStore extends DoubleBuffer {
    /** Null if the values are in an array of their own type. */
    private final byte[] bytes;
    private final boolean big;
    private final boolean direct;
    private final boolean readOnly;

    DoubleStore(double[] hb, byte[] bytes, boolean big, boolean direct, boolean readOnly, int mark, int pos, int lim, int cap, int offset) {
        super(mark, pos, lim, cap, hb, offset);
        this.bytes = bytes;
        this.big = big;
        this.direct = direct;
        this.readOnly = readOnly;
    }

    static DoubleStore of(double[] buf, int off, int len) {
        if (off < 0 || len < 0 || len > buf.length - off) throw new IndexOutOfBoundsException();
        return new DoubleStore(buf, null, false, false, false, -1, off, off + len, buf.length, 0);
    }

    private DoubleStore with(int mark, int pos, int lim, int cap, int index, boolean readOnly) {
        return new DoubleStore(hb, bytes, big, direct, readOnly, mark, pos, lim, cap, offset + (hb != null ? index : index * 8));
    }

    double at(int index) {
        return hb != null ? hb[offset + index] : Numbers.getDouble(bytes, offset + index * 8, big);
    }

    void at(int index, double value) {
        if (hb != null) hb[offset + index] = value;
        else Numbers.putDouble(bytes, offset + index * 8, value, big);
    }

    public DoubleBuffer slice() {
        int length = remaining();
        return with(-1, 0, length, length, position(), readOnly);
    }

    public DoubleBuffer slice(int index, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        return with(-1, 0, length, length, index, readOnly);
    }

    public DoubleBuffer duplicate() {
        return with(markValue(), position(), limit(), capacity(), 0, readOnly);
    }

    public DoubleBuffer asReadOnlyBuffer() {
        return with(markValue(), position(), limit(), capacity(), 0, true);
    }

    public double get() {
        return at(nextGetIndex(1));
    }

    public double get(int index) {
        return at(checkIndex(index, 1));
    }

    public DoubleBuffer put(double value) {
        writable();
        at(nextPutIndex(1), value);
        return this;
    }

    public DoubleBuffer put(int index, double value) {
        writable();
        at(checkIndex(index, 1), value);
        return this;
    }

    public DoubleBuffer compact() {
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
        if (hb != null) return "HeapDoubleBuffer" + end;
        return direct ? "DirectDoubleBuffer" + end + (big ? "S" : "U") : "ByteBufferAsDoubleBuffer" + end + (big ? "B" : "L");
    }
}
