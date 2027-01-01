package java.nio.file;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.net.URLConnection;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnmappableCharacterException;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.FileOwnerAttributeView;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserDefinedFileAttributeView;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.BiPredicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import sun.nio.ch.OpenFile;
import sun.nio.ch.FileChannelImpl;
import sun.net.www.Handlers;

public final class Files {
    private static final int BUFFER = 8192;

    private Files() {}

    private static int open(UnixPath path, int how, int mode) throws IOException {
        int file = PathCalls.open(path.path, how, mode);
        if (file == -PathCalls.LOOP && (how & PathCalls.NO_FOLLOW) != 0) {
            throw new IOException(PathCalls.problem(PathCalls.LOOP) + " (NOFOLLOW_LINKS specified)");
        }
        PathCalls.done(file, path);
        return file;
    }

    /** The bits that `PathCalls.open` takes, for reading or writing. */
    private static int how(boolean writes, OpenOption... options) {
        int how = writes ? PathCalls.WRITE : PathCalls.READ;
        for (OpenOption option : options) {
            if (option == null) throw new NullPointerException();
            if (option == LinkOption.NOFOLLOW_LINKS) {
                how |= PathCalls.NO_FOLLOW;
            } else if (option instanceof StandardOpenOption) {
                switch ((StandardOpenOption) option) {
                    case APPEND: how |= PathCalls.APPEND; break;
                    case TRUNCATE_EXISTING: how |= PathCalls.TRUNCATE; break;
                    case CREATE: how |= PathCalls.CREATE; break;
                    case CREATE_NEW: how |= PathCalls.CREATE_NEW; break;
                    case SYNC: how |= PathCalls.SYNC; break;
                    case DSYNC: how |= PathCalls.DSYNC; break;
                    default: break;
                }
            } else {
                throw new UnsupportedOperationException(option + " not supported");
            }
        }
        if ((how & PathCalls.APPEND) != 0 && (how & PathCalls.TRUNCATE) != 0) throw new IllegalArgumentException("APPEND + TRUNCATE_EXISTING not allowed");
        return how;
    }

    private static int opened(UnixPath path, int how, int mode, OpenOption... options) throws IOException {
        boolean deletes = Arrays.asList(options).contains(StandardOpenOption.DELETE_ON_CLOSE);
        if (deletes) how |= PathCalls.NO_FOLLOW;
        // A file that is new is no link, also where it is only read.
        if (Arrays.asList(options).contains(StandardOpenOption.CREATE_NEW)) how &= ~PathCalls.NO_FOLLOW;
        int file = open(path, how, mode);
        // Its name goes at once, as in Java.
        if (deletes) PathCalls.change(path.path, PathCalls.REMOVE, 0);
        return file;
    }

    public static SeekableByteChannel newByteChannel(Path path, Set<? extends OpenOption> options, FileAttribute<?>... attrs) throws IOException {
        UnixPath its = UnixPath.own(path);
        int mode = modeOf(0666, attrs);
        OpenOption[] all = options.toArray(new OpenOption[0]);
        boolean appends = options.contains(StandardOpenOption.APPEND);
        boolean writes = appends || options.contains(StandardOpenOption.WRITE);
        boolean reads = !writes || options.contains(StandardOpenOption.READ);
        if (reads && appends) throw new IllegalArgumentException("READ + APPEND not allowed");
        int how = how(writes, all) | (reads ? PathCalls.READ : 0);
        // These need a file that is written.
        if (!writes) how &= ~(PathCalls.TRUNCATE | PathCalls.CREATE | PathCalls.CREATE_NEW);
        return FileChannelImpl.open(new OpenFile(opened(its, how, mode, all)), reads, writes, appends);
    }

    public static SeekableByteChannel newByteChannel(Path path, OpenOption... options) throws IOException {
        Set<OpenOption> set = new HashSet<>(options.length);
        Collections.addAll(set, options);
        return newByteChannel(path, set);
    }

    public static InputStream newInputStream(Path path, OpenOption... options) throws IOException {
        UnixPath its = UnixPath.own(path);
        for (OpenOption option : options) {
            if (option == StandardOpenOption.APPEND || option == StandardOpenOption.WRITE) throw new UnsupportedOperationException("'" + option + "' not allowed");
        }
        // These need a file that is written.
        int how = how(false, options) & ~(PathCalls.TRUNCATE | PathCalls.CREATE | PathCalls.CREATE_NEW);
        return new PathStreams.In(opened(its, how, 0666, options));
    }

    public static OutputStream newOutputStream(Path path, OpenOption... options) throws IOException {
        UnixPath its = UnixPath.own(path);
        if (options.length == 0) return new PathStreams.Out(open(its, PathCalls.WRITE | PathCalls.CREATE | PathCalls.TRUNCATE, 0666));
        for (OpenOption option : options) {
            if (option == StandardOpenOption.READ) throw new IllegalArgumentException("READ not allowed");
        }
        return new PathStreams.Out(opened(its, how(true, options), 0666, options));
    }

    public static DirectoryStream<Path> newDirectoryStream(Path dir) throws IOException {
        return new Names(UnixPath.own(dir), null);
    }

    public static DirectoryStream<Path> newDirectoryStream(Path dir, String glob) throws IOException {
        if (glob.equals("*")) return newDirectoryStream(dir);
        PathMatcher matcher = dir.getFileSystem().getPathMatcher("glob:" + glob);
        return newDirectoryStream(dir, (DirectoryStream.Filter<Path>) entry -> matcher.matches(entry.getFileName()));
    }

    public static DirectoryStream<Path> newDirectoryStream(Path dir, DirectoryStream.Filter<? super Path> filter) throws IOException {
        UnixPath its = UnixPath.own(dir);
        if (filter == null) throw new NullPointerException();
        return new Names(its, filter);
    }

    private static int modeOf(int usual, FileAttribute<?>... attrs) {
        int mode = usual;
        for (FileAttribute<?> attr : attrs) {
            if (!attr.name().equals("posix:permissions") && !attr.name().equals("unix:permissions")) {
                throw new UnsupportedOperationException("'" + attr.name() + "' not supported as initial attribute");
            }
            @SuppressWarnings("unchecked")
            Set<PosixFilePermission> permissions = (Set<PosixFilePermission>) attr.value();
            mode = FileState.modeOf(permissions);
        }
        return mode;
    }

    public static Path createFile(Path path, FileAttribute<?>... attrs) throws IOException {
        PathCalls.close(open(UnixPath.own(path), PathCalls.WRITE | PathCalls.CREATE_NEW, modeOf(0666, attrs)));
        return path;
    }

    public static Path createDirectory(Path dir, FileAttribute<?>... attrs) throws IOException {
        UnixPath its = UnixPath.own(dir);
        PathCalls.done(PathCalls.change(its.path, PathCalls.MAKE, modeOf(0777, attrs)), dir);
        return dir;
    }

    private static void directoryIsThere(Path dir, FileAttribute<?>... attrs) throws IOException {
        try {
            createDirectory(dir, attrs);
        } catch (FileAlreadyExistsException e) {
            if (!isDirectory(dir)) throw e;
        }
    }

    public static Path createDirectories(Path dir, FileAttribute<?>... attrs) throws IOException {
        try {
            directoryIsThere(dir, attrs);
            return dir;
        } catch (FileAlreadyExistsException e) {
            throw e;
        } catch (IOException e) {
            // Perhaps those above it are missing too.
        }
        Path whole = dir.toAbsolutePath(), there = whole.getParent();
        while (true) {
            int result = PathCalls.access(((UnixPath) there).path, 0);
            if (result == 0) break;
            if (result != -PathCalls.NO_SUCH_FILE) throw PathCalls.exception(result, there);
            there = there.getParent();
        }
        for (Path name : there.relativize(whole)) {
            there = there.resolve(name);
            directoryIsThere(there, attrs);
        }
        return whole;
    }

    private static Path temporary(Path dir, String prefix, String suffix, boolean directory, FileAttribute<?>... attrs) throws IOException {
        String start = prefix == null ? "" : prefix, end = suffix != null ? suffix : directory ? "" : ".tmp";
        UnixPath in = dir == null ? UnixPath.of(System.getProperty("java.io.tmpdir")) : UnixPath.own(dir);
        int mode = modeOf(directory ? 0700 : 0600, attrs);
        Random random = new Random();
        while (true) {
            UnixPath name = UnixPath.of(start + Long.toUnsignedString(random.nextLong()) + end);
            if (name.getParent() != null) throw new IllegalArgumentException("Invalid prefix or suffix");
            UnixPath path = in.resolve(name);
            int result = directory ? PathCalls.change(path.path, PathCalls.MAKE, mode)
                : PathCalls.open(path.path, PathCalls.WRITE | PathCalls.CREATE_NEW, mode);
            if (result == -PathCalls.EXISTS) continue;
            PathCalls.done(result, path);
            if (!directory) PathCalls.close(result);
            return path;
        }
    }

    public static Path createTempFile(Path dir, String prefix, String suffix, FileAttribute<?>... attrs) throws IOException {
        return temporary(Objects.requireNonNull(dir), prefix, suffix, false, attrs);
    }

    public static Path createTempFile(String prefix, String suffix, FileAttribute<?>... attrs) throws IOException {
        return temporary(null, prefix, suffix, false, attrs);
    }

    public static Path createTempDirectory(Path dir, String prefix, FileAttribute<?>... attrs) throws IOException {
        return temporary(Objects.requireNonNull(dir), prefix, null, true, attrs);
    }

    public static Path createTempDirectory(String prefix, FileAttribute<?>... attrs) throws IOException {
        return temporary(null, prefix, null, true, attrs);
    }

    public static Path createSymbolicLink(Path link, Path target, FileAttribute<?>... attrs) throws IOException {
        UnixPath from = UnixPath.own(link), to = UnixPath.its(target);
        if (attrs.length > 0) {
            modeOf(0, attrs);
            throw new UnsupportedOperationException("Initial file attributesnot supported when creating symbolic link");
        }
        PathCalls.done(PathCalls.both(to.path, from.path, PathCalls.SYMBOLIC_LINK), link);
        return link;
    }

    public static Path createLink(Path link, Path existing) throws IOException {
        UnixPath from = UnixPath.own(link), to = UnixPath.its(existing);
        int result = PathCalls.both(to.path, from.path, PathCalls.LINK);
        if (result < 0) throw PathCalls.exception(result, link, existing);
        return link;
    }

    private static boolean deleted(UnixPath path) throws IOException {
        FileState state = FileState.of(path, false);
        int result = PathCalls.change(path.path, state.isDirectory() ? PathCalls.REMOVE_DIRECTORY : PathCalls.REMOVE, 0);
        if (state.isDirectory() && (result == -PathCalls.EXISTS || result == -PathCalls.NOT_EMPTY)) {
            throw new DirectoryNotEmptyException(path.toString());
        }
        PathCalls.done(result, path);
        return true;
    }

    public static void delete(Path path) throws IOException {
        deleted(UnixPath.own(path));
    }

    public static boolean deleteIfExists(Path path) throws IOException {
        try {
            return deleted(UnixPath.own(path));
        } catch (NoSuchFileException e) {
            return false;
        }
    }

    public static Path copy(Path source, Path target, CopyOption... options) throws IOException {
        UnixPath from = UnixPath.own(source), to = UnixPath.own(target);
        boolean replaces = false, attributes = false, follows = true;
        for (CopyOption option : options) {
            if (option == StandardCopyOption.REPLACE_EXISTING) replaces = true;
            else if (option == LinkOption.NOFOLLOW_LINKS) follows = false;
            else if (option == StandardCopyOption.COPY_ATTRIBUTES) attributes = true;
            else if (option == null) throw new NullPointerException();
            else throw new UnsupportedOperationException("Unsupported copy option");
        }
        FileState state = FileState.of(from, follows);
        if (makesRoom(state, to, replaces)) copied(from, state, to, attributes);
        return target;
    }

    /** False if both are the same file. */
    private static boolean makesRoom(FileState source, UnixPath target, boolean replaces) throws IOException {
        FileState old = FileState.orNull(target, false);
        if (old == null) return true;
        if (old.isSame(source)) return false;
        if (!replaces) throw new FileAlreadyExistsException(target.toString());
        deleted(target);
        return true;
    }

    private static void copied(UnixPath from, FileState state, UnixPath to, boolean attributes) throws IOException {
        if (state.isSymbolicLink()) {
            int[] error = new int[1];
            String target = PathCalls.target(from.path, error);
            if (target == null) throw PathCalls.exception(error[0], from);
            PathCalls.done(PathCalls.both(target, to.path, PathCalls.SYMBOLIC_LINK), to);
            return;
        }
        if (state.isDirectory()) {
            PathCalls.done(PathCalls.change(to.path, PathCalls.MAKE, state.mode()), to);
        } else {
            try (InputStream in = new PathStreams.In(open(from, PathCalls.READ, 0));
                OutputStream out = new PathStreams.Out(open(to, PathCalls.WRITE | PathCalls.CREATE_NEW, state.mode()))) {
                in.transferTo(out);
            } catch (FileSystemException e) {
                throw e;
            } catch (IOException e) {
                PathCalls.change(to.path, PathCalls.REMOVE, 0);
                throw new FileSystemException(from.toString(), to.toString(), e.getMessage());
            }
        }
        if (attributes) {
            long[] times = state.times();
            // As in Java, whole microseconds.
            times[1] -= times[1] % 1000;
            times[3] -= times[3] % 1000;
            PathCalls.times(to.path, true, times);
            PathCalls.change(to.path, PathCalls.SET_MODE, state.mode());
        }
    }

    public static Path move(Path source, Path target, CopyOption... options) throws IOException {
        UnixPath from = UnixPath.own(source), to = UnixPath.own(target);
        boolean replaces = false, atomic = false;
        for (CopyOption option : options) {
            if (option == StandardCopyOption.REPLACE_EXISTING) replaces = true;
            else if (option == StandardCopyOption.ATOMIC_MOVE) atomic = true;
            else if (option == null) throw new NullPointerException();
            else if (option != LinkOption.NOFOLLOW_LINKS) throw new UnsupportedOperationException("Unsupported copy option");
        }
        FileState state = null;
        if (!atomic) {
            state = FileState.of(from, false);
            if (!makesRoom(state, to, replaces)) return target;
        }
        int result = PathCalls.both(from.path, to.path, PathCalls.RENAME);
        if (result == 0) return target;
        if (result != -PathCalls.OTHER_DEVICE) throw PathCalls.exception(result, from, to);
        if (atomic) throw new AtomicMoveNotSupportedException(source.toString(), target.toString(), PathCalls.problem(-result));
        if (state.isDirectory() && new Names(from, null).more() != null) throw new DirectoryNotEmptyException(source.toString());
        copied(from, state, to, true);
        deleted(from);
        return target;
    }

    public static Path readSymbolicLink(Path link) throws IOException {
        int[] error = new int[1];
        String target = PathCalls.target(UnixPath.own(link).path, error);
        if (target == null) {
            if (error[0] == -PathCalls.INVALID) throw new NotLinkException(link.toString());
            throw PathCalls.exception(error[0], link);
        }
        return UnixPath.of(target);
    }

    public static boolean isSameFile(Path path, Path path2) throws IOException {
        UnixPath one = UnixPath.own(path);
        if (one.equals(path2)) return true;
        if (path2 == null) throw new NullPointerException();
        if (!(path2 instanceof UnixPath)) return false;
        FileState state = FileState.of(one, true);
        return state.isSame(FileState.of((UnixPath) path2, true));
    }

    public static long mismatch(Path path, Path path2) throws IOException {
        if (isSameFile(path, path2)) return -1;
        byte[] a = new byte[BUFFER], b = new byte[BUFFER];
        try (InputStream one = newInputStream(path); InputStream two = newInputStream(path2)) {
            for (long all = 0;; all += BUFFER) {
                int size = one.readNBytes(a, 0, BUFFER), other = two.readNBytes(b, 0, BUFFER);
                int at = Arrays.mismatch(a, 0, size, b, 0, other);
                if (at >= 0) return all + at;
                if (size < BUFFER) return -1;
            }
        }
    }

    public static boolean isHidden(Path path) throws IOException {
        Path name = UnixPath.own(path).getFileName();
        return name != null && ((UnixPath) name).path.startsWith(".");
    }

    @SuppressWarnings("unchecked")
    public static <A extends BasicFileAttributes> A readAttributes(Path path, Class<A> type, LinkOption... options) throws IOException {
        UnixPath its = UnixPath.own(path);
        if (type == null) throw new NullPointerException();
        if (type != (Object) BasicFileAttributes.class && type != (Object) PosixFileAttributes.class) throw new UnsupportedOperationException();
        return (A) FileState.of(its, FileState.follows(options));
    }

    public static Map<String, Object> readAttributes(Path path, String attributes, LinkOption... options) throws IOException {
        return FileView.read(UnixPath.own(path), attributes, options);
    }

    public static Object getAttribute(Path path, String attribute, LinkOption... options) throws IOException {
        if (attribute.indexOf('*') >= 0 || attribute.indexOf(',') >= 0) throw new IllegalArgumentException(attribute);
        return readAttributes(path, attribute, options).get(attribute.substring(attribute.indexOf(':') + 1));
    }

    public static Path setAttribute(Path path, String attribute, Object value, LinkOption... options) throws IOException {
        FileView.write(UnixPath.own(path), attribute, value, options);
        return path;
    }

    @SuppressWarnings("unchecked")
    public static <V extends FileAttributeView> V getFileAttributeView(Path path, Class<V> type, LinkOption... options) {
        FileView view = new FileView(UnixPath.own(path), FileState.follows(options));
        if (type == null) throw new NullPointerException();
        Object found = null;
        if (type == (Object) BasicFileAttributeView.class) found = new FileView.Basic(view);
        else if (type == (Object) PosixFileAttributeView.class) found = view;
        else if (type == (Object) FileOwnerAttributeView.class) found = new FileView.Owner(view);
        else if (type == (Object) UserDefinedFileAttributeView.class) found = new UserView(UnixPath.own(path), FileState.follows(options));
        return (V) found;
    }

    public static UserPrincipal getOwner(Path path, LinkOption... options) throws IOException {
        return state(path, options).owner();
    }

    public static Path setOwner(Path path, UserPrincipal owner) throws IOException {
        new FileView(UnixPath.own(path), true).setOwner(owner);
        return path;
    }

    public static FileStore getFileStore(Path path) throws IOException {
        return SystemStore.of(UnixPath.own(path));
    }

    /** As in Java, macOS says it first, for what is after the first dot of the name. */
    public static String probeContentType(Path path) throws IOException {
        Path file = Objects.requireNonNull(path, "'file' is null").getFileName();
        if (file == null) return null;
        String name = file.toString();
        if (new File(System.getProperty("user.home"), ".mime.types").exists()) Handlers.stop("Files.probeContentType with a file .mime.types in the directory of the user");
        int dot = name.indexOf('.');
        String found = dot < 0 || dot == name.length() - 1 ? null : PathCalls.contentType(name.substring(dot + 1));
        return found != null ? found : URLConnection.guessContentTypeFromName(name);
    }

    private static FileState state(Path path, LinkOption... options) throws IOException {
        return FileState.of(UnixPath.own(path), FileState.follows(options));
    }

    private static FileState orNull(Path path, LinkOption... options) {
        return FileState.orNull(UnixPath.own(path), FileState.follows(options));
    }

    public static Set<PosixFilePermission> getPosixFilePermissions(Path path, LinkOption... options) throws IOException {
        return state(path, options).permissions();
    }

    public static Path setPosixFilePermissions(Path path, Set<PosixFilePermission> perms) throws IOException {
        UnixPath its = UnixPath.own(path);
        PathCalls.done(PathCalls.change(its.path, PathCalls.SET_MODE, FileState.modeOf(perms)), path);
        return path;
    }

    public static boolean isSymbolicLink(Path path) {
        FileState state = orNull(path, LinkOption.NOFOLLOW_LINKS);
        return state != null && state.isSymbolicLink();
    }

    public static boolean isDirectory(Path path, LinkOption... options) {
        FileState state = orNull(path, options);
        return state != null && state.isDirectory();
    }

    public static boolean isRegularFile(Path path, LinkOption... options) {
        FileState state = orNull(path, options);
        return state != null && state.isRegularFile();
    }

    public static FileTime getLastModifiedTime(Path path, LinkOption... options) throws IOException {
        return state(path, options).lastModifiedTime();
    }

    public static Path setLastModifiedTime(Path path, FileTime time) throws IOException {
        UnixPath its = UnixPath.own(path);
        Objects.requireNonNull(time);
        long[] times = FileState.of(its, true).times();
        FileView.put(time, times, 2);
        PathCalls.done(PathCalls.times(its.path, true, times), path);
        return path;
    }

    public static long size(Path path) throws IOException {
        return state(path).size();
    }

    public static boolean exists(Path path, LinkOption... options) {
        UnixPath its = UnixPath.own(path);
        return FileState.follows(options) ? PathCalls.access(its.path, 0) == 0 : FileState.orNull(its, false) != null;
    }

    public static boolean notExists(Path path, LinkOption... options) {
        UnixPath its = UnixPath.own(path);
        int result = FileState.follows(options) ? PathCalls.access(its.path, 0) : PathCalls.state(its.path, false, new long[PathCalls.STATE]);
        return result == -PathCalls.NO_SUCH_FILE;
    }

    public static boolean isReadable(Path path) {
        return PathCalls.access(UnixPath.own(path).path, 4) == 0;
    }

    public static boolean isWritable(Path path) {
        return PathCalls.access(UnixPath.own(path).path, 2) == 0;
    }

    public static boolean isExecutable(Path path) {
        return PathCalls.access(UnixPath.own(path).path, 1) == 0;
    }

    public static Path walkFileTree(Path start, Set<FileVisitOption> options, int maxDepth, FileVisitor<? super Path> visitor) throws IOException {
        Walk walk = new Walk(options, maxDepth);
        walk.visit(UnixPath.own(start));
        do {
            FileVisitResult result;
            if (walk.kind == Walk.END) {
                result = visitor.postVisitDirectory(walk.path, walk.problem);
            } else if (walk.problem != null) {
                result = visitor.visitFileFailed(walk.path, walk.problem);
            } else if (walk.kind == Walk.FILE) {
                result = visitor.visitFile(walk.path, walk.state);
            } else {
                result = visitor.preVisitDirectory(walk.path, walk.state);
                if (result == FileVisitResult.SKIP_SUBTREE || result == FileVisitResult.SKIP_SIBLINGS) walk.leave();
            }
            if (Objects.requireNonNull(result) == FileVisitResult.TERMINATE) break;
            if (result == FileVisitResult.SKIP_SIBLINGS && walk.kind != Walk.END) walk.skipRest();
        } while (walk.step());
        return start;
    }

    public static Path walkFileTree(Path start, FileVisitor<? super Path> visitor) throws IOException {
        return walkFileTree(start, Set.of(), Integer.MAX_VALUE, visitor);
    }

    private static Stream<Path> stream(Iterator<Path> all, Runnable close) {
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(all, Spliterator.DISTINCT), false).onClose(close);
    }

    public static Stream<Path> list(Path dir) throws IOException {
        Names names = new Names(UnixPath.own(dir), null);
        return stream(names.iterator(), names::close);
    }

    private static Stream<Path> walked(Path start, int maxDepth, BiPredicate<Path, BasicFileAttributes> matcher, FileVisitOption... options) throws IOException {
        Walk walk = new Walk(Arrays.asList(options), maxDepth);
        walk.visit(UnixPath.own(start));
        if (walk.problem != null) throw walk.problem;
        return stream(new WalkIterator(walk, matcher), walk::close);
    }

    public static Stream<Path> walk(Path start, int maxDepth, FileVisitOption... options) throws IOException {
        return walked(start, maxDepth, (path, state) -> true, options);
    }

    public static Stream<Path> walk(Path start, FileVisitOption... options) throws IOException {
        return walk(start, Integer.MAX_VALUE, options);
    }

    public static Stream<Path> find(Path start, int maxDepth, BiPredicate<Path, BasicFileAttributes> matcher, FileVisitOption... options) throws IOException {
        return walked(start, maxDepth, matcher, options);
    }

    public static BufferedReader newBufferedReader(Path path, Charset cs) throws IOException {
        java.nio.charset.CharsetDecoder decoder = cs.newDecoder();
        return new BufferedReader(new InputStreamReader(newInputStream(path), decoder));
    }

    public static BufferedReader newBufferedReader(Path path) throws IOException {
        return newBufferedReader(path, StandardCharsets.UTF_8);
    }

    public static BufferedWriter newBufferedWriter(Path path, Charset cs, OpenOption... options) throws IOException {
        CharsetEncoder encoder = cs.newEncoder();
        return new BufferedWriter(new OutputStreamWriter(newOutputStream(path, options), encoder));
    }

    public static BufferedWriter newBufferedWriter(Path path, OpenOption... options) throws IOException {
        return newBufferedWriter(path, StandardCharsets.UTF_8, options);
    }

    public static long copy(InputStream in, Path target, CopyOption... options) throws IOException {
        Objects.requireNonNull(in);
        boolean replaces = false;
        for (CopyOption option : options) {
            if (option == null) throw new NullPointerException("options contains 'null'");
            if (option != StandardCopyOption.REPLACE_EXISTING) throw new UnsupportedOperationException(option + " not supported");
            replaces = true;
        }
        if (replaces) deleteIfExists(target);
        try (OutputStream out = newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            return in.transferTo(out);
        }
    }

    public static long copy(Path source, OutputStream out) throws IOException {
        Objects.requireNonNull(out);
        try (InputStream in = newInputStream(source)) {
            return in.transferTo(out);
        }
    }

    public static byte[] readAllBytes(Path path) throws IOException {
        try (InputStream in = newInputStream(path)) {
            // One more shows the end.
            byte[] bytes = new byte[(int) Math.min(Integer.MAX_VALUE - 16, in.available() + 1L)];
            int size = in.readNBytes(bytes, 0, bytes.length);
            if (size < bytes.length) return Arrays.copyOf(bytes, size);
            byte[] rest = in.readAllBytes();
            byte[] all = Arrays.copyOf(bytes, Math.addExact(size, rest.length));
            System.arraycopy(rest, 0, all, size, rest.length);
            return all;
        }
    }

    public static String readString(Path path) throws IOException {
        return readString(path, StandardCharsets.UTF_8);
    }

    public static String readString(Path path, Charset cs) throws IOException {
        Objects.requireNonNull(path);
        Objects.requireNonNull(cs);
        byte[] bytes = readAllBytes(path);
        String text = new String(bytes, cs);
        // It stands for bytes that are no text, or for itself.
        if (text.indexOf('\uFFFD') < 0) return text;
        if (cs.name().equals("UTF-8")) {
            int size = malformed(bytes);
            if (size != 0) throw new MalformedInputException(size);
            return text;
        }
        try (InputStreamReader reader = new InputStreamReader(new ByteArrayInputStream(bytes), cs.newDecoder())) {
            while (reader.read() >= 0) {}
        }
        return text;
    }

    private static boolean isNext(byte b) {
        return (b & 0xC0) == 0x80;
    }

    /**
     * How long Java calls the first part of the bytes that is not UTF-8, or 0 if there is none. Its decoder says less of
     * a character that has all its bytes.
     */
    private static int malformed(byte[] bytes) {
        for (int at = 0; at < bytes.length;) {
            int first = bytes[at] & 0xFF, left = bytes.length - at;
            byte second = left > 1 ? bytes[at + 1] : 0;
            if (first < 0x80) {
                at++;
            } else if (first >= 0xE0 && first < 0xF0) {
                boolean good = isNext(second) && (first != 0xE0 || second >= (byte) 0xA0);
                if (left < 3) return left == 2 && !good ? 2 : 1;
                if (!good || !isNext(bytes[at + 2]) || first == 0xED && second >= (byte) 0xA0) return 3;
                at += 3;
            } else if (first >= 0xF0 && first < 0xF8) {
                if (left < 4) return 1;
                int character = first << 18 & 0x1FFFFF | (second & 0x3F) << 12;
                if (!isNext(second) || !isNext(bytes[at + 2]) || !isNext(bytes[at + 3]) || character < 0x10000 || character > 0x10FFFF) return 4;
                at += 4;
            } else {
                if (first < 0xC2 || first >= 0xF8 || !isNext(second)) return 1;
                at += 2;
            }
        }
        return 0;
    }

    public static List<String> readAllLines(Path path, Charset cs) throws IOException {
        try (BufferedReader reader = newBufferedReader(path, cs)) {
            List<String> lines = new ArrayList<>();
            for (String line; (line = reader.readLine()) != null;) lines.add(line);
            return lines;
        }
    }

    public static List<String> readAllLines(Path path) throws IOException {
        return readAllLines(path, StandardCharsets.UTF_8);
    }

    public static Path write(Path path, byte[] bytes, OpenOption... options) throws IOException {
        Objects.requireNonNull(bytes);
        try (OutputStream out = newOutputStream(path, options)) {
            for (int at = 0; at < bytes.length; at += BUFFER) out.write(bytes, at, Math.min(BUFFER, bytes.length - at));
        }
        return path;
    }

    public static Path write(Path path, Iterable<? extends CharSequence> lines, Charset cs, OpenOption... options) throws IOException {
        Objects.requireNonNull(lines);
        CharsetEncoder encoder = cs.newEncoder();
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(newOutputStream(path, options), encoder))) {
            for (CharSequence line : lines) {
                writer.append(line);
                writer.newLine();
            }
        }
        return path;
    }

    public static Path write(Path path, Iterable<? extends CharSequence> lines, OpenOption... options) throws IOException {
        return write(path, lines, StandardCharsets.UTF_8, options);
    }

    public static Path writeString(Path path, CharSequence csq, OpenOption... options) throws IOException {
        return writeString(path, csq, StandardCharsets.UTF_8, options);
    }

    public static Path writeString(Path path, CharSequence csq, Charset cs, OpenOption... options) throws IOException {
        Objects.requireNonNull(path);
        Objects.requireNonNull(csq);
        Objects.requireNonNull(cs);
        String text = String.valueOf(csq);
        if (!cs.newEncoder().canEncode(text)) throw notText(text, cs);
        return write(path, text.getBytes(cs), options);
    }

    private static CharacterCodingException notText(String text, Charset cs) throws IOException {
        // Java encodes for these two without an encoder, one half of a pair at a time.
        if (cs.name().equals("UTF-8") || cs.name().equals("ISO-8859-1")) return new UnmappableCharacterException(1);
        try (OutputStreamWriter writer = new OutputStreamWriter(new java.io.ByteArrayOutputStream(), cs.newEncoder())) {
            writer.write(text);
        } catch (CharacterCodingException e) {
            return e;
        }
        return new CharacterCodingException();
    }

    public static Stream<String> lines(Path path, Charset cs) throws IOException {
        java.nio.charset.CharsetDecoder decoder = cs.newDecoder();
        InputStream in = newInputStream(path);
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, decoder));
        return reader.lines().onClose(() -> {
            try {
                in.close();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    public static Stream<String> lines(Path path) throws IOException {
        return lines(path, StandardCharsets.UTF_8);
    }
}
