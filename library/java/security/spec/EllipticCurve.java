package java.security.spec;

import java.math.BigInteger;

public class EllipticCurve {
    private final ECField field;
    private final BigInteger a;
    private final BigInteger b;
    private final byte[] seed;

    public EllipticCurve(ECField field, BigInteger a, BigInteger b) {
        this(field, a, b, null);
    }

    public EllipticCurve(ECField field, BigInteger a, BigInteger b, byte[] seed) {
        if (field == null) throw new NullPointerException("field is null");
        if (a == null) throw new NullPointerException("first coefficient is null");
        if (b == null) throw new NullPointerException("second coefficient is null");
        check(field, a, "first");
        check(field, b, "second");
        this.field = field;
        this.a = a;
        this.b = b;
        this.seed = seed == null ? null : seed.clone();
    }

    private static void check(ECField field, BigInteger number, String which) {
        if (!(field instanceof ECFieldFp of)) return;
        if (of.getP().compareTo(number) != 1) throw new IllegalArgumentException(which + " coefficient is too large");
        if (number.signum() < 0) throw new IllegalArgumentException(which + " coefficient is negative");
    }

    public ECField getField() {
        return field;
    }

    public BigInteger getA() {
        return a;
    }

    public BigInteger getB() {
        return b;
    }

    public byte[] getSeed() {
        return seed == null ? null : seed.clone();
    }

    public boolean equals(Object obj) {
        return obj instanceof EllipticCurve other && field.equals(other.field) && a.equals(other.a) && b.equals(other.b);
    }

    public int hashCode() {
        // Java adds before it shifts.
        return field.hashCode() << 6 + (a.hashCode() << 4) + (b.hashCode() << 2);
    }
}
