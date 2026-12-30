package java.text;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;
import sun.util.resources.Texts;

public final class CompactNumberFormat extends NumberFormat {
    private static final long serialVersionUID = 7128367218649234678L;

    private static final char QUOTE = '\'';
    private static final char MINUS = '-';
    private static final int MOST_INTEGER_DIGITS = 309;
    private static final int MOST_FRACTION_DIGITS = 340;

    /** How the numbers from one power of ten on are written, for one plural of them. */
    private static final class Form {
        final int power;
        /** The name of the plural, or null if there is only this form. */
        final String count;
        /** By how many powers of ten a number is divided. Of the forms with the same power the first one says it for all. */
        final int divided;
        final String[] prefixes;
        final String[] suffixes;
        /** Whether there is a digit. Without one only the text is written. */
        final boolean digits;

        Form(int power, String count, int zeros, String[] prefixes, String[] suffixes) {
            this.power = power;
            this.count = count;
            this.digits = zeros > 0;
            this.prefixes = prefixes;
            this.suffixes = suffixes;
            this.divided = zeros > 0 ? power - zeros + 1 : plain(0) ? 0 : power;
        }

        boolean plain(int side) {
            return prefixes[0].isEmpty() && suffixes[0].isEmpty() || prefixes[side].isEmpty() && suffixes[side].isEmpty();
        }
    }

    private final String decimalPattern;
    private DecimalFormatSymbols symbols;
    private final String[] compactPatterns;
    private final String pluralRules;
    private byte groupingSize;
    private boolean parseBigDecimal;
    private RoundingMode roundingMode = RoundingMode.HALF_EVEN;

    private final Form[] forms;
    private final Plurals plurals;
    /** Writes the numbers that have no form. */
    private DecimalFormat plain;
    /** Writes the digits of the others, without a sign. */
    private DecimalFormat digits;

    public CompactNumberFormat(String decimalPattern, DecimalFormatSymbols symbols, String[] compactPatterns) {
        this(decimalPattern, symbols, compactPatterns, "");
    }

    public CompactNumberFormat(String decimalPattern, DecimalFormatSymbols symbols, String[] compactPatterns, String pluralRules) {
        Objects.requireNonNull(decimalPattern, "decimalPattern");
        Objects.requireNonNull(symbols, "symbols");
        Objects.requireNonNull(compactPatterns, "compactPatterns");
        Objects.requireNonNull(pluralRules, "pluralRules");
        this.symbols = (DecimalFormatSymbols) symbols.clone();
        this.decimalPattern = decimalPattern;
        plain = new DecimalFormat(decimalPattern, symbols);
        plain.setMaximumFractionDigits(0);
        digits = new DecimalFormat("0", symbols);
        digits.setNegativePrefix("");
        super.setMaximumIntegerDigits(MOST_INTEGER_DIGITS);
        super.setMinimumIntegerDigits(1);
        super.setMaximumFractionDigits(0);
        super.setGroupingUsed(false);
        this.compactPatterns = compactPatterns.clone();
        this.pluralRules = pluralRules;
        plurals = new Plurals(pluralRules);
        ArrayList<Form> all = new ArrayList<>();
        int known = 0;
        for (int i = 0; i < compactPatterns.length; i++) {
            if (compactPatterns[i] == null) throw new IllegalArgumentException("A null compact pattern encountered at index: " + i);
            int before = all.size();
            read(compactPatterns[i], i, all);
            if (all.size() > before) known++;
        }
        // As in Java the number is not that of the pattern without a form.
        if (known < compactPatterns.length) throw new IndexOutOfBoundsException("Index " + known + " out of bounds for length " + known);
        forms = all.toArray(new Form[0]);
    }

    private void read(String pattern, int power, ArrayList<Form> to) {
        if (!pattern.startsWith("{") || !pattern.endsWith("}")) {
            to.add(form(pattern, pattern, power, null));
            return;
        }
        if (pattern.indexOf('{', 1) > 0) Texts.stop("the compact pattern " + pattern);
        int end = pattern.length() - 1;
        for (int at = 1; at < end; at++) {
            String count = Plurals.name(pattern, at);
            if (count == null) continue;
            int start = at + count.length() + 1;
            // Only a quoted space is of the text.
            int stop = start;
            while (stop < end && (pattern.charAt(stop) != ' ' || stop > start && pattern.startsWith("' '", stop - 1))) stop++;
            if (stop == start) continue;
            to.add(form(pattern, pattern.substring(start, stop), power, count));
            at = stop - 1;
        }
    }

    private static Form form(String whole, String pattern, int power, String count) {
        // Before and after a positive number and a negative one.
        StringBuilder[] texts = {new StringBuilder(), new StringBuilder(), new StringBuilder(), new StringBuilder()};
        int part = 0;
        int zeros = 0;
        boolean quoted = false;
        for (int at = 0; at < pattern.length(); at++) {
            char c = pattern.charAt(at);
            if (c == QUOTE) {
                if (pattern.startsWith("''", at)) at++;
                else {
                    quoted = !quoted;
                    continue;
                }
            } else if (!quoted) {
                if (c == '0') {
                    if (part < 2) zeros++;
                    part |= 1;
                    continue;
                }
                if (c == ';' && part == 1) {
                    part = 2;
                    continue;
                }
                if (c == MINUS) {
                    texts[part].append('\0');
                    continue;
                }
                if (c == '#' || c == '.' || c == ',' || c == '%' || c == '\u2030' || c == '\u00a4' || c == ';') throw wrong(c, pattern);
            }
            texts[part].append(c);
        }
        if (quoted) throw new IllegalArgumentException("Invalid single quote in pattern \"" + pattern + "\"");
        if (texts[0].length() == 0 && texts[1].length() == 0) zeros = 0;
        if (zeros > power + 1) throw new IllegalArgumentException("Invalid Pattern [" + whole + "]: min integer digits specified exceeds the limit for the index " + power);
        String[] all = new String[4];
        for (int i = 0; i < 4; i++) all[i] = texts[i].toString();
        if (part < 2 || part == 2 && all[2].isEmpty() || all[2].equals(all[0]) && all[3].equals(all[1])) {
            all[2] = '\0' + all[0];
            all[3] = all[1];
        }
        return new Form(power, count, zeros, new String[] {all[0], all[2]}, new String[] {all[1], all[3]});
    }

    private static IllegalArgumentException wrong(char c, String pattern) {
        return new IllegalArgumentException("Unquoted special character '" + c + "' in pattern \"" + pattern + "\"");
    }

    public final StringBuffer format(Object number, StringBuffer toAppendTo, FieldPosition fieldPosition) {
        if (number == null) throw new IllegalArgumentException("Cannot format null as a number");
        if (!(number instanceof Number)) throw new IllegalArgumentException("Cannot format " + number.getClass().getName() + " as a number");
        return format((Number) number, toAppendTo, new Fields.Search(fieldPosition));
    }

    public StringBuffer format(double number, StringBuffer result, FieldPosition fieldPosition) {
        return format(number, result, new Fields.Search(fieldPosition));
    }

    public StringBuffer format(long number, StringBuffer result, FieldPosition fieldPosition) {
        return format(number, result, new Fields.Search(fieldPosition));
    }

    public AttributedCharacterIterator formatToCharacterIterator(Object obj) {
        Objects.requireNonNull(obj, "formatToCharacterIterator must be passed non-null object");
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
        if (number == Long.MIN_VALUE) return format(BigInteger.valueOf(number), result, fields);
        long size = Math.abs(number);
        int count = Long.toString(size).length();
        int divided = divided(count);
        Number value = number;
        if (divided > 0) {
            // A long has at most 19 digits.
            long by = power(divided);
            if (number % by == 0) value = number / by;
            else value = (double) number / by;
        }
        return write(number, value, number < 0, count, result, fields);
    }

    private StringBuffer format(BigInteger number, StringBuffer result, Fields fields) {
        int count = number.abs().toString().length();
        BigInteger value = new BigDecimal(number.abs()).divide(BigDecimal.TEN.pow(divided(count)), roundingMode).toBigInteger();
        if (number.signum() < 0) value = value.negate();
        return write(number, value, number.signum() < 0, count, result, fields);
    }

    private StringBuffer format(BigDecimal number, StringBuffer result, Fields fields) {
        // As in Java a negative number is rounded like the positive one.
        boolean negative = number.signum() < 0;
        BigDecimal size = number.abs().setScale(getMinimumFractionDigits(), roundingMode);
        int count = size.precision() - size.scale();
        int divided = divided(count);
        BigDecimal value = divided > 0 ? size.divide(BigDecimal.TEN.pow(divided), roundingMode) : size;
        return write(negative ? size.negate() : size, negative ? value.negate() : value, negative, count, result, fields);
    }

    private StringBuffer format(double number, StringBuffer result, Fields fields) {
        if (Double.isNaN(number) || Double.isInfinite(number)) return plain.format(number, result, fields);
        boolean negative = number < 0 || number == 0 && 1 / number < 0;
        Digits rounded = new Digits(negative, Math.abs(number));
        rounded.roundFraction(getMinimumFractionDigits(), roundingMode);
        double value = rounded.value();
        int divided = divided(rounded.point);
        return write(number, divided > 0 ? value / Math.pow(10, divided) : value, negative, rounded.point, result, fields);
    }

    private static long power(int of) {
        long result = 1;
        for (int i = 0; i < of; i++) result *= 10;
        return result;
    }

    /** By how many powers of ten a number with so many digits is divided. */
    private int divided(int count) {
        int power = Math.min(count, compactPatterns.length) - 1;
        for (Form form : forms) if (form.power == power) return form.divided;
        return 0;
    }

    /** The form for a number, or null for none. */
    private Form form(int count, Number number) {
        return form(Math.min(count, compactPatterns.length) - 1, plurals.of(whole(number, divided(count))));
    }

    private Form form(int power, String plural) {
        Form found = null;
        for (Form form : forms) {
            if (form.power != power) continue;
            if (form.count == null) return form;
            if (form.count.equals(plural) || found == null && form.count.equals("other")) found = form;
        }
        return found;
    }

    /**
     * The number that the plural is of. As in Java it is rounded to the digits that the text of the double has, so
     * 1.0E7 divided by a million gives 0, and it keeps the low 32 bits.
     */
    private int whole(Number number, int divided) {
        return BigDecimal.valueOf(Math.abs(number.doubleValue())).divide(BigDecimal.valueOf(Math.pow(10, divided)), roundingMode).intValue();
    }

    private StringBuffer write(Number number, Number value, boolean negative, int count, StringBuffer result, Fields fields) {
        Form form = form(count, number);
        if (form == null || form.plain(negative ? 1 : 0)) return plain.format(number, result, fields);
        affix(form.prefixes[negative ? 1 : 0], Field.PREFIX, result, fields);
        if (form.digits) {
            digits.setMaximumIntegerDigits(getMaximumIntegerDigits());
            digits.setMinimumIntegerDigits(getMinimumIntegerDigits());
            digits.setMaximumFractionDigits(getMaximumFractionDigits());
            digits.setMinimumFractionDigits(getMinimumFractionDigits());
            digits.setGroupingUsed(isGroupingUsed());
            digits.setGroupingSize(groupingSize);
            digits.setRoundingMode(roundingMode);
            digits.format(value, result, fields);
        }
        affix(form.suffixes[negative ? 1 : 0], Field.SUFFIX, result, fields);
        return result;
    }

    /** With the minus of the locale for a NUL. */
    private String expand(String affix) {
        return affix.replace("\0", symbols.minusSignText);
    }

    private void affix(String affix, Field field, StringBuffer result, Fields fields) {
        int start = result.length();
        for (int i = 0; i < affix.length(); i++) {
            int from = result.length();
            if (affix.charAt(i) != 0) {
                result.append(affix.charAt(i));
            } else {
                result.append(symbols.minusSignText);
                fields.add(Field.SIGN, from, result.length());
            }
        }
        fields.add(field, start, result.length());
    }

    public Number parse(String text, ParsePosition pos) {
        int start = pos.index;
        if (start < 0 || start > Objects.requireNonNull(text).length()) throw new IndexOutOfBoundsException("Illegal start index");
        if (text.startsWith(symbols.getNaN(), start)) {
            pos.index += symbols.getNaN().length();
            return Double.NaN;
        }
        if (!readable()) Texts.stop("a number to parse with the compact patterns " + decimalPattern + ' ' + Arrays.toString(compactPatterns));
        // The longest text before a number, of the forms and of numbers without one.
        String before = null;
        boolean negative = false;
        for (int side = 0; side < 2; side++) {
            for (int i = -1; i < forms.length; i++) {
                String prefix = i < 0 ? side == 0 ? plain.getPositivePrefix() : plain.getNegativePrefix() : expand(forms[i].prefixes[side]);
                if (!text.startsWith(prefix, start) || before != null && prefix.length() <= before.length()) continue;
                before = prefix;
                negative = side == 1;
            }
        }
        if (before == null) return fail(pos, start);
        int side = negative ? 1 : 0;
        ParsePosition after = new ParsePosition(start + before.length());
        // A fraction is read, but does not count if only the whole number is wanted.
        boolean fraction = isParseIntegerOnly() && after.index < text.length() && text.charAt(after.index) == symbols.getDecimalSeparator();
        Number number = fraction || text.startsWith(symbols.getNaN(), after.index) ? null : reader().parse(text, after);
        // A text without digits can be a whole form.
        boolean digits = number != null;
        if (!digits) number = 1L;
        if (negative && number.equals(-(double) Long.MIN_VALUE) && !parseBigDecimal) {
            // The least long is the only one that has no positive one.
            ParsePosition again = new ParsePosition(start + before.length());
            DecimalFormat exact = reader();
            exact.setParseBigDecimal(true);
            if (((BigDecimal) exact.parse(text, again)).compareTo(BigDecimal.valueOf(Long.MIN_VALUE).negate()) == 0) number = Long.MIN_VALUE;
        }
        int plural = fraction ? 0 : !digits || negative && number.doubleValue() == Double.POSITIVE_INFINITY ? 1 : whole(text.substring(start + before.length(), after.index));
        // After the text that numbers without a form have, too, the text of any form can follow. After another one the
        // forms with it are the only ones, and what follows need not be of them.
        boolean any = before.equals(negative ? plain.getNegativePrefix() : plain.getPositivePrefix());
        String end = any ? negative ? plain.getNegativeSuffix() : plain.getPositiveSuffix() : null;
        if (any && !text.startsWith(end, after.index)) end = null;
        String name = plurals.of(plural);
        Form best = null;
        for (Form form : forms) {
            if (form.plain(side) || form(form.power, name) != form) continue;
            if (!any && !expand(form.prefixes[side]).equals(before)) continue;
            String suffix = expand(form.suffixes[side]);
            boolean follows = text.startsWith(suffix, after.index);
            if (follows ? (any ? end : best) != null && suffix.length() <= (end == null ? 0 : end.length()) : any || best != null) continue;
            best = form;
            if (follows) end = suffix;
        }
        if (best != null && !best.digits && !any) {
            // As in Java it has no sign.
            pos.index = start + before.length();
            return value(1L, divided(best.power + 1), false);
        }
        if (!digits || end == null && best == null) return fail(pos, start);
        pos.index = after.index + (end == null ? 0 : end.length());
        return value(number, best == null ? 0 : divided(best.power + 1), negative);
    }

    /** Whether the text before a number says whether it is negative, and the one after it does not matter for that. */
    private boolean readable() {
        if (!plain.getPositivePrefix().isEmpty() || !plain.getPositiveSuffix().isEmpty() || !plain.getNegativeSuffix().isEmpty()) return false;
        for (Form one : forms) {
            if (one.prefixes[1].isEmpty() || expand(one.prefixes[0]).equals(plain.getNegativePrefix())) return false;
            for (Form other : forms) if (one.prefixes[1].equals(other.prefixes[0])) return false;
        }
        return true;
    }

    /** The whole number that a text starts with, or the greatest int. */
    private int whole(String text) {
        long result = 0;
        for (int i = 0; i < text.length() && result < Integer.MAX_VALUE; i++) {
            char c = text.charAt(i);
            if (c == symbols.getGroupingSeparator()) continue;
            int digit = c - symbols.getZeroDigit();
            if (digit < 0 || digit > 9) digit = Character.digit(c, 10);
            if (digit < 0) return i == 0 && c != symbols.getDecimalSeparator() ? Integer.MAX_VALUE : (int) result;
            result = result * 10 + digit;
        }
        return (int) Math.min(result, Integer.MAX_VALUE);
    }

    /** Reads digits, with no sign and no exponent. */
    private DecimalFormat reader() {
        DecimalFormatSymbols others = (DecimalFormatSymbols) symbols.clone();
        others.setExponentSeparator("\uffff");
        DecimalFormat reader = new DecimalFormat("0", others);
        reader.setNegativePrefix("\uffff");
        reader.setGroupingUsed(isGroupingUsed());
        reader.setParseBigDecimal(parseBigDecimal);
        return reader;
    }

    private static Number fail(ParsePosition pos, int at) {
        pos.errorIndex = at;
        return null;
    }

    private Number value(Number number, int powers, boolean negative) {
        if (number instanceof BigDecimal) {
            if (isParseIntegerOnly()) number = new BigDecimal(((BigDecimal) number).toBigInteger());
            BigDecimal result = ((BigDecimal) number).multiply(BigDecimal.TEN.pow(powers));
            return negative ? result.negate() : result;
        }
        if (isParseIntegerOnly() && !(number instanceof Double && ((Double) number).isInfinite())) number = number.longValue();
        if (number.equals(Long.MIN_VALUE)) {
            if (powers == 0) return number;
            number = -(double) Long.MIN_VALUE;
        }
        if (number instanceof Long && powers < 19) {
            long value = number.longValue();
            if (value == 0 && negative && !isParseIntegerOnly()) return -0.0;
            long most = power(powers);
            if (Math.multiplyHigh(value, most) == 0 && value * most >= 0) return negative ? -value * most : value * most;
        }
        double result = number.doubleValue() * Math.pow(10, powers);
        if (negative) result = -result;
        if (powers == 0 || number instanceof Long) return result;
        long whole = (long) result;
        return whole == result ? (Number) whole : (Number) result;
    }

    public void setMaximumIntegerDigits(int newValue) {
        super.setMaximumIntegerDigits(Math.min(newValue, MOST_INTEGER_DIGITS));
    }

    public void setMinimumIntegerDigits(int newValue) {
        super.setMinimumIntegerDigits(Math.min(newValue, MOST_INTEGER_DIGITS));
    }

    public void setMinimumFractionDigits(int newValue) {
        super.setMinimumFractionDigits(Math.min(newValue, MOST_FRACTION_DIGITS));
    }

    public void setMaximumFractionDigits(int newValue) {
        super.setMaximumFractionDigits(Math.min(newValue, MOST_FRACTION_DIGITS));
    }

    public int getGroupingSize() {
        return groupingSize;
    }

    public void setGroupingSize(int newValue) {
        if (newValue < 0 || newValue > Byte.MAX_VALUE) throw new IllegalArgumentException("The value passed is negative or larger than 127");
        groupingSize = (byte) newValue;
    }

    public boolean isGroupingUsed() {
        return super.isGroupingUsed();
    }

    public void setGroupingUsed(boolean newValue) {
        super.setGroupingUsed(newValue);
    }

    public boolean isParseIntegerOnly() {
        return super.isParseIntegerOnly();
    }

    public void setParseIntegerOnly(boolean value) {
        super.setParseIntegerOnly(value);
    }

    public boolean isParseBigDecimal() {
        return parseBigDecimal;
    }

    public void setParseBigDecimal(boolean newValue) {
        parseBigDecimal = newValue;
    }

    public RoundingMode getRoundingMode() {
        return roundingMode;
    }

    public void setRoundingMode(RoundingMode roundingMode) {
        this.roundingMode = Objects.requireNonNull(roundingMode);
    }

    public boolean equals(Object obj) {
        if (!super.equals(obj)) return false;
        CompactNumberFormat other = (CompactNumberFormat) obj;
        return decimalPattern.equals(other.decimalPattern) && symbols.equals(other.symbols) && Arrays.equals(compactPatterns, other.compactPatterns) && roundingMode == other.roundingMode
            && pluralRules.equals(other.pluralRules) && groupingSize == other.groupingSize && parseBigDecimal == other.parseBigDecimal;
    }

    public int hashCode() {
        return 31 * super.hashCode() + Objects.hash(decimalPattern, symbols, roundingMode, pluralRules) + Arrays.hashCode(compactPatterns) + groupingSize + (parseBigDecimal ? 1 : 0);
    }

    public CompactNumberFormat clone() {
        CompactNumberFormat other = (CompactNumberFormat) super.clone();
        other.symbols = (DecimalFormatSymbols) symbols.clone();
        other.plain = (DecimalFormat) plain.clone();
        other.digits = (DecimalFormat) digits.clone();
        return other;
    }
}
