package java.lang;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Objects;
import jdk.internal.loader.BuiltinClassLoader;
import jdk.internal.loader.ClassLoaders;
import jdk.internal.loader.ResourceHandler;

/** A program has all its classes from the start, so a loader makes none. */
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

    public Class<?> loadClass(String name) throws ClassNotFoundException {
        return loadClass(name, false);
    }

    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (this instanceof BuiltinClassLoader) {
            if (name.startsWith("[")) throw new ClassNotFoundException(name);
            try {
                // The file of a class with the wrong name is there.
                if (name.indexOf('/') >= 0 && !name.startsWith("java/") && Class.forName(name.replace('/', '.'), false, this).getClassLoader() != null) throw new NoClassDefFoundError("IllegalName: " + name);
                return Class.forName(name, false, this);
            } catch (ClassNotFoundException e) {
                throw new ClassNotFoundException(name);
            }
        }
        try {
            return parent == null ? Class.forName(name, false, null) : parent.loadClass(name, false);
        } catch (ClassNotFoundException e) {
            return findClass(name);
        }
    }

    protected Class<?> findClass(String name) throws ClassNotFoundException {
        throw new ClassNotFoundException(name);
    }

    public final boolean isRegisteredAsParallelCapable() {
        return this instanceof BuiltinClassLoader;
    }

    /** That of a resource which counts from the root. */
    static URL address(String name, int module) {
        return address(name, Resources.find(name, module));
    }

    private static URL address(String name, long resource) {
        return resource == 0 ? null : ResourceHandler.address(name, resource, Resources.isFile(resource), Resources::of);
    }

    private int module() {
        return ClassLoaders.findsProgram(this) ? 1 : 0;
    }

    public URL getResource(String name) {
        Objects.requireNonNull(name);
        return address(name, module());
    }

    public Enumeration<URL> getResources(String name) throws IOException {
        Objects.requireNonNull(name);
        List<URL> all = new ArrayList<>();
        int module = module();
        for (URL one = address(name, module); one != null; one = address(name, Resources.next(name, module, all.size()))) all.add(one);
        return Collections.enumeration(all);
    }

    public static URL getSystemResource(String name) {
        return getSystemClassLoader().getResource(name);
    }

    public static Enumeration<URL> getSystemResources(String name) throws IOException {
        return getSystemClassLoader().getResources(name);
    }

    public InputStream getResourceAsStream(String name) {
        Objects.requireNonNull(name);
        return Resources.open(name, module());
    }

    public static InputStream getSystemResourceAsStream(String name) {
        return getSystemClassLoader().getResourceAsStream(name);
    }
}
