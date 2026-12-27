package java.time.format;

import static java.time.temporal.ChronoField.*;

import java.io.IOException;
import java.text.FieldPosition;
import java.text.Format;
import java.text.ParseException;
import java.text.ParsePosition;
import java.time.DateTimeException;
import java.time.Period;
import java.time.ZoneId;
import java.time.chrono.Chronology;
import java.time.chrono.IsoChronology;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQuery;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class DateTimeFormatter {
    public static final DateTimeFormatter ISO_LOCAL_DATE = iso(new DateTimeFormatterBuilder().appendValue(YEAR, 4, 10, SignStyle.EXCEEDS_PAD).appendLiteral('-').appendValue(MONTH_OF_YEAR, 2).appendLiteral('-').appendValue(DAY_OF_MONTH, 2));
    public static final DateTimeFormatter ISO_OFFSET_DATE = iso(new DateTimeFormatterBuilder().parseCaseInsensitive().append(ISO_LOCAL_DATE).appendOffsetId());
    public static final DateTimeFormatter ISO_DATE = iso(new DateTimeFormatterBuilder().parseCaseInsensitive().append(ISO_LOCAL_DATE).optionalStart().appendOffsetId());
    public static final DateTimeFormatter ISO_LOCAL_TIME = strict(new DateTimeFormatterBuilder().appendValue(HOUR_OF_DAY, 2).appendLiteral(':').appendValue(MINUTE_OF_HOUR, 2).optionalStart().appendLiteral(':').appendValue(SECOND_OF_MINUTE, 2).optionalStart().appendFraction(NANO_OF_SECOND, 0, 9, true));
    public static final DateTimeFormatter ISO_OFFSET_TIME = strict(new DateTimeFormatterBuilder().parseCaseInsensitive().append(ISO_LOCAL_TIME).appendOffsetId());
    public static final DateTimeFormatter ISO_TIME = strict(new DateTimeFormatterBuilder().parseCaseInsensitive().append(ISO_LOCAL_TIME).optionalStart().appendOffsetId());
    public static final DateTimeFormatter ISO_LOCAL_DATE_TIME = iso(new DateTimeFormatterBuilder().parseCaseInsensitive().append(ISO_LOCAL_DATE).appendLiteral('T').append(ISO_LOCAL_TIME));
    public static final DateTimeFormatter ISO_OFFSET_DATE_TIME = iso(new DateTimeFormatterBuilder().parseCaseInsensitive().append(ISO_LOCAL_DATE_TIME).parseLenient().appendOffsetId().parseStrict());
    public static final DateTimeFormatter ISO_ZONED_DATE_TIME = iso(new DateTimeFormatterBuilder().append(ISO_OFFSET_DATE_TIME).optionalStart().appendLiteral('[').parseCaseSensitive().appendZoneRegionId().appendLiteral(']'));
    public static final DateTimeFormatter ISO_DATE_TIME = iso(new DateTimeFormatterBuilder().append(ISO_LOCAL_DATE_TIME).optionalStart().appendOffsetId().optionalStart().appendLiteral('[').parseCaseSensitive().appendZoneRegionId().appendLiteral(']'));
    public static final DateTimeFormatter ISO_ORDINAL_DATE = iso(new DateTimeFormatterBuilder().parseCaseInsensitive().appendValue(YEAR, 4, 10, SignStyle.EXCEEDS_PAD).appendLiteral('-').appendValue(DAY_OF_YEAR, 3).optionalStart().appendOffsetId());
    public static final DateTimeFormatter ISO_WEEK_DATE = iso(new DateTimeFormatterBuilder().parseCaseInsensitive().appendValue(IsoFields.WEEK_BASED_YEAR, 4, 10, SignStyle.EXCEEDS_PAD).appendLiteral("-W").appendValue(IsoFields.WEEK_OF_WEEK_BASED_YEAR, 2).appendLiteral('-').appendValue(DAY_OF_WEEK, 1).optionalStart().appendOffsetId());
    public static final DateTimeFormatter ISO_INSTANT = strict(new DateTimeFormatterBuilder().parseCaseInsensitive().appendInstant());
    public static final DateTimeFormatter BASIC_ISO_DATE = iso(new DateTimeFormatterBuilder().parseCaseInsensitive().appendValue(YEAR, 4).appendValue(MONTH_OF_YEAR, 2).appendValue(DAY_OF_MONTH, 2).optionalStart().parseLenient().appendOffset("+HHMMss", "Z").parseStrict());
    public static final DateTimeFormatter RFC_1123_DATE_TIME = mail();

    private static final TemporalQuery<Period> PARSED_EXCESS_DAYS = temporal -> temporal instanceof Parsed ? ((Parsed) temporal).excessDays : Period.ZERO;
    private static final TemporalQuery<Boolean> PARSED_LEAP_SECOND = temporal -> temporal instanceof Parsed ? ((Parsed) temporal).leapSecond : Boolean.FALSE;

    private static DateTimeFormatter iso(DateTimeFormatterBuilder builder) {
        return builder.toFormatter(ResolverStyle.STRICT, IsoChronology.INSTANCE);
    }

    private static DateTimeFormatter strict(DateTimeFormatterBuilder builder) {
        return builder.toFormatter(ResolverStyle.STRICT, null);
    }

    /** Always in English. */
    private static DateTimeFormatter mail() {
        Map<Long, String> days = Map.of(1L, "Mon", 2L, "Tue", 3L, "Wed", 4L, "Thu", 5L, "Fri", 6L, "Sat", 7L, "Sun");
        Map<Long, String> months = Map.ofEntries(Map.entry(1L, "Jan"), Map.entry(2L, "Feb"), Map.entry(3L, "Mar"), Map.entry(4L, "Apr"), Map.entry(5L, "May"), Map.entry(6L, "Jun"), Map.entry(7L, "Jul"), Map.entry(8L, "Aug"), Map.entry(9L, "Sep"), Map.entry(10L, "Oct"), Map.entry(11L, "Nov"), Map.entry(12L, "Dec"));
        return new DateTimeFormatterBuilder().parseCaseInsensitive().parseLenient()
                .optionalStart().appendText(DAY_OF_WEEK, days).appendLiteral(", ").optionalEnd()
                .appendValue(DAY_OF_MONTH, 1, 2, SignStyle.NOT_NEGATIVE).appendLiteral(' ').appendText(MONTH_OF_YEAR, months).appendLiteral(' ').appendValue(YEAR, 4).appendLiteral(' ')
                .appendValue(HOUR_OF_DAY, 2).appendLiteral(':').appendValue(MINUTE_OF_HOUR, 2).optionalStart().appendLiteral(':').appendValue(SECOND_OF_MINUTE, 2).optionalEnd()
                .appendLiteral(' ').appendOffset("+HHMM", "GMT").toFormatter(ResolverStyle.SMART, IsoChronology.INSTANCE);
    }

    private final Parts.Composite parts;
    private final Locale locale;
    private final DecimalStyle decimalStyle;
    private final ResolverStyle resolverStyle;
    private final Set<TemporalField> resolverFields;
    private final Chronology chrono;
    private final ZoneId zone;

    DateTimeFormatter(Parts.Composite parts, Locale locale, DecimalStyle decimalStyle, ResolverStyle resolverStyle, Set<TemporalField> resolverFields, Chronology chrono, ZoneId zone) {
        this.parts = parts;
        this.locale = locale;
        this.decimalStyle = decimalStyle;
        this.resolverStyle = resolverStyle;
        this.resolverFields = resolverFields;
        this.chrono = chrono;
        this.zone = zone;
    }

    public static DateTimeFormatter ofPattern(String pattern) {
        return new DateTimeFormatterBuilder().appendPattern(pattern).toFormatter();
    }

    public static DateTimeFormatter ofPattern(String pattern, Locale locale) {
        return new DateTimeFormatterBuilder().appendPattern(pattern).toFormatter(locale);
    }

    private static DateTimeFormatter localized(FormatStyle dateStyle, FormatStyle timeStyle) {
        return new DateTimeFormatterBuilder().appendLocalized(dateStyle, timeStyle).toFormatter(ResolverStyle.SMART, IsoChronology.INSTANCE);
    }

    public static DateTimeFormatter ofLocalizedDate(FormatStyle dateStyle) {
        return localized(Objects.requireNonNull(dateStyle, "dateStyle"), null);
    }

    public static DateTimeFormatter ofLocalizedTime(FormatStyle timeStyle) {
        return localized(null, Objects.requireNonNull(timeStyle, "timeStyle"));
    }

    public static DateTimeFormatter ofLocalizedDateTime(FormatStyle dateTimeStyle) {
        Objects.requireNonNull(dateTimeStyle, "dateTimeStyle");
        return localized(dateTimeStyle, dateTimeStyle);
    }

    public static DateTimeFormatter ofLocalizedDateTime(FormatStyle dateStyle, FormatStyle timeStyle) {
        Objects.requireNonNull(dateStyle, "dateStyle");
        Objects.requireNonNull(timeStyle, "timeStyle");
        return localized(dateStyle, timeStyle);
    }

    public static final TemporalQuery<Period> parsedExcessDays() {
        return PARSED_EXCESS_DAYS;
    }

    public static final TemporalQuery<Boolean> parsedLeapSecond() {
        return PARSED_LEAP_SECOND;
    }

    public Locale getLocale() {
        return locale;
    }

    public DateTimeFormatter withLocale(Locale locale) {
        return this.locale.equals(locale) ? this : new DateTimeFormatter(parts, locale, decimalStyle, resolverStyle, resolverFields, chrono, zone);
    }

    public DateTimeFormatter localizedBy(Locale locale) {
        return this.locale.equals(locale) ? this : new DateTimeFormatter(parts, locale, DecimalStyle.of(locale), resolverStyle, resolverFields, chrono, zone);
    }

    public DecimalStyle getDecimalStyle() {
        return decimalStyle;
    }

    public DateTimeFormatter withDecimalStyle(DecimalStyle decimalStyle) {
        return this.decimalStyle.equals(decimalStyle) ? this : new DateTimeFormatter(parts, locale, decimalStyle, resolverStyle, resolverFields, chrono, zone);
    }

    public Chronology getChronology() {
        return chrono;
    }

    public DateTimeFormatter withChronology(Chronology chrono) {
        return Objects.equals(this.chrono, chrono) ? this : new DateTimeFormatter(parts, locale, decimalStyle, resolverStyle, resolverFields, chrono, zone);
    }

    public ZoneId getZone() {
        return zone;
    }

    public DateTimeFormatter withZone(ZoneId zone) {
        return Objects.equals(this.zone, zone) ? this : new DateTimeFormatter(parts, locale, decimalStyle, resolverStyle, resolverFields, chrono, zone);
    }

    public ResolverStyle getResolverStyle() {
        return resolverStyle;
    }

    public DateTimeFormatter withResolverStyle(ResolverStyle resolverStyle) {
        Objects.requireNonNull(resolverStyle, "resolverStyle");
        return this.resolverStyle == resolverStyle ? this : new DateTimeFormatter(parts, locale, decimalStyle, resolverStyle, resolverFields, chrono, zone);
    }

    public Set<TemporalField> getResolverFields() {
        return resolverFields;
    }

    public DateTimeFormatter withResolverFields(TemporalField... resolverFields) {
        return withResolverFields(resolverFields == null ? null : (Set<TemporalField>) new HashSet<>(Arrays.asList(resolverFields)));
    }

    public DateTimeFormatter withResolverFields(Set<TemporalField> resolverFields) {
        if (Objects.equals(this.resolverFields, resolverFields)) return this;
        Set<TemporalField> own = resolverFields == null ? null : Collections.unmodifiableSet(new HashSet<>(resolverFields));
        return new DateTimeFormatter(parts, locale, decimalStyle, resolverStyle, own, chrono, zone);
    }

    public String format(TemporalAccessor temporal) {
        StringBuilder text = new StringBuilder(32);
        formatTo(temporal, text);
        return text.toString();
    }

    public void formatTo(TemporalAccessor temporal, Appendable appendable) {
        Objects.requireNonNull(temporal, "temporal");
        Objects.requireNonNull(appendable, "appendable");
        Printing to = new Printing(temporal, this);
        if (appendable instanceof StringBuilder) {
            parts.print(to, (StringBuilder) appendable);
            return;
        }
        StringBuilder text = new StringBuilder(32);
        parts.print(to, text);
        try {
            appendable.append(text);
        } catch (IOException e) {
            throw new DateTimeException(e.getMessage(), e);
        }
    }

    public TemporalAccessor parse(CharSequence text) {
        Objects.requireNonNull(text, "text");
        try {
            return resolved(text, null);
        } catch (DateTimeParseException e) {
            throw e;
        } catch (RuntimeException e) {
            throw failed(text, e);
        }
    }

    public TemporalAccessor parse(CharSequence text, ParsePosition position) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(position, "position");
        try {
            return resolved(text, position);
        } catch (DateTimeParseException | IndexOutOfBoundsException e) {
            throw e;
        } catch (RuntimeException e) {
            throw failed(text, e);
        }
    }

    public <T> T parse(CharSequence text, TemporalQuery<T> query) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(query, "query");
        try {
            return resolved(text, null).query(query);
        } catch (DateTimeParseException e) {
            throw e;
        } catch (RuntimeException e) {
            throw failed(text, e);
        }
    }

    public TemporalAccessor parseBest(CharSequence text, TemporalQuery<?>... queries) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(queries, "queries");
        if (queries.length < 2) throw new IllegalArgumentException("At least two queries must be specified");
        try {
            TemporalAccessor result = resolved(text, null);
            for (TemporalQuery<?> query : queries) {
                try {
                    return (TemporalAccessor) result.query(query);
                } catch (RuntimeException e) {
                    // The next one may have what it needs.
                }
            }
            throw new DateTimeException("Unable to convert parsed text using any of the specified queries");
        } catch (DateTimeParseException e) {
            throw e;
        } catch (RuntimeException e) {
            throw failed(text, e);
        }
    }

    public Format toFormat() {
        return new TextFormat(this, null);
    }

    public Format toFormat(TemporalQuery<?> parseQuery) {
        return new TextFormat(this, Objects.requireNonNull(parseQuery, "parseQuery"));
    }

    private static final class TextFormat extends Format {
        private static final long serialVersionUID = 1L;

        private final transient DateTimeFormatter formatter;
        private final transient TemporalQuery<?> query;

        TextFormat(DateTimeFormatter formatter, TemporalQuery<?> query) {
            this.formatter = formatter;
            this.query = query;
        }

        public StringBuffer format(Object obj, StringBuffer toAppendTo, FieldPosition pos) {
            Objects.requireNonNull(obj, "obj");
            Objects.requireNonNull(toAppendTo, "toAppendTo");
            Objects.requireNonNull(pos, "pos");
            if (!(obj instanceof TemporalAccessor)) throw new IllegalArgumentException("Format target must implement TemporalAccessor");
            pos.setBeginIndex(0);
            pos.setEndIndex(0);
            try {
                formatter.formatTo((TemporalAccessor) obj, toAppendTo);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(e.getMessage(), e);
            }
            return toAppendTo;
        }

        public Object parseObject(String text) throws ParseException {
            Objects.requireNonNull(text, "text");
            try {
                return query == null ? formatter.parse(text) : formatter.parse(text, query);
            } catch (DateTimeParseException e) {
                throw new ParseException(e.getMessage(), e.getErrorIndex());
            }
        }

        public Object parseObject(String text, ParsePosition pos) {
            Objects.requireNonNull(text, "text");
            try {
                TemporalAccessor parsed = formatter.parse(text, pos);
                return query == null ? parsed : parsed.query(query);
            } catch (RuntimeException e) {
                if (pos.getErrorIndex() < 0) pos.setErrorIndex(0);
                return null;
            }
        }
    }

    private static String shortened(CharSequence text) {
        return text.length() > 64 ? text.subSequence(0, 64).toString() + "..." : text.toString();
    }

    private static DateTimeParseException failed(CharSequence text, RuntimeException cause) {
        return new DateTimeParseException("Text '" + shortened(text) + "' could not be parsed: " + cause.getMessage(), text, 0, cause);
    }

    private TemporalAccessor resolved(CharSequence text, ParsePosition position) {
        ParsePosition pos = position != null ? position : new ParsePosition(0);
        Parsing from = read(text, pos);
        if (from == null || pos.getErrorIndex() >= 0 || position == null && pos.getIndex() < text.length()) {
            if (pos.getErrorIndex() >= 0) throw new DateTimeParseException("Text '" + shortened(text) + "' could not be parsed at index " + pos.getErrorIndex(), text, pos.getErrorIndex());
            throw new DateTimeParseException("Text '" + shortened(text) + "' could not be parsed, unparsed text found at index " + pos.getIndex(), text, pos.getIndex());
        }
        return from.resolved(resolverStyle, resolverFields);
    }

    public TemporalAccessor parseUnresolved(CharSequence text, ParsePosition position) {
        Parsing from = read(text, position);
        return from == null ? null : from.current();
    }

    /** Null if the text is not of this form. */
    private Parsing read(CharSequence text, ParsePosition position) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(position, "position");
        Parsing from = new Parsing(this);
        int pos = parts.parse(from, text, position.getIndex());
        if (pos < 0) {
            position.setErrorIndex(~pos);
            return null;
        }
        position.setIndex(pos);
        return from;
    }

    Parts.Composite parts(boolean optional) {
        return parts.with(optional);
    }

    public String toString() {
        String text = parts.toString();
        return text.startsWith("[") ? text : text.substring(1, text.length() - 1);
    }
}
