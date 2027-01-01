import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes the file that names the class with the loggers. */
public final class Gen {
    public static void main(String[] args) throws IOException {
        Path services = Files.createDirectories(Path.of(args[0], "META-INF", "services"));
        Files.writeString(services.resolve("java.lang.System$LoggerFinder"), "com.example.Main$Finder\n");
    }
}
