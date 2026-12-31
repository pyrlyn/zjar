package java.security.spec;

import java.math.BigInteger;

public class ECPoint {
    public static final ECPoint POINT_INFINITY = new ECPoint();

    private final BigInteger x;
    private final BigInteger y;

    private ECPoint() {
        x = null;
        y = null;
    }

    public ECPoint(BigInteger x, BigInteger y) {
        if (x == null || y == null) throw new NullPointerException("affine coordinate x or y is null");
        this.x = x;
        this.y = y;
    }

    public BigInteger getAffineX() {
        return x;
    }

    public BigInteger getAffineY() {
        return y;
    }

    public boolean equals(Object obj) {
        return this == obj || this != POINT_INFINITY && obj instanceof ECPoint other && x.equals(other.x) && y.equals(other.y);
    }

    public int hashCode() {
        // Java adds before it shifts.
        return this == POINT_INFINITY ? 0 : x.hashCode() << 5 + y.hashCode();
    }
}
