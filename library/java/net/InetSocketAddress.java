package java.net;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.util.Locale;

public class InetSocketAddress extends SocketAddress {
    private static final long serialVersionUID = 5076001401234631237L;

    /** Only of one that has no address. */
    private transient String host;
    private transient InetAddress address;
    private transient int port;

    private InetSocketAddress(String host, InetAddress address, int port) {
        this.host = host;
        this.address = address;
        this.port = port;
    }

    public InetSocketAddress(int port) {
        this((InetAddress) null, port);
    }

    public InetSocketAddress(InetAddress addr, int port) {
        this(null, addr == null ? any() : addr, checked(port));
    }

    public InetSocketAddress(String hostname, int port) {
        checked(port);
        if (hostname == null) throw noName();
        InetAddress found = null;
        try {
            found = InetAddress.getByName(hostname);
        } catch (UnknownHostException e) {
            // Then it has only the name.
        }
        host = found == null ? hostname : null;
        address = found;
        this.port = port;
    }

    public static InetSocketAddress createUnresolved(String host, int port) {
        checked(port);
        if (host == null) throw noName();
        return new InetSocketAddress(host, null, port);
    }

    static InetAddress any() {
        return new Inet4Address("0.0.0.0", new byte[4]);
    }

    private static int checked(int port) {
        if (port < 0 || port > 0xFFFF) throw new IllegalArgumentException("port out of range:" + port);
        return port;
    }

    private static IllegalArgumentException noName() {
        return new IllegalArgumentException("hostname can't be null");
    }

    public final int getPort() {
        return port;
    }

    public final InetAddress getAddress() {
        return address;
    }

    public final String getHostName() {
        return host != null ? host : address.getHostName();
    }

    public final String getHostString() {
        if (host != null) return host;
        String known = address.knownName();
        return known != null ? known : address.getHostAddress();
    }

    public final boolean isUnresolved() {
        return address == null;
    }

    public String toString() {
        if (address == null) return host + "/<unresolved>:" + port;
        String text = address.toString();
        if (address instanceof Inet6Address) {
            int slash = text.lastIndexOf('/') + 1;
            text = text.substring(0, slash) + "[" + text.substring(slash) + "]";
        }
        return text + ":" + port;
    }

    public final boolean equals(Object obj) {
        if (!(obj instanceof InetSocketAddress)) return false;
        InetSocketAddress other = (InetSocketAddress) obj;
        if (port != other.port) return false;
        if (address != null) return address.equals(other.address);
        return other.address == null && host.equalsIgnoreCase(other.host);
    }

    public final int hashCode() {
        return (address != null ? address.hashCode() : host.toLowerCase(Locale.getDefault()).hashCode()) + port;
    }

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("hostname", String.class), new ObjectStreamField("addr", InetAddress.class), new ObjectStreamField("port", int.class)
    };

    private void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("hostname", host);
        fields.put("addr", address);
        fields.put("port", port);
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = s.readFields();
        host = (String) fields.get("hostname", null);
        address = (InetAddress) fields.get("addr", null);
        port = checked(fields.get("port", -1));
        if (host == null && address == null) throw new InvalidObjectException("hostname and addr can't both be null");
    }
}
