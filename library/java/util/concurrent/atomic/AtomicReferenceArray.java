package java.util.concurrent.atomic;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.function.BinaryOperator;
import java.util.function.UnaryOperator;

/** No method here can lose the turn (`isAtomic` in library.zig), unless it calls the program. */
public class AtomicReferenceArray<E> implements Serializable {
    private static final long serialVersionUID = 1;

    private Object[] array;

    public AtomicReferenceArray(int length) {
        array = new Object[length];
    }

    public AtomicReferenceArray(E[] array) {
        Object[] own = new Object[array.length];
        System.arraycopy(array, 0, own, 0, own.length);
        this.array = own;
    }

    public final int length() {
        return array.length;
    }

    @SuppressWarnings("unchecked")
    public final E get(int i) {
        return (E) array[i];
    }

    public final void set(int i, E newValue) {
        array[i] = newValue;
    }

    public final void lazySet(int i, E newValue) {
        array[i] = newValue;
    }

    public final E getAndSet(int i, E newValue) {
        E old = get(i);
        array[i] = newValue;
        return old;
    }

    public final boolean compareAndSet(int i, E expectedValue, E newValue) {
        if (array[i] != expectedValue) return false;
        array[i] = newValue;
        return true;
    }

    @Deprecated(since = "9")
    public final boolean weakCompareAndSet(int i, E expectedValue, E newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }

    public final boolean weakCompareAndSetPlain(int i, E expectedValue, E newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }

    public final E getAndUpdate(int i, UnaryOperator<E> updateFunction) {
        for (;;) {
            E old = get(i);
            if (compareAndSet(i, old, updateFunction.apply(old))) return old;
        }
    }

    public final E updateAndGet(int i, UnaryOperator<E> updateFunction) {
        for (;;) {
            E old = get(i);
            E made = updateFunction.apply(old);
            if (compareAndSet(i, old, made)) return made;
        }
    }

    public final E getAndAccumulate(int i, E x, BinaryOperator<E> accumulatorFunction) {
        for (;;) {
            E old = get(i);
            if (compareAndSet(i, old, accumulatorFunction.apply(old, x))) return old;
        }
    }

    public final E accumulateAndGet(int i, E x, BinaryOperator<E> accumulatorFunction) {
        for (;;) {
            E old = get(i);
            E made = accumulatorFunction.apply(old, x);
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

    public final E getPlain(int i) {
        return get(i);
    }

    public final E getOpaque(int i) {
        return get(i);
    }

    public final E getAcquire(int i) {
        return get(i);
    }

    public final void setPlain(int i, E newValue) {
        array[i] = newValue;
    }

    public final void setOpaque(int i, E newValue) {
        array[i] = newValue;
    }

    public final void setRelease(int i, E newValue) {
        array[i] = newValue;
    }

    public final E compareAndExchange(int i, E expectedValue, E newValue) {
        E old = get(i);
        if (old == expectedValue) array[i] = newValue;
        return old;
    }

    public final E compareAndExchangeAcquire(int i, E expectedValue, E newValue) {
        E old = get(i);
        if (old == expectedValue) array[i] = newValue;
        return old;
    }

    public final E compareAndExchangeRelease(int i, E expectedValue, E newValue) {
        E old = get(i);
        if (old == expectedValue) array[i] = newValue;
        return old;
    }

    public final boolean weakCompareAndSetVolatile(int i, E expectedValue, E newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }

    public final boolean weakCompareAndSetAcquire(int i, E expectedValue, E newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }

    public final boolean weakCompareAndSetRelease(int i, E expectedValue, E newValue) {
        return compareAndSet(i, expectedValue, newValue);
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        Object[] all = (Object[]) s.readFields().get("array", null);
        if (all == null) throw new InvalidObjectException("Not array type");
        array = new Object[all.length];
        System.arraycopy(all, 0, array, 0, all.length);
    }
}
