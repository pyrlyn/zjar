package com.example;
import java.util.*;
import java.lang.annotation.*;
public class Main {
    @Retention(RetentionPolicy.RUNTIME) public @interface Note { String value(); }
    interface Body { Object run() throws Throwable; }
    static void t(String what, Body b) { try { System.out.println(what + ": " + b.run()); } catch (Throwable e) { System.out.println(what + ": " + e + " / " + e.getCause()); } }
    static void all(Class<?> of) {
        Package p = of.getPackage();
        System.out.println(p.getName() + "|" + p + "|" + p.getSpecificationTitle() + "|" + p.getSpecificationVersion() + "|" + p.getSpecificationVendor() + "|" + p.getImplementationTitle() + "|" + p.getImplementationVersion() + "|" + p.getImplementationVendor() + "|" + p.isSealed() + "|" + (p.hashCode() == p.getName().hashCode()));
        for (String v : new String[] {"1.0", "2.10.3", "2.10", "2.9", "2.11", "3", "x", "", "1.-2", "2..3", "2.10.0", "2.", " 2", "2.10.", "+2", "99999999999"}) t("compat " + v, () -> p.isCompatibleWith(v));
        t("compat6", () -> p.isCompatibleWith(null));
        t("annos", () -> Arrays.toString(p.getAnnotations()) + Arrays.toString(p.getDeclaredAnnotations()) + p.getAnnotation(Note.class) + p.isAnnotationPresent(Note.class) + p.getAnnotation(Deprecated.class) + p.getDeclaredAnnotation(Note.class) + Arrays.toString(p.getAnnotationsByType(Note.class)) + Arrays.toString(p.getDeclaredAnnotationsByType(Note.class)));
        t("nul", () -> p.getAnnotation(null));
    }
    public static void main(String[] a) {
        all(Main.class); all(com.b.B.class); all(com.c.C.class); all(com.c.D.class); all(Object.class);
        System.out.println(Main.class.getPackage() == Note.class.getPackage()); System.out.println(Main.class.getPackage().equals(com.b.B.class.getPackage()));
        System.out.println(new Main[0].getClass().getPackage()+" "+Package.class.getSuperclass()+" "+Arrays.toString(Package.class.getInterfaces()));
    }
}
