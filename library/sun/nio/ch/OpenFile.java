package sun.nio.ch;

import java.io.IOException;

/**
 * The number that the system has for an open file, and what one can do with it, in src/runtime.c. A stream and its
 * channel share it. A negative result is the number of an error with a minus.
 */
public final class OpenFile {
    /** -1 if it is closed. */
    public int number;

    public OpenFile(int number) {
        this.number = number;
    }

    public void close() throws IOException {
        int old = number;
        number = -1;
        if (old >= 0) done(close(old));
    }

    public static long done(long result) throws IOException {
        if (result < 0) throw new IOException(problem((int) -result));
        return result;
    }

    public static native int close(int file);

    public static native int sync(int file);

    /** 0 at the end of the file. */
    public static native int read(int file, byte[] bytes, int off, int len);

    /** Writes everything, or fails. */
    public static native int write(int file, byte[] bytes, int off, int len);

    /** The place where the file is stays. */
    public static native int readAt(int file, byte[] bytes, int off, int len, long at);

    public static native int writeAt(int file, byte[] bytes, int off, int len, long at);

    /** Moves from where the file is, and returns the place from the start. */
    public static native long move(int file, long by);

    public static native long seek(int file, long to);

    public static native long length(int file);

    public static native int setLength(int file, long length);

    /** The disk of the file and its number there. */
    static native int identity(int file, long[] into);

    /** Gives a part back if `kind` is 0, or takes it, shared if it is 1. 0 if another program has it. */
    static native int lock(int file, long from, long size, int kind, boolean waits);

    private static native String problem(int error);
}
