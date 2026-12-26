package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.util.Iterator;
import java.util.Locale;
import java.util.Scanner;
import java.util.Spliterator;
import java.util.function.Supplier;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What a `Scanner` refuses and says, how it reads, and its streams. The calls in any order are in `scanner-calls`. */
public final class Main {
    /** Shows how much a scanner asks for. */
    private static final class Slow extends Reader {
        private final String text;
        private final boolean fails;
        private int at;

        Slow(String text, boolean fails) {
            this.text = text;
            this.fails = fails;
        }

        public int read(char[] c, int off, int len) throws IOException {
            System.out.print("{" + c.length + "," + off + "," + len + "}");
            if (at == text.length()) {
                if (fails) throw new IOException("broken");
                return -1;
            }
            int n = Math.min(Math.min(700, len), text.length() - at);
            text.getChars(at, at + n, c, off);
            at += n;
            return n;
        }

        public void close() throws IOException {
            System.out.print("{close}");
            if (fails) throw new IOException("not closed");
        }
    }

    private static void show(String name, Supplier<Object> value) {
        try {
            System.out.println(name + ": " + value.get());
        } catch (RuntimeException e) {
            System.out.println(name + " ! " + e);
        }
    }

    private static void closed() {
        Scanner s = new Scanner("a 1").useLocale(Locale.US);
        System.out.println(s + " " + s.locale());
        s.close();
        s.close();
        show("hasNext", () -> s.hasNext());
        show("next", () -> s.next("a"));
        show("findInLine", () -> s.findInLine("a"));
        show("skip", () -> s.skip("a"));
        show("nextLine", () -> s.nextLine());
        show("nextInt", () -> s.nextInt());
        show("tokens", () -> s.tokens());
        show("findAll", () -> s.findAll("a"));
        show("match", () -> s.match());
        show("delimiter", () -> s.delimiter());
        show("useRadix", () -> s.useRadix(3).radix());
        show("ioException", () -> s.ioException());
        show("remove", () -> {
            s.remove();
            return "";
        });
    }

    private static void refused() {
        Scanner s = new Scanner("abc 1");
        show("text", () -> new Scanner((String) null));
        show("reader", () -> new Scanner((Readable) null));
        show("stream", () -> new Scanner((InputStream) null));
        show("charset", () -> new Scanner(System.in, (Charset) null));
        show("next", () -> s.next((Pattern) null));
        show("hasNext", () -> s.hasNext((Pattern) null));
        show("next of a text", () -> s.next((String) null));
        show("findInLine", () -> s.findInLine((Pattern) null));
        show("findWithinHorizon", () -> s.findWithinHorizon((Pattern) null, 0));
        show("horizon", () -> s.findWithinHorizon("a", -1));
        show("skip", () -> s.skip((Pattern) null));
        show("useLocale", () -> s.useLocale(null));
        show("findAll", () -> s.findAll((Pattern) null));
        show("findAll of a text", () -> s.findAll((String) null));
        show("radix", () -> s.useRadix(1));
        show("radix", () -> s.nextInt(37));
        show("pattern", () -> s.hasNext("("));
        show("delimiter", () -> s.useDelimiter((String) null));
        show("no delimiter", () -> s.useDelimiter((Pattern) null).delimiter());
        show("no delimiter", () -> s.hasNext());
        show("reset", () -> s.reset().next());
    }

    private static void reading() {
        Scanner s = new Scanner(new Slow("x".repeat(1500) + " " + "y".repeat(3000) + " z " + "w".repeat(900) + " end", true));
        while (s.hasNext()) {
            int length = s.next().length();
            System.out.println(length + " " + s.match().start() + "-" + s.match().end() + " " + s.ioException());
        }
        s.close();
        System.out.println(s.ioException());
    }

    private static String of(Stream<MatchResult> matches) {
        return matches.map(m -> m.start() + "-" + m.end() + m.group()).collect(Collectors.joining(" "));
    }

    private static void streams() {
        show("tokens", () -> new Scanner("a b  c").tokens().map(x -> x + "!").collect(Collectors.toList()));
        show("changed", () -> {
            Scanner s = new Scanner("a b c");
            return s.tokens().peek(x -> s.hasNext()).count();
        });
        show("findAll", () -> of(new Scanner("a1 b2 c").findAll("[a-z]\\d")));
        show("empty", () -> of(new Scanner("aab").findAll("a*")));
        show("limit", () -> of(new Scanner(new StringReader("a1 b2 c")).findAll(Pattern.compile("\\w")).limit(3)));
        Scanner s = new Scanner("a b c d");
        Iterator<String> tokens = s.tokens().iterator();
        show("first", () -> tokens.next());
        show("match", () -> s.match().group());
        show("second", () -> tokens.next());
        s.useDelimiter(",");
        show("third", () -> tokens.next());
        Spliterator<String> parts = new Scanner("a b").tokens().spliterator();
        System.out.println(parts.characteristics() + " " + parts.estimateSize());
        Scanner last = new Scanner("a b c");
        last.tokens().close();
        show("closed", () -> last.next());
    }

    public static void main(String[] args) {
        closed();
        refused();
        reading();
        streams();
    }
}
