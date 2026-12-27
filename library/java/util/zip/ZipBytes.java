package java.util.zip;

import java.nio.file.attribute.FileTime;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.concurrent.TimeUnit;

/** Numbers and times as they stand in the headers of a ZIP file. */
final class ZipBytes {
    /** A number of 4 bytes that says that the real one stands in an extra field with 8 bytes. */
    static final long LONG = 0xFFFFFFFFL;
    /** The extra fields: with long numbers, with the times of Windows and with those of Unix. */
    static final int LONG_FIELD = 1, WINDOWS_FIELD = 10, UNIX_FIELD = 0x5455;
    /** The time of a file from before 1980, which the format cannot say. */
    static final long OLD = 1 << 21 | 1 << 16;
    /** From 1601 to 1970 in microseconds. */
    private static final long WINDOWS_EPOCH = 11644473600000000L;
    static final long NO_TIME = Long.MIN_VALUE;

    private ZipBytes() {
    }

    static long get(byte[] b, int at, int size) {
        long value = 0;
        while (size-- > 0) value = value << 8 | b[at + size] & 255;
        return value;
    }

    static int get2(byte[] b, int at) {
        return b[at] & 255 | (b[at + 1] & 255) << 8;
    }

    static void put(byte[] b, int at, int size, long value) {
        for (; size > 0; size--, value >>= 8) b[at++] = (byte) value;
    }

    static FileTime windowsTime(long time) {
        return FileTime.from(time / 10 - WINDOWS_EPOCH, TimeUnit.MICROSECONDS);
    }

    static long windowsTime(FileTime time) {
        return (time.to(TimeUnit.MICROSECONDS) + WINDOWS_EPOCH) * 10;
    }

    static FileTime unixTime(long time) {
        return FileTime.from(time, TimeUnit.SECONDS);
    }

    static long unixTime(FileTime time) {
        return time.to(TimeUnit.SECONDS);
    }

    /** The low 32 bits are those in the file. They count 2 seconds each, and the high ones have the milliseconds that are missing. */
    static long time(LocalDateTime time) {
        int year = time.getYear() - 1980;
        if (year < 0) return OLD;
        return (year << 25 | time.getMonthValue() << 21 | time.getDayOfMonth() << 16 | time.getHour() << 11 | time.getMinute() << 5 | time.getSecond() >> 1) & LONG;
    }

    static long time(long millis) {
        LocalDateTime local = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        return local.getYear() < 1980 ? OLD : time(local) + (millis % 2000 << 32);
    }

    static LocalDateTime local(long time) {
        int more = (int) (time >> 32);
        return LocalDateTime.of((int) (time >> 25 & 127) + 1980, (int) (time >> 21 & 15), (int) (time >> 16 & 31), (int) (time >> 11 & 31), (int) (time >> 5 & 63),
            (int) (time << 1 & 62) + more / 1000, more % 1000 * 1000000);
    }

    static long millis(long time) {
        long whole = time & LONG, more = time >> 32;
        int year = (int) (whole >> 25 & 127) + 1980, month = (int) (whole >> 21 & 15), day = (int) (whole >> 16 & 31);
        int hour = (int) (whole >> 11 & 31), minute = (int) (whole >> 5 & 63), second = (int) (whole << 1 & 62);
        if (month > 0 && month < 13 && day > 0 && hour < 24 && minute < 60 && second < 60) {
            try {
                LocalDateTime local = LocalDateTime.of(year, month, day, hour, minute, second);
                return local.toEpochSecond(ZoneId.systemDefault().getRules().getOffset(local)) * 1000 + more;
            } catch (DateTimeException e) {
                // The month has not so many days.
            }
        }
        return later(year, month, day, hour, minute, second) + more;
    }

    @SuppressWarnings("deprecation")
    private static long later(int year, int month, int day, int hour, int minute, int second) {
        return new Date(year - 1900, month - 1, day, hour, minute, second).getTime();
    }
}
