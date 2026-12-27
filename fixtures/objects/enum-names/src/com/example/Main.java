package com.example;

/** Enum.valueOf, getDeclaringClass and getEnumConstants. */
public final class Main {
    enum Color {
        RED, GREEN {
            @Override
            int weight() {
                return 2;
            }
        }, BLUE;

        static {
            System.out.println("Color is initialized");
        }

        int weight() {
            return 1;
        }
    }

    enum Empty {
    }

    /** Asks for a constant before there are any. */
    enum Early {
        FIRST;

        Early() {
            try {
                System.out.println(Early.valueOf("FIRST"));
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    enum Broken {
        ONE;

        static {
            if (ONE != null) {
                throw new IllegalStateException("broken");
            }
        }
    }

    private Main() {
    }

    static <T extends Enum<T>> void find(Class<T> type, String name) {
        try {
            T constant = Enum.valueOf(type, name);
            System.out.println(constant + " " + constant.ordinal() + " " + constant.getDeclaringClass());
        } catch (RuntimeException | LinkageError e) {
            System.out.println(e);
        }
    }

    static void all(Class<?> type) {
        Object[] constants = type.getEnumConstants();
        if (constants == null) {
            System.out.println(type + " has none");
            return;
        }
        System.out.print(type.getSimpleName() + " " + constants.length + ":");
        for (Object constant : constants) {
            System.out.print(" " + constant);
        }
        System.out.println();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        Class<Color> type = Color.class;
        System.out.println("before");
        find(type, "GREEN");
        for (String name : new String[] {"RED", "BLUE", "red", "", "GREEN ", null}) {
            find(type, name);
        }
        find(null, "RED");
        find((Class) String.class, "RED");
        find((Class) Color.GREEN.getClass(), "RED");
        find((Class) int.class, "RED");
        find((Class) Color[].class, null);
        find(Empty.class, "RED");
        find(Early.class, "FIRST");
        find(Broken.class, "ONE");
        find(Broken.class, "ONE");
        System.out.println(Color.valueOf("BLUE").weight() + Color.valueOf("GREEN").weight());
        try {
            Color.valueOf("PINK");
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }

        all(Color.class);
        all(Color.GREEN.getClass());
        all(Empty.class);
        all(Early.class);
        all(Main.class);
        all(int.class);
        all(Color[].class);
        Color[] mine = Color.class.getEnumConstants();
        mine[0] = null;
        System.out.println(Color.class.getEnumConstants()[0] + " " + Color.values()[0]);
        System.out.println(Color.GREEN.getDeclaringClass() == Color.RED.getClass());
        System.out.println(Color.GREEN.getClass() == Color.RED.getClass());
    }
}
