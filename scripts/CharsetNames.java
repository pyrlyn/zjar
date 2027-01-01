import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Prints library/java/nio/charset/CharsetList.java: the names of the charsets of Java 17 and which contain which.
 *
 * <p>java scripts/CharsetNames.java
 */
public final class CharsetNames {
    private static final Set<String> STANDARD = Set.of("US-ASCII", "ISO-8859-1", "UTF-8", "UTF-16BE", "UTF-16LE", "UTF-16");

    public static void main(String[] args) throws Exception {
        List<String> lines = new ArrayList<>();
        List<String> sets = new ArrayList<>();
        for (Charset charset : Charset.availableCharsets().values()) {
            TreeSet<String> others = new TreeSet<>();
            for (Charset other : Charset.availableCharsets().values()) if (other != charset && charset.contains(other)) others.add(other.name());
            if (!charset.contains(charset)) throw new AssertionError(charset);
            String set = " " + String.join(" ", others) + " ";
            if (!sets.contains(set)) sets.add(set);
            String old;
            try (InputStreamReader reader = new InputStreamReader(InputStream.nullInputStream(), charset)) {
                old = reader.getEncoding();
            }
            StringBuilder line = new StringBuilder(charset.name()).append(' ').append(old).append(' ').append(sets.indexOf(set));
            // The names are found without regard to case, and some names in the lists do not find their charset.
            for (String name : charset.aliases()) {
                line.append(' ').append(name);
                if (!charset.equals(find(name))) System.err.println("another charset for " + name);
                if (find(name.toLowerCase(Locale.ROOT)) != find(name) || find(name.toUpperCase(Locale.ROOT)) != find(name)) System.err.println("case matters for " + name);
            }
            if (!STANDARD.contains(charset.name())) lines.add(line.toString());
            else lines.add(charset.name() + " " + old + " " + sets.indexOf(set));
        }
        System.out.println("package java.nio.charset;");
        System.out.println();
        System.out.println("/** The charsets of Java 17. Made by scripts/CharsetNames.java from what Java says. Do not edit. */");
        System.out.println("final class CharsetList {");
        System.out.println("    /** The name, the old name, the number of the set of the other charsets that it contains, and the aliases, which those of `StandardCharsets` have in CharsetNames. */");
        print("LINES", lines);
        System.out.println();
        System.out.println("    /** Each name between two spaces. */");
        print("SETS", sets);
        System.out.println();
        System.out.println("    private CharsetList() {\n    }\n}");
    }

    private static void print(String name, List<String> lines) {
        System.out.println("    static final String[] " + name + " = {");
        for (String line : lines) System.out.println("        \"" + line + "\",");
        System.out.println("    };");
    }

    private static Charset find(String name) {
        return Charset.isSupported(name) ? Charset.forName(name) : null;
    }
}
