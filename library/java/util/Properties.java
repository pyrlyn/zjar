package java.util;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.StreamCorruptedException;
import java.io.UnsupportedEncodingException;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/** As in Java, the entries are those of a {@link ConcurrentHashMap}, and the {@link Hashtable} has none. */
public class Properties extends Hashtable<Object, Object> {
    private static final long serialVersionUID = 1;

    protected volatile Properties defaults;
    private transient ConcurrentHashMap<Object, Object> map;

    public Properties() {
        this(null, 8);
    }

    public Properties(int initialCapacity) {
        this(null, initialCapacity);
    }

    public Properties(Properties defaults) {
        this(defaults, 8);
    }

    private Properties(Properties defaults, int initialCapacity) {
        super((Void) null);
        map = new ConcurrentHashMap<>(initialCapacity);
        this.defaults = defaults;
    }

    public synchronized Object setProperty(String key, String value) {
        return put(key, value);
    }

    public synchronized void load(Reader reader) throws IOException {
        Objects.requireNonNull(reader, "reader parameter is null");
        new Lines(reader, null).load(this);
    }

    public synchronized void load(InputStream inStream) throws IOException {
        Objects.requireNonNull(inStream, "inStream parameter is null");
        new Lines(null, inStream).load(this);
    }

    /** What reads the text: each line goes on after one that ends with an odd number of backslashes. */
    private static final class Lines {
        private final Reader reader;
        private final InputStream stream;
        private final char[] chars;
        private final byte[] bytes;
        private int count;
        private int at;
        /** One that was read too far, or -1. */
        private int waiting = -1;
        private char[] line = new char[128];
        private int length;
        /** The line began in the one before it. */
        private boolean continued;

        Lines(Reader reader, InputStream stream) {
            this.reader = reader;
            this.stream = stream;
            chars = reader == null ? null : new char[8192];
            bytes = reader == null ? new byte[8192] : null;
        }

        /** The next character, or -1. A byte is one of ISO 8859-1. */
        private int read() throws IOException {
            if (at >= count) {
                count = reader == null ? stream.read(bytes) : reader.read(chars);
                at = 0;
                if (count <= 0) {
                    count = 0;
                    return -1;
                }
            }
            return reader == null ? bytes[at++] & 0xff : chars[at++];
        }

        private static boolean isSpace(int c) {
            return c == ' ' || c == '\t' || c == '\f';
        }

        private static boolean isEnd(int c) {
            return c == '\n' || c == '\r';
        }

        /** Whether there is another line with something in it. */
        private boolean next() throws IOException {
            length = 0;
            // Nothing but space was in this line yet.
            boolean blank = true;
            boolean comment = false;
            continued = false;
            boolean escaped = false;
            for (;;) {
                int c = waiting;
                waiting = -1;
                if (c < 0) c = read();
                if (c < 0) {
                    // A backslash at the end of the text is lost.
                    if (length == 0) return false;
                    if (escaped) length--;
                    return true;
                }
                if (isEnd(c)) {
                    if (escaped) {
                        length--;
                        escaped = false;
                        waiting = read();
                        if (waiting < 0) return true;
                        if (c == '\r' && waiting == '\n') waiting = -1;
                        blank = true;
                        continued = true;
                        continue;
                    }
                    if (length > 0) return true;
                    blank = true;
                    comment = false;
                    continued = false;
                    continue;
                }
                if (comment) continue;
                if (blank) {
                    if (isSpace(c)) continue;
                    blank = false;
                    if (length == 0 && !continued && (c == '#' || c == '!')) {
                        comment = true;
                        continue;
                    }
                }
                if (length == line.length) line = Arrays.copyOf(line, length * 2);
                line[length++] = (char) c;
                escaped = c == '\\' && !escaped;
            }
        }

        void load(Properties into) throws IOException {
            while (next()) {
                int end = 0;
                boolean escaped = false;
                while (end < length) {
                    char c = line[end];
                    if (!escaped && (isSpace(c) || c == '=' || c == ':')) break;
                    escaped = c == '\\' && !escaped;
                    end++;
                }
                int start = end;
                while (start < length && isSpace(line[start])) start++;
                if (start < length && (line[start] == '=' || line[start] == ':')) {
                    start++;
                    while (start < length && isSpace(line[start])) start++;
                }
                String key = plain(0, end);
                String value = plain(start, length);
                into.put(key, value);
            }
        }

        /** Without the backslashes. */
        private String plain(int from, int to) {
            StringBuilder text = new StringBuilder(to - from);
            for (int i = from; i < to; i++) {
                char c = line[i];
                if (c != '\\' || i + 1 == to) {
                    if (c != '\\') text.append(c);
                    continue;
                }
                c = line[++i];
                if (c == 't') c = '\t';
                else if (c == 'r') c = '\r';
                else if (c == 'n') c = '\n';
                else if (c == 'f') c = '\f';
                else if (c == 'u') {
                    if (i + 4 >= to) throw new IllegalArgumentException("Malformed \\uxxxx encoding.");
                    int code = 0;
                    for (int end = i + 4; i < end; ) {
                        char digit = line[++i];
                        int value = digit < 128 ? Character.digit(digit, 16) : -1;
                        if (value < 0) throw new IllegalArgumentException("Malformed \\uxxxx encoding.");
                        code = code * 16 + value;
                    }
                    c = (char) code;
                }
                text.append(c);
            }
            return text.toString();
        }
    }

    /** As {@link #store(OutputStream, String)}, but nobody hears of a stream that is full. */
    @Deprecated
    public void save(OutputStream out, String comments) {
        try {
            store(out, comments);
        } catch (IOException e) {
            // Java says nothing either.
        }
    }

    public void store(Writer writer, String comments) throws IOException {
        store(writer instanceof BufferedWriter ? (BufferedWriter) writer : new BufferedWriter(writer), comments, false);
    }

    public void store(OutputStream out, String comments) throws IOException {
        store(new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.ISO_8859_1)), comments, true);
    }

    public void storeToXML(OutputStream out, String comment) throws IOException {
        storeToXML(out, comment, StandardCharsets.UTF_8);
    }

    public void storeToXML(OutputStream out, String comment, String encoding) throws IOException {
        Objects.requireNonNull(out);
        Objects.requireNonNull(encoding);
        Charset charset;
        try {
            charset = Charset.forName(encoding);
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            throw new UnsupportedEncodingException(encoding);
        }
        storeToXML(out, comment, charset);
    }

    public void storeToXML(OutputStream out, String comment, Charset charset) throws IOException {
        Objects.requireNonNull(out, "OutputStream");
        Objects.requireNonNull(charset, "Charset");
        XmlProperties.store(this, out, comment, charset);
    }

    public synchronized void loadFromXML(InputStream in) throws IOException, InvalidPropertiesFormatException {
        Objects.requireNonNull(in);
        XmlProperties.load(this, in);
    }

    private void store(BufferedWriter out, String comments, boolean escaped) throws IOException {
        StringBuilder text = new StringBuilder();
        if (comments != null) {
            comment(comments, text);
            out.write(text.toString());
            out.newLine();
        }
        out.write("#" + new Date());
        out.newLine();
        synchronized (this) {
            for (Map.Entry<Object, Object> entry : entrySet()) {
                text.setLength(0);
                escape((String) entry.getKey(), true, escaped, text);
                text.append('=');
                escape((String) entry.getValue(), false, escaped, text);
                out.write(text.toString());
                out.newLine();
            }
        }
        out.flush();
    }

    /** Each line begins with one of the characters for a comment. */
    private static void comment(String comments, StringBuilder text) {
        text.append('#');
        int length = comments.length();
        for (int i = 0; i < length; i++) {
            char c = comments.charAt(i);
            if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < length && comments.charAt(i + 1) == '\n') i++;
                text.append(System.lineSeparator());
                if (i + 1 == length || comments.charAt(i + 1) != '#' && comments.charAt(i + 1) != '!') text.append('#');
            } else if (c > 0xff) code(c, text);
            else text.append(c);
        }
    }

    /** Only the first space of a value has a backslash. */
    private static void escape(String from, boolean key, boolean escaped, StringBuilder text) {
        for (int i = 0; i < from.length(); i++) {
            char c = from.charAt(i);
            switch (c) {
                case ' ' -> text.append(key || i == 0 ? "\\ " : " ");
                case '\t' -> text.append("\\t");
                case '\n' -> text.append("\\n");
                case '\r' -> text.append("\\r");
                case '\f' -> text.append("\\f");
                case '=', ':', '#', '!', '\\' -> text.append('\\').append(c);
                default -> {
                    if (escaped && (c < ' ' || c > '~')) code(c, text);
                    else text.append(c);
                }
            }
        }
    }

    private static void code(char c, StringBuilder text) {
        text.append("\\u");
        for (int shift = 12; shift >= 0; shift -= 4) text.append("0123456789ABCDEF".charAt(c >> shift & 15));
    }

    public String getProperty(String key) {
        Object value = map.get(key);
        if (value instanceof String) return (String) value;
        Properties others = defaults;
        return others == null ? null : others.getProperty(key);
    }

    public String getProperty(String key, String defaultValue) {
        String value = getProperty(key);
        return value == null ? defaultValue : value;
    }

    public Enumeration<?> propertyNames() {
        Hashtable<String, Object> all = new Hashtable<>();
        collect(all);
        return all.keys();
    }

    private void collect(Map<String, Object> all) {
        if (defaults != null) defaults.collect(all);
        for (Map.Entry<Object, Object> entry : entrySet()) all.put((String) entry.getKey(), entry.getValue());
    }

    public Set<String> stringPropertyNames() {
        Map<String, String> all = new HashMap<>();
        collectTexts(all);
        return Collections.unmodifiableSet(all.keySet());
    }

    private void collectTexts(Map<String, String> all) {
        if (defaults != null) defaults.collectTexts(all);
        for (Map.Entry<Object, Object> entry : entrySet()) {
            Object key = entry.getKey();
            Object value = entry.getValue();
            if (key instanceof String && value instanceof String) all.put((String) key, (String) value);
        }
    }

    private String[] listed() {
        Map<String, Object> all = new HashMap<>();
        collect(all);
        String[] lines = new String[all.size() + 1];
        lines[0] = "-- listing properties --";
        int count = 1;
        for (Map.Entry<String, Object> entry : all.entrySet()) {
            String value = (String) entry.getValue();
            lines[count++] = entry.getKey() + "=" + (value.length() > 40 ? value.substring(0, 37) + "..." : value);
        }
        return lines;
    }

    public void list(PrintStream out) {
        out.println("-- listing properties --");
        String[] lines = listed();
        for (int i = 1; i < lines.length; i++) out.println(lines[i]);
    }

    public void list(PrintWriter out) {
        out.println("-- listing properties --");
        String[] lines = listed();
        for (int i = 1; i < lines.length; i++) out.println(lines[i]);
    }

    public int size() {
        return map.size();
    }

    public boolean isEmpty() {
        return map.isEmpty();
    }

    public Enumeration<Object> keys() {
        return Collections.enumeration(map.keySet());
    }

    public Enumeration<Object> elements() {
        return Collections.enumeration(map.values());
    }

    public boolean contains(Object value) {
        return map.contains(value);
    }

    public boolean containsValue(Object value) {
        return map.containsValue(value);
    }

    public boolean containsKey(Object key) {
        return map.containsKey(key);
    }

    public Object get(Object key) {
        return map.get(key);
    }

    public synchronized Object put(Object key, Object value) {
        return map.put(key, value);
    }

    public synchronized Object remove(Object key) {
        return map.remove(key);
    }

    public synchronized void putAll(Map<?, ?> t) {
        map.putAll(t);
    }

    public synchronized void clear() {
        map.clear();
    }

    public synchronized String toString() {
        return map.toString();
    }

    public Set<Object> keySet() {
        return map.keySet();
    }

    public Collection<Object> values() {
        return map.values();
    }

    public Set<Map.Entry<Object, Object>> entrySet() {
        return new Entries(map.entrySet());
    }

    /** Nothing can be added. */
    private static final class Entries extends AbstractSet<Map.Entry<Object, Object>> {
        private final Set<Map.Entry<Object, Object>> all;

        Entries(Set<Map.Entry<Object, Object>> all) {
            this.all = all;
        }

        public int size() {
            return all.size();
        }

        public void clear() {
            all.clear();
        }

        public boolean contains(Object o) {
            return all.contains(o);
        }

        public boolean remove(Object o) {
            return all.remove(o);
        }

        public Iterator<Map.Entry<Object, Object>> iterator() {
            return all.iterator();
        }
    }

    public synchronized boolean equals(Object o) {
        return map.equals(o);
    }

    public synchronized int hashCode() {
        return map.hashCode();
    }

    public Object getOrDefault(Object key, Object defaultValue) {
        return map.getOrDefault(key, defaultValue);
    }

    public synchronized void forEach(BiConsumer<? super Object, ? super Object> action) {
        map.forEach(action);
    }

    public synchronized void replaceAll(BiFunction<? super Object, ? super Object, ?> function) {
        map.replaceAll(function);
    }

    public synchronized Object putIfAbsent(Object key, Object value) {
        return map.putIfAbsent(key, value);
    }

    public synchronized boolean remove(Object key, Object value) {
        return map.remove(key, value);
    }

    public synchronized boolean replace(Object key, Object oldValue, Object newValue) {
        return map.replace(key, oldValue, newValue);
    }

    public synchronized Object replace(Object key, Object value) {
        return map.replace(key, value);
    }

    public synchronized Object computeIfAbsent(Object key, Function<? super Object, ?> mappingFunction) {
        return map.computeIfAbsent(key, mappingFunction);
    }

    public synchronized Object computeIfPresent(Object key, BiFunction<? super Object, ? super Object, ?> remappingFunction) {
        return map.computeIfPresent(key, remappingFunction);
    }

    public synchronized Object compute(Object key, BiFunction<? super Object, ? super Object, ?> remappingFunction) {
        return map.compute(key, remappingFunction);
    }

    public synchronized Object merge(Object key, Object value, BiFunction<? super Object, ? super Object, ?> remappingFunction) {
        return map.merge(key, value, remappingFunction);
    }

    protected void rehash() {}

    public synchronized Object clone() {
        Properties copy = (Properties) copy();
        copy.map = new ConcurrentHashMap<>(map);
        return copy;
    }

    /** As a Hashtable without buckets. */
    void writeTable(ObjectOutputStream s) throws IOException {
        int length = room(map.size(), 0.75f, map.size() / 20);
        setTable(length);
        s.defaultWriteObject();
        s.writeInt(length);
        s.writeInt(map.size());
        for (Map.Entry<Object, Object> entry : map.entrySet()) {
            s.writeObject(entry.getKey());
            s.writeObject(entry.getValue());
        }
    }

    void readTable(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        s.readInt();
        int size = s.readInt();
        if (size < 0) throw new StreamCorruptedException("Illegal # of Elements: " + size);
        map = new ConcurrentHashMap<>(Math.max(size, 8));
        for (int i = 0; i < size; i++) {
            Object key = s.readObject();
            map.put(key, s.readObject());
        }
    }
}
