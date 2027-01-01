package java.nio.file;

import java.io.IOException;

/**
 * What the system does with paths, in src/runtime.c. A negative result is the number of an error with a minus, and so
 * is what `error` gets if there is no text. Paths are as UnixPath has them, without a null character.
 */
final class PathCalls {
    static final int READ = 1, WRITE = 2, APPEND = 4, TRUNCATE = 8, CREATE = 16, CREATE_NEW = 32, SYNC = 64, DSYNC = 128,
        NO_FOLLOW = 256;
    static final int MAKE = 0, REMOVE_DIRECTORY = 1, REMOVE = 2, SET_MODE = 3;
    static final int RENAME = 0, LINK = 1, SYMBOLIC_LINK = 2;
    /** Where `state` puts what it finds. A time is in seconds and the nanoseconds after them. */
    static final int MODE = 0, SIZE = 1, MODIFIED = 2, ACCESSED = 4, CREATED = 6, DEVICE = 8, NODE = 9,
        USER = 10, OF_GROUP = 11, LINKS = 12, SPECIAL = 13, CHANGED = 14, STATE = 16;
    static final int PERMISSIONS = 0, OWNER = 1, GROUP = 2;
    static final int NO_SUCH_FILE = 2, NO_ACCESS = 13, EXISTS = 17, OTHER_DEVICE = 18, NO_DIRECTORY = 20, IS_DIRECTORY = 21,
        INVALID = 22, LOOP = 62, NOT_EMPTY = 66;

    private PathCalls() {}

    static native int open(String path, int how, int mode);

    static native int close(int file);

    /** 0 at the end of the file. */
    static native int read(int file, byte[] bytes, int off, int len);

    /** Writes everything, or fails. */
    static native int write(int file, byte[] bytes, int off, int len);

    /** Moves from where the file is, and returns the place from the start. */
    static native long move(int file, long by);

    static native long size(int file);

    static native int state(String path, boolean follow, long[] into);

    /** Whether the program may read (4), write (2) or execute (1), or 0 for whether there is such a file. */
    static native int access(String path, int what);

    static native int change(String path, int what, int mode);

    /** Sets one of the numbers above. Without following it can only change a link's owner and group. */
    static native int set(String path, int what, int value, boolean follow);

    /** The time of the last access and then that of the last change, as `state` has them. */
    static native int times(String path, boolean follow, long[] times);

    static native int both(String from, String to, int what);

    /** The names in a directory, each with a slash after it. */
    static native String names(String path, int[] error);

    /** What a symbolic link has. */
    static native String target(String path, int[] error);

    /** The path without links. */
    static native String real(String path, int[] error);

    /** Characters with their marks apart, as macOS has names, or both in one. */
    static native String marks(String text, boolean apart);

    /** What macOS says that files with this after the last dot of their names have, or null. */
    static native String contentType(String after);

    static native String problem(int error);

    static IOException exception(int result, Path path) {
        return exception(result, path, null);
    }

    static IOException exception(int result, Path path, Path other) {
        String file = path.toString(), second = other == null ? null : other.toString();
        switch (-result) {
            case NO_ACCESS: return new AccessDeniedException(file, second, null);
            case NO_SUCH_FILE: return new NoSuchFileException(file, second, null);
            case EXISTS: return new FileAlreadyExistsException(file, second, null);
            case LOOP: return new FileSystemException(file, second, problem(LOOP) + " or unable to access attributes of symbolic link");
            default: return new FileSystemException(file, second, problem(-result));
        }
    }

    static void done(int result, Path path) throws IOException {
        if (result < 0) throw exception(result, path);
    }
}
