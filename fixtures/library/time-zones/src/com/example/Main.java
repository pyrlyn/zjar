package com.example;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.time.zone.ZoneOffsetTransition;
import java.time.zone.ZoneOffsetTransitionRule;
import java.time.zone.ZoneRules;
import java.time.zone.ZoneRulesProvider;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

/** The rules of all time zones, and the times in them. */
public class Main {
    static final Random RANDOM = new Random(0x7a6a6172L);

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

    /** One line for each zone: a digest of all its transitions and of what it says of many moments. */
    static void rules() {
        TreeSet<String> ids = new TreeSet<>(ZoneId.getAvailableZoneIds());
        System.out.println(ids.size() + " " + ids.first() + " " + ids.last());
        for (String id : ids) {
            ZoneRules rules = ZoneId.of(id).getRules();
            long hash = 7;
            for (ZoneOffsetTransition t : rules.getTransitions()) hash = hash * 31 + t.hashCode() + t.toEpochSecond();
            for (ZoneOffsetTransitionRule rule : rules.getTransitionRules()) hash = hash * 31 + rule.toString().hashCode();
            for (int i = 0; i < 60; i++) {
                long second = (long) (RANDOM.nextInt() * 1.7) + 1_000_000_000L;
                Instant at = Instant.ofEpochSecond(second);
                LocalDateTime local = LocalDateTime.ofEpochSecond(second, 0, ZoneOffset.UTC);
                hash = hash * 31 + rules.getOffset(at).getTotalSeconds() + rules.getStandardOffset(at).getTotalSeconds() * 7 + rules.getDaylightSavings(at).hashCode() + rules.getOffset(local).hashCode() + rules.getValidOffsets(local).size();
                ZoneOffsetTransition next = rules.nextTransition(at);
                ZoneOffsetTransition previous = rules.previousTransition(at);
                if (next != null) hash = hash * 31 + next.hashCode() + rules.getValidOffsets(next.getDateTimeBefore()).size() * 5 + rules.getValidOffsets(next.getDateTimeAfter()).size();
                if (previous != null) hash = hash * 31 + previous.toString().hashCode() + rules.getOffset(previous.getDateTimeBefore()).getTotalSeconds();
            }
            System.out.println(id + " " + rules + " " + rules.isFixedOffset() + " " + rules.getTransitions().size() + " " + rules.getTransitionRules().size() + " " + hash);
        }
    }

    static void some() {
        for (String id : new String[] {"Europe/Paris", "America/New_York", "Australia/Lord_Howe", "Africa/Casablanca", "America/Nuuk", "Asia/Gaza", "Pacific/Apia"}) {
            ZoneRules rules = ZoneId.of(id).getRules();
            List<ZoneOffsetTransition> transitions = rules.getTransitions();
            System.out.println(id + " " + transitions.get(0) + " " + transitions.get(transitions.size() - 1) + " " + rules.getTransitionRules());
            for (ZoneOffsetTransitionRule rule : rules.getTransitionRules()) {
                System.out.println("  " + rule.getMonth() + " " + rule.getDayOfMonthIndicator() + " " + rule.getDayOfWeek() + " " + rule.getLocalTime() + " " + rule.isMidnightEndOfDay() + " " + rule.getTimeDefinition() + " " + rule.getStandardOffset() + " " + rule.getOffsetBefore() + " " + rule.getOffsetAfter() + " " + rule.createTransition(2050) + " " + rule.hashCode());
            }
            for (int year = 2037; year < 2045; year += 3) {
                ZoneOffsetTransition t = rules.nextTransition(Instant.ofEpochSecond((year - 1970) * 31_556_952L));
                if (t == null) continue;
                System.out.println("  " + t + " " + t.isGap() + t.isOverlap() + " " + t.getDuration() + " " + t.getInstant() + " " + t.getDateTimeBefore() + " " + t.getDateTimeAfter() + " " + t.isValidOffset(t.getOffsetBefore()) + " " + t.compareTo(transitions.get(0)));
                for (int minutes = -90; minutes < 100; minutes += 30) {
                    LocalDateTime local = t.getDateTimeBefore().plusMinutes(minutes);
                    ZonedDateTime zoned = local.atZone(ZoneId.of(id));
                    System.out.println("    " + local + " " + zoned + " " + rules.getValidOffsets(local) + " " + rules.isValidOffset(local, ZoneOffset.ofHours(1)) + " " + rules.getTransition(local) + " " + zoned.withEarlierOffsetAtOverlap() + " " + zoned.withLaterOffsetAtOverlap() + " " + zoned.plusHours(1) + " " + zoned.plusDays(1) + " " + text(() -> ZonedDateTime.ofStrict(local, ZoneOffset.ofHours(1), ZoneId.of(id)))
                        + " " + ZonedDateTime.ofLocal(local, ZoneId.of(id), t.getOffsetAfter()) + " " + ZonedDateTime.ofInstant(local, t.getOffsetAfter(), ZoneId.of(id)));
                }
            }
        }
    }

    static void zoned() {
        String[] ids = {"Europe/Paris", "America/New_York", "Asia/Kolkata", "UTC", "GMT+5", "Z", "-03:30", "Pacific/Apia", "Australia/Lord_Howe"};
        for (int i = 0; i < 250; i++) {
            ZoneId zone = ZoneId.of(ids[i % ids.length]);
            ZonedDateTime a = Instant.ofEpochSecond((long) (RANDOM.nextInt() * 1.7), RANDOM.nextInt(1_000_000_000)).atZone(zone);
            ZonedDateTime b = Instant.ofEpochSecond((long) (RANDOM.nextInt() * 1.7)).atZone(ZoneId.of(ids[RANDOM.nextInt(ids.length)]));
            int n = RANDOM.nextInt(2000) - 1000;
            System.out.println(a + " " + b + " " + a.plusMonths(n) + " " + a.minusHours(n) + " " + a.plusNanos(n) + " " + a.plus(Period.ofDays(n)) + " " + a.minus(Duration.ofDays(n)) + " " + a.withZoneSameInstant(b.getZone()) + " " + a.withZoneSameLocal(b.getZone()) + " " + a.toOffsetDateTime() + " " + a.withFixedOffsetZone() + " " + a.until(b, ChronoUnit.DAYS) + " " + a.until(b, ChronoUnit.MINUTES) + " " + Duration.between(a, b)
                + " " + a.compareTo(b) + a.isBefore(b) + a.isAfter(b) + a.isEqual(b) + " " + a.hashCode() + " " + a.toEpochSecond() + " " + ZonedDateTime.parse(a.toString()).equals(a) + " " + a.truncatedTo(ChronoUnit.HOURS) + " " + a.with(TemporalAdjusters.firstDayOfNextMonth()) + " " + a.with(LocalTime.of(2, 30)) + " " + a.with(ChronoField.INSTANT_SECONDS, n) + " " + text(() -> a.with(ChronoField.OFFSET_SECONDS, 3600)) + " " + a.getOffset() + " " + a.getZone().normalized() + " " + a.withHour(2).withMinute(30));
        }
    }

    static void ids() {
        String[] ids = {"Z", "+0", "+5", "-05", "+05:30", "+0530", "+053015", "+05:30:15", "+19", "+18:01", "-18:00", "+5:30", "+05:60", "UTC", "GMT", "UT", "UTC+1", "GMT-02:30", "UT+00:00", "UTC+19", "UTCx", "GMT0", "Etc/GMT+5", "Europe/Paris", "Europe/Nowhere", "europe/paris", "EST", "PST", "PST8PDT", "", "+", "a", "ab", "~~", "A/B", "SystemV/EST5", "GB", "Zulu", "UTC+"};
        for (String id : ids) {
            System.out.println(id + " | " + text(() -> ZoneId.of(id)) + " | " + text(() -> ZoneId.of(id).normalized()) + " | " + text(() -> ZoneId.of(id).hashCode()) + " | " + text(() -> ZoneOffset.of(id)) + " | " + text(() -> ZoneId.of(id).getDisplayName(TextStyle.FULL, Locale.UK)) + " | " + text(() -> ZoneId.of(id, ZoneId.SHORT_IDS)) + " | " + text(() -> ZoneId.of(id, Map.of("a", "Asia/Tokyo"))));
        }
        System.out.println(new TreeSet<>(ZoneId.SHORT_IDS.keySet()) + " " + new TreeSet<>(ZoneId.SHORT_IDS.values()));
        System.out.println(text(() -> ZoneId.ofOffset("UTC", ZoneOffset.ofHours(3))) + " " + text(() -> ZoneId.ofOffset("", ZoneOffset.ofHours(3))) + " " + text(() -> ZoneId.ofOffset("X", ZoneOffset.UTC)) + " " + ZoneId.of("GMT").equals(ZoneId.of("UTC")) + " " + ZoneId.of("UTC").getRules().equals(ZoneOffset.UTC.getRules()));
        for (int seconds : new int[] {0, 1, -1, 3599, 3600, -3600, 64800, -64800, 19815}) System.out.println(ZoneOffset.ofTotalSeconds(seconds) + " " + ZoneOffset.ofTotalSeconds(seconds).hashCode() + " " + ZoneOffset.ofTotalSeconds(seconds).compareTo(ZoneOffset.UTC) + " " + ZoneOffset.ofTotalSeconds(seconds).getRules() + " " + (ZoneOffset.ofTotalSeconds(seconds) == ZoneOffset.ofTotalSeconds(seconds)));
        System.out.println(text(() -> ZoneOffset.ofTotalSeconds(64801)) + " " + text(() -> ZoneOffset.ofHours(19)) + " " + text(() -> ZoneOffset.ofHoursMinutes(1, -1)) + " " + text(() -> ZoneOffset.ofHoursMinutes(18, 1)) + " " + text(() -> ZoneOffset.ofHoursMinutesSeconds(1, 60, 0)) + " " + text(() -> ZoneOffset.ofHoursMinutesSeconds(0, -1, 1)) + " " + text(() -> ZoneOffset.ofHoursMinutes(0, 99)));
        System.out.println(ZoneRulesProvider.getRules("Europe/Paris", false).equals(ZoneId.of("Europe/Paris").getRules()) + " " + ZoneRulesProvider.getAvailableZoneIds().size() + " " + text(() -> ZoneRulesProvider.getRules("Mars", false)));
    }

    static void made() {
        ZoneOffset one = ZoneOffset.ofHours(1);
        ZoneOffset two = ZoneOffset.ofHours(2);
        ZoneOffsetTransition t = ZoneOffsetTransition.of(LocalDateTime.of(2000, 3, 26, 1, 0), one, two);
        ZoneOffsetTransitionRule spring = ZoneOffsetTransitionRule.of(java.time.Month.MARCH, -1, java.time.DayOfWeek.SUNDAY, LocalTime.of(1, 0), false, ZoneOffsetTransitionRule.TimeDefinition.UTC, one, one, two);
        ZoneOffsetTransitionRule autumn = ZoneOffsetTransitionRule.of(java.time.Month.OCTOBER, 25, java.time.DayOfWeek.SUNDAY, LocalTime.MIDNIGHT, true, ZoneOffsetTransitionRule.TimeDefinition.WALL, one, two, one);
        ZoneRules rules = ZoneRules.of(one, one, List.of(), List.of(t, ZoneOffsetTransition.of(LocalDateTime.of(2000, 10, 29, 3, 0), two, one)), List.of(spring, autumn));
        System.out.println(t + " " + spring + " " + autumn + " " + rules + " " + rules.nextTransition(Instant.ofEpochSecond(1_600_000_000)) + " " + rules.previousTransition(Instant.EPOCH) + " " + rules.isDaylightSavings(Instant.ofEpochSecond(1_600_000_000)) + " " + rules.hashCode());
        System.out.println(ZoneRules.of(one).equals(one.getRules()) + " " + ZoneRules.of(one).getTransitions() + " " + ZoneRules.of(one).nextTransition(Instant.EPOCH) + " " + ZoneRules.of(one).getValidOffsets(LocalDateTime.MIN) + " " + ZoneRules.of(one).hashCode());
        System.out.println(text(() -> ZoneOffsetTransition.of(LocalDateTime.MIN, one, one)) + " " + text(() -> ZoneOffsetTransition.of(LocalDateTime.of(2000, 1, 1, 0, 0, 0, 5), one, two)) + " " + text(() -> ZoneOffsetTransitionRule.of(java.time.Month.MARCH, 0, null, LocalTime.of(1, 0), false, ZoneOffsetTransitionRule.TimeDefinition.UTC, one, one, two)) + " " + text(() -> ZoneOffsetTransitionRule.of(java.time.Month.MARCH, 1, null, LocalTime.of(1, 0), true, ZoneOffsetTransitionRule.TimeDefinition.UTC, one, one, two)));
        System.out.println(LocalDate.of(2021, 3, 28).atStartOfDay(ZoneId.of("Europe/Paris")) + " " + LocalDate.of(2018, 11, 4).atStartOfDay(ZoneId.of("America/Sao_Paulo")) + " " + OffsetDateTime.of(LocalDateTime.of(2021, 3, 28, 2, 30), two).atZoneSimilarLocal(ZoneId.of("Europe/Paris")) + " " + OffsetDateTime.of(LocalDateTime.of(2021, 3, 28, 2, 30), two).atZoneSameInstant(ZoneId.of("Europe/Paris")) + " " + OffsetDateTime.of(LocalDateTime.of(2021, 3, 28, 2, 30), two).toZonedDateTime());
        System.out.println(ZoneId.systemDefault().equals(ZoneId.of(ZoneId.systemDefault().getId())) + " " + ZonedDateTime.now(ZoneOffset.UTC).getZone() + " " + (ZonedDateTime.now().getZone() == null) + " " + text(() -> ZoneId.from(LocalDate.EPOCH)) + " " + text(() -> ZonedDateTime.from(LocalDate.EPOCH)) + " " + text(() -> ZonedDateTime.parse("2020-01-01T00:00")) + " " + text(() -> ZonedDateTime.parse("2020-01-01T00:00+01:00[Europe/Paris]")) + " " + text(() -> ZonedDateTime.parse("2020-10-25T02:30+01:00[Europe/Paris]")) + " " + text(() -> ZonedDateTime.parse("2020-01-01T00:00+05:00[Europe/Paris]")));
    }

    public static void main(String[] args) {
        rules();
        some();
        zoned();
        ids();
        made();
    }
}
