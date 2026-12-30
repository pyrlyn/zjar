package sun.nio.ch;

import java.net.StandardProtocolFamily;
import java.nio.channels.spi.SelectorProvider;

/** The channels of sockets need what only `java.net` has, so they are there. */
public final class DefaultSelectorProvider {
    private static SelectorProvider provider;

    private DefaultSelectorProvider() {}

    /** The first call has to run the initializer that does it. Programs without channels do not have that class. */
    public static SelectorProvider get() {
        if (provider == null) StandardProtocolFamily.valueOf("INET");
        return provider;
    }

    public static void set(SelectorProvider to) {
        provider = to;
    }
}
