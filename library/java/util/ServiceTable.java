package java.util;

/**
 * The services of the program. The compiler puts another class with this name in its place, when
 * the class path or a module has providers. Look at src/services.zig.
 */
final class ServiceTable {
    /** The class of the provider. */
    static final int TYPE = 0;
    /** An object that the provider makes. */
    static final int MAKE = 1;
    /** The method that makes one, as text. Null for a constructor. */
    static final int METHOD = 2;

    private ServiceTable() {}

    /** Null when there is no provider with this number. Throws what the provider throws. */
    static Object find(Class<?> service, int number, int what) {
        return null;
    }
}
