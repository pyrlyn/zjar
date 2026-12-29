package java.net;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What a program asks for with a connection. The case of a name does not count. */
final class RequestFields {
    private final List<String> names = new ArrayList<>();
    private final List<String> values = new ArrayList<>();

    private int last(String name) {
        for (int i = names.size() - 1; i >= 0; i--) if (names.get(i).equalsIgnoreCase(name)) return i;
        return -1;
    }

    String get(String name) {
        int at = last(name);
        return at < 0 ? null : values.get(at);
    }

    void set(String name, String value) {
        int at = last(name);
        if (at < 0) add(name, value);
        else values.set(at, value);
    }

    void add(String name, String value) {
        names.add(name);
        values.add(value);
    }

    Map<String, List<String>> all() {
        Map<String, List<String>> all = new HashMap<>();
        for (int i = names.size() - 1; i >= 0; i--) {
            // `computeIfAbsent` would give another order.
            if (!all.containsKey(names.get(i))) all.put(names.get(i), new ArrayList<>());
            all.get(names.get(i)).add(values.get(i));
        }
        all.replaceAll((name, list) -> Collections.unmodifiableList(list));
        return Collections.unmodifiableMap(all);
    }
}
