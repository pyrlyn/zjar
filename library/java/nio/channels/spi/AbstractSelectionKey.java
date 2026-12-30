package java.nio.channels.spi;

import java.nio.channels.SelectionKey;

public abstract class AbstractSelectionKey extends SelectionKey {
    private volatile boolean cancelled;

    protected AbstractSelectionKey() {}

    public final boolean isValid() {
        return !cancelled;
    }

    /** Without the selector, which is closed. */
    void end() {
        cancelled = true;
    }

    public final void cancel() {
        AbstractSelector selector = (AbstractSelector) selector();
        if (cancelled) return;
        cancelled = true;
        if (selector != null) selector.cancel(this);
    }
}
