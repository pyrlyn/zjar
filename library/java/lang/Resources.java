package java.lang;

import java.io.InputStream;

/** src/streams.zig has this class. */
final class Resources {
    private Resources() {}

    /** The name counts from the root. */
    static native InputStream open(String name, int module);
}
