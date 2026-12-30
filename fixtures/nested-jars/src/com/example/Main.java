package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.ServiceLoader;
import java.util.function.Supplier;
import lib.Answer;
import lib.Holder;

/** Is in BOOT-INF/classes of a JAR that has its libraries in BOOT-INF/lib. */
public final class Main {
    public static final class Own implements Supplier<String> {
        @Override
        public String get() {
            return "own service";
        }
    }

    private static void show(String name) throws IOException {
        try (InputStream in = Main.class.getResourceAsStream(name)) {
            System.out.println(name + " " + (in == null ? "is not there" : new String(in.readAllBytes()).trim()));
        }
    }

    public static void main(String[] args) throws Exception {
        System.out.println(Answer.who() + " " + Holder.make() + " " + args.length);
        for (String name : List.of("text", "/com/example/text", "/both", "/lib/both", "/outer", "/gone", "/BOOT-INF/classes/both")) show(name);
        for (Supplier<?> one : ServiceLoader.load(Supplier.class)) System.out.println(one.get());
        System.out.println(Class.forName("lib.Named").getName());
        try {
            Class.forName("lib.Gone");
        } catch (ClassNotFoundException e) {
            System.out.println(e);
        }
        throw new IllegalStateException("at the end");
    }
}
