package java.net;

import sun.nio.ch.DefaultSelectorProvider;

public enum StandardProtocolFamily implements ProtocolFamily {
    INET, INET6, UNIX;

    static {
        DefaultSelectorProvider.set(new ChannelProvider());
    }
}
