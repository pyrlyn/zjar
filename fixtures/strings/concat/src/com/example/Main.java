package com.example;

public class Main {
    // javac passes a constant with these two characters in another way.
    static final String CONTROL = "\1\2x";
    static final int FIVE = 5;
    static String none;
    static String kept = "kept";
    static int calls;

    static String two(String a, String b) {
        return a + b;
    }

    static String all(String s, byte b, short h, char c, int i, long l, float f, double d, boolean z) {
        return s + b + h + c + i + l + f + d + z;
    }

    static String wide(long a, double b, String s, long c) {
        return "<" + a + "|" + b + "|" + s + "|" + c + ">";
    }

    static String controls(String s, int i) {
        return CONTROL + s + CONTROL + i + "\1" + s + "\2";
    }

    static String fold(String s) {
        return "a" + FIVE + "\u0416" + s + null + 'c' + 1.5f + "" + -0.0;
    }

    static int next(int i) {
        calls = calls * 10 + i;
        return i;
    }

    static String order() {
        return "" + next(1) + next(2) + calls + next(3) + calls;
    }

    static String lines(int n) {
        String text = "";
        for (int i = 0; i < n; i++) {
            text += i;
            text += i % 2 == 0 ? ',' : ' ';
        }
        return text;
    }

    static String fail(String s, int divisor) {
        return s + "!" + s.concat("?") + 1 / divisor;
    }

    static void print(boolean b) {
        System.out.println(b ? 1 : 0);
    }

    /** The text goes to a variable of another type, and `javac` says so in the call. */
    static void above() {
        Object object = 1;
        CharSequence chars = "c";
        Comparable<String> comparable = "k";
        java.io.Serializable serializable = 5L;
        Object[] array = {null, 'x'};
        object += "s";
        chars += "d" + FIVE;
        comparable += "l";
        serializable += "m";
        array[0] += "y";
        array[1] += "z";
        System.out.println(object + " " + chars + " " + comparable + " " + serializable + " " + array[0] + " " + array[1]);
        System.out.println(((String) object).length() + chars.length());
        try {
            Object[] numbers = new Integer[1];
            numbers[0] += "v";
        } catch (ArrayStoreException e) {
            System.out.println(e.getMessage());
        }
    }

    public static void main(String[] args) {
        above();
        String[] strings = {null, "", "a", "\0", "\u00e9", "\u0416", "\ud83d", "\ude00", "long enough to be a string of its own"};
        for (String a : strings) {
            for (String b : strings) {
                String both = two(a, b);
                System.out.println(both);
                System.out.println(both.length());
                System.out.println(both.hashCode());
                // Always a new string.
                print(both == a);
                print(both == b);
            }
            System.out.println(controls(a, 7));
            System.out.println(fold(a));
        }
        System.out.println(all("s", (byte) -3, (short) -300, 'c', Integer.MIN_VALUE, Long.MIN_VALUE, 1e10f, 1e-5, true));
        System.out.println(all(null, Byte.MAX_VALUE, Short.MAX_VALUE, '\uffff', 0, 0, Float.NaN, -1.0 / 0, false));
        System.out.println(all("", (byte) 200, (short) 40000, '\ud83d', 1, -1, Float.MIN_VALUE, Double.MIN_VALUE, false));
        System.out.println(wide(Long.MAX_VALUE, Double.MAX_VALUE, "x", -5));
        System.out.println(order());
        String text = lines(40);
        System.out.println(text);
        System.out.println(text.length());
        none += none;
        System.out.println(none);
        kept += 1;
        kept += 'c';
        kept += kept;
        System.out.println(kept);
        String[] cells = {"cell"};
        int at = 0;
        cells[at++] += at;
        System.out.println(cells[0] + at);
        print(("a" + 1).equals("a1"));
        print("a" + FIVE == "a5");
        // The message names what was on the stack below the operands.
        String[] absent = {null};
        try {
            System.out.println(absent[0].concat("a" + Long.MAX_VALUE + args.length + 1.5));
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            long wide = args.length;
            System.out.println(absent[0].concat(wide + "b" + wide));
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        for (int divisor = 1; divisor >= 0; divisor--) {
            try {
                System.out.println(fail(two("made", "here"), divisor));
            } catch (ArithmeticException e) {
                System.out.println("caught " + e.getMessage());
            }
        }
    }
}
