package java.time;

import static java.time.temporal.ChronoUnit.*;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.chrono.ChronoLocalDate;
import java.time.chrono.ChronoPeriod;
import java.time.chrono.Chronology;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeParseException;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAmount;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalUnit;
import java.time.temporal.UnsupportedTemporalTypeException;
import java.util.List;
import java.util.Objects;

public final class Period implements ChronoPeriod, Serializable {
    private static final long serialVersionUID = 1;

    public static final Period ZERO = new Period(0, 0, 0);

    private final int years;
    private final int months;
    private final int days;

    private Period(int years, int months, int days) {
        this.years = years;
        this.months = months;
        this.days = days;
    }

    public static Period ofYears(int years) {
        return of(years, 0, 0);
    }

    public static Period ofMonths(int months) {
        return of(0, months, 0);
    }

    public static Period ofWeeks(int weeks) {
        return of(0, 0, Math.multiplyExact(weeks, 7));
    }

    public static Period ofDays(int days) {
        return of(0, 0, days);
    }

    public static Period of(int years, int months, int days) {
        return (years | months | days) == 0 ? ZERO : new Period(years, months, days);
    }

    public static Period from(TemporalAmount amount) {
        if (amount instanceof Period) return (Period) amount;
        if (amount instanceof ChronoPeriod && !IsoChronology.INSTANCE.equals(((ChronoPeriod) amount).getChronology())) throw new DateTimeException("Period requires ISO chronology: " + amount);
        Objects.requireNonNull(amount, "amount");
        int years = 0;
        int months = 0;
        int days = 0;
        for (TemporalUnit unit : amount.getUnits()) {
            long count = amount.get(unit);
            if (unit == YEARS) years = Math.toIntExact(count);
            else if (unit == MONTHS) months = Math.toIntExact(count);
            else if (unit == DAYS) days = Math.toIntExact(count);
            else throw new DateTimeException("Unit must be Years, Months or Days, but was " + unit);
        }
        return of(years, months, days);
    }

    private static DateTimeParseException wrong(CharSequence text, RuntimeException cause) {
        return new DateTimeParseException("Text cannot be parsed to a Period", text, 0, cause);
    }

    /** `[+-]P[nY][nM][nW][nD]`, where each number can have a sign, in upper and lower case. */
    public static Period parse(CharSequence text) {
        Objects.requireNonNull(text, "text");
        int length = text.length();
        int at = 0;
        boolean negate = length > 0 && text.charAt(0) == '-';
        if (negate || length > 0 && text.charAt(0) == '+') at++;
        if (at + 1 >= length || (text.charAt(at++) | 32) != 'p') throw wrong(text, null);
        int[] from = new int[4];
        int[] end = new int[4];
        int part = 0;
        while (at < length) {
            int first = at;
            if (text.charAt(at) == '-' || text.charAt(at) == '+') at++;
            int digits = at;
            while (at < length && text.charAt(at) >= '0' && text.charAt(at) <= '9') at++;
            if (at == digits || at == length) throw wrong(text, null);
            char name = text.charAt(at);
            while (part < 4 && name != "YMWD".charAt(part) && name != "ymwd".charAt(part)) part++;
            if (part == 4) throw wrong(text, null);
            from[part] = first;
            end[part++] = at++;
        }
        int[] counts = new int[4];
        for (int i = 0; i < 4; i++) {
            if (end[i] == 0) continue;
            try {
                counts[i] = Math.multiplyExact(Integer.parseInt(text.subSequence(from[i], end[i]).toString()), negate ? -1 : 1);
            } catch (NumberFormatException | ArithmeticException e) {
                throw wrong(text, e);
            }
        }
        return of(counts[0], counts[1], Math.addExact(counts[3], Math.multiplyExact(counts[2], 7)));
    }

    public static Period between(LocalDate startDateInclusive, LocalDate endDateExclusive) {
        return startDateInclusive.until((ChronoLocalDate) endDateExclusive);
    }

    public long get(TemporalUnit unit) {
        if (unit == YEARS) return years;
        if (unit == MONTHS) return months;
        if (unit == DAYS) return days;
        throw new UnsupportedTemporalTypeException("Unsupported unit: " + unit);
    }

    public List<TemporalUnit> getUnits() {
        return List.of(YEARS, MONTHS, DAYS);
    }

    public IsoChronology getChronology() {
        return IsoChronology.INSTANCE;
    }

    public boolean isZero() {
        return this == ZERO;
    }

    public boolean isNegative() {
        return years < 0 || months < 0 || days < 0;
    }

    public int getYears() {
        return years;
    }

    public int getMonths() {
        return months;
    }

    public int getDays() {
        return days;
    }

    public Period withYears(int years) {
        return years == this.years ? this : of(years, months, days);
    }

    public Period withMonths(int months) {
        return months == this.months ? this : of(years, months, days);
    }

    public Period withDays(int days) {
        return days == this.days ? this : of(years, months, days);
    }

    public Period plus(TemporalAmount amountToAdd) {
        Period other = from(amountToAdd);
        return of(Math.addExact(years, other.years), Math.addExact(months, other.months), Math.addExact(days, other.days));
    }

    public Period plusYears(long yearsToAdd) {
        return yearsToAdd == 0 ? this : of(Math.toIntExact(Math.addExact(years, yearsToAdd)), months, days);
    }

    public Period plusMonths(long monthsToAdd) {
        return monthsToAdd == 0 ? this : of(years, Math.toIntExact(Math.addExact(months, monthsToAdd)), days);
    }

    public Period plusDays(long daysToAdd) {
        return daysToAdd == 0 ? this : of(years, months, Math.toIntExact(Math.addExact(days, daysToAdd)));
    }

    public Period minus(TemporalAmount amountToSubtract) {
        Period other = from(amountToSubtract);
        return of(Math.subtractExact(years, other.years), Math.subtractExact(months, other.months), Math.subtractExact(days, other.days));
    }

    public Period minusYears(long yearsToSubtract) {
        return yearsToSubtract == Long.MIN_VALUE ? plusYears(Long.MAX_VALUE).plusYears(1) : plusYears(-yearsToSubtract);
    }

    public Period minusMonths(long monthsToSubtract) {
        return monthsToSubtract == Long.MIN_VALUE ? plusMonths(Long.MAX_VALUE).plusMonths(1) : plusMonths(-monthsToSubtract);
    }

    public Period minusDays(long daysToSubtract) {
        return daysToSubtract == Long.MIN_VALUE ? plusDays(Long.MAX_VALUE).plusDays(1) : plusDays(-daysToSubtract);
    }

    public Period multipliedBy(int scalar) {
        if (this == ZERO || scalar == 1) return this;
        return of(Math.multiplyExact(years, scalar), Math.multiplyExact(months, scalar), Math.multiplyExact(days, scalar));
    }

    public Period negated() {
        return multipliedBy(-1);
    }

    public Period normalized() {
        long all = toTotalMonths();
        long whole = all / 12;
        int rest = (int) (all % 12);
        return whole == years && rest == months ? this : of(Math.toIntExact(whole), rest, days);
    }

    public long toTotalMonths() {
        return years * 12L + months;
    }

    private static void needIso(Temporal temporal) {
        Objects.requireNonNull(temporal, "temporal");
        Chronology chrono = temporal.query(TemporalQueries.chronology());
        if (chrono != null && !IsoChronology.INSTANCE.equals(chrono)) throw new DateTimeException("Chronology mismatch, expected: ISO, actual: " + chrono.getId());
    }

    public Temporal addTo(Temporal temporal) {
        needIso(temporal);
        if (months == 0) {
            if (years != 0) temporal = temporal.plus(years, YEARS);
        } else if (toTotalMonths() != 0) {
            temporal = temporal.plus(toTotalMonths(), MONTHS);
        }
        return days == 0 ? temporal : temporal.plus(days, DAYS);
    }

    public Temporal subtractFrom(Temporal temporal) {
        needIso(temporal);
        if (months == 0) {
            if (years != 0) temporal = temporal.minus(years, YEARS);
        } else if (toTotalMonths() != 0) {
            temporal = temporal.minus(toTotalMonths(), MONTHS);
        }
        return days == 0 ? temporal : temporal.minus(days, DAYS);
    }

    public boolean equals(Object obj) {
        if (!(obj instanceof Period)) return false;
        Period other = (Period) obj;
        return years == other.years && months == other.months && days == other.days;
    }

    public int hashCode() {
        return years + Integer.rotateLeft(months, 8) + Integer.rotateLeft(days, 16);
    }

    public String toString() {
        if (this == ZERO) return "P0D";
        StringBuilder text = new StringBuilder().append('P');
        if (years != 0) text.append(years).append('Y');
        if (months != 0) text.append(months).append('M');
        if (days != 0) text.append(days).append('D');
        return text.toString();
    }

    private Object writeReplace() {
        return new Ser(Ser.PERIOD, this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization via serialization delegate");
    }
}
