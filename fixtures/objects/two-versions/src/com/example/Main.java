package com.example;

/** Calls that can find two methods, which are written out at the call. */
public class Main {
    interface Part {
        int weight();

        long big(long a, int b);

        double exact(double x);

        String name();

        void mark(StringBuilder to);

        default Part self() {
            return this;
        }
    }

    record Bolt(int size) implements Part {
        public int weight() {
            return size;
        }

        public long big(long a, int b) {
            return a * b + size;
        }

        public double exact(double x) {
            return x / size;
        }

        public String name() {
            return "bolt" + size;
        }

        public void mark(StringBuilder to) {
            to.append('b');
        }
    }

    static class Box implements Part {
        final Part[] inside;

        Box(Part... inside) {
            this.inside = inside;
        }

        public int weight() {
            int all = 1;
            for (Part part : inside) all += part.weight();
            return all;
        }

        public long big(long a, int b) {
            long all = 0;
            for (Part part : inside) all ^= part.big(a, b);
            return all;
        }

        public double exact(double x) {
            for (Part part : inside) x = part.exact(x);
            return x;
        }

        public String name() {
            StringBuilder all = new StringBuilder("box(");
            for (Part part : inside) all.append(part.name()).append(' ');
            return all.append(')').toString();
        }

        public void mark(StringBuilder to) {
            to.append('[');
            for (Part part : inside) part.mark(to);
            to.append(']');
        }

        @Override
        public Part self() {
            return inside[0].self();
        }
    }

    /** Runs the methods of `Box` in the same way, so it is no third version. */
    static class Crate extends Box {
        Crate(Part... inside) {
            super(inside);
        }
    }

    static void fails(Part part) {
        try {
            System.out.println(part.weight() + " " + part.self().name());
        } catch (RuntimeException e) {
            System.out.println(e);
            for (StackTraceElement at : e.getStackTrace()) System.out.println("  " + at);
        }
    }

    abstract static class Root {
        abstract Object value();

        static Root of(boolean text) {
            return text ? new Root() {
                Object value() {
                    return "text";
                }
            } : new Root() {
                Object value() {
                    return 7;
                }
            };
        }
    }

    public static void main(String[] args) {
        Part[] parts = {new Bolt(3), new Box(new Bolt(4), new Crate(new Bolt(5), new Bolt(6))), new Crate()};
        for (Part part : parts) {
            StringBuilder marks = new StringBuilder();
            part.mark(marks);
            System.out.println(part.weight() + " " + part.big(1L << 40, 3) + " " + part.exact(1) + " " + part.name() + " " + marks);
        }
        fails(parts[0]);
        fails(parts[1]);
        fails(new Bolt(0));
        fails(parts[2]);
        fails(new Box(new Bolt(1), null));
        fails(null);
        for (int i = 0; i < 4; i++) System.out.println(Root.of(i % 2 == 0).value());
    }
}
