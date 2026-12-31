package java.nio.channels;

import java.io.Closeable;
import java.io.IOException;
import java.nio.channels.spi.SelectorProvider;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

public abstract class Selector implements Closeable {
    protected Selector() {}

    public static Selector open() throws IOException {
        return SelectorProvider.provider().openSelector();
    }

    public abstract boolean isOpen();

    public abstract SelectorProvider provider();

    public abstract Set<SelectionKey> keys();

    public abstract Set<SelectionKey> selectedKeys();

    public abstract int selectNow() throws IOException;

    public abstract int select(long timeout) throws IOException;

    public abstract int select() throws IOException;

    public int select(Consumer<SelectionKey> action, long timeout) throws IOException {
        if (timeout < 0) throw new IllegalArgumentException("Negative timeout");
        return each(action, timeout);
    }

    public int select(Consumer<SelectionKey> action) throws IOException {
        return select(action, 0);
    }

    public int selectNow(Consumer<SelectionKey> action) throws IOException {
        return each(action, -1);
    }

    /** For a selector that only has the methods without an action. */
    private int each(Consumer<SelectionKey> action, long timeout) throws IOException {
        Objects.requireNonNull(action);
        synchronized (this) {
            Set<SelectionKey> selected = selectedKeys();
            synchronized (selected) {
                selected.clear();
                int count = timeout < 0 ? selectNow() : select(timeout);
                List<SelectionKey> found = List.copyOf(selected);
                selected.clear();
                found.forEach(key -> {
                    action.accept(key);
                    if (!isOpen()) throw new ClosedSelectorException();
                });
                return count;
            }
        }
    }

    public abstract Selector wakeup();

    public abstract void close() throws IOException;
}
