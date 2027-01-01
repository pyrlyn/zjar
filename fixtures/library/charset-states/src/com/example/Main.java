package com.example;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.zip.CRC32;

/** Charsets in which bytes change the meaning of those after them, with little room, wrong text, and other replacements. */
public final class Main {
    private static final String[] NAMES = {
        "ISO-2022-JP", "ISO-2022-JP-2", "x-windows-50220", "x-windows-50221", "x-windows-iso2022jp", "ISO-2022-KR", "ISO-2022-CN", "x-ISO-2022-CN-GB", "x-ISO-2022-CN-CNS",
        "x-IBM930", "x-IBM1364", "x-JISAutoDetect", "x-ISCII91", "GB18030", "x-SJIS_0213", "x-MS950-HKSCS", "x-EUC-TW",
    };
    private static final String[] PIECES = {
        "\016", "\017", "\033(B", "\033(J", "\033(I", "\033$B", "\033x", "\033(x", "\033$x", "\033$(D", "\033$(x", "\200", "~", "0!", "\n", "\033$)A", "\033$)G", "\033$)C",
        "\033N0!", "\033O!D", "\033$*H", "\033$+I", "\033", "\u0082\u00A0", "\u00A4\u00A2", "\u00B1", "\u00A1", "\u00E9", "\u00E8", "\u00EF", "\u00810\u00810", "\u008E\u00A2",
    };
    private static final String[] TEXTS = {
        "\u0E01", "A\u0E01A", "\u4E00\u0E01A", "\uFF71\u0E01\uFF71", "\u00A5\u0E01", "\uD83D", "A\uD83DA", "\u4E00\uD83DA", "\uD83D\uDE00", "\uFF71\uD83D\uDE00", "\uDC00\u0E01",
        "\u4E00\n\u4E00", "\uAC00a\uAC00", "\u304B\u309A\u304B", "\u00CA\u0304", "\u0915\u0958\u094D\u200C", "\uD840\uDC0B\u4E00",
    };

    private static final CRC32 SUM = new CRC32();

    private static void add(String text) {
        for (int i = 0; i < text.length(); i++) {
            SUM.update(text.charAt(i) >> 8);
            SUM.update(text.charAt(i));
        }
    }

    private static void close(String what) {
        System.out.println(what + " " + SUM.getValue());
        SUM.reset();
    }

    private static String shown(CharSequence text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) out.append(i == 0 ? "" : " ").append(Integer.toHexString(text.charAt(i)));
        return out.toString();
    }

    private static String latin(ByteBuffer bytes) {
        return new String(bytes.array(), 0, bytes.position(), StandardCharsets.ISO_8859_1);
    }

    private static String decoded(CharsetDecoder decoder, String input, int room, boolean isEnd) {
        ByteBuffer in = ByteBuffer.wrap(input.getBytes(StandardCharsets.ISO_8859_1));
        CharBuffer out = CharBuffer.allocate(room);
        CoderResult result = decoder.reset().decode(in, out, isEnd);
        String answer = in.position() + " " + result;
        if (isEnd && result.isUnderflow()) answer += " " + decoder.flush(out);
        out.flip();
        if (decoder.isAutoDetecting()) answer += decoder.isCharsetDetected() ? " " + decoder.detectedCharset() : " unknown";
        return answer + " " + shown(out);
    }

    private static void decode(Charset charset) throws Exception {
        Random random = new Random(7);
        for (int i = 0; i < 2000; i++) {
            StringBuilder input = new StringBuilder();
            for (int n = random.nextInt(7); n > 0; n--) input.append(PIECES[random.nextInt(PIECES.length)]);
            add(decoded(charset.newDecoder(), input.toString(), random.nextInt(3) == 0 ? random.nextInt(6) : 30, random.nextInt(3) > 0));
            CharsetDecoder lenient = charset.newDecoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE).replaceWith("?");
            add(lenient.decode(ByteBuffer.wrap(input.toString().getBytes(StandardCharsets.ISO_8859_1))).toString());
        }
        close(charset + " decoded");
    }

    private static void encode(Charset charset, byte[] replacement) {
        CharsetEncoder encoder = charset.newEncoder();
        if (replacement != null) {
            try {
                encoder.replaceWith(replacement);
            } catch (IllegalArgumentException e) {
                System.out.println("  " + shown(new String(replacement, StandardCharsets.ISO_8859_1)) + ": " + e.getMessage());
                return;
            }
        }
        for (CodingErrorAction action : new CodingErrorAction[] {CodingErrorAction.REPORT, CodingErrorAction.REPLACE, CodingErrorAction.IGNORE}) {
            encoder.onMalformedInput(action).onUnmappableCharacter(CodingErrorAction.REPLACE);
            for (String text : TEXTS) {
                for (int room = 0; room < 20; room++) {
                    CharBuffer in = CharBuffer.wrap(text);
                    ByteBuffer out = ByteBuffer.allocate(room);
                    CoderResult result = encoder.reset().encode(in, out, true);
                    String answer = in.position() + " " + result;
                    if (result.isUnderflow()) answer += " " + encoder.flush(out);
                    add(answer + " " + latin(out));
                }
            }
        }
        close("  " + (replacement == null ? "encoded" : shown(new String(replacement, StandardCharsets.ISO_8859_1))));
    }

    public static void main(String[] args) throws Exception {
        // The sequence for the third plane also takes back the one before it.
        for (String input : new String[] {"\033$)G\0160!", "\033$)G\033$*H\0160!", "\033$)G\016\033$+I0!"})
            System.out.println(shown(new String(input.getBytes(StandardCharsets.ISO_8859_1), "ISO-2022-CN")));
        for (String name : NAMES) {
            Charset charset = Charset.forName(name);
            decode(charset);
            if (!charset.canEncode()) continue;
            for (byte[] replacement : new byte[][] {null, {'?'}, {'0', '!'}, {'a', 'b'}, {27, '(', 'B', '?'}}) encode(charset, replacement);
        }
        CharsetDecoder japanese = Charset.forName("x-JISAutoDetect").newDecoder();
        try {
            japanese.detectedCharset();
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(decoded(Charset.forName("ISO-2022-JP").newDecoder(), "a\033$B0!0\"\033(Bb", 9, true));
        System.out.println(decoded(japanese, "a\u0082\u00A0\u0082\u00A2", 9, true));
        System.out.println(decoded(japanese, "a\u00A4\u00A2\u00A4\u00A4", 9, true));
        System.out.println(decoded(japanese, "a\033$B0!", 9, true));
        System.out.println(decoded(Charset.forName("x-ISCII91").newDecoder(), "\u00B3\u00E8\u00E8\u00A1\u00E9\u00A1", 9, true));
    }
}
