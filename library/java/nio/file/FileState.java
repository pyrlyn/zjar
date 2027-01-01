package java.nio.file;

import java.io.IOException;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** What the system says of a file at one time. */
final class FileState implements PosixFileAttributes {
    private static final int TYPE = 0170000, REGULAR = 0100000, DIRECTORY = 0040000, LINK = 0120000;

    private final long[] state;

    private FileState(long[] state) {
        this.state = state;
    }

    /** Whether links are followed. */
    static boolean follows(LinkOption... options) {
        boolean follows = true;
        for (LinkOption option : options) {
            if (option == null) throw new NullPointerException();
            follows = false;
        }
        return follows;
    }

    static FileState of(UnixPath path, boolean follow) throws IOException {
        long[] state = new long[PathCalls.STATE];
        PathCalls.done(PathCalls.state(path.path, follow, state), path);
        return new FileState(state);
    }

    /** Null if there is none, or an error. */
    static FileState orNull(UnixPath path, boolean follow) {
        long[] state = new long[PathCalls.STATE];
        return PathCalls.state(path.path, follow, state) < 0 ? null : new FileState(state);
    }

    private FileTime time(int at) {
        long seconds = state[at], nanos = state[at + 1];
        if (nanos == 0) return FileTime.from(seconds, TimeUnit.SECONDS);
        try {
            return FileTime.from(Math.addExact(Math.multiplyExact(seconds, 1_000_000_000L), nanos), TimeUnit.NANOSECONDS);
        } catch (ArithmeticException e) {
            return FileTime.from(seconds * 1_000_000L + nanos / 1000, TimeUnit.MICROSECONDS);
        }
    }

    long[] times() {
        return new long[] {state[PathCalls.ACCESSED], state[PathCalls.ACCESSED + 1], state[PathCalls.MODIFIED], state[PathCalls.MODIFIED + 1]};
    }

    long number(int at) {
        return state[at];
    }

    int mode() {
        return (int) state[PathCalls.MODE] & 07777;
    }

    private boolean is(int type) {
        return ((int) state[PathCalls.MODE] & TYPE) == type;
    }

    boolean isSame(FileState other) {
        return state[PathCalls.DEVICE] == other.state[PathCalls.DEVICE] && state[PathCalls.NODE] == other.state[PathCalls.NODE];
    }

    public FileTime lastModifiedTime() {
        return time(PathCalls.MODIFIED);
    }

    public FileTime lastAccessTime() {
        return time(PathCalls.ACCESSED);
    }

    public FileTime creationTime() {
        return time(PathCalls.CREATED);
    }

    FileTime changeTime() {
        return time(PathCalls.CHANGED);
    }

    public UserPrincipal owner() {
        return Owners.user((int) state[PathCalls.USER]);
    }

    public GroupPrincipal group() {
        return Owners.group((int) state[PathCalls.OF_GROUP]);
    }

    public boolean isRegularFile() {
        return is(REGULAR);
    }

    public boolean isDirectory() {
        return is(DIRECTORY);
    }

    public boolean isSymbolicLink() {
        return is(LINK);
    }

    public boolean isOther() {
        return !isRegularFile() && !isDirectory() && !isSymbolicLink();
    }

    public long size() {
        return state[PathCalls.SIZE];
    }

    public Object fileKey() {
        return new Key(state[PathCalls.DEVICE], state[PathCalls.NODE]);
    }

    public Set<PosixFilePermission> permissions() {
        Set<PosixFilePermission> all = new HashSet<>();
        for (PosixFilePermission one : PosixFilePermission.values()) {
            if ((mode() & 0400 >> one.ordinal()) != 0) all.add(one);
        }
        return all;
    }

    static int modeOf(Set<PosixFilePermission> perms) {
        int mode = 0;
        for (PosixFilePermission one : perms) {
            if (one == null) throw new NullPointerException();
            mode |= 0400 >> one.ordinal();
        }
        return mode;
    }

    static final class Key {
        private final long device;
        private final long node;

        Key(long device, long node) {
            this.device = device;
            this.node = node;
        }

        public boolean equals(Object obj) {
            return obj instanceof Key && ((Key) obj).device == device && ((Key) obj).node == node;
        }

        public int hashCode() {
            return Long.hashCode(device) + Long.hashCode(node);
        }

        public String toString() {
            return "(dev=" + Long.toHexString(device) + ",ino=" + node + ")";
        }
    }
}
