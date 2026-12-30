package com.example;

import java.io.IOException;
import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Main {
    interface Shape {
        int SIDES = 4;

        double area();

        default String text() {
            return "shape of " + area();
        }

        static Shape unit() {
            return () -> 1;
        }
    }

    interface Named extends Shape {
        String LABEL = "label";

        String name();
    }

    abstract static class Base implements Named {
        public int id = 7;
        protected long serial;
        static int made;

        protected Base() {
            made++;
        }

        public String name() {
            return "base";
        }

        protected abstract Object self();

        public void change(int by) {
            id += by;
        }
    }

    static final class Square extends Base {
        private final double side;
        public String note;
        private static String last = "none";
        transient volatile boolean flag;
        byte b = 1;
        short s = 2;
        char c = 'c';
        float f = 1.5f;
        public static final int LIMIT = 10;
        int[] numbers = {1, 2};

        public Square() {
            this(1);
        }

        private Square(double side) {
            this.side = side;
        }

        public Square(String side, int... more) throws IOException {
            this(Double.parseDouble(side) + more.length);
            if (this.side < 0) throw new IOException("negative " + side);
        }

        public double area() {
            return side * side;
        }

        @Override
        public Square self() {
            return this;
        }

        private static String join(String a, Object b, long c) {
            return last = a + b + c;
        }

        public void fail(String why) throws IOException, IllegalStateException {
            if (why == null) throw new IllegalStateException("no reason");
            throw new IOException(why);
        }

        synchronized boolean all(boolean z, byte b, char c, short s, int i, long l, float f, double d) {
            note = z + " " + b + " " + c + " " + s + " " + i + " " + l + " " + f + " " + d;
            return !z;
        }

        @Override
        public String toString() {
            return "Square " + side;
        }
    }

    record Point(int x, List<String> tags) {
        Point {
            if (x < 0) throw new IllegalArgumentException("x");
        }
    }

    enum Color {
        RED, GREEN {
            @Override
            int code() {
                return 2;
            }
        };

        int code() {
            return 1;
        }
    }

    interface Call {
        Object run() throws Exception;
    }

    static void show(String what, Call call) {
        try {
            Object result = call.run();
            System.out.println(what + ": " + (result instanceof Object[] all ? Arrays.toString(all) : result));
        } catch (InvocationTargetException e) {
            System.out.println(what + ": target " + e.getCause() + " " + e.getMessage());
        } catch (Throwable e) {
            System.out.println(what + ": " + e + (e.getCause() == null ? "" : " from " + e.getCause()));
        }
    }

    static String[] sorted(Object[] members) {
        String[] texts = new String[members.length];
        for (int i = 0; i < texts.length; i++) texts[i] = members[i].toString();
        Arrays.sort(texts);
        return texts;
    }

    static void list(Class<?> of) {
        System.out.println("== " + of);
        for (Field f : of.getDeclaredFields()) System.out.println("  " + f + " | " + f.getName() + " " + f.getType() + " " + Modifier.toString(f.getModifiers()) + " " + f.isSynthetic() + f.isEnumConstant());
        for (String m : sorted(of.getDeclaredMethods())) System.out.println("  " + m);
        List<String> constructors = new ArrayList<>();
        for (Constructor<?> c : of.getDeclaredConstructors()) constructors.add("  " + c + " | " + c.getName() + " " + c.getParameterCount() + c.isVarArgs() + Arrays.toString(c.getExceptionTypes()));
        for (String c : sorted(constructors.toArray())) System.out.println(c);
        System.out.println(" public");
        for (String f : sorted(of.getFields())) System.out.println("  " + f);
        for (String m : sorted(of.getMethods())) System.out.println("  " + m);
        for (String c : sorted(of.getConstructors())) System.out.println("  " + c);
    }

    public static void main(String[] args) throws Exception {
        for (Class<?> of : new Class<?>[] {Shape.class, Named.class, Base.class, Square.class, Point.class, int.class, Square[].class}) list(of);
        System.out.println(Arrays.toString(sorted(Color.class.getDeclaredFields())));

        Class<?> square = Class.forName("com.example.Main$Square");
        Object one = square.getConstructor().newInstance();
        Object two = square.getConstructor(String.class, int[].class).newInstance("2", new int[] {1});
        System.out.println(one + " " + two + " " + square.getDeclaredConstructor(double.class).newInstance(5) + " " + Base.made);
        show("newInstance", square::newInstance);
        show("throws", () -> square.getConstructor(String.class, int[].class).newInstance("-9", new int[0]));
        show("abstract", () -> Base.class.getDeclaredConstructor().newInstance());
        show("abstract class", Base.class::newInstance);
        show("interface", Shape.class::newInstance);
        show("array", int[].class::newInstance);
        show("no such", () -> square.getConstructor(int.class, String.class));
        show("not public", () -> square.getConstructor(double.class));
        show("enum", () -> Color.class.getDeclaredConstructors()[0].newInstance("A", 1));
        show("record", () -> Point.class.getDeclaredConstructor(int.class, List.class).newInstance(3, new ArrayList<>(List.of("a"))));
        show("record fails", () -> Point.class.getDeclaredConstructor(int.class, List.class).newInstance(-3, null));
        show("count", () -> Point.class.getDeclaredConstructor(int.class, List.class).newInstance(3));
        show("type", () -> Point.class.getDeclaredConstructor(int.class, List.class).newInstance("3", null));
        show("null int", () -> Point.class.getDeclaredConstructor(int.class, List.class).newInstance(null, null));
        show("components", Point.class::getRecordComponents);
        for (RecordComponent c : Point.class.getRecordComponents()) System.out.println(c.getName() + " " + c.getType() + " " + c.getAccessor() + " " + c.getDeclaringRecord() + " " + c.getAccessor().invoke(new Point(4, List.of("t"))));

        Method area = square.getMethod("area");
        System.out.println(area.invoke(two) + " " + Shape.class.getMethod("area").invoke(two) + " " + Shape.class.getMethod("text").invoke(two));
        System.out.println(square.getMethod("self") + " " + square.getMethod("text") + " " + square.getMethod("hashCode"));
        System.out.println(square.getMethod("toString").invoke(two) + " " + Object.class.getMethod("toString").invoke(two));
        Method join = square.getDeclaredMethod("join", String.class, Object.class, long.class);
        System.out.println(join.invoke(null, "a", 'b', 3) + " " + join.invoke("ignored", "a", null, 'c') + " " + Square.last);
        Method all = square.getDeclaredMethod("all", boolean.class, byte.class, char.class, short.class, int.class, long.class, float.class, double.class);
        System.out.println(all.invoke(two, true, (byte) 1, '2', (short) 3, 4, 5L, 6f, 7d) + " " + ((Square) two).note);
        System.out.println(all.invoke(two, false, (byte) 1, '2', (byte) 3, 'd', 5, 6L, 7f) + " " + ((Square) two).note);
        show("narrow", () -> all.invoke(two, true, 1, '2', (short) 3, 4, 5L, 6f, 7d));
        show("null boolean", () -> all.invoke(two, null, (byte) 1, '2', (short) 3, 4, 5L, 6f, 7d));
        Method fail = square.getMethod("fail", String.class);
        show("fail", () -> fail.invoke(two, "why"));
        show("fail null", () -> fail.invoke(two, (Object) null));
        show("no object", () -> fail.invoke(null, "why"));
        show("wrong object", () -> fail.invoke("text", "why"));
        show("wrong count", () -> fail.invoke(two));
        show("wrong count 2", () -> fail.invoke(two, "a", "b"));
        show("null arguments", () -> fail.invoke(two, (Object[]) null));
        show("wrong type", () -> fail.invoke(two, 1));
        show("no arguments", () -> area.invoke(two, (Object[]) null));
        show("void", () -> square.getMethod("change", int.class).invoke(two, 5));
        show("no method", () -> square.getMethod("join", String.class, Object.class, long.class));
        show("no method 2", () -> square.getDeclaredMethod("area", int.class, String[].class));
        show("static of interface", () -> Named.class.getMethod("unit"));
        show("own static of interface", () -> Shape.class.getMethod("unit").getName());
        show("null name", () -> square.getMethod(null));
        System.out.println(Arrays.toString(fail.getExceptionTypes()) + fail.getReturnType() + Arrays.toString(fail.getParameterTypes()) + fail.getDeclaringClass() + fail.isBridge() + fail.isDefault() + Shape.class.getMethod("text").isDefault());
        System.out.println(fail.equals(square.getMethod("fail", String.class)) + " " + (fail == square.getMethod("fail", String.class)) + " " + fail.equals(area) + " " + (fail.hashCode() == square.getMethod("fail", String.class).hashCode()));
        System.out.println(fail.hashCode() + " " + square.getField("note").hashCode() + " " + square.getConstructor().hashCode());
        for (Parameter p : all.getParameters()) System.out.print(p + " " + p.getName() + p.isNamePresent() + p.getType() + p.getModifiers() + p.isVarArgs() + "; ");
        System.out.println(square.getConstructor(String.class, int[].class).getParameters()[1]);

        show("String", () -> String.class.getMethod("length").invoke("four"));
        show("substring", () -> String.class.getMethod("substring", int.class, int.class).invoke("four", 1, 3));
        show("parseInt", () -> Integer.class.getMethod("parseInt", String.class).invoke(null, "42"));
        show("parseInt fails", () -> Integer.class.getMethod("parseInt", String.class).invoke(null, "x"));
        Object names = Class.forName("java.util.ArrayList").getDeclaredConstructor().newInstance();
        List.class.getMethod("add", Object.class).invoke(names, "first");
        names.getClass().getMethod("add", Object.class).invoke(names, "second");
        System.out.println(names + " " + names.getClass().getMethod("size").invoke(names));

        Field note = square.getField("note");
        note.set(two, "written");
        System.out.println(note.get(two) + " " + square.getField("id").getInt(two) + " " + square.getField("id").getLong(two) + " " + square.getField("SIDES").get(null) + " " + square.getField("LABEL").get("x"));
        Field side = square.getDeclaredField("side");
        System.out.println(side.getDouble(two));
        show("final", () -> { side.set(two, 9d); return side.get(two); });
        side.setAccessible(true);
        show("final accessible", () -> { side.set(two, 9); return side.get(two); });
        show("static final", () -> { Field limit = square.getField("LIMIT"); limit.setAccessible(true); limit.setInt(null, 3); return limit.get(null); });
        show("static final get", () -> square.getField("LIMIT").getInt(null));
        for (String name : new String[] {"b", "s", "c", "f", "flag", "numbers", "last", "note"}) {
            Field field = square.getDeclaredField(name);
            System.out.println("-- " + field);
            show("get", () -> field.get(two) instanceof int[] all2 ? all2.length : field.get(two));
            show("getInt", () -> field.getInt(two));
            show("getChar", () -> field.getChar(two));
            show("getByte", () -> field.getByte(two));
            show("getShort", () -> field.getShort(two));
            show("getFloat", () -> field.getFloat(two));
            show("getBoolean", () -> field.getBoolean(two));
            show("setInt", () -> { field.setInt(two, 5); return field.get(two); });
            show("setChar", () -> { field.setChar(two, 'x'); return field.get(two); });
            show("setBoolean", () -> { field.setBoolean(two, true); return field.get(two); });
            show("setByte", () -> { field.setByte(two, (byte) 8); return field.get(two); });
            show("setDouble", () -> { field.setDouble(two, 8); return field.get(two); });
            show("set text", () -> { field.set(two, "text"); return field.get(two); });
            show("set null", () -> { field.set(two, null); return field.get(two); });
            show("set Integer", () -> { field.set(two, 12); return field.get(two); });
        }
        show("get of null", () -> note.get(null));
        show("get of other", () -> note.get("text"));
        show("set of other", () -> { note.set("text", "a"); return 0; });
        show("no field", () -> square.getField("side"));
        show("no declared field", () -> square.getDeclaredField("id"));
        show("inherited", () -> square.getField("id"));

        show("no class", () -> Class.forName("com.example.Missing"));
        show("simple name", () -> Class.forName("Main"));
        show("slashes", () -> Class.forName("com/example/Main"));
        show("primitive", () -> Class.forName("int"));
        show("array name", () -> Class.forName("[Lcom.example.Main$Square;"));
        show("array of int", () -> Class.forName("[[I"));
        show("loader", () -> Class.forName("com.example.Main$Color", true, Main.class.getClassLoader()));
        show("load", () -> Main.class.getClassLoader().loadClass("com.example.Main$Color"));
        show("load array", () -> Main.class.getClassLoader().loadClass("[I"));
        show("null", () -> Class.forName(null));
        AccessibleObject.setAccessible(new AccessibleObject[] {join, side}, true);
        System.out.println(join.isAccessible() + " " + side.canAccess(two) + " " + area.canAccess(two) + " " + join.trySetAccessible() + " " + ((Member) join).getName());
        show("canAccess static", () -> join.canAccess(two));
        show("canAccess of null", () -> area.canAccess(null));
    }
}
