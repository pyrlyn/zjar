package java.net;

import java.io.UnsupportedEncodingException;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Objects;

public class URLEncoder {
    private static final String DIGITS = "0123456789ABCDEF";

    private URLEncoder() {}

    @Deprecated
    public static String encode(String s) {
        return encode(s, Charset.defaultCharset());
    }

    public static String encode(String s, String enc) throws UnsupportedEncodingException {
        if (enc == null) throw new NullPointerException("charsetName");
        try {
            return encode(s, Charset.forName(enc));
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            throw new UnsupportedEncodingException(enc);
        }
    }

    private static boolean stays(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '-' || c == '_' || c == '.' || c == '*' || c == ' ';
    }

    public static String encode(String s, Charset charset) {
        Objects.requireNonNull(charset, "charset");
        StringBuilder encoded = null;
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (stays(c)) {
                if (c == ' ') {
                    if (encoded == null) encoded = new StringBuilder(s.length() + 16).append(s, 0, i);
                    c = '+';
                }
                if (encoded != null) encoded.append(c);
                i++;
                continue;
            }
            if (encoded == null) encoded = new StringBuilder(s.length() + 16).append(s, 0, i);
            // Characters next to each other are encoded together, which matters in UTF-16.
            int end = i;
            while (end < s.length() && !stays(s.charAt(end))) end++;
            for (byte value : s.substring(i, end).getBytes(charset)) encoded.append('%').append(DIGITS.charAt(value >> 4 & 15)).append(DIGITS.charAt(value & 15));
            i = end;
        }
        return encoded == null ? s : encoded.toString();
    }
}
