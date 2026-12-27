package java.time.temporal;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.chrono.Chronology;

public final class TemporalQueries {
    private TemporalQueries() {}

    private abstract static class Named<R> implements TemporalQuery<R> {
        private final String name;

        Named(String name) {
            this.name = name;
        }

        public String toString() {
            return name;
        }
    }

    private static final TemporalQuery<ZoneId> ZONE_ID = new Named<>("ZoneId") {
        public ZoneId queryFrom(TemporalAccessor temporal) {
            return temporal.query(ZONE_ID);
        }
    };

    private static final TemporalQuery<Chronology> CHRONO = new Named<>("Chronology") {
        public Chronology queryFrom(TemporalAccessor temporal) {
            return temporal.query(CHRONO);
        }
    };

    private static final TemporalQuery<TemporalUnit> PRECISION = new Named<>("Precision") {
        public TemporalUnit queryFrom(TemporalAccessor temporal) {
            return temporal.query(PRECISION);
        }
    };

    private static final TemporalQuery<ZoneOffset> OFFSET = new Named<>("ZoneOffset") {
        public ZoneOffset queryFrom(TemporalAccessor temporal) {
            return temporal.isSupported(ChronoField.OFFSET_SECONDS) ? ZoneOffset.ofTotalSeconds(temporal.get(ChronoField.OFFSET_SECONDS)) : null;
        }
    };

    private static final TemporalQuery<ZoneId> ZONE = new Named<>("Zone") {
        public ZoneId queryFrom(TemporalAccessor temporal) {
            ZoneId zone = temporal.query(ZONE_ID);
            return zone != null ? zone : temporal.query(OFFSET);
        }
    };

    private static final TemporalQuery<LocalDate> LOCAL_DATE = new Named<>("LocalDate") {
        public LocalDate queryFrom(TemporalAccessor temporal) {
            return temporal.isSupported(ChronoField.EPOCH_DAY) ? LocalDate.ofEpochDay(temporal.getLong(ChronoField.EPOCH_DAY)) : null;
        }
    };

    private static final TemporalQuery<LocalTime> LOCAL_TIME = new Named<>("LocalTime") {
        public LocalTime queryFrom(TemporalAccessor temporal) {
            return temporal.isSupported(ChronoField.NANO_OF_DAY) ? LocalTime.ofNanoOfDay(temporal.getLong(ChronoField.NANO_OF_DAY)) : null;
        }
    };

    public static TemporalQuery<ZoneId> zoneId() {
        return ZONE_ID;
    }

    public static TemporalQuery<Chronology> chronology() {
        return CHRONO;
    }

    public static TemporalQuery<TemporalUnit> precision() {
        return PRECISION;
    }

    public static TemporalQuery<ZoneId> zone() {
        return ZONE;
    }

    public static TemporalQuery<ZoneOffset> offset() {
        return OFFSET;
    }

    public static TemporalQuery<LocalDate> localDate() {
        return LOCAL_DATE;
    }

    public static TemporalQuery<LocalTime> localTime() {
        return LOCAL_TIME;
    }
}
