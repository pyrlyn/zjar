package java.net;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.io.Serializable;

public class InetAddress implements Serializable {
    private static final long serialVersionUID = 3286316764910316507L;

    /** The number of one with four bytes. */
    transient int number;
    private String name;
    private String fullName;

    InetAddress(String name) {
        this.name = name;
    }

    public boolean isMulticastAddress() {
        return false;
    }

    public boolean isAnyLocalAddress() {
        return false;
    }

    public boolean isLoopbackAddress() {
        return false;
    }

    public boolean isLinkLocalAddress() {
        return false;
    }

    public boolean isSiteLocalAddress() {
        return false;
    }

    public boolean isMCGlobal() {
        return false;
    }

    public boolean isMCNodeLocal() {
        return false;
    }

    public boolean isMCLinkLocal() {
        return false;
    }

    public boolean isMCSiteLocal() {
        return false;
    }

    public boolean isMCOrgLocal() {
        return false;
    }

    public String getHostName() {
        if (name == null) name = findName();
        return name;
    }

    /** The name it has, or null. The system is not asked. */
    String knownName() {
        return name;
    }

    public String getCanonicalHostName() {
        if (fullName == null) fullName = findName();
        return fullName;
    }

    int scope() {
        return 0;
    }

    /** What the system says, if that name leads back to this address. */
    private String findName() {
        String found = InetCalls.name(getAddress());
        if (found != null) {
            try {
                for (InetAddress address : find(found)) if (address.equals(this)) return found;
            } catch (UnknownHostException e) {
                // Then the numbers have to do.
            }
        }
        return getHostAddress();
    }

    public boolean isReachable(int timeout) throws IOException {
        return isReachable(null, 0, timeout);
    }

    /** As Java does without the rights for ICMP: it tries the port of the echo service. A refusal is an answer too. */
    public boolean isReachable(NetworkInterface netif, int ttl, int timeout) throws IOException {
        if (ttl < 0) throw new IllegalArgumentException("ttl can't be negative");
        if (timeout < 0) throw new IllegalArgumentException("timeout can't be negative");
        InetAddress from = null;
        if (netif != null) {
            for (InterfaceAddress one : netif.getInterfaceAddresses()) if (one.getAddress().getClass() == getClass()) from = one.getAddress();
            if (from == null) return false;
        }
        Connection connection = new Connection(Connection.CLIENT);
        try {
            if (ttl > 0) connection.setOption(Connection.HOPS, ttl);
            if (from != null) connection.bind(new InetSocketAddress(from, 0));
            return connection.reaches(this, 7, Math.max(timeout, 1));
        } finally {
            connection.close();
        }
    }

    public byte[] getAddress() {
        return null;
    }

    public String getHostAddress() {
        return null;
    }

    public int hashCode() {
        return -1;
    }

    public boolean equals(Object obj) {
        return false;
    }

    public String toString() {
        return (name == null ? "" : name) + "/" + getHostAddress();
    }

    public static InetAddress getByAddress(String host, byte[] addr) throws UnknownHostException {
        if (host != null && host.length() > 0 && host.charAt(0) == '[' && host.charAt(host.length() - 1) == ']') host = host.substring(1, host.length() - 1);
        if (addr != null) {
            if (addr.length == 4) return new Inet4Address(host, addr);
            if (addr.length == 16) {
                byte[] four = AddressText.mapped(addr);
                return four != null ? new Inet4Address(host, four) : new Inet6Address(host, addr, -1, null);
            }
        }
        throw new UnknownHostException("addr is of illegal length");
    }

    public static InetAddress getByName(String host) throws UnknownHostException {
        return getAllByName(host)[0];
    }

    public static InetAddress[] getAllByName(String host) throws UnknownHostException {
        if (host == null || host.isEmpty()) return new InetAddress[] {getLoopbackAddress()};
        InetAddress written = written(host);
        return written != null ? new InetAddress[] {written} : find(host);
    }

    private static InetAddress written(String host) throws UnknownHostException {
        boolean brackets = host.charAt(0) == '[';
        String text = host;
        if (brackets) {
            if (host.length() <= 2 || host.charAt(host.length() - 1) != ']') throw invalid(host);
            text = host.substring(1, host.length() - 1);
        }
        char first = text.charAt(0);
        if (Character.digit(first, 16) < 0 && first != ':') {
            if (brackets) throw invalid(host);
            return null;
        }
        if (!brackets) {
            byte[] four = AddressText.version4(text);
            if (four != null) return new Inet4Address(null, four);
            if (AddressText.isOtherVersion4(text)) {
                UnknownHostException problem = new UnknownHostException(host);
                problem.initCause(new IllegalArgumentException("Invalid IP address literal: " + text));
                throw problem;
            }
            if (text.indexOf(':') < 0) return null;
        }
        int percent = text.indexOf('%');
        if (percent == text.length() - 1) throw invalid(host);
        byte[] sixteen = AddressText.version6(percent < 0 ? text : text.substring(0, percent));
        if (sixteen == null) throw invalid(host);
        String scope = percent < 0 ? null : text.substring(percent + 1);
        byte[] four = AddressText.mapped(sixteen);
        if (four != null) {
            if (scope != null) throw new UnknownHostException(host + ": invalid IPv4-mapped address");
            return new Inet4Address(null, four);
        }
        if (scope == null) return new Inet6Address(null, sixteen, -1, null);
        int number = number(scope);
        String name = null;
        if (number < 0) {
            number = scope.indexOf('\0') < 0 ? InetCalls.scope(scope) : 0;
            if (number == 0) throw new UnknownHostException("no such interface " + scope);
            name = scope;
        }
        return new Inet6Address(null, sixteen, number, name);
    }

    /** -1 if it is no number. */
    private static int number(String text) {
        long value = 0;
        for (int i = 0; i < text.length(); i++) {
            int digit = Character.digit(text.charAt(i), 10);
            if (digit < 0) return -1;
            value = value * 10 + digit;
            if (value > Integer.MAX_VALUE) return -1;
        }
        return (int) value;
    }

    private static UnknownHostException invalid(String host) {
        return new UnknownHostException(host + ": invalid IPv6 address literal");
    }

    private static InetAddress[] find(String host) throws UnknownHostException {
        if (host.indexOf('\0') >= 0) throw new UnknownHostException("NUL character not allowed in hostname");
        byte[] found = new byte[256];
        int length = InetCalls.find(host, found);
        while (length > found.length) {
            found = new byte[length];
            length = InetCalls.find(host, found);
        }
        // EAI_NONAME, as there is nothing with that name.
        if (length <= 0) throw new UnknownHostException(host + ": " + InetCalls.problem(length == 0 ? 8 : -length));
        int count = 0;
        for (int at = 0; at < length; at += found[at] + 5) count++;
        InetAddress[] all = new InetAddress[count];
        int size;
        for (int i = 0, at = 0; i < count; i++, at += size + 5) {
            size = found[at];
            byte[] address = new byte[size];
            System.arraycopy(found, at + 1, address, 0, size);
            if (size == 4) {
                all[i] = new Inet4Address(host, address);
                continue;
            }
            int scope = 0;
            for (int k = 1; k <= 4; k++) scope = scope << 8 | found[at + size + k] & 0xFF;
            all[i] = new Inet6Address(host, address, scope == 0 ? -1 : scope, null);
        }
        return all;
    }

    public static InetAddress getLoopbackAddress() {
        return new Inet4Address("localhost", new byte[] {127, 0, 0, 1});
    }

    public static InetAddress getByAddress(byte[] addr) throws UnknownHostException {
        return getByAddress(null, addr);
    }

    public static InetAddress getLocalHost() throws UnknownHostException {
        String own = InetCalls.ownName();
        if (own.equals("localhost")) return getLoopbackAddress();
        try {
            return find(own)[0];
        } catch (UnknownHostException e) {
            UnknownHostException problem = new UnknownHostException(own + ": " + e.getMessage());
            problem.initCause(e);
            throw problem;
        }
    }

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("hostName", String.class), new ObjectStreamField("address", int.class), new ObjectStreamField("family", int.class)
    };

    private void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("hostName", name);
        fields.put("address", number);
        fields.put("family", 2);
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = s.readFields();
        name = (String) fields.get("hostName", null);
        number = fields.get("address", 0);
        int family = fields.get("family", 0);
        if (family != 1 && family != 2) throw new InvalidObjectException("invalid address family type: " + family);
    }

    /** The stream has no class for one with four bytes. */
    private Object readResolve() {
        return new Inet4Address(name, number);
    }
}
