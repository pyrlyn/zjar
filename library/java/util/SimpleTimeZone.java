package java.util;

import java.io.Serializable;
import sun.util.calendar.Days;

public class SimpleTimeZone extends TimeZone {
    static final long serialVersionUID = -403250971215465050L;

    public static final int WALL_TIME = 0;
    public static final int STANDARD_TIME = 1;
    public static final int UTC_TIME = 2;

    /** What the day of a rule means. */
    private static final int DAY = 1;
    private static final int WEEKDAY_IN_MONTH = 2;
    private static final int WEEKDAY_FROM = 3;
    private static final int WEEKDAY_UNTIL = 4;

    private static final class Rule implements Serializable, Cloneable {
        private static final long serialVersionUID = 1L;

        int mode;
        int month;
        int day;
        int weekday;
        int time;
        int clock;

        void set(int month, int day, int weekday, int time, int clock) {
            this.month = month;
            this.day = day;
            this.weekday = weekday;
            this.time = time;
            this.clock = clock;
        }

        /** What the signs say, and whether it is a day at all. */
        void check(String name) {
            if (day == 0) return;
            if (month < 0 || month > 11) throw new IllegalArgumentException("Illegal " + name + " month " + month);
            if (time < 0 || time > Days.DAY) throw new IllegalArgumentException("Illegal " + name + " time " + time);
            mode = weekday == 0 ? DAY : weekday > 0 ? WEEKDAY_IN_MONTH : day > 0 ? WEEKDAY_FROM : WEEKDAY_UNTIL;
            if (mode >= WEEKDAY_FROM) {
                weekday = -weekday;
                day = Math.abs(day);
            }
            if (weekday > 7) throw new IllegalArgumentException("Illegal " + name + " day of week " + weekday);
            if (mode == WEEKDAY_IN_MONTH) {
                if (day < -5 || day > 5) throw new IllegalArgumentException("Illegal " + name + " day of week in month " + day);
            } else if (day < 1 || day > Days.length(1, month, true)) {
                throw new IllegalArgumentException("Illegal " + name + " day " + day);
            }
        }

        /** The moment in the year, for clocks that are that far from UTC. */
        long in(long year, boolean gregorian, int standard, int wall) {
            long date;
            if (mode == DAY) {
                date = Days.of(year, month, day, gregorian);
            } else if (mode == WEEKDAY_FROM || mode == WEEKDAY_IN_MONTH && day > 0) {
                date = Days.of(year, month, mode == WEEKDAY_FROM ? day : day * 7 - 6, gregorian);
                date += Math.floorMod(weekday - Days.weekday(date), 7);
            } else {
                date = Days.of(year, month, mode == WEEKDAY_UNTIL ? day : Days.length(year, month, gregorian) + day * 7 + 7, gregorian);
                date -= Math.floorMod(Days.weekday(date) - weekday, 7);
            }
            return date * Days.DAY + time - (clock == UTC_TIME ? 0 : clock == STANDARD_TIME ? standard : wall);
        }

        boolean same(Rule other) {
            return mode == other.mode && month == other.month && day == other.day && weekday == other.weekday && time == other.time && clock == other.clock;
        }

        Rule copy() {
            try {
                return (Rule) clone();
            } catch (CloneNotSupportedException e) {
                throw new Error(e);
            }
        }

        String text(String name) {
            return "," + name + "Mode=" + mode + "," + name + "Month=" + month + "," + name + "Day=" + day + "," + name + "DayOfWeek=" + weekday + "," + name + "Time=" + time + ","
                    + name + "TimeMode=" + clock;
        }
    }

    private int rawOffset;
    private int savings = 3600000;
    private int startYear;
    private boolean daylight;
    private Rule start = new Rule();
    private Rule end = new Rule();

    public SimpleTimeZone(int rawOffset, String ID) {
        this.rawOffset = rawOffset;
        setID(ID);
    }

    public SimpleTimeZone(int rawOffset, String ID, int startMonth, int startDay, int startDayOfWeek, int startTime, int endMonth, int endDay, int endDayOfWeek, int endTime) {
        this(rawOffset, ID, startMonth, startDay, startDayOfWeek, startTime, WALL_TIME, endMonth, endDay, endDayOfWeek, endTime, WALL_TIME, 3600000);
    }

    public SimpleTimeZone(int rawOffset, String ID, int startMonth, int startDay, int startDayOfWeek, int startTime, int endMonth, int endDay, int endDayOfWeek, int endTime,
            int dstSavings) {
        this(rawOffset, ID, startMonth, startDay, startDayOfWeek, startTime, WALL_TIME, endMonth, endDay, endDayOfWeek, endTime, WALL_TIME, dstSavings);
    }

    public SimpleTimeZone(int rawOffset, String ID, int startMonth, int startDay, int startDayOfWeek, int startTime, int startTimeMode, int endMonth, int endDay, int endDayOfWeek,
            int endTime, int endTimeMode, int dstSavings) {
        this(rawOffset, ID);
        start.set(startMonth, startDay, startDayOfWeek, startTime, startTimeMode);
        end.set(endMonth, endDay, endDayOfWeek, endTime, endTimeMode);
        savings = dstSavings;
        check(start, "start");
        check(end, "end");
        if (dstSavings <= 0) throw new IllegalArgumentException("Illegal daylight saving value: " + dstSavings);
    }

    private void check(Rule rule, String name) {
        daylight = start.day != 0 && end.day != 0;
        rule.check(name);
    }

    public void setStartYear(int year) {
        startYear = year;
    }

    public void setStartRule(int startMonth, int startDay, int startDayOfWeek, int startTime) {
        start.set(startMonth, startDay, startDayOfWeek, startTime, WALL_TIME);
        check(start, "start");
    }

    public void setStartRule(int startMonth, int startDay, int startTime) {
        setStartRule(startMonth, startDay, 0, startTime);
    }

    public void setStartRule(int startMonth, int startDay, int startDayOfWeek, int startTime, boolean after) {
        setStartRule(startMonth, after ? startDay : -startDay, -startDayOfWeek, startTime);
    }

    public void setEndRule(int endMonth, int endDay, int endDayOfWeek, int endTime) {
        end.set(endMonth, endDay, endDayOfWeek, endTime, WALL_TIME);
        check(end, "end");
    }

    public void setEndRule(int endMonth, int endDay, int endTime) {
        setEndRule(endMonth, endDay, 0, endTime);
    }

    public void setEndRule(int endMonth, int endDay, int endDayOfWeek, int endTime, boolean after) {
        setEndRule(endMonth, after ? endDay : -endDay, -endDayOfWeek, endTime);
    }

    public int getOffset(long date) {
        if (!daylight) return rawOffset;
        long day = Math.floorDiv(date + rawOffset, (long) Days.DAY);
        boolean gregorian = date >= Days.CHANGE * Days.DAY;
        long[] parts = new long[3];
        Days.date(day, gregorian, parts);
        return parts[0] >= startYear && summer(date, parts[0], gregorian) ? rawOffset + savings : rawOffset;
    }

    private boolean summer(long date, long year, boolean gregorian) {
        long from = start(year, gregorian);
        long until = end(year, gregorian);
        if (from <= until) return date >= from && date < until;
        if (date < until) return date >= start(year - 1, gregorian);
        return date >= from && date < end(year + 1, gregorian);
    }

    private long start(long year, boolean gregorian) {
        return start.in(year, gregorian, rawOffset, rawOffset);
    }

    private long end(long year, boolean gregorian) {
        return end.in(year, gregorian, rawOffset, rawOffset + savings);
    }

    public int getOffset(int era, int year, int month, int day, int dayOfWeek, int millis) {
        if (era != 0 && era != 1) throw new IllegalArgumentException("Illegal era " + era);
        int y = era == 0 ? 1 - year : year;
        if (month < 0 || month > 11 || day < 1 || day > Days.length(y, month, y > 1582) || dayOfWeek < 1 || dayOfWeek > 7 || millis < 0 || millis >= Days.DAY)
            throw new IllegalArgumentException();
        if (!daylight || y < startYear || era != 1) return rawOffset;
        long rest = millis - rawOffset;
        boolean gregorian = Days.of(y, month, day, true) * Days.DAY + rest >= Days.CHANGE * Days.DAY;
        long date = Days.of(y, month, day, gregorian) * Days.DAY + rest;
        return summer(date, y, gregorian) ? rawOffset + savings : rawOffset;
    }

    public int getRawOffset() {
        return rawOffset;
    }

    public void setRawOffset(int offsetMillis) {
        rawOffset = offsetMillis;
    }

    public void setDSTSavings(int millisSavedDuringDST) {
        if (millisSavedDuringDST <= 0) throw new IllegalArgumentException("Illegal daylight saving value: " + millisSavedDuringDST);
        savings = millisSavedDuringDST;
    }

    public int getDSTSavings() {
        return daylight ? savings : 0;
    }

    public boolean useDaylightTime() {
        return daylight;
    }

    public boolean observesDaylightTime() {
        return daylight;
    }

    public boolean inDaylightTime(Date date) {
        return getOffset(date.getTime()) != rawOffset;
    }

    public Object clone() {
        SimpleTimeZone zone = (SimpleTimeZone) super.clone();
        zone.start = start.copy();
        zone.end = end.copy();
        return zone;
    }

    public synchronized int hashCode() {
        int hash = (getID().hashCode() * 31 + rawOffset) * 31 + Boolean.hashCode(daylight);
        if (!daylight) return hash;
        for (Rule rule : new Rule[] {start, end}) hash = (((hash * 31 + rule.month) * 31 + rule.day) * 31 + rule.weekday) * 31 + rule.time;
        return hash;
    }

    public boolean equals(Object obj) {
        return this == obj || obj instanceof SimpleTimeZone && getID().equals(((SimpleTimeZone) obj).getID()) && hasSameRules((SimpleTimeZone) obj);
    }

    public boolean hasSameRules(TimeZone other) {
        if (this == other) return true;
        if (!(other instanceof SimpleTimeZone)) return false;
        SimpleTimeZone zone = (SimpleTimeZone) other;
        return rawOffset == zone.rawOffset && daylight == zone.daylight && (!daylight || savings == zone.savings && startYear == zone.startYear && start.same(zone.start) && end.same(zone.end));
    }

    public String toString() {
        return getClass().getName() + "[id=" + getID() + ",offset=" + rawOffset + ",dstSavings=" + savings + ",useDaylight=" + daylight + ",startYear=" + startYear
                + start.text("start") + end.text("end") + "]";
    }
}
