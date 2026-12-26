package com.example;

public class Main {
    static void show(String s) {
        System.out.println(s);
        System.out.println(s.length());
    }

    public static void main(String[] args) {
        for (int i : new int[] {0, -1, 7, Integer.MIN_VALUE, Integer.MAX_VALUE}) show(String.valueOf(i));
        for (long l : new long[] {0, -1, Long.MIN_VALUE, Long.MAX_VALUE}) show(String.valueOf(l));
        for (float f : new float[] {0, -0f, 1, 1e10f, Float.MIN_VALUE, Float.MAX_VALUE, Float.NaN, 1f / 0}) show(String.valueOf(f));
        for (double d : new double[] {0, -0.0, 1, 1e23, 1e-5, 123456.789, Double.MIN_VALUE, Double.MAX_VALUE, Double.NaN, -1.0 / 0}) show(String.valueOf(d));
        for (char c : new char[] {'a', '\0', '\n', '\u00e9', '\ud83d', '\uffff'}) show(String.valueOf(c));
        for (boolean b : new boolean[] {false, true}) show(String.valueOf(b));
        System.out.println(String.valueOf(5) == String.valueOf(5) ? 1 : 0);
        show(String.valueOf((byte) -5).concat(String.valueOf((short) -6)));
    }
}
