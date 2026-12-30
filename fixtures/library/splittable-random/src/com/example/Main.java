package com.example;

import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.stream.Collectors;

/** Numbers, streams and splits of SplittableRandom. */
public class Main {
    interface F {
        Object f() throws Exception;
    }

    static void p(String n, F f) {
        String r;
        try {
            r = String.valueOf(f.f());
        } catch (Throwable e) {
            r = e.toString();
        }
        System.out.println(n + " " + r);
    }

    public static void main(String[] args) {
        for (long seed = -5; seed < 25; seed++) {
            long s = seed * seed * seed * 0x1234567890abL;
            SplittableRandom r = new SplittableRandom(s);
            p("i", () -> r.nextInt() + " " + r.nextLong() + " " + r.nextBoolean() + r.nextFloat() + " " + r.nextDouble());
            p("b", () -> r.nextInt(7) + " " + r.nextInt(-5, 90) + " " + r.nextLong(1000000000000L) + " " + r.nextLong(-3, 1L << 40) + " " + r.nextDouble(5) + " "
                    + r.nextDouble(-1, 1) + " " + r.nextFloat(2) + " " + r.nextFloat(1, 3) + " " + r.nextInt(64));
            p("y", () -> {
                byte[] b = new byte[(int)(s & 31)];
                r.nextBytes(b);
                return Arrays.toString(b);
            });
            SplittableRandom q = r.split(), z = r.split(q);
            p("s", () -> q.nextInt() + " " + z.nextLong() + " " + r.nextInt() + z.split().nextLong());
            p("st", () -> r.ints(5).boxed().collect(Collectors.toList()) + " " + r.ints(5, 1, 9).sum() + " " + r.ints().limit(3).sum() + r.ints(3, 7).limit(4).sum() + " "
                    + r.longs(3).sum() + " " + r.longs().limit(3).sum() + " " + r.longs(4, 5, 50).sum() + " " + r.longs(5, 50).limit(2).sum() + " " + r.doubles(3).sum() + " "
                    + r.doubles().limit(2).sum() + " " + r.doubles(3, 1, 2).sum() + " " + r.doubles(1, 2).limit(2).sum());
            p("sp", () -> r.splits(4).map(x -> x.nextInt() + "").collect(Collectors.joining(",")) + " " + r.splits().limit(3).mapToInt(x -> x.nextInt()).sum() + " "
                    + r.splits(3, q).mapToLong(x -> x.nextLong()).sum() + " " + r.splits(q).limit(2).mapToLong(x -> x.nextLong()).sum() + " "
                    + r.rngs().limit(2).mapToLong(x -> x.nextLong()).sum() + " " + r.rngs(2).mapToLong(x -> x.nextLong()).sum() + " " + r.nextLong() + q.nextLong());
        }
        SplittableRandom r = new SplittableRandom(1);
        p("e", () -> r.nextInt(0));
        p("e", () -> r.nextInt(3, 3));
        p("e", () -> r.nextLong(-1));
        p("e", () -> r.nextLong(1, 0));
        p("e", () -> r.nextDouble(0));
        p("e", () -> r.nextDouble(1, 0));
        p("e", () -> r.ints(-1));
        p("e", () -> r.ints(1, 1));
        p("e", () -> r.ints(-1, 1, 1));
        p("e", () -> r.longs(-1));
        p("e", () -> r.doubles(-1));
        p("e", () -> r.doubles(1, 1, 1));
        p("e", () -> r.splits(-1));
        p("e", () -> r.split(null));
        p("e", () -> r.splits(null));
        p("e", () -> r.splits(-1, null));
        p("e", () -> r.rngs(-1));
        p("e", () -> {
            r.nextBytes(null);
            return 1;
        });
        p("d", () -> new SplittableRandom().nextLong() == new SplittableRandom().nextLong());
        p("d", () -> r.isDeprecated());
        p("sz", () -> r.ints(9).spliterator().estimateSize() + " " + r.splits(9).count() + " " + r.ints(5).count());
    }
}
