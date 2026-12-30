package java.net;

public class Proxy {
    public enum Type {
        DIRECT,
        HTTP,
        SOCKS
    }

    public static final Proxy NO_PROXY = new Proxy();

    private final Type type;
    private final SocketAddress sa;

    private Proxy() {
        type = Type.DIRECT;
        sa = null;
    }

    public Proxy(Type type, SocketAddress sa) {
        if (type == Type.DIRECT || !(sa instanceof InetSocketAddress)) throw new IllegalArgumentException("type " + type + " is not compatible with address " + sa);
        this.type = type;
        this.sa = sa;
    }

    public Type type() {
        return type;
    }

    public SocketAddress address() {
        return sa;
    }

    public String toString() {
        return type == Type.DIRECT ? "DIRECT" : type + " @ " + sa;
    }

    public final boolean equals(Object obj) {
        if (!(obj instanceof Proxy)) return false;
        Proxy other = (Proxy) obj;
        return type == other.type && (sa == null ? other.sa == null : sa.equals(other.sa));
    }

    public final int hashCode() {
        return sa == null ? type.hashCode() : type.hashCode() + sa.hashCode();
    }
}
