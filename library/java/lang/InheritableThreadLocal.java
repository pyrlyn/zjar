package java.lang;

import java.util.IdentityHashMap;
import java.util.Map;

public class InheritableThreadLocal<T> extends ThreadLocal<T> {
    public InheritableThreadLocal() {}

    protected T childValue(T parentValue) {
        return parentValue;
    }

    IdentityHashMap<ThreadLocal<?>, Object> values(Thread of) {
        return of.inherited;
    }

    IdentityHashMap<ThreadLocal<?>, Object> begin(Thread of) {
        return of.inherited = new IdentityHashMap<>();
    }

    @SuppressWarnings("unchecked")
    private Object child(Object value) {
        return childValue((T) value);
    }

    static IdentityHashMap<ThreadLocal<?>, Object> handOn(IdentityHashMap<ThreadLocal<?>, Object> from) {
        IdentityHashMap<ThreadLocal<?>, Object> to = new IdentityHashMap<>();
        for (Map.Entry<ThreadLocal<?>, Object> entry : from.entrySet()) {
            to.put(entry.getKey(), ((InheritableThreadLocal<?>) entry.getKey()).child(entry.getValue()));
        }
        return to;
    }
}
