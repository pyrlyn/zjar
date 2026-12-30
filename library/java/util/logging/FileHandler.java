package java.util.logging;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;

public class FileHandler extends StreamHandler {
    private static final int LOCKS = 100;
    /** The files that say to others which names this program uses. */
    private static final Set<String> locks = new HashSet<>();

    private Counter counter;
    private final boolean append;
    private final long limit;
    private final int count;
    private final String pattern;
    private String lockName;
    private FileChannel lock;
    private File[] files;

    /** Knows how long the file is. */
    private static final class Counter extends OutputStream {
        private final OutputStream out;
        private long written;

        Counter(OutputStream out, long written) {
            this.out = out;
            this.written = written;
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
            written++;
        }

        @Override
        public void write(byte[] buff, int off, int len) throws IOException {
            out.write(buff, off, len);
            written += len;
        }

        @Override
        public void flush() throws IOException {
            out.flush();
        }

        @Override
        public void close() throws IOException {
            out.close();
        }
    }

    /** Keeps what goes wrong while the files are opened. */
    private static final class First extends ErrorManager {
        private Exception last;

        @Override
        public void error(String msg, Exception ex, int code) {
            last = ex;
        }
    }

    public FileHandler() throws IOException, SecurityException {
        this(null, null, null, null);
    }

    public FileHandler(String pattern) throws IOException, SecurityException {
        this(null, checked(pattern, 0, 1), 0L, 1);
    }

    public FileHandler(String pattern, boolean append) throws IOException, SecurityException {
        this(append, checked(pattern, 0, 1), 0L, 1);
    }

    public FileHandler(String pattern, int limit, int count) throws IOException, SecurityException {
        this(null, checked(pattern, limit, count), Long.valueOf(limit), count);
    }

    public FileHandler(String pattern, int limit, int count, boolean append) throws IOException, SecurityException {
        this(append, checked(pattern, limit, count), Long.valueOf(limit), count);
    }

    public FileHandler(String pattern, long limit, int count, boolean append) throws IOException {
        this(append, checked(pattern, limit, count), Long.valueOf(limit), count);
    }

    /** What is null comes from the configuration. */
    private FileHandler(Boolean append, String pattern, Long limit, Integer count) throws IOException {
        super(Level.ALL, new XMLFormatter());
        LogManager manager = LogManager.getLogManager();
        String own = getClass().getName();
        this.pattern = pattern != null ? pattern : manager.text(own + ".pattern", "%h/java%u.log");
        this.limit = limit != null ? limit : Math.max(0, manager.number(own + ".limit", 0L));
        this.count = count != null ? count : Math.max(1, manager.number(own + ".count", 1));
        this.append = append != null ? append : manager.flag(own + ".append", false);
        int most = manager.number(own + ".maxLocks", LOCKS);
        open(most <= 0 ? LOCKS : most);
    }

    private static String checked(String pattern, long limit, int count) {
        if (pattern.length() < 1 || limit < 0 || count < 1) throw new IllegalArgumentException();
        return pattern;
    }

    private void open(int most) throws IOException {
        First errors = new First();
        setErrorManager(errors);
        int unique = 0;
        while (!lock(name(0, unique) + ".lck")) {
            unique++;
            if (unique > most) throw new IOException("Couldn't get lock for " + pattern);
        }
        files = new File[count];
        for (int i = 0; i < count; i++) files[i] = new File(name(i, unique));
        if (append) begin(files[0], true);
        else rotate();
        Exception last = errors.last;
        if (last instanceof IOException) throw (IOException) last;
        if (last != null) throw new IOException("Exception: " + last);
        setErrorManager(new ErrorManager());
    }

    /** False if another handler, here or in another program, has the file. */
    private boolean lock(String name) throws IOException {
        synchronized (locks) {
            if (locks.contains(name)) return false;
            Path path = new File(name).toPath();
            FileChannel channel = null;
            while (channel == null) {
                try {
                    channel = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException e) {
                    // Perhaps a program has left it.
                    if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return false;
                    try {
                        channel = FileChannel.open(path, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
                    } catch (NoSuchFileException gone) {
                        // Another one has just ended.
                    } catch (IOException other) {
                        return false;
                    }
                }
            }
            boolean mine;
            try {
                mine = channel.tryLock() != null;
            } catch (IOException e) {
                // The system has no locks for this place.
                mine = true;
            } catch (OverlappingFileLockException e) {
                mine = false;
            }
            if (!mine) {
                channel.close();
                return false;
            }
            lock = channel;
            lockName = name;
            locks.add(name);
            return true;
        }
    }

    /** A folder that the pattern names replaces all that is before it. */
    private String name(int generation, int unique) {
        String all = new File(pattern).getPath();
        StringBuilder name = new StringBuilder();
        boolean generations = false, numbers = false;
        for (int i = 0; i < all.length(); i++) {
            char c = all.charAt(i);
            char next = i + 1 < all.length() ? Character.toLowerCase(all.charAt(i + 1)) : 0;
            if (c != '%' || "thgu%".indexOf(next) < 0) {
                name.append(c);
                continue;
            }
            i++;
            switch (next) {
                case 't':
                    name.setLength(0);
                    name.append(System.getProperty("java.io.tmpdir", System.getProperty("user.home"))).append('/');
                    break;
                case 'h':
                    name.setLength(0);
                    name.append(System.getProperty("user.home")).append('/');
                    break;
                case 'g':
                    name.append(generation);
                    generations = true;
                    break;
                case 'u':
                    name.append(unique);
                    numbers = true;
                    break;
                default:
                    name.append('%');
            }
        }
        if (count > 1 && !generations) name.append('.').append(generation);
        if (unique > 0 && !numbers) name.append('.').append(unique);
        return new File(name.toString()).getPath();
    }

    private void begin(File file, boolean append) throws IOException {
        long length = append ? file.length() : 0;
        counter = new Counter(new BufferedOutputStream(new FileOutputStream(file.toString(), append)), length);
        setOutputStream(counter);
    }

    private synchronized void rotate() {
        Level before = getLevel();
        setLevel(Level.OFF);
        super.close();
        for (int i = count - 2; i >= 0; i--) {
            if (!files[i].exists()) continue;
            files[i + 1].delete();
            files[i].renameTo(files[i + 1]);
        }
        try {
            begin(files[0], false);
        } catch (IOException e) {
            reportError(null, e, ErrorManager.OPEN_FAILURE);
        }
        setLevel(before);
    }

    @Override
    public synchronized void publish(LogRecord record) {
        if (!isLoggable(record)) return;
        super.publish(record);
        flush();
        if (limit > 0 && counter.written >= limit) rotate();
    }

    @Override
    public synchronized void close() throws SecurityException {
        super.close();
        if (lockName == null) return;
        try {
            lock.close();
        } catch (IOException e) {
            // The file is of no use any more.
        }
        synchronized (locks) {
            locks.remove(lockName);
        }
        new File(lockName).delete();
        lockName = null;
        lock = null;
    }
}
