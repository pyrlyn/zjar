package java.nio.channels.spi;

import java.io.IOException;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.util.HashSet;
import java.util.Set;

/** Without `begin` and `end`, for selectors of the program that wait. */
public abstract class AbstractSelector extends Selector {
    private final SelectorProvider provider;
    private final Set<SelectionKey> cancelledKeys = new HashSet<>();
    private volatile boolean closed;

    protected AbstractSelector(SelectorProvider provider) {
        this.provider = provider;
    }

    void cancel(SelectionKey key) {
        synchronized (cancelledKeys) {
            cancelledKeys.add(key);
        }
    }

    public final void close() throws IOException {
        if (closed) return;
        closed = true;
        implCloseSelector();
    }

    protected abstract void implCloseSelector() throws IOException;

    public final boolean isOpen() {
        return !closed;
    }

    public final SelectorProvider provider() {
        return provider;
    }

    protected final Set<SelectionKey> cancelledKeys() {
        return cancelledKeys;
    }

    protected abstract SelectionKey register(AbstractSelectableChannel ch, int ops, Object att);

    protected final void deregister(AbstractSelectionKey key) {
        key.end();
        ((AbstractSelectableChannel) key.channel()).remove(key);
    }
}
