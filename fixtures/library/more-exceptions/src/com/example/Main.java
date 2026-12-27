package com.example;

import java.math.RoundingMode;
import java.security.DigestException;
import java.security.GeneralSecurityException;
import java.security.NoSuchAlgorithmException;
import java.util.IllformedLocaleException;
import java.util.MissingResourceException;
import java.util.ServiceConfigurationError;
import java.util.TooManyListenersException;
import java.util.UnknownFormatFlagsException;
import java.util.zip.DataFormatException;
import java.util.zip.ZipError;
import java.util.zip.ZipException;

/** Exceptions and errors that a program can make itself: their texts, causes and superclasses. */
public class Main {
    enum Color { RED }

    static void show(Throwable t) {
        StringBuilder b = new StringBuilder().append(t).append(" | ").append(t.getMessage()).append(" | ").append(t.getCause());
        for (Class<?> c = t.getClass().getSuperclass(); c != Object.class; c = c.getSuperclass()) b.append(" < ").append(c.getName());
        System.out.println(b);
        try {
            t.initCause(new RuntimeException("late"));
            System.out.println(t.getCause());
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage() + " | " + e.getCause());
        }
    }

    static void reflective() {
        Throwable cause = new IllegalStateException("cause");
        show(new ReflectiveOperationException());
        show(new ReflectiveOperationException("text"));
        show(new ReflectiveOperationException("text", cause));
        show(new ReflectiveOperationException(cause));
        show(new ReflectiveOperationException((Throwable) null));
        show(new ClassNotFoundException());
        show(new ClassNotFoundException("text"));
        show(new ClassNotFoundException("text", cause));
        System.out.println(new ClassNotFoundException("text", cause).getException());
        show(new IllegalAccessException());
        show(new IllegalAccessException("text"));
        show(new InstantiationException());
        show(new InstantiationException("text"));
        show(new NoSuchFieldException());
        show(new NoSuchFieldException("text"));
        show(new NoSuchMethodException());
        show(new NoSuchMethodException("text"));
        EnumConstantNotPresentException e = new EnumConstantNotPresentException(Color.class, "BLUE");
        show(e);
        System.out.println(e.enumType() + " " + e.constantName());
        show(new EnumConstantNotPresentException(RoundingMode.class, null));
        TypeNotPresentException t = new TypeNotPresentException("com.example.Gone", cause);
        show(t);
        System.out.println(t.typeName());
    }

    static void linkage() {
        Throwable cause = new IllegalStateException("cause");
        show(new AbstractMethodError());
        show(new AbstractMethodError("text"));
        show(new BootstrapMethodError());
        show(new BootstrapMethodError("text"));
        show(new BootstrapMethodError("text", cause));
        show(new BootstrapMethodError(cause));
        show(new BootstrapMethodError((Throwable) null));
        show(new ClassCircularityError());
        show(new ClassCircularityError("text"));
        show(new ClassFormatError());
        show(new ClassFormatError("text"));
        show(new UnsupportedClassVersionError());
        show(new UnsupportedClassVersionError("text"));
        show(new IllegalAccessError());
        show(new IllegalAccessError("text"));
        show(new InstantiationError());
        show(new InstantiationError("text"));
        show(new NoSuchMethodError());
        show(new NoSuchMethodError("text"));
        show(new UnsatisfiedLinkError());
        show(new UnsatisfiedLinkError("text"));
        show(new VerifyError());
        show(new VerifyError("text"));
    }

    static void machine() {
        Throwable cause = new IllegalStateException("cause");
        show(new InternalError());
        show(new InternalError("text"));
        show(new InternalError("text", cause));
        show(new InternalError(cause));
        show(new OutOfMemoryError());
        show(new OutOfMemoryError("text"));
        show(new UnknownError());
        show(new UnknownError("text"));
        show(new ZipError("text"));
        show(new ServiceConfigurationError("text"));
        show(new ServiceConfigurationError("text", cause));
    }

    static void others() {
        Throwable cause = new IllegalStateException("cause");
        show(new SecurityException());
        show(new SecurityException("text"));
        show(new SecurityException("text", cause));
        show(new SecurityException(cause));
        show(new IllegalCallerException());
        show(new IllegalCallerException("text"));
        show(new IllegalCallerException("text", cause));
        show(new IllegalCallerException(cause));
        show(new LayerInstantiationException());
        show(new LayerInstantiationException("text"));
        show(new LayerInstantiationException("text", cause));
        show(new LayerInstantiationException(cause));
        show(new GeneralSecurityException());
        show(new GeneralSecurityException("text"));
        show(new GeneralSecurityException("text", cause));
        show(new GeneralSecurityException(cause));
        show(new NoSuchAlgorithmException());
        show(new NoSuchAlgorithmException("text", cause));
        show(new DigestException("text"));
        show(new DigestException(cause));
        show(new TooManyListenersException());
        show(new TooManyListenersException("text"));
        show(new ZipException());
        show(new ZipException("text"));
        show(new DataFormatException());
        show(new DataFormatException("text"));
        MissingResourceException m = new MissingResourceException("text", "Texts", "key");
        show(m);
        System.out.println(m.getClassName() + " " + m.getKey());
        for (IllformedLocaleException e : new IllformedLocaleException[] {new IllformedLocaleException(), new IllformedLocaleException("text"),
                new IllformedLocaleException("text", 3), new IllformedLocaleException("text", -2)}) {
            show(e);
            System.out.println(e.getErrorIndex());
        }
        UnknownFormatFlagsException f = new UnknownFormatFlagsException("#!");
        show(f);
        System.out.println(f.getFlags());
        try {
            show(new UnknownFormatFlagsException(null));
        } catch (NullPointerException e) {
            System.out.println("null");
        }
    }

    public static void main(String[] args) throws Exception {
        reflective();
        linkage();
        machine();
        others();
        try {
            throw new NoSuchMethodException("caught");
        } catch (ReflectiveOperationException e) {
            System.out.println(e.getMessage());
        }
        throw new ClassNotFoundException("com.example.Gone", new ZipException("inside"));
    }
}
