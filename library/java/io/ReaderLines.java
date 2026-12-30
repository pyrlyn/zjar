package java.io;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/** The lines of a BufferedReader. Each is read when it is wanted. */
final class ReaderLines implements Iterator<String> {
    private final BufferedReader reader;
    private String line;

    private ReaderLines(BufferedReader reader) {
        this.reader = reader;
    }

    static Stream<String> lines(BufferedReader reader) {
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(new ReaderLines(reader), Spliterator.ORDERED | Spliterator.NONNULL), false);
    }

    public boolean hasNext() {
        if (line != null) return true;
        try {
            line = reader.readLine();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return line != null;
    }

    public String next() {
        if (!hasNext()) throw new NoSuchElementException();
        String next = line;
        line = null;
        return next;
    }
}
