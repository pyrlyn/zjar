package java.nio.file;

import java.io.IOException;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.FileOwnerAttributeView;
import java.nio.file.attribute.FileStoreAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.UserDefinedFileAttributeView;
import java.util.ArrayList;
import java.util.List;

/** What the system has mounted at one place. */
final class SystemStore extends FileStore {
    private static final int TOTAL = 0, USABLE = 1, FREE = 2, BLOCK = 3, READ_ONLY = 4, NUMBERS = 5;

    private final UnixPath path;
    private final String place;
    private final String name;
    private final String type;
    private final boolean readOnly;

    private SystemStore(UnixPath path, String texts, boolean readOnly) {
        this.path = path;
        String[] all = texts.split("\0", -1);
        place = all[0];
        name = all[1];
        type = all[2];
        this.readOnly = readOnly;
    }

    /** Where it is, what it is and its type, or null. */
    private static native String about(String path, long[] numbers, int[] error);

    /** The places of all, each with a null character after it. */
    private static native String places();

    private static long[] numbers(UnixPath path) throws IOException {
        long[] numbers = new long[NUMBERS];
        int[] error = new int[1];
        if (about(path.path, numbers, error) == null) throw PathCalls.exception(error[0], path);
        return numbers;
    }

    static SystemStore of(UnixPath path) throws IOException {
        long[] numbers = new long[NUMBERS];
        int[] error = new int[1];
        String texts = about(path.path, numbers, error);
        if (texts == null) throw PathCalls.exception(error[0], path);
        return new SystemStore(path, texts, numbers[READ_ONLY] != 0);
    }

    static Iterable<FileStore> all() {
        List<FileStore> all = new ArrayList<>();
        String places = places();
        for (int at = 0, end; at < places.length(); at = end + 1) {
            end = places.indexOf('\0', at);
            try {
                all.add(of(UnixPath.of(places.substring(at, end))));
            } catch (IOException e) {
                // It is no longer there, or the program may not know.
            }
        }
        return all;
    }

    public String name() {
        return name;
    }

    public String type() {
        return type;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public long getTotalSpace() throws IOException {
        return numbers(path)[TOTAL];
    }

    public long getUsableSpace() throws IOException {
        return numbers(path)[USABLE];
    }

    public long getUnallocatedSpace() throws IOException {
        return numbers(path)[FREE];
    }

    public long getBlockSize() throws IOException {
        return numbers(path)[BLOCK];
    }

    public boolean supportsFileAttributeView(Class<? extends FileAttributeView> type) {
        if (type == null) throw new NullPointerException();
        return type == BasicFileAttributeView.class || type == PosixFileAttributeView.class || type == FileOwnerAttributeView.class
            || type == UserDefinedFileAttributeView.class;
    }

    public boolean supportsFileAttributeView(String name) {
        return name.equals("basic") || name.equals("unix") || name.equals("posix") || name.equals("owner") || name.equals("user");
    }

    public <V extends FileStoreAttributeView> V getFileStoreAttributeView(Class<V> type) {
        if (type == null) throw new NullPointerException();
        return null;
    }

    public Object getAttribute(String attribute) throws IOException {
        if (attribute.equals("totalSpace")) return getTotalSpace();
        if (attribute.equals("usableSpace")) return getUsableSpace();
        if (attribute.equals("unallocatedSpace")) return getUnallocatedSpace();
        throw new UnsupportedOperationException("'" + attribute + "' not recognized");
    }

    public boolean equals(Object obj) {
        return obj instanceof SystemStore && ((SystemStore) obj).place.equals(place) && ((SystemStore) obj).name.equals(name);
    }

    public int hashCode() {
        return place.hashCode() ^ name.hashCode();
    }

    public String toString() {
        return place + " (" + name + ")";
    }
}
