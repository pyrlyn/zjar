package java.nio.file;

import java.io.IOException;
import java.nio.file.attribute.FileOwnerAttributeView;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** The attributes of a file, under the names that the methods of {@link Files} take too. */
final class FileView implements PosixFileAttributeView {
    private static final String[] BASIC = {"size", "creationTime", "lastAccessTime", "lastModifiedTime", "isDirectory", "isRegularFile", "isSymbolicLink", "isOther", "fileKey"};
    private static final String[] POSIX = {"permissions", "owner", "group"};
    private static final String[] UNIX = {"mode", "ino", "dev", "rdev", "nlink", "uid", "gid", "ctime"};

    private final UnixPath path;
    private final boolean follow;

    FileView(UnixPath path, boolean follow) {
        this.path = path;
        this.follow = follow;
    }

    public String name() {
        return "posix";
    }

    public FileState readAttributes() throws IOException {
        return FileState.of(path, follow);
    }

    public UserPrincipal getOwner() throws IOException {
        return readAttributes().owner();
    }

    private void change(int what, int value) throws IOException {
        PathCalls.done(PathCalls.set(path.path, what, value, follow), path);
    }

    public void setOwner(UserPrincipal owner) throws IOException {
        change(PathCalls.OWNER, Owners.userOf(owner));
    }

    public void setGroup(GroupPrincipal group) throws IOException {
        change(PathCalls.GROUP, Owners.groupOf(group));
    }

    public void setPermissions(Set<PosixFilePermission> perms) throws IOException {
        change(PathCalls.PERMISSIONS, FileState.modeOf(perms));
    }

    /** As in Java on macOS, nothing sets the time when the file was made. */
    public void setTimes(FileTime lastModifiedTime, FileTime lastAccessTime, FileTime createTime) throws IOException {
        if (lastModifiedTime == null && lastAccessTime == null) return;
        long[] times = readAttributes().times();
        if (lastAccessTime != null) put(lastAccessTime, times, 0);
        if (lastModifiedTime != null) put(lastModifiedTime, times, 2);
        PathCalls.done(PathCalls.times(path.path, follow, times), path);
    }

    static void put(FileTime time, long[] times, int at) {
        long nanos = time.to(TimeUnit.NANOSECONDS);
        times[at] = Math.floorDiv(nanos, 1_000_000_000L);
        times[at + 1] = Math.floorMod(nanos, 1_000_000_000L);
    }

    private static boolean has(String[] names, String name) {
        for (String one : names) if (one.equals(name)) return true;
        return false;
    }

    private static IllegalArgumentException unknown(String name) {
        return new IllegalArgumentException("'" + name + "' not recognized");
    }

    private static Object value(FileState state, String name) {
        switch (name) {
            case "size": return state.size();
            case "creationTime": return state.creationTime();
            case "lastAccessTime": return state.lastAccessTime();
            case "lastModifiedTime": return state.lastModifiedTime();
            case "isDirectory": return state.isDirectory();
            case "isRegularFile": return state.isRegularFile();
            case "isSymbolicLink": return state.isSymbolicLink();
            case "isOther": return state.isOther();
            case "fileKey": return state.fileKey();
            case "permissions": return state.permissions();
            case "owner": return state.owner();
            case "group": return state.group();
            case "mode": return (int) state.number(PathCalls.MODE);
            case "ino": return state.number(PathCalls.NODE);
            case "dev": return state.number(PathCalls.DEVICE);
            case "rdev": return state.number(PathCalls.SPECIAL);
            case "nlink": return (int) state.number(PathCalls.LINKS);
            case "uid": return (int) state.number(PathCalls.USER);
            case "gid": return (int) state.number(PathCalls.OF_GROUP);
            default: return state.changeTime();
        }
    }

    /** The view before the colon, or "basic". */
    private static String viewOf(String attribute) {
        int colon = attribute.indexOf(':');
        if (colon < 0) return "basic";
        if (colon == 0) throw new IllegalArgumentException(attribute);
        String view = attribute.substring(0, colon);
        if (!view.equals("basic") && !view.equals("posix") && !view.equals("unix") && !view.equals("owner") && !view.equals("user"))
            throw new UnsupportedOperationException("View '" + view + "' not available");
        return view;
    }

    static Map<String, Object> read(UnixPath path, String attributes, LinkOption... options) throws IOException {
        String view = viewOf(attributes);
        boolean follow = FileState.follows(options);
        String[] names = attributes.substring(attributes.indexOf(':') + 1).split(",");
        if (names.length == 0) return Collections.unmodifiableMap(new HashMap<>());
        if (view.equals("user")) return new UserView(path, follow).read(names);
        Map<String, Object> found = new HashMap<>();
        boolean isOwner = view.equals("owner"), isPosix = !isOwner && !view.equals("basic"), isUnix = view.equals("unix");
        boolean all = false;
        for (String name : names) {
            if (name.equals("*")) all = true;
            else if (isOwner ? !name.equals("owner") : !has(BASIC, name) && !(isPosix && has(POSIX, name)) && !(isUnix && has(UNIX, name)))
                throw unknown(isOwner ? "owner:" + name : name);
        }
        FileState state = FileState.of(path, follow);
        if (isOwner) {
            found.put("owner", state.owner());
        } else if (all) {
            for (String name : BASIC) found.put(name, value(state, name));
            if (isPosix) for (String name : POSIX) found.put(name, value(state, name));
            if (isUnix) for (String name : UNIX) found.put(name, value(state, name));
        } else {
            for (String name : names) found.put(name, value(state, name));
        }
        return Collections.unmodifiableMap(found);
    }

    @SuppressWarnings("unchecked")
    static void write(UnixPath path, String attribute, Object value, LinkOption... options) throws IOException {
        String view = viewOf(attribute), name = attribute.substring(attribute.indexOf(':') + 1);
        boolean follow = FileState.follows(options);
        if (view.equals("user")) {
            new UserView(path, follow).write(name, value);
            return;
        }
        FileView its = new FileView(path, follow);
        boolean isOwner = view.equals("owner"), isPosix = view.equals("posix") || view.equals("unix");
        if (isOwner || isPosix) {
            if (name.equals("owner")) {
                its.setOwner((UserPrincipal) value);
                return;
            }
            if (isPosix && name.equals("group")) {
                its.setGroup((GroupPrincipal) value);
                return;
            }
            if (isPosix && name.equals("permissions")) {
                its.setPermissions((Set<PosixFilePermission>) value);
                return;
            }
        }
        if (view.equals("unix") && (name.equals("mode") || name.equals("uid") || name.equals("gid"))) {
            its.change(name.equals("mode") ? PathCalls.PERMISSIONS : name.equals("uid") ? PathCalls.OWNER : PathCalls.GROUP, (Integer) value);
            return;
        }
        if (!isOwner) {
            switch (name) {
                case "lastModifiedTime": its.setTimes((FileTime) value, null, null); return;
                case "lastAccessTime": its.setTimes(null, (FileTime) value, null); return;
                case "creationTime": its.setTimes(null, null, (FileTime) value); return;
                default:
            }
        }
        throw unknown(view + ":" + name);
    }

    /** The same under another name, and no more than what the type says. */
    static final class Basic implements java.nio.file.attribute.BasicFileAttributeView {
        private final FileView its;

        Basic(FileView its) {
            this.its = its;
        }

        public String name() {
            return "basic";
        }

        public FileState readAttributes() throws IOException {
            return its.readAttributes();
        }

        public void setTimes(FileTime lastModifiedTime, FileTime lastAccessTime, FileTime createTime) throws IOException {
            its.setTimes(lastModifiedTime, lastAccessTime, createTime);
        }
    }

    static final class Owner implements FileOwnerAttributeView {
        private final FileView its;

        Owner(FileView its) {
            this.its = its;
        }

        public String name() {
            return "owner";
        }

        public UserPrincipal getOwner() throws IOException {
            return its.getOwner();
        }

        public void setOwner(UserPrincipal owner) throws IOException {
            its.setOwner(owner);
        }
    }
}
