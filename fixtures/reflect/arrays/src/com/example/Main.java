package com.example;

import java.lang.reflect.Array;
import java.util.Arrays;
import java.util.List;

/** java.lang.reflect.Array, with the types of arrays that the program has. */
public class Main {
    static void attempt(String what, Runnable run) {
        try {
            run.run();
            System.out.println(what + " did it");
        } catch (RuntimeException e) {
            System.out.println(what + ": " + e);
        }
    }

    @SuppressWarnings("unchecked")
    static <T> T[] grow(T[] from, T more) {
        T[] to = (T[]) Array.newInstance(from.getClass().getComponentType(), from.length + 1);
        System.arraycopy(from, 0, to, 0, from.length);
        to[from.length] = more;
        return to;
    }

    @SuppressWarnings("unchecked")
    static <T> T[] make(Class<T> of, List<? extends T> all) {
        return all.toArray((T[]) Array.newInstance(of, 0));
    }

    static class Item {}

    public static void main(String[] args) {
        String[] grown = grow(new String[] {"a", "b"}, "c");
        System.out.println(Arrays.toString(grown) + " " + grown.getClass());
        System.out.println(Arrays.toString(make(Integer.class, List.of(3, 4))) + " " + make(Item.class, List.of()).getClass());

        for (Class<?> of : new Class<?>[] {int.class, long.class, byte.class, char.class, short.class, boolean.class, float.class, double.class, Object.class}) {
            Object made = Array.newInstance(of, 2);
            System.out.println(made.getClass() + " " + Array.getLength(made) + " " + (of == char.class ? "" : Array.get(made, 1)));
        }
        int[][] table = (int[][]) Array.newInstance(int.class, 2, 3);
        table[1][2] = 5;
        System.out.println(Arrays.deepToString(table));
        String[][][] deep = (String[][][]) Array.newInstance(String.class, 1, 2, 0);
        System.out.println(Arrays.deepToString(deep) + " " + Array.newInstance(int[].class, 2).getClass());
        System.out.println(int.class.arrayType() + " " + String.class.arrayType().componentType() + " " + int[].class.arrayType());
        attempt("void", () -> void.class.arrayType());

        Object[] all = {new int[] {1}, new long[] {2}, new byte[] {3}, new char[] {'d'}, new short[] {5}, new boolean[] {true}, new float[] {7}, new double[] {8}, new Integer[] {9}, "x", null};
        for (Object one : all) {
            String name = one == null ? "null" : one.getClass().getSimpleName();
            attempt(name + " length", () -> System.out.print(Array.getLength(one) + " "));
            attempt(name + " get", () -> System.out.print(Array.get(one, 0) + " "));
            attempt(name + " out", () -> System.out.print(Array.get(one, 1) + " "));
            attempt(name + " under", () -> System.out.print(Array.get(one, -1) + " "));
            attempt(name + " int", () -> System.out.print(Array.getInt(one, 0) + " "));
            attempt(name + " int out", () -> System.out.print(Array.getInt(one, 1) + " "));
            attempt(name + " double", () -> System.out.print(Array.getDouble(one, 0) + " "));
            attempt(name + " boolean", () -> System.out.print(Array.getBoolean(one, 0) + " "));
            attempt(name + " char", () -> System.out.print(Array.getChar(one, 0) + " "));
            attempt(name + " byte", () -> System.out.print(Array.getByte(one, 0) + " "));
            attempt(name + " short", () -> System.out.print(Array.getShort(one, 0) + " "));
            attempt(name + " long", () -> System.out.print(Array.getLong(one, 0) + " "));
            attempt(name + " float", () -> System.out.print(Array.getFloat(one, 0) + " "));
            attempt(name + " set byte", () -> Array.setByte(one, 0, (byte) 11));
            attempt(name + " set int", () -> Array.setInt(one, 0, 12));
            attempt(name + " set int out", () -> Array.setInt(one, 1, 12));
            attempt(name + " set boolean", () -> Array.setBoolean(one, 0, false));
            attempt(name + " set", () -> Array.set(one, 0, 13));
            attempt(name + " set char", () -> Array.set(one, 0, 'e'));
            attempt(name + " set text", () -> Array.set(one, 0, "y"));
            attempt(name + " set null", () -> Array.set(one, 0, null));
            attempt(name + " set text out", () -> Array.set(one, 1, "y"));
            attempt(name + " set null out", () -> Array.set(one, 1, null));
            if (one != null && one.getClass().isArray()) System.out.println(name + " has " + Array.get(one, 0));
        }
        double[] d = {0};
        Array.setDouble(d, 0, 1.5);
        float[] f = {0};
        Array.setFloat(f, 0, 2.5f);
        long[] l = {0};
        Array.setLong(l, 0, 3);
        short[] s = {0};
        Array.setShort(s, 0, (short) 4);
        char[] c = {0};
        Array.setChar(c, 0, 'c');
        System.out.println(d[0] + " " + f[0] + " " + l[0] + " " + s[0] + " " + c[0]);

        attempt("void", () -> Array.newInstance(void.class, 1));
        attempt("negative", () -> Array.newInstance(int.class, -1));
        attempt("null", () -> Array.newInstance(null, 1));
        attempt("no size", () -> Array.newInstance(int.class));
        attempt("second negative", () -> Array.newInstance(int.class, 1, -2));
        attempt("too deep", () -> Array.newInstance(int.class, new int[256]));
        attempt("too deep too", () -> Array.newInstance(int[].class, new int[255]));
        attempt("void twice", () -> Array.newInstance(void.class, 1, 1));
    }
}
