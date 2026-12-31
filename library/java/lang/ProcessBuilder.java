package java.lang;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ProcessBuilder {
    private List<String> command;
    private File directory;
    /** Null while it is that of this program. */
    private ProcessEnvironment environment;
    private boolean redirectErrorStream;
    private Redirect[] redirects;

    public ProcessBuilder(List<String> command) {
        if (command == null) throw new NullPointerException();
        this.command = command;
    }

    public ProcessBuilder(String... command) {
        this.command = listOf(command);
    }

    private static List<String> listOf(String[] command) {
        List<String> all = new ArrayList<>(command.length);
        for (String word : command) all.add(word);
        return all;
    }

    public ProcessBuilder command(List<String> command) {
        if (command == null) throw new NullPointerException();
        this.command = command;
        return this;
    }

    public ProcessBuilder command(String... command) {
        this.command = listOf(command);
        return this;
    }

    public List<String> command() {
        return command;
    }

    public Map<String, String> environment() {
        if (environment == null) environment = new ProcessEnvironment(new HashMap<>(System.getenv()));
        return environment;
    }

    /** That of {@link Runtime#exec}. What does not look like a variable is left out. */
    ProcessBuilder environment(String[] all) {
        if (all == null) return this;
        HashMap<String, String> variables = new HashMap<>(all.length);
        for (String envstring : all) {
            int end = envstring.indexOf('\0');
            if (end >= 0) envstring = envstring.substring(0, end);
            int sign = envstring.indexOf('=');
            if (sign >= 0) variables.put(envstring.substring(0, sign), envstring.substring(sign + 1));
        }
        environment = new ProcessEnvironment(variables);
        return this;
    }

    public File directory() {
        return directory;
    }

    public ProcessBuilder directory(File directory) {
        this.directory = directory;
        return this;
    }

    /** For a stream that goes somewhere else, or whose process has ended. */
    static final class NullInputStream extends InputStream {
        static final NullInputStream INSTANCE = new NullInputStream();

        private NullInputStream() {}

        public int read() {
            return -1;
        }

        public int available() {
            return 0;
        }
    }

    static final class NullOutputStream extends OutputStream {
        static final NullOutputStream INSTANCE = new NullOutputStream();

        private NullOutputStream() {}

        public void write(int b) throws IOException {
            throw new IOException("Stream closed");
        }
    }

    public abstract static class Redirect {
        private static final File NOWHERE = new File("/dev/null");

        public enum Type { PIPE, INHERIT, READ, WRITE, APPEND }

        public static final Redirect PIPE = new Plain(Type.PIPE, null);
        public static final Redirect INHERIT = new Plain(Type.INHERIT, null);
        public static final Redirect DISCARD = new Plain(Type.WRITE, NOWHERE);

        private Redirect() {}

        public abstract Type type();

        public File file() {
            return null;
        }

        public static Redirect from(File file) {
            return new ToFile(Type.READ, file, "redirect to read from file \"");
        }

        public static Redirect to(File file) {
            return new ToFile(Type.WRITE, file, "redirect to write to file \"");
        }

        public static Redirect appendTo(File file) {
            return new ToFile(Type.APPEND, file, "redirect to append to file \"");
        }

        public boolean equals(Object obj) {
            if (obj == this) return true;
            if (!(obj instanceof Redirect)) return false;
            Redirect other = (Redirect) obj;
            return other.type() == type() && file().equals(other.file());
        }

        public int hashCode() {
            File file = file();
            return file == null ? super.hashCode() : file.hashCode();
        }

        private static class Plain extends Redirect {
            private final Type type;
            private final File file;

            Plain(Type type, File file) {
                this.type = type;
                this.file = file;
            }

            public Type type() {
                return type;
            }

            public File file() {
                return file;
            }

            public String toString() {
                return type.toString();
            }
        }

        private static final class ToFile extends Plain {
            private final String text;

            ToFile(Type type, File file, String text) {
                super(type, file);
                if (file == null) throw new NullPointerException();
                this.text = text;
            }

            public String toString() {
                return text + file() + "\"";
            }
        }

        /** Between two processes that this program starts. */
        static final class Between extends Plain {
            final int file;

            Between(int file) {
                super(Type.PIPE, null);
                this.file = file;
            }
        }
    }

    private Redirect[] redirects() {
        if (redirects == null) redirects = new Redirect[] {Redirect.PIPE, Redirect.PIPE, Redirect.PIPE};
        return redirects;
    }

    public ProcessBuilder redirectInput(Redirect source) {
        if (source.type() == Redirect.Type.WRITE || source.type() == Redirect.Type.APPEND) throw new IllegalArgumentException("Redirect invalid for reading: " + source);
        redirects()[0] = source;
        return this;
    }

    private static Redirect checked(Redirect destination) {
        if (destination.type() == Redirect.Type.READ) throw new IllegalArgumentException("Redirect invalid for writing: " + destination);
        return destination;
    }

    public ProcessBuilder redirectOutput(Redirect destination) {
        redirects()[1] = checked(destination);
        return this;
    }

    public ProcessBuilder redirectError(Redirect destination) {
        redirects()[2] = checked(destination);
        return this;
    }

    public ProcessBuilder redirectInput(File file) {
        return redirectInput(Redirect.from(file));
    }

    public ProcessBuilder redirectOutput(File file) {
        return redirectOutput(Redirect.to(file));
    }

    public ProcessBuilder redirectError(File file) {
        return redirectError(Redirect.to(file));
    }

    public Redirect redirectInput() {
        return redirects()[0];
    }

    public Redirect redirectOutput() {
        return redirects()[1];
    }

    public Redirect redirectError() {
        return redirects()[2];
    }

    public ProcessBuilder inheritIO() {
        redirects = new Redirect[] {Redirect.INHERIT, Redirect.INHERIT, Redirect.INHERIT};
        return this;
    }

    public boolean redirectErrorStream() {
        return redirectErrorStream;
    }

    public ProcessBuilder redirectErrorStream(boolean redirectErrorStream) {
        this.redirectErrorStream = redirectErrorStream;
        return this;
    }

    public Process start() throws IOException {
        return start(redirects());
    }

    private Process start(Redirect[] redirects) throws IOException {
        String[] words = command.toArray(new String[0]).clone();
        for (String word : words) {
            if (word == null) throw new NullPointerException();
        }
        String program = words[0];
        for (String word : words) {
            if (word.indexOf('\0') >= 0) throw new IOException("invalid null character in command");
        }
        try {
            return ProcessImpl.start(words, environment == null ? null : environment.block(), directory == null ? null : directory.toString(), redirects, redirectErrorStream);
        } catch (IOException e) {
            throw new IOException("Cannot run program \"" + program + "\"" + (directory == null ? "" : " (in directory \"" + directory + "\")") + ": " + e.getMessage(), e);
        }
    }

    public static List<Process> startPipeline(List<ProcessBuilder> builders) throws IOException {
        int count = builders.size();
        List<Process> all = new ArrayList<>(count);
        // The one to read of the last pipe, and the one to write of the next.
        int from = -1, to = -1;
        try {
            for (int i = 0; i < count; i++) {
                ProcessBuilder builder = builders.get(i);
                Redirect[] redirects = builder.redirects().clone();
                if (i > 0) {
                    if (redirects[0] != Redirect.PIPE) throw new IllegalArgumentException("builder redirectInput() must be PIPE except for the first builder: " + redirects[0]);
                    redirects[0] = new Redirect.Between(from);
                }
                int next = -1;
                if (i < count - 1) {
                    if (redirects[1] != Redirect.PIPE) throw new IllegalArgumentException("builder redirectOutput() must be PIPE except for the last builder: " + redirects[1]);
                    int[] ends = new int[2];
                    ProcessCalls.done(ProcessCalls.pipe(ends));
                    next = ends[0];
                    to = ends[1];
                    redirects[1] = new Redirect.Between(to);
                }
                try {
                    all.add(builder.start(redirects));
                } finally {
                    ProcessImpl.close(from);
                    ProcessImpl.close(to);
                    from = next;
                    to = -1;
                }
            }
        } catch (IOException | RuntimeException e) {
            ProcessImpl.close(from);
            for (Process process : all) process.destroyForcibly();
            for (Process process : all) waitForEnd(process);
            throw e;
        }
        return all;
    }

    private static void waitForEnd(Process process) {
        try {
            process.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
