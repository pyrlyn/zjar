package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PrintStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.NoSuchElementException;

/** Exceptions, their traces and the builders of strings in a stream: the bytes are those of Java. */
public class Main {
    static class Failure extends Exception {
        private static final long serialVersionUID = 1;
        final int code;
        Object data;

        Failure(String message, int code, Throwable cause) {
            super(message, cause);
            this.code = code;
        }

        Failure(String message) {
            super(message);
            code = 7;
        }
    }

    /** Never gets a trace and takes no others. */
    static class Light extends RuntimeException {
        private static final long serialVersionUID = 2;

        Light(boolean suppresses, boolean traced) {
            super("light", null, suppresses, traced);
        }
    }

    static class Unfilled extends Exception {
        private static final long serialVersionUID = 3;

        @Override
        public synchronized Throwable fillInStackTrace() {
            return this;
        }
    }

    record Pair(Throwable one, Throwable other) implements Serializable {
    }

    private static byte[] write(Object of) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(of);
        }
        return bytes.toByteArray();
    }

    private static Object read(byte[] bytes) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return in.readObject();
        }
    }

    private static String text(Throwable of) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        of.printStackTrace(new PrintStream(bytes, true));
        return bytes.toString();
    }

    /** Java's own methods are not in a trace here. */
    private static <T extends Throwable> T own(T of) {
        of.setStackTrace(new StackTraceElement[] {
            new StackTraceElement("com.example.Main", "main", "Main.java", 12),
            new StackTraceElement("loader", "module", "1.0", "a.B", "c", null, -2),
        });
        return of;
    }

    private static void both(String name, Throwable of) throws Exception {
        byte[] bytes = write(of);
        System.out.println(name + " " + bytes.length + " " + HexFormat.of().formatHex(bytes));
        Throwable back = (Throwable) read(bytes);
        System.out.println(back.getClass() + " " + back.getMessage() + " " + back.getCause() + " " + Arrays.toString(back.getSuppressed()));
        System.out.print(text(back));
        System.out.println(text(back).equals(text(of)) + " " + Arrays.equals(bytes, write(back)));
        try {
            back.initCause(new Light(true, false));
            System.out.println("now " + back.getCause());
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
        }
        back.addSuppressed(own(new Failure("later")));
        System.out.println(back.getSuppressed().length + " " + write(back).length);
    }

    private static Failure deep(int more) {
        return more == 0 ? new Failure("deep") : deep(more - 1);
    }

    public static void main(String[] args) throws Exception {
        both("plain", new Failure("plain"));
        both("own trace", own(new Failure("own")));
        Failure cause = own(new Failure("cause"));
        both("cause", own(new Failure("caused", 3, cause)));
        both("no cause", own(new Failure("none", 4, null)));
        both("no message", own(new Failure(null)));
        Failure held = own(new Failure("holds"));
        held.addSuppressed(own(new IllegalStateException("one", cause)));
        held.addSuppressed(own(new NoSuchElementException("two")));
        held.data = new ArrayList<>(List.of("x", 1));
        both("suppressed", held);
        both("light", new Light(false, false));
        both("untraced", new Light(true, false));
        both("takes none", own(new Light(false, true)));
        both("unfilled", new Unfilled());
        both("deep", deep(3));
        both("error", own(new AssertionError("text", cause)));
        both("base", own(new Throwable("base")));
        try {
            Object nothing = args.length > 100 ? args : null;
            System.out.println(nothing.hashCode());
        } catch (NullPointerException e) {
            System.out.println(e.getMessage() != null);
            both("null", own(e));
        }
        try {
            System.out.println(new int[1][args.length].length / args.length);
        } catch (ArithmeticException e) {
            both("division", e);
        }

        Pair pair = (Pair) read(write(new Pair(cause, own(new Failure("other", 5, cause)))));
        System.out.println(pair.one() == pair.other().getCause());
        Failure failed = (Failure) read(write(held));
        System.out.println(failed.code + " " + failed.data + " " + (failed.getSuppressed()[0].getCause() == null));

        // The second time all it holds is there already.
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeUnshared(held);
            int first = bytes.size();
            out.writeUnshared(held);
            held.addSuppressed(own(new Failure("three")));
            out.writeUnshared(held);
            out.reset();
            out.writeObject(held);
            out.writeObject(new Throwable[] {new Light(false, false), new Light(false, false), new Unfilled(), new Unfilled()});
            out.flush();
            System.out.println(first + " " + HexFormat.of().formatHex(bytes.toByteArray()));
        }

        for (StackTraceElement of : new StackTraceElement[] {
            new StackTraceElement("a.B", "c", "B.java", 1), new StackTraceElement("loader", "module", "1.0", "a.B", "c", "B.java", 2), new Failure("x").getStackTrace()[0],
        }) {
            byte[] element = write(of);
            StackTraceElement back = (StackTraceElement) read(element);
            System.out.println(HexFormat.of().formatHex(element) + " " + back + " " + back.equals(of) + " " + back.getClassLoaderName() + " " + back.getModuleName() + " " + back.getModuleVersion());
        }

        StringBuilder builder = new StringBuilder("some text");
        StringBuffer buffer = new StringBuffer(3).append("жук");
        for (int i = 0; i < 4; i++) {
            byte[] one = write(builder);
            byte[] other = write(buffer);
            System.out.println(HexFormat.of().formatHex(one) + " " + HexFormat.of().formatHex(other));
            StringBuilder a = (StringBuilder) read(one);
            StringBuffer b = (StringBuffer) read(other);
            System.out.println(a + " " + a.length() + " " + a.capacity() + " " + b + " " + b.length() + " " + b.capacity());
            builder = a.append(" more ").append(i);
            buffer = b.append(i);
            if (i == 2) {
                builder.setLength(4);
                buffer.setLength(0);
            }
        }
    }
}
