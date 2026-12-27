package com.example;

import java.io.Serializable;
import java.lang.reflect.Modifier;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.RandomAccess;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** What Class says of other classes, and the modifiers. */
public final class Main {
    interface Shape {}

    protected interface Round extends Shape, Comparable<Round> {}

    private static class Circle implements Round, Serializable {
        private static final long serialVersionUID = 1;

        public int compareTo(Round o) {
            return 0;
        }
    }

    static final class Ring extends Circle {
        private static final long serialVersionUID = 1;
    }

    abstract static class Open implements Shape {}

    public class Inner {
        class Deep {}
    }

    enum Color {
        RED,
        GREEN {
            int number() {
                return 2;
            }
        };

        int number() {
            return 1;
        }
    }

    record Pair(int a, int b) {}

    @interface Mark {}

    private Main() {}

    private static void show(Class<?> c) {
        System.out.println(c + ": " + Modifier.toString(c.getModifiers()) + " " + c.getModifiers());
        System.out.println("  super " + c.getSuperclass() + ", in " + c.getEnclosingClass() + ", of " + c.getDeclaringClass());
        StringBuilder interfaces = new StringBuilder(" ");
        // zjar does not have Constable and ConstantDesc.
        for (Class<?> each : c.getInterfaces()) if (!each.getName().startsWith("java.lang.constant.")) interfaces.append(" ").append(each);
        System.out.println(interfaces);
    }

    private static void sub(Class<?> of, Class<?> above) {
        try {
            System.out.println(of.asSubclass(above) == of);
        } catch (ClassCastException e) {
            System.out.println(e.getMessage());
        }
    }

    public static void main(String[] args) {
        class Local {
            class InLocal {}
        }
        Object nameless = new Shape() {};
        Supplier<Object> made = () -> new Round() {
            public int compareTo(Round o) {
                return 0;
            }
        };
        Class<?>[] all = {
            Main.class, Shape.class, Round.class, Circle.class, Ring.class, Open.class, Inner.class, Inner.Deep.class,
            Color.class, Color.RED.getClass(), Color.GREEN.getClass(), Pair.class, Mark.class, Local.class, Local.InLocal.class,
            nameless.getClass(), made.get().getClass(), Helper.class, Helper.Part.class,
            int.class, void.class, double.class, int[].class, int[][].class, Circle[].class, Shape[][].class, Pair[].class, Object[].class, Integer[].class,
            Object.class, String.class, Integer.class, Number.class, Comparable.class, CharSequence.class, Serializable.class, Cloneable.class,
            List.class, Collection.class, Iterable.class, TimeUnit.class, RuntimeException.class, Throwable.class, Runnable.class,
        };
        for (Class<?> c : all) show(c);
        Class<?>[] more = {ArrayList.class, AbstractList.class, LinkedHashMap.class, Map.class, RandomAccess.class, Map.Entry.class, Error.class, Enum.class, Record.class};
        for (Class<?> to : all) {
            StringBuilder line = new StringBuilder();
            for (Class<?> from : all) line.append(to.isAssignableFrom(from) ? '1' : '.');
            for (Class<?> from : more) line.append(to.isAssignableFrom(from) ? '1' : '.');
            System.out.println(line + " " + to.getSimpleName());
        }
        for (Class<?> to : more) {
            StringBuilder line = new StringBuilder();
            for (Class<?> from : all) line.append(to.isAssignableFrom(from) ? '1' : '.');
            for (Class<?> from : more) line.append(to.isAssignableFrom(from) ? '1' : '.');
            System.out.println(line + " " + to.getSimpleName());
        }
        try {
            Main.class.isAssignableFrom(args.length == 0 ? null : Main.class);
        } catch (NullPointerException e) {
            System.out.println(e);
        }
        sub(Ring.class, Shape.class);
        sub(Shape.class, Ring.class);
        sub(int.class, Object.class);
        sub(String[].class, Object[].class);

        // Each call makes a new array.
        Class<?>[] mine = Circle.class.getInterfaces();
        mine[0] = null;
        System.out.println(Arrays.toString(Circle.class.getInterfaces()));

        for (int bit = 0; bit < 16; bit++) {
            int mod = 1 << bit;
            System.out.println(Modifier.toString(mod) + " " + Modifier.isPublic(mod) + Modifier.isPrivate(mod) + Modifier.isProtected(mod) + Modifier.isStatic(mod)
                + Modifier.isFinal(mod) + Modifier.isSynchronized(mod) + Modifier.isVolatile(mod) + Modifier.isTransient(mod) + Modifier.isNative(mod)
                + Modifier.isInterface(mod) + Modifier.isAbstract(mod) + Modifier.isStrict(mod));
        }
        System.out.println(Modifier.toString(-1) + "|" + Modifier.toString(0) + "|");
        System.out.println(Modifier.classModifiers() + " " + Modifier.interfaceModifiers() + " " + Modifier.constructorModifiers() + " " + Modifier.methodModifiers()
            + " " + Modifier.fieldModifiers() + " " + Modifier.parameterModifiers());
    }
}

abstract class Helper {
    protected abstract static class Part extends Helper {}
}
