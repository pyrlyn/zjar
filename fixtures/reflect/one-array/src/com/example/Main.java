package com.example;

import java.lang.reflect.Array;
import java.util.Arrays;

/** The only call that makes an array of a class: all of it is in one function then, where the new array is counted. */
public final class Main {
    private static Object[] of(Class<?> type, int length) {
        return type == Object[].class ? new Object[length] : (Object[]) Array.newInstance(type.getComponentType(), length);
    }

    private static Object[] copy(Object[] from, int length, Class<?> type) {
        Object[] copy = of(type, length);
        System.arraycopy(from, 0, copy, 0, Math.min(from.length, length));
        return copy;
    }

    public static void main(String[] args) {
        Object[] from = {"a", "b"};
        for (int i = -1; i < 4; i++) {
            try {
                Object[] copy = copy(from, i, i == 2 ? Object[].class : String[].class);
                System.out.println(Arrays.toString(copy) + " " + copy.getClass().getName());
            } catch (NegativeArraySizeException e) {
                System.out.println(e);
            }
        }
    }
}
