package com.example;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.IncompleteAnnotationException;
import java.lang.annotation.Inherited;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Annotations of classes, members, parameters and components of records. */
public class Main {
    enum Color {
        RED,
        GREEN
    }

    @Retention(RetentionPolicy.RUNTIME)
    @interface In {
        int value() default 7;
    }

    @Retention(RetentionPolicy.RUNTIME)
    @interface Plain {}

    @Retention(RetentionPolicy.CLASS)
    @interface InFile {}

    @Retention(RetentionPolicy.SOURCE)
    @interface InSource {}

    @interface NoRetention {}

    @Retention(RetentionPolicy.RUNTIME)
    @interface All {
        String name() default "a\"\n\t\\é'";

        int i() default 5;

        long l() default 6;

        float f() default 1.5f;

        double d() default 2;

        byte b() default 10;

        short s() default 3;

        char c() default '\'';

        boolean z() default true;

        Class<?> k() default String[].class;

        Color e() default Color.GREEN;

        In n() default @In;

        int[] is() default {1, 2};

        String[] ss() default {};

        Class<?>[] ks() default {int.class, Main.class, void.class, Used.class, Used[][].class};

        In[] ns() default {@In(1), @In};

        char[] cs() default {'a', '"'};

        byte[] bs() default {-1, 0x1f};

        short[] sh() default {-1};

        boolean[] zs() default {true, false};

        long[] ls() default {1};

        float[] fs() default {Float.NaN, 1f / 0, -1f / 0, 0.1f};

        double[] ds() default {0.0 / 0, -1 / 0.0, 1e300};

        Color[] es() default {Color.RED};
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Inherited
    @interface Down {
        String value();
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Repeatable(Tags.class)
    @interface Tag {
        String value();

        int more() default 0;
    }

    @Retention(RetentionPolicy.RUNTIME)
    @interface Tags {
        Tag[] value();
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Inherited
    @Repeatable(Marks.class)
    @interface Mark {
        int value();
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Inherited
    @interface Marks {
        Mark[] value();
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
    @interface Place {
        String value();
    }

    @All(l = 9, name = "x", ss = {"p", "q\""}, d = 1e-5)
    @In
    @Plain
    @InFile
    @InSource
    @NoRetention
    static class Used {}

    @Down("above")
    @Plain
    @Mark(1)
    @Mark(2)
    static class Above {}

    @In(3)
    static class Middle extends Above {}

    @Down("below")
    @Tag("one")
    @Tag(value = "two", more = 2)
    static class Below extends Middle {}

    @Tag("alone")
    @Mark(3)
    static class Alone extends Above {}

    @Deprecated(since = "3")
    @FunctionalInterface
    interface Old {
        void run();
    }

    static class Members {
        @Place("field")
        @Deprecated
        int field;

        int bare;

        @Place("constructor")
        Members(@Place("first") int a, String b) {}

        @Place("method")
        @Tag("m")
        @Tag("n")
        void method(@Place("x") @In(4) int x, long y, @Plain String z) {}

        void none(int x) {}

        class Inner {
            Inner(@Place("inner") int a) {}
        }
    }

    enum Kind {
        @Place("constant")
        ONE(1);

        Kind(@Place("enum") int a) {}
    }

    record Point(@Place("x") int x, int y) {}

    /** An annotation that is not one of Java's own proxies. */
    static class Mine implements In {
        private final int value;

        Mine(int value) {
            this.value = value;
        }

        @Override
        public int value() {
            return value;
        }

        @Override
        public Class<? extends Annotation> annotationType() {
            return In.class;
        }
    }

    static void show(String what, AnnotatedElement of) {
        System.out.println(what + " " + Arrays.toString(of.getDeclaredAnnotations()));
        System.out.println("  all " + Arrays.toString(of.getAnnotations()));
        System.out.println("  place " + of.getAnnotation(Place.class) + " " + of.isAnnotationPresent(Place.class) + " " + of.getDeclaredAnnotation(Place.class));
        System.out.println("  tags " + Arrays.toString(of.getAnnotationsByType(Tag.class)) + " " + of.getDeclaredAnnotationsByType(Tag.class).length);
    }

    static void attempt(String what, Runnable run) {
        try {
            run.run();
        } catch (RuntimeException e) {
            System.out.println(what + ": " + e);
        }
    }

    /** What a program does that finds its own tests. */
    static void find(Class<?> of) throws ReflectiveOperationException {
        List<Method> all = new ArrayList<>(Arrays.asList(of.getDeclaredMethods()));
        all.sort((a, b) -> a.getName().compareTo(b.getName()));
        for (Method one : all) {
            In in = one.getAnnotation(In.class);
            if (in == null) continue;
            System.out.println("run " + one.getName() + " " + in.value());
            one.invoke(of.getDeclaredConstructor().newInstance());
        }
    }

    static class Tests {
        @In(1)
        void first() {
            System.out.println("first");
        }

        @In(2)
        void second() {
            System.out.println("second");
        }

        void third() {
            System.out.println("third");
        }
    }

    public static void main(String[] args) throws Exception {
        for (Annotation one : Used.class.getAnnotations()) System.out.println(one + " " + one.annotationType());
        All all = Used.class.getAnnotation(All.class);
        System.out.println(all.name() + " " + all.i() + " " + all.l() + " " + all.f() + " " + all.d() + " " + all.b() + " " + all.s() + " " + all.c() + " " + all.z() + " " + all.k() + " " + all.e() + " " + all.n().value());
        System.out.println(Arrays.toString(all.is()) + Arrays.toString(all.ss()) + Arrays.toString(all.ks()) + Arrays.toString(all.ns()) + Arrays.toString(all.cs()) + Arrays.toString(all.bs())
            + Arrays.toString(all.ls()) + Arrays.toString(all.fs()) + Arrays.toString(all.ds()) + Arrays.toString(all.es()) + Arrays.toString(all.sh()) + Arrays.toString(all.zs()));
        all.is()[0] = 100;
        System.out.println(all.is()[0]);
        System.out.println(Used.class.getAnnotation(In.class).hashCode() + " " + Used.class.getAnnotation(Plain.class).hashCode() + " " + Below.class.getAnnotation(Tags.class).hashCode());
        System.out.println(Used.class.getAnnotation(InFile.class) + " " + Used.class.isAnnotationPresent(NoRetention.class));

        In seven = Used.class.getAnnotation(In.class);
        System.out.println(seven.equals(all.n()) + " " + seven.equals(new Mine(7)) + " " + seven.equals(new Mine(8)) + " " + seven.equals(Middle.class.getAnnotation(In.class)) + " " + seven.equals(null) + " " + seven.equals("7"));
        System.out.println(all.equals(Used.class.getAnnotation(All.class)) + " " + (all.hashCode() == all.hashCode()));

        for (Class<?> of : new Class<?>[] {Above.class, Middle.class, Below.class, Alone.class}) {
            show(of.getSimpleName(), of);
            System.out.println("  down " + of.getAnnotation(Down.class) + " " + of.getDeclaredAnnotation(Down.class) + " " + of.isAnnotationPresent(Plain.class));
            System.out.println("  marks " + Arrays.toString(of.getAnnotationsByType(Mark.class)) + " " + of.getDeclaredAnnotationsByType(Mark.class).length);
        }
        show("Old", Old.class);
        Deprecated old = Old.class.getAnnotation(Deprecated.class);
        System.out.println(old.since() + " " + old.forRemoval());
        show("int", int.class);
        show("array", Used[].class);
        show("Object", Object.class);
        show("In", In.class);
        show("Down", Down.class);
        System.out.println(String.class.getAnnotation(In.class) + " " + String.class.isAnnotationPresent(Down.class));

        show("field", Members.class.getDeclaredField("field"));
        show("bare", Members.class.getDeclaredField("bare"));
        show("constant", Kind.class.getField("ONE"));
        Constructor<?> constructor = Members.class.getDeclaredConstructors()[0];
        show("constructor", constructor);
        System.out.println(Arrays.deepToString(constructor.getParameterAnnotations()));
        for (Method one : new Method[] {Members.class.getDeclaredMethod("method", int.class, long.class, String.class), Members.class.getDeclaredMethod("none", int.class)}) {
            show(one.getName(), one);
            System.out.println(Arrays.deepToString(one.getParameterAnnotations()));
            for (Parameter p : one.getParameters()) show("parameter", p);
        }
        System.out.println(Arrays.deepToString(Members.Inner.class.getDeclaredConstructors()[0].getParameterAnnotations()));
        System.out.println(Arrays.deepToString(Kind.class.getDeclaredConstructors()[0].getParameterAnnotations()));
        for (RecordComponent one : Point.class.getRecordComponents()) {
            show("component", one);
            show("accessor", one.getAccessor());
        }
        show("record field", Point.class.getDeclaredField("x"));
        System.out.println(Arrays.deepToString(Point.class.getDeclaredConstructors()[0].getParameterAnnotations()));

        System.out.println(In.class.getDeclaredMethod("value").getDefaultValue() + " " + Down.class.getDeclaredMethod("value").getDefaultValue() + " " + Main.class.getDeclaredMethod("find", Class.class).getDefaultValue());
        System.out.println(Arrays.toString((int[]) All.class.getDeclaredMethod("is").getDefaultValue()) + " " + All.class.getDeclaredMethod("e").getDefaultValue());

        attempt("null", () -> Used.class.getAnnotation(null));
        attempt("null", () -> Used.class.isAnnotationPresent(null));
        attempt("null", () -> Used.class.getDeclaredAnnotationsByType(null));
        IncompleteAnnotationException incomplete = new IncompleteAnnotationException(In.class, "value");
        System.out.println(incomplete.getMessage() + " " + incomplete.annotationType() + " " + incomplete.elementName());
        find(Tests.class);
    }
}
