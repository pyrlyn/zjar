package java.math;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.io.StreamCorruptedException;

/** The number {@code unscaled} divided by 10 to the power of {@code scale}. */
public class BigDecimal extends Number implements Comparable<BigDecimal> {
    private static final long serialVersionUID = 6108874887143696463L;

    /** Those from 0 to 10, and zeros by scale, made when they are wanted. A program can see that they are the same objects. */
    private static final BigDecimal[] SMALL = new BigDecimal[11];
    private static final BigDecimal[] ZEROS = new BigDecimal[16];
    private static final BigInteger[] POWERS = new BigInteger[64];

    public static final BigDecimal ZERO = valueOf(0);
    public static final BigDecimal ONE = valueOf(1);
    public static final BigDecimal TEN = valueOf(10);

    @Deprecated(since = "9")
    public static final int ROUND_UP = 0;
    @Deprecated(since = "9")
    public static final int ROUND_DOWN = 1;
    @Deprecated(since = "9")
    public static final int ROUND_CEILING = 2;
    @Deprecated(since = "9")
    public static final int ROUND_FLOOR = 3;
    @Deprecated(since = "9")
    public static final int ROUND_HALF_UP = 4;
    @Deprecated(since = "9")
    public static final int ROUND_HALF_DOWN = 5;
    @Deprecated(since = "9")
    public static final int ROUND_HALF_EVEN = 6;
    @Deprecated(since = "9")
    public static final int ROUND_UNNECESSARY = 7;

    private BigInteger unscaled;
    private int scale;
    /** 0 as long as nobody asked. */
    private int precision;

    private BigDecimal(BigDecimal from) {
        unscaled = from.unscaled;
        scale = from.scale;
        precision = from.precision;
    }

    public BigDecimal(char[] in, int offset, int len) {
        this(in, offset, len, MathContext.UNLIMITED);
    }

    public BigDecimal(char[] in, int offset, int len, MathContext mc) {
        this(read(in, offset, len).round(mc));
    }

    public BigDecimal(char[] in) {
        this(in, 0, in.length);
    }

    public BigDecimal(char[] in, MathContext mc) {
        this(in, 0, in.length, mc);
    }

    public BigDecimal(String val) {
        this(val.toCharArray(), 0, val.length());
    }

    public BigDecimal(String val, MathContext mc) {
        this(val.toCharArray(), 0, val.length(), mc);
    }

    public BigDecimal(double val) {
        this(val, MathContext.UNLIMITED);
    }

    public BigDecimal(double val, MathContext mc) {
        this(exact(val).round(mc));
    }

    public BigDecimal(BigInteger val) {
        this(val, 0);
    }

    public BigDecimal(BigInteger val, MathContext mc) {
        this(val, 0, mc);
    }

    public BigDecimal(BigInteger unscaledVal, int scale) {
        val(unscaledVal);
        unscaled = unscaledVal;
        this.scale = scale;
    }

    /** Fails as Java does. */
    private static void val(BigInteger val) {
        val.getClass();
    }

    public BigDecimal(BigInteger unscaledVal, int scale, MathContext mc) {
        this(new BigDecimal(unscaledVal, scale).round(mc));
    }

    public BigDecimal(int val) {
        this(BigInteger.valueOf(val), 0);
    }

    public BigDecimal(int val, MathContext mc) {
        this(BigInteger.valueOf(val), 0, mc);
    }

    public BigDecimal(long val) {
        this(BigInteger.valueOf(val), 0);
    }

    public BigDecimal(long val, MathContext mc) {
        this(BigInteger.valueOf(val), 0, mc);
    }

    public static BigDecimal valueOf(long unscaledVal, int scale) {
        if (scale == 0) return valueOf(unscaledVal);
        if (unscaledVal != 0 || scale < 0 || scale >= ZEROS.length) return new BigDecimal(BigInteger.valueOf(unscaledVal), scale);
        if (ZEROS[scale] == null) ZEROS[scale] = new BigDecimal(BigInteger.ZERO, scale);
        return ZEROS[scale];
    }

    public static BigDecimal valueOf(long val) {
        if (val < 0 || val > 10) return new BigDecimal(BigInteger.valueOf(val), 0);
        int at = (int) val;
        if (SMALL[at] == null) SMALL[at] = new BigDecimal(BigInteger.valueOf(val), 0);
        return SMALL[at];
    }

    public static BigDecimal valueOf(double val) {
        return new BigDecimal(Double.toString(val));
    }

    /** The value of the bits: each halving is a digit more, because a half is five tenths. */
    private static BigDecimal exact(double val) {
        if (Double.isInfinite(val) || Double.isNaN(val)) throw new NumberFormatException("Infinite or NaN");
        if (val == 0) return ZERO;
        long bits = Double.doubleToLongBits(val);
        int exponent = (int) (bits >> 52 & 0x7ff);
        long amount = bits & (1L << 52) - 1;
        if (exponent == 0) exponent = 1;
        else amount |= 1L << 52;
        exponent -= 1075;
        int zeros = Long.numberOfTrailingZeros(amount);
        amount >>= zeros;
        exponent += zeros;
        BigInteger all = BigInteger.valueOf(val < 0 ? -amount : amount);
        if (exponent >= 0) return new BigDecimal(all.shiftLeft(exponent), 0);
        return new BigDecimal(all.multiply(BigInteger.valueOf(5).pow(-exponent)), -exponent);
    }

    /** What reads past the end of the array has another exception as its cause. */
    private static char at(char[] in, int at) {
        if (at < in.length) return in[at];
        NumberFormatException e = new NumberFormatException();
        e.initCause(new ArrayIndexOutOfBoundsException("Index " + at + " out of bounds for length " + in.length));
        throw e;
    }

    private static BigDecimal read(char[] in, int offset, int len) {
        if (offset < 0 || len < 0 || offset > in.length - len) throw new NumberFormatException("Bad offset or len arguments for char[] input.");
        int end = offset + len;
        int at = offset;
        boolean negative = at(in, at) == '-';
        if (negative || in[at] == '+') at++;
        boolean isLong = end - at > 18;
        char[] digits = new char[Math.max(end - at, 0)];
        int count = 0;
        int point = -1;
        long exponent = 0;
        for (; at < end; at++) {
            char c = in[at];
            int digit = Character.digit(c, 10);
            if (digit >= 0) {
                digits[count++] = (char) ('0' + digit);
            } else if (c == '.') {
                if (point >= 0) throw new NumberFormatException("Character array contains more than one decimal point.");
                point = count;
            } else if (c == 'e' || c == 'E') {
                exponent = exponent(in, at + 1, end);
                break;
            } else {
                throw new NumberFormatException(isLong ? "Character array is missing \"e\" notation exponential mark." : "Character " + c + " is neither a decimal digit number, decimal point, nor \"e\" notation exponential mark.");
            }
        }
        if (count == 0) throw new NumberFormatException("No digits found.");
        long scale = (point < 0 ? 0 : count - point) - exponent;
        if ((int) scale != scale) throw new NumberFormatException("Scale out of range.");
        BigInteger all = new BigInteger(new String(digits, 0, count));
        return new BigDecimal(negative ? all.negate() : all, (int) scale);
    }

    private static long exponent(char[] in, int at, int end) {
        char sign = at(in, at);
        if (sign == '-' || sign == '+') at(in, ++at);
        if (at >= end) throw new NumberFormatException("No exponent digits.");
        while (end - at > 10 && Character.digit(in[at], 10) == 0) at++;
        if (end - at > 10) throw new NumberFormatException("Too many nonzero exponent digits.");
        long all = 0;
        for (; at < end; at++) {
            int digit = Character.digit(in[at], 10);
            if (digit < 0) throw new NumberFormatException("Not a digit.");
            all = all * 10 + digit;
        }
        if (sign == '-') all = -all;
        if ((int) all != all) throw new NumberFormatException("Exponent overflow.");
        return all;
    }

    // Powers of ten, scales and rounding.

    private static BigInteger tenTo(int n) {
        if (n >= POWERS.length) return BigInteger.TEN.pow(n);
        if (POWERS[n] == null) POWERS[n] = BigInteger.TEN.pow(n);
        return POWERS[n];
    }

    private static BigInteger timesTenTo(BigInteger all, long n) {
        if (n == 0 || all.signum() == 0) return all;
        if (n > Integer.MAX_VALUE) throw new ArithmeticException("BigInteger would overflow supported range");
        return all.multiply(tenTo((int) n));
    }

    private static int clamped(long scale) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, scale));
    }

    /** The scale of a number, which only for zero may be another. */
    private static int fitting(BigInteger number, long scale) {
        if ((int) scale != scale && number.signum() != 0) throw new ArithmeticException(scale > 0 ? "Underflow" : "Overflow");
        return clamped(scale);
    }

    private static BigDecimal of(BigInteger unscaled, long scale) {
        return new BigDecimal(unscaled, fitting(unscaled, scale));
    }

    private static BigDecimal zero(long scale) {
        return valueOf(0, clamped(scale));
    }

    /** Its argument fails as in Java for a mode that is null. */
    private static void need(int mode) {}

    private static BigInteger divided(BigInteger a, BigInteger b, RoundingMode mode) {
        BigInteger[] parts = a.divideAndRemainder(b);
        if (parts[1].signum() == 0) return parts[0];
        int sign = a.signum() * b.signum();
        boolean away;
        switch (mode) {
            case UNNECESSARY:
                throw new ArithmeticException("Rounding necessary");
            case UP:
                away = true;
                break;
            case DOWN:
                away = false;
                break;
            case CEILING:
                away = sign > 0;
                break;
            case FLOOR:
                away = sign < 0;
                break;
            default:
                int half = parts[1].abs().shiftLeft(1).compareTo(b.abs());
                away = half > 0 || half == 0 && (mode == RoundingMode.HALF_UP || mode == RoundingMode.HALF_EVEN && parts[0].testBit(0));
        }
        return away ? parts[0].add(BigInteger.valueOf(sign)) : parts[0];
    }

    public BigDecimal round(MathContext mc) {
        BigDecimal all = this;
        if (mc.precision == 0) return all;
        // Rounding up to a power of ten makes one digit more.
        for (int drop = all.precision() - mc.precision; drop > 0; drop = all.precision() - mc.precision) all = of(divided(all.unscaled, tenTo(drop), mc.roundingMode), (long) all.scale - drop);
        return all;
    }

    /** Takes zeros from the end as long as the scale is larger. */
    private BigDecimal withoutZeros(long preferred) {
        BigInteger all = unscaled;
        long to = scale;
        while (to > preferred && !all.testBit(0)) {
            BigInteger[] parts = all.divideAndRemainder(BigInteger.TEN);
            if (parts[1].signum() != 0) break;
            all = parts[0];
            to--;
        }
        return to == scale ? this : of(all, to);
    }

    /** Comes as near to the scale as the digits allow, without another value. */
    private BigDecimal near(long preferred, int digits) {
        if (scale >= preferred) return withoutZeros(preferred);
        long more = Math.min(preferred - scale, (long) digits - precision());
        return more > 0 ? setScale((int) (scale + more)) : this;
    }

    // The arithmetic.

    public BigDecimal add(BigDecimal augend) {
        return plus(augend.unscaled, augend.scale);
    }

    public BigDecimal subtract(BigDecimal subtrahend) {
        return plus(subtrahend.unscaled.negate(), subtrahend.scale);
    }

    private BigDecimal plus(BigInteger other, int otherScale) {
        if (scale == otherScale) return new BigDecimal(unscaled.add(other), scale);
        if (scale > otherScale) return new BigDecimal(unscaled.add(timesTenTo(other, (long) scale - otherScale)), scale);
        return new BigDecimal(timesTenTo(unscaled, (long) otherScale - scale).add(other), otherScale);
    }

    public BigDecimal add(BigDecimal augend, MathContext mc) {
        if (mc.precision == 0) return add(augend);
        if (signum() == 0 || augend.signum() == 0) {
            int preferred = Math.max(scale, augend.scale);
            if (signum() == 0 && augend.signum() == 0) return zero(preferred);
            BigDecimal sum = (signum() == 0 ? augend : this).round(mc);
            // Scales so far from each other fail in Java.
            return (long) preferred - sum.scale > Integer.MAX_VALUE ? sum.setScale(preferred) : sum.near(preferred, mc.precision);
        }
        BigDecimal large = scale <= augend.scale ? this : augend;
        BigDecimal small = large == this ? augend : this;
        // If the small one begins behind all digits that count, only its sign does.
        long last = Math.max(large.scale, (long) large.scale - large.precision() + mc.precision) + 3;
        if ((long) small.scale - small.precision() + 1 > last) small = of(BigInteger.valueOf(small.signum()), last);
        return large.add(small).round(mc);
    }

    public BigDecimal subtract(BigDecimal subtrahend, MathContext mc) {
        return mc.precision == 0 ? subtract(subtrahend) : add(subtrahend.negate(), mc);
    }

    public BigDecimal multiply(BigDecimal multiplicand) {
        return new BigDecimal(unscaled.multiply(multiplicand.unscaled), fitting(unscaled, (long) scale + multiplicand.scale));
    }

    public BigDecimal multiply(BigDecimal multiplicand, MathContext mc) {
        return multiply(multiplicand).round(mc);
    }

    @Deprecated(since = "9")
    public BigDecimal divide(BigDecimal divisor, int scale, int roundingMode) {
        return divide(divisor, scale, mode(roundingMode));
    }

    private static RoundingMode mode(int roundingMode) {
        if (roundingMode < 0 || roundingMode > 7) throw new IllegalArgumentException("Invalid rounding mode");
        return RoundingMode.valueOf(roundingMode);
    }

    public BigDecimal divide(BigDecimal divisor, int scale, RoundingMode roundingMode) {
        need(roundingMode.oldMode);
        long raise = (long) scale + divisor.scale - this.scale;
        BigInteger a = raise > 0 ? timesTenTo(unscaled, raise) : unscaled;
        BigInteger b = raise < 0 ? timesTenTo(divisor.unscaled, -raise) : divisor.unscaled;
        if (b.signum() == 0) throw new ArithmeticException(Math.abs(raise) < 19 && a.abs().bitLength() < 64 ? "/ by zero" : "BigInteger divide by zero");
        return new BigDecimal(divided(a, b, roundingMode), scale);
    }

    @Deprecated(since = "9")
    public BigDecimal divide(BigDecimal divisor, int roundingMode) {
        return divide(divisor, scale, roundingMode);
    }

    public BigDecimal divide(BigDecimal divisor, RoundingMode roundingMode) {
        return divide(divisor, scale, roundingMode);
    }

    private void checkDivisor(BigDecimal divisor) {
        if (divisor.signum() == 0) throw new ArithmeticException(signum() == 0 ? "Division undefined" : "Division by zero");
    }

    public BigDecimal divide(BigDecimal divisor) {
        checkDivisor(divisor);
        long preferred = (long) scale - divisor.scale;
        if (signum() == 0) return zero(preferred);
        // An exact quotient has no more digits: a factor of the divisor that is a power of two needs three digits for ten twos.
        long digits = Math.min(precision() + (10L * divisor.precision() + 2) / 3, Integer.MAX_VALUE);
        BigDecimal quotient;
        try {
            quotient = divide(divisor, new MathContext((int) digits, RoundingMode.UNNECESSARY));
        } catch (ArithmeticException e) {
            throw new ArithmeticException("Non-terminating decimal expansion; no exact representable decimal result.");
        }
        return quotient.scale < preferred ? quotient.setScale(clamped(preferred)) : quotient;
    }

    public BigDecimal divide(BigDecimal divisor, MathContext mc) {
        if (mc.precision == 0) return divide(divisor);
        checkDivisor(divisor);
        long preferred = (long) scale - divisor.scale;
        if (signum() == 0) return zero(preferred);
        // So many zeros that the quotient has all digits that count, and at most one more.
        long raise = (long) mc.precision + divisor.precision() - precision();
        BigInteger a = raise > 0 ? timesTenTo(unscaled, raise) : unscaled;
        BigInteger b = raise < 0 ? timesTenTo(divisor.unscaled, -raise) : divisor.unscaled;
        if (a.abs().compareTo(b.abs().multiply(tenTo(mc.precision))) > 0) {
            b = b.multiply(BigInteger.TEN);
            raise--;
        }
        // Java names the wrong side here.
        int to = (int) (preferred + raise);
        if (to != preferred + raise) throw new ArithmeticException(to > 0 ? "Underflow" : "Overflow");
        BigInteger all = divided(a, b, mc.roundingMode);
        boolean exact = all.multiply(b).equals(a);
        BigDecimal quotient = new BigDecimal(all, to).round(mc);
        return exact ? quotient.withoutZeros(preferred) : quotient;
    }

    public BigDecimal divideToIntegralValue(BigDecimal divisor) {
        checkDivisor(divisor);
        long preferred = clamped((long) scale - divisor.scale);
        if (signum() == 0 || compareAmounts(divisor) < 0) return zero(preferred);
        long raise = (long) divisor.scale - scale;
        BigInteger a = raise > 0 ? timesTenTo(unscaled, raise) : unscaled;
        BigInteger b = raise < 0 ? timesTenTo(divisor.unscaled, -raise) : divisor.unscaled;
        BigDecimal quotient = new BigDecimal(a.divide(b), 0);
        return preferred > 0 ? quotient.setScale((int) preferred) : quotient.withoutZeros(preferred);
    }

    public BigDecimal divideToIntegralValue(BigDecimal divisor, MathContext mc) {
        if (mc.precision == 0 || divisor.signum() == 0 || compareAmounts(divisor) < 0) return divideToIntegralValue(divisor);
        BigDecimal quotient = divide(divisor, new MathContext(mc.precision, RoundingMode.DOWN));
        if (quotient.scale < 0) {
            if (subtract(quotient.multiply(divisor)).compareAmounts(divisor) >= 0) throw new ArithmeticException("Division impossible");
        } else if (quotient.scale > 0) {
            quotient = quotient.setScale(0, RoundingMode.DOWN);
        }
        return quotient.near((long) scale - divisor.scale, mc.precision);
    }

    public BigDecimal remainder(BigDecimal divisor) {
        return divideAndRemainder(divisor)[1];
    }

    public BigDecimal remainder(BigDecimal divisor, MathContext mc) {
        return divideAndRemainder(divisor, mc)[1];
    }

    public BigDecimal[] divideAndRemainder(BigDecimal divisor) {
        return divideAndRemainder(divisor, MathContext.UNLIMITED);
    }

    public BigDecimal[] divideAndRemainder(BigDecimal divisor, MathContext mc) {
        BigDecimal quotient = divideToIntegralValue(divisor, mc);
        return new BigDecimal[] {quotient, subtract(quotient.multiply(divisor))};
    }

    public BigDecimal sqrt(MathContext mc) {
        if (signum() < 0) throw new ArithmeticException("Attempted square root of negative BigDecimal");
        int preferred = scale / 2;
        if (signum() == 0) return zero(preferred);
        BigDecimal all = withoutZeros(Long.MIN_VALUE);
        // Two digits of the number make one of the root. One more digit and the rest decide how to round.
        long raise = mc.precision == 0 ? 0 : Math.max(0, 2L * mc.precision + 2 - all.precision());
        if (((long) all.scale + raise) % 2 != 0) raise++;
        BigInteger[] parts = timesTenTo(all.unscaled, raise).sqrtAndRemainder();
        long to = (all.scale + raise) / 2;
        if (parts[1].signum() == 0) {
            BigDecimal root = of(parts[0], to).withoutZeros(Long.MIN_VALUE);
            if (mc.precision == 0) return root.scale < preferred ? root.setScale(preferred) : root;
            if (mc.roundingMode != RoundingMode.UNNECESSARY || root.precision() <= mc.precision) return root.round(mc).near(preferred, mc.precision);
        }
        if (mc.precision == 0 || mc.roundingMode == RoundingMode.UNNECESSARY) throw new ArithmeticException("Computed square root not exact.");
        return of(parts[0].multiply(BigInteger.TEN).add(BigInteger.ONE), to + 1).round(mc).withoutZeros(Long.MIN_VALUE).near(preferred, mc.precision);
    }

    public BigDecimal pow(int n) {
        if (n < 0 || n > 999999999) throw new ArithmeticException("Invalid operation");
        return of(unscaled.pow(n), (long) scale * n);
    }

    /** By squares, from the first bit of the exponent on, with as many digits more as ANSI X3.274 says. */
    public BigDecimal pow(int n, MathContext mc) {
        if (mc.precision == 0) return pow(n);
        if (n < -999999999 || n > 999999999) throw new ArithmeticException("Invalid operation");
        if (n == 0) return ONE;
        int left = Math.abs(n);
        int digits = Integer.toString(left).length();
        if (digits > mc.precision) throw new ArithmeticException("Invalid operation");
        MathContext more = new MathContext(mc.precision + digits + 1, mc.roundingMode);
        BigDecimal all = ONE;
        for (int bit = Integer.highestOneBit(left); bit != 0; bit >>= 1) {
            if (all != ONE) all = all.multiply(all, more);
            if ((left & bit) != 0) all = all.multiply(this, more);
        }
        if (n < 0) all = ONE.divide(all, more);
        return all.round(mc);
    }

    public BigDecimal abs() {
        return signum() < 0 ? negate() : this;
    }

    public BigDecimal abs(MathContext mc) {
        return signum() < 0 ? negate(mc) : plus(mc);
    }

    public BigDecimal negate() {
        BigDecimal out = new BigDecimal(unscaled.negate(), scale);
        out.precision = precision;
        return out;
    }

    public BigDecimal negate(MathContext mc) {
        return negate().plus(mc);
    }

    public BigDecimal plus() {
        return this;
    }

    public BigDecimal plus(MathContext mc) {
        return round(mc);
    }

    public int signum() {
        return unscaled.signum();
    }

    public int scale() {
        return scale;
    }

    public int precision() {
        if (precision == 0) {
            // The largest power of two in the number is at most one digit shorter.
            int digits = (int) ((unscaled.abs().bitLength() - 1) * 0.3010299956639812) + 1;
            precision = signum() == 0 || unscaled.abs().compareTo(tenTo(digits)) < 0 ? Math.max(digits, 1) : digits + 1;
        }
        return precision;
    }

    public BigInteger unscaledValue() {
        return unscaled;
    }

    public BigDecimal setScale(int newScale, RoundingMode roundingMode) {
        need(roundingMode.oldMode);
        if (newScale == scale) return this;
        long raise = (long) newScale - scale;
        int places = fitting(unscaled, Math.abs(raise));
        if (raise > 0) return new BigDecimal(timesTenTo(unscaled, places), newScale);
        return new BigDecimal(signum() == 0 ? unscaled : divided(unscaled, tenTo(places), roundingMode), newScale);
    }

    @Deprecated(since = "9")
    public BigDecimal setScale(int newScale, int roundingMode) {
        return setScale(newScale, mode(roundingMode));
    }

    public BigDecimal setScale(int newScale) {
        return setScale(newScale, RoundingMode.UNNECESSARY);
    }

    public BigDecimal movePointLeft(int n) {
        return n == 0 ? this : moved((long) scale + n);
    }

    public BigDecimal movePointRight(int n) {
        return n == 0 ? this : moved((long) scale - n);
    }

    private BigDecimal moved(long to) {
        BigDecimal out = of(unscaled, to);
        return out.scale < 0 ? out.setScale(0) : out;
    }

    public BigDecimal scaleByPowerOfTen(int n) {
        return of(unscaled, (long) scale - n);
    }

    public BigDecimal stripTrailingZeros() {
        return signum() == 0 ? ZERO : withoutZeros(Long.MIN_VALUE);
    }

    public BigDecimal ulp() {
        return valueOf(1, scale);
    }

    // Comparisons and conversions.

    private int compareAmounts(BigDecimal val) {
        if (signum() == 0 || val.signum() == 0) return Math.abs(signum()) - Math.abs(val.signum());
        // The place of the first digit decides unless it is the same.
        int order = Long.compare((long) precision() - scale, (long) val.precision() - val.scale);
        if (order != 0) return order;
        long more = (long) scale - val.scale;
        return more >= 0 ? unscaled.abs().compareTo(timesTenTo(val.unscaled.abs(), more)) : timesTenTo(unscaled.abs(), -more).compareTo(val.unscaled.abs());
    }

    public int compareTo(BigDecimal val) {
        if (scale == val.scale) return unscaled.compareTo(val.unscaled);
        if (signum() != val.signum()) return signum() > val.signum() ? 1 : -1;
        return signum() * compareAmounts(val);
    }

    public boolean equals(Object x) {
        return x == this || x instanceof BigDecimal && scale == ((BigDecimal) x).scale && unscaled.equals(((BigDecimal) x).unscaled);
    }

    public BigDecimal min(BigDecimal val) {
        return compareTo(val) <= 0 ? this : val;
    }

    public BigDecimal max(BigDecimal val) {
        return compareTo(val) >= 0 ? this : val;
    }

    public int hashCode() {
        return 31 * unscaled.hashCode() + scale;
    }

    public String toString() {
        return text(false);
    }

    public String toEngineeringString() {
        return text(true);
    }

    private String text(boolean engineering) {
        if (scale == 0) return unscaled.toString();
        String digits = unscaled.abs().toString();
        long exponent = (long) digits.length() - 1 - scale;
        if (scale > 0 && exponent >= -6) return toPlainString();
        StringBuilder out = new StringBuilder();
        if (signum() < 0) out.append('-');
        int whole = 1;
        if (engineering) {
            whole += Math.floorMod(exponent, 3);
            exponent -= whole - 1;
            if (signum() == 0 && whole > 1) {
                // 0.0E+3 and 0.00E+3 keep the scale.
                digits = whole == 2 ? "000" : "00";
                whole = 1;
                exponent += 3;
            }
        }
        for (int i = 0; i < Math.max(whole, digits.length()); i++) {
            if (i == whole) out.append('.');
            out.append(i < digits.length() ? digits.charAt(i) : '0');
        }
        if (exponent != 0) out.append(exponent > 0 ? "E+" : "E").append(exponent);
        return out.toString();
    }

    public String toPlainString() {
        if (scale == 0) return unscaled.toString();
        String digits = unscaled.abs().toString();
        StringBuilder out = new StringBuilder();
        if (signum() < 0) out.append('-');
        if (scale < 0) {
            if (signum() == 0) return "0";
            return out.append(digits).append("0".repeat(-scale)).toString();
        }
        int whole = digits.length() - scale;
        if (whole > 0) return out.append(digits, 0, whole).append('.').append(digits, whole, digits.length()).toString();
        return out.append("0.").append("0".repeat(-whole)).append(digits).toString();
    }

    public BigInteger toBigInteger() {
        return setScale(0, RoundingMode.DOWN).unscaled;
    }

    public BigInteger toBigIntegerExact() {
        return setScale(0, RoundingMode.UNNECESSARY).unscaled;
    }

    public long longValue() {
        // 10^64 is a multiple of 2^64.
        return signum() == 0 || scale <= -64 || (long) precision() - scale <= 0 ? 0 : toBigInteger().longValue();
    }

    public long longValueExact() {
        if (signum() == 0) return 0;
        long whole = (long) precision() - scale;
        if (whole > 19) throw new ArithmeticException("Overflow");
        if (whole <= 0) throw new ArithmeticException("Rounding necessary");
        BigInteger all = toBigIntegerExact();
        if (all.bitLength() > 63) throw new ArithmeticException("Overflow");
        return all.longValue();
    }

    public int intValue() {
        return (int) longValue();
    }

    public int intValueExact() {
        long all = longValueExact();
        if ((int) all != all) throw new ArithmeticException("Overflow");
        return (int) all;
    }

    public short shortValueExact() {
        long all = longValueExact();
        if ((short) all != all) throw new ArithmeticException("Overflow");
        return (short) all;
    }

    public byte byteValueExact() {
        long all = longValueExact();
        if ((byte) all != all) throw new ArithmeticException("Overflow");
        return (byte) all;
    }

    public float floatValue() {
        return Float.parseFloat(toString());
    }

    public double doubleValue() {
        return Double.parseDouble(toString());
    }

    private static final ObjectStreamField[] serialPersistentFields = {new ObjectStreamField("intVal", BigInteger.class), new ObjectStreamField("scale", int.class)};

    private void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("intVal", unscaled);
        fields.put("scale", scale);
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = s.readFields();
        unscaled = (BigInteger) fields.get("intVal", null);
        if (unscaled == null) throw new StreamCorruptedException("Null or missing intVal in BigDecimal stream");
        scale = fields.get("scale", 0);
    }
}
