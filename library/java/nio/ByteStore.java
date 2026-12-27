package java.nio;

import java.util.Objects;

/** Made by scripts/Buffers.java. Do not edit. */
final class ByteStore extends ByteBuffer {
    private final byte[] bytes;
    private final boolean direct;
    private final boolean readOnly;

    ByteStore(byte[] bytes, boolean direct, boolean readOnly, int mark, int pos, int lim, int cap, int offset) {
        super(mark, pos, lim, cap, direct ? null : bytes, offset);
        this.bytes = bytes;
        this.direct = direct;
        this.readOnly = readOnly;
    }

    static ByteStore of(byte[] buf, int off, int len) {
        if (off < 0 || len < 0 || len > buf.length - off) throw new IndexOutOfBoundsException();
        return new ByteStore(buf, false, false, -1, off, off + len, buf.length, 0);
    }

    private ByteStore with(int mark, int pos, int lim, int cap, int index, boolean readOnly) {
        return new ByteStore(bytes, direct, readOnly, mark, pos, lim, cap, offset + index);
    }

    byte at(int index) {
        return bytes[offset + index];
    }

    void at(int index, byte value) {
        bytes[offset + index] = value;
    }

    public ByteBuffer slice() {
        int length = remaining();
        return with(-1, 0, length, length, position(), readOnly);
    }

    public ByteBuffer slice(int index, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        return with(-1, 0, length, length, index, readOnly);
    }

    public ByteBuffer duplicate() {
        return with(markValue(), position(), limit(), capacity(), 0, readOnly);
    }

    public ByteBuffer asReadOnlyBuffer() {
        return with(markValue(), position(), limit(), capacity(), 0, true);
    }

    public byte get() {
        return at(nextGetIndex(1));
    }

    public byte get(int index) {
        return at(checkIndex(index, 1));
    }

    public ByteBuffer put(byte value) {
        writable();
        at(nextPutIndex(1), value);
        return this;
    }

    public ByteBuffer put(int index, byte value) {
        writable();
        at(checkIndex(index, 1), value);
        return this;
    }

    public ByteBuffer compact() {
        writable();
        int pos = position();
        int left = remaining();
        System.arraycopy(bytes, offset + pos, bytes, offset, left);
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

    String kind() {
        return (direct ? "DirectByteBuffer" : "HeapByteBuffer") + (readOnly ? "R" : "");
    }

    public char getChar() {
        return Numbers.getChar(bytes, offset + nextGetIndex(2), bigEndian);
    }

    public char getChar(int index) {
        return Numbers.getChar(bytes, offset + checkIndex(index, 2), bigEndian);
    }

    public ByteBuffer putChar(char value) {
        writable();
        Numbers.putChar(bytes, offset + nextPutIndex(2), value, bigEndian);
        return this;
    }

    public ByteBuffer putChar(int index, char value) {
        writable();
        Numbers.putChar(bytes, offset + checkIndex(index, 2), value, bigEndian);
        return this;
    }

    public CharBuffer asCharBuffer() {
        int count = remaining() / 2;
        return new CharStore(null, bytes, bigEndian, direct, readOnly, -1, 0, count, count, offset + position());
    }

    public short getShort() {
        return Numbers.getShort(bytes, offset + nextGetIndex(2), bigEndian);
    }

    public short getShort(int index) {
        return Numbers.getShort(bytes, offset + checkIndex(index, 2), bigEndian);
    }

    public ByteBuffer putShort(short value) {
        writable();
        Numbers.putShort(bytes, offset + nextPutIndex(2), value, bigEndian);
        return this;
    }

    public ByteBuffer putShort(int index, short value) {
        writable();
        Numbers.putShort(bytes, offset + checkIndex(index, 2), value, bigEndian);
        return this;
    }

    public ShortBuffer asShortBuffer() {
        int count = remaining() / 2;
        return new ShortStore(null, bytes, bigEndian, direct, readOnly, -1, 0, count, count, offset + position());
    }

    public int getInt() {
        return Numbers.getInt(bytes, offset + nextGetIndex(4), bigEndian);
    }

    public int getInt(int index) {
        return Numbers.getInt(bytes, offset + checkIndex(index, 4), bigEndian);
    }

    public ByteBuffer putInt(int value) {
        writable();
        Numbers.putInt(bytes, offset + nextPutIndex(4), value, bigEndian);
        return this;
    }

    public ByteBuffer putInt(int index, int value) {
        writable();
        Numbers.putInt(bytes, offset + checkIndex(index, 4), value, bigEndian);
        return this;
    }

    public IntBuffer asIntBuffer() {
        int count = remaining() / 4;
        return new IntStore(null, bytes, bigEndian, direct, readOnly, -1, 0, count, count, offset + position());
    }

    public long getLong() {
        return Numbers.getLong(bytes, offset + nextGetIndex(8), bigEndian);
    }

    public long getLong(int index) {
        return Numbers.getLong(bytes, offset + checkIndex(index, 8), bigEndian);
    }

    public ByteBuffer putLong(long value) {
        writable();
        Numbers.putLong(bytes, offset + nextPutIndex(8), value, bigEndian);
        return this;
    }

    public ByteBuffer putLong(int index, long value) {
        writable();
        Numbers.putLong(bytes, offset + checkIndex(index, 8), value, bigEndian);
        return this;
    }

    public LongBuffer asLongBuffer() {
        int count = remaining() / 8;
        return new LongStore(null, bytes, bigEndian, direct, readOnly, -1, 0, count, count, offset + position());
    }

    public float getFloat() {
        return Numbers.getFloat(bytes, offset + nextGetIndex(4), bigEndian);
    }

    public float getFloat(int index) {
        return Numbers.getFloat(bytes, offset + checkIndex(index, 4), bigEndian);
    }

    public ByteBuffer putFloat(float value) {
        writable();
        Numbers.putFloat(bytes, offset + nextPutIndex(4), value, bigEndian);
        return this;
    }

    public ByteBuffer putFloat(int index, float value) {
        writable();
        Numbers.putFloat(bytes, offset + checkIndex(index, 4), value, bigEndian);
        return this;
    }

    public FloatBuffer asFloatBuffer() {
        int count = remaining() / 4;
        return new FloatStore(null, bytes, bigEndian, direct, readOnly, -1, 0, count, count, offset + position());
    }

    public double getDouble() {
        return Numbers.getDouble(bytes, offset + nextGetIndex(8), bigEndian);
    }

    public double getDouble(int index) {
        return Numbers.getDouble(bytes, offset + checkIndex(index, 8), bigEndian);
    }

    public ByteBuffer putDouble(double value) {
        writable();
        Numbers.putDouble(bytes, offset + nextPutIndex(8), value, bigEndian);
        return this;
    }

    public ByteBuffer putDouble(int index, double value) {
        writable();
        Numbers.putDouble(bytes, offset + checkIndex(index, 8), value, bigEndian);
        return this;
    }

    public DoubleBuffer asDoubleBuffer() {
        int count = remaining() / 8;
        return new DoubleStore(null, bytes, bigEndian, direct, readOnly, -1, 0, count, count, offset + position());
    }
}
