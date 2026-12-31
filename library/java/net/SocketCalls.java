package java.net;

/** The connections of the system, in src/runtime.c. All answer with the number of an error with a minus, if there is one. */
final class SocketCalls {
    /** There was no more time. */
    static final int LATE = -1000;
    /** Another thread closed the connection. */
    static final int CLOSED = -1001;
    /** Instead of the milliseconds: does not wait. */
    static final int AT_ONCE = -1;

    private SocketCalls() {}

    /** With a kind of `Connection`. */
    static native int open(int kind);

    static native int bind(int file, byte[] address, int scope, int port);

    static native int listen(int file, int backlog);

    /** Here and below, 0 milliseconds are no limit. */
    static native int connect(int file, byte[] address, int scope, int port, int millis);

    static native int accept(int file, int millis);

    /** Returns 0 at the end. */
    static native int read(int file, byte[] bytes, int offset, int count, int millis);

    static native int write(int file, byte[] bytes, int offset, int count);

    static native int urgent(int file, int data);

    /** Without an address, to the one it is connected to. */
    static native int send(int file, byte[] bytes, int offset, int count, byte[] address, int scope, int port);

    /** Writes where it is from as `address` does. */
    static native int receive(int file, byte[] bytes, int offset, int count, byte[] from, int millis);

    /** Returns 1 if it has the address on this side again, but no groups. */
    static native int disconnect(int file, byte[] address, int scope, int port);

    /** Joins a group on the network interface with that number, or leaves it. */
    static native int group(int file, byte[] address, int number, boolean join);

    static native int available(int file);

    static native int shutdown(int file, boolean output);

    static native void close(int file);

    /** Writes the size of the address, its bytes, and the four of its scope and of its port. */
    static native int address(int file, byte[] found);

    static native int option(int file, int option);

    static native int setOption(int file, int option, int value);

    static native String problem(int error);
}
