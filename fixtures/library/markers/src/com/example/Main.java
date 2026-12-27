package com.example;

import java.io.Serializable;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

/** `Serializable` and `Cloneable`: what has them, and what they can hold. */
public final class Main {
    enum Color { RED, GREEN { } }

    record Plain(int x) {
    }

    record Kept(int x) implements Serializable {
    }

    static class Point implements Cloneable, Serializable {
        private static final long serialVersionUID = 7L;
        final int x;

        Point(int x) {
            this.x = x;
        }

        @Override
        public String toString() {
            return "Point " + x;
        }
    }

    static final class Special extends Point {
        Special() {
            super(9);
        }
    }

    interface Action extends Serializable {
        void run();
    }

    static final class Holder {
        final Serializable kept;
        final Cloneable copied;
        Serializable[] all;

        Holder(Serializable kept, Cloneable copied) {
            this.kept = kept;
            this.copied = copied;
        }
    }

    @SafeVarargs
    static <T> T[] of(T... values) {
        return values;
    }

    static void ask(String name, Object value) {
        System.out.println(name + " " + (value instanceof Serializable) + " " + (value instanceof Cloneable) + " " + (value instanceof Comparable)
            + " " + Serializable.class.isInstance(value) + " " + Cloneable.class.isInstance(value));
    }

    static void attempt(String name, Runnable action) {
        try {
            action.run();
            System.out.println(name + " passed");
        } catch (RuntimeException e) {
            System.out.println(name + ": " + e);
        }
    }

    static String kind(Serializable value) {
        if (value instanceof String text) {
            return "text " + text;
        }
        if (value instanceof int[] numbers) {
            return "numbers " + numbers.length;
        }
        return value instanceof Object[] values ? "values " + values.length : "other " + value;
    }

    static void objects() {
        ask("null", null);
        ask("Object", new Object());
        ask("String", "a");
        ask("StringBuilder", new StringBuilder());
        ask("Integer", 1);
        ask("Long", 1L);
        ask("Short", (short) 1);
        ask("Byte", (byte) 1);
        ask("Float", 1f);
        ask("Double", 1d);
        ask("Character", 'a');
        ask("Boolean", true);
        ask("Class", int.class);
        ask("Locale", Locale.ROOT);
        ask("Exception", new IllegalStateException());
        ask("PrintStream", System.out);
        ask("enum", Color.RED);
        ask("enum body", Color.GREEN);
        ask("record", new Plain(1));
        ask("serializable record", new Kept(1));
        ask("class", new Point(1));
        ask("subclass", new Special());
        ask("int[]", new int[0]);
        ask("int[][]", new int[0][]);
        ask("Object[]", new Runnable[0]);
        ask("String[][]", new String[0][]);
        ask("natural", Comparator.naturalOrder());
        ask("reverse", Collections.reverseOrder());
        ask("reversed", Collections.reverseOrder(String.CASE_INSENSITIVE_ORDER));
        ask("reversed twice", String.CASE_INSENSITIVE_ORDER.reversed().reversed());
        ask("nulls", Comparator.nullsLast(null));
        ask("comparing", Comparator.comparing(String::length));
        ask("comparingInt", Comparator.comparingInt(String::length));
        ask("then", String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        ask("identity", Function.identity());
    }

    static void arrays() {
        Object ints = new int[2][3];
        Object texts = new String[][] {{"a"}, null};
        System.out.println((ints instanceof Serializable[]) + " " + (ints instanceof Cloneable[]) + " " + (ints instanceof Object[]) + " " + (ints instanceof Serializable[][]));
        System.out.println((texts instanceof Serializable[]) + " " + (texts instanceof Cloneable[]) + " " + (texts instanceof Serializable[][]) + " " + (texts instanceof Cloneable[][]));
        Serializable[] mixed = of(1, "b", 2.5, new int[4]);
        for (Serializable value : mixed) {
            System.out.println(kind(value));
        }
        System.out.println(kind(mixed) + " " + mixed.getClass().getName());
        Cloneable[] copies = new Cloneable[3];
        copies[0] = new Point(3);
        copies[1] = new long[1];
        copies[2] = copies.clone();
        System.out.println(copies[0] + " " + ((long[]) copies[1]).length + " " + ((Cloneable[]) copies[2])[0]);
        copies[2] = null;
        Object[] wide = copies;
        attempt("store", () -> wide[0] = "text");
        attempt("store array", () -> wide[0] = new Object[0]);
        Object[] rows = new int[1][];
        attempt("store row", () -> rows[0] = new long[0]);
        attempt("cast", () -> System.out.println((Serializable) new Object()));
        attempt("cast array", () -> System.out.println(((Cloneable) (Object) new char[1]) != null));
        attempt("cast text", () -> System.out.println((Cloneable) (Object) "text"));
    }

    static void holders() {
        Holder holder = new Holder(new String[] {"kept"}, new int[] {1, 2});
        holder.all = new Serializable[] {"a", new Point(4), Color.RED};
        System.out.println(((String[]) holder.kept)[0] + " " + ((int[]) holder.copied)[1] + " " + holder.all[1] + " " + holder.all[2]);
        Serializable either = holder.all.length > 2 ? "text" : 1;
        System.out.println(kind(either));
    }

    static void lambdas(String text) {
        Runnable plain = () -> System.out.println("plain");
        Runnable kept = (Runnable & Serializable) () -> System.out.println("kept " + text);
        Supplier<String> supplier = (Supplier<String> & Cloneable & Serializable) text::trim;
        Action action = () -> System.out.println("action");
        plain.run();
        kept.run();
        action.run();
        System.out.println(supplier.get());
        ask("plain", plain);
        ask("kept", kept);
        ask("supplier", supplier);
        ask("action", action);
    }

    static void order() {
        Comparator<String> order = String.CASE_INSENSITIVE_ORDER;
        System.out.println(order.compare("Zjar", "zJAR") + " " + order.compare("a", "B") + " " + order.compare("b", "A") + " " + order.reversed().compare("a", "B")
            + " " + order.compare("\u0130", "i") + " " + order.compare("stra\u00dfe", "STRASSE") + " " + (order == String.CASE_INSENSITIVE_ORDER));
        for (Object it : new Object[] {order, Comparator.naturalOrder(), Collections.reverseOrder(), order.reversed(), Comparator.nullsFirst(order)}) {
            Class<?> type = it.getClass();
            System.out.println(type.getName() + " " + type.getSimpleName() + " " + type.getCanonicalName() + " " + type.isMemberClass() + " " + type.isEnum() + " " + type.getSuperclass()
                + " " + (it instanceof Enum) + " " + (type.getEnumConstants() == null ? 0 : type.getEnumConstants().length));
        }
        Enum<?> natural = (Enum<?>) (Object) Comparator.<String>naturalOrder();
        System.out.println(natural + " " + natural.name() + " " + natural.ordinal() + " " + (natural.getDeclaringClass() == natural.getClass()) + " " + natural.equals(Comparator.naturalOrder()));
        attempt("null", () -> order.compare(null, "a"));
        attempt("other null", () -> order.compare("a", null));
        attempt("no text", () -> ((Comparator) order).compare("a", 1));
        attempt("null and no text", () -> ((Comparator) order).compare(null, 1));
        Class<?> made = Comparator.comparing(String::length).getClass();
        System.out.println(made.isMemberClass() + " " + made.getCanonicalName() + " " + made.getSimpleName().startsWith("Comparator$$Lambda"));
    }

    public static void main(String[] args) {
        objects();
        arrays();
        holders();
        lambdas(" text ");
        order();
        System.out.println(Serializable.class + " " + Cloneable.class.isInterface() + " " + int[].class.getSuperclass() + " " + Point.serialVersionUID);
    }
}
