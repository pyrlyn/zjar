package com.example;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;

/** Classes in classes, the methods around them, and sealed ones. */
public class Main {
    public static class First {
        public interface Deep {}

        private static class Hidden {}
    }

    interface Second {}

    protected enum Third {
        ONE {
            @Override
            public String toString() {
                return "one";
            }
        }
    }

    public record Fourth(int x) {}

    public static class Below extends First {
        public class More {}
    }

    sealed interface Shape permits Circle, Square {}

    record Circle(int r) implements Shape {}

    static final class Square implements Shape {}

    abstract static sealed class Tree {}

    static final class Leaf extends Tree {}

    static non-sealed class Branch extends Tree {}

    static final Object IN_FIELD = new Object() {};

    final Object inConstructor;

    Main(int x) {
        record InConstructor() {}
        inConstructor = new InConstructor();
    }

    static Object method(String a, int[] b) {
        return new Object() {};
    }

    static <T> Object generic(T of) {
        record Local(int x) {}
        return new Local(1);
    }

    static void around(Object of) {
        Class<?> type = of.getClass();
        System.out.println(type.getName() + " in " + type.getEnclosingMethod() + ", " + type.getEnclosingConstructor() + ", " + type.getEnclosingClass() + ", " + type.getDeclaringClass());
    }

    static void inside(Class<?> of) {
        System.out.println(of + " has " + Arrays.toString(of.getDeclaredClasses()) + " and " + Arrays.toString(of.getClasses()));
    }

    static void sealed(Class<?> of) {
        System.out.println(of + " " + of.isSealed() + " " + Arrays.toString(of.getPermittedSubclasses()));
    }

    public static void main(String[] args) {
        for (Class<?> of : new Class<?>[] {Main.class, First.class, Below.class, Second.class, Fourth.class, int.class, int[].class, Object.class}) inside(of);
        around(IN_FIELD);
        around(new Main(1).inConstructor);
        around(method("", null));
        around(generic(""));
        around(new First());
        around(Third.ONE);
        around(new int[0]);
        Runnable run = new Runnable() {
            @Override
            public void run() {
                around(this);
            }
        };
        run.run();
        Method around = method("", null).getClass().getEnclosingMethod();
        System.out.println(around.getName() + " " + around.getParameterCount());

        for (Class<?> of : new Class<?>[] {Shape.class, Circle.class, Square.class, Tree.class, Leaf.class, Branch.class, Third.class, Second.class, int.class, Shape[].class, String.class}) sealed(of);
        try {
            Proxy.newProxyInstance(Main.class.getClassLoader(), new Class<?>[] {Shape.class}, (proxy, method, all) -> null);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        for (Class<?> of : new Class<?>[] {Shape.class, Circle.class, Tree.class, Leaf.class, Branch.class, Third.class, Second.class, Override.class}) System.out.println(of.toGenericString());
    }
}
