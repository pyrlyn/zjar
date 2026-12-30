package java.time.zone;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class ZoneRules implements Serializable {
    private static final long serialVersionUID = 1;

    private static final long[] NO_TIMES = {};
    private static final ZoneOffsetTransitionRule[] NO_RULES = {};

    /** Between two times there is the offset between them, so there is always one offset more. */
    private final long[] standardTransitions;
    private final ZoneOffset[] standardOffsets;
    private final long[] savingsInstantTransitions;
    private final ZoneOffset[] wallOffsets;
    /** For the years after the last of the times. */
    private final ZoneOffsetTransitionRule[] lastRules;

    private ZoneRules(long[] standardTransitions, ZoneOffset[] standardOffsets, long[] savingsInstantTransitions, ZoneOffset[] wallOffsets, ZoneOffsetTransitionRule[] lastRules) {
        this.standardTransitions = standardTransitions;
        this.standardOffsets = standardOffsets;
        this.savingsInstantTransitions = savingsInstantTransitions;
        this.wallOffsets = wallOffsets;
        this.lastRules = lastRules;
    }

    public static ZoneRules of(ZoneOffset baseStandardOffset, ZoneOffset baseWallOffset, List<ZoneOffsetTransition> standardOffsetTransitionList, List<ZoneOffsetTransition> transitionList, List<ZoneOffsetTransitionRule> lastRules) {
        Objects.requireNonNull(baseStandardOffset, "baseStandardOffset");
        Objects.requireNonNull(baseWallOffset, "baseWallOffset");
        Objects.requireNonNull(standardOffsetTransitionList, "standardOffsetTransitionList");
        Objects.requireNonNull(transitionList, "transitionList");
        Objects.requireNonNull(lastRules, "lastRules");
        if (lastRules.size() > 16) throw new IllegalArgumentException("Too many transition rules");
        return new ZoneRules(times(standardOffsetTransitionList), offsets(baseStandardOffset, standardOffsetTransitionList), times(transitionList), offsets(baseWallOffset, transitionList), lastRules.toArray(new ZoneOffsetTransitionRule[0]));
    }

    private static long[] times(List<ZoneOffsetTransition> list) {
        long[] times = new long[list.size()];
        for (int i = 0; i < times.length; i++) times[i] = list.get(i).toEpochSecond();
        return times;
    }

    private static ZoneOffset[] offsets(ZoneOffset first, List<ZoneOffsetTransition> list) {
        ZoneOffset[] offsets = new ZoneOffset[list.size() + 1];
        offsets[0] = first;
        for (int i = 1; i < offsets.length; i++) offsets[i] = list.get(i - 1).getOffsetAfter();
        return offsets;
    }

    public static ZoneRules of(ZoneOffset offset) {
        Objects.requireNonNull(offset, "offset");
        ZoneOffset[] offsets = {offset};
        return new ZoneRules(NO_TIMES, offsets, NO_TIMES, offsets, NO_RULES);
    }

    /** What scripts/ZoneTable.java writes. */
    private static final class Reader {
        final String text;
        int at;

        Reader(String text) {
            this.text = text;
        }

        long number() {
            long value = 0;
            for (int shift = 0; ; shift += 5) {
                int bits = text.charAt(at++) - '0';
                value |= (long) (bits & 31) << shift;
                if (bits < 32) return value >>> 1 ^ -(value & 1);
            }
        }

        ZoneOffset offset() {
            return ZoneOffset.ofTotalSeconds((int) number());
        }

        /** Gives the offsets too, of which the first is in `offsets`. */
        long[] times(ZoneOffset[][] offsets) {
            ZoneOffset first = offset();
            long[] times = new long[(int) number()];
            offsets[0] = new ZoneOffset[times.length + 1];
            offsets[0][0] = first;
            long time = 0;
            for (int i = 0; i < times.length; i++) {
                time += number();
                times[i] = time;
                offsets[0][i + 1] = offset();
            }
            return times;
        }

        ZoneOffsetTransitionRule rule() {
            Month month = Month.of((int) number());
            int day = (int) number();
            int week = (int) number();
            long time = number();
            ZoneOffsetTransitionRule.TimeDefinition definition = ZoneOffsetTransitionRule.TimeDefinition.values()[(int) number()];
            return new ZoneOffsetTransitionRule(month, day, week == 0 ? null : DayOfWeek.of(week), LocalTime.ofSecondOfDay(time % 86400), time == 86400, definition, offset(), offset(), offset());
        }
    }

    static ZoneRules read(String text) {
        Reader in = new Reader(text);
        ZoneOffset[][] standard = new ZoneOffset[1][];
        ZoneOffset[][] wall = new ZoneOffset[1][];
        long[] standardTimes = in.times(standard);
        long[] times = in.times(wall);
        ZoneOffsetTransitionRule[] rules = new ZoneOffsetTransitionRule[(int) in.number()];
        for (int i = 0; i < rules.length; i++) rules[i] = in.rule();
        return new ZoneRules(standardTimes, standard[0], times, wall[0], rules);
    }

    public boolean isFixedOffset() {
        return standardTransitions.length == 0 && savingsInstantTransitions.length == 0 && lastRules.length == 0 && standardOffsets[0].equals(wallOffsets[0]);
    }

    private ZoneOffsetTransition transition(int i) {
        return new ZoneOffsetTransition(savingsInstantTransitions[i], wallOffsets[i], wallOffsets[i + 1]);
    }

    /** Whether the last rules count at that time. */
    private boolean late(long epochSecond) {
        int count = savingsInstantTransitions.length;
        return lastRules.length > 0 && count > 0 && epochSecond > savingsInstantTransitions[count - 1];
    }

    private ZoneOffset last() {
        return wallOffsets[wallOffsets.length - 1];
    }

    private static int year(long epochSecond, ZoneOffset offset) {
        long day = Math.floorDiv(epochSecond + offset.getTotalSeconds(), 86400);
        return LocalDate.ofEpochDay(Math.min(Math.max(day, LocalDate.MIN.toEpochDay()), LocalDate.MAX.toEpochDay())).getYear();
    }

    /** The place of the offset at that time. */
    private static int place(long[] times, long epochSecond) {
        int at = Arrays.binarySearch(times, epochSecond);
        return at < 0 ? -at - 1 : at + 1;
    }

    public ZoneOffset getOffset(Instant instant) {
        if (savingsInstantTransitions.length == 0) return wallOffsets[0];
        long second = instant.getEpochSecond();
        if (!late(second)) return wallOffsets[place(savingsInstantTransitions, second)];
        int year = year(second, last());
        ZoneOffset offset = last();
        for (ZoneOffsetTransitionRule rule : lastRules) {
            ZoneOffsetTransition trans = rule.createTransition(year);
            if (second < trans.toEpochSecond()) return trans.getOffsetBefore();
            offset = trans.getOffsetAfter();
        }
        return offset;
    }

    public ZoneOffset getOffset(LocalDateTime localDateTime) {
        ZoneOffsetTransition trans = getTransition(localDateTime);
        return trans == null ? offset(localDateTime) : trans.getOffsetBefore();
    }

    public List<ZoneOffset> getValidOffsets(LocalDateTime localDateTime) {
        ZoneOffsetTransition trans = getTransition(localDateTime);
        return trans == null ? List.of(offset(localDateTime)) : trans.getValidOffsets();
    }

    /**
     * -1 before the time that `trans` skips or repeats, 1 after it. `local` is
     * the seconds from 1970 at the place itself.
     */
    private static int side(long local, long epochSecond, ZoneOffset before, ZoneOffset after) {
        long old = epochSecond + before.getTotalSeconds();
        long now = epochSecond + after.getTotalSeconds();
        return local < Math.min(old, now) ? -1 : local >= Math.max(old, now) ? 1 : 0;
    }

    /** The first transition that is not before the local time, or how many there are. */
    private int search(long local) {
        int low = 0;
        int high = savingsInstantTransitions.length;
        while (low < high) {
            int middle = low + high >>> 1;
            if (side(local, savingsInstantTransitions[middle], wallOffsets[middle], wallOffsets[middle + 1]) > 0) low = middle + 1;
            else high = middle;
        }
        return low;
    }

    private static long local(LocalDateTime dateTime) {
        return dateTime.toEpochSecond(ZoneOffset.UTC);
    }

    /** At a time that is not in a transition. */
    private ZoneOffset offset(LocalDateTime dateTime) {
        long local = local(dateTime);
        int at = search(local);
        if (at < savingsInstantTransitions.length || lastRules.length == 0) return wallOffsets[at];
        ZoneOffset offset = last();
        for (ZoneOffsetTransitionRule rule : lastRules) {
            ZoneOffsetTransition trans = rule.createTransition(dateTime.getYear());
            if (side(local, trans.toEpochSecond(), trans.getOffsetBefore(), trans.getOffsetAfter()) < 0) return trans.getOffsetBefore();
            offset = trans.getOffsetAfter();
        }
        return offset;
    }

    public ZoneOffsetTransition getTransition(LocalDateTime localDateTime) {
        if (savingsInstantTransitions.length == 0) return null;
        long local = local(localDateTime);
        int at = search(local);
        if (at < savingsInstantTransitions.length) return side(local, savingsInstantTransitions[at], wallOffsets[at], wallOffsets[at + 1]) == 0 ? transition(at) : null;
        for (ZoneOffsetTransitionRule rule : lastRules) {
            ZoneOffsetTransition trans = rule.createTransition(localDateTime.getYear());
            if (side(local, trans.toEpochSecond(), trans.getOffsetBefore(), trans.getOffsetAfter()) == 0) return trans;
        }
        return null;
    }

    public ZoneOffset getStandardOffset(Instant instant) {
        return standardOffsets[place(standardTransitions, instant.getEpochSecond())];
    }

    public Duration getDaylightSavings(Instant instant) {
        return Duration.ofSeconds(getOffset(instant).getTotalSeconds() - getStandardOffset(instant).getTotalSeconds());
    }

    public boolean isDaylightSavings(Instant instant) {
        return !getStandardOffset(instant).equals(getOffset(instant));
    }

    public boolean isValidOffset(LocalDateTime localDateTime, ZoneOffset offset) {
        return getValidOffsets(localDateTime).contains(offset);
    }

    public ZoneOffsetTransition nextTransition(Instant instant) {
        int count = savingsInstantTransitions.length;
        if (count == 0) return null;
        long second = instant.getEpochSecond();
        int at = place(savingsInstantTransitions, second);
        if (at < count) return transition(at);
        if (lastRules.length == 0) return null;
        int year = year(second, last());
        for (int i = 0; i < 2 && year + i <= Year.MAX_VALUE; i++) {
            for (ZoneOffsetTransitionRule rule : lastRules) {
                ZoneOffsetTransition trans = rule.createTransition(year + i);
                if (second < trans.toEpochSecond()) return trans;
            }
        }
        return null;
    }

    public ZoneOffsetTransition previousTransition(Instant instant) {
        int count = savingsInstantTransitions.length;
        if (count == 0) return null;
        long second = instant.getEpochSecond();
        if (instant.getNano() > 0 && second < Long.MAX_VALUE) second++;
        if (late(second)) {
            int year = year(second, last());
            int first = year(savingsInstantTransitions[count - 1], last());
            for (int y = year; y > first || y == year; y--) {
                for (int i = lastRules.length - 1; i >= 0; i--) {
                    ZoneOffsetTransition trans = lastRules[i].createTransition(y);
                    if (second > trans.toEpochSecond()) return trans;
                }
            }
        }
        int at = Arrays.binarySearch(savingsInstantTransitions, second);
        if (at < 0) at = -at - 1;
        return at == 0 ? null : transition(at - 1);
    }

    public List<ZoneOffsetTransition> getTransitions() {
        ZoneOffsetTransition[] all = new ZoneOffsetTransition[savingsInstantTransitions.length];
        for (int i = 0; i < all.length; i++) all[i] = transition(i);
        return Collections.unmodifiableList(Arrays.asList(all));
    }

    public List<ZoneOffsetTransitionRule> getTransitionRules() {
        return List.of(lastRules);
    }

    public boolean equals(Object otherRules) {
        if (!(otherRules instanceof ZoneRules)) return false;
        ZoneRules other = (ZoneRules) otherRules;
        return Arrays.equals(standardTransitions, other.standardTransitions) && Arrays.equals(standardOffsets, other.standardOffsets) && Arrays.equals(savingsInstantTransitions, other.savingsInstantTransitions) && Arrays.equals(wallOffsets, other.wallOffsets) && Arrays.equals(lastRules, other.lastRules);
    }

    public int hashCode() {
        return Arrays.hashCode(standardTransitions) ^ Arrays.hashCode(standardOffsets) ^ Arrays.hashCode(savingsInstantTransitions) ^ Arrays.hashCode(wallOffsets) ^ Arrays.hashCode(lastRules);
    }

    public String toString() {
        return "ZoneRules[currentStandardOffset=" + standardOffsets[standardOffsets.length - 1] + "]";
    }

    private Object writeReplace() {
        return new Ser(Ser.RULES, this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization via serialization delegate");
    }

    void write(DataOutput out) throws IOException {
        write(out, standardTransitions, standardOffsets);
        write(out, savingsInstantTransitions, wallOffsets);
        out.writeByte(lastRules.length);
        for (ZoneOffsetTransitionRule rule : lastRules) Ser.writeRule(out, rule);
    }

    private static void write(DataOutput out, long[] times, ZoneOffset[] offsets) throws IOException {
        out.writeInt(times.length);
        for (long time : times) Ser.writeTime(out, time);
        for (ZoneOffset offset : offsets) Ser.writeOffset(out, offset);
    }

    static ZoneRules read(DataInput in) throws IOException {
        long[] standard = readTimes(in);
        ZoneOffset[] standardOffsets = readOffsets(in, standard.length + 1);
        long[] savings = readTimes(in);
        ZoneOffset[] wallOffsets = readOffsets(in, savings.length + 1);
        ZoneOffsetTransitionRule[] rules = new ZoneOffsetTransitionRule[in.readByte()];
        for (int i = 0; i < rules.length; i++) rules[i] = Ser.readRule(in);
        return new ZoneRules(standard, standardOffsets, savings, wallOffsets, rules);
    }

    private static long[] readTimes(DataInput in) throws IOException {
        long[] times = new long[in.readInt()];
        for (int i = 0; i < times.length; i++) times[i] = Ser.readTime(in);
        return times;
    }

    private static ZoneOffset[] readOffsets(DataInput in, int count) throws IOException {
        ZoneOffset[] offsets = new ZoneOffset[count];
        for (int i = 0; i < count; i++) offsets[i] = Ser.readOffset(in);
        return offsets;
    }
}
