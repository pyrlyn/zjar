package java.net;

public final class Inet4Address extends InetAddress {
    private static final long serialVersionUID = 3286316764910316507L;

    Inet4Address(String name, byte[] bytes) {
        super(name);
        number = (bytes[0] & 0xFF) << 24 | (bytes[1] & 0xFF) << 16 | (bytes[2] & 0xFF) << 8 | bytes[3] & 0xFF;
    }

    Inet4Address(String name, int number) {
        super(name);
        this.number = number;
    }

    private int part(int index) {
        return number >>> 24 - 8 * index & 0xFF;
    }

    public boolean isMulticastAddress() {
        return number >>> 28 == 14;
    }

    public boolean isAnyLocalAddress() {
        return number == 0;
    }

    public boolean isLoopbackAddress() {
        return part(0) == 127;
    }

    public boolean isLinkLocalAddress() {
        return number >>> 16 == 0xA9FE;
    }

    public boolean isSiteLocalAddress() {
        return part(0) == 10 || number >>> 20 == 0xAC1 || number >>> 16 == 0xC0A8;
    }

    public boolean isMCGlobal() {
        return part(0) >= 224 && part(0) <= 238 && !isMCLinkLocal();
    }

    public boolean isMCNodeLocal() {
        return false;
    }

    public boolean isMCLinkLocal() {
        return number >>> 8 == 0xE00000;
    }

    public boolean isMCSiteLocal() {
        return number >>> 16 == 0xEFFF;
    }

    public boolean isMCOrgLocal() {
        return number >>> 18 == 0xEFC0 >>> 2;
    }

    public byte[] getAddress() {
        return new byte[] {(byte) part(0), (byte) part(1), (byte) part(2), (byte) part(3)};
    }

    public String getHostAddress() {
        return part(0) + "." + part(1) + "." + part(2) + "." + part(3);
    }

    public int hashCode() {
        return number;
    }

    public boolean equals(Object obj) {
        return obj instanceof Inet4Address other && other.number == number;
    }

    private Object writeReplace() {
        InetAddress plain = new InetAddress(knownName());
        plain.number = number;
        return plain;
    }
}
