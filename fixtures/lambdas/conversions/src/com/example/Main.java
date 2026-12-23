package com.example;

/** Gives each reference of Cases, which Gen writes, a value of each kind. */
public final class Main {
    private static final int[] INTS = {0, 1, -1, 127, -128, 65535, 32767, -32768, 1 << 30, Integer.MIN_VALUE, 16777217, 97};

    private Main() {
    }

    static Object make(int i) {
        return switch (i) {
            case 0 -> null;
            case 1 -> (byte) -7;
            case 2 -> 'x';
            case 3 -> (short) -300;
            case 4 -> 70000;
            case 5 -> (1L << 40) + 1;
            case 6 -> 1.5f;
            case 7 -> -2.25;
            case 8 -> true;
            case 9 -> "s";
            case 10 -> new StringBuilder("b");
            default -> false;
        };
    }

    static boolean makeZ(int i) {
        return (INTS[i] & 1) != 0;
    }

    static byte makeB(int i) {
        return (byte) INTS[i];
    }

    static char makeC(int i) {
        return (char) INTS[i];
    }

    static short makeS(int i) {
        return (short) INTS[i];
    }

    static int makeI(int i) {
        return INTS[i];
    }

    static long makeJ(int i) {
        return INTS[i] * 0x100000001L;
    }

    static float makeF(int i) {
        return INTS[i] * 0.1f;
    }

    static double makeD(int i) {
        return INTS[i] * 0.1;
    }

    static String show(Object value) {
        if (value == null) {
            return "null";
        }
        return value instanceof Character c ? "Character " + (int) c : value.getClass().getSimpleName() + " " + value;
    }

    static void print(String name, String text) {
        System.out.println(name + ": " + text);
    }

    static void print(String name, RuntimeException e) {
        System.out.println(name + ": " + e);
    }

    public static void main(String[] args) {
        for (int i = 0; i < INTS.length; i++) {
            System.out.println("value " + i);
            Cases.all(i);
        }
    }
}
