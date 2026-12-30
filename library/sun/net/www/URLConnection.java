package sun.net.www;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One whose answer has fields. What a program asks for ends up among them. */
public abstract class URLConnection extends java.net.URLConnection {
    private final List<String> names = new ArrayList<>();
    private final List<String> values = new ArrayList<>();
    private String type;
    /** Those of the first time that someone asked for all. */
    private Map<String, List<String>> fields;

    public URLConnection(URL u) {
        super(u);
    }

    private void needUnconnected(String key) {
        if (connected) throw new IllegalStateException("Already connected");
        if (key == null) throw new NullPointerException("key cannot be null");
    }

    public void setRequestProperty(String key, String value) {
        needUnconnected(key);
        setField(key, value);
    }

    public void addRequestProperty(String key, String value) {
        needUnconnected(key);
    }

    public String getRequestProperty(String key) {
        needUnconnected("");
        return null;
    }

    public Map<String, List<String>> getRequestProperties() {
        needUnconnected("");
        return Collections.emptyMap();
    }

    private int find(String name) {
        for (int i = names.size() - 1; i >= 0; i--) if (names.get(i).equalsIgnoreCase(name)) return i;
        return -1;
    }

    protected final void setField(String name, String value) {
        int at = find(name);
        if (at >= 0) values.set(at, value);
        else addField(name, value);
    }

    protected final void addField(String name, String value) {
        names.add(name);
        values.add(value);
    }

    /** Connects, if it has to be done for the fields. Without an answer there are none. */
    protected abstract boolean findFields();

    public Map<String, List<String>> getHeaderFields() {
        if (fields == null) {
            if (!findFields()) return Collections.emptyMap();
            Map<String, List<String>> all = new HashMap<>();
            for (int i = names.size() - 1; i >= 0; i--) all.put(names.get(i), Collections.singletonList(values.get(i)));
            fields = Collections.unmodifiableMap(all);
        }
        return fields;
    }

    public String getHeaderField(String name) {
        int at = findFields() ? find(name) : -1;
        return at < 0 ? null : values.get(at);
    }

    public String getHeaderField(int n) {
        return findFields() && n >= 0 && n < values.size() ? values.get(n) : null;
    }

    public String getHeaderFieldKey(int n) {
        return findFields() && n >= 0 && n < names.size() ? names.get(n) : null;
    }

    /** By the field, the first bytes or the end of the address. */
    public String getContentType() {
        if (type == null) type = getHeaderField("content-type");
        if (type != null) return type;
        try {
            type = guessContentTypeFromStream(getInputStream());
        } catch (IOException e) {
            // Then the name has to do.
        }
        if (type == null) type = typeOfName();
        String encoding = getHeaderField("content-encoding");
        if (type == null || encoding != null && !encoding.equalsIgnoreCase("7bit") && !encoding.equalsIgnoreCase("8bit") && !encoding.equalsIgnoreCase("binary")) type = "content/unknown";
        setField("content-type", type);
        return type;
    }

    protected String typeOfName() {
        String name = url.getFile();
        return name.endsWith("/") ? "text/html" : guessContentTypeFromName(name);
    }
}
