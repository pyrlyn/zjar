package java.lang;

import java.util.IdentityHashMap;
import java.util.function.Supplier;

/** A thread keeps the value until it ends or `remove`, not only as long as this object is in use. */
public class ThreadLocal<T> {
    public ThreadLocal() {}

    private static final class Supplied<T> extends ThreadLocal<T> {
        private final Supplier<? extends T> supplier;

        Supplied(Supplier<? extends T> supplier) {
            if (supplier == null) throw new NullPointerException();
            this.supplier = supplier;
        }

        protected T initialValue() {
            return supplier.get();
        }
    }

    public static <S> ThreadLocal<S> withInitial(Supplier<? extends S> supplier) {
        return new Supplied<>(supplier);
    }

    protected T initialValue() {
        return null;
    }

    IdentityHashMap<ThreadLocal<?>, Object> values(Thread of) {
        return of.locals;
    }

    IdentityHashMap<ThreadLocal<?>, Object> begin(Thread of) {
        return of.locals = new IdentityHashMap<>();
    }

    @SuppressWarnings("unchecked")
    public T get() {
        Thread it = Thread.currentThread();
        IdentityHashMap<ThreadLocal<?>, Object> values = values(it);
        if (values != null) {
            Object value = values.get(this);
            if (value != null || values.containsKey(this)) return (T) value;
        }
        T value = initialValue();
        set(it, value);
        return value;
    }

    public void set(T value) {
        set(Thread.currentThread(), value);
    }

    private void set(Thread it, T value) {
        IdentityHashMap<ThreadLocal<?>, Object> values = values(it);
        if (values == null) values = begin(it);
        values.put(this, value);
    }

    public void remove() {
        IdentityHashMap<ThreadLocal<?>, Object> values = values(Thread.currentThread());
        if (values != null) values.remove(this);
    }
}
