package java.util.jar;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class Attributes implements Map<Object, Object>, Cloneable {
    protected Map<Object, Object> map;

    public Attributes() {
        this(11);
    }

    public Attributes(int size) {
        map = new LinkedHashMap<>(size);
    }

    public Attributes(Attributes attr) {
        map = new LinkedHashMap<>(attr);
    }

    public Object get(Object name) {
        return map.get(name);
    }

    public String getValue(String name) {
        return (String) get(Name.of(name));
    }

    public String getValue(Name name) {
        return (String) get(name);
    }

    public Object put(Object name, Object value) {
        return map.put((Name) name, (String) value);
    }

    public String putValue(String name, String value) {
        return (String) put(Name.of(name), value);
    }

    public Object remove(Object name) {
        return map.remove(name);
    }

    public boolean containsValue(Object value) {
        return map.containsValue(value);
    }

    public boolean containsKey(Object name) {
        return map.containsKey(name);
    }

    public void putAll(Map<?, ?> attr) {
        if (!(attr instanceof Attributes)) throw new ClassCastException();
        for (Map.Entry<?, ?> each : attr.entrySet()) put(each.getKey(), each.getValue());
    }

    public void clear() {
        map.clear();
    }

    public int size() {
        return map.size();
    }

    public boolean isEmpty() {
        return map.isEmpty();
    }

    public Set<Object> keySet() {
        return map.keySet();
    }

    public Collection<Object> values() {
        return map.values();
    }

    public Set<Map.Entry<Object, Object>> entrySet() {
        return map.entrySet();
    }

    public boolean equals(Object o) {
        return map.equals(o);
    }

    public int hashCode() {
        return map.hashCode();
    }

    public Object clone() {
        return new Attributes(this);
    }

    /** The attributes of an entry with the empty line after them. */
    void write(DataOutputStream out) throws IOException {
        for (Map.Entry<Object, Object> each : entrySet()) writeLine(out, each.getKey() + ": " + each.getValue());
        writeEnd(out);
    }

    /** The version comes first. Without one Java writes nothing but the empty line. */
    void writeMain(DataOutputStream out) throws IOException {
        Name first = Name.MANIFEST_VERSION;
        String version = getValue(first);
        if (version == null) {
            first = Name.SIGNATURE_VERSION;
            version = getValue(first);
        }
        if (version != null) {
            writeLine(out, first + ": " + version);
            for (Map.Entry<Object, Object> each : entrySet()) if (!each.getKey().equals(first)) writeLine(out, each.getKey() + ": " + each.getValue());
        }
        writeEnd(out);
    }

    /** No line has more than 72 bytes. */
    static void writeLine(DataOutputStream out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int end = Math.min(bytes.length, 72);
        out.write(bytes, 0, end);
        while (end < bytes.length) {
            writeEnd(out);
            out.write(' ');
            int size = Math.min(bytes.length - end, 71);
            out.write(bytes, end, size);
            end += size;
        }
        writeEnd(out);
    }

    private static void writeEnd(DataOutputStream out) throws IOException {
        out.write('\r');
        out.write('\n');
    }

    /** Reads up to an empty line. */
    void read(ManifestLines lines) throws IOException {
        for (boolean isFirst = true; lines.next() && lines.length > 0; isFirst = false) {
            if (lines.startsWithSpace()) throw lines.error(isFirst ? "misplaced continuation line" : "invalid header field");
            int colon = 0;
            while (colon < lines.length && lines.at(colon) != ':') colon++;
            if (colon + 1 >= lines.length || lines.at(colon + 1) != ' ') throw lines.error("invalid header field");
            String name = lines.text(0, colon);
            String value = lines.textWithNext(colon + 2);
            if (value == null) return;
            try {
                putValue(name, value);
            } catch (IllegalArgumentException e) {
                throw lines.error("invalid header field name: " + name);
            }
        }
    }

    public static class Name {
        public static final Name MANIFEST_VERSION = new Name("Manifest-Version");
        public static final Name SIGNATURE_VERSION = new Name("Signature-Version");
        public static final Name CONTENT_TYPE = new Name("Content-Type");
        public static final Name CLASS_PATH = new Name("Class-Path");
        public static final Name MAIN_CLASS = new Name("Main-Class");
        public static final Name SEALED = new Name("Sealed");
        public static final Name EXTENSION_LIST = new Name("Extension-List");
        public static final Name EXTENSION_NAME = new Name("Extension-Name");
        public static final Name EXTENSION_INSTALLATION = new Name("Extension-Installation");
        public static final Name IMPLEMENTATION_TITLE = new Name("Implementation-Title");
        public static final Name IMPLEMENTATION_VERSION = new Name("Implementation-Version");
        public static final Name IMPLEMENTATION_VENDOR = new Name("Implementation-Vendor");
        public static final Name IMPLEMENTATION_VENDOR_ID = new Name("Implementation-Vendor-Id");
        public static final Name IMPLEMENTATION_URL = new Name("Implementation-URL");
        public static final Name SPECIFICATION_TITLE = new Name("Specification-Title");
        public static final Name SPECIFICATION_VERSION = new Name("Specification-Version");
        public static final Name SPECIFICATION_VENDOR = new Name("Specification-Vendor");
        public static final Name MULTI_RELEASE = new Name("Multi-Release");

        private final String name;
        private final int hash;

        public Name(String name) {
            int hash = 0;
            boolean isName = !Objects.requireNonNull(name, "name").isEmpty() && name.length() <= 70;
            for (int i = 0; isName && i < name.length(); i++) {
                char c = name.charAt(i);
                if (c >= 'a' && c <= 'z') hash = hash * 31 + c - ('a' - 'A');
                else if (c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_' || c == '-') hash = hash * 31 + c;
                else isName = false;
            }
            if (!isName) throw new IllegalArgumentException(name);
            this.name = name;
            this.hash = hash;
        }

        /** Java looks for the name in a map. */
        static Name of(String name) {
            if (name == null) throw new NullPointerException("Cannot invoke \"Object.hashCode()\" because \"pk\" is null");
            return new Name(name);
        }

        public boolean equals(Object o) {
            return o instanceof Name other && name.equalsIgnoreCase(other.name);
        }

        public int hashCode() {
            return hash;
        }

        public String toString() {
            return name;
        }
    }
}
