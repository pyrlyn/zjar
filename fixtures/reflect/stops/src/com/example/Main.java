package com.example;

import java.util.ArrayList;

/** What zjar does not know about the classes of Java and of the program. `expected.stops` has what it says for each argument. */
public final class Main {
    static class Unnamed {}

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
            default -> Class.forName(args[0]).getName();
        });
        System.out.println("after");
    }
}
