package com.example;

import java.util.Arrays;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Replacements, splits and searches in random text. */
public final class Main {
    private static final Random random = new Random(5);

    private interface Value {
        Object get();
    }

    private static String pick(String... of) {
        return of[random.nextInt(of.length)];
    }

    private static String text() {
        StringBuilder result = new StringBuilder();
        for (int i = random.nextInt(12); i > 0; i--) {
            result.append(pick("a", "b", "a", "b", ",", ",", "1", " ", "\n", "\uD83D\uDE00", "\u00e9", "$", "\\"));
        }
        return result.toString();
    }

    private static String ascii(String text) {
        StringBuilder result = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (c >= ' ' && c < 0x7F) result.append(c);
            else result.append('<').append(Integer.toHexString(c)).append('>');
        }
        return result.toString();
    }

    private static void show(String name, Value value) {
        String text;
        try {
            text = String.valueOf(value.get());
        } catch (RuntimeException e) {
            text = "! " + e;
        }
        System.out.println(name + " " + ascii(text));
    }

    public static void main(String[] args) {
        for (int i = 0; i < 800; i++) {
            String t = text();
            String regex = pick("a", "(a)(b)?", "a*", "", "(?<x>a|b)", "[,\\s]+", ",", "b|", "(.)", "\\b", "$", "^", "(?m)^", "(?=b)",
                "\\s*,\\s*", "(\\w)(\\W)", "(a)|(b)|(,)", "\uD83D\uDE00", "(?<=a)", "[^a]+");
            String with = pick("x", "$1", "[$0]", "", "${x}", "$2", "\\$", "$12", "\\", "$", "${", "${y}", "$x", "a$1b", "\\\\", "${x",
                "$3", "\uD83D\uDE00", "${1}", "${x}y", "$0$0");
            int limit = random.nextInt(7) - 2, from = random.nextInt(t.length() + 1), to = from + random.nextInt(t.length() - from + 1);
            Pattern p = Pattern.compile(regex);
            System.out.println("-- " + i + " " + ascii(regex + " " + t + " " + with) + " " + limit + " " + from + "," + to);
            show("all", () -> p.matcher(t).replaceAll(with));
            show("first", () -> p.matcher(t).replaceFirst(with));
            show("all with", () -> p.matcher(t).replaceAll(m -> m.start() + with));
            show("first with", () -> p.matcher(t).replaceFirst(m -> "<" + m.group() + ">"));
            show("split", () -> Arrays.toString(p.split(t)));
            show("split at most", () -> Arrays.toString(p.split(t, limit)));
            show("stream", () -> {
                StringBuilder result = new StringBuilder();
                p.splitAsStream(t).forEach(part -> result.append(part).append('|'));
                return result;
            });
            show("results", () -> {
                StringBuilder result = new StringBuilder();
                p.matcher(t).results().forEach(m -> result.append(m.start()).append(m.group()).append(m.groupCount()));
                return result;
            });
            show("append", () -> {
                StringBuilder result = new StringBuilder();
                Matcher m = p.matcher(t).region(from, to);
                while (m.find()) m.appendReplacement(result, with).appendTail(result);
                return m.appendTail(result).append(m);
            });
            show("find", () -> {
                Matcher m = p.matcher(t);
                String result = m.find(from) + " " + m.start() + m.find() + " ";
                m.usePattern(Pattern.compile("[ab]"));
                result += m.find() ? m.end() + m.group() : "none";
                return result + m.reset("ab").find() + m.regionEnd();
            });
            show("test", () -> p.asPredicate().test(t) + " " + p.asMatchPredicate().test(t));
            show("quote", () -> Pattern.quote(t) + Matcher.quoteReplacement(t) + Pattern.matches(Pattern.quote(t), t));
            show("group", () -> {
                Matcher m = p.matcher(t);
                return m.lookingAt() + m.group(1) + m.start(1) + m.group("x");
            });
            // The same with the methods of String.
            show("string", () -> t.matches(regex) + " " + t.replaceAll(regex, with) + " " + t.replaceFirst(regex, with));
            show("string split", () -> Arrays.toString(t.split(regex)) + Arrays.toString(t.split(regex, limit)));
        }
    }
}
