package java.util.concurrent;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

public interface ConcurrentMap<K, V> extends Map<K, V> {
    default V getOrDefault(Object key, V defaultValue) {
        V value = get(key);
        return value == null ? defaultValue : value;
    }

    default void forEach(BiConsumer<? super K, ? super V> action) {
        if (action == null) throw new NullPointerException();
        for (Map.Entry<K, V> entry : entrySet()) {
            K key;
            V value;
            try {
                key = entry.getKey();
                value = entry.getValue();
            } catch (IllegalStateException gone) {
                continue;
            }
            action.accept(key, value);
        }
    }

    V putIfAbsent(K key, V value);

    boolean remove(Object key, Object value);

    boolean replace(K key, V oldValue, V newValue);

    V replace(K key, V value);

    default void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        if (function == null) throw new NullPointerException();
        forEach((key, value) -> {
            V old = value;
            while (!replace(key, old, function.apply(key, old))) {
                old = get(key);
                if (old == null) break;
            }
        });
    }

    default V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
        if (mappingFunction == null) throw new NullPointerException();
        V old = get(key);
        if (old != null) return old;
        V value = mappingFunction.apply(key);
        if (value == null) return null;
        old = putIfAbsent(key, value);
        return old == null ? value : old;
    }

    default V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        if (remappingFunction == null) throw new NullPointerException();
        for (;;) {
            V old = get(key);
            if (old == null) return null;
            V value = remappingFunction.apply(key, old);
            if (value == null ? remove(key, old) : replace(key, old, value)) return value;
        }
    }

    default V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        for (;;) {
            V old = get(key);
            V value = remappingFunction.apply(key, old);
            if (value != null) {
                if (old == null ? putIfAbsent(key, value) == null : replace(key, old, value)) return value;
            } else if (old == null || remove(key, old)) {
                return null;
            }
        }
    }

    default V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
        if (remappingFunction == null || value == null) throw new NullPointerException();
        for (;;) {
            V old = get(key);
            if (old == null) {
                if (putIfAbsent(key, value) == null) return value;
                continue;
            }
            V merged = remappingFunction.apply(old, value);
            if (merged == null ? remove(key, old) : replace(key, old, merged)) return merged;
        }
    }
}
