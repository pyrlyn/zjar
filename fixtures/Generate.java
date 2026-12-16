import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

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
            methods.append("    static " + result + " op_" + opcode + "(" + type + " x, "
                    + type + " y, int n) { return " + expression + "; }\n");
            prints.append("        System.out.println(op_" + opcode + "(x, y, n));\n");
        }

        Probes(String type) {
            this.type = type;
            String prefix = type.substring(0, 1);
            add(prefix + "add", type, "x + y");
            add(prefix + "sub", type, "x - y");
            add(prefix + "mul", type, "x * y");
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

    private static String program(Random random, String type, String shape, int extra) {
        boolean wide = type.equals("long");
        String limits = wide ? "Long" : "Integer";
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
        StringBuilder calls = new StringBuilder();
        int[] counts = {Integer.MIN_VALUE, -65, -64, -33, -32, -1, 0, 1,
                        31, 32, 33, 63, 64, 65, Integer.MAX_VALUE};
        for (int i = 0; i < counts.length + extra; i++) {
            int n = i < counts.length ? counts[i] : random.nextInt();
            String x = wide ? random.nextLong() + "L" : Integer.toString(random.nextInt());
            String y = wide ? random.nextLong() + "L" : Integer.toString(random.nextInt());
            calls.append("        run(" + x + ", " + y + ", " + n + ");\n");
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
                        run(%7$s.MAX_VALUE, 1, -1);
                        run(%7$s.MIN_VALUE, 1, 0);
                        run(%7$s.MIN_VALUE, -1, 1);
                        run(-1, -1, 31);
                        run(-1, -1, 63);
                        run(0, 0, 32);
                        run(0x80ff, 0x7fff, 64);
                %8$s    }
                }
                """.formatted(probes.methods, type, low, high, steps, probes.prints, limits, calls);
    }
}
