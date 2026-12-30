package java.lang;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ProcessBuilder.NullInputStream;
import java.lang.ProcessBuilder.NullOutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import sun.nio.ch.OpenFile;

/**
 * A process that this program started. No thread waits for its end, but everything that depends on that asks first. Until
 * then the system keeps the number, so that no other process gets it.
 */
final class ProcessImpl extends Process {
    private final Child child;
    private final long started;
    private final OutputStream stdin;
    private final InputStream stdout;
    private final InputStream stderr;
    private volatile boolean drained;
    private ProcessHandleImpl handle;

    private ProcessImpl(int pid, int in, int out, int err) {
        child = new Child(pid);
        long[] about = new long[3];
        ProcessCalls.find(pid, about);
        started = about[1];
        stdin = in < 0 ? NullOutputStream.INSTANCE : new ProcessPipeOutputStream(new ToProcess(child, in));
        stdout = streamOf(out);
        stderr = streamOf(err);
    }

    private static InputStream streamOf(int file) {
        return file < 0 ? NullInputStream.INSTANCE : new ProcessPipeInputStream(new FromProcess(file));
    }

    /** The files that only the start needs. */
    private static final class Files {
        private final int[] all = new int[6];
        private int count;

        int add(int file) {
            all[count++] = file;
            return file;
        }

        void close() {
            while (count > 0) ProcessImpl.close(all[--count]);
        }
    }

    static void close(int file) {
        if (file > 2) OpenFile.close(file);
    }

    static Process start(String[] command, String[] environment, String directory, Redirect[] redirects, boolean merged) throws IOException {
        Files theirs = new Files(), ours = new Files();
        int[] numbers = new int[3], ends = {-1, -1, -1};
        int pid = -1;
        try {
            for (int i = 0; i < 3; i++) {
                Redirect redirect = redirects[i];
                if (redirect instanceof Redirect.Between) numbers[i] = ((Redirect.Between) redirect).file;
                else if (redirect.type() == Redirect.Type.INHERIT) numbers[i] = i;
                else if (redirect.type() != Redirect.Type.PIPE) numbers[i] = theirs.add(opened(redirect));
                else {
                    int[] pipe = new int[2];
                    ProcessCalls.done(ProcessCalls.pipe(pipe));
                    numbers[i] = theirs.add(pipe[i == 0 ? 0 : 1]);
                    ends[i] = ours.add(pipe[i == 0 ? 1 : 0]);
                }
            }
            pid = ProcessCalls.done(ProcessCalls.start(command, environment, directory, numbers[0], numbers[1], merged ? -1 : numbers[2]));
        } finally {
            theirs.close();
            if (pid < 0) ours.close();
        }
        return new ProcessImpl(pid, ends[0], ends[1], ends[2]);
    }

    /** As a stream does, which would not say its number. */
    private static int opened(Redirect redirect) throws IOException {
        String path = redirect.file().getPath();
        int how = redirect.type() == Redirect.Type.READ ? 0 : redirect.type() == Redirect.Type.WRITE ? 1 : 2;
        if (path.indexOf('\0') >= 0) throw new FileNotFoundException("Invalid file path");
        int file = ProcessCalls.open(path, how);
        if (file < 0) throw new FileNotFoundException(path + " (" + ProcessCalls.problem(-file) + ")");
        return file;
    }

    /** What the streams need of the process. They cannot have the process itself, which has them. */
    private static final class Child {
        final int pid;
        private boolean ended;
        int exitValue;

        Child(int pid) {
            this.pid = pid;
        }

        synchronized boolean hasEnded() {
            if (ended) return true;
            int result = ProcessCalls.result(pid);
            if (result < 0) return false;
            exitValue = result;
            ended = true;
            return true;
        }
    }

    /** Then only what it wrote before can still be read. */
    private boolean hasEnded() {
        if (drained) return true;
        if (!child.hasEnded()) return false;
        if (stdin instanceof ProcessPipeOutputStream) ((ProcessPipeOutputStream) stdin).to.ended();
        if (stdout instanceof ProcessPipeInputStream) ((ProcessPipeInputStream) stdout).from.ended();
        if (stderr instanceof ProcessPipeInputStream) ((ProcessPipeInputStream) stderr).from.ended();
        drained = true;
        return true;
    }

    public OutputStream getOutputStream() {
        return stdin;
    }

    public InputStream getInputStream() {
        return stdout;
    }

    public InputStream getErrorStream() {
        return stderr;
    }

    public int waitFor() throws InterruptedException {
        while (!hasEnded()) {
            if (Thread.interrupted()) throw new InterruptedException();
            ProcessCalls.await(child.pid, -1);
        }
        return child.exitValue;
    }

    public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
        long left = unit.toNanos(timeout), end = System.nanoTime() + left;
        while (!hasEnded()) {
            if (left <= 0) return false;
            if (Thread.interrupted()) throw new InterruptedException();
            ProcessCalls.await(child.pid, left);
            left = end - System.nanoTime();
        }
        return true;
    }

    public int exitValue() {
        if (!hasEnded()) throw new IllegalThreadStateException("process hasn't exited");
        return child.exitValue;
    }

    public boolean isAlive() {
        return !hasEnded();
    }

    private void end(boolean forcibly) {
        if (!hasEnded()) ProcessCalls.signal(child.pid, forcibly);
        closeQuietly(stdin);
        closeQuietly(stdout);
        closeQuietly(stderr);
    }

    private static void closeQuietly(Closeable stream) {
        try {
            stream.close();
        } catch (IOException e) {
            // Nobody asked for it.
        }
    }

    public void destroy() {
        end(false);
    }

    public Process destroyForcibly() {
        end(true);
        return this;
    }

    public boolean supportsNormalTermination() {
        return true;
    }

    public long pid() {
        return child.pid;
    }

    public ProcessHandle toHandle() {
        if (handle == null) handle = new ProcessHandleImpl(child.pid, started);
        return handle;
    }

    public CompletableFuture<Process> onExit() {
        CompletableFuture<Process> future = new CompletableFuture<>();
        ProcessHandleImpl.reaper(() -> {
            while (!hasEnded()) {
                Thread.interrupted();
                ProcessCalls.await(child.pid, -1);
            }
            future.complete(this);
        });
        return future;
    }

    public String toString() {
        return "Process[pid=" + child.pid + ", exitValue=" + (hasEnded() ? child.exitValue : "\"not exited\"") + "]";
    }

    static final class ProcessPipeInputStream extends BufferedInputStream {
        final FromProcess from;

        ProcessPipeInputStream(FromProcess from) {
            super(from);
            this.from = from;
        }
    }

    static final class ProcessPipeOutputStream extends BufferedOutputStream {
        final ToProcess to;

        ProcessPipeOutputStream(ToProcess to) {
            super(to);
            this.to = to;
        }
    }

    /** The end to read of a pipe. When the process has ended, what is there moves here and the pipe is closed. */
    private static final class FromProcess extends InputStream {
        private final OpenFile pipe;
        private InputStream rest;
        private boolean reads;

        FromProcess(int file) {
            pipe = new OpenFile(file);
        }

        private synchronized InputStream rest() {
            reads = rest == null;
            return rest;
        }

        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            InputStream rest = rest();
            if (rest != null) return rest.read(b, off, len);
            try {
                if (pipe.number < 0) throw new IOException("Stream closed");
                int count = (int) OpenFile.done(OpenFile.read(pipe.number, b, off, len));
                return count == 0 && len > 0 ? -1 : count;
            } finally {
                reads = false;
            }
        }

        public synchronized int available() throws IOException {
            if (rest != null) return rest.available();
            if (pipe.number < 0) throw new IOException("Stream closed");
            return (int) OpenFile.done(ProcessCalls.available(pipe.number));
        }

        /** A thread that waits for more reads what is left itself. */
        synchronized void ended() {
            if (reads || rest != null) return;
            InputStream left = NullInputStream.INSTANCE;
            try {
                if (pipe.number >= 0) {
                    byte[] bytes = readNBytes(available());
                    if (bytes.length > 0) left = new ByteArrayInputStream(bytes);
                }
                pipe.close();
            } catch (IOException e) {
                // Then it is as if there were nothing.
            }
            rest = left;
        }

        public void close() throws IOException {
            pipe.close();
        }
    }

    private static final class ToProcess extends OutputStream {
        private final Child child;
        private final OpenFile pipe;
        private boolean writes;

        ToProcess(Child child, int file) {
            this.child = child;
            pipe = new OpenFile(file);
        }

        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        public void write(byte[] b, int off, int len) throws IOException {
            if (child.hasEnded()) ended();
            synchronized (this) {
                if (pipe.number < 0) throw new IOException("Stream closed");
                writes = true;
            }
            try {
                OpenFile.done(OpenFile.write(pipe.number, b, off, len));
            } finally {
                writes = false;
            }
        }

        synchronized void ended() {
            if (!writes) closeQuietly(this);
        }

        public void close() throws IOException {
            pipe.close();
        }
    }
}
