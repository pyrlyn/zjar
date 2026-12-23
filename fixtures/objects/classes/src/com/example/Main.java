package com.example;

/** Objects of java.lang.Class: names, kinds, instances and identity. */
public final class Main {
    enum Color {
        RED, GREEN {
            @Override
            int weight() {
                return 2;
            }
        };

        int weight() {
            return 1;
        }
    }

    interface Shape {
    }

    @interface Mark {
    }

    static class Outer implements Shape {
        class Deep {
        }
    }

    static final class Under extends Outer {
    }

    /** Loading a class for its object does not initialize it. */
    static class Loud {
        static {
            System.out.println("Loud is initialized");
        }

        static int value = 3;
    }

    private Main() {
    }

    static void describe(Class<?> c) {
        System.out.println(c + " | " + c.getName() + " | " + c.getSimpleName() + " | " + c.getTypeName() + " | "
                + c.getCanonicalName() + " | " + c.getPackageName());
        System.out.println("  " + c.getSuperclass() + ", " + c.getComponentType() + ", " + c.componentType() + ":"
                + (c.isInterface() ? " interface" : "") + (c.isArray() ? " array" : "")
                + (c.isPrimitive() ? " primitive" : "") + (c.isEnum() ? " enum" : "")
                + (c.isAnnotation() ? " annotation" : "") + (c.isSynthetic() ? " synthetic" : "")
                + (c.isMemberClass() ? " member" : "") + (c.isLocalClass() ? " local" : "")
                + (c.isAnonymousClass() ? " anonymous" : ""));
    }

    static void instances(Class<?> c, Object[] objects) {
        StringBuilder text = new StringBuilder(c.getName()).append(':');
        for (Object o : objects) {
            text.append(c.isInstance(o) ? " yes" : " no");
        }
        System.out.println(text);
    }

    static void same(Object left, Object right) {
        System.out.println(left.getClass().getName() + (left.getClass() == right.getClass() ? " == " : " != ")
                + right.getClass().getName());
    }

    static <T> void cast(Class<T> type, Object any) {
        try {
            System.out.println(type.cast(any));
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    static void ask(Object any) {
        try {
            System.out.println(any.getClass().getSuperclass().getName());
        } catch (NullPointerException e) {
            System.out.println("a null");
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        class Local {
            class Member {
            }
        }
        Object anonymous = new Object() {
        };
        Class<?>[] classes = {
            Main.class, Object.class, String.class, Color.class, Color.RED.getClass(), Color.GREEN.getClass(),
            Shape.class, Mark.class, Outer.class, Outer.Deep.class, Under.class, Local.class, Local.Member.class,
            anonymous.getClass(), Loud.class, Comparable.class, Integer.class, Class.class, Comparable.class,
            boolean.class, byte.class, short.class, char.class, int.class, long.class, float.class, double.class,
            void.class, int[].class, boolean[][].class, String[].class, Outer.Deep[][].class, Local[].class,
            Shape[].class, anonymous.getClass(), new int[0].getClass(), new Outer[0][0].getClass(), args.getClass(),
            System.out.getClass(), new StringBuilder().getClass(), new IllegalStateException().getClass(), "".getClass().getClass(),
        };
        for (Class<?> c : classes) {
            describe(c);
        }
        System.out.println(Loud.value);

        Object[] objects = {
            null, "text", 1, new Outer(), new Under(), Color.RED, Color.GREEN, new int[1], new String[1],
            new Under[1], new int[1][1], Main.class, anonymous,
        };
        for (Class<?> c : new Class<?>[] {
            Object.class, String.class, Integer.class, int.class, Outer.class, Under.class, Shape.class, Color.class,
            Color.GREEN.getClass(), Comparable.class, int[].class, Object[].class, Shape[].class, Outer[].class,
            Class.class, void.class, CharSequence.class, Number.class,
        }) {
            instances(c, objects);
        }

        same("a", "b");
        same(1, 2L);
        same(new Outer(), new Under());
        same(new int[1], new int[2]);
        same(new int[1], new long[1]);
        same(new String[1], args);
        System.out.println(int.class == Integer.class);
        System.out.println(int.class == new int[0].getClass().getComponentType());
        System.out.println(int[].class.equals(new int[3].getClass()));
        System.out.println(Main.class.hashCode() == Main.class.hashCode());
        System.out.println(Main.class.toString().equals("class " + Main.class.getName()));
        Object any = Main.class;
        System.out.println(any instanceof Class<?> ? "a class" : "no class");
        System.out.println(any.getClass() == Class.class);

        cast(String.class, "kept");
        cast(String.class, null);
        cast(String.class, 4);
        cast(Shape.class, Color.RED);
        cast(Color.class, Color.GREEN);
        cast(int.class, 3);
        cast(int.class, null);
        cast(String[].class, new int[0]);
        ask(1);
        ask(new int[0]);
        ask(null);
        ask(new Object());
        ask(new StringBuilder());
        ask(System.err);

        // Assertions are off without `-ea`.
        int n = 0;
        assert ++n > 5 : "never";
        System.out.println(n);
        synchronized (Main.class) {
            synchronized (int[].class) {
                System.out.println("locked");
            }
        }
    }
}
