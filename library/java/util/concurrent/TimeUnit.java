package java.util.concurrent;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public enum TimeUnit {
    NANOSECONDS(1L), MICROSECONDS(1000L), MILLISECONDS(1000_000L), SECONDS(1000_000_000L), MINUTES(60_000_000_000L),
    HOURS(3600_000_000_000L), DAYS(86400_000_000_000L);

    private final long scale;

    TimeUnit(long scale) {
        this.scale = scale;
    }

    /** Towards zero, and the first or the last number if there is none for so much. */
    public long convert(long sourceDuration, TimeUnit sourceUnit) {
        long from = sourceUnit.scale, to = scale;
        if (from <= to) return sourceDuration / (to / from);
        long times = from / to;
        if (sourceDuration > Long.MAX_VALUE / times) return Long.MAX_VALUE;
        if (sourceDuration < Long.MIN_VALUE / times) return Long.MIN_VALUE;
        return sourceDuration * times;
    }

    /** As above, also for more than a long has of nanoseconds. */
    public long convert(Duration duration) {
        long seconds = duration.getSeconds();
        int nanos = duration.getNano();
        if (seconds < 0 && nanos > 0) {
            seconds++;
            nanos -= 1000_000_000;
        }
        long whole = convert(seconds, SECONDS);
        if (whole == Long.MIN_VALUE || whole == Long.MAX_VALUE) return whole;
        // Zero for a unit of a second or more.
        long sum = whole + nanos / scale;
        return seconds > 0 && sum < 0 ? Long.MAX_VALUE : seconds < 0 && sum > 0 ? Long.MIN_VALUE : sum;
    }

    public ChronoUnit toChronoUnit() {
        switch (this) {
            case NANOSECONDS: return ChronoUnit.NANOS;
            case MICROSECONDS: return ChronoUnit.MICROS;
            case MILLISECONDS: return ChronoUnit.MILLIS;
            case SECONDS: return ChronoUnit.SECONDS;
            case MINUTES: return ChronoUnit.MINUTES;
            case HOURS: return ChronoUnit.HOURS;
            default: return ChronoUnit.DAYS;
        }
    }

    public static TimeUnit of(ChronoUnit chronoUnit) {
        switch (Objects.requireNonNull(chronoUnit, "chronoUnit")) {
            case NANOS: return NANOSECONDS;
            case MICROS: return MICROSECONDS;
            case MILLIS: return MILLISECONDS;
            case SECONDS: return SECONDS;
            case MINUTES: return MINUTES;
            case HOURS: return HOURS;
            case DAYS: return DAYS;
            default: throw new IllegalArgumentException("No TimeUnit equivalent for " + chronoUnit);
        }
    }

    public long toNanos(long duration) {
        return NANOSECONDS.convert(duration, this);
    }

    public long toMicros(long duration) {
        return MICROSECONDS.convert(duration, this);
    }

    public long toMillis(long duration) {
        return MILLISECONDS.convert(duration, this);
    }

    public long toSeconds(long duration) {
        return SECONDS.convert(duration, this);
    }

    public long toMinutes(long duration) {
        return MINUTES.convert(duration, this);
    }

    public long toHours(long duration) {
        return HOURS.convert(duration, this);
    }

    public long toDays(long duration) {
        return DAYS.convert(duration, this);
    }

    private void wait(Object obj, Thread thread, long duration) throws InterruptedException {
        if (duration <= 0) return;
        long nanos = toNanos(duration);
        long millis = nanos / 1000000;
        int rest = (int) (nanos - millis * 1000000);
        if (obj != null) obj.wait(millis, rest);
        else if (thread != null) thread.join(millis, rest);
        else Thread.sleep(millis, rest);
    }

    public void timedWait(Object obj, long timeout) throws InterruptedException {
        wait(obj, null, timeout);
    }

    public void timedJoin(Thread thread, long timeout) throws InterruptedException {
        wait(null, thread, timeout);
    }

    public void sleep(long timeout) throws InterruptedException {
        wait(null, null, timeout);
    }
}
