package java.io;

import java.nio.charset.Charset;
import java.util.Arrays;

/** The terminal, for a program that reads from one and writes to one. */
public final class Console implements Flushable {
    private static Console only;

    private final Output out = new Output();
    private final Input in = new Input();

    Console() {}

    static synchronized Console get() {
        if (only == null && exists()) only = new Console();
        return only;
    }

    private static native boolean exists();

    /** Gives 1 if the terminal showed before what is typed, 0 if it did not, or an error below 0. */
    private static native int echo(boolean on);

    public PrintWriter writer() {
        return out;
    }

    public Reader reader() {
        return in;
    }

    public Console format(String fmt, Object... args) {
        out.format(fmt, args).flush();
        return this;
    }

    public Console printf(String format, Object... args) {
        return format(format, args);
    }

    public String readLine(String fmt, Object... args) {
        synchronized (out.lock()) {
            synchronized (in.lock()) {
                if (!fmt.isEmpty()) format(fmt, args);
                char[] line = in.line(false);
                return line == null ? null : new String(line);
            }
        }
    }

    public String readLine() {
        return readLine("");
    }

    public char[] readPassword(String fmt, Object... args) {
        synchronized (out.lock()) {
            synchronized (in.lock()) {
                char[] line;
                int shown = silence(false);
                try {
                    if (!fmt.isEmpty()) format(fmt, args);
                    line = in.line(true);
                } finally {
                    if (shown == 1) silence(true);
                }
                out.println();
                return line;
            }
        }
    }

    public char[] readPassword() {
        return readPassword("");
    }

    private static int silence(boolean on) {
        int shown = echo(on);
        if (shown < 0) throw new IOError(new IOException("the terminal refuses it"));
        return shown;
    }

    public void flush() {
        out.flush();
    }

    public Charset charset() {
        return Charset.defaultCharset();
    }

    /** Nobody can close it. */
    private static final class Output extends PrintWriter {
        Output() {
            super(new OutputStreamWriter(new FileOutputStream(FileDescriptor.out)), true);
        }

        Object lock() {
            return lock;
        }

        @Override
        public void close() {}
    }

    /** Nobody can close it, and it gives no more than one line at a time. */
    private static final class Input extends Reader {
        private final InputStreamReader in = new InputStreamReader(new FileInputStream(FileDescriptor.in));
        private char[] buffer = new char[1024];
        private int at;
        private int end;
        private boolean skipsNewline;

        Object lock() {
            return lock;
        }

        /** Whether there are more characters. What was there before is overwritten. */
        private boolean fill() throws IOException {
            if (at < end) return true;
            Arrays.fill(buffer, 0, end, ' ');
            at = 0;
            end = Math.max(in.read(buffer, 0, buffer.length), 0);
            return end > 0;
        }

        /** The next line, or null. A secret stays nowhere else. */
        char[] line(boolean isSecret) {
            char[] line = new char[128];
            int length = 0;
            boolean any = false;
            try {
                while (fill()) {
                    char c = buffer[at++];
                    if (skipsNewline && c == '\n') {
                        skipsNewline = false;
                        continue;
                    }
                    any = true;
                    skipsNewline = c == '\r';
                    if (c == '\n' || c == '\r') break;
                    if (length == line.length) {
                        char[] more = Arrays.copyOf(line, length * 2);
                        Arrays.fill(line, ' ');
                        line = more;
                    }
                    line[length++] = c;
                }
            } catch (IOException e) {
                throw new IOError(e);
            }
            char[] all = any ? Arrays.copyOf(line, length) : null;
            if (isSecret) {
                Arrays.fill(line, ' ');
                Arrays.fill(buffer, 0, at, ' ');
            }
            return all;
        }

        @Override
        public int read(char[] cbuf, int off, int len) throws IOException {
            if (off < 0 || off > cbuf.length || len < 0 || off + len < 0 || off + len > cbuf.length) throw new IndexOutOfBoundsException();
            synchronized (lock) {
                if (!fill()) return -1;
                int count = 0;
                while (count < len && at < end) {
                    char c = buffer[at++];
                    cbuf[off + count++] = c;
                    if (c == '\n') break;
                }
                return count;
            }
        }

        @Override
        public boolean ready() throws IOException {
            synchronized (lock) {
                return in.ready();
            }
        }

        @Override
        public void close() {}
    }
}
