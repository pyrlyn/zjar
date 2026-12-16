import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/** Generates standalone Java 17 sources. Only the generator uses Random. */
public final class Generate {
    private static final long SEED = 0x5eed17L;

    public static void main(String[] args) throws Exception {
        Random random = new Random(SEED);
        for (String type : new String[]{"int", "long"}) {
            for (String shape : new String[]{"dense", "sparse"}) {
                Path dir = Path.of(args[0], type + "-" + shape, "src/com/example");
                Files.createDirectories(dir);
                Files.writeString(dir.resolve("Main.java"), program(random, type, shape));
            }
        }
    }

    private static String program(Random random, String type, String shape) {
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
        for (int n : new int[]{Integer.MIN_VALUE, -65, -64, -33, -32, -1, 0, 1,
                               31, 32, 33, 63, 64, 65, Integer.MAX_VALUE}) {
            String x = wide ? random.nextLong() + "L" : Integer.toString(random.nextInt());
            String y = wide ? random.nextLong() + "L" : Integer.toString(random.nextInt());
            calls.append("        run(" + x + ", " + y + ", " + n + ");\n");
        }

        // Parameters keep javac from folding the operations on edge values.
        return """
                package com.example;

                public final class Main {
                    static %1$s mix(%1$s x, %1$s y, int n) {
                        %1$s v = x < y ? x + y : x - y;
                %2$s
                        return v ^ switch (n) {
                            case %3$s -> x << n;
                            case 0 -> -y;
                            case %4$s -> x >>> n;
                            default -> x >> n;
                        };
                    }

                    static void run(%1$s x, %1$s y, int n) {
                        System.out.println(x + y);
                        System.out.println(x - y);
                        System.out.println(x * y);
                        System.out.println(-x);
                        System.out.println(x << n);
                        System.out.println(x >> n);
                        System.out.println(x >>> n);
                        System.out.println((long) (int) x);
                        System.out.println((byte) x);
                        System.out.println((short) x);
                        System.out.println((int) (char) x);
                        System.out.println(mix(x, y, n));
                    }

                    public static void main(String[] args) {
                        run(%5$s.MAX_VALUE, 1, -1);
                        run(%5$s.MIN_VALUE, 1, 0);
                        run(%5$s.MIN_VALUE, -1, 1);
                        run(-1, -1, 31);
                        run(-1, -1, 63);
                %6$s
                    }
                }
                """.formatted(type, steps.toString().stripTrailing(), low, high, limits, calls.toString().stripTrailing());
    }
}
