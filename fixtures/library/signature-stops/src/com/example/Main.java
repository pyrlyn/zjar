package com.example;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPrivateKeySpec;

/** Signatures and keys that Java has and zjar has not. `expected.stops` has what it says for each argument. */
public final class Main {
    /** Numbers that are not random: nothing may ignore that the program wants them. */
    static final class Known extends SecureRandom {
        private static final long serialVersionUID = 1;

        @Override
        public void nextBytes(byte[] bytes) {
            java.util.Arrays.fill(bytes, (byte) 1);
        }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("before");
        if (args.length == 0) return;
        String name = args[0].substring(args[0].indexOf(':') + 1);
        switch (args[0].substring(0, args[0].indexOf(':'))) {
            case "signature" -> Signature.getInstance(name);
            case "pairs" -> KeyPairGenerator.getInstance(name);
            case "factory" -> KeyFactory.getInstance(name);
            case "curve" -> AlgorithmParameters.getInstance("EC").init(new ECGenParameterSpec(name));
            case "random" -> {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(1024, new Known());
                generator.generateKeyPair();
            }
            default -> {
                ECParameterSpec curve = ((ECPublicKey) KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic()).getParams();
                PrivateKey zero = KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(BigInteger.ZERO, curve));
                Signature signature = Signature.getInstance("SHA256withECDSA");
                signature.initSign(zero);
                signature.sign();
            }
        }
        System.out.println("after");
    }
}
