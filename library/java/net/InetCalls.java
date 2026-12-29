package java.net;

/** What the system knows about names and addresses, in src/runtime.c. */
final class InetCalls {
    private InetCalls() {}

    /**
     * Writes the addresses with this name: for each its size, its bytes and the four of its scope. Returns how many bytes
     * that takes, which can be more than there are, or the number of the error with a minus.
     */
    static native int find(String name, byte[] found);

    static native String problem(int error);

    /** The name of the address, or null. */
    static native String name(byte[] address, int scope);

    static native String ownName();

    /** The number of a network interface, or 0 if there is none with that name. */
    static native int scope(String name);
}
