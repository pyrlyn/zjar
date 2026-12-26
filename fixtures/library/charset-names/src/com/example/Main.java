package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Arrays;
import java.util.Formatter;
import java.util.Locale;
import java.util.Scanner;
import java.util.Set;

/** Charsets by their names, and names that are none. The bytes themselves are in `strings/bytes`. */
public final class Main {
    private interface Call {
        Object get() throws Exception;
    }

    private static final Charset[] ALL = {
        StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_8, StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE, StandardCharsets.UTF_16,
    };

    private static void show(String name, Call call) {
        try {
            System.out.println(name + ": " + call.get());
        } catch (Exception e) {
            System.out.println(name + " ! " + e + " / " + e.getCause());
        }
    }

    private static OutputStream sink() {
        return new ByteArrayOutputStream();
    }

    private static InputStream source() {
        return new ByteArrayInputStream(new byte[] {'4', '2'});
    }

    private static void ask(String name) {
        System.out.println("<" + name + ">");
        show("forName", () -> Charset.forName(name));
        show("isSupported", () -> Charset.isSupported(name));
        show("getBytes", () -> Arrays.toString("aé€".getBytes(name)));
        show("String", () -> new String(new byte[] {'a', 'b'}, name).length());
        show("part", () -> new String(new byte[] {'a', 'b', 'c', 'd'}, 1, 2, name).length());
        show("reader", () -> new InputStreamReader(source(), name).getEncoding());
        show("writer", () -> new OutputStreamWriter(sink(), name).getEncoding());
        show("PrintStream", () -> new PrintStream(sink(), false, name).checkError());
        show("toString", () -> new ByteArrayOutputStream().toString(name));
        show("Formatter", () -> new Formatter(sink(), name).out() != null);
        show("Formatter", () -> new Formatter(sink(), name, Locale.UK).locale());
        show("Scanner", () -> new Scanner(source(), name).hasNext());
    }

    private static String turned(String name) {
        StringBuilder out = new StringBuilder();
        for (char c : name.toCharArray()) out.append(Character.isUpperCase(c) ? Character.toLowerCase(c) : Character.toUpperCase(c));
        return out.toString();
    }

    private static void known() throws IOException {
        for (Charset charset : ALL) {
            Set<String> aliases = charset.aliases();
            System.out.println(charset + " " + aliases + " " + (aliases == charset.aliases()));
            for (String alias : aliases) {
                if (Charset.forName(alias) != charset || Charset.forName(turned(alias)) != charset || !Charset.isSupported(alias)) System.out.println("not " + alias);
            }
            System.out.println(Charset.forName(charset.name()) == charset);
            for (Charset other : ALL) System.out.print(charset.contains(other) + " ");
            System.out.println();
            InputStreamReader reader = new InputStreamReader(source(), charset);
            OutputStreamWriter writer = new OutputStreamWriter(sink(), charset);
            System.out.print(reader.getEncoding() + " " + writer.getEncoding());
            reader.read();
            writer.write("a");
            writer.flush();
            System.out.println(" " + reader.getEncoding() + " " + writer.getEncoding());
            reader.close();
            writer.close();
            System.out.println(reader.getEncoding() + " " + writer.getEncoding());
            show("contains null", () -> charset.contains(null));
        }
        show("add", () -> StandardCharsets.UTF_8.aliases().add("x"));
        System.out.println(new InputStreamReader(System.in).getEncoding() + " " + new OutputStreamWriter(System.out).getEncoding());
    }

    private static void order() {
        show("bytes", () -> new String(null, "nope"));
        show("bytes", () -> new String((byte[]) null, (String) null));
        show("range", () -> new String(new byte[1], 2, 3, "nope"));
        show("range", () -> new String(new byte[1], 2, 3, (String) null));
        show("range", () -> new String(new byte[1], 2, 3, "latin1"));
        show("null part", () -> new String((byte[]) null, 0, 0, "UTF-8"));
        show("reader", () -> new InputStreamReader(null, "nope"));
        show("reader", () -> new InputStreamReader(null, (String) null));
        show("writer", () -> new OutputStreamWriter(null, "nope"));
        show("stream", () -> new PrintStream((OutputStream) null, true, "nope"));
        show("stream", () -> new PrintStream((OutputStream) null, true, (String) null));
        show("scanner", () -> new Scanner((InputStream) null, "nope"));
        show("scanner", () -> new Scanner((InputStream) null, "UTF-8"));
        show("formatter", () -> new Formatter((OutputStream) null, "nope"));
        show("formatter", () -> new Formatter(sink(), "nope", null));
    }

    private static void exceptions() {
        show("unsupported", () -> new UnsupportedCharsetException(null).getCharsetName());
        show("unsupported", () -> new UnsupportedCharsetException("q"));
        show("illegal", () -> new IllegalCharsetNameException("q").getCharsetName());
        show("illegal", () -> new IllegalCharsetNameException(null));
        show("encoding", () -> new UnsupportedEncodingException());
        show("encoding", () -> new UnsupportedEncodingException("x").getMessage());
        System.out.println((Object) new UnsupportedCharsetException("q") instanceof IllegalArgumentException);
    }

    public static void main(String[] args) throws IOException {
        known();
        for (String name : new String[] {
            "utf-8", "uTf8", "UTF_8", "latin1", "Ascii", "nope", "", " ", "a b", "-a", "a-", ".x", "_x", ":", "é", "x+y:z", "+x", null, "UTF-8 ", "İ", "UnicodeBig", "utf-16", "UTF-16LE", "\u212Aoi8-r", "9",
        }) ask(name);
        order();
        exceptions();
        PrintStream out = new PrintStream(System.out, true, "ISO-8859-1");
        out.println("é€".length() + " é".length());
    }
}
