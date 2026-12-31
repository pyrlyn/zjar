package java.net;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** macOS has no interfaces inside of others. */
public final class NetworkInterface {
    private final String name;
    private final int index;
    private final List<InterfaceAddress> addresses = new ArrayList<>();

    private NetworkInterface(String name, int index) {
        this.name = name;
        this.index = index;
    }

    /** What stands for the one that the system finds, with the address without a value. */
    NetworkInterface(InetAddress none) {
        this(none.getHostAddress(), 0);
        addresses.add(new InterfaceAddress(none, null, (short) 0));
    }

    /** Those that have addresses. As in Java, what the system names first comes last. */
    private static List<NetworkInterface> all() throws SocketException {
        byte[] found = new byte[2048];
        int length = InetCalls.interfaces(found);
        while (length > found.length) {
            found = new byte[length];
            length = InetCalls.interfaces(found);
        }
        if (length < 0) throw problem(length);
        List<NetworkInterface> all = new ArrayList<>();
        for (int at = 0; at < length;) {
            int index = Connection.number(found, at);
            int prefix = found[at + 4] & 0xFF;
            boolean broadcasts = found[at + 5] != 0;
            int size = found[at + 6];
            byte[] address = part(found, at + 7, size);
            at += 7 + size;
            Inet4Address broadcast = broadcasts ? new Inet4Address(null, part(found, at, 4)) : null;
            at += 4;
            int count = found[at++];
            String name = new String(found, at, count);
            at += count;
            NetworkInterface one = null;
            for (NetworkInterface known : all) if (known.index == index) one = known;
            if (one == null) all.add(0, one = new NetworkInterface(name, index));
            one.addresses.add(0, new InterfaceAddress(size == 4 ? new Inet4Address(null, address) : new Inet6Address(null, address, index, name), broadcast, (short) prefix));
        }
        return all;
    }

    private static byte[] part(byte[] from, int at, int size) {
        byte[] part = new byte[size];
        System.arraycopy(from, at, part, 0, size);
        return part;
    }

    private static SocketException problem(int result) {
        return new SocketException(SocketCalls.problem(-result));
    }

    public String getName() {
        return name;
    }

    public Enumeration<InetAddress> getInetAddresses() {
        List<InetAddress> all = new ArrayList<>();
        for (InterfaceAddress one : addresses) all.add(one.getAddress());
        return Collections.enumeration(all);
    }

    public Stream<InetAddress> inetAddresses() {
        return addresses.stream().map(InterfaceAddress::getAddress);
    }

    public List<InterfaceAddress> getInterfaceAddresses() {
        return new ArrayList<>(addresses);
    }

    public Enumeration<NetworkInterface> getSubInterfaces() {
        return Collections.emptyEnumeration();
    }

    public Stream<NetworkInterface> subInterfaces() {
        return Stream.empty();
    }

    public NetworkInterface getParent() {
        return null;
    }

    public int getIndex() {
        return index;
    }

    public String getDisplayName() {
        return index == 0 ? null : name;
    }

    public static NetworkInterface getByName(String name) throws SocketException {
        Objects.requireNonNull(name);
        for (NetworkInterface one : all()) if (one.name.equals(name)) return one;
        return null;
    }

    public static NetworkInterface getByIndex(int index) throws SocketException {
        if (index < 0) throw new IllegalArgumentException("Interface index can't be negative");
        for (NetworkInterface one : all()) if (one.index == index) return one;
        return null;
    }

    public static NetworkInterface getByInetAddress(InetAddress addr) throws SocketException {
        Objects.requireNonNull(addr);
        int scope = addr.scope();
        for (NetworkInterface one : all()) {
            if (scope != 0 && scope != one.index) continue;
            for (InterfaceAddress address : one.addresses) if (address.getAddress().equals(addr)) return one;
        }
        return null;
    }

    public static Enumeration<NetworkInterface> getNetworkInterfaces() throws SocketException {
        return Collections.enumeration(some());
    }

    public static Stream<NetworkInterface> networkInterfaces() throws SocketException {
        return some().stream();
    }

    private static List<NetworkInterface> some() throws SocketException {
        List<NetworkInterface> all = all();
        if (all.isEmpty()) throw new SocketException("No network interfaces configured");
        return all;
    }

    private int about(int what) throws SocketException {
        int result = InetCalls.about(name, what);
        if (result < 0) throw problem(result);
        return result;
    }

    public boolean isUp() throws SocketException {
        return about(InetCalls.UP) != 0;
    }

    public boolean isLoopback() throws SocketException {
        return about(InetCalls.LOOPBACK) != 0;
    }

    public boolean isPointToPoint() throws SocketException {
        return about(InetCalls.POINT_TO_POINT) != 0;
    }

    public boolean supportsMulticast() throws SocketException {
        return about(InetCalls.MULTICAST) != 0;
    }

    public byte[] getHardwareAddress() throws SocketException {
        byte[] found = new byte[64];
        int size = InetCalls.hardware(name, found);
        if (size < 0) throw problem(size);
        return size == 0 ? null : part(found, 0, size);
    }

    public int getMTU() throws SocketException {
        return about(InetCalls.UNIT);
    }

    public boolean isVirtual() {
        return false;
    }

    public boolean equals(Object obj) {
        if (!(obj instanceof NetworkInterface other) || !name.equals(other.name) || addresses.size() != other.addresses.size()) return false;
        for (InterfaceAddress one : addresses) {
            boolean found = false;
            for (InterfaceAddress its : other.addresses) found |= one.getAddress().equals(its.getAddress());
            if (!found) return false;
        }
        return true;
    }

    public int hashCode() {
        return name.hashCode();
    }

    public String toString() {
        return "name:" + name + (index == 0 ? "" : " (" + name + ")");
    }
}
