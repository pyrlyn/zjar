package java.time.zone;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.io.Serializable;
import java.io.StreamCorruptedException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.Month;
import java.time.ZoneOffset;
import java.time.zone.ZoneOffsetTransitionRule.TimeDefinition;

/** What a stream of objects has for each class of this package: a byte for the class, then its numbers. */
final class Ser implements Externalizable {
    private static final long serialVersionUID = -8885321777449118786L;
    static final byte RULES = 1, TRANSITION = 2, TRANSITION_RULE = 3;

    /** Where the times begin that have three bytes, each for a quarter of an hour. */
    private static final long FIRST = -4575744000L;
    private static final int QUARTER = 900, HOUR = 3600, HALF = 1800;

    private byte type;
    private Serializable object;

    /** For the stream. */
    public Ser() {
    }

    Ser(byte type, Serializable object) {
        this.type = type;
        this.object = object;
    }

    public void writeExternal(ObjectOutput out) throws IOException {
        out.writeByte(type);
        switch (type) {
            case RULES -> ((ZoneRules) object).write(out);
            case TRANSITION -> {
                ZoneOffsetTransition it = (ZoneOffsetTransition) object;
                writeTime(out, it.toEpochSecond());
                writeOffset(out, it.getOffsetBefore());
                writeOffset(out, it.getOffsetAfter());
            }
            default -> writeRule(out, (ZoneOffsetTransitionRule) object);
        }
    }

    public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
        type = in.readByte();
        object = switch (type) {
            case RULES -> ZoneRules.read(in);
            case TRANSITION -> {
                long time = readTime(in);
                ZoneOffset before = readOffset(in), after = readOffset(in);
                if (before.equals(after)) throw new IllegalArgumentException("Offsets must not be equal");
                yield new ZoneOffsetTransition(time, before, after);
            }
            case TRANSITION_RULE -> readRule(in);
            default -> throw new StreamCorruptedException("Unknown serialized type");
        };
    }

    private Object readResolve() {
        return object;
    }

    static void writeOffset(DataOutput out, ZoneOffset it) throws IOException {
        int seconds = it.getTotalSeconds();
        boolean quarters = seconds % QUARTER == 0;
        out.writeByte(quarters ? seconds / QUARTER : 127);
        if (!quarters) out.writeInt(seconds);
    }

    static ZoneOffset readOffset(DataInput in) throws IOException {
        int quarters = in.readByte();
        return ZoneOffset.ofTotalSeconds(quarters == 127 ? in.readInt() : quarters * QUARTER);
    }

    static void writeTime(DataOutput out, long time) throws IOException {
        if (time >= FIRST && time < 10413792000L && time % QUARTER == 0) {
            int quarters = (int) ((time - FIRST) / QUARTER);
            out.writeByte(quarters >> 16);
            out.writeShort(quarters);
        } else {
            out.writeByte(255);
            out.writeLong(time);
        }
    }

    static long readTime(DataInput in) throws IOException {
        int high = in.readUnsignedByte();
        if (high == 255) return in.readLong();
        return (long) (high << 16 | in.readUnsignedShort()) * QUARTER + FIRST;
    }

    /** 0, 1 or 2 half hours, or 3 for any other number of seconds. */
    private static int halves(int seconds) {
        return seconds == 0 || seconds == HALF || seconds == HOUR ? seconds / HALF : 3;
    }

    static void writeRule(DataOutput out, ZoneOffsetTransitionRule it) throws IOException {
        int time = it.isMidnightEndOfDay() ? 24 * HOUR : it.getLocalTime().toSecondOfDay();
        int standard = it.getStandardOffset().getTotalSeconds();
        int before = it.getOffsetBefore().getTotalSeconds(), after = it.getOffsetAfter().getTotalSeconds();
        int hour = time % HOUR == 0 ? time / HOUR : 31;
        int quarters = standard % QUARTER == 0 ? standard / QUARTER + 128 : 255;
        int first = halves(before - standard), second = halves(after - standard);
        DayOfWeek day = it.getDayOfWeek();
        out.writeInt(it.getMonth().getValue() << 28 | it.getDayOfMonthIndicator() + 32 << 22 | (day == null ? 0 : day.getValue()) << 19
            | hour << 14 | it.getTimeDefinition().ordinal() << 12 | quarters << 4 | first << 2 | second);
        if (hour == 31) out.writeInt(time);
        if (quarters == 255) out.writeInt(standard);
        if (first == 3) out.writeInt(before);
        if (second == 3) out.writeInt(after);
    }

    static ZoneOffsetTransitionRule readRule(DataInput in) throws IOException {
        int bits = in.readInt();
        int day = bits >> 19 & 7, hour = bits >> 14 & 31, quarters = bits >> 4 & 255, first = bits >> 2 & 3, second = bits & 3;
        Month month = Month.of(bits >>> 28);
        DayOfWeek weekday = day == 0 ? null : DayOfWeek.of(day);
        TimeDefinition definition = TimeDefinition.values()[bits >> 12 & 3];
        LocalTime time = hour == 31 ? LocalTime.ofSecondOfDay(in.readInt()) : LocalTime.of(hour % 24, 0);
        ZoneOffset standard = ZoneOffset.ofTotalSeconds(quarters == 255 ? in.readInt() : (quarters - 128) * QUARTER);
        ZoneOffset before = ZoneOffset.ofTotalSeconds(first == 3 ? in.readInt() : standard.getTotalSeconds() + first * HALF);
        ZoneOffset after = ZoneOffset.ofTotalSeconds(second == 3 ? in.readInt() : standard.getTotalSeconds() + second * HALF);
        return ZoneOffsetTransitionRule.of(month, (bits >> 22 & 63) - 32, weekday, time, hour == 24, definition, standard, before, after);
    }
}
