package java.io;

public class DataOutputStream extends FilterOutputStream implements DataOutput {
    protected int written;
    /** Holds a number while it is written. */
    private final byte[] bytes = new byte[8];
    /** Holds a text. */
    private byte[] text = {};

    public DataOutputStream(OutputStream out) {
        super(out);
    }

    private void count(int more) {
        written = written + more < 0 ? Integer.MAX_VALUE : written + more;
    }

    public synchronized void write(int b) throws IOException {
        out.write(b);
        count(1);
    }

    public synchronized void write(byte[] b, int off, int len) throws IOException {
        out.write(b, off, len);
        count(len);
    }

    public void flush() throws IOException {
        out.flush();
    }

    public final void writeBoolean(boolean v) throws IOException {
        writeByte(v ? 1 : 0);
    }

    public final void writeByte(int v) throws IOException {
        out.write(v);
        count(1);
    }

    public final void writeShort(int v) throws IOException {
        bytes[0] = (byte) (v >>> 8);
        bytes[1] = (byte) v;
        out.write(bytes, 0, 2);
        count(2);
    }

    public final void writeChar(int v) throws IOException {
        writeShort(v);
    }

    public final void writeInt(int v) throws IOException {
        for (int i = 0; i < 4; i++) bytes[i] = (byte) (v >>> 24 - 8 * i);
        out.write(bytes, 0, 4);
        count(4);
    }

    public final void writeLong(long v) throws IOException {
        for (int i = 0; i < 8; i++) bytes[i] = (byte) (v >>> 56 - 8 * i);
        out.write(bytes, 0, 8);
        count(8);
    }

    public final void writeFloat(float v) throws IOException {
        writeInt(Float.floatToIntBits(v));
    }

    public final void writeDouble(double v) throws IOException {
        writeLong(Double.doubleToLongBits(v));
    }

    public final void writeBytes(String s) throws IOException {
        int length = s.length();
        for (int i = 0; i < length; i++) out.write((byte) s.charAt(i));
        count(length);
    }

    public final void writeChars(String s) throws IOException {
        int length = s.length();
        for (int i = 0; i < length; i++) writeChar(s.charAt(i));
    }

    public final void writeUTF(String str) throws IOException {
        text = ModifiedUtf.encode(str, text);
        write(text, 0, ((text[0] & 0xFF) << 8 | text[1] & 0xFF) + 2);
    }

    public final int size() {
        return written;
    }
}
