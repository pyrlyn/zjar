package com.example;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.StringJoiner;
import java.util.StringTokenizer;

/** Texts put together with a delimiter, and cut at one. */
public class Main {
    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    private static void parts(StringTokenizer parts) {
        StringBuilder out = new StringBuilder().append(parts.countTokens());
        while (parts.hasMoreTokens()) out.append('[').append(parts.nextToken()).append(']');
        System.out.println(out.append(parts.countTokens()));
    }

    public static void main(String[] args) {
        List<CharSequence> words = new ArrayList<>();
        System.out.println("<" + String.join(", ", words) + ">");
        Collections.addAll(words, "one", new StringBuilder("two"), null, "");
        System.out.println("<" + String.join(", ", words) + "> " + String.join("", new LinkedHashSet<>(List.of("b", "a"))));
        message(() -> String.join(null, words));
        message(() -> String.join("-", (Iterable<String>) null));

        StringJoiner joiner = new StringJoiner(", ", "{", "}");
        System.out.println(joiner + " " + joiner.length() + " " + joiner.setEmptyValue("EMPTY") + " " + joiner.length());
        joiner.add("").add(null).add(new StringBuilder("x"));
        System.out.println(joiner + " " + joiner.length());
        StringJoiner other = new StringJoiner("; ", "<", ">");
        joiner.merge(other);
        other.add("p").add("q");
        System.out.println(joiner.merge(other) + " " + other.merge(other) + " " + new StringJoiner("/").merge(new StringJoiner("+").add("")));
        message(() -> new StringJoiner(null));
        message(() -> new StringJoiner(null, null, null));
        message(() -> new StringJoiner("", "", null));
        message(() -> joiner.merge(null));
        message(() -> joiner.setEmptyValue(null));

        parts(new StringTokenizer("  the quick\tbrown\r\nfox "));
        parts(new StringTokenizer("a,b;;c,", ",;"));
        parts(new StringTokenizer("a,b;;c,", ",;", true));
        parts(new StringTokenizer("a\uD83D\uDE00b\uD83D\uDE01c", "\uD83D\uDE00"));
        parts(new StringTokenizer("a\uD83D\uDE00b", "\uD83D\uDE00", true));
        parts(new StringTokenizer("", ","));
        parts(new StringTokenizer("no delimiters", ""));
        StringTokenizer changed = new StringTokenizer("key=a b", "=");
        System.out.println(changed.nextToken() + changed.nextToken(" ") + "|" + changed.nextToken());
        message(() -> changed.nextToken());
        message(() -> new StringTokenizer(null));
        message(() -> new StringTokenizer("a", null).hasMoreTokens());
        Enumeration<Object> all = new StringTokenizer("x y");
        while (all.hasMoreElements()) System.out.println(all.nextElement());
    }
}
