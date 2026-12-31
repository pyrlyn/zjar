import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.security.spec.RSAKeyGenParameterSpec;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/** Makes keys and signs with Java. The program checks these signatures and signs with the same keys. They are new each time. */
public final class Gen {
    private static final List<String> LINES = new ArrayList<>();

    private static void sign(String name, PrivateKey key, String algorithm, PSSParameterSpec spec) throws Exception {
        Signature signature = Signature.getInstance(algorithm);
        if (spec != null) signature.setParameter(spec);
        signature.initSign(key);
        signature.update(name.getBytes(StandardCharsets.UTF_8));
        String line = name + " " + algorithm + " " + HexFormat.of().formatHex(signature.sign());
        if (spec != null) line += " " + spec.getDigestAlgorithm() + " " + spec.getSaltLength() + " " + ((MGF1ParameterSpec) spec.getMGFParameters()).getDigestAlgorithm();
        LINES.add(line);
    }

    public static void main(String[] args) throws Exception {
        List<String> keys = new ArrayList<>();
        for (String name : new String[] {"RSA512", "RSA1024", "RSA1025", "RSA2048", "secp256r1", "secp384r1", "secp521r1"}) {
            boolean isRsa = name.startsWith("RSA");
            KeyPairGenerator generator = KeyPairGenerator.getInstance(isRsa ? "RSA" : "EC");
            generator.initialize(isRsa ? new RSAKeyGenParameterSpec(Integer.parseInt(name.substring(3)), name.equals("RSA1024") ? RSAKeyGenParameterSpec.F0 : RSAKeyGenParameterSpec.F4) : new ECGenParameterSpec(name));
            KeyPair pair = generator.generateKeyPair();
            PrivateKey key = pair.getPrivate();
            keys.addAll(List.of(name, HexFormat.of().formatHex(pair.getPublic().getEncoded()), HexFormat.of().formatHex(key.getEncoded())));
            if (!isRsa) {
                for (String digest : new String[] {"NONE", "SHA1", "SHA224", "SHA256", "SHA384", "SHA512", "SHA3-256"}) {
                    for (int n = 0; n < 5; n++) {
                        sign(name, key, digest + "withECDSA", null);
                        sign(name, key, digest + "withECDSAinP1363Format", null);
                    }
                }
            } else if (!name.equals("RSA512")) {
                for (String digest : new String[] {"SHA-1", "SHA-256", "SHA-384", "SHA-512/256", "SHA3-224"}) {
                    for (int salt : new int[] {0, 1, 20, 32}) sign(name, key, "RSASSA-PSS", new PSSParameterSpec(digest, "MGF1", salt == 1 ? MGF1ParameterSpec.SHA512 : MGF1ParameterSpec.SHA1, salt, 1));
                }
            }
        }
        Files.write(Path.of(args[0], "keys.txt"), keys);
        Files.write(Path.of(args[0], "signatures.txt"), LINES);
    }
}
