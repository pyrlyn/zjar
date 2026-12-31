package com.example;

import java.security.AlgorithmParameters;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.SecretKeySpec;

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
            default -> {
                SecretKeySpec key = new SecretKeySpec(new byte[16], "AES");
                Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
                cipher.init(Cipher.WRAP_MODE, key);
                byte[] secret = cipher.wrap(key);
                cipher.init(Cipher.UNWRAP_MODE, key);
                cipher.unwrap(secret, name, Cipher.PUBLIC_KEY);
            }
        }
        System.out.println("after");
    }
}
