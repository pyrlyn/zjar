package com.example;

import java.math.BigInteger;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.KeyAgreement;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** What two sides have in common after they gave each other their public keys. */
public final class Main {
    private static final String[] CURVES = {"secp256r1", "secp384r1", "secp521r1"};

    interface Task {
        Object run() throws Exception;
    }

    /** A public key that the program made itself, so nobody looked at the point. */
    record Point(ECPoint getW, ECParameterSpec getParams) implements ECPublicKey {
        private static final long serialVersionUID = 1;

        @Override
        public String getAlgorithm() {
            return "EC";
        }

        @Override
        public String getFormat() {
            return null;
        }

        @Override
        public byte[] getEncoded() {
            return null;
        }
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
        System.out.println(name + ": " + text);
    }

    private static KeyPair pair(String curve) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec(curve));
        return generator.generateKeyPair();
    }

    private static KeyAgreement begun(Key key) throws Exception {
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(key);
        return agreement;
    }

    private static PrivateKey secret(ECParameterSpec params, BigInteger s) throws Exception {
        return KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(s, params));
    }

    /** The private number is known, so the secret is always the same. */
    private static void known(String curve, KeyPair pair) throws Exception {
        ECParameterSpec params = ((ECPublicKey) pair.getPublic()).getParams();
        BigInteger order = params.getOrder();
        ECPublicKey generator = (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(params.getGenerator(), params));
        for (BigInteger s : new BigInteger[] {BigInteger.ONE, BigInteger.TWO, BigInteger.valueOf(123456789), order.subtract(BigInteger.ONE), order.shiftRight(1), BigInteger.ZERO, order}) {
            show(curve + " " + s, () -> {
                KeyAgreement agreement = begun(secret(params, s));
                agreement.doPhase(generator, true);
                return agreement.generateSecret();
            });
        }
    }

    private static void pairs(String curve) throws Exception {
        for (int i = 0; i < 10; i++) {
            KeyPair a = pair(curve);
            KeyPair b = pair(curve);
            KeyAgreement one = begun(a.getPrivate());
            KeyAgreement two = begun(b.getPrivate());
            System.out.println(curve + " " + one.doPhase(b.getPublic(), true) + " " + two.doPhase(a.getPublic(), true));
            byte[] secret = one.generateSecret();
            System.out.println(secret.length + " " + Arrays.equals(secret, two.generateSecret()));
        }
    }

    private static void points(KeyPair pair) throws Exception {
        ECParameterSpec params = ((ECPublicKey) pair.getPublic()).getParams();
        ECPoint w = ((ECPublicKey) pair.getPublic()).getW();
        ECPoint[] points = {w, new ECPoint(w.getAffineX(), w.getAffineY().add(BigInteger.ONE)), new ECPoint(BigInteger.valueOf(-1), w.getAffineY()), new ECPoint(BigInteger.ONE.shiftLeft(256), w.getAffineY()), new ECPoint(BigInteger.ZERO, BigInteger.ZERO), ECPoint.POINT_INFINITY, null};
        for (int i = 0; i < points.length; i++) {
            ECPoint point = points[i];
            show("point " + i, () -> begun(pair.getPrivate()).doPhase(new Point(point, params), true));
        }
        show("no parameters", () -> begun(pair.getPrivate()).doPhase(new Point(w, null), true));
        show("other curve", () -> begun(pair.getPrivate()).doPhase(pair("secp384r1").getPublic(), true));
    }

    private static void ways(KeyPair pair) throws Exception {
        PrivateKey secret = pair.getPrivate();
        ECPublicKey open = (ECPublicKey) pair.getPublic();
        KeyAgreement fresh = KeyAgreement.getInstance("ecdh", "SunEC");
        show("name", () -> fresh.getAlgorithm());
        show("fresh phase", () -> fresh.doPhase(open, true));
        show("fresh secret", () -> fresh.generateSecret());
        show("fresh place", () -> fresh.generateSecret(new byte[1], 0));
        show("public key", () -> begun(open));
        show("other key", () -> begun(new SecretKeySpec(new byte[16], "AES")));
        show("no key", () -> begun(null));
        show("parameters", () -> {
            fresh.init(secret, new IvParameterSpec(new byte[16]));
            return "taken";
        });
        show("no parameters", () -> {
            fresh.init(secret, (AlgorithmParameterSpec) null);
            return "taken";
        });
        show("secret before", () -> fresh.generateSecret());
        show("not the last", () -> fresh.doPhase(open, false));
        show("private phase", () -> fresh.doPhase(secret, true));
        show("phase", () -> fresh.doPhase(open, true));
        show("phase again", () -> fresh.doPhase(open, true));
        byte[] place = new byte[40];
        show("small place", () -> fresh.generateSecret(place, 9));
        show("null place", () -> fresh.generateSecret(null, 0));
        show("place", () -> fresh.generateSecret(place, 8));
        show("secret again", () -> fresh.generateSecret());
        fresh.doPhase(open, true);
        show("same", () -> Arrays.equals(fresh.generateSecret(), 0, 32, place, 8, 40));
        fresh.doPhase(open, true);
        show("negative place", () -> fresh.generateSecret(place, -1));
        for (String name : new String[] {null, "AES", "TlsPremasterSecret", "generic"}) {
            show("key " + name, () -> {
                KeyAgreement agreement = begun(secret);
                agreement.doPhase(open, true);
                SecretKey key = agreement.generateSecret(name);
                return key.getAlgorithm() + " " + key.getFormat() + " " + key.getEncoded().length;
            });
        }
        KeyAgreement failed = KeyAgreement.getInstance("ECDH");
        show("failed", () -> {
            failed.init(null);
            return "taken";
        });
        show("after it", () -> {
            failed.init(secret);
            return "taken";
        });
        show("phase after it", () -> failed.doPhase(open, true));
        for (String name : new String[] {"EC", "ECDH ", "OID.ECDH", "x", ""}) show("get " + name, () -> KeyAgreement.getInstance(name));
        for (String provider : new String[] {"SunJCE", "sunec", "", null}) show("provider " + provider, () -> KeyAgreement.getInstance("ECDH", provider));
        show("null", () -> KeyAgreement.getInstance(null));
        show("same private key", () -> ((ECPrivateKey) secret).getS().signum());
    }

    public static void main(String[] args) throws Exception {
        for (String curve : CURVES) {
            known(curve, pair(curve));
            pairs(curve);
        }
        points(pair("secp256r1"));
        ways(pair("secp256r1"));
    }
}
