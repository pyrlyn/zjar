package java.lang;

import java.util.AbstractSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** What a new process gets. Unlike {@link System#getenv()}, the program can change it. */
final class ProcessEnvironment extends SystemValues.Environment {
    ProcessEnvironment(HashMap<String, String> variables) {
        super(variables);
    }

    private static void checkName(String name) {
        if (name.indexOf('=') >= 0 || name.indexOf('\0') >= 0) throw new IllegalArgumentException("Invalid environment variable name: \"" + name + "\"");
    }

    private static void checkValue(String value) {
        if (value.indexOf('\0') >= 0) throw new IllegalArgumentException("Invalid environment variable value: \"" + value + "\"");
    }

    public String put(String name, String value) {
        checkName(name);
        checkValue(value);
        return variables.put(name, value);
    }

    public String remove(Object key) {
        return variables.remove(text(key));
    }

    public void clear() {
        variables.clear();
    }

    public Set<Map.Entry<String, String>> entrySet() {
        return new Entries(variables.entrySet());
    }

    /** As the system has it. */
    String[] block() {
        String[] all = new String[variables.size()];
        int count = 0;
        for (Map.Entry<String, String> entry : variables.entrySet()) all[count++] = entry.getKey() + "=" + entry.getValue();
        return all;
    }

    private static final class Entries extends AbstractSet<Map.Entry<String, String>> {
        private final Set<Map.Entry<String, String>> all;

        Entries(Set<Map.Entry<String, String>> all) {
            this.all = all;
        }

        public int size() {
            return all.size();
        }

        public void clear() {
            all.clear();
        }

        public boolean contains(Object o) {
            return all.contains(checked(o));
        }

        public boolean remove(Object o) {
            return all.remove(checked(o));
        }

        private static Map.Entry<?, ?> checked(Object o) {
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
            text(entry.getKey());
            text(entry.getValue());
            return entry;
        }

        public Iterator<Map.Entry<String, String>> iterator() {
            Iterator<Map.Entry<String, String>> each = all.iterator();
            return new Iterator<>() {
                public boolean hasNext() {
                    return each.hasNext();
                }

                public Map.Entry<String, String> next() {
                    return new Variable(each.next());
                }

                public void remove() {
                    each.remove();
                }
            };
        }
    }

    private static final class Variable implements Map.Entry<String, String> {
        private final Map.Entry<String, String> entry;

        Variable(Map.Entry<String, String> entry) {
            this.entry = entry;
        }

        public String getKey() {
            return entry.getKey();
        }

        public String getValue() {
            return entry.getValue();
        }

        public String setValue(String value) {
            checkValue(value);
            return entry.setValue(value);
        }

        public boolean equals(Object o) {
            return entry.equals(o);
        }

        public int hashCode() {
            return entry.hashCode();
        }

        public String toString() {
            return entry.toString();
        }
    }
}
