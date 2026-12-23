package plain;

import java.io.InputStream;

/** Of a JAR without a descriptor, which also sees the class path. */
public final class Bridge {
    public static Object old() {
        return new old.Old();
    }

    public static InputStream find(Class<?> of, String name) {
        return of.getResourceAsStream(name);
    }

    @Override
    public String toString() {
        return "bridge";
    }
}
