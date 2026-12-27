package com.example;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

public class Main {
    interface Action {
        Object run();
    }

    private static void attempt(Action action) {
        try {
            System.out.println("'" + action.run() + "'");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) {
        Charset[] all = {
            StandardCharsets.UTF_16, StandardCharsets.UTF_8, StandardCharsets.UTF_16LE,
            StandardCharsets.US_ASCII, StandardCharsets.UTF_16BE, StandardCharsets.ISO_8859_1,
        };
        for (Charset charset : all) {
            System.out.println(charset.name() + " " + charset.displayName() + " " + charset + " " + charset.hashCode() + " "
                    + charset.canEncode() + charset.isRegistered());
            Class<?> type = charset.getClass();
            System.out.println(type + " " + type.getSuperclass() + " " + type.getPackageName());
            for (Charset other : all) {
                System.out.print(charset.compareTo(other) + " " + charset.equals(other) + " ");
            }
            System.out.println();
        }
        System.out.println(Charset.defaultCharset() == StandardCharsets.UTF_8);
        Comparable<Charset> comparable = all[0];
        System.out.println(comparable.compareTo(all[1]));
        attempt(() -> comparable.compareTo(null));

        byte[] none = null;
        byte[] bytes = {'a', 'b', 'c'};
        Charset missing = null;
        String text = null;
        attempt(() -> new String(none));
        attempt(() -> new String(none, StandardCharsets.UTF_8));
        attempt(() -> new String(none, missing));
        attempt(() -> new String(bytes, missing));
        attempt(() -> new String(none, 0, 0));
        attempt(() -> new String(none, -1, 0, missing));
        attempt(() -> new String(none, -1, 0, StandardCharsets.UTF_8));
        attempt(() -> new String(bytes, -1, 2, missing));
        attempt(() -> new String(bytes, -1, 2));
        attempt(() -> new String(bytes, 1, -2));
        attempt(() -> new String(bytes, 2, 2, StandardCharsets.UTF_16LE));
        attempt(() -> new String(bytes, 2, Integer.MAX_VALUE));
        attempt(() -> new String(bytes, 3, 0));
        attempt(() -> new String(bytes, 1, 2, StandardCharsets.US_ASCII));
        attempt(() -> "a".getBytes(missing));
        attempt(() -> text.getBytes(StandardCharsets.UTF_8));
        attempt(() -> text.getBytes());
        attempt(() -> missing.name());
    }
}
