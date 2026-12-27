package java.net;

import java.io.UnsupportedEncodingException;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Objects;

public class URLDecoder {
    private URLDecoder() {}

    @Deprecated
    public static String decode(String s) {
        return decode(s, Charset.defaultCharset());
    }

    public static String decode(String s, String enc) throws UnsupportedEncodingException {
        if (enc.isEmpty()) throw new UnsupportedEncodingException("URLDecoder: empty string enc parameter");
        try {
            return decode(s, Charset.forName(enc));
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            throw new UnsupportedEncodingException(enc);
        }
    }

    public static String decode(String s, Charset charset) {
        Objects.requireNonNull(charset, "Charset");
        int length = s.length();
        StringBuilder decoded = null;
        int i = 0;
        while (i < length) {
            char c = s.charAt(i);
            if (c != '+' && c != '%') {
                if (decoded != null) decoded.append(c);
                i++;
                continue;
            }
            if (decoded == null) decoded = new StringBuilder(length).append(s, 0, i);
            if (c == '+') {
                decoded.append(' ');
                i++;
                continue;
            }
            byte[] bytes = new byte[(length - i) / 3];
            int count = 0;
            while (i + 2 < length && s.charAt(i) == '%') {
                bytes[count++] = (byte) hex(s, i + 1);
                i += 3;
            }
            if (i < length && s.charAt(i) == '%') throw new IllegalArgumentException("URLDecoder: Incomplete trailing escape (%) pattern");
            decoded.append(new String(bytes, 0, count, charset));
        }
        return decoded == null ? s : decoded.toString();
    }

    /** Two digits, or a digit after a sign as `Integer.parseInt` takes it. */
    private static int hex(String s, int at) {
        int value;
        try {
            value = Integer.parseInt(s, at, at + 2, 16);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("URLDecoder: Illegal hex characters in escape (%) pattern - " + e.getMessage());
        }
        if (value < 0) throw new IllegalArgumentException("URLDecoder: Illegal hex characters in escape (%) pattern - negative value");
        return value;
    }
}
