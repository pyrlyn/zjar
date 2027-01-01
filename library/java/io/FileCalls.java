package java.io;

/**
 * What the system does with files, in src/runtime.c. A negative result is the number of an error with a minus. A path
 * without a null character is needed.
 */
final class FileCalls {
    static final int READ = 0, WRITE = 1, APPEND = 2, CREATE = 3, READ_WRITE = 4, READ_WRITE_SYNC = 5, READ_WRITE_DATA_SYNC = 6;
    static final int KIND = 0, LENGTH = 1, MODIFIED = 2, MODE = 3, TOTAL_SPACE = 4, FREE_SPACE = 5, USABLE_SPACE = 6;
    static final int NOTHING = 0, OTHER = 1, REGULAR = 2, DIRECTORY = 3;
    static final int MAKE = 0, REMOVE = 1, SET_MODE = 2, SET_MODIFIED = 3, REMOVE_AT_EXIT = 4;
    static final int EXISTS = 17;

    private FileCalls() {}

    static native int open(String path, int how);

    /** The standard input, output and error stay open, but with nothing in them. */
    static native int close(int file);

    static native int sync(int file);

    /** 0 at the end of the file. */
    static native int read(int file, byte[] bytes, int off, int len);

    /** Writes everything, or fails. */
    static native int write(int file, byte[] bytes, int off, int len);

    /** Moves from where the file is, and returns the place from the start. */
    static native long move(int file, long by);

    /** Moves to a place, and returns it. */
    static native long seek(int file, long to);

    static native long length(int file);

    static native int setLength(int file, long length);

    static native int available(int file);

    /** One of the numbers above. It is 0 if there is no such file. */
    static native long state(String path, int which);

    /** Whether the program may read (4), write (2) or execute (1). */
    static native boolean may(String path, int what);

    /** Does one of the above, with the mode or the time in milliseconds. */
    static native int change(String path, int what, long value);

    static native int rename(String from, String to);

    /** The names in a directory, each with a slash after it, or null. */
    static native String names(String path);

    /** The path without links, or null if there is no such file. */
    static native String real(String path);

    static native String problem(int error);

    static FileDescriptor opened(File file, int how) throws FileNotFoundException {
        if (file == null) throw new NullPointerException();
        String path = file.getPath();
        if (file.isInvalid()) throw new FileNotFoundException("Invalid file path");
        int result = open(path, how);
        if (result < 0) throw new FileNotFoundException(path + " (" + problem(-result) + ")");
        return new FileDescriptor(result);
    }

    /** What a call returns that gives a place in a file. */
    static long place(long result) throws IOException {
        if (result < 0) throw new IOException(problem((int) -result));
        return result;
    }

    static int done(int result) throws IOException {
        if (result < 0) throw new IOException(problem(-result));
        return result;
    }
}
