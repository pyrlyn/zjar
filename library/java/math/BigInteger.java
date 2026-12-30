package java.math;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.io.StreamCorruptedException;
import java.util.Arrays;
import java.util.Objects;
import java.util.Random;

/** The sign and the words of the amount, the lowest first and none of them a leading zero. */
public class BigInteger extends Number implements Comparable<BigInteger> {
    private static final long serialVersionUID = -8287574255936472291L;
    private static final long LOW = 0xffffffffL;
    private static final int[] NOTHING = {};
    /** From this many words on, a product is made of three with half as many. */
    private static final int LONG_FACTOR = 60;
    /** From this many words on, a number is written and read in two halves. */
    private static final int LONG_TEXT = 40;

    public static final BigInteger ZERO = new BigInteger(0, NOTHING);
    /** Those from -16 to 16, made when they are wanted. A program can see that they are the same objects. */
    private static final BigInteger[] SMALL = new BigInteger[33];
    public static final BigInteger ONE = valueOf(1);
    public static final BigInteger TWO = valueOf(2);
    public static final BigInteger TEN = valueOf(10);

    private int signum;
    private int[] words;

    /** @param words with no leading zero */
    private BigInteger(int signum, int[] words) {
        this.signum = signum;
        this.words = words;
    }

    public BigInteger(byte[] val) {
        this(val, 0, val.length);
    }

    public BigInteger(byte[] val, int off, int len) {
        if (val.length == 0) throw new NumberFormatException("Zero length BigInteger");
        Objects.checkFromIndexSize(off, len, val.length);
        boolean negative = len > 0 && val[off] < 0;
        int[] all = packed(val, off, len, negative ? -1 : 0);
        words = trim(negative ? negated(all) : all);
        signum = words.length == 0 ? 0 : negative ? -1 : 1;
    }

    public BigInteger(int signum, byte[] magnitude) {
        this(signum, magnitude, 0, magnitude.length);
    }

    public BigInteger(int signum, byte[] magnitude, int off, int len) {
        if (signum < -1 || signum > 1) throw new NumberFormatException("Invalid signum value");
        Objects.checkFromIndexSize(off, len, magnitude.length);
        words = trim(packed(magnitude, off, len, 0));
        if (words.length > 0 && signum == 0) throw new NumberFormatException("signum-magnitude mismatch");
        this.signum = words.length == 0 ? 0 : signum;
    }

    public BigInteger(String val) {
        this(val, 10);
    }

    public BigInteger(String val, int radix) {
        int length = val.length();
        if (radix < Character.MIN_RADIX || radix > Character.MAX_RADIX) throw new NumberFormatException("Radix out of range");
        if (length == 0) throw new NumberFormatException("Zero length BigInteger");
        int minus = val.lastIndexOf('-');
        int plus = val.lastIndexOf('+');
        if (minus > 0 || plus > 0 || minus == 0 && plus == 0) throw new NumberFormatException("Illegal embedded sign character");
        int at = minus == 0 || plus == 0 ? 1 : 0;
        if (at == length) throw new NumberFormatException("Zero length BigInteger");
        while (at < length && Character.digit(val.charAt(at), radix) == 0) at++;
        if (at == length) {
            signum = 0;
            words = NOTHING;
            return;
        }
        int size = digitsInWord(radix);
        int first = (length - at) % size;
        int[] groups = new int[(length - at + size - 1) / size];
        for (int i = groups.length - 1; i >= 0; i--) {
            int end = at + (i == groups.length - 1 && first != 0 ? first : size);
            groups[i] = Integer.parseInt(val.substring(at, end), radix);
            if (groups[i] < 0) throw new NumberFormatException("Illegal digit");
            at = end;
        }
        words = join(groups, 0, groups.length, power(radix, size));
        signum = minus == 0 ? -1 : 1;
    }

    public BigInteger(int numBits, Random rnd) {
        if (numBits < 0) throw new IllegalArgumentException("numBits must be non-negative");
        byte[] all = new byte[(int) (((long) numBits + 7) / 8)];
        if (all.length > 0) {
            rnd.nextBytes(all);
            all[0] &= (byte) ((1 << 8 - (8 * all.length - numBits)) - 1);
        }
        words = trim(packed(all, 0, all.length, 0));
        signum = words.length == 0 ? 0 : 1;
    }

    public BigInteger(int bitLength, int certainty, Random rnd) {
        if (bitLength < 2) throw new ArithmeticException("bitLength < 2");
        BigInteger prime = prime(bitLength, certainty, rnd);
        signum = 1;
        words = prime.words;
    }

    public static BigInteger probablePrime(int bitLength, Random rnd) {
        if (bitLength < 2) throw new ArithmeticException("bitLength < 2");
        return prime(bitLength, 100, rnd);
    }

    public static BigInteger valueOf(long val) {
        if (val == 0) return ZERO;
        if (val < -16 || val > 16) return made(val);
        int at = (int) val + 16;
        if (SMALL[at] == null) SMALL[at] = made(val);
        return SMALL[at];
    }

    private static BigInteger made(long val) {
        return val < 0 ? new BigInteger(-1, wordsOf(-val)) : new BigInteger(1, wordsOf(val));
    }

    private static BigInteger of(int signum, int[] words) {
        int[] all = trim(words);
        return all.length == 0 ? ZERO : new BigInteger(signum, all);
    }

    // The words of amounts.

    private static int[] trim(int[] all) {
        int size = all.length;
        while (size > 0 && all[size - 1] == 0) size--;
        return size == all.length ? all : size == 0 ? NOTHING : Arrays.copyOf(all, size);
    }

    /** @param val an amount, so the smallest long is 2 to the power of 63 */
    private static int[] wordsOf(long val) {
        return val >>> 32 == 0 ? val == 0 ? NOTHING : new int[] {(int) val} : new int[] {(int) val, (int) (val >>> 32)};
    }

    private static int[] packed(byte[] from, int off, int len, int fill) {
        int[] all = new int[(int) (((long) len + 3) / 4)];
        if (all.length > 0 && len % 4 != 0) all[all.length - 1] = fill;
        for (int i = 0; i < len; i++) {
            int place = len - 1 - i;
            all[place >> 2] = all[place >> 2] << 8 | from[off + i] & 0xff;
        }
        return all;
    }

    /** The complement of two in as many words. */
    private static int[] negated(int[] all) {
        int[] out = new int[all.length];
        boolean carry = true;
        for (int i = 0; i < all.length; i++) {
            out[i] = carry ? -all[i] : ~all[i];
            carry = carry && all[i] == 0;
        }
        return out;
    }

    private static int compare(int[] a, int[] b) {
        if (a.length != b.length) return a.length < b.length ? -1 : 1;
        for (int i = a.length - 1; i >= 0; i--) if (a[i] != b[i]) return Integer.compareUnsigned(a[i], b[i]);
        return 0;
    }

    private static int[] sum(int[] a, int[] b) {
        if (a.length < b.length) return sum(b, a);
        int[] out = new int[a.length + 1];
        long carry = 0;
        for (int i = 0; i < a.length; i++) {
            carry += (a[i] & LOW) + (i < b.length ? b[i] & LOW : 0);
            out[i] = (int) carry;
            carry >>>= 32;
        }
        out[a.length] = (int) carry;
        return trim(out);
    }

    /** @param a at least as large as b */
    private static int[] difference(int[] a, int[] b) {
        int[] out = new int[a.length];
        long borrow = 0;
        for (int i = 0; i < a.length; i++) {
            borrow += (a[i] & LOW) - (i < b.length ? b[i] & LOW : 0);
            out[i] = (int) borrow;
            borrow >>= 32;
        }
        return trim(out);
    }

    private static int[] product(int[] a, int[] b) {
        if (a.length == 0 || b.length == 0) return NOTHING;
        if (a.length >= LONG_FACTOR && b.length >= LONG_FACTOR) return longProduct(a, b);
        int[] out = new int[a.length + b.length];
        for (int i = 0; i < a.length; i++) {
            long factor = a[i] & LOW;
            long carry = 0;
            for (int k = 0; k < b.length; k++) {
                carry += factor * (b[k] & LOW) + (out[i + k] & LOW);
                out[i + k] = (int) carry;
                carry >>>= 32;
            }
            out[i + b.length] = (int) carry;
        }
        return trim(out);
    }

    /** By Karatsuba: (h x + l) (k x + m) = hk x^2 + ((h + l) (k + m) - hk - lm) x + lm. */
    private static int[] longProduct(int[] a, int[] b) {
        int half = Math.max(a.length, b.length) + 1 >> 1;
        int[] aLow = part(a, 0, half);
        int[] aHigh = part(a, half, a.length);
        int[] bLow = part(b, 0, half);
        int[] bHigh = part(b, half, b.length);
        int[] high = product(aHigh, bHigh);
        int[] low = product(aLow, bLow);
        int[] middle = difference(difference(product(sum(aHigh, aLow), sum(bHigh, bLow)), high), low);
        int[] out = new int[a.length + b.length];
        System.arraycopy(low, 0, out, 0, low.length);
        addAt(out, middle, half);
        addAt(out, high, 2 * half);
        return trim(out);
    }

    private static int[] part(int[] all, int from, int to) {
        if (from >= all.length) return NOTHING;
        return trim(Arrays.copyOfRange(all, from, Math.min(to, all.length)));
    }

    private static void addAt(int[] to, int[] more, int at) {
        long carry = 0;
        for (int i = 0; i < more.length || carry != 0; i++) {
            carry += (to[at + i] & LOW) + (i < more.length ? more[i] & LOW : 0);
            to[at + i] = (int) carry;
            carry >>>= 32;
        }
    }

    private static int[] shiftedLeft(int[] all, int count) {
        if (all.length == 0) return all;
        int whole = count >>> 5;
        int bits = count & 31;
        int[] out = new int[all.length + whole + 1];
        for (int i = 0; i < all.length; i++) {
            long each = (all[i] & LOW) << bits;
            out[i + whole] |= (int) each;
            out[i + whole + 1] = (int) (each >>> 32);
        }
        return trim(out);
    }

    /** What the shift takes away is lost. */
    private static int[] shiftedRight(int[] all, int count) {
        int whole = count >>> 5;
        int bits = count & 31;
        if (whole >= all.length) return NOTHING;
        int[] out = new int[all.length - whole];
        for (int i = 0; i < out.length; i++) {
            long each = all[i + whole] & LOW;
            if (i + whole + 1 < all.length) each |= (long) all[i + whole + 1] << 32;
            out[i] = (int) (each >>> bits);
        }
        return trim(out);
    }

    /** Divides in place and returns the rest. */
    private static int divideBy(int[] all, int size, int by) {
        long divisor = by & LOW;
        long rest = 0;
        for (int i = size - 1; i >= 0; i--) {
            long each = rest << 32 | all[i] & LOW;
            // The dividend can be more than the largest long.
            long quotient = each >= 0 ? each / divisor : Long.divideUnsigned(each, divisor);
            all[i] = (int) quotient;
            rest = each - quotient * divisor;
        }
        return (int) rest;
    }

    /**
     * The quotient and the rest, digit by digit in base 2^32 as on paper. The divisor starts with a
     * set bit after a shift, so each guess is at most two too large.
     */
    private static int[][] divided(int[] a, int[] b) {
        if (compare(a, b) < 0) return new int[][] {NOTHING, a};
        if (b.length == 1) {
            int[] out = a.clone();
            int rest = divideBy(out, out.length, b[0]);
            return new int[][] {trim(out), wordsOf(rest & LOW)};
        }
        int shift = Integer.numberOfLeadingZeros(b[b.length - 1]);
        int[] by = shiftedLeft(b, shift);
        int size = by.length;
        int[] rest = Arrays.copyOf(shiftedLeft(a, shift), a.length + 1);
        int[] out = new int[a.length - size + 1];
        long first = by[size - 1] & LOW;
        long second = by[size - 2] & LOW;
        for (int i = out.length - 1; i >= 0; i--) {
            long top = (long) rest[i + size] << 32 | rest[i + size - 1] & LOW;
            long guess = top >= 0 ? top / first : Long.divideUnsigned(top, first);
            long left = top - guess * first;
            while (guess > LOW || Long.compareUnsigned(guess * second, left << 32 | rest[i + size - 2] & LOW) > 0) {
                guess--;
                left += first;
                if (left > LOW) break;
            }
            long carry = 0;
            long borrow = 0;
            for (int k = 0; k < size; k++) {
                carry += guess * (by[k] & LOW);
                borrow += (rest[i + k] & LOW) - (carry & LOW);
                rest[i + k] = (int) borrow;
                carry >>>= 32;
                borrow >>= 32;
            }
            borrow += (rest[i + size] & LOW) - carry;
            rest[i + size] = (int) borrow;
            if (borrow < 0) {
                guess--;
                carry = 0;
                for (int k = 0; k < size; k++) {
                    carry += (rest[i + k] & LOW) + (by[k] & LOW);
                    rest[i + k] = (int) carry;
                    carry >>>= 32;
                }
                rest[i + size] += (int) carry;
            }
            out[i] = (int) guess;
        }
        return new int[][] {trim(out), shiftedRight(trim(rest), shift)};
    }

    // The text.

    /** How many digits always fit a positive int. */
    private static int digitsInWord(int radix) {
        int digits = 0;
        for (long all = radix; all < 1L << 31; all *= radix) digits++;
        return digits;
    }

    private static int power(int radix, int digits) {
        int all = 1;
        for (int i = 0; i < digits; i++) all *= radix;
        return all;
    }

    /** The amount of these digits in the given base, the lowest first. */
    private static int[] join(int[] digits, int from, int to, int base) {
        if (to - from <= LONG_TEXT) {
            int[] out = new int[to - from];
            for (int i = to - 1; i >= from; i--) {
                long carry = digits[i] & LOW;
                for (int k = 0; k < to - 1 - i || carry != 0; k++) {
                    carry += (out[k] & LOW) * (base & LOW);
                    out[k] = (int) carry;
                    carry >>>= 32;
                }
            }
            return trim(out);
        }
        int middle = from + (to - from >> 1);
        return sum(product(join(digits, middle, to, base), power(new int[] {base}, middle - from)), join(digits, from, middle, base));
    }

    private static int[] power(int[] base, int exponent) {
        int[] out = {1};
        for (int bit = Integer.highestOneBit(exponent); bit != 0; bit >>>= 1) {
            out = product(out, out);
            if ((exponent & bit) != 0) out = product(out, base);
        }
        return out;
    }

    /** @param digits how many to write, with zeros in front, or 0 for as many as there are */
    private static void write(int[] all, int radix, int digits, StringBuilder to) {
        if (all.length <= LONG_TEXT) {
            int size = digitsInWord(radix);
            int base = power(radix, size);
            int[] left = all.clone();
            int length = left.length;
            // A word is less than two groups.
            String[] groups = new String[2 * length + 1];
            int count = 0;
            int written = 0;
            while (length > 0) {
                groups[count] = Integer.toString(divideBy(left, length, base), radix);
                while (length > 0 && left[length - 1] == 0) length--;
                written = count * size + groups[count].length();
                count++;
            }
            for (int i = written; i < digits; i++) to.append('0');
            for (int i = count - 1; i >= 0; i--) {
                if (i < count - 1) for (int k = groups[i].length(); k < size; k++) to.append('0');
                to.append(groups[i]);
            }
            return;
        }
        // About half of the digits.
        int half = (int) (all.length * 16 / (Math.log(radix) / Math.log(2)));
        int[][] parts = divided(all, power(new int[] {radix}, half));
        write(parts[0], radix, Math.max(digits - half, 0), to);
        write(parts[1], radix, half, to);
    }

    public String toString() {
        return toString(10);
    }

    public String toString(int radix) {
        if (signum == 0) return "0";
        if (radix < Character.MIN_RADIX || radix > Character.MAX_RADIX) radix = 10;
        if (words.length == 1 && words[0] > 0) return Integer.toString(signum * words[0], radix);
        StringBuilder out = new StringBuilder();
        if (signum < 0) out.append('-');
        write(words, radix, 0, out);
        return out.toString();
    }

    // The arithmetic.

    public BigInteger add(BigInteger val) {
        return plus(val, val.signum);
    }

    public BigInteger subtract(BigInteger val) {
        return plus(val, -val.signum);
    }

    private BigInteger plus(BigInteger val, int sign) {
        if (sign == 0) return this;
        if (signum == 0) return sign == val.signum ? val : val.negate();
        if (signum == sign) return checked(sign, sum(words, val.words));
        int order = compare(words, val.words);
        if (order == 0) return ZERO;
        return order > 0 ? new BigInteger(signum, difference(words, val.words)) : new BigInteger(sign, difference(val.words, words));
    }

    /** The limit of Java: 2 to the power of 2^31 - 1 is too large. */
    private static BigInteger checked(int signum, int[] words) {
        if (words.length > 1 << 26 || words.length == 1 << 26 && words[words.length - 1] < 0) throw overflow();
        return of(signum, words);
    }

    private static ArithmeticException overflow() {
        return new ArithmeticException("BigInteger would overflow supported range");
    }

    public BigInteger multiply(BigInteger val) {
        if (val.signum == 0 || signum == 0) return ZERO;
        if ((long) words.length + val.words.length > (1 << 26) + 1) throw overflow();
        return checked(signum * val.signum, product(words, val.words));
    }

    private int[][] divided(BigInteger val) {
        if (val.signum == 0) throw new ArithmeticException("BigInteger divide by zero");
        return divided(words, val.words);
    }

    public BigInteger divide(BigInteger val) {
        return of(signum * val.signum, divided(val)[0]);
    }

    public BigInteger[] divideAndRemainder(BigInteger val) {
        int[][] parts = divided(val);
        return new BigInteger[] {of(signum * val.signum, parts[0]), of(signum, parts[1])};
    }

    public BigInteger remainder(BigInteger val) {
        return of(signum, divided(val)[1]);
    }

    public BigInteger pow(int exponent) {
        if (exponent < 0) throw new ArithmeticException("Negative exponent");
        if (signum == 0) return exponent == 0 ? ONE : this;
        int zeros = getLowestSetBit();
        // Twos are only shifted.
        long shift = (long) zeros * exponent;
        int[] odd = shiftedRight(words, zeros);
        if (shift + (long) (new BigInteger(1, odd).bitLength() - 1) * exponent >= Integer.MAX_VALUE) throw overflow();
        return checked(signum < 0 && (exponent & 1) != 0 ? -1 : 1, shiftedLeft(power(odd, exponent), (int) shift));
    }

    /** By Newton, from above: each step is the mean of the guess and of the quotient. */
    public BigInteger sqrt() {
        if (signum < 0) throw new ArithmeticException("Negative BigInteger");
        if (signum == 0) return ZERO;
        BigInteger guess = ONE.shiftLeft((bitLength() + 1) / 2);
        while (true) {
            BigInteger next = guess.add(divide(guess)).shiftRight(1);
            if (next.compareTo(guess) >= 0) return guess;
            guess = next;
        }
    }

    public BigInteger[] sqrtAndRemainder() {
        BigInteger root = sqrt();
        return new BigInteger[] {root, subtract(root.multiply(root))};
    }

    public BigInteger gcd(BigInteger val) {
        if (val.signum == 0) return abs();
        int[] a = words;
        int[] b = val.words;
        while (b.length > 2 || a.length > 2 && b.length > 0) {
            int[] rest = divided(a, b)[1];
            a = b;
            b = rest;
        }
        if (b.length == 0) return of(1, a);
        long x = low(a);
        long y = low(b);
        while (y != 0) {
            long rest = Long.remainderUnsigned(x, y);
            x = y;
            y = rest;
        }
        return of(1, wordsOf(x));
    }

    private static long low(int[] all) {
        return all.length == 0 ? 0 : all.length == 1 ? all[0] & LOW : (long) all[1] << 32 | all[0] & LOW;
    }

    public BigInteger abs() {
        return signum < 0 ? negate() : this;
    }

    public BigInteger negate() {
        return new BigInteger(-signum, words);
    }

    public int signum() {
        return signum;
    }

    public BigInteger mod(BigInteger m) {
        if (m.signum <= 0) throw new ArithmeticException("BigInteger: modulus not positive");
        BigInteger rest = remainder(m);
        return rest.signum < 0 ? rest.add(m) : rest;
    }

    public BigInteger modPow(BigInteger exponent, BigInteger m) {
        if (m.signum <= 0) throw new ArithmeticException("BigInteger: modulus not positive");
        if (m.equals(ONE)) return ZERO;
        BigInteger base = exponent.signum < 0 ? modInverse(m) : mod(m);
        int[] out = {1};
        // Four bits at a time.
        int[][] powers = new int[16][];
        powers[0] = out;
        for (int i = 1; i < 16; i++) powers[i] = divided(product(powers[i - 1], base.words), m.words)[1];
        int[] bits = exponent.words;
        for (int i = bits.length * 8 - 1; i >= 0; i--) {
            for (int k = 0; k < 4 && out.length > 0; k++) out = divided(product(out, out), m.words)[1];
            int next = bits[i >> 3] >>> (i & 7) * 4 & 15;
            if (next != 0) out = divided(product(out, powers[next]), m.words)[1];
        }
        return of(1, out);
    }

    /** By Euclid, with the factor of this number that belongs to each rest. */
    public BigInteger modInverse(BigInteger m) {
        if (m.signum != 1) throw new ArithmeticException("BigInteger: modulus not positive");
        if (m.equals(ONE)) return ZERO;
        BigInteger a = m;
        BigInteger b = mod(m);
        BigInteger before = ZERO;
        BigInteger factor = ONE;
        while (b.signum != 0) {
            BigInteger[] parts = a.divideAndRemainder(b);
            BigInteger next = before.subtract(parts[0].multiply(factor));
            before = factor;
            factor = next;
            a = b;
            b = parts[1];
        }
        if (!a.equals(ONE)) throw new ArithmeticException("BigInteger not invertible.");
        return before.signum < 0 ? before.add(m) : before;
    }

    // The bits, as if the number had endless copies of its sign in front.

    public BigInteger shiftLeft(int n) {
        if (signum == 0 || n == 0) return this;
        if (n < 0) return down(-(long) n);
        if ((long) bitLength(words) + n > Integer.MAX_VALUE) throw overflow();
        return new BigInteger(signum, shiftedLeft(words, n));
    }

    public BigInteger shiftRight(int n) {
        if (signum == 0 || n == 0) return this;
        return n < 0 ? n == Integer.MIN_VALUE ? throwOverflow() : shiftLeft(-n) : down(n);
    }

    private static BigInteger throwOverflow() {
        throw overflow();
    }

    private BigInteger down(long count) {
        if (count >= bitLength(words)) return signum < 0 ? valueOf(-1) : ZERO;
        int n = (int) count;
        int[] out = shiftedRight(words, n);
        // A negative number is rounded down.
        return of(signum, signum < 0 && getLowestSetBit() < n ? sum(out, ONE.words) : out);
    }

    private int word(int at) {
        if (at >= words.length) return signum < 0 ? -1 : 0;
        if (signum >= 0) return words[at];
        return at <= lowestWord() ? -words[at] : ~words[at];
    }

    /** The first one that is not zero. */
    private int lowestWord() {
        int at = 0;
        while (words[at] == 0) at++;
        return at;
    }

    /** All words and one of the sign, in the complement of two. */
    private int[] complement(int size) {
        int[] all = Arrays.copyOf(words, size);
        return signum < 0 ? negated(all) : all;
    }

    private static BigInteger ofComplement(int[] all) {
        return all[all.length - 1] < 0 ? of(-1, negated(all)) : of(1, all);
    }

    public BigInteger and(BigInteger val) {
        int[] a = complement(Math.max(words.length, val.words.length) + 1);
        int[] b = val.complement(a.length);
        for (int i = 0; i < a.length; i++) a[i] &= b[i];
        return ofComplement(a);
    }

    public BigInteger or(BigInteger val) {
        int[] a = complement(Math.max(words.length, val.words.length) + 1);
        int[] b = val.complement(a.length);
        for (int i = 0; i < a.length; i++) a[i] |= b[i];
        return ofComplement(a);
    }

    public BigInteger xor(BigInteger val) {
        int[] a = complement(Math.max(words.length, val.words.length) + 1);
        int[] b = val.complement(a.length);
        for (int i = 0; i < a.length; i++) a[i] ^= b[i];
        return ofComplement(a);
    }

    public BigInteger not() {
        return negate().subtract(ONE);
    }

    public BigInteger andNot(BigInteger val) {
        return and(val.not());
    }

    public boolean testBit(int n) {
        if (n < 0) throw new ArithmeticException("Negative bit address");
        return (word(n >>> 5) >>> (n & 31) & 1) != 0;
    }

    public BigInteger setBit(int n) {
        return testBit(n) ? this : flipBit(n);
    }

    public BigInteger clearBit(int n) {
        return testBit(n) ? flipBit(n) : this;
    }

    public BigInteger flipBit(int n) {
        if (n < 0) throw new ArithmeticException("Negative bit address");
        int[] all = complement(Math.max(words.length, (n >>> 5) + 1) + 1);
        all[n >>> 5] ^= 1 << (n & 31);
        return ofComplement(all);
    }

    public int getLowestSetBit() {
        if (signum == 0) return -1;
        int at = lowestWord();
        return at * 32 + Integer.numberOfTrailingZeros(words[at]);
    }

    private static int bitLength(int[] words) {
        return words.length == 0 ? 0 : words.length * 32 - Integer.numberOfLeadingZeros(words[words.length - 1]);
    }

    public int bitLength() {
        int bits = bitLength(words);
        // The sign bit of -2^n is the one of the amount.
        return signum < 0 && getLowestSetBit() == bits - 1 ? bits - 1 : bits;
    }

    public int bitCount() {
        int count = 0;
        for (int each : words) count += Integer.bitCount(each);
        return signum < 0 ? count + getLowestSetBit() - 1 : count;
    }

    // Primes.

    private static final int[] SMALL_PRIMES = {2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37, 41, 43, 47, 53, 59, 61, 67, 71, 73, 79, 83, 89, 97};

    private static BigInteger prime(int bits, int certainty, Random random) {
        while (true) {
            BigInteger candidate = new BigInteger(bits, random).setBit(bits - 1);
            if (bits > 2) candidate = candidate.setBit(0);
            if (candidate.isProbablePrime(certainty)) return candidate;
        }
    }

    public BigInteger nextProbablePrime() {
        if (signum < 0) throw new ArithmeticException("start < 0: " + this);
        if (compareTo(TWO) < 0) return TWO;
        BigInteger next = testBit(0) ? add(TWO) : add(ONE);
        while (!next.isProbablePrime(100)) next = next.add(TWO);
        return next;
    }

    /**
     * By Miller and Rabin. The first thirteen primes as bases leave no doubt below 3.3 * 10^24. Above it
     * more bases are taken at random, each of which finds three of four numbers that are no prime.
     */
    public boolean isProbablePrime(int certainty) {
        if (certainty <= 0) return true;
        BigInteger n = abs();
        for (int prime : SMALL_PRIMES) {
            if (n.words.length == 1 && n.words[0] == prime) return true;
            if (divideBy(n.words.clone(), n.words.length, prime) == 0) return false;
        }
        if (n.equals(ONE)) return false;
        BigInteger less = n.subtract(ONE);
        int twos = less.getLowestSetBit();
        BigInteger odd = less.shiftRight(twos);
        for (int i = 0; i < 13; i++) if (!passes(valueOf(SMALL_PRIMES[i]), n, less, odd, twos)) return false;
        if (n.bitLength() <= 81) return true;
        Random random = new Random();
        for (int i = Math.min(certainty, 100) / 2; i >= 0; i--) {
            BigInteger base = new BigInteger(n.bitLength() - 1, random);
            if (base.compareTo(ONE) > 0 && !passes(base, n, less, odd, twos)) return false;
        }
        return true;
    }

    private static boolean passes(BigInteger base, BigInteger n, BigInteger less, BigInteger odd, int twos) {
        BigInteger power = base.modPow(odd, n);
        if (power.equals(ONE) || power.equals(less)) return true;
        for (int i = 1; i < twos; i++) {
            power = power.multiply(power).mod(n);
            if (power.equals(less)) return true;
        }
        return false;
    }

    // Comparisons and conversions.

    public int compareTo(BigInteger val) {
        if (signum != val.signum) return signum > val.signum ? 1 : -1;
        int order = compare(words, val.words);
        return signum < 0 ? -order : order;
    }

    public boolean equals(Object x) {
        return x == this || x instanceof BigInteger && signum == ((BigInteger) x).signum && Arrays.equals(words, ((BigInteger) x).words);
    }

    public BigInteger min(BigInteger val) {
        return compareTo(val) < 0 ? this : val;
    }

    public BigInteger max(BigInteger val) {
        return compareTo(val) > 0 ? this : val;
    }

    public int hashCode() {
        int hash = 0;
        for (int i = words.length - 1; i >= 0; i--) hash = 31 * hash + words[i];
        return hash * signum;
    }

    public byte[] toByteArray() {
        byte[] out = new byte[bitLength() / 8 + 1];
        for (int i = 0; i < out.length; i++) out[out.length - 1 - i] = (byte) (word(i >> 2) >> 8 * (i & 3));
        return out;
    }

    public int intValue() {
        return signum == 0 ? 0 : signum * words[0];
    }

    public long longValue() {
        return signum * low(words);
    }

    public float floatValue() {
        int bits = bitLength(words);
        if (bits < 64) return longValue();
        if (bits > 128) return signum * Float.POSITIVE_INFINITY;
        return signum * Math.scalb((float) rounding(bits), bits - 62);
    }

    public double doubleValue() {
        int bits = bitLength(words);
        if (bits < 64) return longValue();
        if (bits > 1024) return signum * Double.POSITIVE_INFINITY;
        return signum * Math.scalb((double) rounding(bits), bits - 62);
    }

    /** The first 62 bits, the last of them set if any of those that follow is. It rounds like the number. */
    private long rounding(int bits) {
        long top = low(shiftedRight(words, bits - 62));
        return getLowestSetBit() < bits - 62 ? top | 1 : top;
    }

    public long longValueExact() {
        if (bitLength() > 63) throw new ArithmeticException("BigInteger out of long range");
        return longValue();
    }

    public int intValueExact() {
        if (bitLength() > 31) throw new ArithmeticException("BigInteger out of int range");
        return intValue();
    }

    public short shortValueExact() {
        if (bitLength() > 15) throw new ArithmeticException("BigInteger out of short range");
        return shortValue();
    }

    public byte byteValueExact() {
        if (bitLength() > 7) throw new ArithmeticException("BigInteger out of byte range");
        return byteValue();
    }

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("signum", int.class), new ObjectStreamField("magnitude", byte[].class), new ObjectStreamField("bitCount", int.class),
        new ObjectStreamField("bitLength", int.class), new ObjectStreamField("firstNonzeroByteNum", int.class), new ObjectStreamField("lowestSetBit", int.class)
    };

    private void writeObject(ObjectOutputStream s) throws IOException {
        byte[] magnitude = abs().toByteArray();
        // Without the byte for the sign.
        if (magnitude[0] == 0) magnitude = Arrays.copyOfRange(magnitude, 1, magnitude.length);
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("signum", signum);
        fields.put("magnitude", magnitude);
        // What an old Java takes for not known.
        fields.put("bitCount", -1);
        fields.put("bitLength", -1);
        fields.put("firstNonzeroByteNum", -2);
        fields.put("lowestSetBit", -2);
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = s.readFields();
        int sign = fields.get("signum", -2);
        byte[] magnitude = (byte[]) fields.get("magnitude", null);
        if (sign < -1 || sign > 1) throw new StreamCorruptedException("BigInteger: Invalid signum value");
        words = trim(packed(magnitude, 0, magnitude.length, 0));
        if (words.length == 0 != (sign == 0)) throw new StreamCorruptedException("BigInteger: signum-magnitude mismatch");
        signum = sign;
    }
}
