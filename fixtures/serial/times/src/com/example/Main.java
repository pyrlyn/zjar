package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.chrono.IsoChronology;
import java.time.chrono.IsoEra;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.time.temporal.JulianFields;
import java.time.temporal.ValueRange;
import java.time.temporal.WeekFields;
import java.time.zone.ZoneRules;
import java.util.HexFormat;

/** What the streams have for times, and what is said about wrong ones. */
public class Main {
    static byte[] bytes(Object o) throws Exception {
        ByteArrayOutputStream to = new ByteArrayOutputStream();
        new ObjectOutputStream(to).writeObject(o);
        return to.toByteArray();
    }

    static Object read(byte[] from) throws Exception {
        return new ObjectInputStream(new ByteArrayInputStream(from)).readObject();
    }

    static byte[] edited(byte[] from, int fromEnd, int... with) {
        byte[] all = from.clone();
        for (int i = 0; i < with.length; i++) all[all.length - fromEnd + i] = (byte) with[i];
        return all;
    }

    static void tryRead(String name, byte[] from) {
        try {
            System.out.println(name + ": " + read(from));
        } catch (Throwable e) {
            System.out.println(name + ": " + e + ", cause " + e.getCause());
        }
    }

    static void row(Object o) throws Exception {
        byte[] all = bytes(o);
        Object back = read(all);
        System.out.println(o + " " + HexFormat.of().formatHex(all));
        System.out.println("  " + back + " " + (back == o) + " " + back.equals(o) + " " + (back.hashCode() == o.hashCode()));
    }

    public static void main(String[] args) throws Exception {
        ZoneId paris = ZoneId.of("Europe/Paris");
        LocalDate date = LocalDate.of(2024, 3, 31);
        for (LocalTime time : new LocalTime[] {LocalTime.MIDNIGHT, LocalTime.of(1, 0), LocalTime.of(1, 30), LocalTime.of(1, 30, 5), LocalTime.of(1, 30, 5, 7), LocalTime.of(0, 0, 0, 7)}) {
            row(time);
            row(date.atTime(time));
        }
        row(date);
        row(LocalDate.MIN);
        row(Duration.ofSeconds(-3, 5));
        row(Instant.ofEpochSecond(1234567890123L, 5));
        row(Year.of(2024));
        row(YearMonth.of(2024, 3));
        row(MonthDay.of(2, 29));
        row(Period.of(1, -2, 3));
        row(Period.ZERO);
        row(ZoneOffset.UTC);
        row(ZoneOffset.ofHoursMinutes(5, 30));
        row(ZoneOffset.ofHoursMinutesSeconds(5, 30, 1));
        row(paris);
        row(ZoneId.of("UTC+3"));
        row(OffsetTime.of(LocalTime.of(1, 2), ZoneOffset.ofHours(-3)));
        row(OffsetDateTime.of(LocalDateTime.of(2024, 3, 31, 1, 2), ZoneOffset.ofHours(-3)));
        row(ZonedDateTime.of(2024, 3, 31, 1, 30, 0, 5, paris));
        row(ZonedDateTime.of(2024, 3, 31, 1, 30, 0, 5, ZoneOffset.ofHours(1)));
        row(IsoChronology.INSTANCE);
        ZoneRules rules = paris.getRules();
        row(rules);
        row(rules.getTransitions().get(0));
        row(rules.getTransitionRules().get(0));
        row(ZoneOffset.ofHours(3).getRules());
        for (Object one : new Object[] {
            Clock.systemUTC(), Clock.system(paris), Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), Clock.offset(Clock.systemUTC(), Duration.ofDays(1)),
            Clock.tickSeconds(ZoneOffset.UTC), InstantSource.system(), InstantSource.system().withZone(paris), DayOfWeek.MONDAY, ChronoField.YEAR,
            ChronoUnit.DAYS, IsoFields.QUARTER_OF_YEAR, JulianFields.JULIAN_DAY, IsoEra.CE, WeekFields.SUNDAY_START, WeekFields.of(DayOfWeek.FRIDAY, 3),
            ValueRange.of(1, 2, 3, 4)
        }) row(one);

        byte[] year = bytes(Year.of(2024));
        tryRead("unknown type", edited(year, 6, 99));
        tryRead("type 0", edited(year, 6, 0));
        tryRead("big year", edited(year, 5, 0x7f, 0xff, 0xff, 0xff));
        tryRead("30 or 31 February", edited(bytes(date), 3, 2));
        tryRead("minute 60", edited(bytes(LocalTime.of(3, 4, 5, 6)), 8, 60));
        byte[] zone = bytes(paris);
        tryRead("unknown zone", edited(zone, 13, 'X'));
        tryRead("bad zone", edited(zone, 13, ' '));
        byte[] zoned = bytes(ZonedDateTime.of(2024, 3, 31, 1, 30, 0, 0, paris));
        tryRead("time in a gap", edited(zoned, 19, 2));
        tryRead("other offset", edited(zoned, 17, 9));
        byte[] fixed = bytes(ZonedDateTime.of(2024, 3, 31, 1, 30, 0, 0, ZoneOffset.ofHours(1)));
        tryRead("offset is not the zone", edited(fixed, 4, 5));
        tryRead("wrong type of zone", edited(fixed, 3, 5));
        byte[] offset = bytes(ZoneOffset.ofHours(3));
        tryRead("big offset", edited(offset, 2, 100));
        tryRead("offset without its number", edited(offset, 2, 127));
        byte[] chronology = bytes(IsoChronology.INSTANCE);
        tryRead("unknown chronology", edited(chronology, 2, 'X'));
        tryRead("unknown type of chronology", edited(chronology, 7, 77));
        byte[] range = bytes(ValueRange.of(1, 2, 3, 4));
        for (int[] one : new int[][] {{8, 9}, {1, 2}, {25, 9}, {17, 9}, {9, 9}, {1, 9}}) tryRead("range " + one[0], edited(range, one[0], one[1]));
        byte[] weeks = bytes(WeekFields.ISO);
        for (int i = 0; i < weeks.length - 3; i++) {
            if (weeks[i] == 0 && weeks[i + 1] == 0 && weeks[i + 2] == 0 && weeks[i + 3] == 4) tryRead("weeks", edited(weeks, weeks.length - i - 3, 9));
        }
    }
}
