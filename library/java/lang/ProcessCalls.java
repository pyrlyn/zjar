package java.lang;

import java.io.IOException;

/** What the system does with processes, in src/runtime.c. A negative result is the number of an error with a minus. */
final class ProcessCalls {
    private ProcessCalls() {}

    static int done(int result) throws IOException {
        if (result < 0) throw new IOException("error=" + -result + ", " + problem(-result));
        return result;
    }

    /** To read, to write or to append, in this order from 0. */
    static native int open(String path, int how);

    static native int available(int file);

    /** The end to read and the end to write. */
    static native int pipe(int[] ends);

    /**
     * Returns the number of the process. {@code environment} is null for that of this program. The three files become 0,
     * 1 and 2 there, and it gets no other one. If {@code err} is -1, 2 is the same as 1.
     */
    static native int start(String[] command, String[] environment, String directory, int in, int out, int err);

    /** What a child ended with, which one can ask once then, or -1 if it still runs. */
    static native int result(int pid);

    /** Waits until the process ends, an interrupt or the end of the time, if it is not negative. Can return before that. */
    static native void await(int pid, long nanos);

    static native boolean signal(int pid, boolean forcibly);

    /** Puts its parent, when it started and the number of its user there. False if there is no such process. */
    static native boolean find(int pid, long[] into);

    /** The number, parent and start of each process, as far as there is room. Returns how much there is. */
    static native int everyone(long[] into);

    /** The file of the program and the arguments, each with a 0 at the end, or null if the system does not say. */
    static native String command(int pid);

    static native String user(int number);

    /** The number of this program. */
    static native int own();

    /** The time that this program has used, in nanoseconds. */
    static native long used();

    static native String problem(int error);
}
