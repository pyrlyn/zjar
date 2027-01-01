package java.util.concurrent.atomic;

import java.lang.reflect.UpdatedField;
import java.util.function.LongBinaryOperator;
import java.util.function.LongUnaryOperator;

public abstract class AtomicLongFieldUpdater<T> {
    private static final class OfField<T> extends AtomicLongFieldUpdater<T> {
        private final UpdatedField field;

        OfField(UpdatedField field) {
            this.field = field;
        }

        @Override
        public boolean compareAndSet(T obj, long expect, long update) {
            if (get(obj) != expect) return false;
            field.set(obj, update);
            return true;
        }

        @Override
        public boolean weakCompareAndSet(T obj, long expect, long update) {
            return compareAndSet(obj, expect, update);
        }

        @Override
        public void set(T obj, long newValue) {
            field.set(obj, newValue);
        }

        @Override
        public void lazySet(T obj, long newValue) {
            field.set(obj, newValue);
        }

        @Override
        public long get(T obj) {
            return (Long) field.get(obj);
        }
    }

    protected AtomicLongFieldUpdater() {}

    public static <U> AtomicLongFieldUpdater<U> newUpdater(Class<U> tclass, String fieldName) {
        return new OfField<>(UpdatedField.of(tclass, long.class, false, fieldName));
    }

    public abstract boolean compareAndSet(T obj, long expect, long update);

    public abstract boolean weakCompareAndSet(T obj, long expect, long update);

    public abstract void set(T obj, long newValue);

    public abstract void lazySet(T obj, long newValue);

    public abstract long get(T obj);

    public long getAndSet(T obj, long newValue) {
        for (;;) {
            long old = get(obj);
            if (compareAndSet(obj, old, newValue)) return old;
        }
    }

    public long getAndIncrement(T obj) {
        return getAndAdd(obj, 1);
    }

    public long getAndDecrement(T obj) {
        return getAndAdd(obj, -1);
    }

    public long getAndAdd(T obj, long delta) {
        for (;;) {
            long old = get(obj);
            if (compareAndSet(obj, old, old + delta)) return old;
        }
    }

    public long incrementAndGet(T obj) {
        return addAndGet(obj, 1);
    }

    public long decrementAndGet(T obj) {
        return addAndGet(obj, -1);
    }

    public long addAndGet(T obj, long delta) {
        for (;;) {
            long old = get(obj);
            if (compareAndSet(obj, old, old + delta)) return old + delta;
        }
    }

    public final long getAndUpdate(T obj, LongUnaryOperator updateFunction) {
        for (;;) {
            long old = get(obj);
            if (compareAndSet(obj, old, updateFunction.applyAsLong(old))) return old;
        }
    }

    public final long updateAndGet(T obj, LongUnaryOperator updateFunction) {
        for (;;) {
            long old = get(obj);
            long made = updateFunction.applyAsLong(old);
            if (compareAndSet(obj, old, made)) return made;
        }
    }

    public final long getAndAccumulate(T obj, long x, LongBinaryOperator accumulatorFunction) {
        for (;;) {
            long old = get(obj);
            if (compareAndSet(obj, old, accumulatorFunction.applyAsLong(old, x))) return old;
        }
    }

    public final long accumulateAndGet(T obj, long x, LongBinaryOperator accumulatorFunction) {
        for (;;) {
            long old = get(obj);
            long made = accumulatorFunction.applyAsLong(old, x);
            if (compareAndSet(obj, old, made)) return made;
        }
    }
}
