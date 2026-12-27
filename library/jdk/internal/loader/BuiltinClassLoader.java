package jdk.internal.loader;

public abstract class BuiltinClassLoader extends ClassLoader {
    BuiltinClassLoader(String name, ClassLoader parent) {
        super(name, parent);
    }
}
