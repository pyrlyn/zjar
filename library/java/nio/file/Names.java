package java.nio.file;

import java.io.IOException;
import java.util.Iterator;
import java.util.NoSuchElementException;

/** The files in a directory, in the order of the system. */
final class Names implements DirectoryStream<Path> {
    private final UnixPath directory;
    private final String names;
    private final Filter<? super Path> filter;
    private int at;
    private boolean started, closed;

    Names(UnixPath directory, Filter<? super Path> filter) throws IOException {
        int[] error = new int[1];
        String all = PathCalls.names(directory.path, error);
        if (all == null) {
            if (error[0] == -PathCalls.NO_DIRECTORY) throw new NotDirectoryException(directory.toString());
            throw PathCalls.exception(error[0], directory);
        }
        this.directory = directory;
        this.names = all;
        this.filter = filter;
    }

    /** Null at the end. */
    UnixPath more() throws IOException {
        while (!closed && at < names.length()) {
            int end = names.indexOf('/', at);
            UnixPath path = directory.below(names.substring(at, end));
            at = end + 1;
            if (filter == null || filter.accept(path)) return path;
        }
        return null;
    }

    public Iterator<Path> iterator() {
        if (closed) throw new IllegalStateException("Directory stream is closed");
        if (started) throw new IllegalStateException("Iterator already obtained");
        started = true;
        return new All(this);
    }

    public void close() {
        closed = true;
    }

    private static final class All implements Iterator<Path> {
        private final Names names;
        private Path next;
        private boolean ended;

        All(Names names) {
            this.names = names;
        }

        public boolean hasNext() {
            if (next == null && !ended) {
                try {
                    next = names.more();
                } catch (IOException e) {
                    throw new DirectoryIteratorException(e);
                }
                ended = next == null;
            }
            return next != null;
        }

        public Path next() {
            if (!hasNext()) throw new NoSuchElementException();
            Path path = next;
            next = null;
            return path;
        }

        public void remove() {
            throw new UnsupportedOperationException();
        }
    }
}
