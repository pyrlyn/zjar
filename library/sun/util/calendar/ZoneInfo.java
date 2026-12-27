package sun.util.calendar;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.zone.ZoneOffsetTransition;
import java.time.zone.ZoneOffsetTransitionRule;
import java.time.zone.ZoneRules;
import java.util.Date;
import java.util.List;
import java.util.SimpleTimeZone;
import java.util.TimeZone;

/** A zone with the rules of java.time, between the years that Java has a table for. */
public class ZoneInfo extends TimeZone {
    private static final long serialVersionUID = 2653134537216586139L;

    /** Before 1900 there is no other time than that of now. */
    private static final long FIRST = -2208988800000L;
    /** 2100 is the last year for which the rules count. */
    private static final long LAST = 4102444800000L;
    private static final long AFTER = 4133980800000L;
    /** In seconds. */
    private static final long STEP = 14 * 86400;

    /** Null if the clocks never change. */
    private final ZoneRules rules;
    private int raw;
    /** What `setRawOffset` added. */
    private int shift;
    private SimpleTimeZone last;

    public ZoneInfo(String id, int raw) {
        setID(id);
        rules = null;
        this.raw = raw;
    }

    public ZoneInfo(String id, ZoneRules rules) {
        setID(id);
        boolean changes = !rules.getTransitionRules().isEmpty() || rules.nextTransition(Instant.ofEpochMilli(FIRST)) != null;
        this.rules = changes ? rules : null;
        raw = millis(rules.getStandardOffset(Instant.ofEpochMilli(LAST)));
    }

    private static int millis(ZoneOffset offset) {
        return offset.getTotalSeconds() * 1000;
    }

    public int getOffset(long date) {
        return getOffsets(date, null);
    }

    /** All that is between the clocks and UTC, and its parts: the one of the zone, and that of the summer. */
    public int getOffsets(long date, int[] parts) {
        int standard = raw;
        int offset = raw;
        if (rules != null && date >= FIRST) {
            if (useDaylightTime() ? date < AFTER : date < LAST - (raw - shift)) {
                Instant at = Instant.ofEpochMilli(date);
                offset = millis(rules.getOffset(at)) + shift;
                standard = millis(rules.getStandardOffset(at)) + shift;
            } else if (useDaylightTime()) {
                offset = last().getOffset(date);
            }
        }
        if (parts != null) {
            parts[0] = standard;
            parts[1] = offset - standard;
        }
        return offset;
    }

    /** The same for any zone. */
    public static int offsets(TimeZone zone, long date, int[] parts) {
        if (zone instanceof ZoneInfo) return ((ZoneInfo) zone).getOffsets(date, parts);
        int offset = zone.getOffset(date);
        parts[0] = zone.getRawOffset();
        parts[1] = offset - parts[0];
        return offset;
    }

    /** For what the clocks show. When they show it twice, the second time counts, and when they skip it, the time before. */
    public static int offsetsOfWall(TimeZone zone, long wall, int[] parts) {
        if (!(zone instanceof ZoneInfo)) return offsets(zone, wall - zone.getRawOffset(), parts);
        int late = offsets(zone, wall + Days.DAY, parts);
        if (offsets(zone, wall - late, parts) == late) return late;
        return offsets(zone, wall - Days.DAY, parts);
    }

    public int getOffset(int era, int year, int month, int day, int dayOfWeek, int milliseconds) {
        if (milliseconds < 0 || milliseconds >= Days.DAY || era < 0 || era > 1) throw new IllegalArgumentException();
        if (era == 0) year = 1 - year;
        if (month < 0 || month > 11 || day < 1 || day > Days.length(year, month, true) || dayOfWeek < 1 || dayOfWeek > 7) throw new IllegalArgumentException();
        return getOffset(Days.of(year, month, day, true) * Days.DAY + milliseconds - raw);
    }

    public void setRawOffset(int offsetMillis) {
        shift += offsetMillis - raw;
        raw = offsetMillis;
        if (last != null) last.setRawOffset(raw);
    }

    public int getRawOffset() {
        return raw;
    }

    public void setID(String ID) {
        super.setID(ID);
        if (last != null) last.setID(ID);
    }

    public boolean useDaylightTime() {
        return rules != null && !rules.getTransitionRules().isEmpty();
    }

    public boolean observesDaylightTime() {
        return useDaylightTime() || inDaylightTime(new Date());
    }

    public boolean inDaylightTime(Date date) {
        if (date == null) throw new NullPointerException();
        int[] parts = new int[2];
        getOffsets(date.getTime(), parts);
        return parts[1] != 0;
    }

    public int getDSTSavings() {
        return useDaylightTime() ? last().getDSTSavings() : 0;
    }

    /** The rules of now, for all the years after the table. */
    private SimpleTimeZone last() {
        if (last == null) last = simple();
        return last;
    }

    private SimpleTimeZone simple() {
        List<ZoneOffsetTransitionRule> two = rules.getTransitionRules();
        boolean first = two.get(0).getOffsetAfter().getTotalSeconds() > two.get(0).getOffsetBefore().getTotalSeconds();
        int[] start = of(two.get(first ? 0 : 1));
        int[] end = of(two.get(first ? 1 : 0));
        int savings = Math.abs(millis(two.get(0).getOffsetAfter()) - millis(two.get(0).getOffsetBefore()));
        return new SimpleTimeZone(raw, getID(), start[0], start[1], start[2], start[3], start[4], end[0], end[1], end[2], end[3], end[4], savings);
    }

    /** Month, day, day of the week, time and the clock that has it. */
    private static int[] of(ZoneOffsetTransitionRule rule) {
        int month = rule.getMonth().getValue() - 1;
        int day = rule.getDayOfMonthIndicator();
        int weekday = rule.getDayOfWeek().getValue() % 7 + 1;
        int time = rule.isMidnightEndOfDay() ? Days.DAY : rule.getLocalTime().toSecondOfDay() * 1000;
        int clock = rule.getTimeDefinition() == ZoneOffsetTransitionRule.TimeDefinition.UTC ? SimpleTimeZone.UTC_TIME
                : rule.getTimeDefinition() == ZoneOffsetTransitionRule.TimeDefinition.STANDARD ? SimpleTimeZone.STANDARD_TIME : SimpleTimeZone.WALL_TIME;
        if (day > Days.length(1, month, true) - 6 && rule.getLocalTime() == LocalTime.MIDNIGHT && time == 0) {
            // The night after the last one.
            weekday = weekday == 1 ? 7 : weekday - 1;
            time = Days.DAY;
        }
        return day < 24 ? new int[] {month, day, -weekday, time, clock} : new int[] {month, -1, weekday, time, clock};
    }

    /** What the table of Java has. Changes of the zone that move no clock are in it too: none of them lasts less than this step. */
    private int transitions() {
        if (rules == null) return 0;
        int count = useDaylightTime() ? 1 : 2;
        Instant at = Instant.ofEpochMilli(FIRST);
        while (true) {
            ZoneOffsetTransition next = rules.nextTransition(at);
            boolean end = next == null || next.getInstant().toEpochMilli() >= AFTER;
            long until = end ? LAST / 1000 : next.getInstant().getEpochSecond() - 1;
            ZoneOffset standard = rules.getStandardOffset(at);
            for (long second = at.getEpochSecond(); second < until;) {
                second = Math.min(second + STEP, until);
                ZoneOffset now = rules.getStandardOffset(Instant.ofEpochSecond(second));
                if (!now.equals(standard)) count++;
                standard = now;
            }
            if (end) return count;
            count++;
            at = next.getInstant();
        }
    }

    public boolean hasSameRules(TimeZone other) {
        if (this == other) return true;
        if (other == null || raw != other.getRawOffset()) return false;
        if (!(other instanceof ZoneInfo)) return rules == null && !other.useDaylightTime();
        ZoneInfo zone = (ZoneInfo) other;
        if (shift != zone.shift) return false;
        if (rules == null || zone.rules == null) return rules == zone.rules;
        if (rules.equals(zone.rules)) return true;
        if (!rules.getTransitionRules().equals(zone.rules.getTransitionRules())) return false;
        Instant at = Instant.ofEpochMilli(FIRST);
        while (true) {
            if (!rules.getOffset(at).equals(zone.rules.getOffset(at)) || !rules.getStandardOffset(at).equals(zone.rules.getStandardOffset(at))) return false;
            ZoneOffsetTransition next = rules.nextTransition(at);
            ZoneOffsetTransition same = zone.rules.nextTransition(at);
            if (next == null || same == null) return next == same;
            if (!next.equals(same)) return false;
            at = next.getInstant();
            if (at.toEpochMilli() >= AFTER) return true;
        }
    }

    public boolean equals(Object obj) {
        return this == obj || obj instanceof ZoneInfo && getID().equals(((ZoneInfo) obj).getID()) && hasSameRules((ZoneInfo) obj);
    }

    public int hashCode() {
        return rules == null ? raw : raw ^ transitions() * 31;
    }

    public Object clone() {
        ZoneInfo zone = (ZoneInfo) super.clone();
        zone.last = null;
        return zone;
    }

    public String toString() {
        return getClass().getName() + "[id=\"" + getID() + "\",offset=" + raw + ",dstSavings=" + getDSTSavings() + ",useDaylight=" + useDaylightTime()
                + ",transitions=" + transitions() + ",lastRule=" + (useDaylightTime() ? last() : null) + "]";
    }
}
