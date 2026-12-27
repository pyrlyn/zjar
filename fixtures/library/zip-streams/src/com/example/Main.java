package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Random;
import java.util.TimeZone;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Random archives, written and read again, whole and damaged. */
public class Main {
    static Random r;
    static StringBuilder log;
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

    static long millis() {
        long[] m = {0, -1, 5, 315532800000L, 1700000000000L, 4102444800000L, 4354819200000L, 1L << 42};
        int k = r.nextInt(11);
        return k < m.length ? m[k] + r.nextInt(5000) : (long)(r.nextDouble() * 5e12) - 3000000000L;
    }

    static FileTime time() {
        return r.nextBoolean() ? FileTime.fromMillis(millis()) : FileTime.from(Instant.ofEpochSecond(millis() / 1000, r.nextInt(1000000000)));
    }

    static byte[] extra() {
        if (r.nextInt(3) == 0) {
            byte[] b = new byte[r.nextInt(50)];
            r.nextBytes(b);
            return b;
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int n = r.nextInt(3);
        int[] ids = {1, 10, 0x5455, 0x7875, 0xCAFE};
        for (int i = 0; i < n; i++) {
            int id = ids[r.nextInt(5)], l = r.nextInt(40);
            if (id == 10 && r.nextBoolean()) l = 32;
            o.write(id);
            o.write(id >> 8);
            o.write(l);
            o.write(0);
            byte[] b = new byte[l];
            r.nextBytes(b);
            if (id == 0x5455 && l > 0) b[0] = (byte) r.nextInt(8);
            if (id == 10 && l == 32) {
                b[4] = 1;
                b[5] = 0;
                b[6] = 24;
                b[7] = 0;
                for (int j = 15; j < 32; j += 8) b[j] = 1;
            }
            o.write(b, 0, l);
        }
        return o.toByteArray();
    }

    static void show(ZipEntry e) {
        if (e == null) {
            say("null");
            return;
        }
        say(e.getName() + "|" + e.isDirectory() + "|" + e.getMethod() + "|" + e.getSize() + "|" + e.getCompressedSize() + "|" + e.getCrc() + "|" + e.getComment());
        try {
            say(e.getTime());
        } catch (Throwable t) {
            fail(t);
        }
        try {
            say(e.getTimeLocal());
        } catch (Throwable t) {
            fail(t);
        }
        say(e.getLastModifiedTime());
        say(e.getLastAccessTime());
        say(e.getCreationTime());
        say(e.getExtra() == null ? "-" : sum(e.getExtra()));
        say(e.hashCode() + e.toString().length());
    }

    static String text() {
        String[] t = {"a", "dir/", "b.txt", "é", "日本", "", "x/y/z", "\ud83d\ude00"};
        return t[r.nextInt(t.length)];
    }

    static ZipEntry entry(byte[] d) {
        ZipEntry e = new ZipEntry(text() + (r.nextInt(3) == 0 ? "" : r.nextInt(99)));
        for (int n = r.nextInt(6); n > 0; n--) try {
            switch (r.nextInt(11)) {
                case 0:
                    e.setTime(millis());
                    break;
                case 1:
                    e.setTimeLocal(LocalDateTime.ofEpochSecond(millis() / 1000, r.nextInt(1000000000), ZoneOffset.UTC));
                    break;
                case 2:
                    e.setLastModifiedTime(time());
                    break;
                case 3:
                    e.setLastAccessTime(time());
                    break;
                case 4:
                    e.setCreationTime(time());
                    break;
                case 5:
                    e.setExtra(extra());
                    FileTime m = e.getLastModifiedTime();
                    if (m != null) e.setLastModifiedTime(m);
                    break;
                case 6:
                    e.setComment(text());
                    break;
                case 7:
                    e.setMethod(r.nextInt(9));
                    break;
                case 8:
                    e.setSize(r.nextInt(3) == 0 ? r.nextInt(100) - 5 : d.length);
                    break;
                case 9:
                    e.setCrc(r.nextInt(9));
                    break;
                default:
                    e = r.nextBoolean() ? (ZipEntry) e.clone() : new ZipEntry(e);
            }
        } catch (Throwable t) {
            fail(t);
        }
        if (r.nextInt(3) == 0) {
            e.setMethod(0);
            e.setSize(d.length);
            CRC32 c = new CRC32();
            c.update(d);
            e.setCrc(c.getValue());
        }
        if (e.getTime() == -1 || r.nextInt(3) == 0) e.setTime(1600000000000L + r.nextInt(1 << 30));
        return e;
    }

    public static void main(String[] args) throws Exception {
        for (int s = 0; s < 400; s++) {
            r = new Random(s);
            log = new StringBuilder();
            say(s);
            if (s % 500 == 0) TimeZone.setDefault(TimeZone.getTimeZone(new String[] {"UTC", "America/New_York", "Asia/Kolkata", "Europe/Berlin"}[s / 500 % 4]));
            Charset cs = r.nextInt(3) == 0 ? StandardCharsets.ISO_8859_1 : StandardCharsets.UTF_8;
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            try {
                ZipOutputStream z = r.nextBoolean() && cs == StandardCharsets.UTF_8 ? new ZipOutputStream(raw) : new ZipOutputStream(raw, cs);
                if (r.nextInt(3) == 0) z.setComment(text());
                if (r.nextInt(4) == 0) z.setLevel(r.nextInt(10));
                if (r.nextInt(8) == 0) z.setMethod(0);
                for (int n = r.nextInt(5); n > 0; n--) try {
                    byte[] d = new byte[r.nextInt(900)];
                    for (int i = 0; i < d.length; i++) d[i] = (byte)(r.nextInt(5) + 'a');
                    ZipEntry e = entry(d);
                    show(e);
                    z.putNextEntry(e);
                    if (r.nextInt(9) != 0) z.write(d);
                    if (r.nextInt(12) == 0) z.write(3);
                    if (r.nextInt(3) != 0) z.closeEntry();
                    show(e);
                    if (r.nextInt(9) == 0) z.write(1);
                } catch (Throwable t) {
                    fail(t);
                }
                if (r.nextInt(4) == 0) z.finish();
                z.close();
                if (r.nextInt(9) == 0) z.closeEntry();
            } catch (Throwable t) {
                fail(t);
            }
            byte[] b = raw.toByteArray();
            say("Z" + sum(b));
            if (b.length > 0 && r.nextInt(3) == 0) {
                int k = r.nextInt(3);
                if (k == 0) b = Arrays.copyOf(b, r.nextInt(b.length));
                else b[r.nextInt(k == 1 ? Math.min(60, b.length) : b.length)] ^= 1 << r.nextInt(8);
            }
            try {
                ZipInputStream z = r.nextBoolean() ? new ZipInputStream(new ByteArrayInputStream(b)) : new ZipInputStream(new ByteArrayInputStream(b), cs);
                while (true) {
                    ZipEntry e = z.getNextEntry();
                    say(z.available());
                    show(e);
                    if (e == null) break;
                    switch (r.nextInt(4)) {
                        case 0:
                            break;
                        case 1:
                            say(z.skip(r.nextInt(600)));
                            break;
                        case 2:
                            z.closeEntry();
                            break;
                        default:
                            say(sum(z.readAllBytes()));
                    }
                    say(z.available());
                    show(e);
                }
                say(z.read());
                z.close();
                if (r.nextInt(5) == 0) z.getNextEntry();
            } catch (Throwable t) {
                fail(t);
            }
            System.out.println(log);
        }
    }
}
