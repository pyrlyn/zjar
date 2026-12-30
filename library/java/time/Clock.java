package java.time;

import java.io.Serializable;
import java.util.Objects;

public abstract class Clock implements InstantSource {
    protected Clock() {}

    /** Microseconds since 1970. */
    private static native long micros();

    static Instant now() {
        long micros = micros();
        return Instant.ofEpochSecond(micros / 1000_000, micros % 1000_000 * 1000);
    }

    public static Clock systemUTC() {
        return SystemClock.UTC;
    }

    public static Clock systemDefaultZone() {
        return new SystemClock(ZoneId.systemDefault());
    }

    public static Clock system(ZoneId zone) {
        Objects.requireNonNull(zone, "zone");
        return zone == ZoneOffset.UTC ? SystemClock.UTC : new SystemClock(zone);
    }

    public static Clock tickMillis(ZoneId zone) {
        return new TickClock(system(zone), 1000_000);
    }

    public static Clock tickSeconds(ZoneId zone) {
        return new TickClock(system(zone), LocalTime.BILLION);
    }

    public static Clock tickMinutes(ZoneId zone) {
        return new TickClock(system(zone), 60 * LocalTime.BILLION);
    }

    public static Clock tick(Clock baseClock, Duration tickDuration) {
        Objects.requireNonNull(baseClock, "baseClock");
        Objects.requireNonNull(tickDuration, "tickDuration");
        if (tickDuration.isNegative()) throw new IllegalArgumentException("Tick duration must not be negative");
        long nanos = tickDuration.toNanos();
        if (nanos % 1000_000 != 0 && LocalTime.BILLION % nanos != 0) throw new IllegalArgumentException("Invalid tick duration");
        return nanos <= 1 ? baseClock : new TickClock(baseClock, nanos);
    }

    public static Clock fixed(Instant fixedInstant, ZoneId zone) {
        Objects.requireNonNull(fixedInstant, "fixedInstant");
        Objects.requireNonNull(zone, "zone");
        return new FixedClock(fixedInstant, zone);
    }

    public static Clock offset(Clock baseClock, Duration offsetDuration) {
        Objects.requireNonNull(baseClock, "baseClock");
        Objects.requireNonNull(offsetDuration, "offsetDuration");
        return offsetDuration.equals(Duration.ZERO) ? baseClock : new OffsetClock(baseClock, offsetDuration);
    }

    public abstract ZoneId getZone();

    public abstract Clock withZone(ZoneId zone);

    public long millis() {
        return instant().toEpochMilli();
    }

    public abstract Instant instant();

    public boolean equals(Object obj) {
        return super.equals(obj);
    }

    public int hashCode() {
        return super.hashCode();
    }

    static final class SystemInstantSource implements InstantSource, Serializable {
        private static final long serialVersionUID = 1;

        static final SystemInstantSource INSTANCE = new SystemInstantSource();

        public long millis() {
            return System.currentTimeMillis();
        }

        public Instant instant() {
            return now();
        }

        public Clock withZone(ZoneId zone) {
            return system(zone);
        }

        public boolean equals(Object obj) {
            return obj instanceof SystemInstantSource;
        }

        public int hashCode() {
            return SystemInstantSource.class.hashCode();
        }

        public String toString() {
            return "SystemInstantSource";
        }

        private Object readResolve() {
            return INSTANCE;
        }
    }

    static final class SystemClock extends Clock implements Serializable {
        private static final long serialVersionUID = 1;

        static final SystemClock UTC = new SystemClock(ZoneOffset.UTC);

        private final ZoneId zone;

        SystemClock(ZoneId zone) {
            this.zone = zone;
        }

        public ZoneId getZone() {
            return zone;
        }

        public Clock withZone(ZoneId zone) {
            return zone.equals(this.zone) ? this : new SystemClock(zone);
        }

        public long millis() {
            return System.currentTimeMillis();
        }

        public Instant instant() {
            return now();
        }

        public boolean equals(Object obj) {
            return obj instanceof SystemClock && zone.equals(((SystemClock) obj).zone);
        }

        public int hashCode() {
            return zone.hashCode() + 1;
        }

        public String toString() {
            return "SystemClock[" + zone + "]";
        }
    }

    static final class FixedClock extends Clock implements Serializable {
        private static final long serialVersionUID = 1;

        private final Instant instant;
        private final ZoneId zone;

        FixedClock(Instant fixedInstant, ZoneId zone) {
            instant = fixedInstant;
            this.zone = zone;
        }

        public ZoneId getZone() {
            return zone;
        }

        public Clock withZone(ZoneId zone) {
            return zone.equals(this.zone) ? this : new FixedClock(instant, zone);
        }

        public Instant instant() {
            return instant;
        }

        public boolean equals(Object obj) {
            return obj instanceof FixedClock && instant.equals(((FixedClock) obj).instant) && zone.equals(((FixedClock) obj).zone);
        }

        public int hashCode() {
            return instant.hashCode() ^ zone.hashCode();
        }

        public String toString() {
            return "FixedClock[" + instant + "," + zone + "]";
        }
    }

    static final class OffsetClock extends Clock implements Serializable {
        private static final long serialVersionUID = 1;

        private final Clock baseClock;
        private final Duration offset;

        OffsetClock(Clock baseClock, Duration offset) {
            this.baseClock = baseClock;
            this.offset = offset;
        }

        public ZoneId getZone() {
            return baseClock.getZone();
        }

        public Clock withZone(ZoneId zone) {
            return zone.equals(baseClock.getZone()) ? this : new OffsetClock(baseClock.withZone(zone), offset);
        }

        public long millis() {
            return Math.addExact(baseClock.millis(), offset.toMillis());
        }

        public Instant instant() {
            return baseClock.instant().plus(offset);
        }

        public boolean equals(Object obj) {
            return obj instanceof OffsetClock && baseClock.equals(((OffsetClock) obj).baseClock) && offset.equals(((OffsetClock) obj).offset);
        }

        public int hashCode() {
            return baseClock.hashCode() ^ offset.hashCode();
        }

        public String toString() {
            return "OffsetClock[" + baseClock + "," + offset + "]";
        }
    }

    static final class TickClock extends Clock implements Serializable {
        private static final long serialVersionUID = 1;

        private final Clock baseClock;
        private final long tickNanos;

        TickClock(Clock baseClock, long tickNanos) {
            this.baseClock = baseClock;
            this.tickNanos = tickNanos;
        }

        public ZoneId getZone() {
            return baseClock.getZone();
        }

        public Clock withZone(ZoneId zone) {
            return zone.equals(baseClock.getZone()) ? this : new TickClock(baseClock.withZone(zone), tickNanos);
        }

        public long millis() {
            long millis = baseClock.millis();
            return millis - Math.floorMod(millis, Math.max(tickNanos / 1000_000, 1));
        }

        public Instant instant() {
            if (tickNanos % 1000_000 == 0) return Instant.ofEpochMilli(millis());
            Instant instant = baseClock.instant();
            return instant.minusNanos(Math.floorMod(instant.getNano(), tickNanos));
        }

        public boolean equals(Object obj) {
            return obj instanceof TickClock && tickNanos == ((TickClock) obj).tickNanos && baseClock.equals(((TickClock) obj).baseClock);
        }

        public int hashCode() {
            return baseClock.hashCode() ^ Long.hashCode(tickNanos);
        }

        public String toString() {
            return "TickClock[" + baseClock + "," + Duration.ofNanos(tickNanos) + "]";
        }
    }

    static final class SourceClock extends Clock implements Serializable {
        private static final long serialVersionUID = 1;

        private final InstantSource baseSource;
        private final ZoneId zone;

        SourceClock(InstantSource baseSource, ZoneId zone) {
            this.baseSource = baseSource;
            this.zone = zone;
        }

        public ZoneId getZone() {
            return zone;
        }

        public Clock withZone(ZoneId zone) {
            return zone.equals(this.zone) ? this : new SourceClock(baseSource, zone);
        }

        public long millis() {
            return baseSource.millis();
        }

        public Instant instant() {
            return baseSource.instant();
        }

        public boolean equals(Object obj) {
            return obj instanceof SourceClock && zone.equals(((SourceClock) obj).zone) && baseSource.equals(((SourceClock) obj).baseSource);
        }

        public int hashCode() {
            return baseSource.hashCode() ^ zone.hashCode();
        }

        public String toString() {
            return "SourceClock[" + baseSource + "," + zone + "]";
        }
    }
}
