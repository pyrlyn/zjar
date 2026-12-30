package java.net;

import java.io.IOException;
import java.nio.channels.DatagramChannel;
import java.nio.channels.Pipe;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.channels.spi.AbstractSelector;
import java.nio.channels.spi.SelectorProvider;
import java.util.Objects;
import sun.net.www.Handlers;

/** The channels of zjar that a selector can take. */
final class ChannelProvider extends SelectorProvider {
    private static boolean four(ProtocolFamily family) {
        Objects.requireNonNull(family);
        if (family == StandardProtocolFamily.UNIX) Handlers.stop("a channel with an address in the file system");
        if (family != StandardProtocolFamily.INET && family != StandardProtocolFamily.INET6) throw new UnsupportedOperationException("Protocol family not supported");
        return family == StandardProtocolFamily.INET;
    }

    public DatagramChannel openDatagramChannel() throws IOException {
        return new DatagramChannelImpl(this, false);
    }

    public DatagramChannel openDatagramChannel(ProtocolFamily family) throws IOException {
        return new DatagramChannelImpl(this, four(family));
    }

    public Pipe openPipe() throws IOException {
        return new PipeImpl(this);
    }

    public AbstractSelector openSelector() throws IOException {
        return new SelectorImpl(this);
    }

    public ServerSocketChannel openServerSocketChannel() throws IOException {
        return new ServerSocketChannelImpl(this, false);
    }

    public ServerSocketChannel openServerSocketChannel(ProtocolFamily family) throws IOException {
        return new ServerSocketChannelImpl(this, four(family));
    }

    public SocketChannel openSocketChannel() throws IOException {
        return new SocketChannelImpl(this, Connection.ofChannel(Connection.CLIENT, -1, false));
    }

    public SocketChannel openSocketChannel(ProtocolFamily family) throws IOException {
        return new SocketChannelImpl(this, Connection.ofChannel(Connection.CLIENT, -1, four(family)));
    }
}
