import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.MGF1ParameterSpec;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;

/** Makes keys and encrypts with Java. The program decrypts it. They are new each time. */
public final class Gen {
    public static void main(String[] args) throws Exception {
        List<String> keys = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        for (int size : new int[] {512, 1024, 1025, 2048}) {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(size);
            KeyPair pair = generator.generateKeyPair();
            keys.addAll(List.of("RSA" + size, HexFormat.of().formatHex(pair.getPublic().getEncoded()), HexFormat.of().formatHex(pair.getPrivate().getEncoded())));
            for (String padding : new String[] {"PKCS1Padding", "OAEPPadding", "OAEPWithMD5AndMGF1Padding", "OAEPWithSHA-256AndMGF1Padding", "OAEPWithSHA-512/224AndMGF1Padding", "own"}) {
                for (int length : new int[] {0, 1, 20, 40}) {
                    Cipher cipher = Cipher.getInstance("RSA/ECB/" + (padding.equals("own") ? "OAEPPadding" : padding));
                    byte[] text = new byte[length];
                    for (int i = 0; i < length; i++) text[i] = (byte) (i * 7);
                    try {
                        if (padding.equals("own")) cipher.init(Cipher.ENCRYPT_MODE, pair.getPublic(), new OAEPParameterSpec("SHA-1", "MGF1", MGF1ParameterSpec.SHA384, new PSource.PSpecified(new byte[] {1, 2, 3})));
                        else cipher.init(Cipher.ENCRYPT_MODE, pair.getPublic());
                        texts.add("RSA" + size + " " + padding + " " + length + " " + HexFormat.of().formatHex(cipher.doFinal(text)));
                    } catch (Exception e) {
                        // It is too long for this key.
                    }
                }
            }
        }
        Files.write(Path.of(args[0], "keys.txt"), keys);
        Files.write(Path.of(args[0], "texts.txt"), texts);
    }
}
