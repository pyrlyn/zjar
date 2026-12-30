package java.nio.file;

import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.BiPredicate;
import java.nio.file.attribute.BasicFileAttributes;

final class WalkIterator implements Iterator<Path> {
    private final Walk walk;
    private final BiPredicate<Path, BasicFileAttributes> matcher;
    private Path next;
    private boolean first = true;

    /** The walk has visited the start. */
    WalkIterator(Walk walk, BiPredicate<Path, BasicFileAttributes> matcher) {
        this.walk = walk;
        this.matcher = matcher;
    }

    public boolean hasNext() {
        if (walk.isClosed()) throw new IllegalStateException();
        while (next == null) {
            if (!first && !walk.step()) return false;
            first = false;
            if (walk.problem != null) throw new UncheckedIOException(walk.problem);
            if (walk.kind != Walk.END && fits(matcher)) next = walk.path;
        }
        return true;
    }

    private boolean fits(BiPredicate<Path, BasicFileAttributes> matcher) {
        return matcher.test(walk.path, walk.state);
    }

    public Path next() {
        if (!hasNext()) throw new NoSuchElementException();
        Path path = next;
        next = null;
        return path;
    }
}
