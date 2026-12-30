package com.example;

import java.util.Random;
import java.util.zip.Inflater;

/** Damaged tables of codes. */
public class Main {
    public static void main(String[] args) {
        for (int s = 0; s < 1500; s++) {
            Random r = new Random(s);
            byte[] b = new byte[r.nextInt(120) + 3];
            double p = r.nextDouble() * r.nextDouble();
            for (int i = 0; i < b.length * 8; i++) if (r.nextDouble() < p) b[i / 8] |= 1 << i % 8;
            b[0] = (byte)(b[0] & ~6 | 4);
            if (r.nextBoolean()) {
                b[1] &= ~0xE0;
                b[2] = 0;
            }
            Inflater i = new Inflater(true);
            byte[] o = new byte[r.nextInt(400) + 1];
            StringBuilder t = new StringBuilder();
            try {
                int at = 0;
                for (int k = 0; k < 300 && !i.finished(); k++) {
                    if (i.needsInput()) {
                        if (at == b.length) break;
                        int n = 1 + r.nextInt(b.length - at);
                        i.setInput(b, at, n);
                        at += n;
                    }
                    int n = i.inflate(o);
                    t.append(' ').append(n).append(':').append(n == 0 ? 0 : o[n - 1]);
                }
            } catch (Throwable e) {
                t.append(e);
            }
            System.out.println(s + t.toString() + " " + i.getBytesRead() + " " + i.getRemaining());
        }
    }
}
