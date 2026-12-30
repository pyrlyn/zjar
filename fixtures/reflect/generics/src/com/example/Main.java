package com.example;

import java.io.IOException;
import java.io.Serializable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.GenericDeclaration;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The types that the source has, with their arguments. */
public class Main {
    static class Box<T> {
        T value;
        T[] many;
        T[][] table;
        List<T>[] lists;
        int[][] ints;
        String[] texts;

        class In<U extends T> {
            Map<T, U> both;
        }

        class Bare {}

        static class Nested<V> {}

        In<T> in;
        Box<String>.Bare bare;
        Box<String>.In<String> inside;
        Nested<Integer> nested;
        Nested raw;
    }

    static class Pair<A extends Comparable<A> & Serializable, B extends Runnable, C extends A> extends Box<Map<A, ? super B>> implements Comparable<Pair<A, B, C>>, Function<C, List<? extends A>> {
        A a;
        B b;
        List<?> any;
        List<? extends Number> numbers;
        Map<? super Integer, ? extends List<? extends C>[]> deep;

        <X extends Exception> Pair(X from, List<X> all) throws X {}

        Pair() {}

        @Override
        public int compareTo(Pair<A, B, C> other) {
            return 0;
        }

        @Override
        public List<? extends A> apply(C c) {
            return null;
        }
    }

    static class Names extends ArrayList<String> {}

    interface Source<T> {
        T next() throws IOException;

        default <R, X extends Throwable> Source<R> map(Function<? super T, ? extends R> by, X... thrown) throws X, IOException {
            return null;
        }
    }

    enum Kind implements Comparator<String> {
        ONE;

        @Override
        public int compare(String a, String b) {
            return 0;
        }

        Kind() {}
    }

    record Entry<K, V extends List<K>>(K key, V value, int[] rest) {}

    static class Outer<T> {
        <M> Object local(M given) {
            class Local<L> {
                M m;
                T t;
                Map<L, M> both;
            }
            return new Local<T>();
        }

        class Inner {
            Inner(List<T> all, int n) {}
        }
    }

    /** The type token of many libraries. */
    abstract static class Token<T> {
        final Type type = ((ParameterizedType) getClass().getGenericSuperclass()).getActualTypeArguments()[0];
    }

    static String kind(Type type) {
        if (type instanceof Class<?> of) return "class " + of.getName();
        if (type instanceof ParameterizedType of) {
            StringBuilder text = new StringBuilder("parameterized ").append(of.getRawType()).append(" in ").append(of.getOwnerType()).append(" [");
            for (Type one : of.getActualTypeArguments()) text.append(kind(one)).append("; ");
            return text.append("]").toString();
        }
        if (type instanceof GenericArrayType of) return "array of " + kind(of.getGenericComponentType());
        if (type instanceof WildcardType of) return "wildcard " + Arrays.toString(of.getUpperBounds()) + " " + Arrays.toString(of.getLowerBounds());
        TypeVariable<?> of = (TypeVariable<?>) type;
        return "variable " + of.getName() + " of " + of.getGenericDeclaration() + " " + Arrays.toString(of.getBounds());
    }

    static void show(Class<?> of) {
        System.out.println("== " + of.toGenericString());
        System.out.println(Arrays.toString(of.getTypeParameters()));
        for (TypeVariable<?> one : of.getTypeParameters()) System.out.println("  " + kind(one));
        System.out.println(of.getGenericSuperclass() == null ? "none" : kind(of.getGenericSuperclass()));
        for (Type one : of.getGenericInterfaces()) System.out.println("  " + kind(one));
        for (Field one : of.getDeclaredFields()) if (!one.isSynthetic()) System.out.println("  field " + one.toGenericString() + " | " + kind(one.getGenericType()));
        for (Constructor<?> one : of.getDeclaredConstructors()) {
            System.out.println("  " + one.toGenericString() + " | " + Arrays.toString(one.getGenericParameterTypes()) + Arrays.toString(one.getGenericExceptionTypes()) + Arrays.toString(one.getTypeParameters()));
            for (Parameter p : one.getParameters()) System.out.println("    " + p.getParameterizedType() + " | " + p);
        }
        List<String> lines = new ArrayList<>();
        for (Method one : of.getDeclaredMethods()) {
            if (one.isSynthetic()) continue;
            StringBuilder line = new StringBuilder("  ").append(one.toGenericString()).append(" | ").append(kind(one.getGenericReturnType()));
            for (Type p : one.getGenericParameterTypes()) line.append("\n    ").append(kind(p));
            for (Type e : one.getGenericExceptionTypes()) line.append("\n    throws ").append(kind(e));
            for (Parameter p : one.getParameters()) line.append("\n    ").append(p);
            lines.add(line.toString());
        }
        lines.sort(null);
        for (String line : lines) System.out.println(line);
    }

    public static void main(String[] args) throws Exception {
        for (Class<?> of : new Class<?>[] {Box.class, Box.In.class, Pair.class, Names.class, Source.class, Kind.class, Entry.class, Outer.Inner.class, new Outer<String>().local(1).getClass()}) show(of);
        for (RecordComponent one : Entry.class.getRecordComponents()) System.out.println(one.getName() + " " + kind(one.getGenericType()) + " " + one.getGenericSignature() + " " + one);

        System.out.println(new Token<Map<String, List<int[]>>>() {}.type);
        System.out.println(new Token<String>() {}.type + " " + new Token<List<String>[]>() {}.type + " " + new Token<List<?>>() {}.type);

        Type a = Box.class.getDeclaredField("inside").getGenericType();
        Type b = Box.class.getDeclaredField("inside").getGenericType();
        Type c = Box.class.getDeclaredField("in").getGenericType();
        System.out.println(a.equals(b) + " " + (a.hashCode() == b.hashCode()) + " " + a.equals(c) + " " + a.equals(null) + " " + a.getTypeName());
        System.out.println(Box.class.getTypeParameters()[0].equals(Box.class.getTypeParameters()[0]) + " " + Box.class.getTypeParameters()[0].equals(Box.In.class.getTypeParameters()[0]));
        System.out.println(new Token<List<? extends Number>[]>() {}.type.equals(new Token<List<? extends Number>[]>() {}.type) + " " + new Token<List<? super Integer>>() {}.type.equals(new Token<List<?>>() {}.type));
        TypeVariable<?> self = Pair.class.getTypeParameters()[0];
        System.out.println(((ParameterizedType) self.getBounds()[0]).getActualTypeArguments()[0].equals(self));
        GenericDeclaration declared = Pair.class;
        System.out.println(declared.getTypeParameters().length + " " + declared);

        System.out.println(List.class.toGenericString() + " " + kind(List.class.getGenericInterfaces()[0]));
        System.out.println(HashMap.class.toGenericString() + " " + HashMap.class.getGenericSuperclass() + " " + Arrays.toString(HashMap.class.getGenericInterfaces()));
        System.out.println(ArrayList.class.getMethod("add", Object.class).toGenericString());
        System.out.println(Integer.class.toGenericString() + " " + Arrays.toString(Integer.class.getTypeParameters()) + " " + Comparable.class.toGenericString() + " " + Enum.class.toGenericString() + " " + Class.class.getTypeParameters()[0]);
        System.out.println(Kind.class.getGenericSuperclass() + " " + int.class.toGenericString() + " " + Box[][].class.toGenericString() + " " + int[].class.toGenericString() + " " + Override.class.getSimpleName());
        System.out.println(int[].class.getGenericSuperclass() + " " + Arrays.toString(int[].class.getGenericInterfaces()) + " " + int.class.getGenericSuperclass() + " " + Modifier.toString(Pair.class.getModifiers()));
        Type type = String.class;
        System.out.println(type.getTypeName() + " " + type);
    }
}
