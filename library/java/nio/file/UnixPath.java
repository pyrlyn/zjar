package java.nio.file;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** A path of macOS. */
final class UnixPath implements Path {
    static final UnixPath ROOT = new UnixPath("/");
    private static final UnixPath EMPTY = new UnixPath("");
    // As in Java, a later change of the property changes nothing here.
    private static final UnixPath DIRECTORY = of(System.getProperty("user.dir"));

    /**
     * What the system gets: without two slashes in a row or one at the end, and with marks apart from their characters.
     */
    final String path;

    private UnixPath(String path) {
        this.path = path;
    }

    static UnixPath of(String input) {
        String text = normal(input);
        boolean plain = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 0) throw new InvalidPathException(input, "Nul character not allowed");
            if (c > 0x80) plain = false;
        }
        if (!plain) {
            text = PathCalls.marks(text, true);
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (!Character.isSurrogate(c)) continue;
                if (Character.isLowSurrogate(c) || ++i == text.length() || !Character.isLowSurrogate(text.charAt(i)))
                    throw new InvalidPathException(text, "Malformed input or input contains unmappable characters");
            }
        }
        return new UnixPath(text);
    }

    static Path of(URI uri) {
        if (!uri.isAbsolute()) throw new IllegalArgumentException("URI is not absolute");
        if (uri.isOpaque()) throw new IllegalArgumentException("URI is not hierarchical");
        if (uri.getRawAuthority() != null) throw new IllegalArgumentException("URI has an authority component");
        if (uri.getRawFragment() != null) throw new IllegalArgumentException("URI has a fragment component");
        if (uri.getRawQuery() != null) throw new IllegalArgumentException("URI has a query component");
        if (!uri.toString().startsWith("file:///")) return new File(uri).toPath();
        String raw = uri.getRawPath();
        for (int i = 0; i < raw.length(); i++) if (raw.charAt(i) >= 0x80) throw new IllegalArgumentException("Bad escape");
        if (raw.contains("%00")) throw new IllegalArgumentException("Nul character not allowed");
        return of(uri.getPath());
    }

    public URI toUri() {
        String text = ((UnixPath) toAbsolutePath()).path;
        StringBuilder uri = new StringBuilder("file://");
        for (byte value : text.getBytes(StandardCharsets.UTF_8)) {
            char c = (char) (value & 0xff);
            if (c < 0x80 && (Character.isLetterOrDigit(c) || "-_.!~*'();/:@&=+$,".indexOf(c) >= 0)) uri.append(c);
            else uri.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16))).append(Character.toUpperCase(Character.forDigit(c & 15, 16)));
        }
        if (!text.endsWith("/") && Files.isDirectory(this)) uri.append('/');
        return URI.create(uri.toString());
    }

    /** The path that a method of Files gets. */
    static UnixPath own(Path path) {
        if (path.getFileSystem() != FileSystems.getDefault()) throw new ProviderMismatchException();
        return its(path);
    }

    static UnixPath its(Path path) {
        if (path == null) throw new NullPointerException();
        if (!(path instanceof UnixPath)) throw new ProviderMismatchException();
        return (UnixPath) path;
    }

    private static String normal(String text) {
        if (!text.endsWith("/") && !text.contains("//")) return text;
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != '/' || out.length() == 0 || out.charAt(out.length() - 1) != '/') out.append(c);
        }
        if (out.length() > 1 && out.charAt(out.length() - 1) == '/') out.setLength(out.length() - 1);
        return out.toString();
    }

    public FileSystem getFileSystem() {
        return FileSystems.getDefault();
    }

    public boolean isAbsolute() {
        return path.startsWith("/");
    }

    public Path getRoot() {
        return isAbsolute() ? ROOT : null;
    }

    private boolean isRoot() {
        return path.equals("/");
    }

    public Path getFileName() {
        if (isRoot()) return null;
        int slash = path.lastIndexOf('/');
        return slash < 0 ? this : new UnixPath(path.substring(slash + 1));
    }

    public Path getParent() {
        int slash = path.lastIndexOf('/');
        if (slash < 0 || isRoot()) return null;
        return slash == 0 ? ROOT : new UnixPath(path.substring(0, slash));
    }

    /** Where the name begins, or after the end if there are only `index` names. */
    private int begin(int index) {
        int at = isAbsolute() ? 1 : 0;
        for (; index > 0; index--) {
            int slash = path.indexOf('/', at);
            at = slash < 0 ? path.length() + 1 : slash + 1;
        }
        return at;
    }

    public int getNameCount() {
        if (isRoot()) return 0;
        int count = 1;
        for (int i = 1; i < path.length(); i++) {
            if (path.charAt(i) == '/') count++;
        }
        return count;
    }

    public Path getName(int index) {
        if (index < 0 || index >= getNameCount()) throw new IllegalArgumentException();
        return new UnixPath(path.substring(begin(index), begin(index + 1) - 1));
    }

    public Path subpath(int beginIndex, int endIndex) {
        if (beginIndex < 0 || endIndex > getNameCount() || beginIndex >= endIndex) throw new IllegalArgumentException();
        return new UnixPath(path.substring(begin(beginIndex), begin(endIndex) - 1));
    }

    public boolean startsWith(Path other) {
        if (!(java.util.Objects.requireNonNull(other) instanceof UnixPath)) return false;
        String its = ((UnixPath) other).path;
        if (its.isEmpty() || path.isEmpty()) return its.equals(path);
        return path.startsWith(its) && (its.length() == path.length() || its.equals("/") || path.charAt(its.length()) == '/');
    }

    public boolean endsWith(Path other) {
        if (!(java.util.Objects.requireNonNull(other) instanceof UnixPath)) return false;
        String its = ((UnixPath) other).path;
        if (its.isEmpty() || path.isEmpty() || its.startsWith("/")) return its.equals(path);
        return path.endsWith(its) && (its.length() == path.length() || path.charAt(path.length() - its.length() - 1) == '/');
    }

    private String[] names() {
        return isRoot() ? new String[0] : path.substring(begin(0)).split("/", -1);
    }

    private static UnixPath join(boolean absolute, List<String> names) {
        return new UnixPath((absolute ? "/" : "") + String.join("/", names));
    }

    public Path normalize() {
        List<String> out = new ArrayList<>();
        boolean changed = false;
        for (String name : names()) {
            boolean up = name.equals("..");
            if (up && !out.isEmpty() && !out.get(out.size() - 1).equals("..")) out.remove(out.size() - 1);
            else if (!name.equals(".") && !(up && isAbsolute())) {
                out.add(name);
                continue;
            }
            changed = true;
        }
        return changed ? join(isAbsolute(), out) : this;
    }

    public UnixPath resolve(Path other) {
        UnixPath its = its(other);
        if (its.isAbsolute() || path.isEmpty()) return its;
        if (its.path.isEmpty()) return this;
        return below(its.path);
    }

    UnixPath below(String name) {
        return new UnixPath(path.isEmpty() ? name : isRoot() ? "/" + name : path + "/" + name);
    }

    public Path relativize(Path other) {
        UnixPath to = its(other);
        if (to.equals(this)) return EMPTY;
        if (isAbsolute() != to.isAbsolute()) throw new IllegalArgumentException("'other' is different type of Path");
        if (path.isEmpty()) return to;
        String[] from = ((UnixPath) normalize()).names(), names = ((UnixPath) to.normalize()).names();
        if (from.length == 1 && from[0].isEmpty()) from = new String[0];
        if (names.length == 1 && names[0].isEmpty()) names = new String[0];
        int same = 0;
        while (same < from.length && same < names.length && from[same].equals(names[same])) same++;
        List<String> out = new ArrayList<>();
        for (int i = same; i < from.length; i++) {
            if (from[i].equals("..")) throw new IllegalArgumentException("Unable to compute relative  path from " + this + " to " + other);
            out.add("..");
        }
        for (int i = same; i < names.length; i++) out.add(names[i]);
        return join(false, out);
    }

    public Path toAbsolutePath() {
        return isAbsolute() ? this : DIRECTORY.resolve(this);
    }

    public Path toRealPath(LinkOption... options) throws IOException {
        UnixPath whole = (UnixPath) toAbsolutePath();
        if (FileState.follows(options)) {
            int[] error = new int[1];
            String real = PathCalls.real(whole.path, error);
            if (real == null) throw PathCalls.exception(error[0], this);
            return new UnixPath(real);
        }
        UnixPath out = ROOT;
        for (String name : whole.names()) {
            if (name.equals(".") || name.isEmpty()) continue;
            if (name.equals("..") && !FileState.of(out, false).isSymbolicLink()) {
                Path parent = out.getParent();
                out = parent == null ? ROOT : (UnixPath) parent;
            } else {
                out = out.below(name);
            }
        }
        PathCalls.done(PathCalls.state(out.path, false, new long[PathCalls.STATE]), whole);
        return out;
    }

    public int compareTo(Path other) {
        byte[] a = path.getBytes(StandardCharsets.UTF_8), b = ((UnixPath) other).path.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < a.length && i < b.length; i++) {
            if (a[i] != b[i]) return (a[i] & 0xFF) - (b[i] & 0xFF);
        }
        return a.length - b.length;
    }

    public boolean equals(Object other) {
        return other instanceof UnixPath && ((UnixPath) other).path.equals(path);
    }

    public int hashCode() {
        int hash = 0;
        for (byte b : path.getBytes(StandardCharsets.UTF_8)) hash = 31 * hash + (b & 0xFF);
        return hash;
    }

    public String toString() {
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) > 0x80) return PathCalls.marks(path, false);
        }
        return path;
    }
}
