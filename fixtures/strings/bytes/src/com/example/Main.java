package com.example;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Text to bytes and back, also what is not valid. */
public class Main {
    private static final Charset[] ALL = {
        StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_8,
        StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE, StandardCharsets.UTF_16,
    };

    private static final String[] TEXTS = {
        "", "a", "\0\177\200\377", "\u07ff\u0800\uffff\u0100", "\ud83d\ude00", "\ud800\udc00\udbff\udfff",
        "\ud83d", "\ude00x", "x\ud83d", "\ud83d\ud83d\ude00", "\ud83dx", "\ufeffa", "\ufffe",
    };

    private static final int[][] BYTES = {
        {}, {0x41}, {0xfe, 0xff, 0, 0x41}, {0xff, 0xfe, 0x41, 0}, {0, 0x41, 1}, {0xfe, 0xff}, {0xff, 0xfe}, {0xfe}, {0xfe, 0x41, 0, 0x42}, {0xff, 0xff, 0, 0x41},
        // Halves of surrogate pairs.
        {0xd8, 0x3d, 0xde, 0}, {0xd8, 0x3d}, {0xd8, 0x3d, 0, 0x41}, {0xde, 0, 0, 0x41}, {0xd8, 0x3d, 0xde}, {0xd8, 0x3d, 0xd8, 0x3d, 0xde, 0},
        {0x3d, 0xd8, 0, 0xde}, {0x3d, 0xd8, 0x41, 0, 0x42, 0}, {0, 0x41, 0xff, 0xfe, 0, 0x42}, {0, 0x41, 0xfe, 0xff},
        // UTF-8 with 2, 3 and 4 bytes, cut off, too long or too large.
        {0xc3, 0xa9, 0x41}, {0xc3}, {0xc3, 0x41}, {0xc0, 0x80}, {0xc1, 0xbf}, {0x80, 0x41},
        {0xe2, 0x82, 0xac, 0x41}, {0xe2, 0x82}, {0xe2, 0x82, 0x41}, {0xe2}, {0xe0, 0x80, 0x80}, {0xe0, 0x9f, 0xbf}, {0xed, 0xa0, 0x80, 0x41}, {0xef, 0xbf, 0xbf},
        {0xf0, 0x9f, 0x98, 0x80, 0x41}, {0xf0, 0x9f, 0x98}, {0xf0, 0x9f, 0x98, 0x41}, {0xf0, 0x9f}, {0xf0, 0x80, 0x80, 0x80}, {0xf4, 0x90, 0x80, 0x80}, {0xf5, 0x80, 0x80, 0x80}, {0xf4, 0x8f, 0xbf, 0xbf},
    };

    private static String units(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            out.append(' ').append(Integer.toHexString(text.charAt(i)));
        }
        return out.toString();
    }

    private static byte[] bytes(int[] values) {
        byte[] bytes = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            bytes[i] = (byte) values[i];
        }
        return bytes;
    }

    public static void main(String[] args) {
        for (Charset charset : ALL) {
            System.out.println(charset);
            for (String text : TEXTS) {
                byte[] bytes = text.getBytes(charset);
                System.out.println(units(text) + " ->" + Arrays.toString(bytes) + units(new String(bytes, charset)));
            }
            for (int[] values : BYTES) {
                System.out.println(Arrays.toString(values) + " ->" + units(new String(bytes(values), charset)));
            }
        }

        // A part, also in the middle of a character.
        byte[] bytes = "a\u00e9\u20ac\ud83d\ude00z".getBytes();
        System.out.println(bytes.length);
        for (int offset = 0; offset <= bytes.length; offset++) {
            for (int count = 0; count <= bytes.length - offset; count++) {
                System.out.println(units(new String(bytes, offset, count)) + units(new String(bytes, offset, count, StandardCharsets.UTF_16)));
            }
        }
        System.out.println(new String(bytes));

        // Neither the string nor the array is shared.
        String text = new String(bytes, 0, 1);
        bytes[0] = 'b';
        text.getBytes()[0] = 'c';
        System.out.println(text + (text == "a") + (text.intern() == "a"));
    }
}
