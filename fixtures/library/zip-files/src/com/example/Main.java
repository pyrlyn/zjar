package com.example;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.List;
import java.util.Random;
import java.util.TimeZone;
import java.util.stream.Collectors;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** ZipFile over whole and damaged archives. */
public class Main {
    static Random r;
    static StringBuilder log;
    static void say(Object o) {
        log.append(o).append(' ');
    }

    static void fail(Throwable t) {
        String m = t instanceof NullPointerException ? "" : "" + t.getMessage();
        say((t instanceof NullPointerException || m.equals("ZipFile closed") ? "closed" : t.getClass().getName()) + ":"
                + (m.contains("zf-") ? "F" : m.equals("ZipFile closed") ? "" : m));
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

    static void read(InputStream i) {
        if (i == null) {
            say("nostream");
            return;
        }
        try {
            say(i.available());
            if (r.nextInt(4) == 0) {
                say("s" + i.skip(r.nextInt(300) - (r.nextInt(5) == 0 ? 20 : 0)));
                say(i.available());
            }
            if (r.nextInt(4) == 0) {
                say(i.read());
                say(i.read(new byte[9], 1, r.nextInt(8)));
                say(i.markSupported());
            }
            say(sum(i.readAllBytes()));
            say(i.available());
            say(i.read());
            say(i.read(new byte[3], 0, 0));
            if (r.nextInt(3) != 0) i.close();
            if (r.nextInt(4) == 0) {
                say(i.available());
                say(i.read());
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void main(String[] args) throws Exception {
        Path f = Files.createTempFile("zf-", ".zip");
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        for (int s = 0; s < 400; s++) {
            r = new Random(s);
            log = new StringBuilder();
            say(s);
            Charset cs = r.nextInt(3) == 0 ? StandardCharsets.ISO_8859_1 : StandardCharsets.UTF_8;
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            if (r.nextInt(6) == 0) raw.write(new byte[r.nextInt(50)]);
            List<String> names = new ArrayList<>(List.of("a", "dir", "dir/", "", "zz"));
            try (ZipOutputStream z = new ZipOutputStream(raw, cs)) {
                if (r.nextInt(3) == 0) z.setComment(text());
                for (int n = r.nextInt(5); n > 0; n--) try {
                    byte[] d = new byte[r.nextInt(900)];
                    for (int i = 0; i < d.length; i++) d[i] = (byte)(r.nextInt(5) + 'a');
                    ZipEntry e = entry(d);
                    names.add(e.getName());
                    z.putNextEntry(e);
                    z.write(d);
                    z.closeEntry();
                } catch (IOException | IllegalArgumentException t) {
                }
            } catch (Throwable t) {
                fail(t);
            }
            log.setLength(0);
            say(s);
            byte[] b = raw.toByteArray();
            int cen = b.length;
            for (int i = 0; i + 4 < b.length; i++) if (b[i] == 80 && b[i + 1] == 75 && b[i + 2] == 1 && b[i + 3] == 2) {
                cen = i;
                break;
            }
            if (r.nextInt(3) != 0 && b.length > 0) for (int n = 1 + r.nextInt(2); n > 0; n--) {
                int k = r.nextInt(9);
                if (k == 0) b = Arrays.copyOf(b, r.nextInt(b.length) + 1);
                else if (k == 1) b = Arrays.copyOf(b, b.length + r.nextInt(30));
                else if (k == 2) b[r.nextInt(b.length)] = -1;
                else if (k < 6 && cen < b.length) b[cen + r.nextInt(b.length - cen)] ^= 1 << r.nextInt(8);
                else if (k == 6 && cen < b.length) b[cen + r.nextInt(b.length - cen)] = (byte)(r.nextInt(3) - 1);
                else b[Math.max(0, b.length - 1 - r.nextInt(22))] ^= 1 << r.nextInt(5);
            }
            Files.write(f, b);
            try {
                ZipFile z = r.nextInt(3) == 0 ? new ZipFile(f.toString()) : r.nextBoolean() ? new ZipFile(f.toFile(), cs) : new ZipFile(f.toFile(), ZipFile.OPEN_READ, cs);
                say(z.size());
                say(z.getComment());
                say(z.getName().equals(f.toString()));
                if (r.nextBoolean()) {
                    for (Enumeration < ? extends ZipEntry > e = z.entries(); e.hasMoreElements();) {
                        ZipEntry x = e.nextElement();
                        show(x);
                        read(z.getInputStream(x));
                    }
                } else {
                    say(z.stream().map(ZipEntry::getName).collect(Collectors.joining(",")));
                    say(z.stream().spliterator().characteristics());
                }
                for (int n = r.nextInt(5); n > 0; n--) {
                    String q = names.get(r.nextInt(names.size()));
                    say(q);
                    ZipEntry x = z.getEntry(q);
                    show(x);
                    if (x != null) read(z.getInputStream(r.nextBoolean() ? x : new ZipEntry(q)));
                }
                InputStream open = z.size() > 0 ? z.getInputStream(z.entries().nextElement()) : null;
                Enumeration < ? extends ZipEntry > e = z.entries();
                z.close();
                z.close();
                if (open != null) {
                    try {
                        say(open.available());
                    } catch (Throwable t) {
                        fail(t);
                    }
                    try {
                        say(open.skip(3));
                    } catch (Throwable t) {
                        fail(t);
                    }
                    try {
                        say(open.read());
                    } catch (Throwable t) {
                        fail(t);
                    }
                    open.close();
                }
                switch (r.nextInt(5)) {
                    case 0:
                        z.size();
                        break;
                    case 1:
                        e.nextElement();
                        break;
                    case 2:
                        say(e.hasMoreElements());
                        break;
                    case 3:
                        z.getInputStream(new ZipEntry("a"));
                        break;
                    default:
                }
            } catch (Throwable t) {
                fail(t);
            }
            System.out.println(log.toString().replace('\n', '~').replace('\r', '~'));
        }
        Files.delete(f);
        for (int m : new int[] {0, 1, 2, 4, 5, 9}) try {
            new ZipFile(new File("nofile-zf-1x"), m);
        } catch (Throwable t) {
            say(t.getClass() + " " + t.getMessage());
        }
        try {
            new ZipFile(new File("."));
        } catch (Throwable t) {
            say(t.getClass() + " " + t.getMessage());
        }
        try {
            new ZipFile((String) null);
        } catch (Throwable t) {
            say(t.getClass());
        }
        System.out.println(log);
    }
}
