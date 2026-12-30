package java.text;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

public class DecimalFormat extends NumberFormat {
    private static final long serialVersionUID = 864413376551465018L;

    private static final int DOUBLE_INTEGER_DIGITS = 309;
    private static final int DOUBLE_FRACTION_DIGITS = 340;

    /** What stands before or after a number. Each character has a mark, which is the character itself where that means something. */
    private static final class Affix {
        static final Affix NONE = new Affix("", "");

        final String text;
        final String marks;

        Affix(String text, String marks) {
            this.text = text;
            this.marks = marks;
        }

        Affix after(char sign) {
            return new Affix(sign + text, sign + marks);
        }

        boolean same(Affix other) {
            return other != null && text.equals(other.text) && marks.equals(other.marks);
        }

        /** Tells the fields, too, if there is something to tell them. The place is where the text begins. */
        String expand(DecimalFormatSymbols symbols, Fields fields, int place) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < text.length(); i++) {
                char mark = marks.charAt(i);
                int start = place + result.length();
                Format.Field field = null;
                if (mark == PERCENT) {
                    result.append(symbols.percentText);
                    field = Field.PERCENT;
                } else if (mark == PER_MILLE) {
                    result.append(symbols.perMillText);
                    field = Field.PERMILLE;
                } else if (mark == MINUS) {
                    result.append(symbols.minusSignText);
                    field = Field.SIGN;
                } else if (mark == CURRENCY) {
                    result.append(symbols.getCurrencySymbol());
                    field = Field.CURRENCY;
                } else if (mark == CURRENCY_CODE) {
                    result.append(symbols.getInternationalCurrencySymbol());
                    field = Field.CURRENCY;
                } else {
                    result.append(text.charAt(i));
                }
                if (fields != null && field != null) fields.add(field, start, place + result.length());
            }
            return result.toString();
        }
    }

    private static final char DIGIT = '#';
    private static final char SEPARATOR = ';';
    private static final char PERCENT = '%';
    private static final char PER_MILLE = '\u2030';
    private static final char MINUS = '-';
    private static final char CURRENCY = '\u00a4';
    /** Two of the signs. */
    private static final char CURRENCY_CODE = 'c';
    private static final char LITERAL = 'x';

    private DecimalFormatSymbols symbols;
    private Affix positiveBefore;
    private Affix positiveAfter;
    private Affix negativeBefore;
    private Affix negativeAfter;
    private String positivePrefix = "";
    private String positiveSuffix = "";
    private String negativePrefix = "-";
    private String negativeSuffix = "";
    private int multiplier = 1;
    private int groupingSize = 3;
    private boolean decimalSeparatorAlwaysShown;
    private boolean parseBigDecimal;
    private boolean currencyFormat;
    private boolean exponential;
    private int exponentDigits;
    private int maximumIntegerDigits;
    private int minimumIntegerDigits;
    private int maximumFractionDigits;
    private int minimumFractionDigits;
    private RoundingMode roundingMode = RoundingMode.HALF_EVEN;

    public DecimalFormat() {
        symbols = new DecimalFormatSymbols();
        apply("#,##0.###", false);
    }

    public DecimalFormat(String pattern) {
        symbols = new DecimalFormatSymbols();
        apply(pattern, false);
    }

    public DecimalFormat(String pattern, DecimalFormatSymbols symbols) {
        this.symbols = (DecimalFormatSymbols) symbols.clone();
        apply(pattern, false);
    }

    public final StringBuffer format(Object number, StringBuffer toAppendTo, FieldPosition pos) {
        if (!(number instanceof Number)) throw new IllegalArgumentException("Cannot format given Object as a Number");
        if (toAppendTo == null || pos == null) throw new NullPointerException();
        return format((Number) number, toAppendTo, new Fields.Search(pos));
    }

    public StringBuffer format(double number, StringBuffer result, FieldPosition fieldPosition) {
        return format(number, result, new Fields.Search(fieldPosition));
    }

    public StringBuffer format(long number, StringBuffer result, FieldPosition fieldPosition) {
        return format(number, result, new Fields.Search(fieldPosition));
    }

    public AttributedCharacterIterator formatToCharacterIterator(Object obj) {
        if (obj == null) throw new NullPointerException("formatToCharacterIterator must be passed non-null object");
        if (!(obj instanceof Number)) throw new IllegalArgumentException("Cannot format given Object as a Number");
        Fields.All all = new Fields.All();
        return all.over(format((Number) obj, new StringBuffer(), all).toString());
    }

    private StringBuffer format(Number number, StringBuffer result, Fields fields) {
        if (isLong(number)) return format(number.longValue(), result, fields);
        if (number instanceof BigDecimal) return format((BigDecimal) number, result, fields);
        if (number instanceof BigInteger) return format((BigInteger) number, result, fields);
        return format(number.doubleValue(), result, fields);
    }

    private StringBuffer format(long number, StringBuffer result, Fields fields) {
        long product = number * multiplier;
        if (number == Long.MIN_VALUE || Math.multiplyHigh(number, multiplier) != product >> 63) return format(BigInteger.valueOf(number), result, fields);
        String digits = Long.toString(Math.abs(product));
        return write(new Digits(product < 0, digits, digits.length(), 0), true, result, fields);
    }

    private StringBuffer format(BigInteger number, StringBuffer result, Fields fields) {
        BigInteger product = number.multiply(BigInteger.valueOf(multiplier));
        String digits = product.abs().toString();
        return write(new Digits(product.signum() < 0, digits, digits.length(), 0), true, result, fields);
    }

    private StringBuffer format(BigDecimal number, StringBuffer result, Fields fields) {
        BigDecimal product = number.multiply(BigDecimal.valueOf(multiplier));
        String digits = product.unscaledValue().abs().toString();
        return write(new Digits(product.signum() < 0, digits, digits.length() - product.scale(), 0), false, result, fields);
    }

    private StringBuffer format(double number, StringBuffer result, Fields fields) {
        if (Double.isNaN(number) || Double.isInfinite(number) && multiplier == 0) {
            int start = result.length();
            result.append(symbols.getNaN());
            fields.add(INTEGER_FIELD, Field.INTEGER, Field.INTEGER, start, result.length());
            return result;
        }
        boolean negative = (number < 0 || number == 0 && 1 / number < 0) ^ multiplier < 0;
        if (multiplier != 1) number *= multiplier;
        number = Math.abs(number);
        if (Double.isInfinite(number)) {
            before(negative, result, fields);
            int start = result.length();
            result.append(symbols.getInfinity());
            fields.add(INTEGER_FIELD, Field.INTEGER, Field.INTEGER, start, result.length());
            return after(negative, result, fields);
        }
        return write(new Digits(negative, number), false, result, fields);
    }

    private void before(boolean negative, StringBuffer result, Fields fields) {
        affix(negative ? negativeBefore : positiveBefore, negative ? negativePrefix : positivePrefix, result, fields);
    }

    private StringBuffer after(boolean negative, StringBuffer result, Fields fields) {
        return affix(negative ? negativeAfter : positiveAfter, negative ? negativeSuffix : positiveSuffix, result, fields);
    }

    private StringBuffer affix(Affix affix, String string, StringBuffer result, Fields fields) {
        if (!string.isEmpty() && affix != null) affix.expand(symbols, fields, result.length());
        return result.append(string);
    }

    private StringBuffer write(Digits digits, boolean whole, StringBuffer result, Fields fields) {
        int most = maximumIntegerDigits + maximumFractionDigits;
        // With no digits at all a whole number keeps its own.
        if (exponential) digits.round(whole && most == 0 ? Integer.MAX_VALUE : most, roundingMode);
        else if (!whole) digits.roundFraction(maximumFractionDigits, roundingMode);
        before(digits.negative, result, fields);
        if (exponential) writeExponential(digits, result, fields);
        else writeFixed(digits, whole, result, fields);
        return after(digits.negative, result, fields);
    }

    private void writeFixed(Digits digits, boolean whole, StringBuffer result, Fields fields) {
        char zero = symbols.getZeroDigit();
        char grouping = currencyFormat ? symbols.getMonetaryGroupingSeparator() : symbols.getGroupingSeparator();
        int start = result.length();
        int count = Math.min(Math.max(minimumIntegerDigits, digits.point), maximumIntegerDigits);
        for (int i = count - 1; i >= 0; i--) {
            result.append((char) (zero + digits.at(digits.point - 1 - i)));
            if (isGroupingUsed() && i > 0 && groupingSize != 0 && i % groupingSize == 0) {
                result.append(grouping);
                fields.add(Field.GROUPING_SEPARATOR, result.length() - 1, result.length());
            }
        }
        boolean fraction = minimumFractionDigits > 0 || !whole && Math.max(digits.point, 0) < digits.count();
        if (!fraction && result.length() == start) result.append(zero);
        fields.add(INTEGER_FIELD, Field.INTEGER, Field.INTEGER, start, result.length());
        if (decimalSeparatorAlwaysShown || fraction) separator(result, fields);
        start = result.length();
        if (fraction) {
            for (int i = 0; i < maximumFractionDigits && (i < minimumFractionDigits || !whole && digits.point + i < digits.count()); i++) {
                result.append((char) (zero + (whole ? 0 : digits.at(digits.point + i))));
            }
        }
        fields.add(FRACTION_FIELD, Field.FRACTION, Field.FRACTION, start, result.length());
    }

    private void separator(StringBuffer result, Fields fields) {
        result.append(currencyFormat ? symbols.getMonetaryDecimalSeparator() : symbols.getDecimalSeparator());
        fields.add(Field.DECIMAL_SEPARATOR, result.length() - 1, result.length());
    }

    private void writeExponential(Digits digits, StringBuffer result, Fields fields) {
        char zero = symbols.getZeroDigit();
        int minimum = minimumIntegerDigits;
        int exponent = digits.point;
        if (maximumIntegerDigits > 1 && maximumIntegerDigits > minimum) {
            exponent = Math.floorDiv(exponent - 1, maximumIntegerDigits) * maximumIntegerDigits;
            minimum = 1;
        } else {
            exponent -= minimum;
        }
        int before = digits.count() == 0 ? minimum : digits.point - exponent;
        int total = Math.max(Math.max(minimumIntegerDigits + minimumFractionDigits, before), digits.count());
        int start = result.length();
        for (int i = 0; i < before; i++) result.append((char) (zero + digits.at(i)));
        fields.add(INTEGER_FIELD, Field.INTEGER, Field.INTEGER, start, result.length());
        if (decimalSeparatorAlwaysShown || total > before) separator(result, fields);
        start = result.length();
        for (int i = before; i < total; i++) result.append((char) (zero + digits.at(i)));
        fields.add(FRACTION_FIELD, Field.FRACTION, Field.FRACTION, start, result.length());
        start = result.length();
        result.append(symbols.getExponentSeparator());
        fields.add(Field.EXPONENT_SYMBOL, start, result.length());
        if (digits.count() == 0) exponent = 0;
        if (exponent < 0) {
            exponent = -exponent;
            start = result.length();
            result.append(symbols.minusSignText);
            fields.add(Field.EXPONENT_SIGN, start, result.length());
        }
        start = result.length();
        String text = Integer.toString(exponent);
        for (int i = text.length(); i < exponentDigits; i++) result.append(zero);
        for (int i = 0; i < text.length(); i++) result.append((char) (zero + text.charAt(i) - '0'));
        fields.add(Field.EXPONENT, start, result.length());
    }

    public Number parse(String text, ParsePosition pos) {
        if (text.regionMatches(pos.index, symbols.getNaN(), 0, symbols.getNaN().length())) {
            pos.index += symbols.getNaN().length();
            return Double.NaN;
        }
        int start = pos.index;
        boolean positive = text.startsWith(positivePrefix, start);
        boolean negative = text.startsWith(negativePrefix, start);
        if (positive && negative) {
            positive = positivePrefix.length() >= negativePrefix.length();
            negative = negativePrefix.length() >= positivePrefix.length();
        }
        if (!positive && !negative) return fail(pos, start);
        int at = start + (positive ? positivePrefix : negativePrefix).length();
        StringBuilder digits = new StringBuilder();
        int point = 0;
        boolean infinite = text.startsWith(symbols.getInfinity(), at);
        if (infinite) {
            at += symbols.getInfinity().length();
        } else {
            char zero = symbols.getZeroDigit();
            char decimal = currencyFormat ? symbols.getMonetaryDecimalSeparator() : symbols.getDecimalSeparator();
            char grouping = currencyFormat ? symbols.getMonetaryGroupingSeparator() : symbols.getGroupingSeparator();
            boolean sawDecimal = false;
            boolean sawDigit = false;
            int separator = -1;
            int exponent = 0;
            for (; at < text.length(); at++) {
                char c = text.charAt(at);
                int digit = c - zero;
                if (digit < 0 || digit > 9) digit = Character.digit(c, 10);
                if (digit >= 0) {
                    separator = -1;
                    sawDigit = true;
                    if (digit != 0 || digits.length() != 0) {
                        digits.append((char) ('0' + digit));
                        if (!sawDecimal) point++;
                    } else if (sawDecimal) {
                        point--;
                    }
                } else if (c == decimal) {
                    if (sawDecimal || isParseIntegerOnly()) break;
                    sawDecimal = true;
                } else if (c == grouping && !sawDecimal && isGroupingUsed()) {
                    // What follows a separator without digits is not of the number.
                    separator = at;
                } else {
                    if (text.startsWith(symbols.getExponentSeparator(), at) && sawDigit) {
                        ParsePosition after = new ParsePosition(at + symbols.getExponentSeparator().length());
                        Long value = exponent(text, after);
                        if (value != null) {
                            at = after.index;
                            exponent = (int) (long) value;
                        }
                    }
                    break;
                }
            }
            if (separator != -1) at = separator;
            if (!sawDigit) return fail(pos, start);
            point += exponent;
        }
        if (positive) positive = text.startsWith(positiveSuffix, at);
        if (negative) negative = text.startsWith(negativeSuffix, at);
        if (positive && negative) {
            positive = positiveSuffix.length() >= negativeSuffix.length();
            negative = negativeSuffix.length() >= positiveSuffix.length();
        }
        if (positive == negative) return fail(pos, at);
        pos.index = at + (positive ? positiveSuffix : negativeSuffix).length();
        if (infinite) {
            if (multiplier == 0) return Double.NaN;
            return positive == multiplier > 0 ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
        }
        if (multiplier == 0) return digits.length() == 0 ? Double.NaN : positive ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
        return value(digits, point, positive);
    }

    private static Number fail(ParsePosition pos, int at) {
        pos.errorIndex = at;
        return null;
    }

    /** What stands after the symbol, or null if that is no `long`. */
    private Long exponent(String text, ParsePosition pos) {
        int at = pos.index;
        boolean negative = text.startsWith(symbols.minusSignText, at);
        if (negative) at += symbols.minusSignText.length();
        int first = at;
        long value = 0;
        for (; at < text.length(); at++) {
            int digit = text.charAt(at) - symbols.getZeroDigit();
            if (digit < 0 || digit > 9) digit = Character.digit(text.charAt(at), 10);
            if (digit < 0) break;
            if (value > (Long.MAX_VALUE - digit) / 10) return null;
            value = value * 10 + digit;
        }
        if (at == first) return null;
        pos.index = at;
        return negative ? -value : value;
    }

    private Number value(StringBuilder digits, int point, boolean positive) {
        int count = digits.length();
        if (parseBigDecimal) {
            BigDecimal result = new BigDecimal(count == 0 ? BigInteger.ZERO : new BigInteger(digits.toString()), count - point);
            if (multiplier != 1) {
                try {
                    result = result.divide(BigDecimal.valueOf(multiplier));
                } catch (ArithmeticException e) {
                    result = result.divide(BigDecimal.valueOf(multiplier), roundingMode);
                }
            }
            return positive ? result : result.negate();
        }
        while (count > 0 && digits.charAt(count - 1) == '0') count--;
        digits.setLength(count);
        if (count == 0) {
            if (positive || isParseIntegerOnly()) return 0L;
            return multiplier < 0 ? (Number) 0L : (Number) (-0.0);
        }
        double result = 0;
        BigInteger whole = count <= point && point <= 19 ? new BigInteger(digits.toString() + "0".repeat(point - count)) : null;
        if (whole != null && (positive ? whole : whole.negate()).bitLength() < 64) {
            long value = positive ? whole.longValue() : -whole.longValue();
            if (value % multiplier == 0) return value / multiplier;
            result = (double) value / multiplier;
        } else {
            result = Double.parseDouble("0." + digits + "E" + point);
            if (!positive) result = -result;
            if (multiplier == 1) return result;
            result /= multiplier;
        }
        long value = (long) result;
        if (isParseIntegerOnly() || value == result && (value != 0 || 1 / result > 0)) return value;
        return result;
    }

    public DecimalFormatSymbols getDecimalFormatSymbols() {
        return (DecimalFormatSymbols) symbols.clone();
    }

    public void setDecimalFormatSymbols(DecimalFormatSymbols newSymbols) {
        if (newSymbols == null) return;
        symbols = (DecimalFormatSymbols) newSymbols.clone();
        expand();
    }

    private void expand() {
        if (positiveBefore != null) positivePrefix = positiveBefore.expand(symbols, null, 0);
        if (positiveAfter != null) positiveSuffix = positiveAfter.expand(symbols, null, 0);
        if (negativeBefore != null) negativePrefix = negativeBefore.expand(symbols, null, 0);
        if (negativeAfter != null) negativeSuffix = negativeAfter.expand(symbols, null, 0);
    }

    public String getPositivePrefix() {
        return positivePrefix;
    }

    public void setPositivePrefix(String newValue) {
        positivePrefix = newValue;
        positiveBefore = null;
    }

    public String getNegativePrefix() {
        return negativePrefix;
    }

    public void setNegativePrefix(String newValue) {
        negativePrefix = newValue;
        negativeBefore = null;
    }

    public String getPositiveSuffix() {
        return positiveSuffix;
    }

    public void setPositiveSuffix(String newValue) {
        positiveSuffix = newValue;
        positiveAfter = null;
    }

    public String getNegativeSuffix() {
        return negativeSuffix;
    }

    public void setNegativeSuffix(String newValue) {
        negativeSuffix = newValue;
        negativeAfter = null;
    }

    public int getMultiplier() {
        return multiplier;
    }

    public void setMultiplier(int newValue) {
        multiplier = newValue;
    }

    public void setGroupingUsed(boolean newValue) {
        super.setGroupingUsed(newValue);
    }

    public int getGroupingSize() {
        return groupingSize;
    }

    public void setGroupingSize(int newValue) {
        if (newValue < 0 || newValue > Byte.MAX_VALUE) throw new IllegalArgumentException("newValue is out of valid range. value: " + newValue);
        groupingSize = newValue;
    }

    public boolean isDecimalSeparatorAlwaysShown() {
        return decimalSeparatorAlwaysShown;
    }

    public void setDecimalSeparatorAlwaysShown(boolean newValue) {
        decimalSeparatorAlwaysShown = newValue;
    }

    public boolean isParseBigDecimal() {
        return parseBigDecimal;
    }

    public void setParseBigDecimal(boolean newValue) {
        parseBigDecimal = newValue;
    }

    public Object clone() {
        DecimalFormat other = (DecimalFormat) super.clone();
        other.symbols = (DecimalFormatSymbols) symbols.clone();
        return other;
    }

    private static boolean same(Affix a, String textA, Affix b, String textB) {
        return a != null ? a.same(b) : b == null && textA.equals(textB);
    }

    public boolean equals(Object obj) {
        if (obj == null || !super.equals(obj)) return false;
        DecimalFormat other = (DecimalFormat) obj;
        return same(positiveBefore, positivePrefix, other.positiveBefore, other.positivePrefix) && same(positiveAfter, positiveSuffix, other.positiveAfter, other.positiveSuffix)
            && same(negativeBefore, negativePrefix, other.negativeBefore, other.negativePrefix) && same(negativeAfter, negativeSuffix, other.negativeAfter, other.negativeSuffix)
            && multiplier == other.multiplier && groupingSize == other.groupingSize && decimalSeparatorAlwaysShown == other.decimalSeparatorAlwaysShown && parseBigDecimal == other.parseBigDecimal
            && exponential == other.exponential && (!exponential || exponentDigits == other.exponentDigits) && maximumIntegerDigits == other.maximumIntegerDigits
            && minimumIntegerDigits == other.minimumIntegerDigits && maximumFractionDigits == other.maximumFractionDigits && minimumFractionDigits == other.minimumFractionDigits
            && roundingMode == other.roundingMode && symbols.equals(other.symbols);
    }

    public int hashCode() {
        return super.hashCode() * 37 + positivePrefix.hashCode();
    }

    public String toPattern() {
        return pattern(false);
    }

    public String toLocalizedPattern() {
        return pattern(true);
    }

    /** A character of a pattern in this pattern. */
    private char symbol(char c, boolean localized) {
        if (!localized) return c;
        switch (c) {
            case '0': return symbols.getZeroDigit();
            case ',': return currencyFormat ? symbols.getMonetaryGroupingSeparator() : symbols.getGroupingSeparator();
            case '.': return currencyFormat ? symbols.getMonetaryDecimalSeparator() : symbols.getDecimalSeparator();
            case PERCENT: return symbols.getPercent();
            case PER_MILLE: return symbols.getPerMill();
            case DIGIT: return symbols.getDigit();
            case SEPARATOR: return symbols.getPatternSeparator();
            case MINUS: return symbols.getMinusSign();
            default: return c;
        }
    }

    private String pattern(boolean localized) {
        StringBuilder number = new StringBuilder();
        int count = exponential ? maximumIntegerDigits : Math.max(groupingSize, minimumIntegerDigits) + 1;
        for (int i = count; i > 0; i--) {
            if (i != count && isGroupingUsed() && groupingSize != 0 && i % groupingSize == 0) number.append(symbol(',', localized));
            number.append(symbol(i <= minimumIntegerDigits ? '0' : DIGIT, localized));
        }
        if (maximumFractionDigits > 0 || decimalSeparatorAlwaysShown) number.append(symbol('.', localized));
        for (int i = 0; i < maximumFractionDigits; i++) number.append(symbol(i < minimumFractionDigits ? '0' : DIGIT, localized));
        if (exponential) {
            number.append(localized ? symbols.getExponentSeparator() : "E");
            for (int i = 0; i < exponentDigits; i++) number.append(symbol('0', localized));
        }
        StringBuilder result = new StringBuilder();
        affix(result, positiveBefore, positivePrefix, localized);
        result.append(number);
        affix(result, positiveAfter, positiveSuffix, localized);
        boolean usual = same(positiveAfter, positiveSuffix, negativeAfter, negativeSuffix)
            && (negativeBefore != null && positiveBefore != null ? positiveBefore.after(MINUS).same(negativeBefore) : negativeBefore == positiveBefore && negativePrefix.equals(symbols.minusSignText + positivePrefix));
        if (usual) return result.toString();
        result.append(symbol(SEPARATOR, localized));
        affix(result, negativeBefore, negativePrefix, localized);
        result.append(number);
        affix(result, negativeAfter, negativeSuffix, localized);
        return result.toString();
    }

    private void affix(StringBuilder result, Affix affix, String text, boolean localized) {
        if (affix == null) {
            literal(result, text, localized);
            return;
        }
        int from = 0;
        for (int i = 0; i <= affix.text.length(); i++) {
            char mark = i == affix.text.length() ? 0 : affix.marks.charAt(i);
            boolean quote = mark == LITERAL && affix.text.charAt(i) == '\'';
            if (mark == LITERAL && !quote) continue;
            literal(result, affix.text.substring(from, i), localized);
            if (quote) result.append("''");
            else if (mark == CURRENCY_CODE) result.append(CURRENCY).append(CURRENCY);
            else if (mark == 0 || !localized) result.append(mark == 0 ? "" : String.valueOf(mark));
            else result.append(mark == PERCENT ? symbols.percentText : mark == PER_MILLE ? symbols.perMillText : mark == MINUS ? symbols.minusSignText : String.valueOf(symbol(mark, true)));
            from = i + 1;
        }
    }

    private void literal(StringBuilder result, String text, boolean localized) {
        boolean quote = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            quote |= c == CURRENCY;
            for (char special : new char[] {'0', ',', '.', PERCENT, PER_MILLE, DIGIT, SEPARATOR, MINUS}) quote |= c == symbol(special, localized);
        }
        if (quote) result.append('\'');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            result.append(c);
            if (c == '\'') result.append(c);
        }
        if (quote) result.append('\'');
    }

    public void applyPattern(String pattern) {
        apply(pattern, false);
    }

    public void applyLocalizedPattern(String pattern) {
        apply(pattern, true);
    }

    private static IllegalArgumentException wrong(String what, String pattern) {
        return new IllegalArgumentException(what + " in pattern \"" + pattern + '"');
    }

    private void apply(String pattern, boolean localized) {
        char zero = symbol('0', localized);
        char grouping = localized ? symbols.getGroupingSeparator() : ',';
        char decimal = localized ? symbols.getDecimalSeparator() : '.';
        char percent = symbol(PERCENT, localized);
        char perMille = symbol(PER_MILLE, localized);
        char digit = symbol(DIGIT, localized);
        char separator = symbol(SEPARATOR, localized);
        char minus = symbol(MINUS, localized);
        String exponent = localized ? symbols.getExponentSeparator() : "E";
        boolean gotNegative = false;
        decimalSeparatorAlwaysShown = false;
        currencyFormat = false;
        exponential = false;
        int start = 0;
        for (int side = 1; side >= 0 && start < pattern.length(); side--) {
            StringBuilder[] text = {new StringBuilder(), new StringBuilder()};
            StringBuilder[] marks = {new StringBuilder(), new StringBuilder()};
            int part = 0;
            boolean quoted = false;
            boolean number = false;
            int factor = 1;
            int point = -1;
            int left = 0;
            int zeros = 0;
            int right = 0;
            int group = -1;
            int at = start;
            for (; at < pattern.length(); at++) {
                char c = pattern.charAt(at);
                if (number) {
                    if (side == 0) {
                        // Of the negative number only what is around it counts.
                        if (c == digit || c == zero || c == grouping || c == decimal) continue;
                        if (pattern.startsWith(exponent, at)) {
                            at += exponent.length() - 1;
                            continue;
                        }
                    } else if (c == digit) {
                        if (zeros > 0) right++;
                        else left++;
                        if (group >= 0 && point < 0) group++;
                        continue;
                    } else if (c == zero) {
                        if (right > 0) throw wrong("Unexpected '0'", pattern);
                        zeros++;
                        if (group >= 0 && point < 0) group++;
                        continue;
                    } else if (c == grouping) {
                        group = 0;
                        continue;
                    } else if (c == decimal) {
                        if (point >= 0) throw wrong("Multiple decimal separators", pattern);
                        point = left + zeros + right;
                        continue;
                    } else if (pattern.startsWith(exponent, at)) {
                        if (exponential) throw wrong("Multiple exponential symbols", pattern);
                        exponential = true;
                        exponentDigits = 0;
                        at += exponent.length();
                        while (at < pattern.length() && pattern.charAt(at) == zero) {
                            exponentDigits++;
                            at++;
                        }
                        if (left + zeros < 1 || exponentDigits < 1) throw new IllegalArgumentException("Malformed exponential pattern \"" + pattern + '"');
                    }
                    number = false;
                    part = 1;
                    at--;
                    continue;
                }
                char mark = LITERAL;
                if (quoted) {
                    if (c == '\'') {
                        if (at + 1 < pattern.length() && pattern.charAt(at + 1) == '\'') {
                            at++;
                        } else {
                            quoted = false;
                            continue;
                        }
                    }
                } else if (c == digit || c == zero || c == grouping || c == decimal) {
                    // Also after the number, whose digits then go on.
                    number = true;
                    at--;
                    continue;
                } else if (c == '\'') {
                    if (at + 1 < pattern.length() && pattern.charAt(at + 1) == '\'') {
                        at++;
                    } else {
                        quoted = true;
                        continue;
                    }
                } else if (c == separator) {
                    if (part == 0 || side == 0) throw new IllegalArgumentException("Unquoted special character '" + c + "' in pattern \"" + pattern + '"');
                    break;
                } else if (c == CURRENCY) {
                    currencyFormat = true;
                    mark = CURRENCY;
                    if (at + 1 < pattern.length() && pattern.charAt(at + 1) == CURRENCY) {
                        mark = CURRENCY_CODE;
                        at++;
                    }
                } else if (c == percent || c == perMille) {
                    if (factor != 1) throw wrong("Too many percent/per mille characters", pattern);
                    mark = c == percent ? PERCENT : PER_MILLE;
                    factor = c == percent ? 100 : 1000;
                } else if (c == minus) {
                    mark = MINUS;
                }
                text[part].append(mark == LITERAL ? c : mark);
                marks[part].append(mark);
            }
            if (zeros == 0 && left > 0 && point >= 0) {
                // The last `#` before the point stands for a digit that can be left out, or the first after it.
                int first = Math.max(point, 1);
                right = left - first;
                left = first - 1;
                zeros = 1;
            }
            if (point < 0 && right > 0 || point >= 0 && (point < left || point > left + zeros) || group == 0 || quoted) throw new IllegalArgumentException("Malformed pattern \"" + pattern + '"');
            Affix before = new Affix(text[0].toString(), marks[0].toString());
            Affix after = new Affix(text[1].toString(), marks[1].toString());
            if (side == 1) {
                positiveBefore = before;
                positiveAfter = after;
                negativeBefore = before;
                negativeAfter = after;
                int total = left + zeros + right;
                if (point > total) throw new IllegalArgumentException("Malformed pattern \"" + pattern + '"');
                int whole = point >= 0 ? point : total;
                setMinimumIntegerDigits(whole - left);
                setMaximumIntegerDigits(exponential ? left + getMinimumIntegerDigits() : Integer.MAX_VALUE);
                setMaximumFractionDigits(point >= 0 ? total - point : 0);
                setMinimumFractionDigits(point >= 0 ? left + zeros - point : 0);
                setGroupingUsed(group > 0);
                groupingSize = Math.max(group, 0);
                multiplier = factor;
                decimalSeparatorAlwaysShown = point == 0 || point == total;
            } else {
                negativeBefore = before;
                negativeAfter = after;
                gotNegative = true;
            }
            // Without a separator the whole pattern is read again, where a second exponent symbol is of the number.
            if (at < pattern.length()) start = at + 1;
        }
        if (pattern.isEmpty()) {
            positiveBefore = Affix.NONE;
            positiveAfter = Affix.NONE;
            setMinimumIntegerDigits(0);
            setMaximumIntegerDigits(Integer.MAX_VALUE);
            setMinimumFractionDigits(0);
            setMaximumFractionDigits(Integer.MAX_VALUE);
        }
        if (!gotNegative || negativeBefore.same(positiveBefore) && negativeAfter.same(positiveAfter)) {
            negativeAfter = positiveAfter;
            negativeBefore = positiveBefore.after(MINUS);
        }
        expand();
    }

    public void setMaximumIntegerDigits(int newValue) {
        maximumIntegerDigits = Math.max(0, newValue);
        super.setMaximumIntegerDigits(Math.min(maximumIntegerDigits, DOUBLE_INTEGER_DIGITS));
        if (minimumIntegerDigits > maximumIntegerDigits) {
            minimumIntegerDigits = maximumIntegerDigits;
            super.setMinimumIntegerDigits(Math.min(minimumIntegerDigits, DOUBLE_INTEGER_DIGITS));
        }
    }

    public void setMinimumIntegerDigits(int newValue) {
        minimumIntegerDigits = Math.max(0, newValue);
        super.setMinimumIntegerDigits(Math.min(minimumIntegerDigits, DOUBLE_INTEGER_DIGITS));
        if (minimumIntegerDigits > maximumIntegerDigits) {
            maximumIntegerDigits = minimumIntegerDigits;
            super.setMaximumIntegerDigits(Math.min(maximumIntegerDigits, DOUBLE_INTEGER_DIGITS));
        }
    }

    public void setMaximumFractionDigits(int newValue) {
        maximumFractionDigits = Math.max(0, newValue);
        super.setMaximumFractionDigits(Math.min(maximumFractionDigits, DOUBLE_FRACTION_DIGITS));
        if (minimumFractionDigits > maximumFractionDigits) {
            minimumFractionDigits = maximumFractionDigits;
            super.setMinimumFractionDigits(Math.min(minimumFractionDigits, DOUBLE_FRACTION_DIGITS));
        }
    }

    public void setMinimumFractionDigits(int newValue) {
        minimumFractionDigits = Math.max(0, newValue);
        super.setMinimumFractionDigits(Math.min(minimumFractionDigits, DOUBLE_FRACTION_DIGITS));
        if (minimumFractionDigits > maximumFractionDigits) {
            maximumFractionDigits = minimumFractionDigits;
            super.setMaximumFractionDigits(Math.min(maximumFractionDigits, DOUBLE_FRACTION_DIGITS));
        }
    }

    public int getMaximumIntegerDigits() {
        return maximumIntegerDigits;
    }

    public int getMinimumIntegerDigits() {
        return minimumIntegerDigits;
    }

    public int getMaximumFractionDigits() {
        return maximumFractionDigits;
    }

    public int getMinimumFractionDigits() {
        return minimumFractionDigits;
    }

    public Currency getCurrency() {
        return symbols.getCurrency();
    }

    public void setCurrency(Currency currency) {
        if (currency == symbols.getCurrency()) return;
        symbols.setCurrency(currency);
        if (currencyFormat) expand();
    }

    public RoundingMode getRoundingMode() {
        return roundingMode;
    }

    public void setRoundingMode(RoundingMode roundingMode) {
        this.roundingMode = Objects.requireNonNull(roundingMode);
    }
}
