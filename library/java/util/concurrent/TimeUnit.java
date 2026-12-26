package java.util.concurrent;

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
}
