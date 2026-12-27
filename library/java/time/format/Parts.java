package java.time.format;

import static java.time.temporal.ChronoField.*;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.chrono.ChronoLocalDate;
import java.time.chrono.Chronology;
import java.time.chrono.IsoChronology;
import java.time.chrono.IsoEra;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalQuery;
import java.time.temporal.ValueRange;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import sun.util.resources.Texts;

/** What a formatter is made of. */
final class Parts {
    static final LocalDate BASE_DATE = LocalDate.of(2000, 1, 1);
    private static final long[] TENS = {1, 10, 100, 1000, 10_000, 100_000, 1_000_000, 10_000_000, 100_000_000, 1_000_000_000, 10_000_000_000L};

    private Parts() {}

    abstract static class Part {
        /** False if a value is missing in an optional section. */
        abstract boolean print(Printing to, StringBuilder text);

        /** Gives where to go on, or the complement of where it failed. */
        abstract int parse(Parsing from, CharSequence text, int position);
    }

    /** A list that cannot change, so that a part cannot come to hold itself. */
    private static final class Link {
        final Part part;
        final Link next;

        Link(Part part, Link next) {
            this.part = part;
            this.next = next;
        }
    }

    static final class Composite extends Part {
        private final Link first;
        private final boolean optional;

        Composite(ArrayList<Part> parts, boolean optional) {
            this(links(parts), optional);
        }

        private Composite(Link first, boolean optional) {
            this.first = first;
            this.optional = optional;
        }

        private static Link links(ArrayList<Part> parts) {
            Link first = null;
            for (int i = parts.size() - 1; i >= 0; i--) first = new Link(parts.get(i), first);
            return first;
        }

        Composite with(boolean optional) {
            return optional == this.optional ? this : new Composite(first, optional);
        }

        boolean print(Printing to, StringBuilder text) {
            int length = text.length();
            if (optional) to.optional++;
            try {
                for (Link link = first; link != null; link = link.next) {
                    if (link.part.print(to, text)) continue;
                    text.setLength(length);
                    return true;
                }
            } finally {
                if (optional) to.optional--;
            }
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            if (optional) from.startOptional();
            int pos = position;
            for (Link link = first; link != null; link = link.next) {
                pos = link.part.parse(from, text, pos);
                if (pos >= 0) continue;
                if (!optional) return pos;
                from.endOptional(false);
                return position;
            }
            if (optional) from.endOptional(true);
            return pos;
        }

        public String toString() {
            StringBuilder text = new StringBuilder().append(optional ? '[' : '(');
            for (Link link = first; link != null; link = link.next) text.append(link.part);
            return text.append(optional ? ']' : ')').toString();
        }
    }

    static final class Pad extends Part {
        private final Part part;
        private final int width;
        private final char pad;

        Pad(Part part, int width, char pad) {
            this.part = part;
            this.width = width;
            this.pad = pad;
        }

        boolean print(Printing to, StringBuilder text) {
            int before = text.length();
            if (!part.print(to, text)) return false;
            int length = text.length() - before;
            if (length > width) throw new DateTimeException("Cannot print as output of " + length + " characters exceeds pad width of " + width);
            text.insert(before, String.valueOf(pad).repeat(width - length));
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            boolean strict = from.strict;
            if (position > text.length()) throw new IndexOutOfBoundsException();
            if (position == text.length()) return ~position;
            int end = position + width;
            if (end > text.length()) {
                if (strict) return ~position;
                end = text.length();
            }
            int pos = position;
            while (pos < end && from.same(text.charAt(pos), pad)) pos++;
            int result = part.parse(from, text.subSequence(0, end), pos);
            return result != end && strict ? ~(position + pos) : result;
        }

        public String toString() {
            return "Pad(" + part + "," + width + (pad == ' ' ? ")" : ",'" + pad + "')");
        }
    }

    /** How to read what follows. */
    static final class Setting extends Part {
        static final Setting SENSITIVE = new Setting(false, true);
        static final Setting INSENSITIVE = new Setting(false, false);
        static final Setting STRICT = new Setting(true, true);
        static final Setting LENIENT = new Setting(true, false);

        private final boolean strictness;
        private final boolean value;

        private Setting(boolean strictness, boolean value) {
            this.strictness = strictness;
            this.value = value;
        }

        boolean print(Printing to, StringBuilder text) {
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            if (strictness) from.strict = value;
            else from.caseSensitive = value;
            return position;
        }

        public String toString() {
            return (strictness ? "ParseStrict(" : "ParseCaseSensitive(") + value + ")";
        }
    }

    /** The value of a field that the text does not have. */
    static final class Default extends Part {
        private final TemporalField field;
        private final long value;

        Default(TemporalField field, long value) {
            this.field = field;
            this.value = value;
        }

        boolean print(Printing to, StringBuilder text) {
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            if (from.value(field) == null) from.put(field, value, position, position);
            return position;
        }
    }

    static final class Literal extends Part {
        private final String literal;

        Literal(String literal) {
            this.literal = literal;
        }

        boolean print(Printing to, StringBuilder text) {
            text.append(literal);
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            if (position > text.length() || position < 0) throw new IndexOutOfBoundsException();
            return from.has(text, position, literal) ? position + literal.length() : ~position;
        }

        public String toString() {
            return literal.equals("'") ? "''" : "'" + literal.replace("'", "''") + "'";
        }
    }

    static class Value extends Part {
        final TemporalField field;
        final int min;
        final int max;
        final SignStyle sign;
        /** The width of the values that follow at once, or -1 if this one is one of them. */
        final int next;

        Value(TemporalField field, int min, int max, SignStyle sign, int next) {
            this.field = field;
            this.min = min;
            this.max = max;
            this.sign = sign;
            this.next = next;
        }

        Value withNext(int next) {
            return new Value(field, min, max, sign, next);
        }

        /** Whether the text has the exact width even if it is read leniently. */
        boolean fixed(Parsing from) {
            return next == -1 || next > 0 && min == max && sign == SignStyle.NOT_NEGATIVE;
        }

        long shown(Printing to, long value) {
            return value;
        }

        boolean print(Printing to, StringBuilder text) {
            Long own = to.value(field);
            if (own == null) return false;
            long value = shown(to, own);
            String digits = value == Long.MIN_VALUE ? "9223372036854775808" : Long.toString(Math.abs(value));
            if (digits.length() > max) throw new DateTimeException("Field " + field + " cannot be printed as the value " + value + " exceeds the maximum print width of " + max);
            if (value >= 0) {
                if (sign == SignStyle.ALWAYS || sign == SignStyle.EXCEEDS_PAD && min < 19 && digits.length() > min) text.append(to.style.getPositiveSign());
            } else if (sign == SignStyle.NOT_NEGATIVE) {
                throw new DateTimeException("Field " + field + " cannot be printed as the value " + value + " cannot be negative according to the SignStyle");
            } else if (sign != SignStyle.NEVER) {
                text.append(to.style.getNegativeSign());
            }
            for (int i = digits.length(); i < min; i++) text.append(to.style.getZeroDigit());
            text.append(to.style.digits(digits));
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            int length = text.length();
            if (position == length) return ~position;
            char first = text.charAt(position);
            boolean positive = first == from.style.getPositiveSign();
            boolean negative = !positive && first == from.style.getNegativeSign();
            if (positive || negative) {
                if (!sign.parse(positive, from.strict, min == max)) return ~position;
                position++;
            } else if (sign == SignStyle.ALWAYS && from.strict) {
                return ~position;
            }
            boolean exact = from.strict || fixed(from);
            int least = exact ? min : 1;
            if (position + least > length) return ~position;
            int most = (exact ? max : 9) + Math.max(next, 0);
            int end = position;
            while (end < length && end - position < most && from.style.digit(text.charAt(end)) >= 0) end++;
            if (end - position < least) return ~position;
            // The digits of the values that follow are not of this one.
            if (next > 0) end = position + Math.min(end - position, Math.max(least, end - position - next));
            long value = 0;
            for (int i = position; i < end; i++) {
                int digit = from.style.digit(text.charAt(i));
                if (i - position == 18 && (value > Long.MAX_VALUE / 10 || value == Long.MAX_VALUE / 10 && digit > (negative ? 8 : 7))) {
                    end = i;
                    break;
                }
                value = value * 10 + digit;
            }
            if (negative) {
                if (value == 0 && from.strict) return ~(position - 1);
                value = -value;
            } else if (sign == SignStyle.EXCEEDS_PAD && from.strict) {
                if (positive && end - position <= min) return ~(position - 1);
                if (!positive && end - position > min) return ~position;
            }
            return put(from, value, position, end);
        }

        int put(Parsing from, long value, int errorPos, int successPos) {
            return from.put(field, value, errorPos, successPos);
        }

        public String toString() {
            if (min == 1 && max == 19 && sign == SignStyle.NORMAL) return "Value(" + field + ")";
            if (min == max && sign == SignStyle.NOT_NEGATIVE) return "Value(" + field + "," + min + ")";
            return "Value(" + field + "," + min + "," + max + "," + sign + ")";
        }
    }

    /** The last digits of a value. */
    static final class Reduced extends Value {
        private final int base;
        private final ChronoLocalDate baseDate;

        Reduced(TemporalField field, int min, int max, int base, ChronoLocalDate baseDate, int next) {
            super(field, min, max, SignStyle.NOT_NEGATIVE, next);
            this.base = base;
            this.baseDate = baseDate;
        }

        Value withNext(int next) {
            return new Reduced(field, min, max, base, baseDate, next);
        }

        boolean fixed(Parsing from) {
            return from.strict && super.fixed(from);
        }

        private int base(Chronology chrono) {
            return baseDate == null ? base : chrono.date(baseDate).get(field);
        }

        long shown(Printing to, long value) {
            int from = base(Chronology.from(to.temporal));
            return Math.abs(value) % TENS[value >= from && value < from + TENS[min] ? min : max];
        }

        int put(Parsing from, long value, int errorPos, int successPos) {
            if (successPos - errorPos == min && value >= 0) {
                int start = base(from.chronology());
                long part = start - start % TENS[min];
                value = start > 0 ? part + value : part - value;
                if (value < start) value += TENS[min];
            }
            return super.put(from, value, errorPos, successPos);
        }

        public String toString() {
            return "ReducedValue(" + field + "," + min + "," + max + "," + (baseDate == null ? (Object) base : baseDate) + ")";
        }
    }

    /** A value of all that the field can have, as the digits after a point. */
    static final class Fraction extends Value {
        private final boolean point;

        Fraction(TemporalField field, int min, int max, boolean point, int next) {
            super(field, min, max, SignStyle.NOT_NEGATIVE, next);
            this.point = point;
        }

        Value withNext(int next) {
            return new Fraction(field, min, max, point, next);
        }

        boolean fixed(Parsing from) {
            return from.strict && min == max && !point;
        }

        boolean print(Printing to, StringBuilder text) {
            Long value = to.value(field);
            if (value == null) return false;
            ValueRange range = field.range();
            range.checkValidValue(value, field);
            long size = range.getMaximum() - range.getMinimum() + 1;
            long rest = value - range.getMinimum();
            StringBuilder digits = new StringBuilder(9);
            for (int i = 0; i < max && (rest != 0 || i < min); i++) {
                rest *= 10;
                digits.append((char) ('0' + rest / size));
                rest %= size;
            }
            if (digits.length() == 0) return true;
            if (point) text.append(to.style.getDecimalSeparator());
            text.append(to.style.digits(digits.toString()));
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            boolean exact = from.strict || fixed(from);
            int least = exact ? min : 0;
            int most = exact ? max : 9;
            int length = text.length();
            if (position == length) return least > 0 ? ~position : position;
            if (point) {
                if (text.charAt(position) != from.style.getDecimalSeparator()) return least > 0 ? ~position : position;
                position++;
            }
            if (position + least > length) return ~position;
            int end = position;
            long total = 0;
            while (end < length && end - position < most) {
                int digit = from.style.digit(text.charAt(end));
                if (digit < 0) break;
                total = total * 10 + digit;
                end++;
            }
            if (end - position < least) return ~position;
            ValueRange range = field.range();
            long size = range.getMaximum() - range.getMinimum() + 1;
            long ten = TENS[end - position];
            return from.put(field, range.getMinimum() + total * (size / ten) + total * (size % ten) / ten, position, end);
        }

        public String toString() {
            return "Fraction(" + field + "," + min + "," + max + (point ? ",DecimalPoint" : "") + ")";
        }
    }

    /** A field of the weeks that the locale has. */
    static final class Week extends Value {
        private final char letter;
        private final int count;

        Week(char letter, int count, int min, int max, int next) {
            super(null, min, max, SignStyle.NOT_NEGATIVE, next);
            this.letter = letter;
            this.count = count;
        }

        Value withNext(int next) {
            return new Week(letter, count, min, max, next);
        }

        private Value part(Locale locale) {
            WeekFields weeks = WeekFields.of(locale);
            if (letter == 'Y') {
                if (count == 2) return new Reduced(weeks.weekBasedYear(), 2, 2, 0, BASE_DATE, next);
                return new Value(weeks.weekBasedYear(), count, 19, count < 4 ? SignStyle.NORMAL : SignStyle.EXCEEDS_PAD, next);
            }
            TemporalField field = letter == 'w' ? weeks.weekOfWeekBasedYear() : letter == 'W' ? weeks.weekOfMonth() : weeks.dayOfWeek();
            return new Value(field, count == 2 ? 2 : 1, 2, SignStyle.NOT_NEGATIVE, next);
        }

        boolean print(Printing to, StringBuilder text) {
            return part(to.locale).print(to, text);
        }

        int parse(Parsing from, CharSequence text, int position) {
            return part(from.formatter.getLocale()).parse(from, text, position);
        }

        public String toString() {
            if (letter == 'Y') {
                if (count == 1) return "Localized(WeekBasedYear)";
                if (count == 2) return "Localized(ReducedValue(WeekBasedYear,2,2,2000-01-01))";
                return "Localized(WeekBasedYear," + count + ",19," + (count < 4 ? SignStyle.NORMAL : SignStyle.EXCEEDS_PAD) + ")";
            }
            return "Localized(" + (letter == 'w' ? "WeekOfWeekBasedYear" : letter == 'W' ? "WeekOfMonth" : "DayOfWeek") + "," + count + ")";
        }
    }

    static final class Text extends Part {
        private static final TextStyle[] STYLES = TextStyle.values();

        private final TemporalField field;
        private final TextStyle style;
        /** Its own words, or null for those of the locale. */
        private final Map<Long, String> words;

        Text(TemporalField field, TextStyle style, Map<Long, String> words) {
            this.field = field;
            this.style = style;
            this.words = words;
        }

        private Value number() {
            return new Value(field, 1, 19, SignStyle.NORMAL, 0);
        }

        boolean print(Printing to, StringBuilder text) {
            Long value = to.value(field);
            if (value == null) return false;
            String word = null;
            if (words != null) {
                word = words.get(value);
            } else {
                String[] all = Texts.of(field, style, to.locale);
                long index = value - (field == AMPM_OF_DAY || field == ERA ? 0 : 1);
                if (all != null && index >= 0 && index < all.length) word = all[(int) index];
            }
            if (word == null) return number().print(to, text);
            text.append(word);
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            if (position < 0 || position > text.length()) throw new IndexOutOfBoundsException();
            boolean any = false;
            int longest = -1;
            long found = 0;
            if (words != null) {
                any = true;
                for (Map.Entry<Long, String> entry : words.entrySet()) {
                    String word = entry.getValue();
                    if (word.length() < longest || !from.has(text, position, word)) continue;
                    longest = word.length();
                    found = entry.getKey();
                }
            } else {
                for (TextStyle one : STYLES) {
                    if (from.strict && one != style) continue;
                    String[] all = Texts.of(field, one, from.formatter.getLocale());
                    if (all == null) continue;
                    any = true;
                    // The last value if more than one has the word.
                    for (int i = 0; i < all.length; i++) {
                        if (all[i].length() < longest || !from.has(text, position, all[i])) continue;
                        longest = all[i].length();
                        found = i + (field == AMPM_OF_DAY || field == ERA ? 0 : 1);
                    }
                }
            }
            if (longest >= 0) return from.put(field, found, position, position + longest);
            if (any) {
                if (field == ERA && !from.strict) {
                    for (IsoEra era : IsoEra.values()) {
                        if (from.has(text, position, era.toString())) return from.put(field, era.getValue(), position, position + era.toString().length());
                    }
                }
                if (from.strict) return ~position;
            }
            return number().parse(from, text, position);
        }

        public String toString() {
            return "Text(" + field + (style == TextStyle.FULL ? ")" : "," + style + ")");
        }
    }

    static final class Moment extends Part {
        /** The seconds of ten thousand years. */
        private static final long YEARS = 146097L * 25 * 86400;
        private static final long YEAR_0 = -719528L * 86400;

        /** Of the fraction. -1 is for as many as there are, -2 for groups of three. */
        private final int digits;

        Moment(int digits) {
            this.digits = digits;
        }

        boolean print(Printing to, StringBuilder text) {
            Long seconds = to.value(INSTANT_SECONDS);
            if (seconds == null) return false;
            int nano = to.temporal.isSupported(NANO_OF_SECOND) ? NANO_OF_SECOND.checkValidIntValue(to.temporal.getLong(NANO_OF_SECOND)) : 0;
            // An instant can be of a year that a LocalDateTime cannot have.
            long tenThousands = Math.floorDiv(seconds - YEAR_0, YEARS);
            LocalDateTime time = LocalDateTime.ofEpochSecond(seconds - tenThousands * YEARS, 0, ZoneOffset.UTC);
            long year = tenThousands * 10_000 + time.getYear();
            if (year < 0 || year > 9999) text.append(year < 0 ? '-' : '+');
            String shown = Long.toString(Math.abs(year));
            text.append("0".repeat(Math.max(4 - shown.length(), 0))).append(shown).append(time.toString(), 4, time.getSecond() == 0 ? 16 : 19);
            if (time.getSecond() == 0) text.append(":00");
            int count = digits;
            if (count < 0) {
                count = 0;
                for (long rest = nano; rest != 0; rest = rest * 10 % TENS[9]) count++;
                if (digits == -2) count = (count + 2) / 3 * 3;
            }
            if (count > 0) {
                text.append('.');
                for (int i = 1; i <= count; i++) text.append((char) ('0' + nano / TENS[9 - i] % 10));
            }
            text.append('Z');
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            Composite parts = new DateTimeFormatterBuilder().append(DateTimeFormatter.ISO_LOCAL_DATE).appendLiteral('T')
                    .appendValue(HOUR_OF_DAY, 2).appendLiteral(':').appendValue(MINUTE_OF_HOUR, 2).appendLiteral(':').appendValue(SECOND_OF_MINUTE, 2)
                    .appendFraction(NANO_OF_SECOND, Math.max(digits, 0), digits < 0 ? 9 : digits, true).appendOffsetId().toFormatter().parts(false);
            Parsing own = from.copy();
            int end = parts.parse(own, text, position);
            if (end < 0) return end;
            long year = own.value(YEAR);
            int hour = own.value(HOUR_OF_DAY).intValue();
            int minute = own.value(MINUTE_OF_HOUR).intValue();
            int second = own.value(SECOND_OF_MINUTE).intValue();
            Long fraction = own.value(NANO_OF_SECOND);
            int nano = fraction == null ? 0 : fraction.intValue();
            Long offset = own.value(OFFSET_SECONDS);
            int days = 0;
            if (hour == 24 && minute == 0 && second == 0 && nano == 0) {
                hour = 0;
                days = 1;
            } else if (hour == 23 && minute == 59 && second == 60) {
                from.current().leapSecond = true;
                second = 59;
            }
            long seconds;
            try {
                LocalDateTime time = LocalDateTime.of((int) (year % 10_000), own.value(MONTH_OF_YEAR).intValue(), own.value(DAY_OF_MONTH).intValue(), hour, minute, second, 0).plusDays(days);
                seconds = time.toEpochSecond(ZoneOffset.ofTotalSeconds(offset == null ? 0 : offset.intValue())) + Math.multiplyExact(year / 10_000, YEARS);
            } catch (RuntimeException e) {
                return ~position;
            }
            return from.put(NANO_OF_SECOND, nano, position, from.put(INSTANT_SECONDS, seconds, position, end));
        }

        public String toString() {
            return "Instant()";
        }
    }

    static final class Offset extends Part {
        static final String[] PATTERNS = {
            "+HH", "+HHmm", "+HH:mm", "+HHMM", "+HH:MM", "+HHMMss", "+HH:MM:ss", "+HHMMSS", "+HH:MM:SS", "+HHmmss", "+HH:mm:ss",
            "+H", "+Hmm", "+H:mm", "+HMM", "+H:MM", "+HMMss", "+H:MM:ss", "+HMMSS", "+H:MM:SS", "+Hmmss", "+H:mm:ss",
        };
        static final Offset ID = new Offset("+HH:MM:ss", "Z");
        static final Offset ID_ZERO = new Offset("+HH:MM:ss", "0");
        private static final int NONE = 0;
        private static final int MAYBE = 1;
        private static final int ALWAYS = 2;

        private final String pattern;
        private final String zero;
        private final boolean twoDigits;
        private final boolean colon;
        /** Whether there are minutes, and seconds. */
        private final int minutes;
        private final int seconds;

        Offset(String pattern, String zero) {
            int type = -1;
            for (int i = 0; i < PATTERNS.length; i++) if (PATTERNS[i].equals(pattern)) type = i;
            if (type < 0) throw new IllegalArgumentException("Invalid zone offset pattern: " + pattern);
            this.pattern = pattern;
            this.zero = zero;
            twoDigits = type < 11;
            type %= 11;
            colon = type > 0 && type % 2 == 0;
            minutes = type == 0 ? NONE : type < 3 || type > 8 ? MAYBE : ALWAYS;
            seconds = type < 5 ? NONE : type == 7 || type == 8 ? ALWAYS : MAYBE;
        }

        private static void two(StringBuilder text, int value) {
            text.append((char) ('0' + value / 10)).append((char) ('0' + value % 10));
        }

        boolean print(Printing to, StringBuilder text) {
            Long offset = to.value(OFFSET_SECONDS);
            if (offset == null) return false;
            int total = Math.toIntExact(offset);
            int hour = Math.abs(total / 3600 % 100);
            int minute = Math.abs(total / 60 % 60);
            int second = Math.abs(total % 60);
            boolean withSeconds = seconds == ALWAYS || seconds == MAYBE && second > 0;
            boolean withMinutes = minutes == ALWAYS || minutes == MAYBE && (minute > 0 || withSeconds);
            if (hour + (withMinutes ? minute : 0) + (withSeconds ? second : 0) == 0) {
                text.append(zero);
                return true;
            }
            text.append(total < 0 ? '-' : '+');
            if (twoDigits || hour > 9) two(text, hour);
            else text.append((char) ('0' + hour));
            if (withMinutes) two(colon ? text.append(':') : text, minute);
            if (withSeconds) two(colon ? text.append(':') : text, second);
            return true;
        }

        private static int digit(CharSequence text, int position) {
            if (position >= text.length()) return -1;
            char c = text.charAt(position);
            return c >= '0' && c <= '9' ? c - '0' : -1;
        }

        /** Of two digits, or -1. */
        private static int number(CharSequence text, int position, boolean colon) {
            if (colon) {
                if (position >= text.length() || text.charAt(position) != ':') return -1;
                position++;
            }
            int tens = digit(text, position);
            int ones = digit(text, position + 1);
            return tens < 0 || ones < 0 || tens > 5 ? -1 : tens * 10 + ones;
        }

        int parse(Parsing from, CharSequence text, int position) {
            int length = text.length();
            if (position == length) return zero.isEmpty() ? from.put(OFFSET_SECONDS, 0, position, position) : ~position;
            if (!zero.isEmpty() && from.has(text, position, zero)) return from.put(OFFSET_SECONDS, 0, position, position + zero.length());
            char sign = text.charAt(position);
            if (sign == '+' || sign == '-') {
                int[] value = new int[3];
                int end = from.strict ? strict(text, position + 1, value) : lenient(text, position + 1, value);
                if (end >= 0) {
                    if (value[0] > 23 || value[1] > 59 || value[2] > 59) throw new DateTimeException("Value out of range: Hour[0-23], Minute[0-59], Second[0-59]");
                    int total = value[0] * 3600 + value[1] * 60 + value[2];
                    return from.put(OFFSET_SECONDS, sign == '-' ? -total : total, position, end);
                }
            }
            return zero.isEmpty() ? from.put(OFFSET_SECONDS, 0, position, position) : ~position;
        }

        /** Gives the end, or -1. */
        private int strict(CharSequence text, int position, int[] value) {
            int most = 2 + (minutes == NONE ? 0 : 2) + (seconds == NONE ? 0 : 2);
            if (!twoDigits && !colon) return joined(text, position, value, 1 + (minutes == ALWAYS ? 2 : 0) + (seconds == ALWAYS ? 2 : 0), most);
            return apart(text, position, value, twoDigits, colon, minutes, seconds);
        }

        private int lenient(CharSequence text, int position, int[] value) {
            boolean colons = colon;
            if (minutes == NONE) {
                int after = digit(text, position + 1) < 0 ? position + 1 : position + 2;
                colons = after < text.length() && text.charAt(after) == ':';
            }
            if (colons || twoDigits) return apart(text, position, value, twoDigits, colons, MAYBE, MAYBE);
            return joined(text, position, value, 1, 6);
        }

        private static int apart(CharSequence text, int position, int[] value, boolean two, boolean colon, int minutes, int seconds) {
            int first = digit(text, position);
            if (first < 0) return -1;
            int second = digit(text, position + 1);
            if (two && (second < 0 || first > 5)) return -1;
            value[0] = second < 0 ? first : first * 10 + second;
            position += second < 0 ? 1 : 2;
            for (int i = 1; i < 3; i++) {
                int need = i == 1 ? minutes : seconds;
                if (need == NONE) break;
                int part = number(text, position, colon);
                if (part < 0) {
                    if (need == ALWAYS) return -1;
                    break;
                }
                value[i] = part;
                position += colon ? 3 : 2;
            }
            return position;
        }

        /** An odd number of digits has one for the hour. */
        private static int joined(CharSequence text, int position, int[] value, int least, int most) {
            int count = 0;
            while (count < most && digit(text, position + count) >= 0) count++;
            if (count < least) return -1;
            int at = position;
            value[0] = digit(text, at++);
            if (count % 2 == 0) value[0] = value[0] * 10 + digit(text, at++);
            for (int i = 1; at < position + count; i++, at += 2) value[i] = digit(text, at) * 10 + digit(text, at + 1);
            return at;
        }

        public String toString() {
            return "Offset(" + pattern + ",'" + zero.replace("'", "''") + "')";
        }
    }

    static final class LocalOffset extends Part {
        private final TextStyle style;

        LocalOffset(TextStyle style) {
            this.style = style;
        }

        boolean print(Printing to, StringBuilder text) {
            Long offset = to.value(OFFSET_SECONDS);
            if (offset == null) return false;
            text.append("GMT");
            int total = Math.toIntExact(offset);
            if (total == 0) return true;
            int hour = Math.abs(total / 3600 % 100);
            int minute = Math.abs(total / 60 % 60);
            int second = Math.abs(total % 60);
            text.append(total < 0 ? '-' : '+');
            if (style == TextStyle.FULL || hour > 9) Offset.two(text, hour);
            else text.append((char) ('0' + hour));
            if (style == TextStyle.FULL || minute != 0 || second != 0) Offset.two(text.append(':'), minute);
            if (second != 0) Offset.two(text.append(':'), second);
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            if (!from.has(text, position, "GMT")) return ~position;
            int pos = position + 3;
            if (pos == text.length()) return from.put(OFFSET_SECONDS, 0, position, pos);
            char sign = text.charAt(pos);
            if (sign != '+' && sign != '-') return from.put(OFFSET_SECONDS, 0, position, pos);
            pos++;
            int hour = digit(text.charAt(pos));
            int ones = style == TextStyle.FULL ? digit(text.charAt(pos + 1)) : Offset.digit(text, pos + 1);
            if (hour < 0 || style == TextStyle.FULL && ones < 0) return ~position;
            pos++;
            if (ones >= 0) {
                hour = hour * 10 + ones;
                pos++;
            }
            int minute;
            if (style == TextStyle.FULL) {
                if (text.charAt(pos) != ':') return ~position;
                int first = digit(text.charAt(pos + 1));
                int second = digit(text.charAt(pos + 2));
                if (first < 0 || second < 0) return ~position;
                minute = first * 10 + second;
            } else {
                minute = pair(text, pos);
            }
            int second = 0;
            if (minute >= 0) {
                pos += 3;
                second = pair(text, pos);
                if (second >= 0) pos += 3;
            }
            long total = hour * 3600L + Math.max(minute, 0) * 60L + Math.max(second, 0);
            return from.put(OFFSET_SECONDS, sign == '-' ? -total : total, position, pos);
        }

        private static int digit(char c) {
            return c >= '0' && c <= '9' ? c - '0' : -1;
        }

        /** A colon and two digits, or -1. */
        private static int pair(CharSequence text, int position) {
            if (position >= text.length() || text.charAt(position) != ':') return -1;
            int tens = Offset.digit(text, position + 1);
            int ones = Offset.digit(text, position + 2);
            return tens < 0 || ones < 0 ? -1 : tens * 10 + ones;
        }

        public String toString() {
            return "LocalizedOffset(" + style + ")";
        }
    }

    static class Zone extends Part {
        private final TemporalQuery<ZoneId> query;
        private final String description;

        Zone(TemporalQuery<ZoneId> query, String description) {
            this.query = query;
            this.description = description;
        }

        String name(Printing to, ZoneId zone) {
            return zone.getId();
        }

        Texts.Names names(Parsing from) {
            return Texts.Names.IDS;
        }

        boolean print(Printing to, StringBuilder text) {
            ZoneId zone = to.value(query);
            if (zone == null) return false;
            text.append(name(to, zone));
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            int length = text.length();
            if (position > length) throw new IndexOutOfBoundsException();
            if (position == length) return ~position;
            char first = text.charAt(position);
            if (first == '+' || first == '-') return offset(from, text, position, position, Offset.ID);
            boolean utc = from.has(text, position, "UTC");
            if (utc && (position + 3 == length || text.charAt(position + 3) == '+' || text.charAt(position + 3) == '-')) return offset(from, text, position, position + 3, Offset.ID_ZERO);
            if (!utc && from.has(text, position, "UT")) return offset(from, text, position, position + 2, Offset.ID_ZERO);
            if (from.has(text, position, "GMT0")) {
                from.put(ZoneId.of("GMT0"));
                return position + 4;
            }
            if (from.has(text, position, "GMT")) return offset(from, text, position, position + 3, Offset.ID_ZERO);
            int[] size = new int[1];
            String id = names(from).find(text, position, from.caseSensitive, size);
            if (id == null) {
                if (!from.same(first, 'Z')) return ~position;
                from.put(ZoneOffset.UTC);
                return position + 1;
            }
            from.put(ZoneId.of(id));
            return position + size[0];
        }

        private static int offset(Parsing from, CharSequence text, int start, int position, Offset part) {
            String prefix = text.subSequence(start, position).toString().toUpperCase(Locale.ROOT);
            if (position >= text.length() || text.charAt(position) == '0' || from.same(text.charAt(position), 'Z')) {
                from.put(ZoneId.of(prefix));
                return position;
            }
            Parsing own = from.copy();
            int end = part.parse(own, text, position);
            try {
                if (end < 0) {
                    if (part == Offset.ID) return ~start;
                    from.put(ZoneId.of(prefix));
                    return position;
                }
                from.put(ZoneId.ofOffset(prefix, ZoneOffset.ofTotalSeconds(own.value(OFFSET_SECONDS).intValue())));
                return end;
            } catch (DateTimeException e) {
                return ~start;
            }
        }

        public String toString() {
            return description;
        }
    }

    static final class ZoneText extends Zone {
        private final TextStyle style;
        private final boolean generic;
        private final Set<ZoneId> preferred;

        ZoneText(TextStyle style, boolean generic, Set<ZoneId> preferred) {
            super(TemporalQueries.zoneId(), "ZoneText(" + style + ")");
            this.style = style;
            this.generic = generic;
            this.preferred = preferred;
        }

        String name(Printing to, ZoneId zone) {
            if (zone instanceof ZoneOffset) return zone.getId();
            int kind = 0;
            if (!generic) {
                TemporalAccessor temporal = to.temporal;
                Instant moment = null;
                if (temporal.isSupported(INSTANT_SECONDS)) {
                    moment = Instant.from(temporal);
                } else if (temporal.isSupported(EPOCH_DAY) && temporal.isSupported(NANO_OF_DAY)) {
                    LocalDateTime local = LocalDateTime.of(LocalDate.ofEpochDay(temporal.getLong(EPOCH_DAY)), LocalTime.ofNanoOfDay(temporal.getLong(NANO_OF_DAY)));
                    if (zone.getRules().getTransition(local) == null) moment = local.atZone(zone).toInstant();
                }
                if (moment != null) kind = zone.getRules().isDaylightSavings(moment) ? 2 : 1;
            }
            String name = Texts.Zones.of(to.locale).name(zone.getId(), style, kind);
            return name == null ? zone.getId() : name;
        }

        Texts.Names names(Parsing from) {
            if (style == TextStyle.NARROW) return Texts.Names.IDS;
            Texts.Zones zones = Texts.Zones.of(from.formatter.getLocale());
            return (style == TextStyle.FULL ? zones.full : zones.small).preferring(preferred, zones, style);
        }
    }

    static final class ChronologyName extends Part {
        ChronologyName() {}

        boolean print(Printing to, StringBuilder text) {
            Chronology chrono = to.value(TemporalQueries.chronology());
            if (chrono == null) return false;
            text.append(chrono.getId());
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            if (position < 0 || position > text.length()) throw new IndexOutOfBoundsException();
            if (!from.has(text, position, "ISO")) return ~position;
            from.current().chrono = IsoChronology.INSTANCE;
            return position + 3;
        }
    }

    static final class Localized extends Part {
        private static final ConcurrentHashMap<String, Composite> CACHE = new ConcurrentHashMap<>();

        private final FormatStyle date;
        private final FormatStyle time;

        Localized(FormatStyle date, FormatStyle time) {
            this.date = date;
            this.time = time;
        }

        private Composite parts(Locale locale) {
            String pattern = Texts.pattern(date, time, locale);
            Composite parts = CACHE.get(pattern);
            if (parts == null) {
                parts = new DateTimeFormatterBuilder().appendPattern(pattern).toFormatter(locale).parts(false);
                CACHE.put(pattern, parts);
            }
            return parts;
        }

        boolean print(Printing to, StringBuilder text) {
            return parts(to.locale).print(to, text);
        }

        int parse(Parsing from, CharSequence text, int position) {
            return parts(from.formatter.getLocale()).parse(from, text, position);
        }

        public String toString() {
            return "Localized(" + (date == null ? "" : date) + "," + (time == null ? "" : time) + ")";
        }
    }

    static final class DayPart extends Part {
        private static final TextStyle[] STYLES = {TextStyle.FULL, TextStyle.SHORT, TextStyle.NARROW};

        private final TextStyle style;

        DayPart(TextStyle style) {
            this.style = style;
        }

        boolean print(Printing to, StringBuilder text) {
            Long hour = to.value(HOUR_OF_DAY);
            if (hour == null) return false;
            long minute = to.temporal.isSupported(MINUTE_OF_HOUR) ? to.temporal.getLong(MINUTE_OF_HOUR) : 0;
            text.append(DayPeriod.of(to.locale, Math.floorMod(hour, 24) * 60 + Math.floorMod(minute, 60)).name(style));
            return true;
        }

        int parse(Parsing from, CharSequence text, int position) {
            if (position < 0 || position > text.length()) throw new IndexOutOfBoundsException();
            int longest = -1;
            DayPeriod found = null;
            for (TextStyle one : STYLES) {
                if (from.strict && one != style) continue;
                for (DayPeriod period : DayPeriod.all(from.formatter.getLocale())) {
                    String name = period.name(one);
                    if (name.length() <= longest || !from.has(text, position, name)) continue;
                    longest = name.length();
                    found = period;
                }
            }
            if (found == null) return ~position;
            Parsed parsed = from.current();
            if (parsed.dayPeriod != null && parsed.dayPeriod != found) return ~position;
            parsed.dayPeriod = found;
            return position + longest;
        }

        public String toString() {
            return "DayPeriod(" + style + ")";
        }
    }
}
