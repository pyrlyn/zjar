package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Random;

/** Random bytes and texts for all encoders and decoders of Base64. */
public class Main {
    interface F {
        Object f() throws Exception;
    }

    static String s(Object o) {
        if (o instanceof byte[]) return Arrays.toString((byte[]) o);
        if (o instanceof ByteBuffer) {
            ByteBuffer b = (ByteBuffer) o;
            return b + Arrays.toString(b.array());
        }
        return String.valueOf(o);
    }

    static void p(String n, F f) {
        String r;
        try {
            r = s(f.f());
        } catch (Exception e) {
            r = e.toString();
        }
        System.out.println(n + " " + r);
    }

    static byte[] all(InputStream in, Random r) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[20];
        for (;;) {
            int n = r.nextInt(3);
            if (n == 0) {
                int c = in.read();
                if (c < 0) break;
                o.write(c);
            } else {
                int len = 1 + r.nextInt(19);
                int c = in.read(b, 1, len);
                if (c < 0) break;
                o.write(b, 1, c);
            }
        }
        return o.toByteArray();
    }

    public static void main(String[] args) {
        int from = 0, to = 250;
        Base64.Encoder[] es = {Base64.getEncoder(), Base64.getUrlEncoder(), Base64.getMimeEncoder(), Base64.getMimeEncoder(9, new byte[] {'\n'}), Base64.getMimeEncoder(4,
                new byte[0]), Base64.getMimeEncoder(3, new byte[] {'!'}), Base64.getMimeEncoder(12, "\r\n ".getBytes()).withoutPadding(), Base64.getEncoder().withoutPadding(),
                Base64.getUrlEncoder().withoutPadding()};
        Base64.Decoder[] ds = {Base64.getDecoder(), Base64.getUrlDecoder(), Base64.getMimeDecoder()};
        p("same", () -> Base64.getEncoder() == Base64.getEncoder());
        p("same", () -> es[7].withoutPadding() == es[7]);
        p("sep", () -> Base64.getMimeEncoder(8, new byte[] {'\n', 'a'}));
        p("sep", () -> Base64.getMimeEncoder(0, new byte[] {'='}) == null);
        p("sep", () -> Base64.getMimeEncoder(8, null));
        p("sep", () -> Base64.getMimeEncoder(8, new byte[] {-3}) == null);
        p("sep", () -> Base64.getMimeEncoder(2, new byte[] {'\n'}) == Base64.getEncoder());
        p("null", () -> es[0].encode((byte[]) null));
        p("null", () -> es[0].encodeToString(null));
        p("null", () -> es[0].wrap(null));
        p("null", () -> ds[0].wrap(null));
        p("null", () -> ds[0].decode((String) null));
        p("null", () -> ds[0].decode((byte[]) null));
        p("null", () -> es[0].encode((ByteBuffer) null));
        p("null", () -> ds[0].decode((ByteBuffer) null));
        p("null", () -> ds[0].decode(new byte[0], null));
        p("null", () -> es[0].encode(new byte[0], null));
        String chars = "AZaz09+/-_==\r\n !\u00e9";
        for (int seed = from; seed < to; seed++) {
            Random r = new Random(seed);
            int n = r.nextInt(r.nextInt(10) == 0 ? 200 : 12);
            byte[] b = new byte[n];
            r.nextBytes(b);
            int e = r.nextInt(es.length);
            Base64.Encoder en = es[e];
            p(seed + " enc" + e, () -> en.encodeToString(b));
            p(seed + " into", () -> {
                byte[] d = new byte[r.nextInt(n * 2 + 2)];
                return en.encode(b, d) + s(d);
            });
            p(seed + " buf", () -> {
                ByteBuffer x = r.nextBoolean() ? ByteBuffer.wrap(b, n / 3, n - n / 3) : ByteBuffer.wrap(b).asReadOnlyBuffer();
                return s(en.encode(x)) + x;
            });
            p(seed + " out", () -> {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                OutputStream w = en.wrap(o);
                for (int i = 0; i < n;) {
                    int c = Math.min(n - i, r.nextInt(9));
                    if (c == 0) w.write(b[i++]);
                    else w.write(b, i, c);
                    i += c;
                }
                if (r.nextInt(4) == 0) w.flush();
                String mid = o.toString("ISO-8859-1");
                w.close();
                w.close();
                return mid + "|" + o.toString("ISO-8859-1");
            });
            for (int k = 0; k < 6; k++) {
                byte[] t = k == 0 ? en.encode(b) : new byte[r.nextInt(k < 4 ? 10 : 40)];
                if (k > 0) for (int i = 0; i < t.length; i++) t[i] = (byte)(r.nextInt(k < 4 ? 6 : 12) == 0 ? chars.charAt(r.nextInt(chars.length())) : (char)('a' + r.nextInt(26)));
                if (k == 0 && t.length > 0 && r.nextInt(3) == 0) t[r.nextInt(t.length)] = (byte) chars.charAt(r.nextInt(chars.length()));
                if (k > 1 && k % 2 == 0) for (int i = Math.max(0, t.length - 1 - r.nextInt(3)); i < t.length; i++) t[i] = '=';
                int d = r.nextInt(3);
                Base64.Decoder de = ds[d];
                String name = seed + " dec" + d + " " + new String(t, java.nio.charset.StandardCharsets.ISO_8859_1).replace('\r', '~').replace('\n', '~') + " ";
                p(name, () -> de.decode(t));
                p(name, () -> {
                    byte[] x = new byte[r.nextInt(t.length + 2)];
                    return de.decode(t, x) + s(x);
                });
                ByteBuffer bb = ByteBuffer.wrap(t);
                p(name, () -> de.decode(bb));
                p(name, () -> bb);
                p(name, () -> all(de.wrap(new ByteArrayInputStream(t)), r));
            }
        }
        p("closed", () -> {
            OutputStream o = es[0].wrap(new ByteArrayOutputStream());
            o.close();
            o.write(1);
            return 1;
        });
        p("closed", () -> {
            InputStream o = ds[0].wrap(new ByteArrayInputStream(new byte[4]));
            o.close();
            return o.read();
        });
        p("closed", () -> {
            InputStream o = ds[0].wrap(new ByteArrayInputStream(new byte[4]));
            o.close();
            return o.available();
        });
        p("bounds", () -> {
            OutputStream o = es[0].wrap(new ByteArrayOutputStream());
            o.write(new byte[3], 1, 3);
            return 1;
        });
        p("bounds", () -> {
            InputStream o = ds[0].wrap(new ByteArrayInputStream(new byte[4]));
            return o.read(new byte[3], 1, 3);
        });
        p("ended", () -> {
            InputStream o = ds[0].wrap(new ByteArrayInputStream("AA==".getBytes()));
            o.read(new byte[9]);
            return o.read(new byte[3], 1, 3);
        });
        p("ended", () -> {
            InputStream o = ds[0].wrap(new ByteArrayInputStream("AA==".getBytes()));
            o.read(new byte[9]);
            o.close();
            return o.read(new byte[3], 1, 0);
        });
        p("closed", () -> {
            InputStream o = ds[0].wrap(new ByteArrayInputStream("AA==".getBytes()));
            o.close();
            return o.read(new byte[3], 1, 9);
        });
        p("zero", () -> {
            InputStream o = ds[0].wrap(new ByteArrayInputStream("AAAA".getBytes()));
            return o.read(new byte[3], 1, 0) + " " + o.available() + o.read(new byte[9]) + o.read() + o.read(new byte[1], 0, 0) + o.available();
        });
    }
}
