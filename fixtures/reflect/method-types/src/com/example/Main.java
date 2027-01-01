package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.constant.Constable;
import java.lang.invoke.MethodType;
import java.lang.invoke.TypeDescriptor;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/** Types of methods, which are the same object if they are equal, and the classes with constants. */
public final class Main {
    enum E {
        A, B {
        }
    }

    private static void t(String n, Callable<?> c) {
        try {
            Object o = c.call();
            System.out.println(n + " " + (o instanceof Object[] all ? Arrays.toString(all) : o));
        } catch (Throwable e) {
            System.out.println(n + " ! " + e + (e.getCause() != null ? " / " + e.getCause() : ""));
        }
    }

    interface I {
    }

    private static void types() {
        MethodType m = MethodType.methodType(int.class, String.class, long.class, Integer.class), v = MethodType.methodType(void.class);
        t("m", () -> m);
        t("v", () -> v);
        t("same", () -> m == MethodType.methodType(int.class, List.of(String.class, long.class, Integer.class)));
        t("hash", () -> v.hashCode() == 31 + void.class.hashCode());
        t("arr", () -> MethodType.methodType(int[][].class, String[].class, I.class, Map.Entry.class));
        t("desc", () -> MethodType.methodType(int[][].class, String[].class, I.class, Map.Entry.class, double.class).toMethodDescriptorString());
        t("desc", () -> m.descriptorString());
        t("null", () -> MethodType.methodType(null));
        t("null", () -> MethodType.methodType(int.class, (Class<?>) null));
        t("null", () -> MethodType.methodType(int.class, (Class<?>[]) null));
        t("null", () -> MethodType.methodType(int.class, (List<Class<?>>) null));
        t("null", () -> MethodType.methodType(int.class, int.class, (Class<?>) null));
        t("null", () -> MethodType.methodType(int.class, int.class, (Class<?>[]) null));
        t("null", () -> MethodType.methodType(int.class, (MethodType) null));
        t("void", () -> MethodType.methodType(int.class, void.class));
        t("void", () -> MethodType.methodType(int.class, int.class, void.class));
        t("void", () -> MethodType.methodType(int.class, new Class<?>[] {void.class}));
        t("mt", () -> MethodType.methodType(char.class, m));
        t("gen", () -> MethodType.genericMethodType(3));
        t("gen", () -> MethodType.genericMethodType(0));
        t("gen", () -> MethodType.genericMethodType(2, true));
        t("gen", () -> MethodType.genericMethodType(-1));
        t("gen", () -> MethodType.genericMethodType(255).parameterCount());
        t("gen", () -> MethodType.genericMethodType(256));
        t("gen", () -> MethodType.genericMethodType(255, true));
        t("gen", () -> MethodType.genericMethodType(254, true).parameterCount());
        t("gen", () -> MethodType.genericMethodType(0, true));
        t("change", () -> m.changeParameterType(1, char.class));
        t("change", () -> m.changeParameterType(1, long.class) == m);
        t("change", () -> m.changeParameterType(3, int.class));
        t("change", () -> m.changeParameterType(-1, int.class));
        t("change", () -> m.changeParameterType(0, null));
        t("change", () -> m.changeParameterType(0, void.class));
        t("change", () -> m.changeParameterType(5, null));
        t("insert", () -> m.insertParameterTypes(1, byte.class, short.class));
        t("insert", () -> m.insertParameterTypes(3, byte.class));
        t("insert", () -> m.insertParameterTypes(4, byte.class));
        t("insert", () -> m.insertParameterTypes(-1, byte.class));
        t("insert", () -> m.insertParameterTypes(4) == m);
        t("insert", () -> m.insertParameterTypes(0) == m);
        t("insert", () -> m.insertParameterTypes(0, (Class<?>) null));
        t("insert", () -> m.insertParameterTypes(0, void.class));
        t("insert", () -> m.insertParameterTypes(0, (Class<?>[]) null));
        t("insert", () -> m.insertParameterTypes(0, List.of(I.class)));
        t("insert", () -> m.insertParameterTypes(0, (List<Class<?>>) null));
        t("insert", () -> m.insertParameterTypes(0, Collections.nCopies(252, int.class)));
        t("insert", () -> m.insertParameterTypes(0, Collections.nCopies(251, int.class)).parameterCount());
        t("append", () -> m.appendParameterTypes(int.class));
        t("append", () -> m.appendParameterTypes(List.of(int.class)));
        t("append", () -> m.appendParameterTypes() == m);
        t("append", () -> m.appendParameterTypes(void.class));
        t("append", () -> m.appendParameterTypes((Class<?>) null));
        for (int i = -1; i < 5; i++) for (int j = -1; j < 5; j++) {
            int x = i, y = j;
            t("drop" + i + "," + j, () -> m.dropParameterTypes(x, y));
        }
        t("drop", () -> m.dropParameterTypes(1, 1) == m);
        t("ret", () -> m.changeReturnType(Object.class));
        t("ret", () -> m.changeReturnType(int.class) == m);
        t("ret", () -> m.changeReturnType(null));
        t("ret", () -> m.changeReturnType(void.class));
        t("prim", () -> m.hasPrimitives() + " " + v.hasPrimitives() + " " + MethodType.genericMethodType(1).hasPrimitives() + " "
                + MethodType.methodType(String.class, int.class).hasPrimitives());
        t("wraps", () -> m.hasWrappers() + " " + v.hasWrappers() + " " + MethodType.methodType(Void.class).hasWrappers() + " "
                + MethodType.methodType(String.class, Long.class).hasWrappers());
        t("erase", () -> m.erase());
        t("erase", () -> v.erase());
        t("erase", () -> MethodType.methodType(String.class, int[].class, I.class, boolean.class).erase());
        t("generic", () -> m.generic());
        t("generic", () -> v.generic());
        t("wrap", () -> m.wrap());
        t("wrap", () -> v.wrap());
        t("unwrap", () -> m.unwrap());
        t("unwrap", () -> MethodType.methodType(Void.class, Character.class, String.class).unwrap());
        t("same", () -> MethodType.genericMethodType(1).wrap() == MethodType.genericMethodType(1).erase());
        t("param", () -> m.parameterType(2));
        t("param", () -> m.parameterType(3));
        t("param", () -> m.parameterType(-1));
        t("param", () -> v.parameterType(0));
        t("count", () -> m.parameterCount());
        t("list", () -> m.parameterList());
        t("list", () -> m.parameterList().set(0, null));
        t("list", () -> m.parameterList().contains(null));
        t("list", () -> v.parameterList());
        t("last", () -> m.lastParameterType() + " " + v.lastParameterType());
        t("array", () -> m.parameterArray());
        t("array", () -> {
            m.parameterArray()[0] = null;
            return m.parameterArray();
        });
        t("rt", () -> m.returnType());
        t("eq", () -> m.equals(null) + " " + m.equals("x") + " " + m.equals(v) + " " + m.equals(m) + (m.hashCode() == MethodType.methodType(int.class,
                String.class, long.class, Integer.class).hashCode()));
        ClassLoader l = Main.class.getClassLoader();
        for (String s : new String[] {"()V", "(I)I", "(Ljava/lang/String;[[JLjava/util/Map$Entry;)[Ljava/lang/Object;", "", "I", "(", "()", "(V)V", "(I)", "(I)VV",
                "(Ljava/lang/String)V", "(Ljava.lang.String;)V", "([V)V", "(L;)V", "()[V", "(Q)V", "(I", "(I)I ", "(Lno/Such;)V", "()Lno/Such;"}) t("from " + s,
                        () -> MethodType.fromMethodDescriptorString(s, l));
        t("from", () -> MethodType.fromMethodDescriptorString(null, l));
        t("from", () -> MethodType.fromMethodDescriptorString("(Ljava/lang/String;)V", null));
        t("big", () -> MethodType.methodType(int.class, Collections.nCopies(128, long.class)));
        t("big", () -> MethodType.methodType(int.class, Collections.nCopies(127, long.class)).parameterCount());
        t("big", () -> MethodType.methodType(int.class, new Class<?>[300]));
        TypeDescriptor.OfMethod<Class<?>, MethodType> d = m;
        t("td", () -> d.parameterType(0) + " " + d.returnType() + " " + d.parameterList() + d.changeReturnType(char.class) + d.changeParameterType(0, char.class)
                + d.dropParameterTypes(0, 1) + d.insertParameterTypes(0, char.class) + d.parameterArray().length + d.descriptorString());
        t("tf", () -> int[].class.descriptorString() + ((TypeDescriptor.OfField<Class<?>>) int.class).arrayType() + I.class.descriptorString());
        t("toString", () -> MethodType.methodType(Main.class, I[].class, void.class.arrayType()));
    }

    private static void stored() throws Exception {
        MethodType m = MethodType.methodType(int.class, String.class, long.class, int[].class);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ObjectOutputStream s = new ObjectOutputStream(o);
        s.writeObject(m);
        s.writeObject(List.of(m, MethodType.methodType(void.class)));
        s.close();
        System.out.println(HexFormat.of().formatHex(o.toByteArray()));
        ObjectInputStream i = new ObjectInputStream(new ByteArrayInputStream(o.toByteArray()));
        Object x = i.readObject();
        System.out.println(x + " " + (x == m) + " " + i.readObject());
    }

    private static void constants() {
        TypeDescriptor.OfField<?> f = String.class;
        System.out.println(f.arrayType() + " " + f.arrayType().componentType() + f.isArray() + f.isPrimitive() + f.descriptorString());
        Object[] all = {
            "x", 1, 2L, 3f, 4.0, true, 'c', (byte) 1, (short) 2, E.A, E.B, String.class, new int[1], new Object(), List.of(), MethodType.methodType(void.class)
        };
        for (Object o : all) System.out.println(o.getClass().getName() + " " + (o instanceof Constable));
        for (Object o : new Object[] {"x", 1, 2L, 3f, 4.0}) System.out.println(((Constable) o).describeConstable());
        for (Class<?> c : new Class<?>[] {Boolean.class, Byte.class, Character.class, Short.class, Enum.class, Class.class,
                MethodType.class}) System.out.println(c + " " + Arrays.toString(c.getInterfaces()));
        System.out.println("q".describeConstable().get() + Integer.valueOf(4).describeConstable());
    }

    public static void main(String[] args) throws Exception {
        types();
        stored();
        constants();
    }
}
