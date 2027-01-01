package java.lang;

import java.util.concurrent.ConcurrentHashMap;

/** A value for each class that the program asks about. */
public abstract class ClassValue<T> {
    private static final Object NULL = new Object();

    private final ConcurrentHashMap<Class<?>, Object> values = new ConcurrentHashMap<>();

    protected ClassValue() {}

    protected abstract T computeValue(Class<?> type);

    private static void check(Class<?> type) {
        if (type == null) throw new NullPointerException("Cannot read field \"classValueMap\" because \"type\" is null");
    }

    @SuppressWarnings("unchecked")
    public T get(Class<?> type) {
        check(type);
        Object value = values.get(type);
        if (value == null) {
            T made = computeValue(type);
            value = made == null ? NULL : made;
            // Another thread may have been faster, or the method asked for the same class.
            Object before = values.putIfAbsent(type, value);
            if (before != null) value = before;
        }
        return value == NULL ? null : (T) value;
    }

    public void remove(Class<?> type) {
        check(type);
        values.remove(type);
    }
}
