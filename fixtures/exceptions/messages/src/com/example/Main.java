package com.example;

public class Main {
    static class Own extends RuntimeException {
        int index = 3;

        Own() {
        }

        Own(String text) {
            super(text);
        }

        Own(String text, Throwable cause) {
            super(text, cause);
        }

        Own(Throwable cause) {
            super(cause);
        }

        Own(String text, int index) {
            super(text.concat("!"));
            this.index = index;
        }
    }

    // Every constructor that zjar has.
    static Throwable make(int which, String text, Throwable cause, int index) {
        return switch (which) {
            case 0 -> new Throwable();
            case 1 -> new Throwable(text);
            case 2 -> new Throwable(text, cause);
            case 3 -> new Throwable(cause);
            case 4 -> new Exception();
            case 5 -> new Exception(text);
            case 6 -> new Exception(text, cause);
            case 7 -> new Exception(cause);
            case 8 -> new java.io.IOException();
            case 9 -> new java.io.IOException(text);
            case 10 -> new java.io.IOException(text, cause);
            case 11 -> new java.io.IOException(cause);
            case 12 -> new RuntimeException();
            case 13 -> new RuntimeException(text);
            case 14 -> new RuntimeException(text, cause);
            case 15 -> new RuntimeException(cause);
            case 16 -> new IllegalArgumentException();
            case 17 -> new IllegalArgumentException(text);
            case 18 -> new IllegalArgumentException(text, cause);
            case 19 -> new IllegalArgumentException(cause);
            case 20 -> new IllegalStateException();
            case 21 -> new IllegalStateException(text);
            case 22 -> new IllegalStateException(text, cause);
            case 23 -> new IllegalStateException(cause);
            case 24 -> new UnsupportedOperationException();
            case 25 -> new UnsupportedOperationException(text);
            case 26 -> new UnsupportedOperationException(text, cause);
            case 27 -> new UnsupportedOperationException(cause);
            case 28 -> new java.util.ConcurrentModificationException();
            case 29 -> new java.util.ConcurrentModificationException(text);
            case 30 -> new java.util.ConcurrentModificationException(text, cause);
            case 31 -> new java.util.ConcurrentModificationException(cause);
            case 32 -> new java.util.NoSuchElementException();
            case 33 -> new java.util.NoSuchElementException(text);
            case 34 -> new java.util.NoSuchElementException(text, cause);
            case 35 -> new java.util.NoSuchElementException(cause);
            case 36 -> new Error();
            case 37 -> new Error(text);
            case 38 -> new Error(text, cause);
            case 39 -> new Error(cause);
            case 40 -> new CloneNotSupportedException();
            case 41 -> new CloneNotSupportedException(text);
            case 42 -> new InterruptedException();
            case 43 -> new InterruptedException(text);
            case 44 -> new ArithmeticException();
            case 45 -> new ArithmeticException(text);
            case 46 -> new ArrayStoreException();
            case 47 -> new ArrayStoreException(text);
            case 48 -> new ClassCastException();
            case 49 -> new ClassCastException(text);
            case 50 -> new NumberFormatException();
            case 51 -> new NumberFormatException(text);
            case 52 -> new NegativeArraySizeException();
            case 53 -> new NegativeArraySizeException(text);
            case 54 -> new NullPointerException();
            case 55 -> new NullPointerException(text);
            case 56 -> new NoClassDefFoundError();
            case 57 -> new NoClassDefFoundError(text);
            case 58 -> new IndexOutOfBoundsException();
            case 59 -> new IndexOutOfBoundsException(text);
            case 60 -> new IndexOutOfBoundsException(index);
            case 61 -> new ArrayIndexOutOfBoundsException();
            case 62 -> new ArrayIndexOutOfBoundsException(text);
            case 63 -> new ArrayIndexOutOfBoundsException(index);
            case 64 -> new StringIndexOutOfBoundsException();
            case 65 -> new StringIndexOutOfBoundsException(text);
            case 66 -> new StringIndexOutOfBoundsException(index);
            case 67 -> new IndexOutOfBoundsException((long) index << 33 | 5);
            case 68 -> new AssertionError();
            case 69 -> new AssertionError(text, cause);
            case 70 -> new LinkageError();
            case 71 -> new LinkageError(text);
            case 72 -> new LinkageError(text, cause);
            case 73 -> new ExceptionInInitializerError();
            case 74 -> new ExceptionInInitializerError(text);
            case 75 -> new ExceptionInInitializerError(cause);
            case 76 -> new Own();
            case 77 -> new Own(text);
            case 78 -> new Own(text, cause);
            case 79 -> new Own(cause);
            case 80 -> new Own(text, index);
            default -> null;
        };
    }

    static final int KINDS = 81;

    static void show(Throwable t) {
        System.out.println(t.getMessage());
        System.out.println(t.getLocalizedMessage());
        System.out.println(t.toString());
        Throwable cause = t.getCause();
        if (cause == null) return;
        System.out.println(cause == t ? -1 : 1);
        show(cause);
    }

    static int[] numbers = new int[2];
    static Object object = new Main();
    // Two and three bytes for one character in the class file.
    static int[] \u00e9\u4e16;
    static Object[] mains = new Main[1];

    static class Fails {
        static int value = numbers[2];
    }

    static class FailsWithText {
        static int value = fail("text \u0416");

        static int fail(String text) {
            throw new Own(text);
        }
    }

    // What the JVM throws.
    static void provoke(int which, String text) {
        try {
            switch (which) {
                case 0 -> numbers[0] = 1 / numbers[1];
                case 1 -> numbers[-1] = 1;
                case 2 -> numbers[2] = 1;
                case 3 -> numbers = new int[-7];
                case 4 -> System.out.println((String) object);
                case 5 -> mains[0] = text;
                case 6 -> System.out.println(((String) null).length());
                case 7 -> System.out.println((int) text.charAt(9));
                case 8 -> System.out.println((int) text.charAt(-9));
                case 9, 10 -> System.out.println(Fails.value);
                case 11, 12 -> System.out.println(FailsWithText.value);
                case 13 -> throw null;
                case 14 -> \u00e9\u4e16[0] = 1;
                default -> System.out.println(which);
            }
        } catch (Throwable t) {
            show(t);
        }
    }

    static int deep(int depth) {
        try {
            if (depth == 0) return numbers[5];
            return deep(depth - 1) + 1;
        } catch (RuntimeException e) {
            throw new Own("at ".concat(e.getMessage()), e);
        }
    }

    public static void main(String[] args) {
        String[] texts = {null, "", "text", "\u0416 \ud83d\ude00 \ud83d"};
        Throwable[] causes = {null, new Exception(), new Own("why"), new Error("outer", new Own("inner", 5))};
        for (int i = 0; i < KINDS; i++) {
            for (int j = 0; j < texts.length; j++) {
                if (i == KINDS - 1 && texts[j] == null) continue;
                Throwable made = make(i, texts[j], causes[j], j * 1000 - 1);
                show(made);
                System.out.println(made.getCause() == causes[j] ? 1 : 0);
                try {
                    throw made;
                } catch (Own own) {
                    System.out.println(own.index);
                } catch (Throwable t) {
                    System.out.println(t == made ? 1 : 0);
                }
            }
        }
        for (int i = 0; i <= 15; i++) {
            provoke(i, "text");
            provoke(i, "\u0416");
        }
        try {
            deep(5);
        } catch (Own e) {
            show(e);
        }
    }
}
