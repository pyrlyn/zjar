package com.example;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.Writer;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
import java.util.Formatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Scanner;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.SimpleFormatter;
import java.util.logging.StreamHandler;
import java.util.logging.XMLFormatter;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Other charsets than the six standard ones in the classes that take a charset. */
public class Main {
    interface Call {
        Object get() throws Exception;
    }

    static void t(String n, Call c) {
        String s;
        try {
            s = "" + c.get();
        } catch (Exception e) {
            s = "! " + e;
        }
        StringBuilder o = new StringBuilder(n + ": ");
        for (char x : s.toCharArray()) if (x >= 32 && x < 127) o.append(x);
        else o.append('<').append(Integer.toHexString(x)).append('>');
        System.out.println(o);
    }

    static String hex(byte[] b) {
        return HexFormat.of().formatHex(b);
    }
    static final String TEXT = "a\u00e4\u0439\u3042\u4e2d\u20ac\uff71z\nb\u00fc\u4e00";

    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory("cs");
        Path f = dir.resolve("f");
        for (String n : new String[] {"windows-1252", "KOI8-R", "Big5", "GB18030", "Shift_JIS", "EUC-JP", "ISO-2022-JP", "ISO-2022-KR", "x-UTF-16LE-BOM", "UTF-32",
                "IBM037", "x-IBM930", "x-ISO-2022-CN-GB", "CESU-8", "x-MacRoman", "UTF-8", "UTF-16", "ISO-2022-CN", "x-JISAutoDetect", "x-ISCII91",
                        "x-Big5-HKSCS-2001"}) {
            Charset c = Charset.forName(n);
            System.out.println("== " + n);
            t("bytes", () -> hex(TEXT.getBytes(n)) + " " + hex(TEXT.getBytes(c)));
            byte[] b = c.canEncode() ? TEXT.getBytes(n) : TEXT.getBytes("EUC-JP");
            t("string", () -> new String(b, n) + new String(b, 1, b.length - 2, c));
            t("print", () -> {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                PrintStream p = new PrintStream(o, true, n);
                p.print(TEXT);
                p.println('\u4e2d');
                p.printf("%s", TEXT);
                p.append("\u00e4");
                return hex(o.toByteArray()) + o.toString(n) + o.toString(c);
            });
            t("writer", () -> {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                PrintWriter p = new PrintWriter(o, true, c);
                p.println(TEXT);
                p.print("x");
                p.close();
                return hex(o.toByteArray());
            });
            t("write strict", () -> {
                Files.writeString(f, TEXT, c);
                return hex(Files.readAllBytes(f));
            });
            t("write strict ascii", () -> {
                Files.writeString(f, "abc\n\nd", c);
                return hex(Files.readAllBytes(f)) + Files.readString(f, c);
            });
            t("write lines", () -> {
                Files.write(f, List.of("ab", "\u4e2d", "\u0439"), c);
                return hex(Files.readAllBytes(f)) + Files.readAllLines(f, c);
            });
            Files.write(f, b);
            t("read", () -> Files.readString(f, c));
            t("lines", () -> Files.readAllLines(f, c));
            t("stream", () -> {
                try (Stream<String> s = Files.lines(f, c)) {
                    return s.collect(Collectors.toList());
                }
            });
            t("reader", () -> {
                try (BufferedReader r = Files.newBufferedReader(f, c)) {
                    return r.readLine() + "|" + r.readLine() + "|" + r.readLine();
                }
            });
            t("file reader", () -> {
                try (FileReader r = new FileReader(f.toFile(), c)) {
                    char[] x = new char[99];
                    int k = r.read(x);
                    return r.getEncoding() + new String(x, 0, k);
                }
            });
            t("file writer", () -> {
                try (FileWriter w = new FileWriter(f.toFile(), c, false)) {
                    w.write(TEXT);
                    w.append('\u3042');
                }
                try (FileWriter w = new FileWriter(f.toFile(), c, true)) {
                    w.write(TEXT, 1, 5);
                }
                return hex(Files.readAllBytes(f));
            });
            Files.write(f, b);
            t("scanner", () -> {
                Scanner s = new Scanner(f, n);
                StringBuilder o = new StringBuilder();
                while (s.hasNextLine()) o.append(s.nextLine()).append('|');
                return o + "" + s.ioException();
            });
            t("scanner stream", () -> {
                Scanner s = new Scanner(new ByteArrayInputStream(b), c);
                return s.next() + "|" + s.next();
            });
            t("formatter", () -> {
                try (Formatter p = new Formatter(f.toFile(), n)) {
                    p.format("%5s|%d", "\u4e2d", 12);
                }
                return hex(Files.readAllBytes(f));
            });
            t("print file", () -> {
                try (PrintWriter p = new PrintWriter(f.toFile(), n)) {
                    p.print(TEXT);
                }
                return hex(Files.readAllBytes(f));
            });
            t("url", () -> {
                String s = URLEncoder.encode("a b&" + TEXT, n);
                return s + " " + URLDecoder.decode(s, n) + " " + URLDecoder.decode("%a4%a2+x%e4%b8%ad", c);
            });
            t("channel", () -> {
                try (FileChannel h = FileChannel.open(f, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING); Writer w = Channels.newWriter(h, n)) {
                    w.write(TEXT);
                }
                try (FileChannel h = FileChannel.open(f); Reader r = Channels.newReader(h, n)) {
                    char[] x = new char[99];
                    int k = r.read(x);
                    return hex(Files.readAllBytes(f)) + new String(x, 0, k);
                }
            });
            t("zip", () -> {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                try (ZipOutputStream z = new ZipOutputStream(o, c)) {
                    ZipEntry e = new ZipEntry("n\u00e4\u3042");
                    e.setTime(1000000000000L);
                    e.setComment("\u4e2d");
                    z.putNextEntry(e);
                    z.write(65);
                    z.closeEntry();
                    z.setComment("\u00fc");
                }
                Files.write(f, o.toByteArray());
                String s = "" + o.size();
                try (ZipFile z = new ZipFile(f.toFile(), c)) {
                    for (ZipEntry e : Collections.list(z.entries())) s += e.getName() + e.getComment() + z.getEntry(e.getName()).getSize();
                    s += z.getComment();
                }
                try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(o.toByteArray()), c)) {
                    s += z.getNextEntry().getName();
                }
                return s;
            });
            t("log", () -> {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                StreamHandler h = new StreamHandler(o, new SimpleFormatter() {
                    @Override public String format(LogRecord r) {
                        return r.getMessage();
                    }
                });
                h.setEncoding(n);
                h.publish(new LogRecord(Level.INFO, TEXT));
                h.close();
                return h.getEncoding() + hex(o.toByteArray()) + new XMLFormatter().getHead(h).replaceAll("\\s+", " ");
            });
            t("whole", () -> {
                CharBuffer x = c.decode(ByteBuffer.wrap(b));
                ByteBuffer y = c.encode(TEXT);
                byte[] z = new byte[y.remaining()];
                y.get(z);
                return x + hex(z);
            });
        }
        Files.delete(f);
        Files.delete(dir);
    }
}
