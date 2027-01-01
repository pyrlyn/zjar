package java.nio.file;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.attribute.UserDefinedFileAttributeView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** The attributes that programs give to files. macOS has them with this before their names, as Java does it. */
final class UserView implements UserDefinedFileAttributeView {
    private static final String BEFORE = "user.";
    private static final int MOST = 127;

    private final UnixPath path;
    private final boolean follow;

    UserView(UnixPath path, boolean follow) {
        this.path = path;
        this.follow = follow;
    }

    /** The names, each with a null character after it. */
    private static native String names(String path, boolean follow, int[] error);

    /** How long it is if there are no bytes. An error of the attribute and not of the file is {@code OF_IT} further down. */
    private static native int get(String path, boolean follow, String name, byte[] into);

    private static native int put(String path, boolean follow, String name, byte[] bytes);

    private static native int remove(String path, boolean follow, String name);

    private static final int OF_IT = 1000, TOO_SMALL = 34;

    private int done(int result, String what, String name) throws IOException {
        if (result >= 0) return result;
        if (result > -OF_IT) throw PathCalls.exception(result, path);
        throw new FileSystemException(path.toString(), null, what + " extended attribute '" + name + "': " + (-result - OF_IT == TOO_SMALL ? "Insufficient space in buffer" : PathCalls.problem(-result - OF_IT)));
    }

    private String full(String name) throws IOException {
        Objects.requireNonNull(name, "'name' is null");
        String full = BEFORE + name;
        if (full.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MOST) throw new FileSystemException(path.toString(), null, "'" + full + "' is too big");
        return full;
    }

    public String name() {
        return "user";
    }

    public List<String> list() throws IOException {
        int[] error = new int[1];
        String names = names(path.path, follow, error);
        if (names == null) {
            if (error[0] > -OF_IT) throw PathCalls.exception(error[0], path);
            throw new FileSystemException(path.toString(), null, "Unable to get list of extended attributes");
        }
        List<String> found = new ArrayList<>();
        for (int at = 0, end; at < names.length(); at = end + 1) {
            end = names.indexOf('\0', at);
            if (names.startsWith(BEFORE, at)) found.add(names.substring(at + BEFORE.length(), end));
        }
        return List.copyOf(found);
    }

    public int size(String name) throws IOException {
        return done(get(path.path, follow, full(name), null), "Unable to get size of", name);
    }

    public int read(String name, ByteBuffer dst) throws IOException {
        if (dst.isReadOnly()) throw new IllegalArgumentException("Read-only buffer");
        byte[] bytes = new byte[dst.remaining()];
        int size = done(get(path.path, follow, full(name), bytes), "Error reading", name);
        dst.put(bytes, 0, size);
        return size;
    }

    public int write(String name, ByteBuffer src) throws IOException {
        byte[] bytes = new byte[src.remaining()];
        src.duplicate().get(bytes);
        done(put(path.path, follow, full(name), bytes), "Error writing", name);
        src.position(src.limit());
        return bytes.length;
    }

    public void delete(String name) throws IOException {
        done(remove(path.path, follow, full(name)), "Unable to delete", name);
    }

    void write(String name, Object value) throws IOException {
        write(name, value instanceof byte[] ? ByteBuffer.wrap((byte[]) value) : (ByteBuffer) value);
    }

    Map<String, Object> read(String[] names) throws IOException {
        List<String> wanted = new ArrayList<>();
        for (String name : names) {
            if (name.equals("*")) {
                wanted = list();
                break;
            }
            if (name.isEmpty()) throw new IllegalArgumentException();
            wanted.add(name);
        }
        Map<String, Object> found = new HashMap<>();
        for (String name : wanted) {
            byte[] bytes = new byte[size(name)];
            int size = read(name, ByteBuffer.wrap(bytes));
            found.put(name, size == bytes.length ? bytes : java.util.Arrays.copyOf(bytes, size));
        }
        return found;
    }
}
