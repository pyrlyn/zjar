import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes the files with properties. */
public class Gen {
    private static Path out;

    private static void write(String name, byte[] bytes) throws IOException {
        Path file = out.resolve(name + ".properties");
        Files.createDirectories(file.getParent());
        Files.write(file, bytes);
    }

    private static void write(String name, String text) throws IOException {
        write("com/example/" + name, text.getBytes(StandardCharsets.UTF_8));
    }

    public static void main(String[] args) throws IOException {
        out = Path.of(args[0]);
        write("Messages", "a = 1\nb = 2\nc = 3\nd = \u00e4\u20ac\n");
        write("Messages_de", "a = eins\nd = zwei\n");
        write("Messages_de_AT", "b = zwo\ne = new\n");
        write("Messages_en", "a = one\n");
        write("Messages_zh_TW", "a = tw\n");
        write("Messages_zh__Hant", "a = no\n");
        write("Messages_zh_Hant", "a = hant\n");
        write("Messages_nb", "a = nb\n");
        write("Messages_no_NO", "a = no\n");
        write("Main$Plain", "a = of the file\n");
        write("Main$Face", "a = of the file\n");
        write("Main$Argument", "a = of the file\n");
        write("Main$Texts", "a = never seen\n");
        write("Main$Texts_fr", "own = fr\n");
        write("Main$Closed_de", "a = de\n");
        write("Wrong", "a = \\u12\n");
        write("Empty", "");
        write("top", "a = ignored\n");
        write("com/example/Latin", "a = \u00e4b\n".getBytes(StandardCharsets.ISO_8859_1));
        write("top", new byte[] {'a', '=', 't'});
    }
}
