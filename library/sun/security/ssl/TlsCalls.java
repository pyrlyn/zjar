package sun.security.ssl;

/** The TLS of the system, in src/tls.c. None of these waits. What a connection is comes from `open`. */
final class TlsCalls {
    /** Needs more from the server first. */
    static final int WAITS = -9803;
    /** The server said that this is the end. */
    static final int ENDED = -9805;
    /** The end came without a word. */
    static final int CUT = -9816;
    /** The handshake stops here once, for `check`. */
    static final int CHECKS = -9841;

    private TlsCalls() {}

    /** With the name to tell the server, or null. Returns 0 if the system has no TLS. */
    static native long open(String name);

    static native void free(long tls);

    /** This one, `read` and `write` return one of the numbers above or another one below 0 for a problem. */
    static native int handshake(long tls);

    /** Of what `feed` brought. */
    static native int read(long tls, byte[] bytes, int offset, int count);

    /** For `take`. Returns 0. */
    static native int write(long tls, byte[] bytes, int offset, int count);

    /** Says that this is the end, for `take`. */
    static native void end(long tls);

    /** What the server sent, or a count of -1 at its end. */
    static native void feed(long tls, byte[] bytes, int count);

    /** What to send to the server. Returns how much, or 0. */
    static native int take(long tls, byte[] bytes);

    static native int suite(long tls);

    /** The one with that number that the server sent, if there is room. Returns its size, or 0. */
    static native int certificate(long tls, int number, byte[] bytes);

    /** With certificates to trust, or null for those of the system. Each has its size in four bytes before it. Then with a name or null. */
    static native int check(long tls, byte[] anchors, String name);
}
