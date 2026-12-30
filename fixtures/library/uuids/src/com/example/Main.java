package com.example;

import java.util.Random;
import java.util.TreeSet;
import java.util.UUID;

/** UUIDs from texts, names and numbers. */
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

    static String u(UUID u) {
        return u + " " + u.hashCode() + " " + u.version() + " " + u.variant() + " " + Long.toHexString(u.getMostSignificantBits()) + " "
                + Long.toHexString(u.getLeastSignificantBits());
    }

    public static void main(String[] args) {
        for (String s : new String[] {"1-1-1-1-1", "", "----", "1----", "-1-1-1-1", "+1-+f-+a-+b-+c", "1-1-1-1", "1-1-1-1-1-1", "1-2-3-4-z", "1-2-3-+-4",
                "00000000-0000-0000-0000-000000000000", "00000000-0000-0000-0000-0000000000000", "g0000000-0000-0000-0000-000000000000", "00000000-0000-0000-0000-00000000000g",
                "123456789-1-2-3-4", "7fffffffffffffff-1-2-3-4", "8000000000000000-1-2-3-4", "80000000000000000-1-2-3-4", "\u0661-1-2-3-\u0669",
                "ffffffff-ffff-ffff-ffff-ffffffffffff", "FFFFFFFF-FFFF-1FFF-8FFF-FFFFFFFFFFFF", "00000000-0000-0000-00000000000000000", "000000000000000000000000000000000000",
                "00000000-0000-00000000-0-00000000000", " 1-1-1-1-1", "1-1-1-1-1 ", "\u0661\u0661\u0661\u0661\u0661\u0661\u0661\u0661-0000-0000-0000-000000000000",
                "1-1-1-1-ffffffffffffffff"}) p(s, () -> u(UUID.fromString(s)));
        p("null", () -> UUID.fromString(null));
        p("null", () -> UUID.nameUUIDFromBytes(null));
        p("null", () -> new UUID(1, 2).compareTo(null));
        for (int i = 0; i < 100; i++) {
            byte[] b = new byte[i];
            new Random(i).nextBytes(b);
            p("n" + i, () -> u(UUID.nameUUIDFromBytes(b)));
        }
        Random r = new Random(5);
        UUID last = new UUID(0, 0);
        for (int i = 0; i < 400; i++) {
            UUID u = new UUID(r.nextLong(), r.nextLong()), v = last;
            if (i % 3 == 0) u = new UUID(u.getMostSignificantBits() & 0xffffffffffff0fffL | 0x1000, u.getLeastSignificantBits());
            UUID w = u;
            p("r", () -> u(w));
            p("t", () -> w.timestamp());
            p("t", () -> w.clockSequence());
            p("t", () -> w.node());
            p("c", () -> w.compareTo(v) + " " + w.equals(v) + w.equals(new UUID(w.getMostSignificantBits(), w.getLeastSignificantBits())) + w.equals(null) + w.equals("")
                    + UUID.fromString(w.toString().toUpperCase()).equals(w));
            last = u;
            StringBuilder t = new StringBuilder();
            for (int k = 0; k < 5; k++) {
                if (k > 0) t.append('-');
                for (int n = r.nextInt(12); n > 0; n--) t.append(r.nextInt(40) == 0 ? 'x' : Character.forDigit(r.nextInt(16), 16));
            }
            if (r.nextInt(3) == 0) t.append('0');
            String s = t.toString();
            p(s, () -> u(UUID.fromString(s)));
        }
        UUID u = UUID.randomUUID();
        p("random", () -> u.version() + " " + u.variant() + u.equals(UUID.randomUUID()));
        TreeSet<UUID> all = new TreeSet<>();
        for (int i = 0; i < 1000; i++) all.add(UUID.randomUUID());
        p("different", () -> all.size());
    }
}
