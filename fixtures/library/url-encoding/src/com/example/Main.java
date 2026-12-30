package com.example;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Random;

public class Main {
    static final String[] PIECES = {
        "a", "Z9", " ", "+", "%", "%41", "%4", "%zz", "%-1", "%+1", "%e2%82%ac", "%ff", "\u00e9", "\u20ac", "\ud83d\ude00", "\ud83d", "\ude00", "-_.*",
        "~!'()", "/?&=", "\n"
    };

    static void print(Object it) {
        StringBuilder out = new StringBuilder();
        for (char c : it.toString().toCharArray()) {
            if (c < 32 || c > 126) out.append("\\u").append(Integer.toHexString(c));
            else out.append(c);
        }
        System.out.println(out);
    }

    public static void main(String[] args) throws UnsupportedEncodingException {
        Random random = new Random(777);
        Charset[] charsets = {
            StandardCharsets.UTF_8, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_16, StandardCharsets.UTF_16LE, StandardCharsets.US_ASCII
        };
        for (int i = 0; i < 1500; i++) {
            StringBuilder parts = new StringBuilder();
            for (int left = random.nextInt(6); left > 0; left--) parts.append(PIECES[random.nextInt(PIECES.length)]);
            String text = parts.toString();
            Charset charset = charsets[random.nextInt(charsets.length)];
            String encoded = URLEncoder.encode(text, charset);
            print(text + " | " + encoded + (encoded == text) + " | " + URLDecoder.decode(encoded, charset));
            try {
                String decoded = URLDecoder.decode(text, charset.name());
                print(decoded + (decoded == text));
            } catch (IllegalArgumentException e) {
                print(e);
            }
        }
        old();
        for (String name : new String[] {"nope", "", "a b", null}) {
            try {
                print(URLEncoder.encode("a%", name));
            } catch (Exception e) {
                print(e);
            }
            try {
                print(URLDecoder.decode("a%41", name));
            } catch (Exception e) {
                print(e);
            }
        }
        Runnable[] calls = {
            () -> URLEncoder.encode(null, StandardCharsets.UTF_8), () -> URLDecoder.decode(null, StandardCharsets.UTF_8),
            () -> URLEncoder.encode("a", (Charset) null), () -> URLDecoder.decode("a", (Charset) null)
        };
        for (Runnable call : calls) {
            try {
                call.run();
                print("nothing");
            } catch (NullPointerException e) {
                print(e);
            }
        }
    }

    @SuppressWarnings("deprecation")
    static void old() {
        print(URLEncoder.encode("a b\u20ac") + URLDecoder.decode("a+b%E2%82%AC"));
    }
}
