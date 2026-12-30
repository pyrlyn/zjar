package com.example;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DecimalStyle;
import java.time.format.FormatStyle;
import java.time.format.ResolverStyle;
import java.time.format.SignStyle;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAccessor;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** What the letters, the styles and the parts of a formatter write. */
public class Main {
    static final Locale[] LOCALES = {Locale.ROOT, Locale.ENGLISH, Locale.US, Locale.UK};
    static final TemporalAccessor[] TIMES = {
        ZonedDateTime.of(2024, 2, 29, 0, 0, 0, 0, ZoneOffset.UTC), ZonedDateTime.of(1999, 12, 31, 23, 59, 59, 999_999_999, ZoneId.of("Europe/Paris")), ZonedDateTime.of(2023, 7, 4, 12, 0, 5, 120_000_000, ZoneId.of("America/New_York")),
        OffsetDateTime.of(-44, 3, 15, 9, 7, 0, 5, ZoneOffset.ofHoursMinutesSeconds(-1, -2, -3)), ZonedDateTime.of(12345, 9, 1, 18, 30, 0, 0, ZoneId.of("Asia/Kolkata")), LocalDateTime.of(2016, 10, 30, 2, 30),
        LocalDate.of(2020, 5, 17), LocalTime.of(21, 5, 7, 1000), Instant.ofEpochSecond(1_700_000_000L, 5), YearMonth.of(2021, 11), Year.of(5), MonthDay.of(6, 1), DayOfWeek.FRIDAY, Month.APRIL, OffsetTime.of(6, 0, 0, 0, ZoneOffset.ofHours(9)),
    };

    interface Text {
        Object get();
    }

    static void show(String name, Text text) {
        String result;
        try {
            result = String.valueOf(text.get());
        } catch (DateTimeException | IllegalArgumentException | IllegalStateException | NullPointerException e) {
            result = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        System.out.println(name + " -> " + result);
    }

    static void letters() {
        for (char c = 'A'; c <= 'z'; c++) {
            if (c > 'Z' && c < 'a') continue;
            for (int count = 1; count < 7; count++) {
                String pattern = String.valueOf(c).repeat(count);
                show(pattern, () -> DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
                DateTimeFormatter formatter;
                try {
                    formatter = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                for (Locale locale : LOCALES) {
                    StringBuilder line = new StringBuilder(pattern).append(' ').append(locale);
                    for (TemporalAccessor time : TIMES) {
                        try {
                            line.append('|').append(formatter.withLocale(locale).format(time));
                        } catch (DateTimeException e) {
                            line.append("|!");
                            if (locale == Locale.ROOT && count == 1) System.out.println(pattern + " " + e.getMessage());
                        }
                    }
                    System.out.println(line);
                }
            }
        }
        for (String pattern : new String[] {"", "'", "''", "'a''b'", "yyyy'", "[", "]", "[yyyy", "[yyyy]]", "{", "}", "#", "p", "pp", "ppH", "ppp", "pp-", "pppHpps", "yyyy-MM-dd'T'HH:mm", "~!@$%^&*()", "b", "R", "ppppppppppy", "yyyyyyyyyyyyyyyyyyyy", "SSSSSSSSSS", "'x", "H'h'm'm'", "HHmmss", "yyyyMMddHH", "yMMdd", "ddMMyy", "[[H]m]s"}) show(pattern, () -> DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
    }

    static void styles() {
        FormatStyle[] styles = {null, FormatStyle.FULL, FormatStyle.LONG, FormatStyle.MEDIUM, FormatStyle.SHORT};
        for (FormatStyle date : styles) {
            for (FormatStyle time : styles) {
                if (date == null && time == null) continue;
                DateTimeFormatter formatter = new DateTimeFormatterBuilder().appendLocalized(date, time).toFormatter(Locale.UK);
                System.out.println(formatter);
                for (Locale locale : LOCALES) {
                    System.out.println(DateTimeFormatterBuilder.getLocalizedDateTimePattern(date, time, IsoChronology.INSTANCE, locale) + "|" + formatter.localizedBy(locale).format(TIMES[1]) + "|" + formatter.withLocale(locale).format(TIMES[2]));
                    show("local", () -> formatter.withLocale(locale).format(TIMES[5]));
                }
            }
        }
        show("none", () -> DateTimeFormatterBuilder.getLocalizedDateTimePattern(null, null, IsoChronology.INSTANCE, Locale.US));
        show("none", () -> new DateTimeFormatterBuilder().appendLocalized(null, null));
        show("date", () -> DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.US).format(TIMES[6]));
        show("time", () -> DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.UK).format(TIMES[7]));
        show("both", () -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT, FormatStyle.MEDIUM).withLocale(Locale.US).format(TIMES[5]));
        show("both", () -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(Locale.US).format(TIMES[5]));
    }

    static void names() {
        for (Locale locale : LOCALES) {
            for (TextStyle style : TextStyle.values()) {
                StringBuilder line = new StringBuilder().append(locale).append(' ').append(style);
                for (DayOfWeek day : DayOfWeek.values()) line.append(' ').append(day.getDisplayName(style, locale));
                for (Month month : Month.values()) line.append(' ').append(month.getDisplayName(style, locale));
                line.append(' ').append(java.time.chrono.IsoEra.BCE.getDisplayName(style, locale)).append(' ').append(IsoChronology.INSTANCE.getDisplayName(style, locale));
                for (String zone : new String[] {"Europe/Paris", "America/New_York", "Asia/Tokyo", "Etc/GMT+5", "UTC", "GMT+3", "Pacific/Honolulu", "Asia/Kolkata", "SystemV/PST8PDT", "CET"}) line.append(' ').append(ZoneId.of(zone).getDisplayName(style, locale));
                System.out.println(line.append(' ').append(ZoneOffset.ofHours(3).getDisplayName(style, locale)));
                DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder().appendText(ChronoField.AMPM_OF_DAY, style).appendLiteral('/').appendText(IsoFields.QUARTER_OF_YEAR, style).appendLiteral('/').appendText(ChronoField.ERA, style).appendLiteral('/').appendDayPeriodText(style).appendLiteral('/').appendText(ChronoField.HOUR_OF_DAY, style);
                System.out.println(builder.toFormatter(locale).format(TIMES[1]) + " " + builder.toFormatter(locale).format(TIMES[3]) + " " + builder.toFormatter(locale));
            }
            StringBuilder line = new StringBuilder().append(locale);
            for (ChronoField field : ChronoField.values()) line.append(' ').append(field.getDisplayName(locale));
            System.out.println(line.append(' ').append(IsoFields.WEEK_OF_WEEK_BASED_YEAR.getDisplayName(locale)).append(' ').append(IsoFields.QUARTER_OF_YEAR.getDisplayName(locale)));
        }
    }

    static void parts() {
        SignStyle[] signs = SignStyle.values();
        long[] values = {0, 5, -5, 99, 100, -100, 12345, -12345, 999_999_999, -999_999_999};
        for (SignStyle sign : signs) {
            for (int min = 1; min < 6; min += 2) {
                for (int max = min; max < 12; max += 4) {
                    DateTimeFormatter formatter = new DateTimeFormatterBuilder().appendValue(ChronoField.YEAR, min, max, sign).toFormatter();
                    StringBuilder line = new StringBuilder(formatter.toString());
                    for (long value : values) {
                        try {
                            line.append(' ').append(formatter.format(Year.of((int) value)));
                        } catch (DateTimeException e) {
                            line.append(' ').append(e.getMessage());
                        }
                    }
                    System.out.println(line);
                }
            }
        }
        for (int width = 1; width < 5; width++) {
            DateTimeFormatter by = new DateTimeFormatterBuilder().appendValueReduced(ChronoField.YEAR, width, width + 1, 1980).toFormatter();
            StringBuilder line = new StringBuilder(by.toString());
            for (int year : new int[] {1979, 1980, 1989, 1990, 2079, 2080, 5, -5, -1234, 12345}) line.append(' ').append(by.format(Year.of(year)));
            System.out.println(line);
        }
        for (ChronoField field : new ChronoField[] {ChronoField.NANO_OF_SECOND, ChronoField.MILLI_OF_SECOND, ChronoField.SECOND_OF_MINUTE, ChronoField.MINUTE_OF_HOUR, ChronoField.HOUR_OF_DAY, ChronoField.NANO_OF_DAY, ChronoField.DAY_OF_WEEK, ChronoField.MONTH_OF_YEAR, ChronoField.EPOCH_DAY}) {
            for (int min = 0; min < 10; min += 3) {
                for (int max = Math.max(min, 1); max < 10; max += 4) {
                    DateTimeFormatter formatter = new DateTimeFormatterBuilder().appendFraction(field, min, max, min % 2 == 0).toFormatter();
                    System.out.println(formatter + " " + formatter.format(TIMES[1]) + " " + formatter.format(TIMES[2]) + " " + formatter.format(TIMES[0]));
                }
            }
        }
        DateTimeFormatter padded = new DateTimeFormatterBuilder().padNext(6).appendValue(ChronoField.YEAR).padNext(4, '*').appendText(ChronoField.DAY_OF_WEEK, TextStyle.SHORT).appendLiteral("it's").padNext(3, '-').appendLiteral('x').toFormatter(Locale.UK);
        show("" + padded, () -> padded.format(TIMES[0]));
        show("" + padded, () -> new DateTimeFormatterBuilder().padNext(3).appendValue(ChronoField.YEAR).toFormatter().format(TIMES[0]));
        show("map", () -> new DateTimeFormatterBuilder().appendText(ChronoField.MONTH_OF_YEAR, Map.of(2L, "two")).appendText(ChronoField.DAY_OF_MONTH).toFormatter().format(TIMES[0]));
        show("map", () -> new DateTimeFormatterBuilder().appendText(ChronoField.MONTH_OF_YEAR, Map.of(2L, "two")).toFormatter().format(TIMES[1]));
        show("optional", () -> new DateTimeFormatterBuilder().appendPattern("[yyyy][ HH[:mm[ VV]]]").toFormatter().format(TIMES[6]) + "|" + DateTimeFormatter.ofPattern("[yyyy][ HH[:mm[ VV]]]").format(TIMES[7]));
        DecimalStyle style = DecimalStyle.STANDARD.withZeroDigit('\u0660').withNegativeSign('~').withPositiveSign('#').withDecimalSeparator(',');
        System.out.println(style + " " + style.hashCode() + " " + DecimalStyle.of(Locale.UK) + " " + style.equals(DecimalStyle.STANDARD) + " " + DecimalStyle.STANDARD.hashCode());
        DateTimeFormatter digits = new DateTimeFormatterBuilder().appendPattern("yyyyy-u-MM-dd HH:mm:ss").appendFraction(ChronoField.NANO_OF_SECOND, 2, 5, true).appendOffsetId().toFormatter().withDecimalStyle(style);
        show("digits", () -> digits.format(TIMES[3]) + " " + digits.format(TIMES[4]));
        DateTimeFormatter iso = DateTimeFormatter.ISO_DATE_TIME;
        System.out.println(iso + " " + iso.getLocale().getLanguage().length() + " " + iso.getChronology() + " " + iso.getResolverStyle() + " " + iso.getResolverFields() + " " + iso.getZone());
        System.out.println(iso.withResolverStyle(ResolverStyle.LENIENT).withResolverFields(ChronoField.YEAR).getResolverFields() + " " + iso.withResolverFields((Set<java.time.temporal.TemporalField>) null).getResolverFields());
        DateTimeFormatter zoned = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm VV").withZone(ZoneId.of("Asia/Tokyo"));
        for (TemporalAccessor time : TIMES) show("zone", () -> zoned.format(time));
        for (TemporalAccessor time : TIMES) show("offset", () -> zoned.withZone(ZoneOffset.ofHours(9)).format(time));
        for (TemporalAccessor time : TIMES) show("calendar", () -> DateTimeFormatter.ofPattern("[y][ M]").withChronology(IsoChronology.INSTANCE).format(time));
        for (int digit = -1; digit < 10; digit += 2) System.out.println(new DateTimeFormatterBuilder().appendInstant(digit).toFormatter().format(TIMES[8]) + " " + new DateTimeFormatterBuilder().appendInstant(digit).toFormatter().format(Instant.MIN));
        show("id", () -> new DateTimeFormatterBuilder().appendChronologyId().appendChronologyText(TextStyle.FULL).toFormatter().format(TIMES[0]));
        show("id", () -> new DateTimeFormatterBuilder().appendChronologyId().toFormatter().format(TIMES[7]));
        show("to", () -> {
            StringBuffer buffer = new StringBuffer("at ");
            iso.formatTo(TIMES[0], buffer);
            return buffer;
        });
        System.out.println(LocalDate.of(2020, 1, 2).format(DateTimeFormatter.BASIC_ISO_DATE) + " " + DateTimeFormatter.RFC_1123_DATE_TIME.format(TIMES[1]) + " " + DateTimeFormatter.ISO_WEEK_DATE.format(TIMES[4]) + " " + DateTimeFormatter.ISO_ORDINAL_DATE.format(TIMES[3]));
    }

    static void refused() {
        DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder();
        show("width", () -> builder.appendValue(ChronoField.YEAR, 0));
        show("width", () -> builder.appendValue(ChronoField.YEAR, 0, 5, SignStyle.NORMAL));
        show("width", () -> builder.appendValue(ChronoField.YEAR, 5, 20, SignStyle.NORMAL));
        show("width", () -> builder.appendValue(ChronoField.YEAR, 5, 4, SignStyle.NORMAL));
        show("sign", () -> builder.appendValue(ChronoField.YEAR, 5, 4, null));
        show("reduced", () -> builder.appendValueReduced(ChronoField.YEAR, 11, 11, 0));
        show("reduced", () -> builder.appendValueReduced(ChronoField.YEAR, 2, 11, 0));
        show("reduced", () -> builder.appendValueReduced(ChronoField.YEAR, 3, 2, 0));
        show("reduced", () -> builder.appendValueReduced(ChronoField.HOUR_OF_DAY, 2, 2, 30));
        show("reduced", () -> builder.appendValueReduced(ChronoField.YEAR, 10, 10, 30));
        show("fraction", () -> builder.appendFraction(ChronoField.DAY_OF_MONTH, 1, 2, true));
        show("fraction", () -> builder.appendFraction(ChronoField.NANO_OF_SECOND, -1, 2, true));
        show("fraction", () -> builder.appendFraction(ChronoField.NANO_OF_SECOND, 0, 0, true));
        show("fraction", () -> builder.appendFraction(ChronoField.NANO_OF_SECOND, 4, 3, true));
        show("instant", () -> builder.appendInstant(10));
        show("offset", () -> builder.appendOffset("+hh", "Z"));
        show("offset", () -> builder.appendLocalizedOffset(TextStyle.NARROW));
        show("pad", () -> builder.padNext(0));
        show("end", () -> builder.optionalEnd());
        show("null", () -> builder.appendValue(null));
        show("null", () -> builder.appendPattern(null));
        show("null", () -> DateTimeFormatter.ISO_DATE.format(null));
        show("null", () -> DateTimeFormatter.ISO_DATE.parse(null));
        show("time", () -> DateTimeFormatter.ISO_DATE.format(TIMES[7]));
        show("zone", () -> DateTimeFormatter.ISO_ZONED_DATE_TIME.format(TIMES[5]));
        show("zone", () -> DateTimeFormatter.ofPattern("VV").format(TIMES[8]));
    }

    public static void main(String[] args) {
        letters();
        styles();
        names();
        parts();
        refused();
    }
}
