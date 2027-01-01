package com.example;

import java.io.Console;
import java.io.Reader;
import java.util.Arrays;
import java.util.concurrent.Callable;

/** Talks with someone at a terminal; {@code type.exp} types the answers. */
public class Main {
    private static void show(String what, Callable<?> c) {
        try {
            System.out.println(what + ": " + c.call());
        } catch (Throwable e) {
            System.out.println(what + ": " + e);
        }
    }

    public static void main(String[] args) throws Exception {
        Console c = System.console();
        if (args.length > 0) {
            if (args[0].equals("hook")) Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("hook")));
            c.readPassword("stop> ");
            return;
        }
        System.out.println((c == System.console()) + " " + c.charset() + " " + (c.writer() == c.writer()) + " " + (c.reader() == c.reader()));
        show("name", () -> c.readLine("%s> ", "name"));
        show("empty", () -> c.readLine("empty> ").length());
        show("secret", () -> new String(c.readPassword("secret %d> ", 1)));
        show("no secret", () -> c.readPassword("secret %d> ", 2).length);
        show("letters", () -> c.readLine("letters> ").codePoints().boxed().toList());
        show("long", () -> c.readLine("long> ").length());
        show("bad format", () -> c.readLine("%d", "x"));
        show("no format", () -> c.readLine((String) null));
        show("bad format", () -> c.readPassword("%d", "x"));
        show("this", () -> c.format("%s-%05d%n", "f", 7) == c && c.printf("plain%n") == c);
        c.writer().print("without a newline, ");
        c.writer().println("with one");
        c.writer().print("held, ");
        c.flush();
        System.out.println("shown");

        Reader r = c.reader();
        char[] few = new char[3], many = new char[50];
        show("one", () -> {
            c.printf("read> ");
            return (char) r.read() + " " + r.ready();
        });
        show("some", () -> r.read(few, 0, 3) + Arrays.toString(few));
        show("line", () -> r.read(many, 0, 50) + Arrays.toString(Arrays.copyOf(many, 4)));
        show("none", () -> r.read(new char[2], 1, 2));
        show("closed", () -> {
            r.close();
            c.writer().close();
            c.writer().println("still open");
            return c.readLine("closed> ");
        });
        show("end", () -> c.readLine("end 1> "));
        show("end", () -> c.readPassword("end 2> "));
        show("end", () -> {
            c.printf("end 3> ");
            return r.read();
        });
        show("after the end", () -> c.readLine("after> "));
    }
}
