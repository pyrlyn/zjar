package java.util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

public final class HexFormat {
    private static final HexFormat PLAIN = new HexFormat(false, "", "", "");

    private final boolean upper;
    private final String delimiter;
    private final String prefix;
    private final String suffix;

    private HexFormat(boolean upper, String delimiter, String prefix, String suffix) {
        this.upper = upper;
        this.delimiter = Objects.requireNonNull(delimiter, "delimiter");
        this.prefix = Objects.requireNonNull(prefix, "prefix");
        this.suffix = Objects.requireNonNull(suffix, "suffix");
    }

    public static HexFormat of() {
        return PLAIN;
    }

    public static HexFormat ofDelimiter(String delimiter) {
        return new HexFormat(false, delimiter, "", "");
    }

    public HexFormat withDelimiter(String delimiter) {
        return new HexFormat(upper, delimiter, prefix, suffix);
    }

    public HexFormat withPrefix(String prefix) {
        return new HexFormat(upper, delimiter, prefix, suffix);
    }

    public HexFormat withSuffix(String suffix) {
        return new HexFormat(upper, delimiter, prefix, suffix);
    }

    public HexFormat withUpperCase() {
        return new HexFormat(true, delimiter, prefix, suffix);
    }

    public HexFormat withLowerCase() {
        return new HexFormat(false, delimiter, prefix, suffix);
    }

    public String delimiter() {
        return delimiter;
    }

    public String prefix() {
        return prefix;
    }

    public String suffix() {
        return suffix;
    }

    public boolean isUpperCase() {
        return upper;
    }

    public String formatHex(byte[] bytes) {
        return formatHex(bytes, 0, bytes.length);
    }

    public String formatHex(byte[] bytes, int fromIndex, int toIndex) {
        Objects.requireNonNull(bytes, "bytes");
        Objects.checkFromToIndex(fromIndex, toIndex, bytes.length);
        if (fromIndex == toIndex) return "";
        long length = (toIndex - fromIndex) * (2L + prefix.length() + suffix.length() + delimiter.length()) - delimiter.length();
        if (length > Integer.MAX_VALUE) throw new NegativeArraySizeException("String size is too large: " + length);
        return formatHex(new StringBuilder((int) length), bytes, fromIndex, toIndex).toString();
    }

    public <A extends Appendable> A formatHex(A out, byte[] bytes) {
        return formatHex(out, bytes, 0, bytes.length);
    }

    public <A extends Appendable> A formatHex(A out, byte[] bytes, int fromIndex, int toIndex) {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(bytes, "bytes");
        Objects.checkFromToIndex(fromIndex, toIndex, bytes.length);
        try {
            for (int i = fromIndex; i < toIndex; i++) {
                if (i > fromIndex) out.append(delimiter);
                out.append(prefix);
                toHexDigits(out, bytes[i]);
                out.append(suffix);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
        return out;
    }

    public byte[] parseHex(CharSequence string) {
        return parseHex(string, 0, string.length());
    }

    public byte[] parseHex(CharSequence string, int fromIndex, int toIndex) {
        Objects.requireNonNull(string, "string");
        Objects.checkFromToIndex(fromIndex, toIndex, string.length());
        if (fromIndex != 0 || toIndex != string.length()) string = string.subSequence(fromIndex, toIndex);
        int length = string.length();
        if (length == 0) return new byte[0];
        String between = suffix + delimiter + prefix;
        if (between.isEmpty()) {
            if ((length & 1) != 0) throw new IllegalArgumentException("string length not even: " + length);
        } else if ((length + (long) delimiter.length()) % (2 + between.length()) != 0) {
            throw new IllegalArgumentException("extra or missing delimiters or values consisting of prefix, two hexadecimal digits, and suffix");
        }
        byte[] bytes = new byte[(int) ((length + (long) delimiter.length()) / (2 + between.length()))];
        check(string, 0, prefix);
        check(string, length - suffix.length(), suffix);
        int at = prefix.length();
        for (int i = 0; ; at += between.length()) {
            bytes[i] = (byte) (fromHexDigit(string.charAt(at)) << 4 | fromHexDigit(string.charAt(at + 1)));
            at += 2;
            if (++i == bytes.length) break;
            check(string, at, between);
        }
        return bytes;
    }

    public byte[] parseHex(char[] chars, int fromIndex, int toIndex) {
        Objects.requireNonNull(chars, "chars");
        Objects.checkFromToIndex(fromIndex, toIndex, chars.length);
        return parseHex(new String(chars, fromIndex, toIndex - fromIndex));
    }

    /** Fails if the text is not there. */
    private static void check(CharSequence string, int index, String text) {
        for (int i = 0; i < text.length(); i++) {
            if (string.charAt(index + i) != text.charAt(i)) {
                CharSequence found = string.subSequence(index, index + text.length());
                throw new IllegalArgumentException("found: \"" + found + "\", expected: \"" + text + "\", index: " + index + " ch: " + Integer.toString(string.charAt(index + i)));
            }
        }
    }

    public char toLowHexDigit(int value) {
        return digit(value & 15);
    }

    public char toHighHexDigit(int value) {
        return digit(value >> 4 & 15);
    }

    private char digit(int value) {
        return (char) (value < 10 ? '0' + value : (upper ? 'A' : 'a') - 10 + value);
    }

    public <A extends Appendable> A toHexDigits(A out, byte value) {
        Objects.requireNonNull(out, "out");
        try {
            out.append(toHighHexDigit(value));
            out.append(toLowHexDigit(value));
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
    }

    public String toHexDigits(byte value) {
        return digits(value, 2);
    }

    public String toHexDigits(char value) {
        return digits(value, 4);
    }

    public String toHexDigits(short value) {
        return digits(value, 4);
    }

    public String toHexDigits(int value) {
        return digits(value, 8);
    }

    public String toHexDigits(long value) {
        return digits(value, 16);
    }

    public String toHexDigits(long value, int digits) {
        if (digits < 0 || digits > 16) throw new IllegalArgumentException("number of digits: " + digits);
        return digits(value, digits);
    }

    private String digits(long value, int count) {
        byte[] text = new byte[count];
        for (int i = count - 1; i >= 0; i--) {
            text[i] = (byte) toLowHexDigit((int) value);
            value >>>= 4;
        }
        return new String(text, StandardCharsets.ISO_8859_1);
    }

    public static boolean isHexDigit(int ch) {
        return value(ch) >= 0;
    }

    public static int fromHexDigit(int ch) {
        int value = value(ch);
        if (value < 0) throw new NumberFormatException("not a hexadecimal digit: \"" + (char) ch + "\" = " + ch);
        return value;
    }

    private static int value(int ch) {
        return ch < 128 ? Character.digit(ch, 16) : -1;
    }

    public static int fromHexDigits(CharSequence string) {
        return fromHexDigits(string, 0, string.length());
    }

    public static int fromHexDigits(CharSequence string, int fromIndex, int toIndex) {
        return (int) number(string, fromIndex, toIndex, 8);
    }

    public static long fromHexDigitsToLong(CharSequence string) {
        return fromHexDigitsToLong(string, 0, string.length());
    }

    public static long fromHexDigitsToLong(CharSequence string, int fromIndex, int toIndex) {
        return number(string, fromIndex, toIndex, 16);
    }

    private static long number(CharSequence string, int from, int to, int most) {
        Objects.requireNonNull(string, "string");
        Objects.checkFromToIndex(from, to, string.length());
        if (to - from > most) throw new IllegalArgumentException("string length greater than " + most + ": " + (to - from));
        long value = 0;
        for (int i = from; i < to; i++) value = value << 4 | fromHexDigit(string.charAt(i));
        return value;
    }

    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof HexFormat)) return false;
        HexFormat other = (HexFormat) o;
        return upper == other.upper && delimiter.equals(other.delimiter) && prefix.equals(other.prefix) && suffix.equals(other.suffix);
    }

    public int hashCode() {
        return Objects.hash(delimiter, prefix, suffix) * 31 + Boolean.hashCode(upper);
    }

    public String toString() {
        return "uppercase: " + upper + ", delimiter: \"" + delimiter + "\", prefix: \"" + prefix + "\", suffix: \"" + suffix + "\"";
    }
}
