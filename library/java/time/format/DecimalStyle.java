package java.time.format;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public final class DecimalStyle {
    public static final DecimalStyle STANDARD = new DecimalStyle('0', '+', '-', '.');

    private final char zeroDigit;
    private final char positiveSign;
    private final char negativeSign;
    private final char decimalSeparator;

    private DecimalStyle(char zeroChar, char positiveSignChar, char negativeSignChar, char decimalPointChar) {
        zeroDigit = zeroChar;
        positiveSign = positiveSignChar;
        negativeSign = negativeSignChar;
        decimalSeparator = decimalPointChar;
    }

    public static Set<Locale> getAvailableLocales() {
        return new HashSet<>(Arrays.asList(Locale.ROOT, Locale.ENGLISH, Locale.UK, Locale.US));
    }

    public static DecimalStyle ofDefaultLocale() {
        return STANDARD;
    }

    /** All locales that there are write numbers in the same way. */
    public static DecimalStyle of(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        return STANDARD;
    }

    public char getZeroDigit() {
        return zeroDigit;
    }

    public DecimalStyle withZeroDigit(char zeroDigit) {
        return zeroDigit == this.zeroDigit ? this : new DecimalStyle(zeroDigit, positiveSign, negativeSign, decimalSeparator);
    }

    public char getPositiveSign() {
        return positiveSign;
    }

    public DecimalStyle withPositiveSign(char positiveSign) {
        return positiveSign == this.positiveSign ? this : new DecimalStyle(zeroDigit, positiveSign, negativeSign, decimalSeparator);
    }

    public char getNegativeSign() {
        return negativeSign;
    }

    public DecimalStyle withNegativeSign(char negativeSign) {
        return negativeSign == this.negativeSign ? this : new DecimalStyle(zeroDigit, positiveSign, negativeSign, decimalSeparator);
    }

    public char getDecimalSeparator() {
        return decimalSeparator;
    }

    public DecimalStyle withDecimalSeparator(char decimalSeparator) {
        return decimalSeparator == this.decimalSeparator ? this : new DecimalStyle(zeroDigit, positiveSign, negativeSign, decimalSeparator);
    }

    /** The value of a digit, or a negative number. */
    int digit(char c) {
        int value = c - zeroDigit;
        return value > 9 ? -1 : value;
    }

    /** Digits of this style for those of `number`. */
    String digits(String number) {
        if (zeroDigit == '0') return number;
        char[] digits = number.toCharArray();
        for (int i = 0; i < digits.length; i++) digits[i] += zeroDigit - '0';
        return new String(digits);
    }

    public boolean equals(Object obj) {
        if (!(obj instanceof DecimalStyle)) return false;
        DecimalStyle other = (DecimalStyle) obj;
        return zeroDigit == other.zeroDigit && positiveSign == other.positiveSign && negativeSign == other.negativeSign && decimalSeparator == other.decimalSeparator;
    }

    public int hashCode() {
        return zeroDigit + positiveSign + negativeSign + decimalSeparator;
    }

    public String toString() {
        return "DecimalStyle[" + zeroDigit + positiveSign + negativeSign + decimalSeparator + "]";
    }
}
