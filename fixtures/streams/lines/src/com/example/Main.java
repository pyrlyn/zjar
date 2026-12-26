package com.example;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** BufferedReader.lines: when the lines are read, what stays, and what a failure looks like. */
public class Main {
    static BufferedReader of(String text) {
        return new BufferedReader(new StringReader(text));
    }

    /** Fails after some characters. */
    static final class Broken extends Reader {
        private int left = 6;

        public int read(char[] to, int from, int length) throws IOException {
            if (left == 0) throw new IOException("no more");
            left -= 3;
            to[from] = 'a';
            to[from + 1] = '\n';
            to[from + 2] = 'b';
            return 3;
        }

        public void close() {
            System.out.println("closed");
        }
    }

    static void fails(Runnable action) {
        try {
            action.run();
            System.out.println("no exception");
        } catch (UncheckedIOException e) {
            IOException cause = e.getCause();
            System.out.println(e + " / " + e.getMessage() + " / " + cause);
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) throws IOException {
        for (String text : new String[] {"", "\n", "a", "a\nb", "a\r\nb\r\rc\n\nd\n"}) System.out.println(of(text).lines().map(line -> "[" + line + "]").collect(Collectors.joining(",")));
        BufferedReader reader = of("one\ntwo\nthree\nfour\n");
        System.out.println(reader.lines().filter(line -> line.length() > 3).findFirst().get() + " " + reader.readLine() + " " + reader.lines().count());
        BufferedReader late = of("x\ny");
        Stream<String> lines = late.lines();
        System.out.println(late.readLine() + " " + lines.toList());
        Iterator<String> each = of("p\nq").lines().iterator();
        System.out.println(each.next() + each.hasNext() + each.next() + each.hasNext());
        try {
            each.next();
        } catch (NoSuchElementException e) {
            System.out.println(e);
        }
        System.out.println(Integer.toHexString(of("").lines().spliterator().characteristics()) + " " + of("").lines().spliterator().estimateSize());
        fails(() -> new BufferedReader(new Broken()).lines().forEach(System.out::println));
        BufferedReader shut = of("a");
        shut.close();
        fails(() -> shut.lines().count());
        shut.lines();
        fails(() -> {
            throw new UncheckedIOException("said", new IOException());
        });
        fails(() -> new UncheckedIOException(null));
        try (BufferedReader broken = new BufferedReader(new Broken())) {
            System.out.println(broken.lines().limit(1).toList());
        }
        System.out.println(new BufferedReader(new InputStreamReader(System.in)).lines().map(String::strip).mapToInt(String::length).boxed().collect(Collectors.toCollection(java.util.ArrayList::new)).equals(List.of(5, 0, 3)));
        System.out.println(new UncheckedIOException(new IOException("last")).getCause().getMessage());
    }
}
