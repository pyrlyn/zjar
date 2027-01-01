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
    /** It stops before that if the server asks who the client is, for `identify`. */
    static final int ASKS = -9842;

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

    /** How the server asked who the client is, if there is room. Returns its size, or 0. */
    static native int request(long tls, byte[] bytes);

    /** Who the client is: certificates in a DER sequence, and the private key. Returns 0 or an error. */
    static native int identify(long tls, byte[] chain, byte[] key, boolean isRsa);

    /** Whether the system trusts the server, and for that name if it is not null. */
    static native int check(long tls, String name);
}
