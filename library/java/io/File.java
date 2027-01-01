package java.io;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class File implements Serializable, Comparable<File> {
    private static final long serialVersionUID = 301077366599181567L;

    public static final char separatorChar = '/';
    public static final String separator = "/";
    public static final char pathSeparatorChar = ':';
    public static final String pathSeparator = ":";

    // As in Java, a later change of these properties changes nothing here.
    private static final String directory = System.getProperty("user.dir");
    private static final String temporary = System.getProperty("java.io.tmpdir");

    /** Without two slashes in a row, and without one at the end. */
    private String path;

    public File(String pathname) {
        if (pathname == null) throw new NullPointerException();
        path = normal(pathname);
    }

    public File(String parent, String child) {
        if (child == null) throw new NullPointerException();
        path = parent == null ? normal(child) : below(parent.isEmpty() ? "/" : normal(parent), normal(child));
    }

    public File(File parent, String child) {
        if (child == null) throw new NullPointerException();
        path = parent == null ? normal(child) : below(parent.path.isEmpty() ? "/" : parent.path, normal(child));
    }

    public File(URI uri) {
        if (!uri.isAbsolute()) throw new IllegalArgumentException("URI is not absolute");
        if (uri.isOpaque()) throw new IllegalArgumentException("URI is not hierarchical");
        if (!"file".equalsIgnoreCase(uri.getScheme())) throw new IllegalArgumentException("URI scheme is not \"file\"");
        if (uri.getRawAuthority() != null) throw new IllegalArgumentException("URI has an authority component");
        if (uri.getRawFragment() != null) throw new IllegalArgumentException("URI has a fragment component");
        if (uri.getRawQuery() != null) throw new IllegalArgumentException("URI has a query component");
        String text = uri.getPath();
        if (text.isEmpty()) throw new IllegalArgumentException("URI path component is empty");
        path = normal(text);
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

    private static String below(String parent, String child) {
        if (child.isEmpty()) return parent;
        if (parent.equals("/")) return child.startsWith("/") ? child : parent + child;
        return child.startsWith("/") ? parent + child : parent + "/" + child;
    }

    final boolean isInvalid() {
        return path.indexOf('\0') >= 0;
    }

    public String getName() {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    public String getParent() {
        int end = path.lastIndexOf('/');
        if (end > 0) return path.substring(0, end);
        return end == 0 && path.length() > 1 ? "/" : null;
    }

    public File getParentFile() {
        String parent = getParent();
        return parent == null ? null : new File(parent);
    }

    public String getPath() {
        return path;
    }

    public boolean isAbsolute() {
        return path.startsWith("/");
    }

    public String getAbsolutePath() {
        return isAbsolute() ? path : below(directory, path);
    }

    public URI toURI() {
        File file = getAbsoluteFile();
        String text = file.path;
        if (!text.endsWith("/") && file.isDirectory()) text += "/";
        // Without an authority two slashes would begin one.
        if (text.startsWith("//")) text = "//" + text;
        try {
            return new URI("file", null, text, null);
        } catch (URISyntaxException e) {
            throw new Error(e);
        }
    }

    @Deprecated
    public URL toURL() throws MalformedURLException {
        if (isInvalid()) throw new MalformedURLException("Invalid file path");
        String text = getAbsolutePath();
        if (!text.endsWith("/") && isDirectory()) text += "/";
        return new URL("file", "", text);
    }

    public static File[] listRoots() {
        return new File[] {new File("/")};
    }

    private long space(int which) {
        return isInvalid() ? 0 : FileCalls.state(path, which);
    }

    public long getTotalSpace() {
        return space(FileCalls.TOTAL_SPACE);
    }

    public long getFreeSpace() {
        return space(FileCalls.FREE_SPACE);
    }

    public long getUsableSpace() {
        return space(FileCalls.USABLE_SPACE);
    }

    public File getAbsoluteFile() {
        return new File(getAbsolutePath());
    }

    public String getCanonicalPath() throws IOException {
        if (isInvalid()) throw new IOException("Invalid file path");
        String at = getAbsolutePath();
        String real = FileCalls.real(at);
        if (real != null) return real;
        // The part that is there without its links, and then the rest as it is written.
        int end = at.length();
        while (real == null && end > 0) {
            end = at.lastIndexOf('/', end - 1);
            real = FileCalls.real(end <= 0 ? "/" : at.substring(0, end));
        }
        List<String> names = new ArrayList<>();
        for (String name : ((real == null ? "" : real) + at.substring(Math.max(end, 0))).split("/")) {
            if (name.equals("..")) {
                if (!names.isEmpty()) names.remove(names.size() - 1);
            } else if (!name.isEmpty() && !name.equals(".")) {
                names.add(name);
            }
        }
        return "/" + String.join("/", names);
    }

    public File getCanonicalFile() throws IOException {
        return new File(getCanonicalPath());
    }

    private long state(int which) {
        return isInvalid() ? 0 : FileCalls.state(path, which);
    }

    private boolean may(int what) {
        return !isInvalid() && FileCalls.may(path, what);
    }

    public boolean canRead() {
        return may(4);
    }

    public boolean canWrite() {
        return may(2);
    }

    public boolean canExecute() {
        return may(1);
    }

    public boolean exists() {
        return state(FileCalls.KIND) != FileCalls.NOTHING;
    }

    public boolean isDirectory() {
        return state(FileCalls.KIND) == FileCalls.DIRECTORY;
    }

    public boolean isFile() {
        return state(FileCalls.KIND) == FileCalls.REGULAR;
    }

    public boolean isHidden() {
        return !isInvalid() && getName().startsWith(".");
    }

    public long lastModified() {
        return state(FileCalls.MODIFIED);
    }

    public long length() {
        return state(FileCalls.LENGTH);
    }

    public boolean createNewFile() throws IOException {
        if (isInvalid()) throw new IOException("Invalid file path");
        int file = FileCalls.open(path, FileCalls.CREATE);
        if (file == -FileCalls.EXISTS) return false;
        FileCalls.close(FileCalls.done(file));
        return true;
    }

    private boolean change(int what, long value) {
        return !isInvalid() && FileCalls.change(path, what, value) == 0;
    }

    public boolean delete() {
        return change(FileCalls.REMOVE, 0);
    }

    /** Those that were named last are deleted first. */
    public void deleteOnExit() {
        change(FileCalls.REMOVE_AT_EXIT, 0);
    }

    public String[] list() {
        String names = isInvalid() ? null : FileCalls.names(path);
        if (names == null) return null;
        // No name has a slash.
        return names.isEmpty() ? new String[0] : names.split("/");
    }

    public String[] list(FilenameFilter filter) {
        String[] names = list();
        if (names == null || filter == null) return names;
        List<String> some = new ArrayList<>();
        for (String name : names) {
            if (filter.accept(this, name)) some.add(name);
        }
        return some.toArray(new String[0]);
    }

    public File[] listFiles() {
        return listFiles((FilenameFilter) null);
    }

    public File[] listFiles(FilenameFilter filter) {
        String[] names = list();
        if (names == null) return null;
        List<File> some = new ArrayList<>();
        for (String name : names) {
            if (filter == null || filter.accept(this, name)) some.add(new File(this, name));
        }
        return some.toArray(new File[0]);
    }

    public File[] listFiles(FileFilter filter) {
        String[] names = list();
        if (names == null) return null;
        List<File> some = new ArrayList<>();
        for (String name : names) {
            File file = new File(this, name);
            if (filter == null || filter.accept(file)) some.add(file);
        }
        return some.toArray(new File[0]);
    }

    public boolean mkdir() {
        return change(FileCalls.MAKE, 0);
    }

    public boolean mkdirs() {
        if (exists()) return false;
        if (mkdir()) return true;
        File whole;
        try {
            whole = getCanonicalFile();
        } catch (IOException e) {
            return false;
        }
        File parent = whole.getParentFile();
        return parent != null && (parent.mkdirs() || parent.exists()) && whole.mkdir();
    }

    public boolean renameTo(File dest) {
        if (dest == null) throw new NullPointerException();
        return !isInvalid() && !dest.isInvalid() && FileCalls.rename(path, dest.path) == 0;
    }

    public boolean setLastModified(long time) {
        if (time < 0) throw new IllegalArgumentException("Negative time");
        return change(FileCalls.SET_MODIFIED, time);
    }

    public boolean setReadOnly() {
        return permit(0222, false, false);
    }

    public boolean setWritable(boolean writable, boolean ownerOnly) {
        return permit(0222, writable, ownerOnly);
    }

    public boolean setWritable(boolean writable) {
        return setWritable(writable, true);
    }

    public boolean setReadable(boolean readable, boolean ownerOnly) {
        return permit(0444, readable, ownerOnly);
    }

    public boolean setReadable(boolean readable) {
        return setReadable(readable, true);
    }

    public boolean setExecutable(boolean executable, boolean ownerOnly) {
        return permit(0111, executable, ownerOnly);
    }

    public boolean setExecutable(boolean executable) {
        return setExecutable(executable, true);
    }

    private boolean permit(int bits, boolean on, boolean ownerOnly) {
        if (!exists()) return false;
        int some = ownerOnly ? bits & 0700 : bits;
        long mode = state(FileCalls.MODE);
        return change(FileCalls.SET_MODE, on ? mode | some : mode & ~some);
    }

    public static File createTempFile(String prefix, String suffix, File directory) throws IOException {
        if (prefix.length() < 3) throw new IllegalArgumentException("Prefix string \"" + prefix + "\" too short: length must be at least 3");
        String end = suffix == null ? ".tmp" : suffix;
        File in = directory == null ? new File(temporary) : directory;
        String start = new File(prefix).getName();
        Random random = new Random();
        while (true) {
            String name = start + Long.toUnsignedString(random.nextLong()) + end;
            File file = new File(in, name);
            if (!name.equals(file.getName()) || file.isInvalid()) throw new IOException("Unable to create temporary file, " + name);
            if (file.createNewFile()) return file;
        }
    }

    public static File createTempFile(String prefix, String suffix) throws IOException {
        return createTempFile(prefix, suffix, null);
    }

    public java.nio.file.Path toPath() {
        return java.nio.file.Path.of(path);
    }

    public int compareTo(File pathname) {
        return path.compareTo(pathname.path);
    }

    public boolean equals(Object obj) {
        return obj instanceof File && path.equals(((File) obj).path);
    }

    public int hashCode() {
        return path.hashCode() ^ 1234321;
    }

    public String toString() {
        return path;
    }

    private synchronized void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        s.writeChar(separatorChar);
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        path = normal(path.replace(s.readChar(), separatorChar));
    }
}
