import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes the files with texts. */
public class Gen {
    public static void main(String[] args) throws IOException {
        Path folder = Files.createDirectories(Path.of(args[0], "com", "example"));
        Files.writeString(folder.resolve("Texts.properties"), "hello = Hello {0}\nplain = Plain\nLOUD = Loud\nINFO = never\n");
        Files.writeString(folder.resolve("Texts_de.properties"), "hello = Hallo {0}\nLOUD = Laut\n");
        Files.writeString(folder.resolve("Other.properties"), "hello = Other {0}\n");
    }
}
