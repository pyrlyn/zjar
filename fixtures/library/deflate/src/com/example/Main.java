package com.example;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.Deflater;

/** Random bytes with every level and strategy, in random parts: each byte is the one that zlib writes. */
public class Main {
    static byte[] make(Random r, int n) {
        byte[] b = new byte[n];
        int kind = r.nextInt(6), v = 2 + r.nextInt(80);
        for (int i = 0; i < n; i++) {
            switch (kind) {
                case 0:
                    b[i] = (byte) r.nextInt();
                    break;
                case 1:
                    b[i] = (byte)(65 + r.nextInt(v));
                    break;
                case 2:
                    b[i] = (byte)(i / v);
                    break;
                case 3:
                    b[i] = (byte)(i >= v * 50 && r.nextInt(20) != 0 ? b[i - v * 50] : r.nextInt(v));
                    break;
                case 4:
                    if (i > 0 && r.nextInt(12) != 0) {
                        int d = 1 + r.nextInt(Math.min(i, r.nextInt(3) == 0 ? 40000 : 300));
                        int l = 3 + r.nextInt(r.nextInt(5) == 0 ? 400 : 12);
                        while (l-- > 0 && i < n) {
                            b[i] = b[i - d];
                            i++;
                        }
                        i--;
                    } else b[i] = (byte)(97 + r.nextInt(26));
                    break;
                default:
                    b[i] = (byte)(r.nextGaussian() * 12);
            }
        }
        return b;
    }

    static long h(byte[] b, int o, int n) {
        long x = 7;
        for (int i = 0; i < n; i++) x = x * 1099511628211L + b[o + i];
        return x;
    }

    public static void main(String[] args) {
        for (int seed = 0; seed < 150; seed++) {
            boolean zero = seed % 3 == 0;
            Random r = new Random(seed);
            StringBuilder s = new StringBuilder("" + seed);
            try {
                int level = zero ? r.nextInt(11) - 1 : r.nextInt(10);
                if (level == 0 && !zero) level = -1;
                Deflater d = new Deflater(level, r.nextBoolean());
                s.append(" l" + level);
                if (r.nextInt(5) == 0) d.setStrategy(r.nextInt(3));
                if (r.nextInt(6) == 0) {
                    byte[] dict = make(r, r.nextInt(r.nextInt(4) == 0 ? 70000 : 400));
                    d.setDictionary(dict);
                    s.append(" dict" + dict.length);
                }
                int big = r.nextInt(8);
                byte[] b = make(r, big == 0 ? r.nextInt(400000) : big < 3 ? r.nextInt(60000) : r.nextInt(3000));
                s.append(" n" + b.length);
                int at = 0;
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                int size = 1 + r.nextInt(r.nextInt(3) == 0 ? 60 : 9000), calm = r.nextInt(3);
                byte[] o = new byte[size + 3];
                int steps = 0;
                while (!d.finished() && steps++ < 300000) {
                    if (d.needsInput() && at < b.length) {
                        int c = Math.min(b.length - at, r.nextInt(3) == 0 ? r.nextInt(100) : r.nextInt(100000));
                        if (r.nextInt(4) == 0) d.setInput(r.nextBoolean() ? ByteBuffer.wrap(b, at, c) : ByteBuffer.wrap(b, at, c).slice().asReadOnlyBuffer());
                        else d.setInput(b, at, c);
                        at += c;
                    }
                    if (at == b.length) d.finish();
                    if (calm == 0 && r.nextInt(30) == 0) {
                        int v = zero ? r.nextInt(10) : 1 + r.nextInt(9);
                        d.setLevel(v);
                    }
                    if (calm == 0 && r.nextInt(50) == 0) {
                        int v = r.nextInt(3);
                        d.setStrategy(v);
                    }
                    int f = calm == 1 && r.nextInt(6) == 0 ? 2 + r.nextInt(2) : 0;
                    int c;
                    if (r.nextInt(5) == 0) {
                        ByteBuffer q = r.nextBoolean() ? ByteBuffer.wrap(o) : ByteBuffer.allocateDirect(size);
                        c = d.deflate(q, f);
                        q.flip();
                        q.get(o, 0, c);
                    } else c = d.deflate(o, 2, r.nextInt(9) == 0 ? r.nextInt(size) : size, f);
                    all.write(o, 2, Math.max(0, Math.min(c, size - 0)));
                    if (steps < 12) s.append(" " + c + ":" + d.getTotalIn() + ":" + d.getAdler() + (d.needsInput() ? "i" : ""));
                }
                byte[] z = all.toByteArray();
                s.append(" = " + z.length + " " + h(z, 0, z.length) + " " + d.getBytesRead() + " " + d.getBytesWritten() + " " + d.getAdler() + " " + steps);
                if (z.length < 40) s.append(Arrays.toString(z));
                d.end();
                try {
                    d.getAdler();
                } catch (Exception e) {
                    s.append(e);
                }
            } catch (Throwable e) {
                s.append(" ! " + e);
            }
            System.out.println(s);
        }
    }
}
