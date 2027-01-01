package java.util.concurrent.atomic;

import java.lang.reflect.UpdatedField;
import java.util.function.BinaryOperator;
import java.util.function.UnaryOperator;

public abstract class AtomicReferenceFieldUpdater<T, V> {
    private static final class OfField<T, V> extends AtomicReferenceFieldUpdater<T, V> {
        private final UpdatedField field;

        OfField(UpdatedField field) {
            this.field = field;
        }

        @Override
        public boolean compareAndSet(T obj, V expect, V update) {
            Object old = field.get(obj);
            field.checkValue(update);
            if (old != expect) return false;
            field.set(obj, update);
            return true;
        }

        @Override
        public boolean weakCompareAndSet(T obj, V expect, V update) {
            return compareAndSet(obj, expect, update);
        }

        @Override
        public void set(T obj, V newValue) {
            field.set(obj, newValue);
        }

        @Override
        public void lazySet(T obj, V newValue) {
            field.set(obj, newValue);
        }

        @Override
        @SuppressWarnings("unchecked")
        public V get(T obj) {
            return (V) field.get(obj);
        }
    }

    protected AtomicReferenceFieldUpdater() {}

    public static <U, W> AtomicReferenceFieldUpdater<U, W> newUpdater(Class<U> tclass, Class<W> vclass, String fieldName) {
        return new OfField<>(UpdatedField.of(tclass, vclass, true, fieldName));
    }

    public abstract boolean compareAndSet(T obj, V expect, V update);

    public abstract boolean weakCompareAndSet(T obj, V expect, V update);

    public abstract void set(T obj, V newValue);

    public abstract void lazySet(T obj, V newValue);

    public abstract V get(T obj);

    public V getAndSet(T obj, V newValue) {
        for (;;) {
            V old = get(obj);
            if (compareAndSet(obj, old, newValue)) return old;
        }
    }

    public final V getAndUpdate(T obj, UnaryOperator<V> updateFunction) {
        for (;;) {
            V old = get(obj);
            if (compareAndSet(obj, old, updateFunction.apply(old))) return old;
        }
    }

    public final V updateAndGet(T obj, UnaryOperator<V> updateFunction) {
        for (;;) {
            V old = get(obj);
            V made = updateFunction.apply(old);
            if (compareAndSet(obj, old, made)) return made;
        }
    }

    public final V getAndAccumulate(T obj, V x, BinaryOperator<V> accumulatorFunction) {
        for (;;) {
            V old = get(obj);
            if (compareAndSet(obj, old, accumulatorFunction.apply(old, x))) return old;
        }
    }

    public final V accumulateAndGet(T obj, V x, BinaryOperator<V> accumulatorFunction) {
        for (;;) {
            V old = get(obj);
            V made = accumulatorFunction.apply(old, x);
            if (compareAndSet(obj, old, made)) return made;
        }
    }
}
