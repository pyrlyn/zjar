package java.time.format;

import static java.time.temporal.ChronoField.*;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.chrono.ChronoLocalDate;
import java.time.chrono.ChronoLocalDateTime;
import java.time.chrono.ChronoZonedDateTime;
import java.time.chrono.Chronology;
import java.time.chrono.IsoChronology;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalQuery;
import java.time.temporal.UnsupportedTemporalTypeException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** The fields that a formatter has read, and the date and time that they make. */
final class Parsed implements TemporalAccessor {
    private static final long BILLION = 1_000_000_000;

    final HashMap<TemporalField, Long> fields = new HashMap<>();
    ZoneId zone;
    Chronology chrono;
    boolean leapSecond;
    DayPeriod dayPeriod;
    private ResolverStyle style;
    private ChronoLocalDate date;
    private LocalTime time;
    Period excessDays = Period.ZERO;

    Parsed copy() {
        Parsed copy = new Parsed();
        copy.fields.putAll(fields);
        copy.zone = zone;
        copy.chrono = chrono;
        copy.leapSecond = leapSecond;
        copy.dayPeriod = dayPeriod;
        return copy;
    }

    public boolean isSupported(TemporalField field) {
        if (fields.containsKey(field) || date != null && date.isSupported(field) || time != null && time.isSupported(field)) return true;
        return field != null && !(field instanceof ChronoField) && field.isSupportedBy(this);
    }

    public long getLong(TemporalField field) {
        Objects.requireNonNull(field, "field");
        Long value = fields.get(field);
        if (value != null) return value;
        if (date != null && date.isSupported(field)) return date.getLong(field);
        if (time != null && time.isSupported(field)) return time.getLong(field);
        if (field instanceof ChronoField) throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
        return field.getFrom(this);
    }

    @SuppressWarnings("unchecked")
    public <R> R query(TemporalQuery<R> query) {
        if (query == TemporalQueries.zoneId()) return (R) zone;
        if (query == TemporalQueries.chronology()) return (R) chrono;
        if (query == TemporalQueries.localDate()) return (R) (date == null ? null : LocalDate.from(date));
        if (query == TemporalQueries.localTime()) return (R) time;
        if (query == TemporalQueries.offset()) {
            Long offset = fields.get(OFFSET_SECONDS);
            if (offset != null) return (R) ZoneOffset.ofTotalSeconds(offset.intValue());
            return zone instanceof ZoneOffset ? (R) zone : query.queryFrom(this);
        }
        return query == TemporalQueries.precision() ? null : query.queryFrom(this);
    }

    TemporalAccessor resolve(ResolverStyle resolverStyle, Set<TemporalField> resolverFields) {
        if (resolverFields != null) fields.keySet().retainAll(resolverFields);
        style = resolverStyle;
        resolveFields();
        resolveTimeLenient();
        crossCheck();
        if (date != null && time != null && !excessDays.isZero()) {
            date = date.plus(excessDays);
            excessDays = Period.ZERO;
        }
        resolveFractional();
        resolveInstant();
        return this;
    }

    private void resolveFields() {
        resolveOwnFields();
        if (fields.isEmpty()) return;
        int rounds = 0;
        while (rounds < 50 && resolveOther()) rounds++;
        if (rounds == 50) throw new DateTimeException("One of the parsed fields has an incorrectly implemented resolve method");
        if (rounds > 0) resolveOwnFields();
    }

    private void resolveOwnFields() {
        if (fields.containsKey(INSTANT_SECONDS)) {
            Long offset = fields.get(OFFSET_SECONDS);
            if (zone != null) resolveInstantSeconds(zone);
            else if (offset != null) resolveInstantSeconds(ZoneOffset.ofTotalSeconds(offset.intValue()));
        }
        resolved(chrono.resolveDate(fields, style));
        resolveTimeFields();
    }

    private void resolveInstantSeconds(ZoneId zone) {
        ChronoZonedDateTime<?> moment = chrono.zonedDateTime(Instant.ofEpochSecond(fields.remove(INSTANT_SECONDS)), zone);
        resolved(moment.toLocalDate());
        put(INSTANT_SECONDS, SECOND_OF_DAY, moment.toLocalTime().toSecondOfDay());
        put(INSTANT_SECONDS, OFFSET_SECONDS, moment.getOffset().getTotalSeconds());
    }

    /** Lets a field resolve itself. Says whether one has done something. */
    private boolean resolveOther() {
        for (Map.Entry<TemporalField, Long> entry : fields.entrySet()) {
            TemporalField field = entry.getKey();
            TemporalAccessor result = field.resolve(fields, this, style);
            if (result == null) {
                if (fields.containsKey(field)) continue;
                return true;
            }
            if (result instanceof ChronoZonedDateTime) {
                ChronoZonedDateTime<?> moment = (ChronoZonedDateTime<?>) result;
                if (zone == null) zone = moment.getZone();
                else if (!zone.equals(moment.getZone())) throw new DateTimeException("ChronoZonedDateTime must use the effective parsed zone: " + zone);
                result = moment.toLocalDateTime();
            }
            if (result instanceof ChronoLocalDateTime) {
                ChronoLocalDateTime<?> both = (ChronoLocalDateTime<?>) result;
                resolved(both.toLocalTime(), Period.ZERO);
                resolved(both.toLocalDate());
            } else if (result instanceof ChronoLocalDate) {
                resolved((ChronoLocalDate) result);
            } else if (result instanceof LocalTime) {
                resolved((LocalTime) result, Period.ZERO);
            } else {
                throw new DateTimeException("Method resolve() can only return ChronoZonedDateTime, ChronoLocalDateTime, ChronoLocalDate or LocalTime");
            }
            return true;
        }
        return false;
    }

    /** `field` gives a value for another field. */
    private void put(TemporalField field, TemporalField other, long value) {
        Long old = fields.put(other, value);
        if (old != null && old != value) throw new DateTimeException("Conflict found: " + other + " " + old + " differs from " + other + " " + value + " while resolving  " + field);
    }

    private void resolved(ChronoLocalDate newDate) {
        if (newDate == null) return;
        if (date != null) {
            if (!date.equals(newDate)) throw new DateTimeException("Conflict found: Fields resolved to two different dates: " + date + " " + newDate);
            return;
        }
        if (!chrono.equals(newDate.getChronology())) throw new DateTimeException("ChronoLocalDate must use the effective parsed chronology: " + chrono);
        date = newDate;
    }

    private void resolved(LocalTime newTime, Period days) {
        if (time == null) {
            time = newTime;
            excessDays = days;
            return;
        }
        if (!time.equals(newTime)) throw new DateTimeException("Conflict found: Fields resolved to two different times: " + time + " " + newTime);
        if (excessDays.isZero()) excessDays = days;
        else if (!days.isZero() && !excessDays.equals(days)) throw new DateTimeException("Conflict found: Fields resolved to two different excess periods: " + excessDays + " " + days);
    }

    /** Takes the field away. With `zero`, its value may be zero instead of the last one. */
    private long take(ChronoField field, boolean zero) {
        long value = fields.remove(field);
        if (style == ResolverStyle.STRICT || style == ResolverStyle.SMART && !(zero && value == 0)) field.checkValidValue(value);
        return value;
    }

    private void resolveTimeFields() {
        if (fields.containsKey(CLOCK_HOUR_OF_DAY)) {
            long hour = take(CLOCK_HOUR_OF_DAY, true);
            put(CLOCK_HOUR_OF_DAY, HOUR_OF_DAY, hour == 24 ? 0 : hour);
        }
        if (fields.containsKey(CLOCK_HOUR_OF_AMPM)) {
            long hour = take(CLOCK_HOUR_OF_AMPM, true);
            put(CLOCK_HOUR_OF_AMPM, HOUR_OF_AMPM, hour == 12 ? 0 : hour);
        }
        if (fields.containsKey(AMPM_OF_DAY) && fields.containsKey(HOUR_OF_AMPM)) {
            long half = fields.remove(AMPM_OF_DAY);
            long hour = fields.remove(HOUR_OF_AMPM);
            if (style == ResolverStyle.LENIENT) {
                put(AMPM_OF_DAY, HOUR_OF_DAY, Math.addExact(Math.multiplyExact(half, 12), hour));
            } else {
                AMPM_OF_DAY.checkValidValue(half);
                HOUR_OF_AMPM.checkValidValue(hour);
                put(AMPM_OF_DAY, HOUR_OF_DAY, half * 12 + hour);
            }
        }
        if (fields.containsKey(NANO_OF_DAY)) {
            long all = take(NANO_OF_DAY, false);
            put(NANO_OF_DAY, HOUR_OF_DAY, all / (3600 * BILLION));
            put(NANO_OF_DAY, MINUTE_OF_HOUR, all / (60 * BILLION) % 60);
            put(NANO_OF_DAY, SECOND_OF_MINUTE, all / BILLION % 60);
            put(NANO_OF_DAY, NANO_OF_SECOND, all % BILLION);
        }
        if (fields.containsKey(MICRO_OF_DAY)) {
            long all = take(MICRO_OF_DAY, false);
            put(MICRO_OF_DAY, SECOND_OF_DAY, all / 1_000_000);
            put(MICRO_OF_DAY, MICRO_OF_SECOND, all % 1_000_000);
        }
        if (fields.containsKey(MILLI_OF_DAY)) {
            long all = take(MILLI_OF_DAY, false);
            put(MILLI_OF_DAY, SECOND_OF_DAY, all / 1000);
            put(MILLI_OF_DAY, MILLI_OF_SECOND, all % 1000);
        }
        if (fields.containsKey(SECOND_OF_DAY)) {
            long all = take(SECOND_OF_DAY, false);
            put(SECOND_OF_DAY, HOUR_OF_DAY, all / 3600);
            put(SECOND_OF_DAY, MINUTE_OF_HOUR, all / 60 % 60);
            put(SECOND_OF_DAY, SECOND_OF_MINUTE, all % 60);
        }
        if (fields.containsKey(MINUTE_OF_DAY)) {
            long all = take(MINUTE_OF_DAY, false);
            put(MINUTE_OF_DAY, HOUR_OF_DAY, all / 60);
            put(MINUTE_OF_DAY, MINUTE_OF_HOUR, all % 60);
        }
        if (fields.containsKey(NANO_OF_SECOND)) {
            long nanos = fields.get(NANO_OF_SECOND);
            if (style != ResolverStyle.LENIENT) NANO_OF_SECOND.checkValidValue(nanos);
            if (fields.containsKey(MICRO_OF_SECOND)) {
                nanos = take(MICRO_OF_SECOND, false) * 1000 + nanos % 1000;
                put(MICRO_OF_SECOND, NANO_OF_SECOND, nanos);
            }
            if (fields.containsKey(MILLI_OF_SECOND)) put(MILLI_OF_SECOND, NANO_OF_SECOND, take(MILLI_OF_SECOND, false) * 1_000_000 + nanos % 1_000_000);
        }
        if (dayPeriod != null && fields.containsKey(HOUR_OF_AMPM)) {
            long hour = take(HOUR_OF_AMPM, false);
            Long minute = fields.get(MINUTE_OF_HOUR);
            long minutes = minute == null ? 0 : style == ResolverStyle.LENIENT ? minute : MINUTE_OF_HOUR.checkValidValue(minute);
            boolean after = dayPeriod.includes(Math.floorMod(hour, 12) * 60 + 720 + minutes);
            put(HOUR_OF_AMPM, HOUR_OF_DAY, Math.addExact(hour, after ? 12 : 0));
            dayPeriod = null;
        }
        if (fields.containsKey(HOUR_OF_DAY) && fields.containsKey(MINUTE_OF_HOUR) && fields.containsKey(SECOND_OF_MINUTE) && fields.containsKey(NANO_OF_SECOND)) {
            resolveTime(fields.remove(HOUR_OF_DAY), fields.remove(MINUTE_OF_HOUR), fields.remove(SECOND_OF_MINUTE), fields.remove(NANO_OF_SECOND));
        }
    }

    /** Makes a time of what there is, when the rest is done. */
    private void resolveTimeLenient() {
        if (time == null) {
            if (fields.containsKey(MILLI_OF_SECOND)) {
                long millis = fields.remove(MILLI_OF_SECOND);
                Long micros = fields.get(MICRO_OF_SECOND);
                if (micros == null) {
                    fields.put(NANO_OF_SECOND, millis * 1_000_000);
                } else {
                    long all = millis * 1000 + micros % 1000;
                    put(MILLI_OF_SECOND, MICRO_OF_SECOND, all);
                    fields.remove(MICRO_OF_SECOND);
                    fields.put(NANO_OF_SECOND, all * 1000);
                }
            } else if (fields.containsKey(MICRO_OF_SECOND)) {
                fields.put(NANO_OF_SECOND, fields.remove(MICRO_OF_SECOND) * 1000);
            }
            Long hour = fields.get(HOUR_OF_DAY);
            Long minute = fields.get(MINUTE_OF_HOUR);
            Long second = fields.get(SECOND_OF_MINUTE);
            Long nano = fields.get(NANO_OF_SECOND);
            if (hour == null && minute == null && second == null && nano == null && style != ResolverStyle.STRICT) {
                if (dayPeriod != null) {
                    long middle = dayPeriod.middle();
                    resolveTime(middle / 60, middle % 60, 0, 0);
                    dayPeriod = null;
                } else if (fields.containsKey(AMPM_OF_DAY)) {
                    long half = fields.remove(AMPM_OF_DAY);
                    if (style == ResolverStyle.LENIENT) resolveTime(Math.addExact(Math.multiplyExact(half, 12), 6), 0, 0, 0);
                    else resolveTime(AMPM_OF_DAY.checkValidValue(half) * 12 + 6, 0, 0, 0);
                }
            }
            if (hour != null) {
                if (minute == null && (second != null || nano != null) || minute != null && second == null && nano != null) return;
                resolveTime(hour, minute == null ? 0 : minute, second == null ? 0 : second, nano == null ? 0 : nano);
                if (dayPeriod != null && style != ResolverStyle.LENIENT && !dayPeriod.includes(time.getHour() * 60 + time.getMinute())) {
                    throw new DateTimeException("Conflict found: Resolved time " + LocalTime.of(time.getHour(), time.getMinute()) + " conflicts with " + dayPeriod);
                }
                fields.remove(HOUR_OF_DAY);
                fields.remove(MINUTE_OF_HOUR);
                fields.remove(SECOND_OF_MINUTE);
                fields.remove(NANO_OF_SECOND);
            }
        }
        if (style == ResolverStyle.LENIENT) return;
        for (Map.Entry<TemporalField, Long> entry : fields.entrySet()) {
            TemporalField field = entry.getKey();
            if (field instanceof ChronoField && field.isTimeBased()) ((ChronoField) field).checkValidValue(entry.getValue());
        }
    }

    private void resolveTime(long hour, long minute, long second, long nano) {
        if (style == ResolverStyle.LENIENT) {
            long all = Math.multiplyExact(hour, 3600 * BILLION);
            all = Math.addExact(all, Math.multiplyExact(minute, 60 * BILLION));
            all = Math.addExact(all, Math.multiplyExact(second, BILLION));
            all = Math.addExact(all, nano);
            long day = 86400 * BILLION;
            resolved(LocalTime.ofNanoOfDay(Math.floorMod(all, day)), Period.ofDays((int) Math.floorDiv(all, day)));
            return;
        }
        int validMinute = MINUTE_OF_HOUR.checkValidIntValue(minute);
        int validNano = NANO_OF_SECOND.checkValidIntValue(nano);
        if (style == ResolverStyle.SMART && hour == 24 && minute == 0 && second == 0 && nano == 0) {
            resolved(LocalTime.MIDNIGHT, Period.ofDays(1));
            return;
        }
        int validHour = HOUR_OF_DAY.checkValidIntValue(hour);
        int validSecond = SECOND_OF_MINUTE.checkValidIntValue(second);
        resolved(LocalTime.of(validHour, validMinute, validSecond, validNano), Period.ZERO);
    }

    private void crossCheck() {
        if (date != null) crossCheck(date);
        if (time == null) return;
        crossCheck(time);
        if (date != null && !fields.isEmpty()) crossCheck(date.atTime(time));
    }

    private void crossCheck(TemporalAccessor target) {
        for (Iterator<Map.Entry<TemporalField, Long>> all = fields.entrySet().iterator(); all.hasNext(); ) {
            Map.Entry<TemporalField, Long> entry = all.next();
            TemporalField field = entry.getKey();
            if (!target.isSupported(field)) continue;
            long derived;
            try {
                derived = target.getLong(field);
            } catch (RuntimeException e) {
                continue;
            }
            long own = entry.getValue();
            if (derived != own) throw new DateTimeException("Conflict found: Field " + field + " " + derived + " differs from " + field + " " + own + " derived from " + target);
            all.remove();
        }
    }

    private void resolveFractional() {
        if (time != null || !fields.containsKey(INSTANT_SECONDS) && !fields.containsKey(SECOND_OF_DAY) && !fields.containsKey(SECOND_OF_MINUTE)) return;
        Long nano = fields.get(NANO_OF_SECOND);
        long nanos = nano == null ? 0 : nano;
        fields.put(NANO_OF_SECOND, nanos);
        fields.put(MICRO_OF_SECOND, nanos / 1000);
        fields.put(MILLI_OF_SECOND, nanos / 1_000_000);
    }

    private void resolveInstant() {
        if (date == null || time == null) return;
        Long offset = fields.get(OFFSET_SECONDS);
        ZoneId place = offset != null ? ZoneOffset.ofTotalSeconds(offset.intValue()) : zone;
        if (place != null) fields.put(INSTANT_SECONDS, date.atTime(time).atZone(place).getLong(INSTANT_SECONDS));
    }

    public String toString() {
        StringBuilder text = new StringBuilder(64).append(fields).append(',').append(chrono);
        if (zone != null) text.append(',').append(zone);
        if (date == null && time == null) return text.toString();
        text.append(" resolved to ");
        if (date != null) text.append(date);
        if (time != null) (date == null ? text : text.append('T')).append(time);
        return text.toString();
    }
}
