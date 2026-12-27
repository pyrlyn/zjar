// The functions of java.lang.StrictMath that have to give the results of
// fdlibm 5.3, the C library that its specification names. The C library of
// macOS gives others. The operations and their order are those of fdlibm, so
// nothing here may be simplified or fused.
//
// ====================================================
// Copyright (C) 1993, 2004 by Sun Microsystems, Inc. All rights reserved.
//
// Developed at SunSoft, a Sun Microsystems, Inc. business.
// Permission to use, copy, modify, and distribute this
// software is freely granted, provided that this notice
// is preserved.
// ====================================================

#include <math.h>
#include <stdbool.h>
#include <stdint.h>
#include <string.h>

#pragma STDC FP_CONTRACT OFF

static uint64_t bits_of(double x) {
    uint64_t bits;
    memcpy(&bits, &x, sizeof bits);
    return bits;
}

static double of_bits(uint64_t bits) {
    double x;
    memcpy(&x, &bits, sizeof x);
    return x;
}

// The upper half has the sign, the exponent and 20 digits.
static int32_t high(double x) {
    return (int32_t)(bits_of(x) >> 32);
}

static uint32_t low(double x) {
    return (uint32_t)bits_of(x);
}

static double with_high(double x, int32_t half) {
    return of_bits((uint64_t)(uint32_t)half << 32 | low(x));
}

static double without_low(double x) {
    return of_bits(bits_of(x) >> 32 << 32);
}

// x * 2^k for a result that is not subnormal.
static double times_two_to(double x, int32_t k) {
    return with_high(x, (int32_t)((uint32_t)high(x) + ((uint32_t)k << 20)));
}

static const double ln2_hi = 6.93147180369123816490e-01, ln2_lo = 1.90821492927058770002e-10, invln2 = 1.44269504088896338700e+00;
static const double two54 = 0x1p54;
static const double pi = 3.14159265358979311600e+00, pi_lo = 1.2246467991473531772e-16;
static const double pio2_hi = 1.57079632679489655800e+00, pio2_lo = 6.12323399573676603587e-17;
static const double pio4_hi = 7.85398163397448278999e-01, pio4_lo = 3.06161699786838301793e-17;

// ---- sin, cos, tan ----

// For |x| up to pi/4, where x + y is the angle.
static double kernel_sin(double x, double y, bool has_y) {
    static const double
        S1 = -1.66666666666666324348e-01, S2 = 8.33333333332248946124e-03, S3 = -1.98412698298579493134e-04,
        S4 = 2.75573137070700676789e-06, S5 = -2.50507602534068634195e-08, S6 = 1.58969099521155010221e-10;
    if ((high(x) & 0x7fffffff) < 0x3e400000) return x;
    double z = x * x;
    double v = z * x;
    double r = S2 + z * (S3 + z * (S4 + z * (S5 + z * S6)));
    if (!has_y) return x + v * (S1 + z * r);
    return x - ((z * (0.5 * y - v * r) - y) - v * S1);
}

static double kernel_cos(double x, double y) {
    static const double
        C1 = 4.16666666666666019037e-02, C2 = -1.38888888888741095749e-03, C3 = 2.48015872894767294178e-05,
        C4 = -2.75573143513906633035e-07, C5 = 2.08757232129817482790e-09, C6 = -1.13596475577881948265e-11;
    int32_t ix = high(x) & 0x7fffffff;
    if (ix < 0x3e400000) return 1;
    double z = x * x;
    double r = z * (C1 + z * (C2 + z * (C3 + z * (C4 + z * (C5 + z * C6)))));
    if (ix < 0x3FD33333) return 1 - (0.5 * z - (z * r - x * y));
    double qx = ix > 0x3fe90000 ? 0.28125 : with_high(0, ix - 0x00200000);
    double hz = 0.5 * z - qx;
    double a = 1 - qx;
    return a - (hz - (z * r - x * y));
}

// The tangent for k = 1 and -1 divided by it for k = -1.
static double kernel_tan(double x, double y, int32_t k) {
    static const double T[] = {
        3.33333333333334091986e-01, 1.33333333333201242699e-01, 5.39682539762260521377e-02, 2.18694882948595424599e-02,
        8.86323982359930005737e-03, 3.59207910759131235356e-03, 1.45620945432529025516e-03, 5.88041240820264096874e-04,
        2.46463134818469906812e-04, 7.81794442939557092300e-05, 7.14072491382608190305e-05, -1.85586374855275456654e-05,
        2.59073051863633712884e-05,
    };
    int32_t hx = high(x);
    int32_t ix = hx & 0x7fffffff;
    double w, r;
    if (ix < 0x3e300000) {
        if (k == 1) return x;
        w = x + y;
        r = y;
    } else {
        if (ix >= 0x3FE59428) {
            if (hx < 0) {
                x = -x;
                y = -y;
            }
            double z = pio4_hi - x;
            w = pio4_lo - y;
            x = z + w;
            y = 0;
        }
        double z = x * x;
        w = z * z;
        r = T[1] + w * (T[3] + w * (T[5] + w * (T[7] + w * (T[9] + w * T[11]))));
        double v = z * (T[2] + w * (T[4] + w * (T[6] + w * (T[8] + w * (T[10] + w * T[12])))));
        double s = z * x;
        r = y + z * (s * (r + v) + y);
        r += T[0] * s;
        w = x + r;
        if (ix >= 0x3FE59428) {
            v = (double)k;
            return (double)(1 - ((hx >> 30) & 2)) * (v - 2.0 * (x - (w * w / (w + v) - r)));
        }
        if (k == 1) return w;
    }
    // -1 / (x + r), with more digits than one division gives.
    double z = without_low(w);
    double v = r - (z - x);
    double a = -1.0 / w;
    double t = without_low(a);
    double s = 1.0 + t * z;
    return t + a * (s + t * v);
}

// The remainder of a large x by pi/2, with as many digits of 2/pi as it needs.
// x is the sum of the `nx` parts of 24 digits, the first times 2^e0.
static int32_t kernel_rem_pio2(const double *x, double *y, int32_t e0, int32_t nx) {
    static const int32_t two_over_pi[] = {
        0xA2F983, 0x6E4E44, 0x1529FC, 0x2757D1, 0xF534DD, 0xC0DB62, 0x95993C, 0x439041, 0xFE5163, 0xABDEBB, 0xC561B7,
        0x246E3A, 0x424DD2, 0xE00649, 0x2EEA09, 0xD1921C, 0xFE1DEB, 0x1CB129, 0xA73EE8, 0x8235F5, 0x2EBB44, 0x84E99C,
        0x7026B4, 0x5F7E41, 0x3991D6, 0x398353, 0x39F49C, 0x845F8B, 0xBDF928, 0x3B1FF8, 0x97FFDE, 0x05980F, 0xEF2F11,
        0x8B5A0A, 0x6D1F6D, 0x367ECF, 0x27CB09, 0xB74F46, 0x3F669E, 0x5FEA2D, 0x7527BA, 0xC7EBE5, 0xF17B3D, 0x0739F7,
        0x8A5292, 0xEA6BFB, 0x5FB11F, 0x8D5D08, 0x560330, 0x46FC7B, 0x6BABF0, 0xCFBC20, 0x9AF436, 0x1DA9E3, 0x91615E,
        0xE61B08, 0x659985, 0x5F14A0, 0x68408D, 0xFFD880, 0x4D7327, 0x310606, 0x1556CA, 0x73A8C9, 0x60E27B, 0xC08C6B,
    };
    static const double PIo2[] = {
        1.57079625129699707031e+00, 7.54978941586159635335e-08, 5.39030252995776476554e-15, 3.28200341580791294123e-22,
        1.27065575308067607349e-29, 1.22933308981111328932e-36, 2.73370053816464559624e-44, 2.16741683877804819444e-51,
    };
    enum { jk = 4 };
    int32_t iq[20];
    double f[20], fq[20], q[20];
    int32_t jx = nx - 1;
    int32_t jv = e0 < 27 ? 0 : (e0 - 3) / 24;
    int32_t q0 = e0 - 24 * (jv + 1);
    for (int32_t i = 0; i <= jx + jk; i++) f[i] = jv - jx + i < 0 ? 0 : (double)two_over_pi[jv - jx + i];
    int32_t jz = -1;
    int32_t n, ih;
    double z;
    int32_t last = jk;
    do {
        while (jz < last) {
            jz++;
            if (jz > jk) f[jx + jz] = (double)two_over_pi[jv + jz];
            double sum = 0;
            for (int32_t j = 0; j <= jx; j++) sum += x[j] * f[jx + jz - j];
            q[jz] = sum;
        }
        z = q[jz];
        for (int32_t i = 0, j = jz; j > 0; i++, j--) {
            double fw = (double)(int32_t)(0x1p-24 * z);
            iq[i] = (int32_t)(z - 0x1p24 * fw);
            z = q[j - 1] + fw;
        }
        z = scalbn(z, q0);
        z -= 8.0 * floor(z * 0.125);
        n = (int32_t)z;
        z -= (double)n;
        ih = 0;
        if (q0 > 0) {
            int32_t i = iq[jz - 1] >> (24 - q0);
            n += i;
            iq[jz - 1] -= i << (24 - q0);
            ih = iq[jz - 1] >> (23 - q0);
        } else if (q0 == 0) {
            ih = iq[jz - 1] >> 23;
        } else if (z >= 0.5) {
            ih = 2;
        }
        if (ih > 0) {
            n += 1;
            bool carry = false;
            for (int32_t i = 0; i < jz; i++) {
                int32_t j = iq[i];
                if (carry) {
                    iq[i] = 0xffffff - j;
                } else if (j != 0) {
                    carry = true;
                    iq[i] = 0x1000000 - j;
                }
            }
            if (q0 == 1) iq[jz - 1] &= 0x7fffff;
            if (q0 == 2) iq[jz - 1] &= 0x3fffff;
            if (ih == 2) {
                z = 1 - z;
                if (carry) z -= scalbn(1, q0);
            }
        }
        last = jz;
        if (z == 0) {
            int32_t any = 0;
            for (int32_t i = jz - 1; i >= jk; i--) any |= iq[i];
            if (any == 0) {
                int32_t k = 1;
                while (iq[jk - k] == 0) k++;
                last = jz + k;
            }
        }
    } while (last != jz);
    if (z == 0) {
        do {
            jz--;
            q0 -= 24;
        } while (iq[jz] == 0);
    } else {
        z = scalbn(z, -q0);
        if (z >= 0x1p24) {
            double fw = (double)(int32_t)(0x1p-24 * z);
            iq[jz] = (int32_t)(z - 0x1p24 * fw);
            jz += 1;
            q0 += 24;
            iq[jz] = (int32_t)fw;
        } else {
            iq[jz] = (int32_t)z;
        }
    }
    double fw = scalbn(1, q0);
    for (int32_t i = jz; i >= 0; i--) {
        q[i] = fw * (double)iq[i];
        fw *= 0x1p-24;
    }
    for (int32_t i = jz; i >= 0; i--) {
        fw = 0;
        for (int32_t k = 0; k <= jk && k <= jz - i; k++) fw += PIo2[k] * q[i + k];
        fq[jz - i] = fw;
    }
    fw = 0;
    for (int32_t i = jz; i >= 0; i--) fw += fq[i];
    y[0] = ih == 0 ? fw : -fw;
    fw = fq[0] - fw;
    for (int32_t i = 1; i <= jz; i++) fw += fq[i];
    y[1] = ih == 0 ? fw : -fw;
    return n & 7;
}

// y[0] + y[1] is x less the nearest multiple of pi/2. The result tells which.
static int32_t rem_pio2(double x, double *y) {
    static const double
        invpio2 = 6.36619772367581382433e-01, pio2_1 = 1.57079632673412561417e+00, pio2_1t = 6.07710050650619224932e-11,
        pio2_2 = 6.07710050630396597660e-11, pio2_2t = 2.02226624879595063154e-21, pio2_3 = 2.02226624871116645580e-21,
        pio2_3t = 8.47842766036889956997e-32;
    int32_t hx = high(x);
    int32_t ix = hx & 0x7fffffff;
    double t = fabs(x);
    int32_t n;
    if (ix <= 0x413921fb) {
        n = ix < 0x4002d97c ? 1 : (int32_t)(t * invpio2 + 0.5);
        double fn = (double)n;
        double r = t - fn * pio2_1;
        double w = fn * pio2_1t;
        y[0] = r - w;
        int32_t exponent = ix >> 20;
        // More digits if these cancelled. fdlibm asks a table first, which
        // changes no result.
        if (exponent - (high(y[0]) >> 20 & 0x7ff) > 16) {
            t = r;
            w = fn * pio2_2;
            r = t - w;
            w = fn * pio2_2t - ((t - r) - w);
            y[0] = r - w;
            if (exponent - (high(y[0]) >> 20 & 0x7ff) > 49) {
                t = r;
                w = fn * pio2_3;
                r = t - w;
                w = fn * pio2_3t - ((t - r) - w);
                y[0] = r - w;
            }
        }
        y[1] = (r - y[0]) - w;
    } else {
        int32_t e0 = (ix >> 20) - 1046;
        double z = with_high(t, ix - e0 * 0x100000);
        double tx[3];
        for (int32_t i = 0; i < 2; i++) {
            tx[i] = (double)(int32_t)z;
            z = (z - tx[i]) * 0x1p24;
        }
        tx[2] = z;
        int32_t nx = 3;
        while (tx[nx - 1] == 0) nx--;
        n = kernel_rem_pio2(tx, y, e0, nx);
    }
    if (hx < 0) {
        y[0] = -y[0];
        y[1] = -y[1];
        return -n;
    }
    return n;
}

double fdlibm_sin(double x) {
    if (x - x != 0) return NAN;
    double y[2] = {x, 0};
    if ((high(x) & 0x7fffffff) <= 0x3fe921fb) return kernel_sin(x, 0, false);
    int32_t n = rem_pio2(x, y);
    double result = n & 1 ? kernel_cos(y[0], y[1]) : kernel_sin(y[0], y[1], true);
    return n & 2 ? -result : result;
}

double fdlibm_cos(double x) {
    if (x - x != 0) return NAN;
    if ((high(x) & 0x7fffffff) <= 0x3fe921fb) return kernel_cos(x, 0);
    double y[2];
    int32_t n = rem_pio2(x, y);
    double result = n & 1 ? kernel_sin(y[0], y[1], true) : kernel_cos(y[0], y[1]);
    return (n + 1) & 2 ? -result : result;
}

double fdlibm_tan(double x) {
    if (x - x != 0) return NAN;
    if ((high(x) & 0x7fffffff) <= 0x3fe921fb) return kernel_tan(x, 0, 1);
    double y[2];
    int32_t n = rem_pio2(x, y);
    return kernel_tan(y[0], y[1], 1 - ((n & 1) << 1));
}

// ---- asin, acos, atan ----

static double asin_ratio(double t) {
    static const double
        pS0 = 1.66666666666666657415e-01, pS1 = -3.25565818622400915405e-01, pS2 = 2.01212532134862925881e-01,
        pS3 = -4.00555345006794114027e-02, pS4 = 7.91534994289814532176e-04, pS5 = 3.47933107596021167570e-05,
        qS1 = -2.40339491173441421878e+00, qS2 = 2.02094576023350569471e+00, qS3 = -6.88283971605453293030e-01,
        qS4 = 7.70381505559019352791e-02;
    double p = t * (pS0 + t * (pS1 + t * (pS2 + t * (pS3 + t * (pS4 + t * pS5)))));
    double q = 1 + t * (qS1 + t * (qS2 + t * (qS3 + t * qS4)));
    return p / q;
}

double fdlibm_asin(double x) {
    int32_t ix = high(x) & 0x7fffffff;
    if (ix >= 0x3ff00000) return fabs(x) == 1 ? x * pio2_hi + x * pio2_lo : NAN;
    if (ix < 0x3e400000) return x;
    if (ix < 0x3fe00000) return x + x * asin_ratio(x * x);
    double t = (1 - fabs(x)) * 0.5;
    double r = asin_ratio(t);
    double s = sqrt(t);
    if (ix >= 0x3FEF3333) {
        t = pio2_hi - (2.0 * (s + s * r) - pio2_lo);
    } else {
        double w = without_low(s);
        double c = (t - w * w) / (s + w);
        double p = 2.0 * s * r - (pio2_lo - 2.0 * c);
        double q = pio4_hi - 2.0 * w;
        t = pio4_hi - (p - q);
    }
    return x > 0 ? t : -t;
}

double fdlibm_acos(double x) {
    int32_t ix = high(x) & 0x7fffffff;
    if (ix >= 0x3ff00000) return x == 1 ? 0 : x == -1 ? pi + 2.0 * pio2_lo : NAN;
    if (ix <= 0x3c600000) return pio2_hi + pio2_lo;
    if (ix < 0x3fe00000) return pio2_hi - (x - (pio2_lo - x * asin_ratio(x * x)));
    if (x < 0) {
        double z = (1 + x) * 0.5;
        double s = sqrt(z);
        double w = asin_ratio(z) * s - pio2_lo;
        return pi - 2.0 * (s + w);
    }
    double z = (1 - x) * 0.5;
    double s = sqrt(z);
    double df = without_low(s);
    double c = (z - df * df) / (s + df);
    double w = asin_ratio(z) * s + c;
    return 2.0 * (df + w);
}

double fdlibm_atan(double x) {
    static const double hi[] = {4.63647609000806093515e-01, 7.85398163397448278999e-01, 9.82793723247329054082e-01, 1.57079632679489655800e+00};
    static const double lo[] = {2.26987774529616870924e-17, 3.06161699786838301793e-17, 1.39033110312309984516e-17, 6.12323399573676603587e-17};
    static const double aT[] = {
        3.33333333333329318027e-01, -1.99999999998764832476e-01, 1.42857142725034663711e-01, -1.11111104054623557880e-01,
        9.09088713343650656196e-02, -7.69187620504482999495e-02, 6.66107313738753120669e-02, -5.83357013379057348645e-02,
        4.97687799461593236017e-02, -3.65315727442169155270e-02, 1.62858201153657823623e-02,
    };
    int32_t ix = high(x) & 0x7fffffff;
    if (x != x) return x;
    if (ix >= 0x44100000) return x > 0 ? hi[3] + lo[3] : -hi[3] - lo[3];
    if (ix < 0x3e200000) return x;
    double a = fabs(x);
    int32_t id = -1;
    if (ix < 0x3fdc0000) {
        a = x;
    } else if (ix < 0x3fe60000) {
        id = 0;
        a = (2.0 * a - 1) / (2.0 + a);
    } else if (ix < 0x3ff30000) {
        id = 1;
        a = (a - 1) / (a + 1);
    } else if (ix < 0x40038000) {
        id = 2;
        a = (a - 1.5) / (1 + 1.5 * a);
    } else {
        id = 3;
        a = -1.0 / a;
    }
    double z = a * a;
    double w = z * z;
    double s1 = z * (aT[0] + w * (aT[2] + w * (aT[4] + w * (aT[6] + w * (aT[8] + w * aT[10])))));
    double s2 = w * (aT[1] + w * (aT[3] + w * (aT[5] + w * (aT[7] + w * aT[9]))));
    if (id < 0) return a - a * (s1 + s2);
    z = hi[id] - ((a * (s1 + s2) - lo[id]) - a);
    return x < 0 ? -z : z;
}

double fdlibm_atan2(double y, double x) {
    if (x != x || y != y) return NAN;
    if (x == 1) return fdlibm_atan(y);
    bool left = signbit(x);
    if (y == 0) return left ? copysign(pi, y) : y;
    if (x == 0) return copysign(pio2_hi, y);
    if (isinf(x)) {
        if (isinf(y)) return copysign(left ? 3.0 * pio4_hi : pio4_hi, y);
        return copysign(left ? pi : 0, y);
    }
    if (isinf(y)) return copysign(pio2_hi, y);
    int32_t k = ((high(y) & 0x7fffffff) - (high(x) & 0x7fffffff)) >> 20;
    double z;
    if (k > 60) {
        z = pio2_hi + 0.5 * pi_lo;
    } else if (left && k < -60) {
        z = 0;
    } else {
        z = fdlibm_atan(fabs(y / x));
    }
    if (!left) return signbit(y) ? -z : z;
    return signbit(y) ? (z - pi_lo) - pi : pi - (z - pi_lo);
}

// ---- exp and its relatives ----

static const double
    P1 = 1.66666666666666019037e-01, P2 = -2.77777777770155933842e-03, P3 = 6.61375632143793436117e-05,
    P4 = -1.65339022054652515390e-06, P5 = 4.13813679705723846039e-08;
static const double most = 7.09782712893383973096e+02;

double fdlibm_exp(double x) {
    if (x != x) return x;
    if (x > most) return INFINITY;
    if (x < -7.45133219101941108420e+02) return 0;
    int32_t ix = high(x) & 0x7fffffff;
    if (ix < 0x3e300000) return 1 + x;
    int32_t k = 0;
    double hi = 0, lo = 0;
    if (ix > 0x3fd62e42) {
        if (ix < 0x3FF0A2B2) {
            k = x < 0 ? -1 : 1;
        } else {
            k = (int32_t)(invln2 * x + (x < 0 ? -0.5 : 0.5));
        }
        hi = x - (double)k * ln2_hi;
        lo = (double)k * ln2_lo;
        x = hi - lo;
    }
    double t = x * x;
    double c = x - t * (P1 + t * (P2 + t * (P3 + t * (P4 + t * P5))));
    if (k == 0) return 1 - ((x * c) / (c - 2.0) - x);
    double y = 1 - ((lo - (x * c) / (2.0 - c)) - hi);
    if (k >= -1021) return times_two_to(y, k);
    return times_two_to(y, k + 1000) * 0x1p-1000;
}

double fdlibm_expm1(double x) {
    static const double
        Q1 = -3.33333333333331316428e-02, Q2 = 1.58730158725481460165e-03, Q3 = -7.93650757867487942473e-05,
        Q4 = 4.00821782732936239552e-06, Q5 = -2.01099218183624371326e-07;
    int32_t ix = high(x) & 0x7fffffff;
    if (x != x) return x;
    if (x > most) return INFINITY;
    if (ix >= 0x4043687A && x < 0) return -1;
    if (ix < 0x3c900000) return x;
    int32_t k = 0;
    double c = 0;
    if (ix > 0x3fd62e42) {
        if (ix < 0x3FF0A2B2) {
            k = x < 0 ? -1 : 1;
        } else {
            k = (int32_t)(invln2 * x + (x < 0 ? -0.5 : 0.5));
        }
        double hi = x - (double)k * ln2_hi;
        double lo = (double)k * ln2_lo;
        x = hi - lo;
        c = (hi - x) - lo;
    }
    double hfx = 0.5 * x;
    double hxs = x * hfx;
    double r1 = 1 + hxs * (Q1 + hxs * (Q2 + hxs * (Q3 + hxs * (Q4 + hxs * Q5))));
    double t = 3.0 - r1 * hfx;
    double e = hxs * ((r1 - t) / (6.0 - x * t));
    if (k == 0) return x - (x * e - hxs);
    e = x * (e - c) - c;
    e -= hxs;
    if (k == -1) return 0.5 * (x - e) - 0.5;
    if (k == 1) return x < -0.25 ? -2.0 * (e - (x + 0.5)) : 1 + 2.0 * (x - e);
    if (k <= -2 || k > 56) return times_two_to(1 - (e - x), k) - 1;
    if (k < 20) {
        t = with_high(0, 0x3ff00000 - (0x200000 >> k));
        return times_two_to(t - (e - x), k);
    }
    t = with_high(0, (0x3ff - k) << 20);
    return times_two_to((x - (e + t)) + 1, k);
}

// e^|x| / 2 for large |x|, where e^|x| can be too large.
static double half_exp(double x) {
    if ((high(x) & 0x7fffffff) < 0x40862E42) return 0.5 * fdlibm_exp(fabs(x));
    double w = fdlibm_exp(0.5 * fabs(x));
    return 0.5 * w * w;
}

double fdlibm_sinh(double x) {
    int32_t ix = high(x) & 0x7fffffff;
    if (x - x != 0 || ix < 0x3e300000) return x;
    double h = x < 0 ? -0.5 : 0.5;
    if (ix >= 0x40360000) return x < 0 ? -half_exp(x) : half_exp(x);
    double t = fdlibm_expm1(fabs(x));
    if (ix < 0x3ff00000) return h * (2.0 * t - t * t / (t + 1));
    return h * (t + t / (t + 1));
}

double fdlibm_cosh(double x) {
    int32_t ix = high(x) & 0x7fffffff;
    if (x - x != 0) return x * x;
    if (ix >= 0x40360000) return half_exp(x);
    if (ix < 0x3fd62e43) {
        double t = fdlibm_expm1(fabs(x));
        double w = 1 + t;
        if (ix < 0x3c800000) return w;
        return 1 + (t * t) / (w + w);
    }
    double t = fdlibm_exp(fabs(x));
    return 0.5 * t + 0.5 / t;
}

double fdlibm_tanh(double x) {
    int32_t ix = high(x) & 0x7fffffff;
    if (x != x) return x;
    if (ix >= 0x40360000) return x < 0 ? -1 : 1;
    if (ix < 0x3c800000) return x * (1 + x);
    double z;
    if (ix >= 0x3ff00000) {
        z = 1 - 2.0 / (fdlibm_expm1(2.0 * fabs(x)) + 2.0);
    } else {
        double t = fdlibm_expm1(-2.0 * fabs(x));
        z = -t / (t + 2.0);
    }
    return x < 0 ? -z : z;
}

// ---- log and its relatives ----

static const double
    Lg1 = 6.666666666666735130e-01, Lg2 = 3.999999999940941908e-01, Lg3 = 2.857142874366239149e-01,
    Lg4 = 2.222219843214978396e-01, Lg5 = 1.818357216161805012e-01, Lg6 = 1.531383769920937332e-01,
    Lg7 = 1.479819860511658591e-01;

double fdlibm_log(double x) {
    if (x == 0) return -INFINITY;
    if (!(x > 0)) return NAN;
    if (isinf(x)) return x;
    int32_t k = 0;
    if (high(x) < 0x00100000) {
        k = -54;
        x *= two54;
    }
    int32_t hx = high(x);
    k += (hx >> 20) - 1023;
    hx &= 0x000fffff;
    int32_t i = (hx + 0x95f64) & 0x100000;
    x = with_high(x, hx | (i ^ 0x3ff00000));
    k += i >> 20;
    double dk = (double)k;
    double f = x - 1.0;
    if ((0x000fffff & (2 + hx)) < 3) {
        if (f == 0) return k == 0 ? 0 : dk * ln2_hi + dk * ln2_lo;
        double R = f * f * (0.5 - 0.33333333333333333 * f);
        return k == 0 ? f - R : dk * ln2_hi - ((R - dk * ln2_lo) - f);
    }
    double s = f / (2.0 + f);
    double z = s * s;
    double w = z * z;
    double t1 = w * (Lg2 + w * (Lg4 + w * Lg6));
    double t2 = z * (Lg1 + w * (Lg3 + w * (Lg5 + w * Lg7)));
    double R = t2 + t1;
    if (((hx - 0x6147a) | (0x6b851 - hx)) > 0) {
        double hfsq = 0.5 * f * f;
        return k == 0 ? f - (hfsq - s * (hfsq + R)) : dk * ln2_hi - ((hfsq - (s * (hfsq + R) + dk * ln2_lo)) - f);
    }
    return k == 0 ? f - s * (f - R) : dk * ln2_hi - ((s * (f - R) - dk * ln2_lo) - f);
}

double fdlibm_log10(double x) {
    static const double ivln10 = 4.34294481903251816668e-01, log10_2hi = 3.01029995663611771306e-01, log10_2lo = 3.69423907715893078616e-13;
    if (x == 0) return -INFINITY;
    if (!(x > 0)) return NAN;
    if (isinf(x)) return x;
    int32_t k = 0;
    if (high(x) < 0x00100000) {
        k = -54;
        x *= two54;
    }
    int32_t hx = high(x);
    k += (hx >> 20) - 1023;
    int32_t i = k < 0;
    double y = (double)(k + i);
    x = with_high(x, (hx & 0x000fffff) | ((0x3ff - i) << 20));
    double z = y * log10_2lo + ivln10 * fdlibm_log(x);
    return z + y * log10_2hi;
}

double fdlibm_log1p(double x) {
    if (x == -1) return -INFINITY;
    if (!(x > -1)) return NAN;
    if (isinf(x)) return x;
    int32_t hx = high(x);
    int32_t ax = hx & 0x7fffffff;
    int32_t k = 1;
    int32_t hu = 1;
    double f = x;
    double c = 0;
    if (hx < 0x3FDA827A) {
        if (ax < 0x3c900000) return x;
        if (ax < 0x3e200000) return x - x * x * 0.5;
        if (hx > 0 || hx <= (int32_t)0xbfd2bec3) k = 0;
    }
    if (k != 0) {
        double u = x;
        if (hx < 0x43400000) {
            u = 1.0 + x;
            hu = high(u);
            k = (hu >> 20) - 1023;
            c = k > 0 ? 1.0 - (u - x) : x - (u - 1.0);
            c /= u;
        } else {
            hu = high(u);
            k = (hu >> 20) - 1023;
        }
        hu &= 0x000fffff;
        if (hu < 0x6a09e) {
            u = with_high(u, hu | 0x3ff00000);
        } else {
            k += 1;
            u = with_high(u, hu | 0x3fe00000);
            hu = (0x00100000 - hu) >> 2;
        }
        f = u - 1.0;
    }
    double dk = (double)k;
    double hfsq = 0.5 * f * f;
    if (hu == 0) {
        if (f == 0) return k == 0 ? 0 : dk * ln2_hi + (c + dk * ln2_lo);
        double R = hfsq * (1.0 - 0.66666666666666666 * f);
        return k == 0 ? f - R : dk * ln2_hi - ((R - (dk * ln2_lo + c)) - f);
    }
    double s = f / (2.0 + f);
    double z = s * s;
    double R = z * (Lg1 + z * (Lg2 + z * (Lg3 + z * (Lg4 + z * (Lg5 + z * (Lg6 + z * Lg7))))));
    if (k == 0) return f - (hfsq - s * (hfsq + R));
    return dk * ln2_hi - ((hfsq - (s * (hfsq + R) + (dk * ln2_lo + c))) - f);
}

// ---- cbrt, hypot, pow ----

double fdlibm_cbrt(double x) {
    static const double
        C = 5.42857142857142815906e-01, D = -7.05306122448979611050e-01, E = 1.41428571428571436819e+00,
        F = 1.60714285714285720630e+00, G = 3.57142857142857150787e-01;
    if (x == 0 || x - x != 0) return x;
    double a = fabs(x);
    double t = with_high(0, high(a) / 3 + 715094163);
    if (high(a) < 0x00100000) {
        t = two54 * a;
        t = with_high(t, high(t) / 3 + 696219795);
    }
    double r = t * t / a;
    double s = C + r * t;
    t *= G + F / (s + E + D / s);
    t = with_high(0, high(t) + 1);
    s = t * t;
    r = a / s;
    double w = t + t;
    r = (r - t) / (w + r);
    t = t + t * r;
    return x < 0 ? -t : t;
}

double fdlibm_hypot(double x, double y) {
    if (isinf(x) || isinf(y)) return INFINITY;
    if (x != x || y != y) return NAN;
    double a = fabs(x), b = fabs(y);
    if (high(a) < high(b)) {
        a = fabs(y);
        b = fabs(x);
    }
    int32_t ha = high(a), hb = high(b);
    if (ha - hb > 0x3c00000) return a + b;
    int32_t k = 0;
    if (ha > 0x5f300000) {
        k = 600;
        a = times_two_to(a, -600);
        b = times_two_to(b, -600);
        ha = high(a);
        hb = high(b);
    }
    if (hb < 0x20b00000) {
        if (hb <= 0x000fffff) {
            if (b == 0) return a;
            // fdlibm splits a and b by the halves from before this.
            k -= 1022;
            a *= 0x1p1022;
            b *= 0x1p1022;
        } else {
            k -= 600;
            a = times_two_to(a, 600);
            b = times_two_to(b, 600);
            ha = high(a);
            hb = high(b);
        }
    }
    double w = a - b;
    if (w > b) {
        double t1 = with_high(0, ha);
        double t2 = a - t1;
        w = sqrt(t1 * t1 - (b * (-b) - t2 * (a + t1)));
    } else {
        a = a + a;
        double y1 = with_high(0, hb);
        double y2 = b - y1;
        double t1 = with_high(0, ha + 0x00100000);
        double t2 = a - t1;
        w = sqrt(t1 * y1 - (w * (-w) - (t1 * y2 + t2 * b)));
    }
    return k == 0 ? w : with_high(0, 0x3ff00000 + k * 0x100000) * w;
}

double fdlibm_pow(double x, double y) {
    static const double
        bp[] = {1.0, 1.5}, dp_h[] = {0.0, 5.84962487220764160156e-01}, dp_l[] = {0.0, 1.35003920212974897128e-08},
        L1 = 5.99999999999994648725e-01, L2 = 4.28571428578550184252e-01, L3 = 3.33333329818377432918e-01,
        L4 = 2.72728123808534006489e-01, L5 = 2.30660745775561754067e-01, L6 = 2.06975017800338417784e-01,
        lg2 = 6.93147180559945286227e-01, lg2_h = 6.93147182464599609375e-01, lg2_l = -1.90465429995776804525e-09,
        ovt = 8.0085662595372944372e-17, cp = 9.61796693925975554329e-01, cp_h = 9.61796700954437255859e-01,
        cp_l = -7.02846165095275826516e-09, ivln2_h = 1.44269502162933349609e+00, ivln2_l = 1.92596299112661746887e-08;
    if (y == 0) return 1;
    if (x != x || y != y) return NAN;
    // 1 if y is an odd integer, 2 if it is an even one.
    int32_t integer = fabs(y) >= 0x1p53 ? 2 : y != floor(y) ? 0 : (int64_t)y & 1 ? 1 : 2;
    double ax = fabs(x);
    if (isinf(y)) {
        if (ax == 1) return NAN;
        return (ax > 1) == (y > 0) ? INFINITY : 0;
    }
    if (y == 1) return x;
    if (y == -1) return 1 / x;
    if (y == 2) return x * x;
    if (y == 0.5 && !signbit(x)) return sqrt(x);
    double sign = signbit(x) && integer == 1 ? -1 : 1;
    if (x == 0 || isinf(x) || ax == 1) {
        if (x == -1 && integer == 0) return NAN;
        return sign * (y < 0 ? 1 / ax : ax);
    }
    if (x < 0 && integer == 0) return NAN;
    int32_t ix = high(ax);
    int32_t iy = high(y) & 0x7fffffff;
    double t1, t2;
    if (iy > 0x41e00000) {
        if (iy > 0x43f00000) {
            if (ix <= 0x3fefffff) return y < 0 ? INFINITY : 0;
            if (ix >= 0x3ff00000) return y > 0 ? INFINITY : 0;
        }
        if (ix < 0x3fefffff) return y < 0 ? sign * INFINITY : sign * 0;
        if (ix > 0x3ff00000) return y > 0 ? sign * INFINITY : sign * 0;
        double t = ax - 1;
        double w = (t * t) * (0.5 - t * (0.3333333333333333333333 - t * 0.25));
        double u = ivln2_h * t;
        double v = t * ivln2_l - w * invln2;
        t1 = without_low(u + v);
        t2 = v - (t1 - u);
    } else {
        int32_t n = 0;
        if (ix < 0x00100000) {
            ax *= 0x1p53;
            n -= 53;
            ix = high(ax);
        }
        n += (ix >> 20) - 0x3ff;
        int32_t j = ix & 0x000fffff;
        ix = j | 0x3ff00000;
        int32_t k = 0;
        if (j > 0x3988E && j < 0xBB67A) {
            k = 1;
        } else if (j >= 0xBB67A) {
            n += 1;
            ix -= 0x00100000;
        }
        ax = with_high(ax, ix);
        double u = ax - bp[k];
        double v = 1 / (ax + bp[k]);
        double ss = u * v;
        double s_h = without_low(ss);
        double t_h = with_high(0, ((ix >> 1) | 0x20000000) + 0x00080000 + (k << 18));
        double t_l = ax - (t_h - bp[k]);
        double s_l = v * ((u - s_h * t_h) - s_h * t_l);
        double s2 = ss * ss;
        double r = s2 * s2 * (L1 + s2 * (L2 + s2 * (L3 + s2 * (L4 + s2 * (L5 + s2 * L6)))));
        r += s_l * (s_h + ss);
        s2 = s_h * s_h;
        t_h = without_low(3.0 + s2 + r);
        t_l = r - ((t_h - 3.0) - s2);
        u = s_h * t_h;
        v = s_l * t_h + t_l * ss;
        double p_h = without_low(u + v);
        double p_l = v - (p_h - u);
        double z_h = cp_h * p_h;
        double z_l = cp_l * p_h + p_l * cp + dp_l[k];
        double t = (double)n;
        t1 = without_low((z_h + z_l) + dp_h[k] + t);
        t2 = z_l - (((t1 - t) - dp_h[k]) - z_h);
    }
    double y1 = without_low(y);
    double p_l = (y - y1) * t1 + y * t2;
    double p_h = y1 * t1;
    double z = p_l + p_h;
    int32_t j = high(z);
    int32_t i = (int32_t)low(z);
    if (j >= 0x40900000) {
        if (((j - 0x40900000) | i) != 0 || p_l + ovt > z - p_h) return sign * INFINITY;
    } else if ((j & 0x7fffffff) >= 0x4090cc00) {
        if (((uint32_t)j - 0xc090cc00 | (uint32_t)i) != 0 || p_l <= z - p_h) return sign * 0;
    }
    i = j & 0x7fffffff;
    int32_t k = (i >> 20) - 0x3ff;
    int32_t n = 0;
    if (i > 0x3fe00000) {
        n = j + (0x00100000 >> (k + 1));
        k = ((n & 0x7fffffff) >> 20) - 0x3ff;
        double t = with_high(0, n & ~(0x000fffff >> k));
        n = ((n & 0x000fffff) | 0x00100000) >> (20 - k);
        if (j < 0) n = -n;
        p_h -= t;
    }
    double t = without_low(p_l + p_h);
    double u = t * lg2_h;
    double v = (p_l - (t - p_h)) * lg2 + t * lg2_l;
    z = u + v;
    double w = v - (z - u);
    t = z * z;
    double c = z - t * (P1 + t * (P2 + t * (P3 + t * (P4 + t * P5))));
    double r = (z * c) / (c - 2.0) - (w + z * w);
    z = 1 - (r - z);
    // Subnormal, and rounded only once. `scalbn` of macOS 15 rounds twice.
    if ((high(z) >> 20) + n <= 0) return sign * (times_two_to(z, n + 1000) * 0x1p-1000);
    return sign * times_two_to(z, n);
}
