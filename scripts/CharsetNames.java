import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * Prints library/java/nio/charset/OtherCharsets.java: the names of the charsets that Java 17 has and zjar has not.
 *
 * <p>java scripts/CharsetNames.java
 */
public final class CharsetNames {
    private static final List<Charset> KNOWN = List.of(StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_8,
            StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE, StandardCharsets.UTF_16);

    public static void main(String[] args) {
        TreeSet<String> names = new TreeSet<>();
        for (Charset charset : Charset.availableCharsets().values()) {
            if (KNOWN.contains(charset)) continue;
            List<String> its = new ArrayList<>(charset.aliases());
            its.add(charset.name());
            for (String name : its) {
                // The names are found without regard to case, and some names in the lists do not find their charset.
                if (!charset.equals(find(name))) System.err.println("another charset for " + name);
                if (find(name.toLowerCase(Locale.ROOT)) != find(name) || find(name.toUpperCase(Locale.ROOT)) != find(name)) System.err.println("case matters for " + name);
                names.add(name.toLowerCase(Locale.ROOT));
            }
        }
        System.out.println("package java.nio.charset;");
        System.out.println();
        System.out.println("/**");
        System.out.println(" * The charsets that Java 17 has and zjar has not. Made by scripts/CharsetNames.java from what Java says. Do not edit.");
        System.out.println(" */");
        System.out.println("final class OtherCharsets {");
        System.out.println("    /** Each name in lower case, between two spaces. */");
        System.out.println("    static final String NAMES = \" \"");
        StringBuilder line = new StringBuilder();
        for (String name : names) {
            if (line.length() + name.length() > 110) {
                System.out.println("            + \"" + line + "\"");
                line.setLength(0);
            }
            line.append(name).append(' ');
        }
        System.out.println("            + \"" + line + "\";");
        System.out.println();
        System.out.println("    private OtherCharsets() {");
        System.out.println("    }");
        System.out.println("}");
    }

    private static Charset find(String name) {
        return Charset.isSupported(name) ? Charset.forName(name) : null;
    }
}
