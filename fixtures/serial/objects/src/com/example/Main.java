package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectInputStream;
import java.io.ObjectOutput;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.ObjectStreamField;
import java.io.Serializable;

/** The classes of a program in a stream: the bytes are those of Java. */
public class Main {
    static class Base {
        String made = "by the constructor";

        Base() {
            System.out.println("Base()");
        }
    }

    static class Point extends Base implements Serializable {
        private static final long serialVersionUID = 42;
        private int y = 2;
        int x = 1;
        final String name;
        transient String forgotten = "forgotten";
        long far = 1L << 40;
        double half = 0.5;
        float third = 1f / 3;
        boolean yes = true;
        byte small = -7;
        char letter = 'ж';
        short brief = -300;
        int[] numbers = {1, 2, 3};
        String[] words = {"a", null, "a"};
        Point next;

        Point(String name) {
            this.name = name;
            System.out.println("Point " + name);
        }

        public String toString() {
            return name + "(" + x + "," + y + ")" + forgotten + "," + made + "," + far + "," + half + "," + third + "," + yes + "," + small + "," + letter + "," + brief + "," + numbers.length + words[0] + words[1] + words[2] + (words[0] == words[2]) + "->" + next;
        }
    }

    /** Without a number of its version. */
    interface Shape {
        double area();
    }

    public static class Square implements Shape, Serializable {
        public static final int CORNERS = 4;
        static int made;
        protected double side;
        private transient int seen;
        volatile Object tag;

        static {
            made = 1;
        }

        public Square(double side, Object tag) {
            this.side = side;
            this.tag = tag;
        }

        public double area() {
            return side * side;
        }

        private int secret(int a, String[] b) {
            return seen;
        }

        protected static synchronized final void all(Square... of) {
        }
    }

    static class Named extends Square {
        String name;

        Named(String name) {
            super(3, 7);
            this.name = name;
        }
    }

    enum Color {
        RED, GREEN {
            int more() {
                return 2;
            }
        };

        int more() {
            return 1;
        }
    }

    record Pair(int first, String second, Color color) implements Serializable {
        Pair {
            System.out.println("Pair " + first + " " + second);
        }
    }

    public static class Outside implements Externalizable {
        int a;
        String b;

        public Outside() {
            System.out.println("Outside()");
        }

        public void writeExternal(ObjectOutput out) throws IOException {
            out.writeInt(a);
            out.writeObject(b);
            out.writeUTF("kept");
        }

        public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
            a = in.readInt();
            b = (String) in.readObject();
            System.out.println(in.readUTF());
        }
    }

    static class Own implements Serializable {
        private static final long serialVersionUID = 1;
        private int kept = 5;
        private transient int[] data = {9, 8, 7};

        private void writeObject(ObjectOutputStream out) throws IOException {
            out.defaultWriteObject();
            out.writeInt(data.length);
            for (int one : data) out.writeInt(one);
            out.writeObject("the end");
        }

        private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
            in.defaultReadObject();
            data = new int[in.readInt()];
            for (int i = 0; i < data.length; i++) data[i] = in.readInt();
            System.out.println(kept + " " + data[0] + " " + in.available() + " " + in.readObject());
        }
    }

    static class Fields implements Serializable {
        private static final long serialVersionUID = 1;
        private static final ObjectStreamField[] serialPersistentFields = {
            new ObjectStreamField("total", long.class), new ObjectStreamField("label", String.class), new ObjectStreamField("count", int.class),
        };
        private transient int a = 3;
        private String label = "label";

        private void writeObject(ObjectOutputStream out) throws IOException {
            ObjectOutputStream.PutField put = out.putFields();
            put.put("total", 10L * a);
            put.put("label", label + "!");
            out.writeFields();
        }

        private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
            ObjectInputStream.GetField get = in.readFields();
            a = (int) get.get("total", 0L) / 10;
            label = (String) get.get("label", "none");
            System.out.println(a + label + get.get("count", 77) + get.defaulted("count") + get.getObjectStreamClass());
            try {
                get.get("other", 1);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    static class Single implements Serializable {
        private static final long serialVersionUID = 1;
        static final Single ONLY = new Single();

        private Object readResolve() {
            return ONLY;
        }
    }

    static class Replaced implements Serializable {
        private static final long serialVersionUID = 1;

        private Object writeReplace() {
            return new Pair(1, "for another", Color.RED);
        }
    }

    static byte[] write(Object... all) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            for (Object one : all) out.writeObject(one);
        }
        byte[] made = bytes.toByteArray();
        StringBuilder text = new StringBuilder();
        for (byte b : made) text.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
        System.out.println(made.length + " " + text);
        return made;
    }

    static Object read(byte[] bytes) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return in.readObject();
        }
    }

    public static void main(String[] args) throws Exception {
        Point first = new Point("first");
        first.next = new Point("second");
        first.x = 100;
        Point back = (Point) read(write(first));
        System.out.println(back + " " + (back == first));

        System.out.println(ObjectStreamClass.lookup(Square.class) + " " + ObjectStreamClass.lookup(Shape.class));
        Square square = (Square) read(write(new Named("named")));
        System.out.println(square.area() + " " + square.tag + ((Named) square).name);

        System.out.println(read(write(Color.GREEN)) == Color.GREEN);
        System.out.println(read(write((Object) new Color[] {Color.RED, Color.GREEN, Color.RED})).getClass());
        System.out.println(read(write(new Pair(5, "five", Color.GREEN))));

        Outside outside = new Outside();
        outside.a = 11;
        outside.b = "eleven";
        outside = (Outside) read(write(outside));
        System.out.println(outside.a + outside.b);
        read(write(new Own()));
        read(write(new Fields()));
        System.out.println(read(write(Single.ONLY)) == Single.ONLY);
        System.out.println(read(write(new Replaced())));

        Object[] mixed = {1, 2L, 'c', 1.5, 2.5f, (byte) 3, (short) 4, true, "text", null, new int[][] {{1}, {2, 3}}, new long[] {1}, new char[] {'a'}, new boolean[] {true}, new Object[0], String.class, int.class, Point[].class};
        Object[] got = (Object[]) read(write((Object) mixed));
        for (Object one : got) System.out.println(one == null ? "null" : one.getClass().getName() + " " + (one.getClass().isArray() ? "" : one));
        System.out.println(((int[][]) got[10])[1][1]);
        write("a", "a", 7, null, 7);
    }
}
