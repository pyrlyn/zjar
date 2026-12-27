package com.example;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalField;
import java.time.temporal.WeekFields;
import java.util.Locale;
import java.util.Random;

/** The weeks of a month and of a year, whatever day they start on and however short the first one may be. */
public class Main {
    static final Random RANDOM = new Random(0x7a6a6172L);

    interface Text {
        Object get();
    }

    static String text(Text text) {
        try {
            return String.valueOf(text.get());
        } catch (DateTimeException | ArithmeticException | IllegalArgumentException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    static TemporalField[] fields(WeekFields weeks) {
        return new TemporalField[] {weeks.dayOfWeek(), weeks.weekOfMonth(), weeks.weekOfYear(), weeks.weekOfWeekBasedYear(), weeks.weekBasedYear()};
    }

    static void all(WeekFields weeks) {
        System.out.println(weeks + " " + weeks.getFirstDayOfWeek() + " " + weeks.getMinimalDaysInFirstWeek() + " " + weeks.hashCode() + " " + weeks.equals(WeekFields.ISO));
        for (TemporalField field : fields(weeks)) System.out.println(field + " " + field.getBaseUnit() + " " + field.getRangeUnit() + " " + field.range() + " " + field.isDateBased() + field.isTimeBased() + " " + field.getDisplayName(Locale.UK));
        for (int i = 0; i < 12; i++) {
            LocalDate date = i < 6 ? LocalDate.of(2000 + RANDOM.nextInt(30), i % 2 == 0 ? 1 : 12, i % 2 == 0 ? 1 + RANDOM.nextInt(7) : 25 + RANDOM.nextInt(7)) : LocalDate.ofEpochDay(RANDOM.nextInt(60_000) - 20_000);
            StringBuilder line = new StringBuilder().append(date);
            for (TemporalField field : fields(weeks)) {
                int to = 1 + RANDOM.nextInt(7);
                line.append(' ').append(date.get(field)).append(' ').append(date.range(field)).append(' ').append(text(() -> date.with(field, to))).append(' ').append(text(() -> date.with(field, 53)));
            }
            System.out.println(line);
        }
    }

    static void parsed(WeekFields weeks) {
        for (ResolverStyle style : ResolverStyle.values()) {
            DateTimeFormatter based = new DateTimeFormatterBuilder().appendValue(weeks.weekBasedYear(), 4).appendLiteral('-').appendValue(weeks.weekOfWeekBasedYear()).appendLiteral('-').appendValue(weeks.dayOfWeek()).toFormatter(Locale.ROOT).withResolverStyle(style);
            DateTimeFormatter year = new DateTimeFormatterBuilder().appendValue(ChronoField.YEAR, 4).appendLiteral('-').appendValue(weeks.weekOfYear()).appendLiteral('-').appendValue(weeks.dayOfWeek()).toFormatter(Locale.ROOT).withResolverStyle(style);
            DateTimeFormatter month = new DateTimeFormatterBuilder().appendValue(ChronoField.YEAR, 4).appendLiteral('-').appendValue(ChronoField.MONTH_OF_YEAR).appendLiteral('-').appendValue(weeks.weekOfMonth()).appendLiteral('-').appendValue(ChronoField.DAY_OF_WEEK).toFormatter(Locale.ROOT).withResolverStyle(style);
            StringBuilder line = new StringBuilder().append(style);
            for (int i = 0; i < 6; i++) {
                String text = (2000 + RANDOM.nextInt(40)) + "-" + (RANDOM.nextInt(4) == 0 ? 50 + RANDOM.nextInt(8) : RANDOM.nextInt(10)) + "-" + RANDOM.nextInt(9);
                String days = (2000 + RANDOM.nextInt(40)) + "-" + RANDOM.nextInt(14) + "-" + RANDOM.nextInt(8) + "-" + (1 + RANDOM.nextInt(7));
                line.append(' ').append(text(() -> LocalDate.parse(text, based))).append(' ').append(text(() -> LocalDate.parse(text, year))).append(' ').append(text(() -> LocalDate.parse(days, month)));
            }
            System.out.println(line);
        }
    }

    static void iso() {
        TemporalField[] fields = {IsoFields.DAY_OF_QUARTER, IsoFields.QUARTER_OF_YEAR, IsoFields.WEEK_OF_WEEK_BASED_YEAR, IsoFields.WEEK_BASED_YEAR};
        for (int i = 0; i < 40; i++) {
            LocalDate date = LocalDate.ofEpochDay(RANDOM.nextInt(60_000) - 20_000);
            LocalDate other = LocalDate.ofEpochDay(RANDOM.nextInt(60_000) - 20_000);
            StringBuilder line = new StringBuilder().append(date);
            for (TemporalField field : fields) {
                int to = RANDOM.nextInt(60);
                line.append(' ').append(date.get(field)).append(' ').append(date.range(field)).append(' ').append(text(() -> date.with(field, to)));
            }
            System.out.println(line.append(' ').append(date.plus(i, IsoFields.WEEK_BASED_YEARS)).append(' ').append(date.plus(-i, IsoFields.QUARTER_YEARS)).append(' ').append(IsoFields.WEEK_BASED_YEARS.between(date, other)).append(' ').append(IsoFields.QUARTER_YEARS.between(date, other)));
        }
        for (ResolverStyle style : ResolverStyle.values()) {
            DateTimeFormatter quarter = DateTimeFormatter.ofPattern("uuuu-q-").withResolverStyle(style);
            DateTimeFormatter days = new DateTimeFormatterBuilder().append(quarter).appendValue(IsoFields.DAY_OF_QUARTER).toFormatter(Locale.ROOT).withResolverStyle(style);
            DateTimeFormatter week = DateTimeFormatter.ISO_WEEK_DATE.withResolverStyle(style);
            for (String text : new String[] {"2023-1-91", "2024-1-91", "2023-2-0", "2023-4-93", "2023-5-1", "2023-3-1"}) System.out.println(style + " " + text + " " + text(() -> LocalDate.parse(text, days)));
            for (String text : new String[] {"2020-W53-7", "2021-W53-1", "2021-W01-1", "2021-W00-1", "2021-W99-1", "2021-W10-8", "2009-W01-1+01:00"}) System.out.println(style + " " + text + " " + text(() -> LocalDate.parse(text, week)));
        }
    }

    public static void main(String[] args) {
        for (int i = 0; i < 7; i++) {
            for (int days = 1; days <= 7; days++) {
                WeekFields weeks = WeekFields.of(DayOfWeek.MONDAY.plus(i), days);
                all(weeks);
                parsed(weeks);
            }
        }
        iso();
        for (Locale locale : new Locale[] {Locale.ROOT, Locale.ENGLISH, Locale.US, Locale.UK}) System.out.println(locale + " " + WeekFields.of(locale) + " " + (WeekFields.of(locale) == WeekFields.of(locale)));
        System.out.println(WeekFields.SUNDAY_START + " " + WeekFields.ISO + " " + (WeekFields.of(DayOfWeek.MONDAY, 4) == WeekFields.ISO));
        System.out.println(text(() -> WeekFields.of(DayOfWeek.MONDAY, 0)) + " " + text(() -> WeekFields.of(DayOfWeek.MONDAY, 8)));
        TemporalField week = WeekFields.ISO.weekOfYear();
        System.out.println(text(() -> LocalTime.NOON.get(week)) + " " + text(() -> YearMonth.of(2020, 5).get(week)) + " " + text(() -> LocalTime.NOON.range(week)) + " " + text(() -> LocalDateTime.of(2020, 5, 6, 7, 8).with(week, 9)) + " " + text(() -> LocalDate.EPOCH.with(week, 99)) + " " + week.isSupportedBy(LocalTime.NOON) + week.isSupportedBy(LocalDate.EPOCH));
        System.out.println(text(() -> LocalTime.NOON.get(IsoFields.QUARTER_OF_YEAR)) + " " + text(() -> YearMonth.of(2020, 5).get(IsoFields.QUARTER_OF_YEAR)) + " " + text(() -> LocalTime.NOON.with(IsoFields.WEEK_BASED_YEAR, 5)) + " " + text(() -> LocalTime.NOON.plus(5, IsoFields.QUARTER_YEARS)));
    }
}
