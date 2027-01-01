package com.example;

import java.util.ArrayList;
import java.util.List;

/** What a debugger has to find in the program: see scripts/fixtures.sh. */
public class Main {
    static class Part {
        final int size;

        Part(int size) {
            this.size = size;
        }

        int twice(int by) {
            return size * 2 / by;
        }
    }

    static synchronized int sum(List<Part> parts, String... names) {
        int all = 0;
        for (Part part : parts) {
            all += part.twice(names.length);
        }
        return all;
    }

    public static void main(String[] args) {
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < 3; i++) parts.add(new Part(i));
        parts.forEach(part -> {
            System.out.println(part.size);
        });
        switch (args.length) {
            case 1 -> System.out.println("one");
            case 2 -> System.out.println("two");
            default -> System.out.println(sum(parts, "a"));
        }
        System.out.println(sum(parts));
    }
}
