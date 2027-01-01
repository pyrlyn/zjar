package com.example;

import java.lang.invoke.*;

/** Handles that do nothing, and which of them are the same. */
public class Simple {
    public static void main(String[] args) {
        for (Class<?> c : new Class<?>[] {int.class, void.class, String.class, Integer.class, boolean.class, double.class, Object.class}) {
            try {
                System.out.println(c + " z " + (MethodHandles.zero(c) == MethodHandles.zero(c)) + " " + MethodHandles.zero(c));
                System.out.println(c + " i " + (MethodHandles.identity(c) == MethodHandles.identity(c)));
            } catch (Throwable t) {
                System.out.println(t);
            }
            try {
                System.out.println(c + " e " + (MethodHandles.empty(MethodType.methodType(c)) == MethodHandles.zero(c))
                        + (MethodHandles.empty(MethodType.methodType(c)) == MethodHandles.empty(MethodType.methodType(c))));
                System.out.println(c + " c " + (MethodHandles.constant(c, null) == MethodHandles.constant(c, null)));
            } catch (Throwable t) {
                System.out.println(t);
            }
            try {
                System.out.println(c + " c0 " + (MethodHandles.constant(c, 0) == MethodHandles.constant(c, 0)) + (MethodHandles.constant(c, 0) == MethodHandles.zero(c)));
            } catch (Throwable t) {
                System.out.println(t);
            }
        }
    }
}
