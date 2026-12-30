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
    static native String name(byte[] address);

    static native String ownName();

    /** The number of a network interface, or 0 if there is none with that name. */
    static native int scope(String name);

    /**
     * Writes the addresses of the network interfaces, first those of IPv4: for each the four bytes of the number of the
     * interface, the length of the prefix, whether there is an address for all, the size of the address, its bytes,
     * four for the address for all, and the size and the bytes of the name. Returns what `find` does.
     */
    static native int interfaces(byte[] found);

    static final int UP = 0;
    static final int LOOPBACK = 1;
    static final int POINT_TO_POINT = 2;
    static final int MULTICAST = 3;
    /** How long a packet can be. */
    static final int UNIT = 4;

    /** Whether the interface is that, or its unit. */
    static native int about(String name, int what);

    /** Writes the address that the device has. Returns its size. */
    static native int hardware(String name, byte[] found);
}
