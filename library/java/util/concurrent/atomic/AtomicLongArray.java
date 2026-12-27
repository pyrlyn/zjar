package java.util.concurrent.atomic;

import java.io.Serializable;
import java.util.function.LongBinaryOperator;
import java.util.function.LongUnaryOperator;

/** No method here can lose the turn (`isAtomic` in library.zig), unless it calls the program. */
public class AtomicLongArray implements Serializable {
    private static final long serialVersionUID = 1;

    private final long[] array;

    public AtomicLongArray(int length) {
        array = new long[length];
    }

    public AtomicLongArray(long[] array) {
        this.array = array.clone();
    }

    public final int length() {
        return array.length;
    }

    public final long get(int i) {
        return array[i];
    }

    public final void set(int i, long newValue) {
        array[i] = newValue;
    }

    public final void lazySet(int i, long newValue) {
        array[i] = newValue;
    }

    public final long getAndSet(int i, long newValue) {
        long old = array[i];
        array[i] = newValue;
        return old;
    }

    public final boolean compareAndSet(int i, long expectedValue, long newValue) {
        if (array[i] != expectedValue) return false;
        array[i] = newValue;
        return true;
    }

    @Deprecated(since = "9")
    public final boolean weakCompareAndSet(int i, long expectedValue, long newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }

    public final boolean weakCompareAndSetPlain(int i, long expectedValue, long newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }

    public final long getAndIncrement(int i) {
        return getAndAdd(i, 1);
    }

    public final long getAndDecrement(int i) {
        return getAndAdd(i, -1);
    }

    public final long getAndAdd(int i, long delta) {
        long old = array[i];
        array[i] = old + delta;
        return old;
    }

    public final long incrementAndGet(int i) {
        return addAndGet(i, 1);
    }

    public final long decrementAndGet(int i) {
        return addAndGet(i, -1);
    }

    public long addAndGet(int i, long delta) {
        long sum = array[i] + delta;
        array[i] = sum;
        return sum;
    }

    public final long getAndUpdate(int i, LongUnaryOperator updateFunction) {
        for (;;) {
            long old = array[i];
            if (compareAndSet(i, old, updateFunction.applyAsLong(old))) return old;
        }
    }

    public final long updateAndGet(int i, LongUnaryOperator updateFunction) {
        for (;;) {
            long old = array[i];
            long made = updateFunction.applyAsLong(old);
            if (compareAndSet(i, old, made)) return made;
        }
    }

    public final long getAndAccumulate(int i, long x, LongBinaryOperator accumulatorFunction) {
        for (;;) {
            long old = array[i];
            if (compareAndSet(i, old, accumulatorFunction.applyAsLong(old, x))) return old;
        }
    }

    public final long accumulateAndGet(int i, long x, LongBinaryOperator accumulatorFunction) {
        for (;;) {
            long old = array[i];
            long made = accumulatorFunction.applyAsLong(old, x);
            if (compareAndSet(i, old, made)) return made;
        }
    }

    public String toString() {
        if (array.length == 0) return "[]";
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; i < array.length; i++) {
            if (i != 0) text.append(", ");
            text.append(get(i));
        }
        return text.append(']').toString();
    }

    public final long getPlain(int i) {
        return array[i];
    }

    public final long getOpaque(int i) {
        return array[i];
    }

    public final long getAcquire(int i) {
        return array[i];
    }

    public final void setPlain(int i, long newValue) {
        array[i] = newValue;
    }

    public final void setOpaque(int i, long newValue) {
        array[i] = newValue;
    }

    public final void setRelease(int i, long newValue) {
        array[i] = newValue;
    }

    public final long compareAndExchange(int i, long expectedValue, long newValue) {
        long old = array[i];
        if (old == expectedValue) array[i] = newValue;
        return old;
    }

    public final long compareAndExchangeAcquire(int i, long expectedValue, long newValue) {
        long old = array[i];
        if (old == expectedValue) array[i] = newValue;
        return old;
    }

    public final long compareAndExchangeRelease(int i, long expectedValue, long newValue) {
        long old = array[i];
        if (old == expectedValue) array[i] = newValue;
        return old;
    }

    public final boolean weakCompareAndSetVolatile(int i, long expectedValue, long newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }

    public final boolean weakCompareAndSetAcquire(int i, long expectedValue, long newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }

    public final boolean weakCompareAndSetRelease(int i, long expectedValue, long newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }
}
