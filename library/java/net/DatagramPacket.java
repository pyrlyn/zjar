package java.net;

public final class DatagramPacket {
    private byte[] bytes;
    private int offset;
    private int length;
    /** What there is room for. `length` is less after a shorter datagram came. */
    private int room;
    private InetAddress address;
    private int port;

    public DatagramPacket(byte[] buf, int offset, int length) {
        setData(buf, offset, length);
    }

    public DatagramPacket(byte[] buf, int length) {
        this(buf, 0, length);
    }

    public DatagramPacket(byte[] buf, int offset, int length, InetAddress address, int port) {
        setData(buf, offset, length);
        setAddress(address);
        setPort(port);
    }

    public DatagramPacket(byte[] buf, int offset, int length, SocketAddress address) {
        setData(buf, offset, length);
        setSocketAddress(address);
    }

    public DatagramPacket(byte[] buf, int length, InetAddress address, int port) {
        this(buf, 0, length, address, port);
    }

    public DatagramPacket(byte[] buf, int length, SocketAddress address) {
        this(buf, 0, length, address);
    }

    public synchronized InetAddress getAddress() {
        return address;
    }

    public synchronized int getPort() {
        return port;
    }

    public synchronized byte[] getData() {
        return bytes;
    }

    public synchronized int getOffset() {
        return offset;
    }

    public synchronized int getLength() {
        return length;
    }

    int room() {
        return room;
    }

    /** What came, and from where. */
    void received(int length, InetSocketAddress from) {
        this.length = length;
        address = from.getAddress();
        port = from.getPort();
    }

    public synchronized void setData(byte[] buf, int offset, int length) {
        if (length < 0 || offset < 0 || offset > buf.length - length) throw new IllegalArgumentException("illegal length or offset");
        bytes = buf;
        this.offset = offset;
        this.length = length;
        room = length;
    }

    public synchronized void setAddress(InetAddress iaddr) {
        address = iaddr;
    }

    public synchronized void setPort(int iport) {
        if (iport < 0 || iport > 0xFFFF) throw new IllegalArgumentException("Port out of range:" + iport);
        port = iport;
    }

    public synchronized void setSocketAddress(SocketAddress address) {
        if (!(address instanceof InetSocketAddress place)) throw new IllegalArgumentException("unsupported address type");
        if (place.isUnresolved()) throw new IllegalArgumentException("unresolved address");
        setAddress(place.getAddress());
        setPort(place.getPort());
    }

    public synchronized SocketAddress getSocketAddress() {
        return new InetSocketAddress(address, port);
    }

    public synchronized void setData(byte[] buf) {
        if (buf == null) throw new NullPointerException("null packet buffer");
        setData(buf, 0, buf.length);
    }

    public synchronized void setLength(int length) {
        if (length < 0 || offset > bytes.length - length) throw new IllegalArgumentException("illegal length");
        this.length = length;
        room = length;
    }
}
