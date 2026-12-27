package com.example;

public final class Main {
    enum Color {
        RED,
        GREEN {
            @Override
            int value() {
                return 5;
            }
        },
        BLUE;

        int value() {
            return 1;
        }
    }

    enum Empty {}

    interface Code {
        int code();
    }

    enum Operation implements Code {
        ADD("+", 3) {
            @Override
            int apply(int a, int b) {
                return a + b;
            }
        },
        SUBTRACT("-", 4) {
            @Override
            int apply(int a, int b) {
                return a - b;
            }
        };

        static int made;
        static final Operation FIRST = ADD;

        final String sign;
        private final int code;

        Operation(String sign, int code) {
            this.sign = sign;
            this.code = code;
        }

        abstract int apply(int a, int b);

        @Override
        public int code() {
            return code;
        }

        @Override
        public String toString() {
            return "[" + sign + "]";
        }

        static {
            for (Operation operation : values()) made += operation.code;
        }
    }

    static int inSwitch(Color color) {
        switch (color) {
            case RED:
                return 10;
            case BLUE:
                return 20;
            default:
                return 30;
        }
    }

    static String inExpression(Operation operation) {
        return switch (operation) {
            case ADD -> "plus";
            case SUBTRACT -> "minus";
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void compare(Object a, Object b) {
        try {
            System.out.println(((Comparable) a).compareTo(b));
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void compareEnums(Enum a, Enum b) {
        try {
            System.out.println(a.compareTo(b));
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    static Color none;

    public static void main(String[] args) {
        for (Color color : Color.values()) {
            System.out.println(color + " " + color.name() + " " + color.ordinal() + " " + color.value() + " " + inSwitch(color));
        }
        for (Operation operation : Operation.values()) {
            System.out.println(operation + " " + operation.name() + " " + operation.code() + " " + operation.apply(7, 2) + " " + inExpression(operation));
        }
        System.out.println(Operation.made + " " + Operation.FIRST + " " + Empty.values().length);
        // Each call copies the array.
        Color[] values = Color.values();
        values[0] = null;
        System.out.println(Color.values()[0] + " " + (Color.values() == Color.values()));

        compare(Color.RED, Color.BLUE);
        compare(Color.GREEN, Color.RED);
        compare(Color.GREEN, Color.GREEN);
        compare(Color.RED, Operation.ADD);
        compare(Color.RED, "text");
        compare(Color.RED, null);
        compareEnums(Color.GREEN, Color.BLUE);
        compareEnums(Operation.ADD, Operation.SUBTRACT);
        compareEnums(Color.RED, Operation.ADD);
        compareEnums(Color.RED, null);
        compareEnums(null, Color.RED);

        Object object = Color.GREEN;
        System.out.println((object instanceof Color) + " " + (object instanceof Enum) + " " + (object instanceof Comparable) + " " + (object instanceof Code));
        System.out.println(object.equals(Color.GREEN) + " " + object.equals("GREEN") + " " + object.equals(null) + " " + (object.hashCode() == Color.GREEN.hashCode()));
        System.out.println(((Enum<?>) object).name() + ((Code) Operation.ADD).code());
        for (int i = 0; i < 3; i++) {
            try {
                if (i == 0) inSwitch(none);
                if (i == 1) none.name();
                if (i == 2) System.out.println(none.toString());
            } catch (NullPointerException e) {
                System.out.println(e.getMessage());
            }
        }
        try {
            throw new NoSuchFieldError("GRAY");
        } catch (IncompatibleClassChangeError e) {
            System.out.println(e);
        }
    }
}
