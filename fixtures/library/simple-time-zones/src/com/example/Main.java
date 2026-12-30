package com.example;

import java.util.Random;
import java.util.SimpleTimeZone;

/** Time zones with random rules of their own. */
public class Main {
    public static void main(String[] args) {
        Random r = new Random(5);
        int made = 0;
        for (int i = 0; i < 1500; i++) {
            int[] v = new int[10];
            int off = (r.nextInt(27) - 13) * 1800000;
            int dy = r.nextInt(12) == 0 ? 0 : r.nextInt(75) - 37, dow = r.nextInt(17) - 8;
            if (r.nextInt(3) > 0) dy = r.nextInt(28) + 1;
            int ey = r.nextInt(12) == 0 ? 0 : r.nextInt(75) - 37;
            if (r.nextInt(3) > 0) ey = r.nextInt(9) - 4;
            int edow = r.nextInt(17) - 8;
            int sm = r.nextInt(13) - (r.nextInt(9) == 0 ? 1 : 0), em = r.nextInt(12);
            if (sm == 12 && r.nextInt(3) > 0) sm = 3;
            int st = r.nextInt(8) == 0 ? 86400000 : r.nextInt(48) * 1800000, et = r.nextInt(48) * 1800000;
            StringBuilder b = new StringBuilder(i + " ");
            try {
                SimpleTimeZone z = new SimpleTimeZone(off, "Z" + i, sm, dy, dow, st, r.nextInt(3), em, ey, edow, et, r.nextInt(3), (r.nextInt(5)
                        + (r.nextInt(20) == 0 ? 0 : 1)) * 1800000);
                if (r.nextInt(3) == 0) z.setStartYear(1500 + r.nextInt(500));
                made++;
                b.append(z).append(' ').append(z.hashCode());
                long h = 0;
                for (int k = 0; k < 400; k++) {
                    long t = k % 2 == 0 ? (long)(r.nextDouble() * 3e12) : (long)((r.nextDouble() - .5) * 1.4e14);
                    long o = z.getOffset(t);
                    h = h * 31 + o;
                    try {
                        h = h * 31 + z.getOffset(1, 1500 + r.nextInt(600), r.nextInt(12), 1 + r.nextInt(31), 1 + r.nextInt(7), r.nextInt(86400000));
                    } catch (IllegalArgumentException e) {
                        h = h * 31 + 7;
                    }
                    if (k % 80 == 79) b.append(' ').append(h);
                }
            } catch (IllegalArgumentException e) {
                b.append(e.getMessage());
            }
            System.out.println(b);
        }
        System.out.println(made);
    }
}
