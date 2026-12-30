package java.net;

import java.util.Objects;

public class InterfaceAddress {
    private final InetAddress address;
    /** Null if there is none. */
    private final Inet4Address broadcast;
    private final short prefix;

    InterfaceAddress(InetAddress address, Inet4Address broadcast, short prefix) {
        this.address = address;
        this.broadcast = broadcast;
        this.prefix = prefix;
    }

    public InetAddress getAddress() {
        return address;
    }

    public InetAddress getBroadcast() {
        return broadcast;
    }

    public short getNetworkPrefixLength() {
        return prefix;
    }

    public boolean equals(Object obj) {
        return obj instanceof InterfaceAddress other && address.equals(other.address) && Objects.equals(broadcast, other.broadcast) && prefix == other.prefix;
    }

    public int hashCode() {
        return address.hashCode() + Objects.hashCode(broadcast) + prefix;
    }

    public String toString() {
        return address + "/" + prefix + " [" + broadcast + "]";
    }
}
