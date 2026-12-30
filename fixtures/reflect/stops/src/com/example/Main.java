package com.example;

import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** What zjar does not know about the classes of Java and of the program. `expected.stops` has what it says for each argument. */
public final class Main {
    static class Unnamed implements Comparable<Unnamed> {
        @Override
        public int compareTo(Unnamed other) {
            return 0;
        }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("before");
        if (args.length == 0) return;
        System.out.println(switch (args[0]) {
            case "methods" -> String.class.getMethods().length;
            case "declared" -> ArrayList.class.getDeclaredMethods().length;
            case "fields" -> ArrayList.class.getDeclaredFields().length;
            case "constructors" -> ArrayList.class.getConstructors().length;
            case "constant" -> Integer.class.getField("MAX_VALUE").getInt(null);
            case "method" -> String.class.getMethod(args[0] + "s").getName();
            case "private" -> ArrayList.class.getDeclaredMethod("grow").getName();
            case "constructor" -> Thread.class.getDeclaredConstructor(StringBuilder.class);
            case "annotations" -> String.class.getAnnotations().length;
            case "annotation" -> String.class.isAnnotationPresent(Deprecated.class);
            case "variable" -> List.class.getTypeParameters()[0].getAnnotations().length;
            case "classes" -> ArrayList.class.getDeclaredClasses().length;
            case "array" -> Array.newInstance(long[].class, 1).getClass();
            case "proxy" -> Proxy.newProxyInstance(Main.class.getClassLoader(), new Class<?>[] {Unnamed.class.getInterfaces()[0], Runnable.class}, (proxy, method, all) -> null).hashCode();
            default -> Class.forName(args[0]).getName();
        });
        System.out.println("after");
    }
}
