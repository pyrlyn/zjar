package java.nio.channels.spi;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.IllegalBlockingModeException;
import java.nio.channels.SelectableChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.util.ArrayList;
import java.util.List;

public abstract class AbstractSelectableChannel extends SelectableChannel {
    private final SelectorProvider provider;
    /** A selector holds its keys, and a key its channel. So the way back is a weak one. */
    private final List<WeakReference<SelectionKey>> keys = new ArrayList<>(0);
    private final Object lock = new Object();
    private volatile boolean waits = true;

    protected AbstractSelectableChannel(SelectorProvider provider) {
        this.provider = provider;
    }

    public final SelectorProvider provider() {
        return provider;
    }

    void remove(SelectionKey key) {
        synchronized (keys) {
            keys.removeIf(one -> one.get() == null || one.get() == key);
        }
    }

    public final boolean isRegistered() {
        synchronized (keys) {
            return !keys.isEmpty();
        }
    }

    public final SelectionKey keyFor(Selector sel) {
        synchronized (keys) {
            for (WeakReference<SelectionKey> one : keys) {
                SelectionKey key = one.get();
                if (key != null && key.selector() == sel) return key;
            }
            return null;
        }
    }

    public final SelectionKey register(Selector sel, int ops, Object att) throws ClosedChannelException {
        if ((ops & ~validOps()) != 0) throw new IllegalArgumentException();
        if (!isOpen()) throw new ClosedChannelException();
        synchronized (lock) {
            if (waits) throw new IllegalBlockingModeException();
            if (!isOpen()) throw new ClosedChannelException();
            SelectionKey key = keyFor(sel);
            if (key != null) {
                key.attach(att);
                key.interestOps(ops);
                return key;
            }
            key = ((AbstractSelector) sel).register(this, ops, att);
            synchronized (keys) {
                keys.add(new WeakReference<>(key));
            }
            return key;
        }
    }

    protected final void implCloseChannel() throws IOException {
        implCloseSelectableChannel();
        List<WeakReference<SelectionKey>> all;
        synchronized (keys) {
            all = List.copyOf(keys);
        }
        for (WeakReference<SelectionKey> one : all) {
            SelectionKey key = one.get();
            if (key != null) key.cancel();
        }
    }

    protected abstract void implCloseSelectableChannel() throws IOException;

    public final boolean isBlocking() {
        return waits;
    }

    public final Object blockingLock() {
        return lock;
    }

    public final SelectableChannel configureBlocking(boolean block) throws IOException {
        synchronized (lock) {
            if (!isOpen()) throw new ClosedChannelException();
            if (waits == block) return this;
            if (block && hasKey()) throw new IllegalBlockingModeException();
            implConfigureBlocking(block);
            waits = block;
            return this;
        }
    }

    private boolean hasKey() {
        synchronized (keys) {
            for (WeakReference<SelectionKey> one : keys) {
                SelectionKey key = one.get();
                if (key != null && key.isValid()) return true;
            }
            return false;
        }
    }

    protected abstract void implConfigureBlocking(boolean block) throws IOException;
}
