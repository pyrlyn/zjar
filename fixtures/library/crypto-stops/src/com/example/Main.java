package com.example;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.InvalidKeyException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;

/** Algorithms that Java has and zjar has not. `expected.stops` has what it says for each argument. */
public final class Main {
    public static void main(String[] args) throws Exception {
        System.out.println("before");
        if (args.length == 0) return;
        String name = args[0].substring(args[0].indexOf(':') + 1);
        switch (args[0].substring(0, args[0].indexOf(':'))) {
            case "cipher" -> Cipher.getInstance(name);
            case "mac" -> Mac.getInstance(name);
            case "factory" -> SecretKeyFactory.getInstance(name);
            case "generator" -> KeyGenerator.getInstance(name);
            case "parameters" -> AlgorithmParameters.getInstance(name);
            case "agreement" -> KeyAgreement.getInstance(name);
            default -> agree(new BigInteger(name), args[0].startsWith("point"));
        }
        System.out.println("after");
    }

    /** With a private number that is wrong, or after a point that is not on the curve. */
    private static void agree(BigInteger s, boolean isOff) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(256);
        KeyPair pair = generator.generateKeyPair();
        ECPublicKey open = (ECPublicKey) pair.getPublic();
        KeyFactory factory = KeyFactory.getInstance("EC");
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(isOff ? pair.getPrivate() : factory.generatePrivate(new ECPrivateKeySpec(s, open.getParams())));
        try {
            agreement.doPhase(isOff ? factory.generatePublic(new ECPublicKeySpec(new ECPoint(BigInteger.ONE, BigInteger.ONE), open.getParams())) : open, true);
        } catch (InvalidKeyException e) {
            // Java goes on with this point.
        }
        agreement.generateSecret();
    }
}
