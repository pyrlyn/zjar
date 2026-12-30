package java.io;

import java.nio.channels.FileChannel;
import sun.nio.ch.FileChannelImpl;

public class RandomAccessFile implements DataOutput, DataInput, Closeable {
    private final FileDescriptor file;
    private final boolean writes;
    private FileChannel channel;

    public RandomAccessFile(String name, String mode) throws FileNotFoundException {
        this(name == null ? null : new File(name), mode);
    }

    public RandomAccessFile(File file, String mode) throws FileNotFoundException {
        int how;
        if (mode.equals("r")) how = FileCalls.READ;
        else if (mode.equals("rw")) how = FileCalls.READ_WRITE;
        else if (mode.equals("rws")) how = FileCalls.READ_WRITE_SYNC;
        else if (mode.equals("rwd")) how = FileCalls.READ_WRITE_DATA_SYNC;
        else throw new IllegalArgumentException("Illegal mode \"" + mode + "\" must be one of \"r\", \"rw\", \"rws\", or \"rwd\"");
        writes = how != FileCalls.READ;
        this.file = FileCalls.opened(file, how);
    }

    public final FileDescriptor getFD() throws IOException {
        return file;
    }

    public final FileChannel getChannel() {
        synchronized (file) {
            if (channel == null) {
                channel = FileChannelImpl.open(file.file, true, writes, false);
                if (!file.valid()) closeChannel();
            }
            return channel;
        }
    }

    private void closeChannel() {
        try {
            channel.close();
        } catch (IOException e) {
            throw new Error(e);
        }
    }

    public int read() throws IOException {
        byte[] one = new byte[1];
        return FileCalls.done(FileCalls.read(file.open(), one, 0, 1)) == 0 ? -1 : one[0] & 0xFF;
    }

    public int read(byte[] b, int off, int len) throws IOException {
        return some(b, off, len);
    }

    public int read(byte[] b) throws IOException {
        return some(b, 0, b.length);
    }

    private int some(byte[] b, int off, int len) throws IOException {
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        int count = FileCalls.done(FileCalls.read(file.open(), b, off, len));
        return count == 0 ? -1 : count;
    }

    public final void readFully(byte[] b) throws IOException {
        readFully(b, 0, b.length);
    }

    public final void readFully(byte[] b, int off, int len) throws IOException {
        int done = 0;
        do {
            int count = read(b, off + done, len - done);
            if (count < 0) throw new EOFException();
            done += count;
        } while (done < len);
    }

    public int skipBytes(int n) throws IOException {
        if (n <= 0) return 0;
        long from = getFilePointer();
        long to = Math.min(from + n, length());
        seek(to);
        return (int) (to - from);
    }

    public void write(int b) throws IOException {
        all(new byte[] {(byte) b}, 0, 1);
    }

    public void write(byte[] b) throws IOException {
        all(b, 0, b.length);
    }

    public void write(byte[] b, int off, int len) throws IOException {
        all(b, off, len);
    }

    private void all(byte[] b, int off, int len) throws IOException {
        if (b == null) throw new NullPointerException();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return;
        FileCalls.done(FileCalls.write(file.open(), b, off, len));
    }

    public long getFilePointer() throws IOException {
        return FileCalls.place(FileCalls.move(file.open(), 0));
    }

    public void seek(long pos) throws IOException {
        if (pos < 0) throw new IOException("Negative seek offset");
        FileCalls.place(FileCalls.seek(file.open(), pos));
    }

    public long length() throws IOException {
        return FileCalls.place(FileCalls.length(file.open()));
    }

    public void setLength(long newLength) throws IOException {
        long at = getFilePointer();
        FileCalls.done(FileCalls.setLength(file.open(), newLength));
        if (at > newLength) FileCalls.place(FileCalls.seek(file.open(), newLength));
    }

    public void close() throws IOException {
        if (channel != null) channel.close();
        file.close();
    }

    private int next() throws IOException {
        int b = read();
        if (b < 0) throw new EOFException();
        return b;
    }

    public final boolean readBoolean() throws IOException {
        return next() != 0;
    }

    public final byte readByte() throws IOException {
        return (byte) next();
    }

    public final int readUnsignedByte() throws IOException {
        return next();
    }

    public final short readShort() throws IOException {
        return (short) readUnsignedShort();
    }

    public final int readUnsignedShort() throws IOException {
        int high = read();
        int low = read();
        if ((high | low) < 0) throw new EOFException();
        return high << 8 | low;
    }

    public final char readChar() throws IOException {
        return (char) readUnsignedShort();
    }

    public final int readInt() throws IOException {
        int a = read();
        int b = read();
        int c = read();
        int d = read();
        if ((a | b | c | d) < 0) throw new EOFException();
        return a << 24 | b << 16 | c << 8 | d;
    }

    public final long readLong() throws IOException {
        return (long) readInt() << 32 | readInt() & 0xFFFFFFFFL;
    }

    public final float readFloat() throws IOException {
        return Float.intBitsToFloat(readInt());
    }

    public final double readDouble() throws IOException {
        return Double.longBitsToDouble(readLong());
    }

    public final String readLine() throws IOException {
        StringBuilder line = new StringBuilder();
        int c = read();
        if (c < 0) return null;
        for (; c >= 0 && c != '\n'; c = read()) {
            if (c == '\r') {
                long at = getFilePointer();
                if (read() != '\n') seek(at);
                break;
            }
            line.append((char) c);
        }
        return line.toString();
    }

    public final String readUTF() throws IOException {
        return DataInputStream.readUTF(this);
    }

    public final void writeBoolean(boolean v) throws IOException {
        write(v ? 1 : 0);
    }

    public final void writeByte(int v) throws IOException {
        write(v);
    }

    public final void writeShort(int v) throws IOException {
        write(v >>> 8 & 0xFF);
        write(v & 0xFF);
    }

    public final void writeChar(int v) throws IOException {
        writeShort(v);
    }

    public final void writeInt(int v) throws IOException {
        for (int shift = 24; shift >= 0; shift -= 8) write(v >>> shift & 0xFF);
    }

    public final void writeLong(long v) throws IOException {
        for (int shift = 56; shift >= 0; shift -= 8) write((int) (v >>> shift) & 0xFF);
    }

    public final void writeFloat(float v) throws IOException {
        writeInt(Float.floatToIntBits(v));
    }

    public final void writeDouble(double v) throws IOException {
        writeLong(Double.doubleToLongBits(v));
    }

    public final void writeBytes(String s) throws IOException {
        int length = s.length();
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) bytes[i] = (byte) s.charAt(i);
        all(bytes, 0, length);
    }

    public final void writeChars(String s) throws IOException {
        int length = s.length();
        byte[] bytes = new byte[2 * length];
        for (int i = 0; i < length; i++) {
            bytes[2 * i] = (byte) (s.charAt(i) >>> 8);
            bytes[2 * i + 1] = (byte) s.charAt(i);
        }
        all(bytes, 0, bytes.length);
    }

    public final void writeUTF(String str) throws IOException {
        byte[] bytes = ModifiedUtf.encode(str, null);
        write(bytes, 0, bytes.length);
    }
}
