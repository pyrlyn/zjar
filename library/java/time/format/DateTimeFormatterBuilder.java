package java.time.format;

import static java.time.temporal.ChronoField.*;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.chrono.ChronoLocalDate;
import java.time.chrono.Chronology;
import java.time.temporal.IsoFields;
import java.time.temporal.JulianFields;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalQuery;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import sun.util.resources.Texts;

public final class DateTimeFormatterBuilder {
    private static final TemporalQuery<ZoneId> REGION_ONLY = temporal -> {
        ZoneId zone = temporal.query(TemporalQueries.zoneId());
        return zone instanceof ZoneOffset ? null : zone;
    };

    /** An optional section that is not ended yet, or the formatter itself. */
    private static final class Level {
        final ArrayList<Parts.Part> parts = new ArrayList<>();
        int padWidth;
        char padChar;
        /** Of the value whose digits can go on with those of the next one, or -1. */
        int value = -1;
    }

    private final ArrayList<Level> levels = new ArrayList<>();

    public DateTimeFormatterBuilder() {
        levels.add(new Level());
    }

    public static String getLocalizedDateTimePattern(FormatStyle dateStyle, FormatStyle timeStyle, Chronology chrono, Locale locale) {
        Objects.requireNonNull(locale, "locale");
        Objects.requireNonNull(chrono, "chrono");
        if (dateStyle == null && timeStyle == null) throw new IllegalArgumentException("Either dateStyle or timeStyle must be non-null");
        return Texts.pattern(dateStyle, timeStyle, locale);
    }

    private Level level() {
        return levels.get(levels.size() - 1);
    }

    private DateTimeFormatterBuilder add(Parts.Part part) {
        Level level = level();
        if (level.padWidth > 0) {
            part = new Parts.Pad(part, level.padWidth, level.padChar);
            level.padWidth = 0;
        }
        level.parts.add(part);
        level.value = -1;
        return this;
    }

    private DateTimeFormatterBuilder addValue(Parts.Value part) {
        Level level = level();
        int before = level.value;
        if (before < 0) {
            add(part);
            level.value = level.parts.size() - 1;
            // A padded value has its own width.
            if (!(level.parts.get(level.value) instanceof Parts.Value)) level.value = -1;
            return this;
        }
        Parts.Value first = (Parts.Value) level.parts.get(before);
        if (part.min == part.max && part.sign == SignStyle.NOT_NEGATIVE) {
            level.parts.set(before, first.withNext(first.next + part.max));
            add(part.withNext(-1));
            level.value = before;
        } else {
            level.parts.set(before, first.withNext(-1));
            add(part);
            level.value = level.parts.size() - 1;
        }
        return this;
    }

    public DateTimeFormatterBuilder parseCaseSensitive() {
        return add(Parts.Setting.SENSITIVE);
    }

    public DateTimeFormatterBuilder parseCaseInsensitive() {
        return add(Parts.Setting.INSENSITIVE);
    }

    public DateTimeFormatterBuilder parseStrict() {
        return add(Parts.Setting.STRICT);
    }

    public DateTimeFormatterBuilder parseLenient() {
        return add(Parts.Setting.LENIENT);
    }

    public DateTimeFormatterBuilder parseDefaulting(TemporalField field, long value) {
        Objects.requireNonNull(field, "field");
        return add(new Parts.Default(field, value));
    }

    public DateTimeFormatterBuilder appendValue(TemporalField field) {
        Objects.requireNonNull(field, "field");
        return addValue(new Parts.Value(field, 1, 19, SignStyle.NORMAL, 0));
    }

    public DateTimeFormatterBuilder appendValue(TemporalField field, int width) {
        Objects.requireNonNull(field, "field");
        if (width < 1 || width > 19) throw new IllegalArgumentException("The width must be from 1 to 19 inclusive but was " + width);
        return addValue(new Parts.Value(field, width, width, SignStyle.NOT_NEGATIVE, 0));
    }

    public DateTimeFormatterBuilder appendValue(TemporalField field, int minWidth, int maxWidth, SignStyle signStyle) {
        if (minWidth == maxWidth && signStyle == SignStyle.NOT_NEGATIVE) return appendValue(field, maxWidth);
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(signStyle, "signStyle");
        if (minWidth < 1 || minWidth > 19) throw new IllegalArgumentException("The minimum width must be from 1 to 19 inclusive but was " + minWidth);
        if (maxWidth < 1 || maxWidth > 19) throw new IllegalArgumentException("The maximum width must be from 1 to 19 inclusive but was " + maxWidth);
        if (maxWidth < minWidth) throw new IllegalArgumentException("The maximum width must exceed or equal the minimum width but " + maxWidth + " < " + minWidth);
        return addValue(new Parts.Value(field, minWidth, maxWidth, signStyle, 0));
    }

    private DateTimeFormatterBuilder reduced(TemporalField field, int width, int maxWidth, int baseValue, ChronoLocalDate baseDate) {
        if (width < 1 || width > 10) throw new IllegalArgumentException("The minWidth must be from 1 to 10 inclusive but was " + width);
        // Java names the other width here.
        if (maxWidth < 1 || maxWidth > 10) throw new IllegalArgumentException("The maxWidth must be from 1 to 10 inclusive but was " + width);
        if (maxWidth < width) throw new IllegalArgumentException("Maximum width must exceed or equal the minimum width but " + maxWidth + " < " + width);
        if (baseDate == null) {
            if (!field.range().isValidValue(baseValue)) throw new IllegalArgumentException("The base value must be within the range of the field");
            if (baseValue + Long.parseLong("1" + "0".repeat(width)) > Integer.MAX_VALUE) throw new DateTimeException("Unable to add printer-parser as the range exceeds the capacity of an int");
        }
        return addValue(new Parts.Reduced(field, width, maxWidth, baseValue, baseDate, 0));
    }

    public DateTimeFormatterBuilder appendValueReduced(TemporalField field, int width, int maxWidth, int baseValue) {
        Objects.requireNonNull(field, "field");
        return reduced(field, width, maxWidth, baseValue, null);
    }

    public DateTimeFormatterBuilder appendValueReduced(TemporalField field, int width, int maxWidth, ChronoLocalDate baseDate) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(baseDate, "baseDate");
        return reduced(field, width, maxWidth, 0, baseDate);
    }

    public DateTimeFormatterBuilder appendFraction(TemporalField field, int minWidth, int maxWidth, boolean decimalPoint) {
        Objects.requireNonNull(field, "field");
        if (!field.range().isFixed()) throw new IllegalArgumentException("Field must have a fixed set of values: " + field);
        if (minWidth < 0 || minWidth > 9) throw new IllegalArgumentException("Minimum width must be from 0 to 9 inclusive but was " + minWidth);
        if (maxWidth < 1 || maxWidth > 9) throw new IllegalArgumentException("Maximum width must be from 1 to 9 inclusive but was " + maxWidth);
        if (maxWidth < minWidth) throw new IllegalArgumentException("Maximum width must exceed or equal the minimum width but " + maxWidth + " < " + minWidth);
        Parts.Fraction part = new Parts.Fraction(field, minWidth, maxWidth, decimalPoint, 0);
        return minWidth == maxWidth && !decimalPoint ? addValue(part) : add(part);
    }

    public DateTimeFormatterBuilder appendText(TemporalField field) {
        return appendText(field, TextStyle.FULL);
    }

    public DateTimeFormatterBuilder appendText(TemporalField field, TextStyle textStyle) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(textStyle, "textStyle");
        return add(new Parts.Text(field, textStyle, null));
    }

    public DateTimeFormatterBuilder appendText(TemporalField field, Map<Long, String> textLookup) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(textLookup, "textLookup");
        return add(new Parts.Text(field, TextStyle.FULL, new LinkedHashMap<>(textLookup)));
    }

    public DateTimeFormatterBuilder appendInstant() {
        return add(new Parts.Moment(-2));
    }

    public DateTimeFormatterBuilder appendInstant(int fractionalDigits) {
        if (fractionalDigits < -1 || fractionalDigits > 9) throw new IllegalArgumentException("The fractional digits must be from -1 to 9 inclusive but was " + fractionalDigits);
        return add(new Parts.Moment(fractionalDigits));
    }

    public DateTimeFormatterBuilder appendOffsetId() {
        return add(Parts.Offset.ID);
    }

    public DateTimeFormatterBuilder appendOffset(String pattern, String noOffsetText) {
        Objects.requireNonNull(pattern, "pattern");
        Objects.requireNonNull(noOffsetText, "noOffsetText");
        return add(new Parts.Offset(pattern, noOffsetText));
    }

    public DateTimeFormatterBuilder appendLocalizedOffset(TextStyle style) {
        Objects.requireNonNull(style, "style");
        if (style != TextStyle.FULL && style != TextStyle.SHORT) throw new IllegalArgumentException("Style must be either full or short");
        return add(new Parts.LocalOffset(style));
    }

    public DateTimeFormatterBuilder appendZoneId() {
        return add(new Parts.Zone(TemporalQueries.zoneId(), "ZoneId()"));
    }

    public DateTimeFormatterBuilder appendZoneRegionId() {
        return add(new Parts.Zone(REGION_ONLY, "ZoneRegionId()"));
    }

    public DateTimeFormatterBuilder appendZoneOrOffsetId() {
        return add(new Parts.Zone(TemporalQueries.zone(), "ZoneOrOffsetId()"));
    }

    public DateTimeFormatterBuilder appendZoneText(TextStyle textStyle) {
        return add(new Parts.ZoneText(Objects.requireNonNull(textStyle, "textStyle"), false, null));
    }

    public DateTimeFormatterBuilder appendZoneText(TextStyle textStyle, Set<ZoneId> preferredZones) {
        Objects.requireNonNull(preferredZones, "preferredZones");
        return add(new Parts.ZoneText(Objects.requireNonNull(textStyle, "textStyle"), false, preferredZones));
    }

    public DateTimeFormatterBuilder appendGenericZoneText(TextStyle textStyle) {
        return add(new Parts.ZoneText(Objects.requireNonNull(textStyle, "textStyle"), true, null));
    }

    public DateTimeFormatterBuilder appendGenericZoneText(TextStyle textStyle, Set<ZoneId> preferredZones) {
        return add(new Parts.ZoneText(Objects.requireNonNull(textStyle, "textStyle"), true, preferredZones));
    }

    public DateTimeFormatterBuilder appendChronologyId() {
        return add(new Parts.ChronologyName());
    }

    public DateTimeFormatterBuilder appendChronologyText(TextStyle textStyle) {
        Objects.requireNonNull(textStyle, "textStyle");
        return add(new Parts.ChronologyName());
    }

    public DateTimeFormatterBuilder appendLocalized(FormatStyle dateStyle, FormatStyle timeStyle) {
        if (dateStyle == null && timeStyle == null) throw new IllegalArgumentException("Either the date or time style must be non-null");
        return add(new Parts.Localized(dateStyle, timeStyle));
    }

    public DateTimeFormatterBuilder appendLiteral(char literal) {
        return add(new Parts.Literal(String.valueOf(literal)));
    }

    public DateTimeFormatterBuilder appendLiteral(String literal) {
        Objects.requireNonNull(literal, "literal");
        return literal.isEmpty() ? this : add(new Parts.Literal(literal));
    }

    public DateTimeFormatterBuilder appendDayPeriodText(TextStyle style) {
        Objects.requireNonNull(style, "style");
        return add(new Parts.DayPart(style.asNormal()));
    }

    public DateTimeFormatterBuilder append(DateTimeFormatter formatter) {
        Objects.requireNonNull(formatter, "formatter");
        return add(formatter.parts(false));
    }

    public DateTimeFormatterBuilder appendOptional(DateTimeFormatter formatter) {
        Objects.requireNonNull(formatter, "formatter");
        return add(formatter.parts(true));
    }

    public DateTimeFormatterBuilder appendPattern(String pattern) {
        Objects.requireNonNull(pattern, "pattern");
        for (int pos = 0; pos < pattern.length(); pos++) {
            char c = pattern.charAt(pos);
            if (letter(c)) {
                int count = run(pattern, pos);
                pos += count;
                if (c == 'p') {
                    int pad = count;
                    if (pos >= pattern.length() || !letter(pattern.charAt(pos))) throw new IllegalArgumentException("Pad letter 'p' must be followed by valid pad pattern: " + pattern);
                    c = pattern.charAt(pos);
                    count = run(pattern, pos);
                    pos += count;
                    padNext(pad);
                }
                letters(c, count);
                pos--;
            } else if (c == '\'') {
                int start = ++pos;
                for (; pos < pattern.length(); pos++) {
                    if (pattern.charAt(pos) != '\'') continue;
                    if (pos + 1 >= pattern.length() || pattern.charAt(pos + 1) != '\'') break;
                    pos++;
                }
                if (pos >= pattern.length()) throw new IllegalArgumentException("Pattern ends with an incomplete string literal: " + pattern);
                String text = pattern.substring(start, pos);
                appendLiteral(text.isEmpty() ? "'" : text.replace("''", "'"));
            } else if (c == '[') {
                optionalStart();
            } else if (c == ']') {
                if (levels.size() == 1) throw new IllegalArgumentException("Pattern invalid as it contains ] without previous [");
                optionalEnd();
            } else if (c == '{' || c == '}' || c == '#') {
                throw new IllegalArgumentException("Pattern includes reserved character: '" + c + "'");
            } else {
                appendLiteral(c);
            }
        }
        return this;
    }

    private static boolean letter(char c) {
        return c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z';
    }

    private static int run(String pattern, int start) {
        int end = start + 1;
        while (end < pattern.length() && pattern.charAt(end) == pattern.charAt(start)) end++;
        return end - start;
    }

    private static TemporalField field(char letter) {
        switch (letter) {
            case 'G': return ERA;
            case 'y': return YEAR_OF_ERA;
            case 'u': return YEAR;
            case 'Q':
            case 'q': return IsoFields.QUARTER_OF_YEAR;
            case 'M':
            case 'L': return MONTH_OF_YEAR;
            case 'D': return DAY_OF_YEAR;
            case 'd': return DAY_OF_MONTH;
            case 'F': return ALIGNED_DAY_OF_WEEK_IN_MONTH;
            case 'E':
            case 'c':
            case 'e': return DAY_OF_WEEK;
            case 'a': return AMPM_OF_DAY;
            case 'H': return HOUR_OF_DAY;
            case 'k': return CLOCK_HOUR_OF_DAY;
            case 'K': return HOUR_OF_AMPM;
            case 'h': return CLOCK_HOUR_OF_AMPM;
            case 'm': return MINUTE_OF_HOUR;
            case 's': return SECOND_OF_MINUTE;
            case 'S':
            case 'n': return NANO_OF_SECOND;
            case 'A': return MILLI_OF_DAY;
            case 'N': return NANO_OF_DAY;
            case 'g': return JulianFields.MODIFIED_JULIAN_DAY;
            default: return null;
        }
    }

    private static void most(char letter, int count, int most) {
        if (count > most) throw new IllegalArgumentException("Too many pattern letters: " + letter);
    }

    /** The style of one, two or three letters is short. */
    private static TextStyle style(int count) {
        return count == 4 ? TextStyle.FULL : count == 5 ? TextStyle.NARROW : TextStyle.SHORT;
    }

    private void letters(char letter, int count) {
        TemporalField field = field(letter);
        switch (letter) {
            case 'u':
            case 'y':
                if (count == 2) appendValueReduced(field, 2, 2, Parts.BASE_DATE);
                else appendValue(field, count, 19, count < 4 ? SignStyle.NORMAL : SignStyle.EXCEEDS_PAD);
                break;
            case 'c':
            case 'L':
            case 'q':
            case 'M':
            case 'Q':
            case 'E':
            case 'e':
                if (letter == 'c' && count == 2) throw new IllegalArgumentException("Invalid pattern \"cc\"");
                most(letter, count, 5);
                if (count > 2 || letter == 'E') {
                    TextStyle style = style(count);
                    appendText(field, letter == 'c' || letter == 'L' || letter == 'q' ? style.asStandalone() : style);
                } else if (letter == 'c' || letter == 'e') {
                    addValue(new Parts.Week(letter, count, count, count, 0));
                } else if (count == 1) {
                    appendValue(field);
                } else {
                    appendValue(field, 2);
                }
                break;
            case 'a':
                most(letter, count, 1);
                appendText(field, TextStyle.SHORT);
                break;
            case 'G':
                most(letter, count, 5);
                appendText(field, style(count));
                break;
            case 'S':
                appendFraction(field, count, count, false);
                break;
            case 'F':
                most(letter, count, 1);
                appendValue(field);
                break;
            case 'd':
            case 'h':
            case 'H':
            case 'k':
            case 'K':
            case 'm':
            case 's':
                most(letter, count, 2);
                if (count == 1) appendValue(field);
                else appendValue(field, 2);
                break;
            case 'D':
                most(letter, count, 3);
                if (count == 1) appendValue(field);
                else appendValue(field, count, 3, SignStyle.NOT_NEGATIVE);
                break;
            case 'g':
                appendValue(field, count, 19, SignStyle.NORMAL);
                break;
            case 'A':
            case 'n':
            case 'N':
                appendValue(field, count, 19, SignStyle.NOT_NEGATIVE);
                break;
            case 'z':
                most(letter, count, 4);
                appendZoneText(style(count));
                break;
            case 'V':
                if (count != 2) throw new IllegalArgumentException("Pattern letter count must be 2: " + letter);
                appendZoneId();
                break;
            case 'v':
                if (count != 1 && count != 4) throw new IllegalArgumentException("Wrong number of pattern letters: " + letter);
                appendGenericZoneText(style(count));
                break;
            case 'Z':
                most(letter, count, 5);
                if (count < 4) appendOffset("+HHMM", "+0000");
                else if (count == 4) appendLocalizedOffset(TextStyle.FULL);
                else appendOffset("+HH:MM:ss", "Z");
                break;
            case 'O':
                if (count != 1 && count != 4) throw new IllegalArgumentException("Pattern letter count must be 1 or 4: " + letter);
                appendLocalizedOffset(style(count));
                break;
            case 'X':
            case 'x':
                most(letter, count, 5);
                appendOffset(Parts.Offset.PATTERNS[count == 1 ? 1 : count + 1], letter == 'X' ? "Z" : count == 1 ? "+00" : count % 2 == 0 ? "+0000" : "+00:00");
                break;
            case 'W':
                most(letter, count, 1);
                addValue(new Parts.Week(letter, count, count, count, 0));
                break;
            case 'w':
                most(letter, count, 2);
                addValue(new Parts.Week(letter, count, count, 2, 0));
                break;
            case 'Y':
                addValue(new Parts.Week(letter, count, count, count == 2 ? 2 : 19, 0));
                break;
            case 'B':
                if (count != 1 && count != 4 && count != 5) throw new IllegalArgumentException("Wrong number of pattern letters: " + letter);
                appendDayPeriodText(style(count));
                break;
            default:
                throw new IllegalArgumentException("Unknown pattern letter: " + letter);
        }
    }

    public DateTimeFormatterBuilder padNext(int padWidth) {
        return padNext(padWidth, ' ');
    }

    public DateTimeFormatterBuilder padNext(int padWidth, char padChar) {
        if (padWidth < 1) throw new IllegalArgumentException("The pad width must be at least one but was " + padWidth);
        Level level = level();
        level.padWidth = padWidth;
        level.padChar = padChar;
        level.value = -1;
        return this;
    }

    public DateTimeFormatterBuilder optionalStart() {
        level().value = -1;
        levels.add(new Level());
        return this;
    }

    public DateTimeFormatterBuilder optionalEnd() {
        if (levels.size() == 1) throw new IllegalStateException("Cannot call optionalEnd() as there was no previous call to optionalStart()");
        Level ended = levels.remove(levels.size() - 1);
        return ended.parts.isEmpty() ? this : add(new Parts.Composite(ended.parts, true));
    }

    public DateTimeFormatter toFormatter() {
        return toFormatter(Locale.getDefault(Locale.Category.FORMAT));
    }

    public DateTimeFormatter toFormatter(Locale locale) {
        return toFormatter(locale, ResolverStyle.SMART, null);
    }

    DateTimeFormatter toFormatter(ResolverStyle resolverStyle, Chronology chrono) {
        return toFormatter(Locale.getDefault(Locale.Category.FORMAT), resolverStyle, chrono);
    }

    private DateTimeFormatter toFormatter(Locale locale, ResolverStyle resolverStyle, Chronology chrono) {
        Objects.requireNonNull(locale, "locale");
        while (levels.size() > 1) optionalEnd();
        Parts.Composite parts = new Parts.Composite(level().parts, false);
        return new DateTimeFormatter(parts, locale, DecimalStyle.STANDARD, resolverStyle, null, chrono, null);
    }
}
