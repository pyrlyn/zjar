package java.net;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.util.Arrays;
import sun.util.resources.Texts;

public final class Inet6Address extends InetAddress {
    private static final long serialVersionUID = 6880410070516793377L;

    private transient byte[] address;
    /** Below 0 if there is none. */
    private transient int scope;
    /** That of the network interface, if the address came with it. */
    private transient String scopeName;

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

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("ipaddress", byte[].class), new ObjectStreamField("scope_id", int.class), new ObjectStreamField("scope_id_set", boolean.class),
        new ObjectStreamField("scope_ifname_set", boolean.class), new ObjectStreamField("ifname", String.class)
    };

    private void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("ipaddress", address);
        fields.put("scope_id", getScopeId());
        fields.put("scope_id_set", scope >= 0);
        fields.put("scope_ifname_set", scopeName != null);
        fields.put("ifname", scopeName);
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = s.readFields();
        address = ((byte[]) fields.get("ipaddress", null)).clone();
        if (address.length != 16) throw new InvalidObjectException("invalid address length: " + address.length);
        scope = fields.get("scope_id_set", false) ? fields.get("scope_id", 0) : -1;
        if (scope < -1) Texts.stop("an address with a scope below 0");
        String of = (String) fields.get("ifname", null);
        if (of == null || of.isEmpty()) return;
        // The interface can have another number here, or not be there.
        NetworkInterface found = NetworkInterface.getByName(of);
        if (found == null) {
            scope = -1;
            return;
        }
        scopeName = of;
        try {
            scope = getByAddress(null, address, found).scope;
        } catch (UnknownHostException e) {
            // It keeps the number of the stream.
        }
    }
}
