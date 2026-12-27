package jdk.internal.loader;

/** Both loaders that a program has. */
public final class ClassLoaders {
    private static final class PlatformClassLoader extends BuiltinClassLoader {
        PlatformClassLoader() {
            super("platform", null);
        }
    }

    private static final class AppClassLoader extends BuiltinClassLoader {
        AppClassLoader(ClassLoader parent) {
            super("app", parent);
        }
    }

    public static final ClassLoader platform = new PlatformClassLoader(), app = new AppClassLoader(platform);

    private ClassLoaders() {}
}
