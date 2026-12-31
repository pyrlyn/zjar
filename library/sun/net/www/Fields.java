package sun.net.www;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Names and values, as they are asked for or answered. The case of a name does not count. */
public final class Fields {
    private final List<String> names = new ArrayList<>();
    private final List<String> values = new ArrayList<>();

    public static boolean same(String name, String other) {
        return name == null ? other == null : name.equalsIgnoreCase(other);
    }

    private int last(String name) {
        for (int i = names.size() - 1; i >= 0; i--) if (same(names.get(i), name)) return i;
        return -1;
    }

    public int size() {
        return names.size();
    }

    public String name(int n) {
        return n >= 0 && n < names.size() ? names.get(n) : null;
    }

    public String value(int n) {
        return n >= 0 && n < values.size() ? values.get(n) : null;
    }

    public String get(String name) {
        return value(last(name));
    }

    public boolean has(String name) {
        return last(name) >= 0;
    }

    public void set(String name, String value) {
        int at = last(name);
        if (at < 0) add(name, value);
        else values.set(at, value);
    }

    public void setIfMissing(String name, String value) {
        if (!has(name)) add(name, value);
    }

    public void add(String name, String value) {
        names.add(name);
        values.add(value);
    }

    public void remove(String name) {
        for (int at = last(name); at >= 0; at = last(name)) {
            names.remove(at);
            values.remove(at);
        }
    }

    /** All but those with some names. */
    public Map<String, List<String>> all(String... without) {
        Map<String, List<String>> all = new HashMap<>();
        next:
        for (int i = names.size() - 1; i >= 0; i--) {
            String name = names.get(i);
            for (String one : without) if (same(name, one)) continue next;
            // `computeIfAbsent` would give another order.
            if (!all.containsKey(name)) all.put(name, new ArrayList<>());
            all.get(name).add(values.get(i));
        }
        all.replaceAll((name, list) -> Collections.unmodifiableList(list));
        return Collections.unmodifiableMap(all);
    }
}
