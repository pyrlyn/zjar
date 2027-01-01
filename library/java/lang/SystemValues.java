package java.lang;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** What {@link System}, {@link Runtime} and the numbers know of the computer. src/library.zig calls these methods. */
final class SystemValues {
    private static final int SYSTEM_VERSION = 0, USER = 1, HOME = 2, DIRECTORY = 3, TEMPORARY = 4;
    static final int PROCESSORS = 0, MEMORY = 1, TAKEN = 2, USED = 3;

    private static Properties properties = initial();

    private SystemValues() {}

    /** One of the texts above, or null if the system does not say. */
    private static native String text(int which);

    /** One of the numbers above. */
    static native long number(int which);

    /** A variable of the environment as {@code name=value}, or null after the last one. */
    private static native String variable(int at);

    private static Properties initial() {
        Properties all = new Properties();
        // There is no Java here. These say what the program was compiled for.
        all.setProperty("java.version", "17");
        all.setProperty("java.specification.version", "17");
        all.setProperty("java.vm.specification.version", "17");
        all.setProperty("java.class.version", "61.0");
        all.setProperty("java.vendor", "zjar");
        all.setProperty("java.vm.name", "zjar");
        all.setProperty("java.class.path", "");
        all.setProperty("os.name", "Mac OS X");
        all.setProperty("os.arch", "aarch64");
        all.setProperty("file.separator", "/");
        all.setProperty("path.separator", ":");
        all.setProperty("line.separator", "\n");
        all.setProperty("file.encoding", "UTF-8");
        all.setProperty("native.encoding", "UTF-8");
        put(all, "os.version", text(SYSTEM_VERSION));
        put(all, "user.name", text(USER));
        put(all, "user.home", text(HOME));
        put(all, "user.dir", text(DIRECTORY));
        put(all, "java.io.tmpdir", text(TEMPORARY));
        return all;
    }

    private static void put(Properties all, String key, String value) {
        if (value != null) all.setProperty(key, value);
    }

    private static void check(String key) {
        if (key == null) throw new NullPointerException("key can't be null");
        if (key.isEmpty()) throw new IllegalArgumentException("key can't be empty");
    }

    static Properties getProperties() {
        return properties;
    }

    static void setProperties(Properties props) {
        properties = props == null ? initial() : props;
    }

    static String getProperty(String key) {
        check(key);
        return properties.getProperty(key);
    }

    static String getProperty(String key, String def) {
        check(key);
        return properties.getProperty(key, def);
    }

    static String setProperty(String key, String value) {
        check(key);
        return (String) properties.setProperty(key, value);
    }

    static String clearProperty(String key) {
        check(key);
        return (String) properties.remove(key);
    }

    /** The property, or null where the methods of the numbers do not throw. */
    private static String given(String name) {
        return name == null || name.isEmpty() ? null : getProperty(name);
    }

    static boolean getBoolean(String name) {
        return Boolean.parseBoolean(given(name));
    }

    static Integer getInteger(String nm, Integer val) {
        String text = given(nm);
        if (text == null) return val;
        try {
            return decodeInteger(text);
        } catch (NumberFormatException e) {
            return val;
        }
    }

    static Long getLong(String nm, Long val) {
        String text = given(nm);
        if (text == null) return val;
        try {
            return decodeLong(text);
        } catch (NumberFormatException e) {
            return val;
        }
    }

    /** Where the digits begin, after the sign and what tells the radix. */
    private static int start(String nm, int radix) {
        int at = nm.charAt(0) == '-' || nm.charAt(0) == '+' ? 1 : 0;
        if (radix == 16) return nm.startsWith("#", at) ? at + 1 : at + 2;
        return radix == 8 ? at + 1 : at;
    }

    private static int radix(String nm) {
        if (nm.isEmpty()) throw new NumberFormatException("Zero length string");
        int at = nm.charAt(0) == '-' || nm.charAt(0) == '+' ? 1 : 0;
        if (nm.startsWith("0x", at) || nm.startsWith("0X", at) || nm.startsWith("#", at)) return 16;
        return nm.startsWith("0", at) && nm.length() > at + 1 ? 8 : 10;
    }

    /** The digits with a minus if there is one, so that the least number has a place too. */
    private static String digits(String nm, int radix) {
        int start = start(nm, radix);
        if (nm.startsWith("-", start) || nm.startsWith("+", start)) throw new NumberFormatException("Sign character in wrong position");
        String digits = nm.substring(start);
        return nm.charAt(0) == '-' ? "-" + digits : digits;
    }

    static Integer decodeInteger(String nm) {
        int radix = radix(nm);
        return Integer.valueOf(digits(nm, radix), radix);
    }

    static Long decodeLong(String nm) {
        int radix = radix(nm);
        return Long.valueOf(digits(nm, radix), radix);
    }

    static Byte decodeByte(String nm) {
        return (byte) decodeWithin(nm, Byte.MIN_VALUE, Byte.MAX_VALUE);
    }

    static Short decodeShort(String nm) {
        return (short) decodeWithin(nm, Short.MIN_VALUE, Short.MAX_VALUE);
    }

    private static int decodeWithin(String nm, int least, int most) {
        int i = decodeInteger(nm);
        if (i < least || i > most) throw new NumberFormatException("Value " + i + " out of range from input " + nm);
        return i;
    }

    static String getenv(String name) {
        return Environment.all.get(name);
    }

    static String mapLibraryName(String name) {
        if (name == null) throw new NullPointerException();
        return "lib" + name + ".dylib";
    }

    static Map<String, String> getenv() {
        return Environment.all;
    }

    /** What the environment was when the program first asked. */
    static class Environment extends AbstractMap<String, String> {
        static final Map<String, String> all = Collections.unmodifiableMap(new Environment());

        final HashMap<String, String> variables;

        private Environment() {
            int last = 0, count = 0;
            for (String text; (text = variable(last)) != null; last++) {
                if (text.indexOf('=') >= 0) count++;
            }
            // The order in Java comes from this size, and from putting the first one last.
            variables = new HashMap<>(count + 3);
            while (--last >= 0) {
                String text = variable(last);
                // What has no such sign is no variable. A name can be empty.
                int end = text.indexOf('=');
                if (end >= 0) variables.put(text.substring(0, end), text.substring(end + 1));
            }
        }

        Environment(HashMap<String, String> variables) {
            this.variables = variables;
        }

        static String text(Object o) {
            if (o == null) throw new NullPointerException("Cannot invoke \"String.getBytes()\" because \"str\" is null");
            return (String) o;
        }

        public int size() {
            return variables.size();
        }

        public String get(Object key) {
            return variables.get(text(key));
        }

        public boolean containsKey(Object key) {
            return variables.containsKey(text(key));
        }

        public boolean containsValue(Object value) {
            return variables.containsValue(text(value));
        }

        public Set<Map.Entry<String, String>> entrySet() {
            return variables.entrySet();
        }
    }
}
