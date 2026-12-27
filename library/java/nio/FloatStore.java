package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
final class FloatStore extends FloatBuffer {
    /** Null if the values are in an array of their own type. */
    private final byte[] bytes;
    private final boolean big;
    private final boolean direct;
    private final boolean readOnly;

    FloatStore(float[] hb, byte[] bytes, boolean big, boolean direct, boolean readOnly, int mark, int pos, int lim, int cap, int offset) {
        super(mark, pos, lim, cap, hb, offset);
        this.bytes = bytes;
        this.big = big;
        this.direct = direct;
        this.readOnly = readOnly;
    }

    static FloatStore of(float[] buf, int off, int len) {
        if (off < 0 || len < 0 || len > buf.length - off) throw new IndexOutOfBoundsException();
        return new FloatStore(buf, null, false, false, false, -1, off, off + len, buf.length, 0);
    }

    private FloatStore with(int mark, int pos, int lim, int cap, int index, boolean readOnly) {
        return new FloatStore(hb, bytes, big, direct, readOnly, mark, pos, lim, cap, offset + (hb != null ? index : index * 4));
    }

    float at(int index) {
        return hb != null ? hb[offset + index] : Numbers.getFloat(bytes, offset + index * 4, big);
    }

    void at(int index, float value) {
        if (hb != null) hb[offset + index] = value;
        else Numbers.putFloat(bytes, offset + index * 4, value, big);
    }

    public FloatBuffer slice() {
        int length = remaining();
        return with(-1, 0, length, length, position(), readOnly);
    }

    public FloatBuffer slice(int index, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        return with(-1, 0, length, length, index, readOnly);
    }

    public FloatBuffer duplicate() {
        return with(markValue(), position(), limit(), capacity(), 0, readOnly);
    }

    public FloatBuffer asReadOnlyBuffer() {
        return with(markValue(), position(), limit(), capacity(), 0, true);
    }

    public float get() {
        return at(nextGetIndex(1));
    }

    public float get(int index) {
        return at(checkIndex(index, 1));
    }

    public FloatBuffer put(float value) {
        writable();
        at(nextPutIndex(1), value);
        return this;
    }

    public FloatBuffer put(int index, float value) {
        writable();
        at(checkIndex(index, 1), value);
        return this;
    }

    public FloatBuffer compact() {
        writable();
        int pos = position();
        int left = remaining();
        if (hb != null) System.arraycopy(hb, offset + pos, hb, offset, left);
        else System.arraycopy(bytes, offset + pos * 4, bytes, offset, left * 4);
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
        if (hb != null) return "HeapFloatBuffer" + end;
        return direct ? "DirectFloatBuffer" + end + (big ? "S" : "U") : "ByteBufferAsFloatBuffer" + end + (big ? "B" : "L");
    }
}
