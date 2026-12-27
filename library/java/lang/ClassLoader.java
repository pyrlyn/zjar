package java.lang;

import java.io.InputStream;
import java.util.Objects;
import jdk.internal.loader.BuiltinClassLoader;
import jdk.internal.loader.ClassLoaders;

/** A program has all its classes from the start, so a loader only finds resources. */
public abstract class ClassLoader {
    private final String name;
    private final ClassLoader parent;

    protected ClassLoader(String name, ClassLoader parent) {
        if (name != null && name.isEmpty()) throw new IllegalArgumentException("name must be non-empty or null");
        this.name = name;
        this.parent = parent;
    }

    protected ClassLoader(ClassLoader parent) {
        this(null, parent);
    }

    protected ClassLoader() {
        this(null, getSystemClassLoader());
    }

    public String getName() {
        return name;
    }

    public final ClassLoader getParent() {
        return parent;
    }

    public static ClassLoader getPlatformClassLoader() {
        return ClassLoaders.platform;
    }

    public static ClassLoader getSystemClassLoader() {
        return ClassLoaders.app;
    }

    /** That of a class of the module with this number. */
    static ClassLoader of(int module) {
        return module == 0 ? null : ClassLoaders.app;
    }

    /** Whether it finds what the program has. */
    private static boolean findsProgram(ClassLoader loader) {
        while (loader != null && loader != ClassLoaders.app) loader = loader.parent;
        return loader != null;
    }

    public final boolean isRegisteredAsParallelCapable() {
        return this instanceof BuiltinClassLoader;
    }

    public InputStream getResourceAsStream(String name) {
        Objects.requireNonNull(name);
        return Resources.open(name, findsProgram(this) ? 1 : 0);
    }

    public static InputStream getSystemResourceAsStream(String name) {
        return getSystemClassLoader().getResourceAsStream(name);
    }
}
