import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes a file that no program can be built with. */
public final class Gen {
    public static void main(String[] args) throws IOException {
        Path services = Files.createDirectories(Path.of(args[0], "META-INF", "services"));
        Files.writeString(services.resolve("com.example.Main$Service"), "com.example.Main and more\n");
    }
}
