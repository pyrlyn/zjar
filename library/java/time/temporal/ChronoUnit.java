package java.time.temporal;

import java.time.Duration;

public enum ChronoUnit implements TemporalUnit {
    NANOS("Nanos", 0, 1),
    MICROS("Micros", 0, 1000),
    MILLIS("Millis", 0, 1000_000),
    SECONDS("Seconds", 1, 0),
    MINUTES("Minutes", 60, 0),
    HOURS("Hours", 3600, 0),
    HALF_DAYS("HalfDays", 43200, 0),
    DAYS("Days", 86400, 0),
    WEEKS("Weeks", 7 * 86400, 0),
    /** A year has 365.2425 days. */
    MONTHS("Months", 31556952 / 12, 0),
    YEARS("Years", 31556952, 0),
    DECADES("Decades", 31556952 * 10L, 0),
    CENTURIES("Centuries", 31556952 * 100L, 0),
    MILLENNIA("Millennia", 31556952 * 1000L, 0),
    ERAS("Eras", 31556952 * 1000_000_000L, 0),
    FOREVER("Forever", Long.MAX_VALUE, 999_999_999);

    private final String text;
    private final Duration duration;

    ChronoUnit(String text, long seconds, long nanos) {
        this.text = text;
        duration = Duration.ofSeconds(seconds, nanos);
    }

    public Duration getDuration() {
        return duration;
    }

    public boolean isDurationEstimated() {
        return ordinal() >= DAYS.ordinal();
    }

    public boolean isDateBased() {
        return ordinal() >= DAYS.ordinal() && this != FOREVER;
    }

    public boolean isTimeBased() {
        return ordinal() < DAYS.ordinal();
    }

    public boolean isSupportedBy(Temporal temporal) {
        return temporal.isSupported(this);
    }

    @SuppressWarnings("unchecked")
    public <R extends Temporal> R addTo(R temporal, long amount) {
        return (R) temporal.plus(amount, this);
    }

    public long between(Temporal temporal1Inclusive, Temporal temporal2Exclusive) {
        return temporal1Inclusive.until(temporal2Exclusive, this);
    }

    public String toString() {
        return text;
    }
}
