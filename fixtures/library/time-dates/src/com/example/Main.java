package com.example;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.chrono.ChronoLocalDate;
import java.time.chrono.ChronoPeriod;
import java.time.chrono.Chronology;
import java.time.chrono.IsoChronology;
import java.time.chrono.IsoEra;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.time.temporal.JulianFields;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalAdjuster;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.TemporalAmount;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalUnit;
import java.time.temporal.ValueRange;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Dates and times: their fields, the arithmetic with units, and the texts. */
public class Main {
    static final Random RANDOM = new Random(0x7a6a6172L);
    static final Temporal[] TIMES = {
        LocalDate.of(2024, 2, 29), LocalDate.MIN, LocalDate.MAX, LocalDate.of(-1, 12, 31), LocalTime.of(23, 59, 59, 999_999_999), LocalTime.MIDNIGHT, LocalTime.of(12, 5, 0, 1000),
        LocalDateTime.of(2023, 12, 31, 13, 14, 15, 161_718_192), LocalDateTime.MIN, LocalDateTime.MAX, Instant.EPOCH, Instant.MIN, Instant.MAX, Instant.ofEpochSecond(-1, 5), Year.of(1900), Year.of(-4), YearMonth.of(2100, 2), YearMonth.of(-999_999_999, 1),
        OffsetTime.of(1, 2, 3, 4, ZoneOffset.ofHours(-7)), OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.MAX), IsoChronology.INSTANCE.dateNow(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)),
    };
    static final List<TemporalField> FIELDS = new ArrayList<>();
    static final List<TemporalUnit> UNITS = new ArrayList<>();

    interface Text {
        Object get();
    }

    static String text(Text text) {
        try {
            return String.valueOf(text.get());
        } catch (DateTimeException | ArithmeticException | IllegalArgumentException | NullPointerException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    static void show(String name, Text text) {
        System.out.println(name + " -> " + text(text));
    }

    static void fields() {
        for (TemporalField field : FIELDS) {
            System.out.println(field + " " + field.getBaseUnit() + " " + field.getRangeUnit() + " " + field.range() + " " + field.isDateBased() + field.isTimeBased());
            for (Temporal time : TIMES) {
                if (!time.isSupported(field)) {
                    System.out.println("  " + time + " " + text(() -> time.getLong(field)) + "; " + text(() -> time.range(field)) + "; " + text(() -> time.with(field, 1)));
                    continue;
                }
                System.out.println("  " + time + " " + text(() -> time.getLong(field)) + " " + text(() -> time.get(field)) + " " + text(() -> time.range(field)) + " " + text(() -> time.with(field, 3)) + " " + text(() -> time.with(field, 53)) + " " + text(() -> time.with(field, -5_000_000)));
            }
        }
        for (Month month : Month.values()) System.out.println(month + " " + month.length(true) + month.minLength() + month.maxLength() + " " + month.firstDayOfYear(true) + " " + month.firstMonthOfQuarter() + " " + month.plus(-14) + " " + month.minus(27) + " " + month.getLong(IsoFields.DAY_OF_QUARTER.isSupportedBy(month) ? IsoFields.DAY_OF_QUARTER : ChronoField.MONTH_OF_YEAR));
        for (DayOfWeek day : DayOfWeek.values()) System.out.println(day + " " + day.plus(-15) + " " + day.minus(3) + " " + day.adjustInto(TIMES[0]) + " " + day.range(ChronoField.DAY_OF_WEEK));
        show("month", () -> Month.of(13));
        show("day", () -> DayOfWeek.of(0));
        show("month", () -> Month.JUNE.get(ChronoField.DAY_OF_WEEK));
        show("month", () -> Month.from(LocalTime.NOON));
        show("day", () -> DayOfWeek.from(TIMES[14]));
        show("era", () -> IsoEra.of(2));
    }

    static void units() {
        long[] amounts = {1, -1, 13, 1000, -100_000, 4_000_000_000L, Long.MIN_VALUE, Long.MAX_VALUE};
        for (TemporalUnit unit : UNITS) {
            System.out.println(unit + " " + unit.getDuration() + " " + unit.isDurationEstimated() + unit.isDateBased() + unit.isTimeBased());
            for (Temporal time : TIMES) {
                StringBuilder line = new StringBuilder("  ").append(time);
                if (!time.isSupported(unit)) {
                    System.out.println(line.append(' ').append(text(() -> time.plus(2, unit))).append("; ").append(text(() -> time.until(time, unit))));
                    continue;
                }
                for (long amount : amounts) line.append(' ').append(text(() -> time.plus(amount, unit)));
                line.append(' ').append(text(() -> time.minus(7, unit)));
                if (time instanceof LocalTime) line.append(' ').append(text(() -> ((LocalTime) time).truncatedTo(unit)));
                if (time instanceof LocalDateTime) line.append(' ').append(text(() -> ((LocalDateTime) time).truncatedTo(unit)));
                if (time instanceof Instant) line.append(' ').append(text(() -> ((Instant) time).truncatedTo(unit)));
                System.out.println(line);
            }
        }
        for (Temporal from : TIMES) {
            for (Temporal to : TIMES) {
                StringBuilder line = new StringBuilder().append(from).append(" until ").append(to);
                for (TemporalUnit unit : UNITS) {
                    if (from.isSupported(unit)) line.append(' ').append(text(() -> from.until(to, unit)));
                }
                System.out.println(line);
            }
        }
    }

    static LocalDate date() {
        return LocalDate.ofEpochDay(RANDOM.nextInt(400_000) - 200_000);
    }

    static LocalDateTime time() {
        return LocalDateTime.of(date(), LocalTime.ofNanoOfDay((RANDOM.nextLong() >>> 1) % 86_400_000_000_000L));
    }

    static void random() {
        for (int i = 0; i < 300; i++) {
            LocalDate a = date();
            LocalDate b = date();
            long n = RANDOM.nextInt(4000) - 2000;
            Period between = Period.between(a, b);
            System.out.println(a + " " + b + " " + between + " " + a.plus(between) + " " + b.minus(between) + " " + a.plusMonths(n) + " " + a.minusWeeks(n) + " " + a.plusYears(n) + " " + a.minusDays(n) + " " + a.getDayOfWeek() + " " + a.getDayOfYear() + " " + a.isLeapYear() + " " + a.lengthOfMonth() + " "
                + a.compareTo(b) + a.isBefore(b) + a.isAfter(b) + " " + a.hashCode() + " " + a.toEpochDay() + " " + a.getLong(JulianFields.MODIFIED_JULIAN_DAY) + " " + a.with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, 1 + i % 52) + " " + a.with(IsoFields.QUARTER_OF_YEAR, 1 + i % 4) + " " + a.with(IsoFields.WEEK_BASED_YEAR, 1900 + i) + " " + a.datesUntil(a.plusDays(i % 5 + 1), Period.ofDays(2)).count());
            LocalDateTime c = time();
            LocalDateTime d = time();
            Duration gap = Duration.between(c, d);
            System.out.println(c + " " + d + " " + gap + " " + c.plus(gap).equals(d) + " " + c.until(d, ChronoUnit.MONTHS) + " " + c.until(d, ChronoUnit.WEEKS) + " " + c.until(d, ChronoUnit.HALF_DAYS) + " " + c.plusHours(n).plusNanos(n * 7919) + " " + c.minusMinutes(n * 100).minusSeconds(n) + " " + c.compareTo(d) + " " + c.hashCode() + " "
                + c.toEpochSecond(ZoneOffset.ofHours(i % 18)) + " " + c.truncatedTo(ChronoUnit.HOURS) + " " + c.toLocalTime().plusSeconds(n * 60).minusHours(n) + " " + c.toLocalTime().toSecondOfDay() + " " + gap.multipliedBy(-3).dividedBy(7) + " " + gap.toMillis() + " " + gap.abs().compareTo(Duration.ofDays(n)) + " " + gap.dividedBy(Duration.ofSeconds(n | 1)) + " " + gap.truncatedTo(ChronoUnit.MINUTES) + " " + gap.hashCode());
            Instant at = c.toInstant(ZoneOffset.UTC);
            System.out.println(at + " " + at.toEpochMilli() + " " + at.plusMillis(n).minusNanos(n * 1_000_003) + " " + Instant.parse(at.toString()).equals(at) + " " + at.compareTo(d.toInstant(ZoneOffset.UTC)) + " " + at.hashCode() + " " + LocalDateTime.parse(c.toString()).equals(c) + " " + Duration.parse(gap.toString()).equals(gap) + " " + Period.parse(between.toString()).equals(between));
        }
        List<LocalDateTime> all = new ArrayList<>();
        for (int i = 0; i < 40; i++) all.add(time());
        Collections.sort(all, java.time.chrono.ChronoLocalDateTime.timeLineOrder());
        System.out.println(all);
        List<ChronoLocalDate> dates = new ArrayList<>();
        for (int i = 0; i < 20; i++) dates.add(date());
        dates.sort(ChronoLocalDate.timeLineOrder());
        System.out.println(dates);
    }

    static void adjusters() {
        TemporalAdjuster[] adjusters = {
            TemporalAdjusters.firstDayOfMonth(), TemporalAdjusters.lastDayOfMonth(), TemporalAdjusters.firstDayOfNextMonth(), TemporalAdjusters.firstDayOfYear(), TemporalAdjusters.lastDayOfYear(), TemporalAdjusters.firstDayOfNextYear(), TemporalAdjusters.firstInMonth(DayOfWeek.TUESDAY),
            TemporalAdjusters.lastInMonth(DayOfWeek.SUNDAY), TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.FRIDAY), TemporalAdjusters.dayOfWeekInMonth(-2, DayOfWeek.MONDAY), TemporalAdjusters.dayOfWeekInMonth(0, DayOfWeek.MONDAY), TemporalAdjusters.next(DayOfWeek.THURSDAY),
            TemporalAdjusters.nextOrSame(DayOfWeek.THURSDAY), TemporalAdjusters.previous(DayOfWeek.THURSDAY), TemporalAdjusters.previousOrSame(DayOfWeek.THURSDAY), TemporalAdjusters.ofDateAdjuster(d -> d.plusDays(10)), Month.FEBRUARY, MonthDay.of(2, 29), Year.of(2023), YearMonth.of(2020, 6), DayOfWeek.WEDNESDAY, LocalTime.NOON,
            LocalDate.EPOCH, ZoneOffset.ofHours(2), Instant.EPOCH, IsoEra.BCE,
        };
        LocalDateTime[] times = {LocalDateTime.of(2024, 2, 29, 1, 2), LocalDateTime.of(2021, 12, 31, 3, 4), LocalDateTime.of(2022, 1, 1, 0, 0)};
        for (int i = 0; i < adjusters.length; i++) {
            TemporalAdjuster adjuster = adjusters[i];
            StringBuilder line = new StringBuilder().append(i);
            for (LocalDateTime time : times) line.append("; ").append(text(() -> time.with(adjuster))).append(' ').append(text(() -> time.toLocalDate().with(adjuster))).append(' ').append(text(() -> time.atOffset(ZoneOffset.UTC).with(adjuster)));
            System.out.println(line);
        }
    }

    static void amounts() {
        String[] periods = {"P1Y2M3D", "P-1Y+2M-3D", "-P1Y2W", "P0D", "P", "PT1H", "p5w", "P1D2M", "P99999999999Y", "P2147483647W", "P1Y ", "", "P1.5D", "+P1M"};
        for (String text : periods) show("period " + text, () -> Period.parse(text) + " " + Period.parse(text).normalized() + " " + Period.parse(text).toTotalMonths());
        String[] durations = {"PT1H2M3.5S", "P1DT-1H", "-PT1M", "PT0S", "PT-0.5S", "PT1.123456789S", "PT1.1234567890S", "P1D", "P1DT", "PT", "PT.5S", "PT5.S", "pt5,25s", "PT9223372036854775807S", "PT9223372036854775808S", "-PT-1H-0.1S", "P-2DT+3H", "PT99999999999999999H", "PT1S1M", "1H", "P1Y"};
        for (String text : durations) show("duration " + text, () -> Duration.parse(text) + " " + Duration.parse(text).toString().length());
        long[][] values = {{0, 0}, {0, -1}, {-1, 1}, {59, 999_999_999}, {-60, 0}, {3600, 0}, {-3661, 500_000_000}, {86400 * 400, 1000}, {Long.MAX_VALUE, 0}, {Long.MIN_VALUE, 0}, {Long.MIN_VALUE, 999_999_999}};
        for (long[] value : values) {
            Duration time = Duration.ofSeconds(value[0], value[1]);
            System.out.println(time + " " + time.getSeconds() + " " + time.getNano() + " " + time.isZero() + time.isNegative() + " " + text(time::toMillis) + " " + text(time::toNanos) + " " + time.toDays() + " " + time.toHours() + " " + time.toMinutes() + " " + time.toDaysPart() + " " + time.toHoursPart() + " " + time.toMinutesPart() + " " + time.toSecondsPart() + " " + time.toMillisPart() + " " + text(time::negated)
                + " " + text(time::abs) + " " + text(() -> time.plusDays(1)) + " " + text(() -> time.minusNanos(5)) + " " + text(() -> time.multipliedBy(10)) + " " + text(() -> time.dividedBy(3)) + " " + text(() -> time.dividedBy(Duration.ofHours(2))) + " " + time.getUnits() + " " + text(() -> time.addTo(TIMES[7])) + " " + text(() -> time.withNanos(7).withSeconds(1)));
        }
        show("nano", () -> Duration.ZERO.withNanos(1_000_000_000));
        show("divide", () -> Duration.ofDays(1).dividedBy(0));
        show("divide", () -> Duration.ofDays(1).dividedBy(Duration.ZERO));
        show("unit", () -> Duration.of(5, ChronoUnit.MONTHS));
        show("unit", () -> Duration.ofDays(1).plus(3, ChronoUnit.DAYS).minus(5, ChronoUnit.MICROS));
        show("get", () -> Duration.ofDays(1).get(ChronoUnit.DAYS));
        show("get", () -> Period.ofDays(1).get(ChronoUnit.HOURS));
        show("truncated", () -> Duration.ofNanos(-1_234_567_890_123L).truncatedTo(ChronoUnit.SECONDS) + " " + Duration.ofNanos(-1).truncatedTo(ChronoUnit.WEEKS));
        show("from", () -> Duration.from(Period.ofDays(5)));
        show("from", () -> Period.from(Duration.ofDays(5)));
        show("between", () -> Duration.between(LocalDate.EPOCH, LocalDate.EPOCH));
        show("between", () -> Duration.between(LocalTime.NOON, LocalDateTime.MAX));
        Period period = Period.of(1, 14, -30);
        TemporalAmount[] all = {period, period.negated(), period.plus(Period.ofMonths(-26)), period.multipliedBy(3), Period.ofWeeks(6), Duration.ofHours(25), IsoChronology.INSTANCE.period(1, 2, 3)};
        for (TemporalAmount amount : all) System.out.println(amount + " " + amount.getUnits() + " " + text(() -> TIMES[0].plus(amount)) + " " + text(() -> TIMES[7].minus(amount)) + " " + text(() -> TIMES[4].plus(amount)) + " " + text(() -> TIMES[10].plus(amount)) + " " + text(() -> TIMES[16].minus(amount)) + " " + amount.hashCode());
        System.out.println(period.equals(Period.of(1, 14, -30)) + " " + Period.ZERO.isZero() + period.isNegative() + " " + period.getChronology() + " " + period.withDays(4).withMonths(5).withYears(6).minusDays(1).plusMonths(2).minusYears(3));
        show("overflow", () -> Period.ofDays(Integer.MAX_VALUE).plusDays(1));
        show("overflow", () -> Period.ofMonths(Integer.MIN_VALUE).negated());
        show("overflow", () -> Period.ofWeeks(Integer.MAX_VALUE));
        ChronoPeriod until = IsoChronology.INSTANCE.date(2020, 1, 31).until(LocalDate.of(2021, 3, 1));
        System.out.println(until + " " + ChronoPeriod.between(LocalDate.of(2021, 3, 1), LocalDate.of(2020, 1, 31)));
    }

    static void made() {
        show("date", () -> LocalDate.of(2023, 2, 29));
        show("date", () -> LocalDate.of(2023, 4, 31));
        show("date", () -> LocalDate.of(2023, 13, 1));
        show("date", () -> LocalDate.of(1_000_000_000, 1, 1));
        show("date", () -> LocalDate.of(2023, Month.MAY, 32));
        show("date", () -> LocalDate.ofYearDay(2023, 366));
        show("date", () -> LocalDate.ofYearDay(2024, 366) + " " + LocalDate.ofInstant(Instant.MIN, ZoneOffset.UTC));
        show("date", () -> LocalDate.ofEpochDay(Long.MAX_VALUE));
        show("time", () -> LocalTime.of(24, 0));
        show("time", () -> LocalTime.of(2, 60, 1));
        show("time", () -> LocalTime.ofSecondOfDay(86400));
        show("time", () -> LocalTime.ofNanoOfDay(-1));
        show("time", () -> LocalDateTime.ofEpochSecond(5, 1_000_000_000, ZoneOffset.UTC));
        show("instant", () -> Instant.ofEpochSecond(Long.MAX_VALUE));
        show("instant", () -> Instant.ofEpochSecond(5, -7) + " " + Instant.ofEpochMilli(-7) + " " + Instant.ofEpochMilli(Long.MIN_VALUE));
        show("instant", Instant.MAX::toEpochMilli);
        show("instant", () -> Instant.MAX.plusNanos(1));
        show("instant", () -> Instant.MIN.atOffset(ZoneOffset.MIN));
        show("year", () -> Year.of(2023).atDay(366));
        show("year", () -> Year.of(2023).atMonthDay(MonthDay.of(2, 29)) + " " + Year.of(5).isValidMonthDay(null) + " " + Year.isLeap(1900) + " " + Year.of(7).atMonth(3) + " " + Year.of(9).compareTo(Year.of(11)) + " " + Year.of(400).length());
        show("yearMonth", () -> YearMonth.of(2023, 2).atDay(29));
        show("yearMonth", () -> YearMonth.of(2023, 2).atEndOfMonth() + " " + YearMonth.of(2023, 2).isValidDay(29) + " " + YearMonth.of(2023, 2).lengthOfYear() + " " + YearMonth.of(12345, 2) + " " + YearMonth.of(-7, 2) + " " + YearMonth.of(-7, 2).hashCode());
        show("monthDay", () -> MonthDay.of(2, 30));
        show("monthDay", () -> MonthDay.of(2, 29).atYear(2023) + " " + MonthDay.of(2, 29).isValidYear(2023) + " " + MonthDay.of(4, 30).with(Month.FEBRUARY) + " " + MonthDay.of(4, 5).withDayOfMonth(9) + " " + MonthDay.of(4, 5).hashCode() + " " + MonthDay.of(4, 5).compareTo(MonthDay.of(3, 9)) + " " + MonthDay.of(4, 5).range(ChronoField.DAY_OF_MONTH));
        show("offsetTime", () -> OffsetTime.of(23, 0, 0, 0, ZoneOffset.ofHours(-5)).withOffsetSameInstant(ZoneOffset.ofHours(3)) + " " + OffsetTime.MIN + " " + OffsetTime.MAX + " " + OffsetTime.MIN.compareTo(OffsetTime.MAX) + " " + OffsetTime.MIN.isAfter(OffsetTime.MAX) + " " + OffsetTime.MIN.until(OffsetTime.MAX, ChronoUnit.HOURS) + " " + OffsetTime.MIN.hashCode() + " " + OffsetTime.MIN.atDate(LocalDate.EPOCH));
        show("offsetDateTime", () -> OffsetDateTime.MIN + " " + OffsetDateTime.MAX + " " + OffsetDateTime.MAX.toEpochSecond() + " " + OffsetDateTime.of(TIMES[7] instanceof LocalDateTime ? (LocalDateTime) TIMES[7] : null, ZoneOffset.ofHoursMinutes(5, 30)).withOffsetSameInstant(ZoneOffset.UTC) + " " + OffsetDateTime.of(LocalDate.EPOCH, LocalTime.NOON, ZoneOffset.UTC).equals(OffsetDateTime.parse("1970-01-01T13:00+01:00")) + " " + OffsetDateTime.of(LocalDate.EPOCH, LocalTime.NOON, ZoneOffset.UTC).isEqual(OffsetDateTime.parse("1970-01-01T13:00+01:00")) + " " + OffsetDateTime.of(LocalDate.EPOCH, LocalTime.NOON, ZoneOffset.UTC).compareTo(OffsetDateTime.parse("1970-01-01T13:00+01:00")));
        show("clock", () -> Clock.fixed(Instant.EPOCH, ZoneId.of("Asia/Tokyo")) + " " + Clock.offset(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), Duration.ofDays(1)).instant() + " " + Clock.tick(Clock.fixed(Instant.ofEpochMilli(123_456_789), ZoneOffset.UTC), Duration.ofMinutes(7)).instant() + " " + Clock.systemUTC() + " " + Clock.tickMinutes(ZoneOffset.UTC) + " " + Clock.fixed(Instant.ofEpochMilli(5), ZoneOffset.UTC).millis());
        show("clock", () -> Clock.tick(Clock.systemUTC(), Duration.ofNanos(7)));
        show("clock", () -> LocalDateTime.now(Clock.fixed(Instant.ofEpochSecond(1_700_000_000), ZoneId.of("America/New_York"))) + " " + Year.now(Clock.fixed(Instant.EPOCH, ZoneOffset.ofHours(-1))) + " " + MonthDay.now(Clock.fixed(Instant.EPOCH, ZoneOffset.ofHours(-1))));
        Instant before = Clock.systemUTC().instant();
        Instant now = Instant.now();
        System.out.println(!now.isBefore(before) + " " + (Math.abs(now.toEpochMilli() - System.currentTimeMillis()) < 60_000) + " " + (Year.now(ZoneOffset.UTC).getValue() > 2024) + " " + LocalDate.now().isAfter(LocalDate.of(2025, 1, 1)) + " " + (now.getNano() % 1000 == 0));
        String[] texts = {"2024-02-29", "2023-02-29", "2023-2-1", "+12345-01-01", "12345-01-01", "-0001-01-01", "", "2023-01-01x", "2023-01-01T10:15", "10:15", "10:15:30.123456789", "24:00", "10", "2023-01-01T10:15:30Z", "2023-01-01T24:00:00Z", "2023-06-30T23:59:60Z", "2023-01-01T10:15:30+01:00", "--02-29", "2023", "2023-05", "-5", "+2023", "10:15+01:00", "2016-12-31T23:59:60Z", "2023-01-01t10:15:30.5z"};
        for (String text : texts) {
            System.out.println(text + " | " + text(() -> LocalDate.parse(text)) + " | " + text(() -> LocalTime.parse(text)) + " | " + text(() -> LocalDateTime.parse(text)) + " | " + text(() -> Instant.parse(text)) + " | " + text(() -> Year.parse(text)) + " | " + text(() -> YearMonth.parse(text)) + " | " + text(() -> MonthDay.parse(text)) + " | " + text(() -> OffsetTime.parse(text)) + " | " + text(() -> OffsetDateTime.parse(text)));
        }
    }

    static void rest() {
        TemporalAccessor[] sources = {TIMES[0], TIMES[4], TIMES[7], TIMES[10], TIMES[14], TIMES[16], TIMES[18], TIMES[19], Month.MAY, DayOfWeek.MONDAY, MonthDay.of(5, 6), ZoneOffset.UTC, IsoEra.CE};
        for (TemporalAccessor source : sources) {
            System.out.println(source + " | " + source.query(TemporalQueries.precision()) + " " + source.query(TemporalQueries.chronology()) + " " + source.query(TemporalQueries.zone()) + " " + source.query(TemporalQueries.offset()) + " " + source.query(TemporalQueries.localDate()) + " " + source.query(TemporalQueries.localTime()) + " | " + text(() -> LocalDate.from(source)) + " | " + text(() -> LocalTime.from(source)) + " | " + text(() -> LocalDateTime.from(source)) + " | " + text(() -> Instant.from(source)) + " | " + text(() -> Year.from(source)) + " | " + text(() -> YearMonth.from(source))
                + " | " + text(() -> MonthDay.from(source)) + " | " + text(() -> OffsetTime.from(source)) + " | " + text(() -> OffsetDateTime.from(source)) + " | " + text(() -> Month.from(source)) + " | " + text(() -> DayOfWeek.from(source)) + " | " + text(() -> ZoneOffset.from(source)) + " | " + text(() -> Chronology.from(source)) + " | " + text(() -> IsoChronology.INSTANCE.date(source)) + " | " + text(() -> IsoChronology.INSTANCE.localDateTime(source)));
        }
        IsoChronology iso = IsoChronology.INSTANCE;
        System.out.println(iso + " " + iso.getId() + " " + iso.getCalendarType() + " " + iso.eras() + " " + iso.prolepticYear(IsoEra.BCE, 5) + " " + iso.eraOf(0) + " " + iso.isLeapYear(-4) + " " + iso.range(ChronoField.YEAR) + " " + iso.dateYearDay(2020, 60) + " " + iso.dateEpochDay(-1) + " " + iso.date(IsoEra.BCE, 1, 2, 3) + " " + iso.epochSecond(1970, 1, 2, 3, 4, 5, ZoneOffset.ofHours(1)) + " " + iso.equals(Chronology.of("ISO")) + " " + Chronology.ofLocale(java.util.Locale.UK));
        show("chronology", () -> Chronology.of("Klingon"));
        ValueRange range = ValueRange.of(1, 2, 3, 40);
        System.out.println(range + " " + range.isFixed() + range.isIntValue() + range.isValidValue(41) + " " + range.getLargestMinimum() + range.getSmallestMaximum() + " " + range.hashCode() + " " + range.equals(ValueRange.of(1, 2, 3, 40)));
        show("range", () -> range.checkValidIntValue(99, ChronoField.YEAR));
        show("range", () -> range.checkValidValue(99, null));
        show("range", () -> ValueRange.of(5, 4));
        show("range", () -> ValueRange.of(1, 5, 4));
        show("range", () -> ValueRange.of(5, 4, 7, 8));
        show("null", () -> LocalDate.of(2020, null, 1));
        show("null", () -> LocalDate.EPOCH.plus(null));
        show("null", () -> LocalDate.EPOCH.atTime((LocalTime) null));
        show("null", () -> LocalDateTime.of(null, LocalTime.NOON));
        show("null", () -> Instant.EPOCH.atZone(null));
        show("null", () -> Duration.between(null, Instant.EPOCH));
        show("at", () -> LocalDate.EPOCH.atTime(5, 6, 7) + " " + LocalDate.EPOCH.atStartOfDay() + " " + LocalTime.NOON.atDate(LocalDate.EPOCH) + " " + LocalDate.EPOCH.atTime(OffsetTime.MAX) + " " + LocalTime.NOON.atOffset(ZoneOffset.MIN) + " " + LocalTime.NOON.toNanoOfDay() + " " + LocalTime.NOON.hashCode() + " " + LocalTime.of(1, 2, 3).toEpochSecond(LocalDate.EPOCH, ZoneOffset.UTC));
        show("same", () -> LocalDate.EPOCH.equals(LocalDate.of(1970, 1, 1)) + " " + LocalDate.EPOCH.isEqual(LocalDate.MAX) + " " + LocalDate.EPOCH.getEra() + " " + LocalDate.EPOCH.lengthOfYear() + " " + LocalDate.EPOCH.withDayOfYear(200).withMonth(2).withYear(2004).withDayOfMonth(29) + " " + LocalTime.NOON.withHour(3).withMinute(4).withSecond(5).withNano(6));
    }

    public static void main(String[] args) {
        Collections.addAll(FIELDS, ChronoField.values());
        Collections.addAll(FIELDS, IsoFields.DAY_OF_QUARTER, IsoFields.QUARTER_OF_YEAR, IsoFields.WEEK_OF_WEEK_BASED_YEAR, IsoFields.WEEK_BASED_YEAR, JulianFields.JULIAN_DAY, JulianFields.MODIFIED_JULIAN_DAY, JulianFields.RATA_DIE);
        Collections.addAll(UNITS, ChronoUnit.values());
        Collections.addAll(UNITS, IsoFields.QUARTER_YEARS, IsoFields.WEEK_BASED_YEARS);
        fields();
        units();
        random();
        adjusters();
        amounts();
        made();
        rest();
    }
}
