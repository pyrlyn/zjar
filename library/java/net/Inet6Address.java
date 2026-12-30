package java.net;

import java.util.Arrays;

public final class Inet6Address extends InetAddress {
    private static final long serialVersionUID = 6880410070516793377L;

    private final byte[] address;
    /** Below 0 if there is none. */
    private final int scope;
    /** That of the network interface, if the address came with it. */
    private final String scopeName;

    Inet6Address(String name, byte[] bytes, int scope, String scopeName) {
        super(name);
        address = bytes.clone();
        this.scope = scope;
        this.scopeName = scopeName;
    }

    public static Inet6Address getByAddress(String host, byte[] addr, int scope_id) throws UnknownHostException {
        if (host != null && host.length() > 0 && host.charAt(0) == '[' && host.charAt(host.length() - 1) == ']') host = host.substring(1, host.length() - 1);
        if (addr == null || addr.length != 16) throw new UnknownHostException("addr is of illegal length");
        return new Inet6Address(host, addr, scope_id, null);
    }

    public static Inet6Address getByAddress(String host, byte[] addr, NetworkInterface nif) throws UnknownHostException {
        Inet6Address plain = getByAddress(host, addr, -1);
        if (nif == null) return plain;
        for (InterfaceAddress one : nif.getInterfaceAddresses()) {
            if (one.getAddress() instanceof Inet6Address own && own.isLinkLocalAddress() == plain.isLinkLocalAddress() && own.isSiteLocalAddress() == plain.isSiteLocalAddress()) {
                return new Inet6Address(plain.knownName(), addr, nif.getIndex(), nif.getName());
            }
        }
        throw new UnknownHostException("no scope_id found");
    }

    /** The one that the address came with. It is looked up, since an interface has its addresses. */
    public NetworkInterface getScopedInterface() {
        try {
            return scopeName == null ? null : NetworkInterface.getByName(scopeName);
        } catch (SocketException e) {
            return null;
        }
    }

    public boolean isMulticastAddress() {
        return address[0] == -1;
    }

    /** Whether all bytes before the last one are 0, and that one is this. */
    private boolean isOnly(int last) {
        for (int i = 0; i < 15; i++) if (address[i] != 0) return false;
        return address[15] == last;
    }

    public boolean isAnyLocalAddress() {
        return isOnly(0);
    }

    public boolean isLoopbackAddress() {
        return isOnly(1);
    }

    public boolean isLinkLocalAddress() {
        return address[0] == (byte) 0xFE && (address[1] & 0xC0) == 0x80;
    }

    public boolean isSiteLocalAddress() {
        return address[0] == (byte) 0xFE && (address[1] & 0xC0) == 0xC0;
    }

    private boolean isMulticastIn(int range) {
        return address[0] == -1 && (address[1] & 15) == range;
    }

    public boolean isMCGlobal() {
        return isMulticastIn(14);
    }

    public boolean isMCNodeLocal() {
        return isMulticastIn(1);
    }

    public boolean isMCLinkLocal() {
        return isMulticastIn(2);
    }

    public boolean isMCSiteLocal() {
        return isMulticastIn(5);
    }

    public boolean isMCOrgLocal() {
        return isMulticastIn(8);
    }

    public byte[] getAddress() {
        return address.clone();
    }

    int scope() {
        return getScopeId();
    }

    public int getScopeId() {
        return scope < 0 ? 0 : scope;
    }

    public String getHostAddress() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 16; i += 2) {
            if (i > 0) text.append(':');
            text.append(Integer.toHexString((address[i] & 0xFF) << 8 | address[i + 1] & 0xFF));
        }
        if (scopeName != null) text.append('%').append(scopeName);
        else if (scope >= 0) text.append('%').append(scope);
        return text.toString();
    }

    public int hashCode() {
        int hash = 0;
        for (int i = 0; i < 16; i += 4) hash += (address[i] << 24) + (address[i + 1] << 16) + (address[i + 2] << 8) + address[i + 3];
        return hash;
    }

    public boolean equals(Object obj) {
        return obj instanceof Inet6Address other && Arrays.equals(address, other.address);
    }

    public boolean isIPv4CompatibleAddress() {
        for (int i = 0; i < 12; i++) if (address[i] != 0) return false;
        return true;
    }
}
