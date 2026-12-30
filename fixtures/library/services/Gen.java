import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes the files of the services. */
public final class Gen {
    public static void main(String[] args) throws IOException {
        Path services = Files.createDirectories(Path.of(args[0], "META-INF", "services"));
        Files.writeString(services.resolve("com.example.Main$Service"), """
            # A name of a class with a comment, and lines without any
            com.example.Main$First # it comes first

            \t com.example.Main$Hidden \t
            com.example.Main$NotPublic\r
            com.example.Main$WithArgument\r\r
            com.example.Main$Throws#
            com.example.Main$Unready
            com.example.Main$Abstract
            com.example.Main$Other
            com.example.Main$Factory
            com.example.Main$Inner
            com.example.Main$First
            com.example.Main$Service
            com.example.Main$Gone
            java.lang.Object
            com.example.Main$\u00c9t\u00e9
            com.example.Last""", StandardCharsets.UTF_8);
        Files.writeString(services.resolve("java.lang.Runnable"), "com.example.Main$Task\ncom.example.Main$Task\n");
        Files.writeString(services.resolve("java.util.Comparator"), "# none\n\n");
        // The program never names this one, so its file does not matter.
        Files.writeString(services.resolve("com.example.Unknown"), "not a name\n");
    }
}
