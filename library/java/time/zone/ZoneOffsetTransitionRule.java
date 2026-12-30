package java.time.zone;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.Year;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.Objects;

public final class ZoneOffsetTransitionRule implements Serializable {
    private static final long serialVersionUID = 1;

    private final Month month;
    private final byte dom;
    private final DayOfWeek dow;
    private final LocalTime time;
    private final boolean timeEndOfDay;
    private final TimeDefinition timeDefinition;
    private final ZoneOffset standardOffset;
    private final ZoneOffset offsetBefore;
    private final ZoneOffset offsetAfter;

    ZoneOffsetTransitionRule(Month month, int dayOfMonthIndicator, DayOfWeek dayOfWeek, LocalTime time, boolean timeEndOfDay, TimeDefinition timeDefnition, ZoneOffset standardOffset, ZoneOffset offsetBefore, ZoneOffset offsetAfter) {
        this.month = month;
        dom = (byte) dayOfMonthIndicator;
        dow = dayOfWeek;
        this.time = time;
        this.timeEndOfDay = timeEndOfDay;
        timeDefinition = timeDefnition;
        this.standardOffset = standardOffset;
        this.offsetBefore = offsetBefore;
        this.offsetAfter = offsetAfter;
    }

    public static ZoneOffsetTransitionRule of(Month month, int dayOfMonthIndicator, DayOfWeek dayOfWeek, LocalTime time, boolean timeEndOfDay, TimeDefinition timeDefnition, ZoneOffset standardOffset, ZoneOffset offsetBefore, ZoneOffset offsetAfter) {
        Objects.requireNonNull(month, "month");
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(timeDefnition, "timeDefnition");
        Objects.requireNonNull(standardOffset, "standardOffset");
        Objects.requireNonNull(offsetBefore, "offsetBefore");
        Objects.requireNonNull(offsetAfter, "offsetAfter");
        if (dayOfMonthIndicator < -28 || dayOfMonthIndicator > 31 || dayOfMonthIndicator == 0) throw new IllegalArgumentException("Day of month indicator must be between -28 and 31 inclusive excluding zero");
        if (timeEndOfDay && !time.equals(LocalTime.MIDNIGHT)) throw new IllegalArgumentException("Time must be midnight when end of day flag is true");
        if (time.getNano() != 0) throw new IllegalArgumentException("Time's nano-of-second must be zero");
        return new ZoneOffsetTransitionRule(month, dayOfMonthIndicator, dayOfWeek, time, timeEndOfDay, timeDefnition, standardOffset, offsetBefore, offsetAfter);
    }

    public Month getMonth() {
        return month;
    }

    public int getDayOfMonthIndicator() {
        return dom;
    }

    public DayOfWeek getDayOfWeek() {
        return dow;
    }

    public LocalTime getLocalTime() {
        return time;
    }

    public boolean isMidnightEndOfDay() {
        return timeEndOfDay;
    }

    public TimeDefinition getTimeDefinition() {
        return timeDefinition;
    }

    public ZoneOffset getStandardOffset() {
        return standardOffset;
    }

    public ZoneOffset getOffsetBefore() {
        return offsetBefore;
    }

    public ZoneOffset getOffsetAfter() {
        return offsetAfter;
    }

    public ZoneOffsetTransition createTransition(int year) {
        LocalDate date;
        if (dom < 0) {
            date = LocalDate.of(year, month, month.length(Year.isLeap(year)) + 1 + dom);
            if (dow != null) date = date.with(TemporalAdjusters.previousOrSame(dow));
        } else {
            date = LocalDate.of(year, month, dom);
            if (dow != null) date = date.with(TemporalAdjusters.nextOrSame(dow));
        }
        if (timeEndOfDay) date = date.plusDays(1);
        return new ZoneOffsetTransition(timeDefinition.createDateTime(LocalDateTime.of(date, time), standardOffset, offsetBefore), offsetBefore, offsetAfter);
    }

    public boolean equals(Object otherRule) {
        if (!(otherRule instanceof ZoneOffsetTransitionRule)) return false;
        ZoneOffsetTransitionRule other = (ZoneOffsetTransitionRule) otherRule;
        return month == other.month && dom == other.dom && dow == other.dow && timeDefinition == other.timeDefinition && timeEndOfDay == other.timeEndOfDay
                && time.equals(other.time) && standardOffset.equals(other.standardOffset) && offsetBefore.equals(other.offsetBefore) && offsetAfter.equals(other.offsetAfter);
    }

    public int hashCode() {
        int hash = (time.toSecondOfDay() + (timeEndOfDay ? 1 : 0) << 15) + (month.ordinal() << 11) + (dom + 32 << 5) + ((dow == null ? 7 : dow.ordinal()) << 2) + timeDefinition.ordinal();
        return hash ^ standardOffset.hashCode() ^ offsetBefore.hashCode() ^ offsetAfter.hashCode();
    }

    public String toString() {
        StringBuilder text = new StringBuilder("TransitionRule[").append(offsetBefore.compareTo(offsetAfter) > 0 ? "Gap " : "Overlap ").append(offsetBefore).append(" to ").append(offsetAfter).append(", ");
        if (dow == null) text.append(month.name()).append(' ').append(dom);
        else if (dom == -1) text.append(dow.name()).append(" on or before last day of ").append(month.name());
        else if (dom < 0) text.append(dow.name()).append(" on or before last day minus ").append(-dom - 1).append(" of ").append(month.name());
        else text.append(dow.name()).append(" on or after ").append(month.name()).append(' ').append(dom);
        return text.append(" at ").append(timeEndOfDay ? "24:00" : time.toString()).append(' ').append(timeDefinition).append(", standard offset ").append(standardOffset).append(']').toString();
    }

    public enum TimeDefinition {
        UTC,
        WALL,
        STANDARD;

        public LocalDateTime createDateTime(LocalDateTime dateTime, ZoneOffset standardOffset, ZoneOffset wallOffset) {
            if (this == WALL) return dateTime;
            return dateTime.plusSeconds(wallOffset.getTotalSeconds() - (this == UTC ? 0 : standardOffset.getTotalSeconds()));
        }
    }

    private Object writeReplace() {
        return new Ser(Ser.TRANSITION_RULE, this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization via serialization delegate");
    }
}
