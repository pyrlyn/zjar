package com.example;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Object.clone, with each kind of field, in classes below others, and where Java refuses it. */
public class Main {
    static class Part {
        String name;

        Part(String name) {
            this.name = name;
        }
    }

    static class Base implements Cloneable {
        boolean z = true;
        byte b = -1;
        char c = 'c';
        short s = -2;
        int i = 3;
        long j = 1L << 40;
        float f = 1.5f;
        double d = -0.0;
        final Part part = new Part("base");
        int[] numbers = {1, 2, 3};
        String text;

        Base(String text) {
            this.text = text;
        }

        public Base clone() {
            try {
                Base copy = (Base) super.clone();
                copy.numbers = numbers.clone();
                return copy;
            } catch (CloneNotSupportedException e) {
                throw new AssertionError(e);
            }
        }

        String show() {
            return z + " " + b + " " + c + " " + s + " " + i + " " + j + " " + f + " " + d + " " + part.name + " " + numbers[0] + " " + numbers.length + " " + text;
        }
    }

    static final class Below extends Base {
        byte more = 7;
        Part own = new Part("below");
        List<String> list = new ArrayList<>(List.of("a", "b"));

        Below() {
            super("text");
        }

        public Below clone() {
            Below copy = (Below) super.clone();
            copy.list = new ArrayList<>(list);
            return copy;
        }

        String show() {
            return super.show() + " " + more + " " + own.name + " " + list;
        }
    }

    static class Plain {
        int x = 1;

        Object copy() throws CloneNotSupportedException {
            return clone();
        }
    }

    static class Marked extends Plain implements Cloneable {
    }

    /** The one that a class makes of itself, not what Object makes. */
    static class Own extends Plain {
        protected Object clone() {
            Own own = new Own();
            own.x = x + 1;
            return own;
        }
    }

    interface Copied extends Cloneable {
        Object clone();
    }

    record Pair(int a, Part b) implements Copied {
        public Object clone() {
            try {
                return super.clone();
            } catch (CloneNotSupportedException e) {
                return e;
            }
        }
    }

    enum Kind {
        ONE;

        Object copy() {
            try {
                return clone();
            } catch (CloneNotSupportedException e) {
                return e;
            }
        }
    }

    static class Failure extends Exception implements Cloneable {
        Failure(String message) {
            super(message);
        }

        Failure copy() throws CloneNotSupportedException {
            return (Failure) clone();
        }
    }

    static class Runner extends Thread implements Cloneable {
        Object copy() throws CloneNotSupportedException {
            return clone();
        }
    }

    public static void main(String[] args) throws Exception {
        Below first = new Below();
        Below second = first.clone();
        second.i = 4;
        second.numbers[0] = 9;
        second.text = "changed";
        second.own.name = "both";
        second.list.add("c");
        second.more++;
        System.out.println(first.show());
        System.out.println(second.show());
        System.out.println((first == second) + " " + (first.part == second.part) + " " + (first.numbers == second.numbers) + " " + second.getClass().getName() + " " + first.equals(second));
        Base general = first;
        System.out.println(general.clone().getClass() == Below.class);
        System.out.println(new Base(null).clone().show());

        try {
            System.out.println(new Plain().copy());
        } catch (CloneNotSupportedException e) {
            System.out.println(e);
        }
        Plain marked = (Plain) new Marked().copy();
        System.out.println(marked.getClass().getSimpleName() + " " + marked.x);
        System.out.println(((Own) new Own().copy()).x);
        Object lambda = null;
        try {
            lambda = new Object() {
                Object copy() throws CloneNotSupportedException {
                    return clone();
                }
            }.copy();
        } catch (CloneNotSupportedException e) {
            System.out.println(e.getMessage() + " " + lambda);
        }

        Pair pair = new Pair(5, new Part("p"));
        Pair other = (Pair) pair.clone();
        System.out.println(pair.equals(other) + " " + (pair == other) + " " + (pair.b() == other.b()));
        System.out.println(Kind.ONE.copy());
        try {
            System.out.println(new Runner().copy());
        } catch (CloneNotSupportedException e) {
            System.out.println(e);
        }

        Failure failure = new Failure("m");
        failure.addSuppressed(new RuntimeException("s"));
        Failure copied = failure.copy();
        copied.addSuppressed(new RuntimeException("t"));
        System.out.println(copied + " " + copied.getSuppressed()[0].getMessage() + " " + copied.getStackTrace().length);

        Object locale = Locale.UK.clone();
        System.out.println(locale + " " + locale.equals(Locale.UK) + " " + (locale == Locale.UK));
        System.out.println(System.identityHashCode(first) == System.identityHashCode(first.clone()));

        // Each copy goes on without the one before.
        Below last = first;
        for (int i = 0; i < 1000; i++) {
            last = last.clone();
            last.i += i;
            last.list.set(0, "x" + i);
        }
        System.out.println(last.show());
    }
}
