package java.lang;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Another process can get the number later, so when it started is part of what it is. */
final class ProcessHandleImpl implements ProcessHandle {
    private static final int PARENT = 0, STARTED = 1, USER = 2;

    /** Only a program that asks for it has this. */
    private static final class Own {
        static final ProcessHandleImpl handle = (ProcessHandleImpl) find(ProcessCalls.own()).get();
    }

    private final long pid;
    private final long started;

    ProcessHandleImpl(long pid, long started) {
        this.pid = pid;
        this.started = started;
    }

    static ProcessHandle current() {
        return Own.handle;
    }

    static Optional<ProcessHandle> find(long pid) {
        long[] about = new long[3];
        return ProcessCalls.find((int) pid, about) ? Optional.of(new ProcessHandleImpl(pid, about[STARTED])) : Optional.empty();
    }

    /** What the system says, or null if it has ended. */
    private long[] about() {
        long[] about = new long[3];
        return ProcessCalls.find((int) pid, about) && about[STARTED] == started ? about : null;
    }

    public long pid() {
        return pid;
    }

    public Optional<ProcessHandle> parent() {
        long[] about = about();
        return about == null || about[PARENT] <= 0 ? Optional.empty() : find(about[PARENT]);
    }

    /** The number, parent and start of each. */
    private static long[] all() {
        long[] all = new long[3 * 1024];
        while (true) {
            int count = ProcessCalls.everyone(all);
            if (count <= all.length) return Arrays.copyOf(all, count);
            all = new long[count + 300];
        }
    }

    static Stream<ProcessHandle> everyone() {
        long[] all = all();
        ArrayList<ProcessHandle> found = new ArrayList<>(all.length / 3);
        for (int i = 0; i < all.length; i += 3) found.add(new ProcessHandleImpl(all[i], all[i + 2]));
        return found.stream();
    }

    public Stream<ProcessHandle> children() {
        return below(false);
    }

    public Stream<ProcessHandle> descendants() {
        return below(true);
    }

    private Stream<ProcessHandle> below(boolean further) {
        ArrayList<ProcessHandle> found = new ArrayList<>();
        if (about() == null) return found.stream();
        long[] all = all();
        // A process that started before its parent has another one by now.
        Set<Long> seen = new HashSet<>();
        ProcessHandleImpl above = this;
        for (int next = 0;; above = (ProcessHandleImpl) found.get(next++)) {
            for (int i = 0; i < all.length; i += 3) {
                if (all[i + 1] == above.pid && all[i + 2] >= above.started && all[i] != pid && seen.add(all[i])) found.add(new ProcessHandleImpl(all[i], all[i + 2]));
            }
            if (!further || next == found.size()) return found.stream();
        }
    }

    public ProcessHandle.Info info() {
        return new Info(this, about());
    }

    static void reaper(Runnable waits) {
        Thread reaper = new Thread(waits, "process reaper");
        reaper.setDaemon(true);
        reaper.start();
    }

    public CompletableFuture<ProcessHandle> onExit() {
        if (equals(current())) throw new IllegalStateException("onExit for current process not allowed");
        CompletableFuture<ProcessHandle> future = new CompletableFuture<>();
        reaper(() -> {
            while (isAlive()) {
                Thread.interrupted();
                ProcessCalls.await((int) pid, -1);
            }
            future.complete(this);
        });
        return future;
    }

    public boolean supportsNormalTermination() {
        return true;
    }

    private boolean end(boolean forcibly) {
        if (equals(current())) throw new IllegalStateException("destroy of current process not allowed");
        return isAlive() && ProcessCalls.signal((int) pid, forcibly);
    }

    public boolean destroy() {
        return end(false);
    }

    public boolean destroyForcibly() {
        return end(true);
    }

    public boolean isAlive() {
        return about() != null;
    }

    public int compareTo(ProcessHandle other) {
        return Long.compare(pid, ((ProcessHandleImpl) other).pid);
    }

    public int hashCode() {
        return Long.hashCode(pid);
    }

    public boolean equals(Object other) {
        return other instanceof ProcessHandleImpl && ((ProcessHandleImpl) other).pid == pid && ((ProcessHandleImpl) other).started == started;
    }

    public String toString() {
        return Long.toString(pid);
    }

    static final class Info implements ProcessHandle.Info {
        private final long started;
        private final long used;
        private final String user;
        private final String command;
        private final String[] arguments;

        /** Without {@code about}, of a process that has ended, it knows nothing. */
        Info(ProcessHandleImpl process, long[] about) {
            started = about == null ? 0 : about[STARTED];
            used = about != null && process.equals(current()) ? ProcessCalls.used() : -1;
            user = about == null ? null : ProcessCalls.user((int) about[USER]);
            String all = about == null ? null : ProcessCalls.command((int) process.pid);
            if (all == null) {
                command = null;
                arguments = null;
                return;
            }
            String[] words = all.split("\0", -1);
            command = words[0].isEmpty() ? null : words[0];
            arguments = words.length < 2 ? null : Arrays.copyOfRange(words, 1, words.length - 1);
        }

        public Optional<String> command() {
            return Optional.ofNullable(command);
        }

        public Optional<String> commandLine() {
            if (command == null || arguments == null) return Optional.empty();
            return Optional.of(command + " " + String.join(" ", arguments));
        }

        public Optional<String[]> arguments() {
            return Optional.ofNullable(arguments);
        }

        public Optional<Instant> startInstant() {
            return started > 0 ? Optional.of(Instant.ofEpochMilli(started)) : Optional.empty();
        }

        public Optional<Duration> totalCpuDuration() {
            return used >= 0 ? Optional.of(Duration.ofNanos(used)) : Optional.empty();
        }

        public Optional<String> user() {
            return Optional.ofNullable(user);
        }

        public String toString() {
            StringBuilder text = new StringBuilder("[");
            if (user != null) add(text, "user: ", user());
            if (command != null) add(text, "cmd: ", command);
            if (arguments != null && arguments.length > 0) add(text, "args: ", Arrays.toString(arguments));
            if (started > 0) add(text, "startTime: ", startInstant());
            if (used >= 0) add(text, "totalTime: ", totalCpuDuration());
            return text.append(']').toString();
        }

        private static void add(StringBuilder text, String name, Object value) {
            if (text.length() > 1) text.append(", ");
            text.append(name).append(value);
        }
    }
}
