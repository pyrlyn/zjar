package com.example;

/** `checkcast` and `instanceof` of classes, interfaces and arrays. */
public final class Main {
    interface Named {
        int name();
    }

    interface Special extends Named {
    }

    /** Nothing implements it. */
    interface Unused {
    }

    static class Base implements Named {
        final int value;

        Base(int value) {
            this.value = value;
        }

        @Override
        public int name() {
            return value;
        }
    }

    static class Derived extends Base implements Special {
        final int[] more = {7, 8};

        Derived(int value) {
            super(value);
        }
    }

    static final class Leaf extends Derived {
        Leaf() {
            super(30);
        }
    }

    // Enough classes for a set of more than one byte.
    static class C1 {
    }

    static class C2 extends C1 {
    }

    static class C3 extends C2 {
    }

    static class C4 extends C1 implements Named {
        @Override
        public int name() {
            return 44;
        }
    }

    static class C5 {
    }

    static final class C6 extends C5 implements Special {
        @Override
        public int name() {
            return 66;
        }
    }

    /** The program makes no object of it. */
    static final class Never extends C5 {
    }

    static Object pick(int i) {
        switch (i) {
            case 0:
                return new Base(10);
            case 1:
                return new Derived(20);
            case 2:
                return new Leaf();
            case 3:
                return new C1();
            case 4:
                return new C2();
            case 5:
                return new C3();
            case 6:
                return new C4();
            case 7:
                return new C5();
            case 8:
                return new C6();
            case 9:
                return new int[] {1, 2, 3};
            case 10:
                return new int[4][5];
            case 11:
                return new boolean[1];
            case 12:
                return new Object();
            default:
                return null;
        }
    }

    static int add(int bits, boolean bit) {
        return bits * 2 + (bit ? 1 : 0);
    }

    static int classes(Object o) {
        int bits = 0;
        bits = add(bits, o instanceof Base);
        bits = add(bits, o instanceof Derived);
        bits = add(bits, o instanceof Leaf);
        bits = add(bits, o instanceof C1);
        bits = add(bits, o instanceof C2);
        bits = add(bits, o instanceof C3);
        bits = add(bits, o instanceof C5);
        bits = add(bits, o instanceof C6);
        bits = add(bits, o instanceof Never);
        return bits;
    }

    static int others(Object o) {
        int bits = 0;
        bits = add(bits, o instanceof Named);
        bits = add(bits, o instanceof Special);
        bits = add(bits, o instanceof Unused);
        bits = add(bits, o instanceof int[]);
        bits = add(bits, o instanceof int[][]);
        bits = add(bits, o instanceof byte[]);
        bits = add(bits, o instanceof Object);
        return bits;
    }

    static int use(Object o) {
        if (o instanceof Derived derived) {
            return derived.value + derived.more[1];
        }
        if (o instanceof Named) {
            return ((Named) o).name();
        }
        if (o instanceof int[]) {
            int[] array = (int[]) o;
            return array[2] + array.length;
        }
        if (o instanceof int[][] rows) {
            return rows[1].length;
        }
        return -1;
    }

    static Base cast(Object o) {
        return (Base) o;
    }

    static int[] ints(Object o) {
        return (int[]) o;
    }

    static int narrow(Named named) {
        return ((Base) named).value;
    }

    public static void main(String[] args) {
        for (int i = 0; i < 14; i++) {
            System.out.println(classes(pick(i)));
            System.out.println(others(pick(i)));
            System.out.println(use(pick(i)));
            // Only the stack holds the object.
            System.out.println(add(1, pick(i) instanceof Special));
        }
        System.out.println(cast(pick(2)).value);
        System.out.println(ints(pick(9))[1]);
        System.out.println(narrow(new Leaf()));
        // Null passes every cast.
        System.out.println(cast(null) == null ? 1 : 0);
        System.out.println(ints(null) == null ? 1 : 0);
        System.out.println((Never) pick(13) == null ? 1 : 0);
        // The object of the cast lives as long as the last reference to it.
        Object kept = pick(1);
        int[] more = ((Derived) kept).more;
        kept = null;
        System.out.println(more[0]);
    }
}
