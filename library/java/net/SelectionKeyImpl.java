package java.net;

import java.lang.ref.WeakReference;
import java.nio.channels.CancelledKeyException;
import java.nio.channels.SelectableChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.spi.AbstractSelectionKey;

final class SelectionKeyImpl extends AbstractSelectionKey {
    /** The selector holds its keys. */
    private final WeakReference<Selector> selector;
    private final SelectableChannel channel;
    private volatile int interest;
    volatile int ready;

    SelectionKeyImpl(Selector selector, SelectableChannel channel) {
        this.selector = new WeakReference<>(selector);
        this.channel = channel;
    }

    public SelectableChannel channel() {
        return channel;
    }

    public Selector selector() {
        return selector.get();
    }

    private void needValid() {
        if (!isValid()) throw new CancelledKeyException();
    }

    public int interestOps() {
        needValid();
        return interest;
    }

    /** Without a look at whether it is valid. */
    int interest() {
        return interest;
    }

    public SelectionKey interestOps(int ops) {
        needValid();
        if ((ops & ~channel.validOps()) != 0) throw new IllegalArgumentException();
        interest = ops;
        return this;
    }

    public int readyOps() {
        needValid();
        return ready;
    }

    public String toString() {
        StringBuilder text = new StringBuilder("channel=").append(channel).append(", selector=").append(selector());
        return isValid() ? text.append(", interestOps=").append(interest).append(", readyOps=").append(ready).toString() : text.append(", invalid").toString();
    }
}
