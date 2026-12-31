package com.example;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECKey;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.EncodedKeySpec;
import java.security.spec.KeySpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAKeyGenParameterSpec;
import java.security.spec.RSAPrivateCrtKeySpec;
import java.security.spec.RSAPrivateKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.HexFormat;

/** New pairs of keys, keys from their numbers and from bytes, and what is said about damaged ones. */
public final class Main {
    /** Of a key for tests only. */
    private static final String RSA = "305c300d06092a864886f70d0101010500034b003048024100a94acb8b8d4b9f0f8a9d3ff1ed7a9b7a9b0f0a4f1a0b1c2d3e4f5061728394a5b6c7d8e9fa0b1c2d3e4f5061728394a5b6c7d8e9fa0b1c2d3e4f506172839501020301"
        + "0001";

    interface Task {
        Object run() throws Exception;
    }

    private static void show(String name, Task task) {
        String text;
        try {
            Object result = task.run();
            text = result instanceof byte[] bytes ? HexFormat.of().formatHex(bytes) : String.valueOf(result);
        } catch (Exception e) {
            text = e.toString();
            for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) text += " <- " + cause;
        }
        System.out.println((name + ": " + text).replaceAll("@[0-9a-f]+", "@"));
    }

    /** What can be said about a new pair without its random parts. */
    private static String about(KeyPair pair) throws Exception {
        PublicKey open = pair.getPublic();
        PrivateKey secret = pair.getPrivate();
        boolean isRsa = open instanceof RSAPublicKey;
        Signature signature = Signature.getInstance(isRsa ? "SHA1withRSA" : "SHA256withECDSA");
        signature.initSign(secret);
        signature.update((byte) 7);
        byte[] sign = signature.sign();
        signature.initVerify(open);
        signature.update((byte) 7);
        String text = signature.verify(sign) + " " + open.getAlgorithm() + " " + open.getFormat() + " " + secret.getAlgorithm() + " " + secret.getFormat() + " ";
        if (isRsa) {
            RSAPrivateCrtKey key = (RSAPrivateCrtKey) secret;
            BigInteger p = key.getPrimeP(), q = key.getPrimeQ(), d = key.getPrivateExponent(), one = BigInteger.ONE;
            BigInteger all = p.subtract(one).multiply(q.subtract(one)).divide(p.subtract(one).gcd(q.subtract(one)));
            return text + key.getModulus().bitLength() + " " + p.bitLength() + " " + q.bitLength() + " " + key.getPublicExponent() + " " + p.multiply(q).equals(key.getModulus()) + p.isProbablePrime(50) + q.isProbablePrime(50)
                + key.getPublicExponent().modInverse(all).equals(d) + d.mod(p.subtract(one)).equals(key.getPrimeExponentP()) + d.mod(q.subtract(one)).equals(key.getPrimeExponentQ()) + q.modInverse(p).equals(key.getCrtCoefficient())
                + " " + p.subtract(q).abs().bitLength() / 100;
        }
        ECPublicKey key = (ECPublicKey) open;
        ECParameterSpec curve = key.getParams();
        BigInteger x = key.getW().getAffineX(), y = key.getW().getAffineY(), field = ((java.security.spec.ECFieldFp) curve.getCurve().getField()).getP();
        BigInteger right = x.pow(3).add(curve.getCurve().getA().multiply(x)).add(curve.getCurve().getB()).mod(field);
        return text + curve + " " + y.multiply(y).mod(field).equals(right) + " " + (((ECPrivateKey) secret).getS().compareTo(curve.getOrder()) < 0) + " " + open.getEncoded().length + " " + secret.getEncoded().length;
    }

    private static KeyPair pair(String algorithm, AlgorithmParameterSpec spec) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance(algorithm);
        generator.initialize(spec);
        return generator.generateKeyPair();
    }

    private static void generators() {
        for (String name : new String[] {"RSA", "rsa", "1.2.840.113549.1.1.1", "EC", "EllipticCurve", "1.2.840.10045.2.1", "nope", ""}) {
            show("generator " + name, () -> KeyPairGenerator.getInstance(name).getAlgorithm());
            show("factory " + name, () -> KeyFactory.getInstance(name).getAlgorithm());
        }
        for (String provider : new String[] {"SunRsaSign", "SunEC", "nope", ""}) {
            show("generator of " + provider, () -> KeyPairGenerator.getInstance("EC", provider).getAlgorithm());
            show("factory of " + provider, () -> KeyFactory.getInstance("RSA", provider).getAlgorithm());
        }
        for (int size : new int[] {0, 511, 512, 1000, 1024, 1025, 20000}) {
            show("RSA " + size, () -> {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(size);
                return about(generator.generateKeyPair());
            });
        }
        for (int size : new int[] {0, 128, 255, 256, 384, 521, 1024}) {
            show("EC " + size, () -> {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
                generator.initialize(size, new SecureRandom());
                return about(generator.genKeyPair());
            });
        }
        show("RSA without a size", () -> about(KeyPairGenerator.getInstance("RSA").generateKeyPair()));
        show("EC without a size", () -> about(KeyPairGenerator.getInstance("EC").generateKeyPair()));
        for (String name : new String[] {"secp256r1", "SECP384R1", "P-521", "prime256v1", "1.3.132.0.34", "x"}) show("curve " + name, () -> about(pair("EC", new ECGenParameterSpec(name))));
        for (long e : new long[] {3, 17, 65537, 65539, (1L << 40) + 15, 1, 4, 0, -3}) show("exponent " + e, () -> about(pair("RSA", new RSAKeyGenParameterSpec(768, BigInteger.valueOf(e)))));
        show("RSA with a curve", () -> pair("RSA", new ECGenParameterSpec("secp256r1")));
        show("EC with a size of RSA", () -> pair("EC", new RSAKeyGenParameterSpec(1024, RSAKeyGenParameterSpec.F4)));
        show("RSA null", () -> pair("RSA", null));
        show("EC null", () -> pair("EC", null));
        show("two are not the same", () -> pair("EC", new ECGenParameterSpec("secp256r1")).getPrivate().equals(pair("EC", new ECGenParameterSpec("secp256r1")).getPrivate()));
        show("empty pair", () -> new KeyPair(null, null).getPublic());
    }

    private static String text(KeySpec spec) {
        String name = spec.getClass().getSimpleName();
        if (spec instanceof EncodedKeySpec key) return name + " " + key.getFormat() + " " + key.getAlgorithm();
        if (spec instanceof RSAPublicKeySpec key) return name + " " + key.getModulus().bitLength() + " " + key.getPublicExponent() + " " + key.getParams();
        if (spec instanceof RSAPrivateCrtKeySpec key) return name + " " + key.getModulus().bitLength() + " " + key.getPublicExponent() + " " + key.getPrimeP().bitLength();
        if (spec instanceof RSAPrivateKeySpec key) return name + " " + key.getModulus().bitLength() + " " + key.getParams();
        if (spec instanceof ECPublicKeySpec key) return name + " " + key.getParams();
        return name + " " + ((ECPrivateKeySpec) spec).getParams();
    }

    private static void factories() throws Exception {
        KeyFactory rsa = KeyFactory.getInstance("RSA"), ec = KeyFactory.getInstance("EC");
        KeyPair first = pair("RSA", new RSAKeyGenParameterSpec(1024, RSAKeyGenParameterSpec.F4)), second = pair("EC", new ECGenParameterSpec("secp384r1"));
        RSAPrivateCrtKey secret = (RSAPrivateCrtKey) first.getPrivate();
        Key[] keys = {first.getPublic(), secret, second.getPublic(), second.getPrivate(), null};
        for (int i = 0; i < keys.length; i++) {
            Key key = keys[i];
            for (KeyFactory factory : new KeyFactory[] {rsa, ec}) {
                show("translate " + i + " " + factory.getAlgorithm(), () -> factory.translateKey(key) == key);
                for (Class<? extends KeySpec> kind : java.util.List.of(X509EncodedKeySpec.class, PKCS8EncodedKeySpec.class, RSAPublicKeySpec.class, RSAPrivateKeySpec.class, RSAPrivateCrtKeySpec.class, ECPublicKeySpec.class, ECPrivateKeySpec.class)) {
                    show("spec " + i + " " + factory.getAlgorithm() + " " + kind.getSimpleName(), () -> {
                        KeySpec spec = factory.getKeySpec(key, kind);
                        Key again = key instanceof PublicKey ? factory.generatePublic(spec) : factory.generatePrivate(spec);
                        return text(spec) + " " + again.equals(key) + " " + (again.hashCode() == key.hashCode());
                    });
                }
            }
        }
        show("key without its primes", () -> {
            RSAPrivateKey key = (RSAPrivateKey) rsa.generatePrivate(new RSAPrivateKeySpec(secret.getModulus(), secret.getPrivateExponent()));
            Signature signature = Signature.getInstance("SHA1withRSA");
            signature.initSign(key);
            byte[] sign = signature.sign();
            signature.initVerify(first.getPublic());
            return (key instanceof RSAPrivateCrtKey) + " " + key.getAlgorithm() + key.getFormat() + " " + signature.verify(sign);
        });
        show("text", () -> rsa.generatePublic(new X509EncodedKeySpec(HexFormat.of().parseHex(RSA))));
        show("short modulus", () -> rsa.generatePublic(new RSAPublicKeySpec(BigInteger.valueOf(15), BigInteger.valueOf(3))));
        show("even exponent", () -> rsa.generatePublic(new RSAPublicKeySpec(secret.getModulus(), BigInteger.TWO)));
        ECParameterSpec curve = ((ECKey) second.getPublic()).getParams();
        show("point outside", () -> ec.generatePublic(new ECPublicKeySpec(new ECPoint(BigInteger.ONE, BigInteger.ONE), curve)).getAlgorithm());
        show("point at infinity", () -> new ECPublicKeySpec(ECPoint.POINT_INFINITY, curve));
        show("generator as a key", () -> ec.generatePublic(new ECPublicKeySpec(curve.getGenerator(), curve)));
        show("number as a key", () -> ec.generatePrivate(new ECPrivateKeySpec(BigInteger.TEN, curve)).getEncoded());
        show("parameters", () -> {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec("secp521r1"));
            return HexFormat.of().formatHex(parameters.getEncoded()) + " " + parameters.getParameterSpec(ECGenParameterSpec.class).getName() + " " + parameters.getParameterSpec(ECParameterSpec.class) + " " + parameters;
        });
        show("null spec", () -> new X509EncodedKeySpec(null));
        show("name of a spec", () -> new PKCS8EncodedKeySpec(new byte[1], "RSA").getAlgorithm());
    }

    /** A key in which one byte is another one, or that ends too early. */
    private static void damaged() throws Exception {
        byte[] good = HexFormat.of().parseHex(RSA);
        KeyFactory rsa = KeyFactory.getInstance("RSA"), ec = KeyFactory.getInstance("EC");
        for (int i = 0; i < 32; i++) {
            for (int change : new int[] {1, 0x20, 0x80}) {
                byte[] bad = good.clone();
                bad[i] ^= change;
                // The number of another algorithm can be one that zjar does not have.
                if (i < 6 || i > 14) show("changed " + i + " " + change, () -> rsa.generatePublic(new X509EncodedKeySpec(bad)).getFormat());
            }
        }
        for (int size : new int[] {0, 1, 2, 3, 20, 50, 93}) {
            byte[] bad = java.util.Arrays.copyOf(good, size);
            show("size " + size, () -> rsa.generatePublic(new X509EncodedKeySpec(bad)));
            show("private size " + size, () -> ec.generatePrivate(new PKCS8EncodedKeySpec(bad)));
        }
        show("other factory", () -> ec.generatePublic(new X509EncodedKeySpec(good)));
        show("other kind", () -> rsa.generatePrivate(new X509EncodedKeySpec(good)));
    }

    public static void main(String[] args) throws Exception {
        generators();
        factories();
        damaged();
    }
}
