package java.net;

import java.io.IOException;
import java.nio.channels.ClosedSelectorException;
import java.nio.channels.IllegalSelectorException;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.spi.AbstractSelectableChannel;
import java.nio.channels.spi.AbstractSelectionKey;
import java.nio.channels.spi.AbstractSelector;
import java.nio.channels.spi.SelectorProvider;
import java.util.AbstractSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

final class SelectorImpl extends AbstractSelector {
    /** The program can take keys out, but put none in. */
    private static final class Selected extends AbstractSet<SelectionKey> {
        private final Set<SelectionKey> all;

        Selected(Set<SelectionKey> all) {
            this.all = all;
        }

        public Iterator<SelectionKey> iterator() {
            return all.iterator();
        }

        public int size() {
            return all.size();
        }

        public boolean contains(Object o) {
            return all.contains(o);
        }

        public boolean remove(Object o) {
            return all.remove(o);
        }

        public void clear() {
            all.clear();
        }

        public boolean addAll(Collection<? extends SelectionKey> c) {
            throw new UnsupportedOperationException();
        }
    }

    private final Set<SelectionKey> keys = Collections.synchronizedSet(new HashSet<>());
    private final Set<SelectionKey> selected = new HashSet<>();
    private final Set<SelectionKey> publicKeys = Collections.unmodifiableSet(keys);
    private final Set<SelectionKey> publicSelected = new Selected(selected);
    private int bell;
    private boolean busy;

    SelectorImpl(SelectorProvider provider) throws IOException {
        super(provider);
        bell = Connection.checked(SocketCalls.bell());
    }

    private void needOpen() {
        if (!isOpen()) throw new ClosedSelectorException();
    }

    public Set<SelectionKey> keys() {
        needOpen();
        return publicKeys;
    }

    public Set<SelectionKey> selectedKeys() {
        needOpen();
        return publicSelected;
    }

    protected SelectionKey register(AbstractSelectableChannel ch, int ops, Object att) {
        if (!(ch instanceof Selectable)) throw new IllegalSelectorException();
        SelectionKeyImpl key = new SelectionKeyImpl(this, ch);
        key.attach(att);
        needOpen();
        key.interestOps(ops);
        keys.add(key);
        return key;
    }

    /** Lets go of the keys that were cancelled. */
    private void drop() {
        Set<SelectionKey> gone = cancelledKeys();
        synchronized (gone) {
            for (SelectionKey key : gone) {
                keys.remove(key);
                selected.remove(key);
                deregister((AbstractSelectionKey) key);
            }
            gone.clear();
        }
    }

    public int selectNow() throws IOException {
        return select(null, SocketCalls.AT_ONCE);
    }

    public int select() throws IOException {
        return select(null, 0);
    }

    public int select(long timeout) throws IOException {
        if (timeout < 0) throw new IllegalArgumentException("Negative timeout");
        return select(null, (int) Math.min(timeout, Integer.MAX_VALUE));
    }

    public int select(Consumer<SelectionKey> action, long timeout) throws IOException {
        Objects.requireNonNull(action);
        if (timeout < 0) throw new IllegalArgumentException("Negative timeout");
        return select(action, (int) Math.min(timeout, Integer.MAX_VALUE));
    }

    public int selectNow(Consumer<SelectionKey> action) throws IOException {
        return select(Objects.requireNonNull(action), SocketCalls.AT_ONCE);
    }

    private synchronized int select(Consumer<SelectionKey> action, int millis) throws IOException {
        needOpen();
        if (busy) throw new IllegalStateException("select in progress");
        busy = true;
        try {
            synchronized (publicSelected) {
                return find(action, millis);
            }
        } finally {
            busy = false;
        }
    }

    private int find(Consumer<SelectionKey> action, int millis) throws IOException {
        drop();
        List<SelectionKey> all;
        synchronized (keys) {
            all = List.copyOf(keys);
        }
        SelectionKeyImpl[] asked = new SelectionKeyImpl[all.size()];
        int[] files = new int[asked.length];
        int[] events = new int[asked.length];
        int count = 0;
        for (SelectionKey one : all) {
            SelectionKeyImpl key = (SelectionKeyImpl) one;
            int interest = key.interest();
            if (interest == 0 || !key.isValid()) continue;
            asked[count] = key;
            files[count] = ((Selectable) key.channel()).file();
            events[count++] = ((interest & (SelectionKey.OP_READ | SelectionKey.OP_ACCEPT)) != 0 ? 1 : 0) | ((interest & (SelectionKey.OP_WRITE | SelectionKey.OP_CONNECT)) != 0 ? 2 : 0);
        }
        int found = Connection.checked(SocketCalls.select(files, events, count, bell, Thread.currentThread().isInterrupted() ? SocketCalls.AT_ONCE : millis));
        // Another thread closed it: that is no more than the end of the waiting.
        if (!isOpen()) return 0;
        drop();
        int changed = 0;
        for (int i = 0; i < count && found > 0; i++) {
            SelectionKeyImpl key = asked[i];
            if (events[i] == 0 || !key.isValid()) continue;
            int ready = ((Selectable) key.channel()).ready((events[i] & 1) != 0, (events[i] & 2) != 0) & key.interest();
            if (ready == 0) continue;
            if (action != null) {
                key.ready = ready;
                changed++;
                action.accept(key);
                needOpen();
            } else if (selected.add(key)) {
                key.ready = ready;
                changed++;
            } else if ((key.ready | ready) != key.ready) {
                key.ready |= ready;
                changed++;
            }
        }
        return changed;
    }

    public Selector wakeup() {
        if (isOpen()) SocketCalls.ring(bell);
        return this;
    }

    protected void implCloseSelector() throws IOException {
        SocketCalls.ring(bell);
        synchronized (this) {
            synchronized (publicSelected) {
                SocketCalls.close(bell);
                for (SelectionKey key : List.copyOf(keys)) deregister((AbstractSelectionKey) key);
                keys.clear();
                selected.clear();
                cancelledKeys().clear();
            }
        }
    }
}
