package java.util;

import sun.util.ResourceBundleEnumeration;

public abstract class ListResourceBundle extends ResourceBundle {
    /** Null until the first question. */
    private volatile Map<String, Object> values;

    public ListResourceBundle() {}

    protected abstract Object[][] getContents();

    private synchronized Map<String, Object> values() {
        if (values != null) return values;
        Object[][] contents = getContents();
        HashMap<String, Object> found = new HashMap<>(contents.length);
        for (Object[] pair : contents) {
            String key = (String) pair[0];
            Object value = pair[1];
            if (key == null || value == null) throw new NullPointerException();
            found.put(key, value);
        }
        values = found;
        return found;
    }

    public final Object handleGetObject(String key) {
        Map<String, Object> all = values();
        if (key == null) throw new NullPointerException();
        return all.get(key);
    }

    public Enumeration<String> getKeys() {
        return new ResourceBundleEnumeration(values().keySet(), parent == null ? null : parent.getKeys());
    }

    protected Set<String> handleKeySet() {
        return values().keySet();
    }
}
