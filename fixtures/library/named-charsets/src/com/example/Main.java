package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.CRC32;

/**
 * Every charset of Java: what it says about itself, and what becomes of a part of all pairs of bytes and of all
 * characters. `scripts/library.sh` compares the tables themselves with Java.
 */
public final class Main {
    private static long sum(String text) {
        CRC32 sum = new CRC32();
        for (int i = 0; i < text.length(); i++) {
            sum.update(text.charAt(i) >> 8);
            sum.update(text.charAt(i));
        }
        return sum.getValue();
    }

    private static long sum(byte[] bytes) {
        CRC32 sum = new CRC32();
        sum.update(bytes);
        return sum.getValue();
    }

    private static byte[] pairs(int first) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (int i = first; i < 0x10000; i += 13) {
            bytes.write(i >> 8);
            bytes.write(i);
            if (i % 32 == 0) bytes.write('\n');
        }
        return bytes.toByteArray();
    }

    private static String characters() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 0x30000; i += i < 0x3000 ? 3 : 17) {
            text.appendCodePoint(i);
            if (i % 32 == 0) text.append('a');
        }
        return text.toString();
    }

    private static String read(byte[] bytes, Charset charset) throws IOException {
        Reader reader = new InputStreamReader(new ByteArrayInputStream(bytes) {
            @Override
            public synchronized int read(byte[] to, int off, int len) {
                return super.read(to, off, Math.min(len, 7));
            }
        }, charset);
        StringBuilder text = new StringBuilder();
        char[] part = new char[5];
        for (int n; (n = reader.read(part)) >= 0;) text.append(part, 0, n);
        return text.toString();
    }

    private static byte[] write(String text, Charset charset) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (Writer writer = new OutputStreamWriter(bytes, charset)) {
            for (int i = 0; i < text.length(); i += 9) writer.write(text, i, Math.min(9, text.length() - i));
        }
        return bytes.toByteArray();
    }

    public static void main(String[] args) throws IOException {
        byte[] high = pairs(0x8000);
        byte[] some = Arrays.copyOf(high, 600);
        String characters = characters();
        String few = characters.substring(0x40, 0x240);
        System.out.println(Charset.availableCharsets().size());
        for (Charset charset : Charset.availableCharsets().values()) {
            String name = charset.name();
            System.out.println(name + " " + charset.displayName() + " " + charset.isRegistered() + " " + charset.canEncode());
            boolean isFound = Charset.forName(name) == charset && Charset.forName(name.toLowerCase(Locale.ROOT)) == charset && Charset.isSupported(name);
            for (String alias : charset.aliases()) isFound &= Charset.forName(alias) == charset;
            StringBuilder contained = new StringBuilder();
            for (Charset other : Charset.availableCharsets().values()) if (charset.contains(other)) contained.append(' ').append(other);
            System.out.println("  " + isFound + " " + charset.aliases() + " " + (contained.length() < 200 ? contained : contained.length()));
            CharsetDecoder decoder = charset.newDecoder();
            System.out.println("  " + decoder.averageCharsPerByte() + " " + decoder.maxCharsPerByte() + " " + decoder.isAutoDetecting());
            System.out.println("  " + sum(new String(high, charset)) + " " + sum(read(some, charset)));
            if (!charset.canEncode()) {
                try {
                    System.out.println(charset.newEncoder());
                } catch (UnsupportedOperationException e) {
                    System.out.println("  " + e);
                }
                continue;
            }
            CharsetEncoder encoder = charset.newEncoder();
            System.out.println("  " + encoder.averageBytesPerChar() + " " + encoder.maxBytesPerChar() + " " + Arrays.toString(encoder.replacement()));
            byte[] bytes = characters.getBytes(charset);
            System.out.println("  " + bytes.length + " " + sum(bytes) + " " + sum(new String(bytes, charset)) + " " + sum(write(few, charset)));
            System.out.println("  " + encoder.canEncode('\u00E9') + encoder.canEncode('\u0416') + encoder.canEncode("\u4E2D\u3042") + encoder.canEncode('\uD800'));
        }
    }
}
