package com.example;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Whole and damaged compressed bytes in random parts. */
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
        for (int seed = 0; seed < 300; seed++) {
            Random r = new Random(seed);
            StringBuilder s = new StringBuilder("" + seed);
            boolean raw = r.nextBoolean();
            byte[] b = make(r, r.nextInt(8) == 0 ? r.nextInt(200000) : r.nextInt(2000)), dict = r.nextInt(5) == 0 ? make(r, 1 + r.nextInt(50000)) : null;
            byte[] z;
            if (r.nextInt(5) == 0) {
                z = new byte[r.nextInt(300)];
                r.nextBytes(z);
                if (raw && z.length > 0) z[0] = (byte)(z.length == 0 ? 0 : (z[0] & ~7) | 4 | r.nextInt(2));
                else if (z.length > 1) {
                    z[0] = 0x78;
                    z[1] = (byte) 0x9c;
                }
            } else {
                Deflater d = new Deflater(1 + r.nextInt(9), raw);
                if (r.nextInt(4) == 0) d.setStrategy(2);
                if (dict != null) d.setDictionary(dict);
                d.setInput(b);
                d.finish();
                byte[] o = new byte[b.length * 2 + 100];
                int n = d.deflate(o);
                while (!d.finished()) n += d.deflate(o, n, o.length - n);
                z = Arrays.copyOf(o, n + r.nextInt(4));
                int k = r.nextInt(3) == 0 ? r.nextInt(5) : 0;
                while (k-- > 0) z[r.nextInt(r.nextBoolean() ? Math.min(z.length, 100) : z.length)] ^= 1 << r.nextInt(8);
            }
            Inflater i = new Inflater(raw);
            int at = 0, steps = 0, size = 1 + r.nextInt(r.nextInt(3) == 0 ? 50 : r.nextInt(3) == 0 ? 100000 : 3000);
            byte[] o = new byte[size];
            long sum = 0;
            int fails = 0;
            if (raw && dict != null) try {
                i.setDictionary(dict);
            } catch (Exception e) {
                s.append(e);
            } while (!i.finished() && steps++ < 100000 && fails < 3) {
                try {
                    if (i.needsInput()) {
                        if (at == z.length) break;
                        int c = Math.min(z.length - at, r.nextInt(3) == 0 ? r.nextInt(4) : r.nextInt(70000));
                        if (r.nextInt(4) == 0) i.setInput(r.nextBoolean() ? ByteBuffer.wrap(z, at, c) : ByteBuffer.wrap(z, at, c).slice().asReadOnlyBuffer());
                        else i.setInput(z, at, c);
                        at += c;
                    }
                    int c;
                    if (r.nextInt(5) == 0) {
                        ByteBuffer q = r.nextBoolean() ? ByteBuffer.wrap(o) : ByteBuffer.allocateDirect(size);
                        try {
                            c = i.inflate(q);
                        } catch (DataFormatException e) {
                            s.append(q);
                            throw e;
                        }
                        q.flip();
                        q.get(o, 0, c);
                    } else c = i.inflate(o, 0, r.nextInt(9) == 0 ? r.nextInt(size + 1) : size);
                    sum = sum * 31 + h(o, 0, c);
                    if (steps < 15) s.append(" " + c + ":" + i.getTotalIn() + ":" + i.getRemaining() + ":" + i.getAdler());
                    if (i.needsDictionary()) {
                        s.append(" needs");
                        if (dict == null) {
                            i.setDictionary(new byte[4]);
                        } else {
                            if (r.nextInt(5) == 0) try {
                                i.setDictionary(new byte[4]);
                            } catch (Exception e) {
                                s.append(e);
                            }
                            i.setDictionary(dict);
                        }
                    }
                } catch (Throwable e) {
                    fails++;
                    s.append(" " + e + " " + i.getTotalIn() + ":" + i.getRemaining() + ":" + i.getTotalOut() + ":" + i.getAdler());
                }
            }
            s.append(" = " + i.finished() + " " + i.getBytesRead() + " " + i.getBytesWritten() + " " + i.getRemaining() + " " + i.getAdler() + " " + sum);
            System.out.println(s);
        }
    }
}
