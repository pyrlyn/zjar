package java.util.concurrent.atomic;

import java.io.Serializable;

/** No method here can lose the turn (`isAtomic` in library.zig), unless it calls the program. */
public class AtomicBoolean implements Serializable {
    private static final long serialVersionUID = 1;

    /** 1 for true, as in a stream. */
    private volatile int value;

    public AtomicBoolean(boolean initialValue) {
        value = initialValue ? 1 : 0;
    }

    public AtomicBoolean() {}

    public final boolean get() {
        return value != 0;
    }

    public final void set(boolean newValue) {
        value = newValue ? 1 : 0;
    }

    public final void lazySet(boolean newValue) {
        value = newValue ? 1 : 0;
    }

    public final boolean compareAndSet(boolean expectedValue, boolean newValue) {
        if (value != 0 != expectedValue) return false;
        value = newValue ? 1 : 0;
        return true;
    }

    @Deprecated(since = "9")
    public boolean weakCompareAndSet(boolean expectedValue, boolean newValue) {
        return compareAndSet(expectedValue, newValue);
    }

    public boolean weakCompareAndSetPlain(boolean expectedValue, boolean newValue) {
        return compareAndSet(expectedValue, newValue);
    }

    public final boolean getAndSet(boolean newValue) {
        boolean old = value != 0;
        value = newValue ? 1 : 0;
        return old;
    }

    public String toString() {
        return String.valueOf(value != 0);
    }

    public final boolean getPlain() {
        return value != 0;
    }

    public final boolean getOpaque() {
        return value != 0;
    }

    public final boolean getAcquire() {
        return value != 0;
    }

    public final void setPlain(boolean newValue) {
        value = newValue ? 1 : 0;
    }

    public final void setOpaque(boolean newValue) {
        value = newValue ? 1 : 0;
    }

    public final void setRelease(boolean newValue) {
        value = newValue ? 1 : 0;
    }

    public final boolean compareAndExchange(boolean expectedValue, boolean newValue) {
        boolean old = value != 0;
        if (old == expectedValue) value = newValue ? 1 : 0;
        return old;
    }

    public final boolean compareAndExchangeAcquire(boolean expectedValue, boolean newValue) {
        boolean old = value != 0;
        if (old == expectedValue) value = newValue ? 1 : 0;
        return old;
    }

    public final boolean compareAndExchangeRelease(boolean expectedValue, boolean newValue) {
        boolean old = value != 0;
        if (old == expectedValue) value = newValue ? 1 : 0;
        return old;
    }

    public final boolean weakCompareAndSetVolatile(boolean expectedValue, boolean newValue) {
        return compareAndSet(expectedValue, newValue);
    }

    public final boolean weakCompareAndSetAcquire(boolean expectedValue, boolean newValue) {
        return compareAndSet(expectedValue, newValue);
    }

    public final boolean weakCompareAndSetRelease(boolean expectedValue, boolean newValue) {
        return compareAndSet(expectedValue, newValue);
    }
}
