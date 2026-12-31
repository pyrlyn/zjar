package main;

import api.Plugin;

/** Makes the plugins that a string and the arguments name. The classes are in other files. */
public final class Main {
    public static void main(String[] args) throws Exception {
        make("api.First");
        for (String name : args) make(name);
    }

    static void make(String name) throws ReflectiveOperationException {
        try {
            Class<?> found = Class.forName(name);
            System.out.println(found);
            System.out.println(((Plugin) found.getDeclaredConstructor().newInstance()).name());
        } catch (ClassNotFoundException e) {
            System.out.println("no " + e.getMessage());
        }
    }
}
