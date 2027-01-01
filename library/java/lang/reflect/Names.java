package java.lang.reflect;

/** src/reflection.zig puts the classes of the program into this one. */
final class Names {
    private Names() {
    }

    /** Null for a class that the program names in no string. */
    static Class<?> find(String name) {
        return null;
    }

    /** The class of a method on the stack, if the program asks a {@code StackWalker} for it. */
    static Class<?> declaring(String name) {
        return null;
    }

    /** The names of the classes on the class path that it does not find, each after a space. */
    static String others() {
        return " ";
    }

    /** The modules of the program, with a space between them. */
    static String modules() {
        return "";
    }

    /** What the manifests say about the packages of the program. */
    static String versions() {
        return "";
    }

    /** The packages of Java. */
    static String packages() {
        return " ";
    }
}
