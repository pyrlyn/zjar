package java.time.format;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.chrono.ChronoLocalDate;
import java.time.chrono.Chronology;
import java.time.chrono.IsoChronology;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalQuery;
import java.time.temporal.ValueRange;
import java.util.Locale;
import java.util.Objects;

/** What a formatter writes. */
final class Printing {
    final TemporalAccessor temporal;
    final Locale locale;
    final DecimalStyle style;
    /** How many optional sections it is in. */
    int optional;

    Printing(TemporalAccessor temporal, DateTimeFormatter formatter) {
        this.temporal = adjust(temporal, formatter.getChronology(), formatter.getZone());
        locale = formatter.getLocale();
        style = formatter.getDecimalStyle();
    }

    private static TemporalAccessor adjust(TemporalAccessor temporal, Chronology chrono, ZoneId zone) {
        if (chrono == null && zone == null) return temporal;
        Chronology ownChrono = temporal.query(TemporalQueries.chronology());
        ZoneId ownZone = temporal.query(TemporalQueries.zoneId());
        if (Objects.equals(chrono, ownChrono)) chrono = null;
        if (Objects.equals(zone, ownZone)) zone = null;
        if (chrono == null && zone == null) return temporal;
        Chronology effective = chrono == null ? ownChrono : chrono;
        if (zone != null) {
            if (temporal.isSupported(ChronoField.INSTANT_SECONDS)) return Objects.requireNonNullElse(effective, IsoChronology.INSTANCE).zonedDateTime(Instant.from(temporal), zone);
            if (zone.normalized() instanceof ZoneOffset && temporal.isSupported(ChronoField.OFFSET_SECONDS) && temporal.get(ChronoField.OFFSET_SECONDS) != zone.getRules().getOffset(Instant.EPOCH).getTotalSeconds()) {
                throw new DateTimeException("Unable to apply override zone '" + zone + "' because the temporal object being formatted has a different offset but does not represent an instant: " + temporal);
            }
        }
        ChronoLocalDate date = null;
        if (chrono != null) {
            if (temporal.isSupported(ChronoField.EPOCH_DAY)) {
                date = effective.date(temporal);
            } else if (chrono != IsoChronology.INSTANCE || ownChrono != null) {
                for (ChronoField field : ChronoField.values()) {
                    if (field.isDateBased() && temporal.isSupported(field)) throw new DateTimeException("Unable to apply override chronology '" + chrono + "' because the temporal object being formatted contains date fields but does not represent a whole date: " + temporal);
                }
            }
        }
        return new Adjusted(temporal, date, effective, zone == null ? ownZone : zone);
    }

    /** With the calendar and the zone of the formatter. */
    private static final class Adjusted implements TemporalAccessor {
        private final TemporalAccessor temporal;
        private final ChronoLocalDate date;
        private final Chronology chrono;
        private final ZoneId zone;

        Adjusted(TemporalAccessor temporal, ChronoLocalDate date, Chronology chrono, ZoneId zone) {
            this.temporal = temporal;
            this.date = date;
            this.chrono = chrono;
            this.zone = zone;
        }

        private TemporalAccessor source(TemporalField field) {
            return date != null && field.isDateBased() ? date : temporal;
        }

        public boolean isSupported(TemporalField field) {
            return source(field).isSupported(field);
        }

        public ValueRange range(TemporalField field) {
            return source(field).range(field);
        }

        public long getLong(TemporalField field) {
            return source(field).getLong(field);
        }

        @SuppressWarnings("unchecked")
        public <R> R query(TemporalQuery<R> query) {
            if (query == TemporalQueries.chronology()) return (R) chrono;
            if (query == TemporalQueries.zoneId()) return (R) zone;
            return query == TemporalQueries.precision() ? temporal.query(query) : query.queryFrom(this);
        }

        public String toString() {
            return temporal + (chrono != null ? " with chronology " + chrono : "") + (zone != null ? " with zone " + zone : "");
        }
    }

    /** Null if there is none in an optional section. */
    Long value(TemporalField field) {
        return optional > 0 && !temporal.isSupported(field) ? null : (Long) temporal.getLong(field);
    }

    <R> R value(TemporalQuery<R> query) {
        R result = temporal.query(query);
        if (result == null && optional == 0) throw new DateTimeException("Unable to extract " + query + " from temporal " + temporal);
        return result;
    }

    public String toString() {
        return temporal.toString();
    }
}
