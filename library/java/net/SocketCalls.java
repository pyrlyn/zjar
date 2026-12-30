package java.net;

/** The connections of the system, in src/runtime.c. All answer with the number of an error with a minus, if there is one. */
final class SocketCalls {
    /** There was no more time. */
    static final int LATE = -1000;
    /** Another thread closed the connection. */
    static final int CLOSED = -1001;

    private SocketCalls() {}

    static native int open(boolean server);

    static native int bind(int file, byte[] address, int scope, int port);

    static native int listen(int file, int backlog);

    /** Here and below, 0 milliseconds are no limit. */
    static native int connect(int file, byte[] address, int scope, int port, int millis);

    static native int accept(int file, int millis);

    /** Returns 0 at the end. */
    static native int read(int file, byte[] bytes, int offset, int count, int millis);

    static native int write(int file, byte[] bytes, int offset, int count);

    static native int urgent(int file, int data);

    static native int available(int file);

    static native int shutdown(int file, boolean output);

    static native void close(int file);

    /** Writes the size of the address, its bytes, and the four of its scope and of its port. */
    static native int address(int file, byte[] found);

    static native int option(int file, int option);

    static native int setOption(int file, int option, int value);

    static native String problem(int error);
}
