package java.util.jar;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Stops the program when it would have to check a signature. */
public class JarFile extends ZipFile {
    public static final String MANIFEST_NAME = "META-INF/MANIFEST.MF";

    private static final String META = "META-INF/", VERSIONS = META + "versions/";
    private static final Runtime.Version BASE = Runtime.Version.parse("8");
    private static final Runtime.Version RUNTIME = Runtime.Version.parse(Integer.toString(Runtime.version().feature()));

    private final boolean verify;
    private final Runtime.Version version;

    /** What the names of the entries say. */
    private boolean known;
    private String manifestName;
    private boolean isSigned;
    private Set<Integer> versions;

    private Manifest manifest;
    /** Null until it is known. */
    private Boolean isMultiRelease;

    public JarFile(String name) throws IOException {
        this(new File(name), true, OPEN_READ);
    }

    public JarFile(String name, boolean verify) throws IOException {
        this(new File(name), verify, OPEN_READ);
    }

    public JarFile(File file) throws IOException {
        this(file, true, OPEN_READ);
    }

    public JarFile(File file, boolean verify) throws IOException {
        this(file, verify, OPEN_READ);
    }

    public JarFile(File file, boolean verify, int mode) throws IOException {
        this(file, verify, mode, BASE);
    }

    public JarFile(File file, boolean verify, int mode, Runtime.Version version) throws IOException {
        super(file, mode);
        this.verify = verify;
        if (version == null) throw new NullPointerException();
        this.version = version.feature() <= BASE.feature() ? BASE : Runtime.Version.parse(Integer.toString(version.feature()));
    }

    public static Runtime.Version baseVersion() {
        return BASE;
    }

    public static Runtime.Version runtimeVersion() {
        return RUNTIME;
    }

    static native void stop(String what);

    static boolean isSignature(String name) {
        String upper = name.toUpperCase(Locale.ENGLISH);
        if (!upper.startsWith(META) || upper.indexOf('/', META.length()) >= 0) return false;
        return upper.endsWith(".SF") || upper.endsWith(".DSA") || upper.endsWith(".RSA") || upper.endsWith(".EC");
    }

    private synchronized void readNames() {
        if (known) return;
        Set<Integer> versions = new TreeSet<>(Collections.reverseOrder());
        for (Enumeration<? extends ZipEntry> all = super.entries(); all.hasMoreElements(); ) {
            String name = all.nextElement().getName();
            if (name.equalsIgnoreCase(MANIFEST_NAME)) manifestName = name;
            if (isSignature(name)) isSigned = true;
            int number = versionOf(name);
            if (number >= BASE.feature()) versions.add(number);
        }
        this.versions = versions;
        known = true;
    }

    /** That of `META-INF/versions/9/`, or 0. */
    private static int versionOf(String name) {
        if (!name.startsWith(VERSIONS)) return 0;
        int number = 0;
        for (int i = VERSIONS.length(); i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '/') return number;
            if (c < '0' || c > '9' || number > 1000) return 0;
            number = number * 10 + c - '0';
        }
        return 0;
    }

    public final Runtime.Version getVersion() {
        return isMultiRelease() ? version : BASE;
    }

    /** The bytes of the manifest, or null. */
    private byte[] manifestBytes() throws IOException {
        readNames();
        if (manifestName == null) return null;
        try (InputStream in = super.getInputStream(super.getEntry(manifestName))) {
            return in.readAllBytes();
        }
    }

    public Manifest getManifest() throws IOException {
        synchronized (this) {
            if (manifest != null) return manifest;
            byte[] bytes = manifestBytes();
            if (bytes == null) return null;
            manifest = new Manifest(new ByteArrayInputStream(bytes));
            return manifest;
        }
    }

    public final boolean isMultiRelease() {
        synchronized (this) {
            if (isMultiRelease != null) return isMultiRelease;
            try {
                byte[] bytes = manifestBytes();
                isMultiRelease = bytes != null && saysMultiRelease(bytes);
            } catch (IOException | IllegalStateException e) {
                return false;
            }
            return isMultiRelease;
        }
    }

    /** Java wants `true` in the line of the name. */
    private static boolean saysMultiRelease(byte[] bytes) throws IOException {
        if (!"true".equalsIgnoreCase(new Manifest(new ByteArrayInputStream(bytes)).getMainAttributes().getValue(Attributes.Name.MULTI_RELEASE))) return false;
        ManifestLines lines = new ManifestLines(new ByteArrayInputStream(bytes));
        while (lines.next() && lines.length > 0) if (lines.text(0, lines.length).equalsIgnoreCase("Multi-Release: true")) return true;
        return false;
    }

    public JarEntry getJarEntry(String name) {
        return (JarEntry) getEntry(name);
    }

    public ZipEntry getEntry(String name) {
        if (isMultiRelease() && !name.startsWith(META) && version != BASE) {
            for (int number : versions) {
                if (number > version.feature()) continue;
                ZipEntry found = super.getEntry(VERSIONS + number + "/" + name);
                if (found != null) return new JarFileEntry(name, found);
            }
        }
        ZipEntry found = super.getEntry(name);
        return found == null ? null : new JarFileEntry(found.getName(), found);
    }

    public Enumeration<JarEntry> entries() {
        Enumeration<? extends ZipEntry> all = super.entries();
        return new Enumeration<JarEntry>() {
            public boolean hasMoreElements() {
                return all.hasMoreElements();
            }

            public JarEntry nextElement() {
                ZipEntry e = all.nextElement();
                return new JarFileEntry(e.getName(), e);
            }
        };
    }

    public Stream<JarEntry> stream() {
        return super.stream().map(e -> new JarFileEntry(e.getName(), e));
    }

    public Stream<JarEntry> versionedStream() {
        if (!isMultiRelease()) return stream();
        Set<String> names = new LinkedHashSet<>();
        for (Enumeration<? extends ZipEntry> all = super.entries(); all.hasMoreElements(); ) {
            String name = all.nextElement().getName();
            if (name.startsWith(VERSIONS)) {
                int slash = name.indexOf('/', VERSIONS.length());
                int number = versionOf(name);
                if (number < BASE.feature() || number > version.feature() || slash == name.length() - 1) continue;
                name = name.substring(slash + 1);
            }
            names.add(name);
        }
        return names.stream().map(this::getJarEntry).filter(Objects::nonNull);
    }

    public synchronized InputStream getInputStream(ZipEntry ze) throws IOException {
        InputStream in = super.getInputStream(ze);
        if (in != null && verify) {
            readNames();
            if (isSigned && manifestName != null) stop("the signature of a JAR file");
        }
        return in;
    }

    private final class JarFileEntry extends JarEntry {
        /** The one that was asked for. */
        private final String name;

        JarFileEntry(String name, ZipEntry ze) {
            super(ze);
            this.name = name;
        }

        public Attributes getAttributes() throws IOException {
            Manifest all = getManifest();
            return all == null ? null : all.getAttributes(getRealName());
        }

        public String getName() {
            return name;
        }
    }
}
