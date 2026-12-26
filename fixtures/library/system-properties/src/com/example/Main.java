package com.example;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/** The properties of the system, the environment and `Runtime`, as far as they are the same in Java. */
public final class Main {
    private interface Call {
        Object get();
    }

    private static void show(String name, Call call) {
        try {
            System.out.println(name + ": " + call.get());
        } catch (RuntimeException e) {
            System.out.println(name + " ! " + e);
        }
    }

    private static void properties() {
        for (String key : new String[] {
            "java.specification.version", "java.vm.specification.version", "java.class.version", "os.name", "os.arch", "os.version", "file.separator", "path.separator", "file.encoding", "native.encoding", "user.name", "user.home",
            "user.dir", "java.io.tmpdir", "no.such", "line.separator",
        }) show(key, () -> System.getProperty(key).replace("\n", "newline"));
        show("version", () -> System.getProperty("java.version").startsWith("17"));
        for (String key : new String[] {"java.vendor", "java.vm.name", "java.class.path"}) show(key, () -> System.getProperty(key) != null);
        show("null", () -> System.getProperty(null));
        show("empty", () -> System.getProperty(""));
        show("other", () -> System.getProperty("no.such", "other"));
        show("other", () -> System.getProperty("os.arch", "other"));
        show("other", () -> System.getProperty("no.such", null));
        show("other", () -> System.getProperty(null, "other"));
        show("other", () -> System.getProperty("", "other"));
        show("set", () -> System.setProperty("x", "1"));
        show("set", () -> System.setProperty("x", "2"));
        show("set", () -> System.setProperty(null, "2"));
        show("set", () -> System.setProperty("", "2"));
        show("set", () -> System.setProperty("x", null));
        show("get", () -> System.getProperty("x"));
        show("clear", () -> System.clearProperty("x"));
        show("clear", () -> System.clearProperty("x"));
        show("clear", () -> System.clearProperty(null));
        show("clear", () -> System.clearProperty(""));
        System.setProperty("line.separator", "|");
        System.out.println("lines " + System.lineSeparator().length() + String.format("%n").length());
    }

    private static void all() {
        Properties all = System.getProperties();
        all.put("number", 5);
        show("number", () -> System.getProperty("number"));
        show("clear number", () -> System.clearProperty("number"));
        show("same", () -> all == System.getProperties() && all.getClass() == Properties.class);
        Properties own = new Properties(all);
        own.setProperty("only", "1");
        System.setProperties(own);
        show("own", () -> System.getProperty("only") + System.getProperty("os.arch") + System.getProperties().size());
        System.setProperty("more", "2");
        show("own", () -> own);
        System.setProperties(null);
        show("again", () -> System.getProperty("only") + System.getProperty("os.arch") + System.getProperty("line.separator").length());
        show("again", () -> System.getProperties() == all);
    }

    private static void numbers() {
        String[] texts = {
            "0", "7", "-7", "+7", "0x1F", "0X1f", "-0x1F", "+#ff", "#", "0x", "-", "+", "", "010", "-010", "08", "00", "--1", "+-1", "0x-1", "0-1", "-#-1", " 1", "1 ", "127", "128", "-128", "-129", "0x80", "-0x80", "32767", "32768", "-32768", "-32769",
            "2147483647", "2147483648", "-2147483648", "-2147483649", "0x7fffffff", "0x80000000", "-0x80000000", "0xffffffff", "9223372036854775807", "9223372036854775808", "-9223372036854775808", "-01000000000000000000000", "0x7fffffffffffffff",
            "-#8000000000000000", "1L", "x", "0xg", "true", "TRUE", "٣", "#٣", "0٣",
        };
        for (String text : texts) {
            System.out.println("<" + text + ">");
            show("Byte", () -> Byte.decode(text));
            show("Short", () -> Short.decode(text));
            show("Integer", () -> Integer.decode(text));
            show("Long", () -> Long.decode(text));
            System.setProperty("n", text);
            System.out.println(Integer.getInteger("n") + " " + Integer.getInteger("n", 3) + " " + Integer.getInteger("n", Integer.valueOf(4)) + " " + Integer.getInteger("n", null));
            System.out.println(Long.getLong("n") + " " + Long.getLong("n", 3) + " " + Long.getLong("n", Long.valueOf(4)) + " " + Long.getLong("n", null) + " " + Boolean.getBoolean("n"));
        }
        show("Byte", () -> Byte.decode(null));
        show("Integer", () -> Integer.decode(null));
        show("Long", () -> Long.decode(null));
        System.out.println(Integer.getInteger(null) + " " + Integer.getInteger("") + " " + Integer.getInteger("no.such", 5) + " " + Long.getLong(null, 6) + " " + Long.getLong("", null) + " " + Boolean.getBoolean(null) + Boolean.getBoolean("") + Boolean.getBoolean("no.such"));
    }

    private static void environment() {
        Map<String, String> all = System.getenv();
        show("same", () -> all == System.getenv());
        show("variable", () -> System.getenv("NO_SUCH_VARIABLE"));
        show("null", () -> System.getenv(null));
        show("get null", () -> all.get(null));
        show("get number", () -> all.get(5));
        show("key", () -> all.containsKey("NO_SUCH_VARIABLE"));
        show("key", () -> all.containsKey(null));
        show("key", () -> all.keySet().contains(null));
        show("value", () -> all.containsValue("no such value"));
        show("value", () -> all.containsValue(null));
        show("value", () -> all.values().contains(null));
        show("default", () -> all.getOrDefault("NO_SUCH_VARIABLE", "other"));
        show("default", () -> all.getOrDefault(null, "other"));
        show("put", () -> all.put("a", "b"));
        show("remove", () -> all.remove("a"));
        show("clear", () -> {
            all.clear();
            return "";
        });
        show("copy", () -> all.equals(new HashMap<>(all)) && all.size() == all.entrySet().size());
        int wrong = 0;
        for (Map.Entry<String, String> entry : all.entrySet()) {
            if (!entry.getValue().equals(System.getenv(entry.getKey())) || !all.containsValue(entry.getValue())) wrong++;
        }
        System.out.println(wrong);
    }

    private static void runtime() {
        Runtime runtime = Runtime.getRuntime();
        System.out.println(runtime == Runtime.getRuntime());
        System.out.println(runtime.availableProcessors());
        long most = runtime.maxMemory(), total = runtime.totalMemory(), free = runtime.freeMemory();
        System.out.println((most >= total) + " " + (total > free) + " " + (free >= 0));
        runtime.gc();
        runtime.exit(3);
    }

    public static void main(String[] args) {
        properties();
        all();
        numbers();
        environment();
        runtime();
    }
}
