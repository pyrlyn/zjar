package java.lang;

import java.io.InputStream;

/** src/streams.zig has this class. */
final class Resources {
    private Resources() {}

    /** The name counts from the root. */
    static native InputStream open(String name, int module);

    /** The number of a resource, or 0. */
    static native long find(String name, int module);

    /** That on the class path after `before` others with the same name. */
    static native long next(String name, int module, int before);

    static native boolean isFile(long resource);

    static native InputStream of(long resource);
}
