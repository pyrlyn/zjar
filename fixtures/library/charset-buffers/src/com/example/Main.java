package com.example;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;

/** Random bytes and text through decoders and encoders with buffers of all sizes, in parts. */
public class Main {
    static final Random random = new Random(5);
    static final Charset[] CHARSETS = {StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_8, StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE, StandardCharsets.UTF_16};
    static final CodingErrorAction[] ACTIONS = {CodingErrorAction.REPORT, CodingErrorAction.REPLACE, CodingErrorAction.IGNORE};
    static final int[] LEADS = {0x41, 0x80, 0xBF, 0xC0, 0xC1, 0xC2, 0xDF, 0xE0, 0xE1, 0xED, 0xEF, 0xF0, 0xF1, 0xF4, 0xF5, 0xF8, 0xFC, 0xFE, 0xFF, 0x90, 0x8F, 0xA0, 0x9F, 0xD8, 0xDC, 0};
    static final char[] CHARS = {'a', 'z', '\u007F', '\u0080', '\u00FF', '\u0100', '\u07FF', '\u0800', '\uFFFD', '\uFFFF', '\uFEFF', '\uFFFE', '\uD800', '\uDBFF', '\uDC00', '\uDFFF', '\uD83D', '\uDE00'};

    static byte[] bytes(Charset c) {
        if (random.nextInt(3) == 0) return text().getBytes(c);
        byte[] b = new byte[random.nextInt(12)];
        for (int i = 0; i < b.length; i++) b[i] = (byte) (random.nextInt(4) == 0 ? random.nextInt() : LEADS[random.nextInt(LEADS.length)]);
        return b;
    }

    static String text() {
        StringBuilder s = new StringBuilder();
        for (int i = random.nextInt(8); i > 0; i--) s.append(CHARS[random.nextInt(CHARS.length)]);
        return s.toString();
    }

    static String hex(CharSequence s) {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < s.length(); i++) all.append(Integer.toHexString(s.charAt(i))).append(',');
        return all.toString();
    }

    static String decoded(Charset c) {
        CharsetDecoder d = c.newDecoder().onMalformedInput(ACTIONS[random.nextInt(3)]).onUnmappableCharacter(ACTIONS[random.nextInt(3)]);
        if (random.nextInt(4) == 0) d.replaceWith("?");
        byte[] b = bytes(c);
        ByteBuffer in = ByteBuffer.wrap(b);
        if (random.nextInt(4) == 0) in = in.asReadOnlyBuffer();
        CharBuffer out = CharBuffer.allocate(random.nextInt(9));
        StringBuilder log = new StringBuilder(c + " " + Arrays.toString(b) + d.malformedInputAction());
        try {
            if (random.nextInt(3) == 0) {
                CharBuffer all = d.decode(in);
                return log + " " + hex(all) + all.capacity() + in;
            }
            in.limit(random.nextInt(b.length + 1));
            for (int i = 0; i < 4; i++) {
                boolean end = i > 1 || random.nextInt(8) == 0;
                CoderResult r = d.decode(in, out, end);
                log.append(' ').append(r).append(in.position()).append('>').append(out.position());
                if (r.isOverflow()) {
                    log.append(hex(out.flip()));
                    out.clear();
                }
                if (r.isError()) in.position(in.position() + r.length());
                if (i > 0) in.limit(b.length);
            }
            log.append(d.flush(out)).append(hex(out.flip()));
            if (random.nextInt(8) == 0) d.decode(in, out, false);
        } catch (CharacterCodingException | IllegalStateException e) {
            log.append(e);
        }
        return log.toString();
    }

    static String encoded(Charset c) {
        CharsetEncoder e = c.newEncoder().onMalformedInput(ACTIONS[random.nextInt(3)]).onUnmappableCharacter(ACTIONS[random.nextInt(3)]);
        String text = text();
        StringBuilder log = new StringBuilder(c + " " + hex(text) + e.malformedInputAction() + e.unmappableCharacterAction());
        if (random.nextInt(4) == 0) {
            byte[] with = random.nextInt(3) == 0 ? new byte[random.nextInt(5)] : "!".getBytes(c);
            try {
                e.replaceWith(with);
            } catch (IllegalArgumentException x) {
                log.append(x);
            }
        }
        CharBuffer in = random.nextBoolean() ? CharBuffer.wrap(text) : CharBuffer.wrap(text.toCharArray());
        ByteBuffer out = ByteBuffer.allocate(random.nextInt(12));
        try {
            if (random.nextInt(3) == 0) {
                ByteBuffer all = e.encode(in);
                return log + " " + Arrays.toString(all.array()) + all + in.position();
            }
            in.limit(random.nextInt(text.length() + 1));
            for (int i = 0; i < 4; i++) {
                boolean end = i > 1 || random.nextInt(8) == 0;
                CoderResult r = e.encode(in, out, end);
                log.append(' ').append(r).append(in.position()).append('>').append(out.position());
                if (r.isOverflow()) out.clear();
                if (r.isError()) in.position(in.position() + r.length());
                if (i > 0) in.limit(text.length());
            }
            log.append(e.flush(out)).append(Arrays.toString(out.array()));
            if (random.nextInt(8) == 0) log.append(e.canEncode(text));
            if (random.nextInt(8) == 0) e.encode(in, out, true);
        } catch (CharacterCodingException | IllegalStateException x) {
            log.append(x);
        }
        return log.toString();
    }

    static String streamed(Charset c) throws IOException {
        byte[] b = bytes(c);
        CharsetDecoder d = c.newDecoder().onMalformedInput(ACTIONS[1 + random.nextInt(2)]).replaceWith("" + CHARS[random.nextInt(8)]);
        Reader in = new InputStreamReader(new ByteArrayInputStream(b), d);
        CharBuffer all = random.nextBoolean() ? CharBuffer.allocate(20) : ByteBuffer.allocateDirect(40).asCharBuffer();
        int count;
        while ((count = in.read(all)) > 0) { }
        StringWriter copy = new StringWriter();
        CharBuffer small = CharBuffer.allocate(3);
        Reader again = new StringReader(all.flip().toString());
        while (again.read(small) != -1) {
            copy.append(small.flip());
            small.clear();
        }
        return c + " " + Arrays.toString(b) + d.replacement().codePointAt(0) + " " + count + hex(all) + hex(copy.toString());
    }

    public static void main(String[] args) throws IOException {
        int all = 0;
        for (int round = 0; round < 30000; round++) {
            Charset c = CHARSETS[random.nextInt(CHARSETS.length)];
            String line = switch (random.nextInt(4)) {
                case 0 -> encoded(c);
                case 1 -> streamed(c);
                case 2 -> {
                    ByteBuffer b = c.encode(text());
                    CharBuffer t = c.decode(ByteBuffer.wrap(bytes(c)));
                    yield c + " " + Arrays.toString(b.array()) + b + hex(t) + t.capacity();
                }
                default -> decoded(c);
            };
            all = all * 31 + line.hashCode();
            if (round < 50) System.out.println(line);
            if (round % 1000 == 0) System.out.println(round + " " + all);
        }
        System.out.println(CoderResult.malformedForLength(9) == CoderResult.malformedForLength(9));
        System.out.println(CoderResult.unmappableForLength(2) + " " + CoderResult.OVERFLOW + CoderResult.unmappableForLength(2).isUnmappable());
        for (Runnable r : new Runnable[] {
            () -> CoderResult.OVERFLOW.length(),
            () -> CoderResult.malformedForLength(0),
            () -> StandardCharsets.UTF_8.newDecoder().replaceWith("ab"),
            () -> StandardCharsets.UTF_8.newDecoder().replaceWith(null),
            () -> StandardCharsets.UTF_8.newDecoder().flush(null),
            () -> StandardCharsets.UTF_8.newEncoder().replaceWith(new byte[0]),
            () -> StandardCharsets.UTF_8.newEncoder().replaceWith(new byte[] {-1}),
            () -> StandardCharsets.UTF_8.newDecoder().detectedCharset(),
            () -> StandardCharsets.UTF_8.encode((String) null),
            () -> StandardCharsets.UTF_8.decode(null),
        }) {
            try {
                r.run();
                System.out.println("nothing");
            } catch (RuntimeException e) {
                System.out.println(e);
            }
        }
    }
}
