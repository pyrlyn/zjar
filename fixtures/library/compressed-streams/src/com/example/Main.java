package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.Adler32;
import java.util.zip.CRC32;
import java.util.zip.CRC32C;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterInputStream;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import java.util.zip.InflaterOutputStream;

/** All streams that compress, expand or sum up, also over damaged bytes. */
public class Main {
    static Random r;
    static StringBuilder log;
    static byte[] data(int most) {
        byte[] b = new byte[r.nextInt(most)];
        int k = r.nextInt(3);
        for (int i = 0; i < b.length; i++) b[i] = (byte)(k == 0 ? r.nextInt(256) : k == 1 ? 'a' + r.nextInt(4) : i / 7);
        return b;
    }

    static void say(Object o) {
        log.append(o).append(' ');
    }

    static void fail(Throwable t) {
        say(t.getClass().getName() + ":" + t.getMessage());
    }

    static String sum(byte[] b) {
        CRC32 c = new CRC32();
        c.update(b);
        return b.length + "/" + Long.toHexString(c.getValue());
    }

    static class Slow extends InputStream {
        final byte[] b;
        int at;
        final int most, av;
        Slow(byte[] b) {
            this.b = b;
            most = 1 + r.nextInt(600);
            av = r.nextInt(3);
        }
        public int read() {
            return at < b.length ? b[at++] & 255 : -1;
        }
        public int read(byte[] t, int o, int l) {
            if (l == 0) return 0;
            if (at >= b.length) return-1;
            int n = Math.min(Math.min(l, most), b.length - at);
            System.arraycopy(b, at, t, o, n);
            at += n;
            return n;
        }
        public int available() {
            return av == 0 ? 0 : b.length - at;
        }
        public void close() {
            say("inclose");
        }
    }

    static class Out extends ByteArrayOutputStream {
        public void close() {
            say("outclose");
        }
        public void flush() {
            say("fl" + size());
        }
    }

    static byte[] write(OutputStream o, Out raw, byte[] d) {
        try {
            int at = 0;
            while (at < d.length) {
                int n = Math.min(d.length - at, r.nextInt(3000));
                if (r.nextInt(6) == 0) {
                    o.write(d[at++]);
                } else {
                    o.write(d, at, n);
                    at += n;
                }
                if (r.nextInt(9) == 0) {
                    o.flush();
                    say(raw.size());
                }
            }
            switch (r.nextInt(4)) {
                case 0:
                    o.flush();
                    break;
                case 1:
                    if (o instanceof DeflaterOutputStream)((DeflaterOutputStream) o).finish();
                    else if (o instanceof InflaterOutputStream)((InflaterOutputStream) o).finish();
                    say(raw.size());
                    if (r.nextBoolean()) o.write(5);
                    break;
                default:
            }
            o.close();
            o.close();
            if (r.nextInt(5) == 0) o.write(d, 0, d.length);
        } catch (Throwable t) {
            fail(t);
        }
        say(sum(raw.toByteArray()));
        return raw.toByteArray();
    }

    static byte[] read(InputStream i) {
        ByteArrayOutputStream got = new ByteArrayOutputStream();
        try {
            byte[] b = new byte[1 + r.nextInt(2000)];
            while (true) {
                int k = r.nextInt(12), n;
                if (k == 0) {
                    n = i.read();
                    if (n >= 0) got.write(n);
                } else if (k == 1) {
                    say("s" + i.skip(r.nextInt(900)));
                    n = 0;
                } else if (k == 2) {
                    say("a" + i.available());
                    n = 0;
                } else {
                    n = i.read(b, 0, b.length);
                    if (n > 0) got.write(b, 0, n);
                }
                if (n < 0) break;
            }
            say("e" + i.read() + i.available() + i.markSupported());
            if (r.nextInt(4) == 0) i.reset();
            i.close();
            i.close();
            if (r.nextInt(3) == 0) say(i.read());
            if (r.nextInt(3) == 0) say(i.available());
        } catch (Throwable t) {
            fail(t);
        }
        say(sum(got.toByteArray()));
        return got.toByteArray();
    }

    static byte[] hurt(byte[] b) {
        if (b.length > 0 && r.nextInt(4) == 0) {
            b = b.clone();
            int k = r.nextInt(3);
            if (k == 0) b = Arrays.copyOf(b, r.nextInt(b.length));
            else if (k == 1) b[r.nextInt(b.length)] ^= 1 << r.nextInt(8);
            else b = Arrays.copyOf(b, b.length + r.nextInt(40));
        }
        return b;
    }

    public static void main(String[] args) {
        for (int s = 0; s < 300; s++) {
            r = new Random(s);
            log = new StringBuilder();
            say(s);
            byte[] d = data(r.nextInt(5) == 0 ? 60000 : 3000);
            try {
                boolean sync = r.nextBoolean();
                int size = 1 + r.nextInt(700);
                Out raw = new Out();
                byte[] z;
                switch (r.nextInt(3)) {
                    case 0:
                        {
                            CheckedOutputStream c = new CheckedOutputStream(raw, r.nextBoolean() ? new Adler32() : new CRC32C());
                            z = write(c, raw, d);
                            say(c.getChecksum().getValue());
                            CheckedInputStream i = new CheckedInputStream(new Slow(z), new CRC32());
                            read(i);
                            say(i.getChecksum().getValue());
                            break;
                        }
                    case 1:
                        {
                            byte[] all = {};
                            int files = 1 + r.nextInt(3);
                            for (int f = 0; f < files; f++) {
                                Out o = new Out();
                                z = write(r.nextBoolean() ? new GZIPOutputStream(o, size, sync) : new GZIPOutputStream(o), o, data(2000));
                                if (r.nextInt(4) == 0 && z.length > 10) {
                                    ByteArrayOutputStream h = new ByteArrayOutputStream();
                                    int fl = r.nextInt(32);
                                    h.write(z, 0, 3);
                                    h.write(fl);
                                    h.write(z, 4, 6);
                                    if ((fl & 4) != 0) {
                                        h.write(3);
                                        h.write(0);
                                        h.write(9);
                                        h.write(9);
                                        h.write(9);
                                    }
                                    if ((fl & 8) != 0) {
                                        h.write(65);
                                        h.write(0);
                                    }
                                    if ((fl & 16) != 0) {
                                        h.write(66);
                                        h.write(67);
                                        h.write(0);
                                    }
                                    if ((fl & 2) != 0) {
                                        CRC32 c = new CRC32();
                                        c.update(h.toByteArray());
                                        int v = (int) c.getValue() + (r.nextInt(5) == 0 ? 1 : 0);
                                        h.write(v);
                                        h.write(v >> 8);
                                    }
                                    h.write(z, 10, z.length - 10);
                                    z = h.toByteArray();
                                }
                                int at = all.length;
                                all = Arrays.copyOf(all, at + z.length);
                                System.arraycopy(z, 0, all, at, z.length);
                            }
                            all = hurt(all);
                            InputStream in = r.nextBoolean() ? new Slow(all) : new ByteArrayInputStream(all);
                            read(r.nextBoolean() ? new GZIPInputStream(in, size) : new GZIPInputStream(in));
                            break;
                        }
                    default:
                        {
                            boolean nowrap = r.nextBoolean();
                            Deflater def = new Deflater(r.nextInt(11) - 1, nowrap);
                            if (r.nextInt(6) == 0) def.setDictionary(new byte[] {1, 2, 3});
                            if (r.nextInt(3) == 0) z = read(r.nextInt(3) == 0 ? new DeflaterInputStream(new Slow(d)) : new DeflaterInputStream(new Slow(d), def, size));
                            else z = write(r.nextInt(3) == 0 ? new DeflaterOutputStream(raw, sync) : new DeflaterOutputStream(raw, def, size, sync), raw, d);
                            z = hurt(z);
                            Inflater inf = new Inflater(r.nextInt(9) == 0 ? !nowrap : nowrap);
                            if (r.nextBoolean()) read(r.nextInt(3) == 0 ? new InflaterInputStream(new Slow(z)) : new InflaterInputStream(new Slow(z), inf, size));
                            else {
                                Out o = new Out();
                                write(r.nextInt(3) == 0 ? new InflaterOutputStream(o) : new InflaterOutputStream(o, inf, size), o, z);
                            }
                        }
                }
            } catch (Throwable t) {
                fail(t);
            }
            System.out.println(log);
        }
    }
}
