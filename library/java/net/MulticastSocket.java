package java.net;

import java.io.IOException;

public class MulticastSocket extends DatagramSocket {
    public MulticastSocket() throws IOException {
        this(new InetSocketAddress(0));
    }

    public MulticastSocket(int port) throws IOException {
        this(new InetSocketAddress(port));
    }

    public MulticastSocket(SocketAddress bindaddr) throws IOException {
        super(bindaddr, true);
    }

    @Deprecated
    public void setTTL(byte ttl) throws IOException {
        setGroupHops(ttl & 0xFF);
    }

    public void setTimeToLive(int ttl) throws IOException {
        setGroupHops(ttl);
    }

    @Deprecated
    public byte getTTL() throws IOException {
        return (byte) groupHops();
    }

    public int getTimeToLive() throws IOException {
        return groupHops();
    }

    @Deprecated(since = "14")
    public void joinGroup(InetAddress mcastaddr) throws IOException {
        group(mcastaddr, true);
    }

    @Deprecated(since = "14")
    public void leaveGroup(InetAddress mcastaddr) throws IOException {
        group(mcastaddr, false);
    }

    public void joinGroup(SocketAddress mcastaddr, NetworkInterface netIf) throws IOException {
        super.joinGroup(mcastaddr, netIf);
    }

    public void leaveGroup(SocketAddress mcastaddr, NetworkInterface netIf) throws IOException {
        super.leaveGroup(mcastaddr, netIf);
    }

    @Deprecated(since = "14")
    public void setInterface(InetAddress inf) throws SocketException {
        setGroupAddress(inf);
    }

    @Deprecated(since = "14")
    public InetAddress getInterface() throws SocketException {
        return groupAddress();
    }

    public void setNetworkInterface(NetworkInterface netIf) throws SocketException {
        setGroupInterface(netIf);
    }

    public NetworkInterface getNetworkInterface() throws SocketException {
        return groupInterface();
    }

    /** With `true` what it sends does not come back. */
    @Deprecated(since = "14")
    public void setLoopbackMode(boolean disable) throws SocketException {
        setGroupLoop(!disable);
    }

    @Deprecated(since = "14")
    public boolean getLoopbackMode() throws SocketException {
        return !groupLoop();
    }

    @Deprecated
    public void send(DatagramPacket p, byte ttl) throws IOException {
        synchronized (p) {
            int before = groupHops();
            setGroupHops(ttl & 0xFF);
            try {
                send(p);
            } finally {
                if (!isClosed()) setGroupHops(before);
            }
        }
    }
}
