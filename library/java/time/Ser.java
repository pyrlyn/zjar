package java.time;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.io.Serializable;
import java.io.StreamCorruptedException;

/** What a stream of objects has for each class of this package: a byte for the class, then its numbers. */
final class Ser implements Externalizable {
    private static final long serialVersionUID = -7683839454370182990L;
    static final byte DURATION = 1, INSTANT = 2, LOCAL_DATE = 3, LOCAL_TIME = 4, LOCAL_DATE_TIME = 5, ZONED_DATE_TIME = 6, ZONE_REGION = 7,
        ZONE_OFFSET = 8, OFFSET_TIME = 9, OFFSET_DATE_TIME = 10, YEAR = 11, YEAR_MONTH = 12, MONTH_DAY = 13, PERIOD = 14;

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
            case DURATION -> {
                Duration it = (Duration) object;
                out.writeLong(it.getSeconds());
                out.writeInt(it.getNano());
            }
            case INSTANT -> {
                Instant it = (Instant) object;
                out.writeLong(it.getEpochSecond());
                out.writeInt(it.getNano());
            }
            case LOCAL_DATE -> write(out, (LocalDate) object);
            case LOCAL_TIME -> write(out, (LocalTime) object);
            case LOCAL_DATE_TIME -> write(out, (LocalDateTime) object);
            case ZONED_DATE_TIME -> {
                ZonedDateTime it = (ZonedDateTime) object;
                write(out, it.toLocalDateTime());
                write(out, it.getOffset());
                if (it.getZone() instanceof ZoneOffset offset) {
                    out.writeByte(ZONE_OFFSET);
                    write(out, offset);
                } else {
                    out.writeByte(ZONE_REGION);
                    out.writeUTF(it.getZone().getId());
                }
            }
            case ZONE_REGION -> out.writeUTF(((ZoneId) object).getId());
            case ZONE_OFFSET -> write(out, (ZoneOffset) object);
            case OFFSET_TIME -> {
                OffsetTime it = (OffsetTime) object;
                write(out, it.toLocalTime());
                write(out, it.getOffset());
            }
            case OFFSET_DATE_TIME -> {
                OffsetDateTime it = (OffsetDateTime) object;
                write(out, it.toLocalDateTime());
                write(out, it.getOffset());
            }
            case YEAR -> out.writeInt(((Year) object).getValue());
            case YEAR_MONTH -> {
                YearMonth it = (YearMonth) object;
                out.writeInt(it.getYear());
                out.writeByte(it.getMonthValue());
            }
            case MONTH_DAY -> {
                MonthDay it = (MonthDay) object;
                out.writeByte(it.getMonthValue());
                out.writeByte(it.getDayOfMonth());
            }
            default -> {
                Period it = (Period) object;
                out.writeInt(it.getYears());
                out.writeInt(it.getMonths());
                out.writeInt(it.getDays());
            }
        }
    }

    public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
        type = in.readByte();
        object = read(in, type);
    }

    private static Serializable read(ObjectInput in, byte type) throws IOException {
        return switch (type) {
            case DURATION -> Duration.ofSeconds(in.readLong(), in.readInt());
            case INSTANT -> Instant.ofEpochSecond(in.readLong(), in.readInt());
            case LOCAL_DATE -> readDate(in);
            case LOCAL_TIME -> readTime(in);
            case LOCAL_DATE_TIME -> readDateTime(in);
            case ZONED_DATE_TIME -> {
                LocalDateTime dateTime = readDateTime(in);
                ZoneOffset offset = readOffset(in);
                yield ZonedDateTime.read(dateTime, offset, (ZoneId) read(in, in.readByte()));
            }
            case ZONE_REGION -> ZoneId.of(in.readUTF(), false);
            case ZONE_OFFSET -> readOffset(in);
            case OFFSET_TIME -> OffsetTime.of(readTime(in), readOffset(in));
            case OFFSET_DATE_TIME -> OffsetDateTime.of(readDateTime(in), readOffset(in));
            case YEAR -> Year.of(in.readInt());
            case YEAR_MONTH -> YearMonth.of(in.readInt(), in.readByte());
            case MONTH_DAY -> MonthDay.of(in.readByte(), in.readByte());
            case PERIOD -> Period.of(in.readInt(), in.readInt(), in.readInt());
            default -> throw new StreamCorruptedException("Unknown serialized type");
        };
    }

    private Object readResolve() {
        return object;
    }

    private static void write(DataOutput out, LocalDate it) throws IOException {
        out.writeInt(it.getYear());
        out.writeByte(it.getMonthValue());
        out.writeByte(it.getDayOfMonth());
    }

    /** The last one that is not zero has all its bits the other way round, and none follows. */
    private static void write(DataOutput out, LocalTime it) throws IOException {
        int hour = it.getHour(), minute = it.getMinute(), second = it.getSecond(), nano = it.getNano();
        if ((minute | second | nano) == 0) {
            out.writeByte(~hour);
            return;
        }
        out.writeByte(hour);
        if ((second | nano) == 0) {
            out.writeByte(~minute);
            return;
        }
        out.writeByte(minute);
        if (nano == 0) {
            out.writeByte(~second);
            return;
        }
        out.writeByte(second);
        out.writeInt(nano);
    }

    private static void write(DataOutput out, LocalDateTime it) throws IOException {
        write(out, it.toLocalDate());
        write(out, it.toLocalTime());
    }

    /** Quarters of an hour if it has only those. */
    private static void write(DataOutput out, ZoneOffset it) throws IOException {
        int seconds = it.getTotalSeconds();
        boolean quarters = seconds % 900 == 0;
        out.writeByte(quarters ? seconds / 900 : 127);
        if (!quarters) out.writeInt(seconds);
    }

    private static LocalDate readDate(DataInput in) throws IOException {
        return LocalDate.of(in.readInt(), in.readByte(), in.readByte());
    }

    private static LocalTime readTime(DataInput in) throws IOException {
        int hour = in.readByte(), minute = 0, second = 0, nano = 0;
        if (hour < 0) {
            hour = ~hour;
        } else if ((minute = in.readByte()) < 0) {
            minute = ~minute;
        } else if ((second = in.readByte()) < 0) {
            second = ~second;
        } else {
            nano = in.readInt();
        }
        return LocalTime.of(hour, minute, second, nano);
    }

    private static LocalDateTime readDateTime(DataInput in) throws IOException {
        return LocalDateTime.of(readDate(in), readTime(in));
    }

    private static ZoneOffset readOffset(DataInput in) throws IOException {
        int quarters = in.readByte();
        return ZoneOffset.ofTotalSeconds(quarters == 127 ? in.readInt() : quarters * 900);
    }
}
