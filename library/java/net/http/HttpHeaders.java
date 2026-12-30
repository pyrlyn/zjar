package java.net.http;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.TreeMap;
import java.util.function.BiPredicate;

public final class HttpHeaders {
    private final Map<String, List<String>> all;

    private HttpHeaders(Map<String, List<String>> all) {
        this.all = all;
    }

    public static HttpHeaders of(Map<String, List<String>> headerMap, BiPredicate<String, String> filter) {
        if (filter == null) throw new NullPointerException();
        Map<String, List<String>> all = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, Boolean> names = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, List<String>> entry : headerMap.entrySet()) {
            String name = entry.getKey().trim();
            if (name.isEmpty()) throw new IllegalArgumentException("empty key");
            if (names.put(name, true) != null) throw new IllegalArgumentException("duplicate key: " + name);
            List<String> values = new ArrayList<>();
            for (String value : entry.getValue()) {
                String text = value.trim();
                if (filter.test(name, text)) values.add(text);
            }
            if (!values.isEmpty()) all.put(name, List.copyOf(values));
        }
        return new HttpHeaders(Collections.unmodifiableMap(all));
    }

    public Optional<String> firstValue(String name) {
        List<String> values = allValues(name);
        return values.isEmpty() ? Optional.empty() : Optional.of(values.get(0));
    }

    public OptionalLong firstValueAsLong(String name) {
        List<String> values = allValues(name);
        return values.isEmpty() ? OptionalLong.empty() : OptionalLong.of(Long.parseLong(values.get(0)));
    }

    public List<String> allValues(String name) {
        if (name == null) throw new NullPointerException();
        List<String> values = all.get(name);
        return values == null ? List.of() : values;
    }

    public Map<String, List<String>> map() {
        return all;
    }

    public final boolean equals(Object obj) {
        return obj instanceof HttpHeaders its && all.equals(its.all);
    }

    public final int hashCode() {
        int sum = 0;
        for (Map.Entry<String, List<String>> entry : all.entrySet()) sum += entry.getKey().toLowerCase(Locale.ROOT).hashCode() ^ entry.getValue().hashCode();
        return sum;
    }

    @Override
    public String toString() {
        return super.toString() + " { " + all + " }";
    }
}
