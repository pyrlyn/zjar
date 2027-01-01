package sun.security.pkcs12;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.InvalidAlgorithmParameterException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.spec.InvalidKeySpecException;
import java.util.Arrays;
import java.util.List;
import javax.crypto.BadPaddingException;
import sun.security.util.Der;

/** What a password protects in a key store. The system has the ciphers (CommonCrypto). */
final class Secrets {
    private static final int AES = 0;
    private static final int TRIPLE_DES = 2;
    private static final int RC2 = 5;
    private static final int MOST_ROUNDS = 5000000;

    private final String id;
    /** A kind of CommonCrypto, or -1 for one that Java does not have. */
    private final int cipher;
    private final int size;
    private final byte[] salt;
    private final int rounds;
    /** 0 for the older way to make a key. */
    private int digest;
    /** Null in the older way, where it comes from the password. */
    private byte[] first;

    Secrets(Der algorithm) throws IOException {
        id = algorithm.next().object();
        if (id.equals("1.2.840.113549.1.5.13")) {
            Der parameters = algorithm.next(Der.SEQUENCE);
            Der function = parameters.next(Der.SEQUENCE);
            Der what = parameters.next(Der.SEQUENCE);
            String by = function.next().object();
            if (!by.equals("1.2.840.113549.1.5.12")) throw Der.stop("a key store with a key by " + by);
            List<Der> of = function.next(Der.SEQUENCE).parts();
            salt = of.get(0).bytes();
            rounds = of.get(1).number();
            digest = 1;
            for (Der one : of.subList(2, of.size())) {
                if (one.tag != Der.SEQUENCE) continue;
                String name = one.next().object();
                digest = switch (name) {
                    case "1.2.840.113549.2.7" -> 1;
                    case "1.2.840.113549.2.8" -> 2;
                    case "1.2.840.113549.2.9" -> 3;
                    case "1.2.840.113549.2.10" -> 4;
                    case "1.2.840.113549.2.11" -> 5;
                    default -> throw Der.stop("a key store with a key by " + name);
                };
            }
            cipher = AES;
            size = switch (what.next().object()) {
                case "2.16.840.1.101.3.4.1.2" -> 16;
                case "2.16.840.1.101.3.4.1.42" -> 32;
                default -> throw new IOException("PBE parameter parsing error: expecting the object identifier for AES cipher");
            };
            first = what.next().bytes();
            return;
        }
        switch (id) {
            case "1.2.840.113549.1.12.1.3" -> {
                cipher = TRIPLE_DES;
                size = 24;
            }
            case "1.2.840.113549.1.12.1.4" -> {
                cipher = -1;
                size = 0;
            }
            case "1.2.840.113549.1.12.1.5" -> {
                cipher = RC2;
                size = 16;
            }
            case "1.2.840.113549.1.12.1.6" -> {
                cipher = RC2;
                size = 5;
            }
            default -> throw Der.stop("a key store that is encrypted with " + id);
        }
        Der parameters = algorithm.next(Der.SEQUENCE);
        salt = parameters.next().bytes();
        rounds = parameters.next().number();
    }

    byte[] decrypt(byte[] bytes, char[] password) throws IOException, GeneralSecurityException {
        if (cipher < 0) throw new NoSuchAlgorithmException("Cannot find any provider supporting " + id);
        check(password);
        if (rounds <= 0 || rounds > MOST_ROUNDS) throw new IOException("PBE iteration count out of range: " + rounds);
        if (first == null) {
            byte[] letters = letters(password);
            return unpad(cipher, derive(1, "SHA-1", letters, salt, rounds, size), derive(2, "SHA-1", letters, salt, rounds, 8), bytes, 8);
        }
        if (first.length != 16) throw new IOException("Wrong IV length: must be 16 bytes long");
        byte[] key = new byte[size];
        int result = derive(digest, new String(password).getBytes(StandardCharsets.UTF_8), salt, rounds, key);
        if (result != 0) throw new IOException("macOS cannot make the key of the key store: " + result);
        return unpad(AES, key, first, bytes, 16);
    }

    /** Java takes only letters of ASCII, and the zero after an empty password. */
    private static void check(char[] password) throws IOException {
        if (password.length == 1 && password[0] == 0) return;
        for (char letter : password) if (letter < ' ' || letter > '~') throw new IOException("getSecretKey failed: Password is not ASCII", new InvalidKeySpecException("Password is not ASCII"));
    }

    private static byte[] unpad(int cipher, byte[] key, byte[] first, byte[] bytes, int block) throws GeneralSecurityException {
        if (bytes.length == 0 || bytes.length % block != 0) throw wrong();
        byte[] result = new byte[bytes.length];
        if (decrypt(cipher, key, first, bytes, result) != 0) throw wrong();
        int fill = result[result.length - 1];
        if (fill < 1 || fill > block) throw wrong();
        for (int i = result.length - fill; i < result.length; i++) if (result[i] != fill) throw wrong();
        return Arrays.copyOf(result, result.length - fill);
    }

    private static GeneralSecurityException wrong() {
        return new BadPaddingException("Given final block not properly padded. Such issues can arise if a bad key is used during decryption.");
    }

    static boolean isMac(String digest, char[] password, byte[] salt, int rounds, byte[] bytes, byte[] mac) throws IOException, GeneralSecurityException {
        check(password);
        String name = switch (digest) {
            case "1.3.14.3.2.26" -> "SHA-1";
            case "2.16.840.1.101.3.4.2.4" -> "SHA-224";
            case "2.16.840.1.101.3.4.2.1" -> "SHA-256";
            case "2.16.840.1.101.3.4.2.2" -> "SHA-384";
            case "2.16.840.1.101.3.4.2.3" -> "SHA-512";
            case "1.2.840.113549.2.5" -> throw new NoSuchAlgorithmException("Algorithm HmacPBEMD5 not available");
            case "1.2.840.113549.1.5.14" -> throw new NoSuchAlgorithmException("Algorithm HmacPBE" + digest + " not available");
            default -> throw Der.stop("a key store with the check " + digest);
        };
        int kind = List.of("SHA-1", "", "SHA-256", "SHA-384", "SHA-512", "SHA-224").indexOf(name);
        if (rounds <= 0) throw new InvalidAlgorithmParameterException("IterationCount must be a positive number");
        if (rounds > MOST_ROUNDS) throw new IOException("MAC iteration count out of range: " + rounds);
        byte[] own = new byte[size(name)];
        mac(kind, derive(3, name, letters(password), salt, rounds, own.length), bytes, own);
        return MessageDigest.isEqual(own, mac);
    }

    private static int size(String digest) {
        return digest.equals("SHA-1") ? 20 : Integer.parseInt(digest.substring(4)) / 8;
    }

    /** With a zero at the end, but nothing for an empty password. */
    private static byte[] letters(char[] password) {
        if (password.length == 0) return new byte[0];
        if (password[0] == 0) return new byte[2];
        byte[] letters = new byte[2 * password.length + 2];
        for (int i = 0; i < password.length; i++) {
            letters[2 * i] = (byte) (password[i] >> 8);
            letters[2 * i + 1] = (byte) password[i];
        }
        return letters;
    }

    /** RFC 7292, appendix B.2. The purpose is 1 for a key, 2 for what comes before the first block, and 3 for a check. */
    private static byte[] derive(int purpose, String name, byte[] letters, byte[] salt, int rounds, int size) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance(name);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        int block = size(name) > 32 ? 128 : 64;
        byte[] start = new byte[block];
        Arrays.fill(start, (byte) purpose);
        byte[] input = new byte[round(salt.length, block) + round(letters.length, block)];
        int middle = round(salt.length, block);
        for (int i = 0; i < input.length; i++) input[i] = i < middle ? salt[i % salt.length] : letters[(i - middle) % letters.length];
        byte[] result = new byte[size];
        for (int at = 0; at < size;) {
            digest.update(start);
            byte[] hash = digest.digest(input);
            for (int i = 1; i < rounds; i++) hash = digest.digest(hash);
            int count = Math.min(hash.length, size - at);
            System.arraycopy(hash, 0, result, at, count);
            at += count;
            // Adds the hash, repeated to a whole block, and one to each block of the input.
            for (int from = 0; from < input.length; from += block) {
                int carry = 1;
                for (int i = block - 1; i >= 0; i--) {
                    carry += (input[from + i] & 0xFF) + (hash[i % hash.length] & 0xFF);
                    input[from + i] = (byte) carry;
                    carry >>= 8;
                }
            }
        }
        return result;
    }

    private static int round(int size, int block) {
        return (size + block - 1) / block * block;
    }

    /** These are in src/tls.c. Each kind is a number of CommonCrypto. */
    private static native int derive(int kind, byte[] password, byte[] salt, int rounds, byte[] key);

    private static native void mac(int kind, byte[] key, byte[] bytes, byte[] mac);

    private static native int decrypt(int kind, byte[] key, byte[] first, byte[] bytes, byte[] result);
}
