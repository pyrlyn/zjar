package com.example;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Map;
import java.util.Properties;

public class Main {
    static void fails(String what, Runnable action) {
        try {
            action.run();
            System.out.println(what + ": no exception");
        } catch (RuntimeException e) {
            System.out.println(what + ": " + e);
        }
    }

    static String shown(String text) {
        StringBuilder all = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c < ' ' || c > '~') all.append('<').append((int) c).append('>');
            else all.append(c);
        }
        return all.toString();
    }

    static void load(String text) throws IOException {
        Properties read = new Properties();
        try {
            read.load(new StringReader(text));
        } catch (IllegalArgumentException e) {
            System.out.println(shown(text) + " -> " + e);
        }
        for (Map.Entry<Object, Object> entry : read.entrySet()) System.out.print("[" + shown((String) entry.getKey()) + "|" + shown((String) entry.getValue()) + "]");
        System.out.println();
        Properties bytes = new Properties();
        byte[] all = new byte[text.length()];
        for (int i = 0; i < all.length; i++) all[i] = (byte) text.charAt(i);
        try {
            bytes.load(new ByteArrayInputStream(all));
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(bytes.equals(read) + " " + bytes.size());
    }

    public static void main(String[] args) throws IOException {
        for (String text : new String[] {
            "a=1\nb = 2\n c : 3 \nd 4\ne\n", "# comment\n! other\\\nkey=value", "long=one \\\n   two \\\r\n\tthree\\\n\nnext=1", "a\\ b\\=c\\:d = e\\tf\\n\\u0041\\\\ \\q",
            "=empty\n:x\n  \t\f\n\r\r\nz", "k\\\n  ey=v", "a==b\nc:=d\ne = = f\ng   h i", "end=\\", "end\\\\=\\\\", "a=\\u00", "b=1\na=\\u00zz\nc=2", "\\#a=#b\n\\u0061=2", "x=1\nx=2", "\u00e9=\u00ff\n", "a\\\n#b=c\\\n#d", "a=b\\\r\\\r\nc", "", "\\\n", "\\", "v= \\ x ", "a\u0000=b", "tail=1\r", "q\\\\\\\n=1",
        }) load(text);
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 3000; i++) big.append("key").append(i).append('=').append("v".repeat(i % 7)).append(i % 3 == 0 ? "\r\n" : "\n");
        big.append("wide=").append("w".repeat(20000));
        Properties many = new Properties();
        many.load(new StringReader(big.toString()));
        System.out.println(many.size() + " " + many.toString().hashCode() + " " + many.getProperty("wide").length() + " " + many.getProperty("key2999"));

        Properties defaults = new Properties();
        defaults.setProperty("color", "red");
        defaults.setProperty("size", "10");
        Properties own = new Properties(defaults);
        System.out.println(own.setProperty("size", "12") + " " + own.setProperty("size", "13") + " " + own.getProperty("size") + " " + own.getProperty("color") + " " + own.get("color") + " " + own.getProperty("none") + " " + own.getProperty("none", "?") + " " + own.size() + " " + own.containsKey("color"));
        System.out.println(own + " " + own.stringPropertyNames() + " " + Collections.list(own.propertyNames()));
        own.put("text", "a value that is much longer than forty characters are");
        own.list(System.out);
        PrintWriter writer = new PrintWriter(System.out);
        own.list(writer);
        writer.flush();
        own.put("number", 5);
        System.out.println(own.getProperty("number") + " " + own.stringPropertyNames());
        fails("list", () -> own.list(System.out));
        fails("names", () -> {
            own.put(1, "x");
            own.propertyNames();
        });
        fails("null", () -> own.setProperty("a", null));
        fails("null", () -> own.setProperty(null, "a"));
        fails("null", () -> own.getProperty(null));
        fails("null", () -> {
            try {
                own.load((java.io.Reader) null);
            } catch (IOException e) {
                System.out.println(e);
            }
        });
        for (Enumeration<Object> keys = own.keys(); keys.hasMoreElements(); ) System.out.print(keys.nextElement() + " ");
        System.out.println(Collections.list(own.elements()));
        System.out.println(own.keySet() + " " + own.values() + " " + own.equals(new Properties()) + " " + own.contains("13") + " " + own.remove("size") + " " + own.merge("color", "blue", (a, b) -> a + "" + b) + " " + own.computeIfAbsent("k", k -> k + "!") + " " + own.hashCode());
        fails("add", () -> own.keySet().add("x"));
        fails("add", () -> own.entrySet().add(Map.entry("x", "y")));
        own.clear();
        System.out.println(own + " " + own.isEmpty() + " " + own.getProperty("size"));
    }
}
