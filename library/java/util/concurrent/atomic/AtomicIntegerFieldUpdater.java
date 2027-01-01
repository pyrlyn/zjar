package java.util.concurrent.atomic;

import java.lang.reflect.UpdatedField;
import java.util.function.IntBinaryOperator;
import java.util.function.IntUnaryOperator;

public abstract class AtomicIntegerFieldUpdater<T> {
    private static final class OfField<T> extends AtomicIntegerFieldUpdater<T> {
        private final UpdatedField field;

        OfField(UpdatedField field) {
            this.field = field;
        }

        @Override
        public boolean compareAndSet(T obj, int expect, int update) {
            if (get(obj) != expect) return false;
            field.set(obj, update);
            return true;
        }

        @Override
        public boolean weakCompareAndSet(T obj, int expect, int update) {
            return compareAndSet(obj, expect, update);
        }

        @Override
        public void set(T obj, int newValue) {
            field.set(obj, newValue);
        }

        @Override
        public void lazySet(T obj, int newValue) {
            field.set(obj, newValue);
        }

        @Override
        public int get(T obj) {
            return (Integer) field.get(obj);
        }
    }

    protected AtomicIntegerFieldUpdater() {}

    public static <U> AtomicIntegerFieldUpdater<U> newUpdater(Class<U> tclass, String fieldName) {
        return new OfField<>(UpdatedField.of(tclass, int.class, false, fieldName));
    }

    public abstract boolean compareAndSet(T obj, int expect, int update);

    public abstract boolean weakCompareAndSet(T obj, int expect, int update);

    public abstract void set(T obj, int newValue);

    public abstract void lazySet(T obj, int newValue);

    public abstract int get(T obj);

    public int getAndSet(T obj, int newValue) {
        for (;;) {
            int old = get(obj);
            if (compareAndSet(obj, old, newValue)) return old;
        }
    }

    public int getAndIncrement(T obj) {
        return getAndAdd(obj, 1);
    }

    public int getAndDecrement(T obj) {
        return getAndAdd(obj, -1);
    }

    public int getAndAdd(T obj, int delta) {
        for (;;) {
            int old = get(obj);
            if (compareAndSet(obj, old, old + delta)) return old;
        }
    }

    public int incrementAndGet(T obj) {
        return addAndGet(obj, 1);
    }

    public int decrementAndGet(T obj) {
        return addAndGet(obj, -1);
    }

    public int addAndGet(T obj, int delta) {
        for (;;) {
            int old = get(obj);
            if (compareAndSet(obj, old, old + delta)) return old + delta;
        }
    }

    public final int getAndUpdate(T obj, IntUnaryOperator updateFunction) {
        for (;;) {
            int old = get(obj);
            if (compareAndSet(obj, old, updateFunction.applyAsInt(old))) return old;
        }
    }

    public final int updateAndGet(T obj, IntUnaryOperator updateFunction) {
        for (;;) {
            int old = get(obj);
            int made = updateFunction.applyAsInt(old);
            if (compareAndSet(obj, old, made)) return made;
        }
    }

    public final int getAndAccumulate(T obj, int x, IntBinaryOperator accumulatorFunction) {
        for (;;) {
            int old = get(obj);
            if (compareAndSet(obj, old, accumulatorFunction.applyAsInt(old, x))) return old;
        }
    }

    public final int accumulateAndGet(T obj, int x, IntBinaryOperator accumulatorFunction) {
        for (;;) {
            int old = get(obj);
            int made = accumulatorFunction.applyAsInt(old, x);
            if (compareAndSet(obj, old, made)) return made;
        }
    }
}
