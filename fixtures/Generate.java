import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;

/** Generates standalone Java 17 sources. Only the generator uses Random. */
public final class Generate {
    public static void main(String[] args) throws Exception {
        Random random = new Random(Long.decode(args[1]));
        int extra = Integer.parseInt(args[2]);
        for (String type : new String[]{"int", "long"}) {
            for (String shape : new String[]{"dense", "sparse"}) {
                Path dir = Path.of(args[0], type + "-" + shape, "src/com/example");
                Files.createDirectories(dir);
                Files.writeString(dir.resolve("Main.java"), program(random, type, shape, extra));
            }
        }
    }

    // One printed result per helper. Keep the operation before any control flow
    // so checking the bytecode up to its first branch proves it is executed.
    private static class Probes {
        final String type;
        final StringBuilder methods = new StringBuilder();
        final StringBuilder prints = new StringBuilder();

        void add(String opcode, String result, String expression) {
            add(opcode, result, expression, "y");
        }

        // `divisor` is the expression the driver passes for y.
        void add(String opcode, String result, String expression, String divisor) {
            methods.append("    static " + result + " op_" + opcode + "(" + type + " x, "
                    + type + " y, int n) { return " + expression + "; }\n");
            prints.append("        System.out.println(op_" + opcode + "(x, " + divisor + ", n));\n");
        }

        Probes(String type) {
            this.type = type;
            String prefix = type.substring(0, 1);
            add(prefix + "add", type, "x + y");
            add(prefix + "sub", type, "x - y");
            add(prefix + "mul", type, "x * y");
            // The driver must not branch, so it turns a zero y into 1 with
            // arithmetic: (y | -y) >>> (width - 1) is 1 exactly when y != 0.
            // Every other divisor, MIN_VALUE / -1 included, reaches the probe
            // unchanged. fixtures/throws/ covers zero divisors.
            String nonzero = "y + (((y | -y) >>> " + (type.equals("long") ? 63 : 31) + ") ^ 1)";
            add(prefix + "div", type, "x / y", nonzero);
            add(prefix + "rem", type, "x % y", nonzero);
            add(prefix + "neg", type, "-x");
            add(prefix + "and", type, "x & y");
            add(prefix + "or", type, "x | y");
            add(prefix + "xor", type, "x ^ y");
            add(prefix + "shl", type, "x << n");
            add(prefix + "shr", type, "x >> n");
            add(prefix + "ushr", type, "x >>> n");
            if (type.equals("long")) {
                add("l2i", "int", "(int) x");
                add("lcmp", "int", "x < y ? -1 : x == y ? 0 : 1");
            } else {
                add("iinc", "int", "++x");
                add("iinc_w", "int", "x += 300");
                add("i2l", "long", "(long) x");
                add("i2b", "int", "(byte) x");
                add("i2s", "int", "(short) x");
                add("i2c", "int", "(char) x");
                // javac branches to the false arm of a conditional expression.
                String[] conditions = {"eq", "ne", "lt", "ge", "gt", "le"};
                String[] inverse = {"!=", "==", ">=", "<", "<=", ">"};
                for (int i = 0; i < conditions.length; i++) {
                    add("if" + conditions[i], "int", "x " + inverse[i] + " 0 ? 1 : 0");
                    add("if_icmp" + conditions[i], "int", "x " + inverse[i] + " y ? 1 : 0");
                }
            }
        }
    }

    private record Input(long x, long y, int shift) {}

    private static final int[] SHIFT_EDGES = {
        Integer.MIN_VALUE, -65, -64, -33, -32, -1, 0, 1,
        31, 32, 33, 63, 64, 65, Integer.MAX_VALUE
    };

    // Each row exercises every helper. In particular, use MIN itself for
    // both right shifts by width - 1, where the results must be -1 and 1.
    private static Set<Input> boundaries(boolean wide, boolean extended) {
        int width = wide ? 64 : 32;
        long min = wide ? Long.MIN_VALUE : Integer.MIN_VALUE;
        long max = wide ? Long.MAX_VALUE : Integer.MAX_VALUE;
        long root = wide ? 3_037_000_499L : 46_340;
        long mask = wide ? 0x5555555555555555L : 0x55555555;
        Set<Input> rows = new LinkedHashSet<>();
        rows.add(new Input(max, 1, -1));
        rows.add(new Input(max, -1, 0));
        rows.add(new Input(min, 1, 0));
        rows.add(new Input(min, -1, 1));
        rows.add(new Input(-1, -1, 31));
        rows.add(new Input(-1, -1, 63));
        rows.add(new Input(0, 0, 32));
        rows.add(new Input(0x80ff, 0x7fff, 64));
        rows.add(new Input(min, max, width - 1));
        rows.add(new Input(max, min, width - 1));
        rows.add(new Input(min, min, width));
        rows.add(new Input(max, max, width));
        rows.add(new Input(min, 2, width + 1));
        rows.add(new Input(max, 2, width + 1));
        rows.add(new Input(min + 1, -1, -width));
        rows.add(new Input(max - 1, 1, -width - 1));
        rows.add(new Input(-1, max, -width + 1));
        rows.add(new Input(1, min, width - 1));
        rows.add(new Input(root, root, 1));
        rows.add(new Input(root + 1, root + 1, -1));
        rows.add(new Input(mask, ~mask, Integer.MAX_VALUE));
        rows.add(new Input(~mask, mask, Integer.MIN_VALUE));
        if (wide) {
            // Compare across bit 31 and bit 32 in both orders and truncate
            // each side through l2i, including a nonzero high word.
            for (long edge : new long[]{1L << 31, 1L << 32}) {
                rows.add(new Input(edge - 1, edge, 31));
                rows.add(new Input(edge, edge - 1, 32));
                rows.add(new Input(edge + 1, edge, 33));
                rows.add(new Input(-edge - 1, -edge, 63));
                rows.add(new Input(-edge, -edge - 1, 64));
            }
        } else {
            for (int x : new int[]{-129, -128, -127, -32769, -32768, -32767, -65536}) {
                rows.add(new Input(x, 1, 8));
            }
        }

        if (extended) crossBoundaries(rows, width);
        return rows;
    }

    // Binary probes depend on (x, y), shifts on (x, shift). Sweep both
    // products without repeating the unused third dimension.
    private static void crossBoundaries(Set<Input> rows, int width) {
        Set<Long> values = new LinkedHashSet<>();
        Set<Integer> counts = new LinkedHashSet<>();
        for (Input row : rows) {
            values.add(row.x);
            values.add(row.y);
            counts.add(row.shift);
        }
        for (int n = 0; n < width; n++) counts.add(n);
        for (int n : SHIFT_EDGES) counts.add(n);
        for (long x : values) {
            for (long y : values) rows.add(new Input(x, y, 0));
            for (int n : counts) rows.add(new Input(x, 0, n));
        }
    }

    private static String program(Random random, String type, String shape, int extra) {
        boolean wide = type.equals("long");
        String suffix = wide ? "L" : "";
        String[] ops = {"+", "-", "*", "^", "&", "|"};
        String[] shifts = {"<<", ">>", ">>>"};
        StringBuilder steps = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            String op = ops[random.nextInt(ops.length)];
            String shift = shifts[random.nextInt(shifts.length)];
            steps.append("        v = (v " + op + " y) " + shift + " (n + " + i + ");\n");
        }

        // Exercise every case and the default, independently of the seed.
        String low = shape.equals("dense") ? "-1" : "Integer.MIN_VALUE";
        String high = shape.equals("dense") ? "1" : "Integer.MAX_VALUE";
        Set<Input> inputs = boundaries(wide, extra > 0);
        for (int i = 0; i < SHIFT_EDGES.length + extra; i++) {
            int n = i < SHIFT_EDGES.length ? SHIFT_EDGES[i] : random.nextInt();
            long x = wide ? random.nextLong() : random.nextInt();
            long y = wide ? random.nextLong() : random.nextInt();
            inputs.add(new Input(x, y, n));
        }
        StringBuilder calls = new StringBuilder();
        for (Input row : inputs) {
            calls.append("        run(" + row.x + suffix + ", " + row.y + suffix + ", " + row.shift + ");\n");
        }

        Probes probes = new Probes(type);
        return """
                package com.example;

                public final class Main {
                %1$s
                    static %2$s mix(%2$s x, %2$s y, int n) {
                        %2$s selected = switch (n) {
                            case %3$s -> x << n;
                            case 0 -> -y;
                            case %4$s -> x >>> n;
                            default -> x >> n;
                        };
                        %2$s v = x < y ? x + y : x - y;
                %5$s        return v ^ selected;
                    }

                    static void run(%2$s x, %2$s y, int n) {
                %6$s        System.out.println(mix(x, y, n));
                    }

                    public static void main(String[] args) {
                %7$s    }
                }
                """.formatted(probes.methods, type, low, high, steps, probes.prints, calls);
    }
}
