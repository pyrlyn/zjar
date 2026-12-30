package com.example;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/** The members of the classes of Java. */
public final class Main {
    static final class Plain {}

    static void show(String what, Callable<?> body) {
        try {
            Object value = body.call();
            System.out.println(what + ": " + (value instanceof Object[] all ? Arrays.toString(all) : value));
        } catch (Throwable e) {
            System.out.println(what + ": " + e + (e.getCause() == null ? "" : " / " + e.getCause()));
        }
    }

    static Object[] sorted(Object[] all) {
        String[] texts = new String[all.length];
        for (int i = 0; i < all.length; i++) texts[i] = all[i].toString();
        Arrays.sort(texts);
        return texts;
    }

    public static void main(String[] args) throws Exception {
        // zjar has all public members of these.
        for (Class<?> of : new Class<?>[] {Object.class, Record.class, java.io.Closeable.class, java.io.Serializable.class, AutoCloseable.class, Cloneable.class, Comparable.class, Iterable.class, Runnable.class, Callable.class, java.util.function.BiConsumer.class, java.util.function.BiFunction.class, java.util.function.BinaryOperator.class, java.util.function.Consumer.class, java.util.function.Function.class, java.util.function.Predicate.class, java.util.function.Supplier.class, java.util.function.UnaryOperator.class}) {
            System.out.println("== " + of);
            for (Object method : sorted(of.getMethods())) System.out.println("  " + method);
            for (Object field : sorted(of.getFields())) System.out.println("  " + field);
            for (Object constructor : sorted(of.getConstructors())) System.out.println("  " + constructor);
        }
        show("arrays", () -> sorted(int[].class.getMethods()));
        show("primitive", () -> int.class.getMethods().length + int.class.getFields().length + int.class.getDeclaredConstructors().length);

        show("length", () -> String.class.getMethod("length").invoke("four"));
        show("charAt", () -> String.class.getMethod("charAt", int.class).invoke("four", 1));
        show("charAt fails", () -> String.class.getMethod("charAt", int.class).invoke("four", 9));
        show("text", () -> String.class.getMethod("charAt", int.class) + " " + String.class.getMethod("length"));
        show("static", () -> Integer.class.getMethod("parseInt", String.class).invoke(null, "42"));
        show("max", () -> Math.class.getMethod("max", int.class, int.class).invoke(null, (byte) 3, 'a'));
        show("max of long", () -> Math.class.getMethod("max", long.class, long.class).invoke(null, 3, 4L));
        show("constant", () -> Boolean.class.getField("TRUE").get(null));
        show("constant text", () -> Boolean.class.getField("TRUE"));
        show("make", () -> {
            Constructor<?> constructor = ArrayList.class.getConstructor(Collection.class);
            return constructor + " " + constructor.newInstance(List.of("a", "b"));
        });
        show("make empty", () -> HashMap.class.getConstructor().newInstance());
        show("make a builder", () -> StringBuilder.class.getConstructor(String.class).newInstance("xy"));
        show("new instance", () -> ArrayList.class.newInstance());
        show("interface", () -> {
            List<String> list = new ArrayList<>(List.of("b", "a"));
            Method add = Collection.class.getMethod("add", Object.class);
            return add.invoke(list, "c") + " " + list + " " + List.class.getMethod("size").invoke(list);
        });
        show("inherited", () -> ArrayList.class.getMethod("containsAll", Collection.class).getName());
        show("on the class of an object", () -> new ArrayList<>(List.of(1, 2)).getClass().getMethod("get", int.class).invoke(new ArrayList<>(List.of(1, 2)), 1));
        show("not exported", () -> {
            List<String> list = List.of("a", "b", "c");
            return list.getClass().getMethod("size").invoke(list);
        });
        show("not exported entry", () -> {
            Map.Entry<String, Integer> entry = new HashMap<>(Map.of("a", 1)).entrySet().iterator().next();
            return entry.getClass().getMethod("getKey").invoke(entry);
        });
        show("through the interface", () -> Map.Entry.class.getMethod("getKey").invoke(Map.entry("k", "v")));
        show("object", () -> Object.class.getMethod("toString").invoke(List.of(1)) + " " + Object.class.getMethod("equals", Object.class).invoke("a", "a"));
        show("getClass", () -> Plain.class.getMethod("getClass").invoke(new Plain()));
        show("hashCode", () -> Plain.class.getMethod("hashCode").invoke(new Plain()) instanceof Integer);
        show("new object", () -> Object.class.getConstructor().newInstance().getClass());
        show("not there", () -> Plain.class.getMethod("charAt", int.class));
        show("run", () -> {
            int[] count = {0};
            Runnable body = () -> count[0]++;
            Runnable.class.getMethod("run").invoke(body);
            return count[0];
        });
        show("target", () -> {
            try {
                Integer.class.getMethod("parseInt", String.class).invoke(null, "x");
                return "none";
            } catch (InvocationTargetException e) {
                return e.getTargetException() + " " + e.getMessage();
            }
        });
        Field field = Boolean.class.getField("TRUE");
        show("final", () -> {
            field.set(null, false);
            return "changed";
        });
    }
}
