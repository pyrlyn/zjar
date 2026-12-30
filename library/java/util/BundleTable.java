package java.util;

/**
 * The classes of the program that are resource bundles. The compiler puts another class with this
 * name in its place when there are some. Look at src/bundles.zig.
 */
final class BundleTable {
    /** What `find` gives for a class whose constructor is not public. */
    static final String CLOSED = "closed";
    static final String ABSTRACT = "abstract";

    private BundleTable() {}

    /**
     * Null when there is no such bundle with a constructor without parameters. Otherwise a new one,
     * or, if `makes` is false, whether that is possible.
     */
    static Object find(String name, boolean makes) {
        return null;
    }
}
