package java.nio.file;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Goes through a tree of files: each directory, then what is in it, then its end. */
final class Walk {
    static final int FILE = 0, BEGIN = 1, END = 2;

    private static final class Level {
        final UnixPath path;
        final FileState state;
        final Names names;
        boolean skips;

        Level(UnixPath path, FileState state, Names names) {
            this.path = path;
            this.state = state;
            this.names = names;
        }
    }

    private final boolean follow;
    private final int maxDepth;
    private final List<Level> levels = new ArrayList<>();
    private boolean closed;

    // What `step` found.
    int kind;
    UnixPath path;
    FileState state;
    IOException problem;

    Walk(Iterable<FileVisitOption> options, int maxDepth) {
        boolean follow = false;
        for (FileVisitOption option : options) {
            // There is one.
            follow |= option.ordinal() == 0;
        }
        if (maxDepth < 0) throw new IllegalArgumentException("'maxDepth' is negative");
        this.follow = follow;
        this.maxDepth = maxDepth;
    }

    /** Files that are not there are only a problem without a link to them. */
    void visit(UnixPath at) {
        kind = FILE;
        path = at;
        state = null;
        problem = null;
        try {
            state = follow ? FileState.orNull(at, true) : null;
            if (state == null) state = FileState.of(at, false);
            if (levels.size() >= maxDepth || !state.isDirectory()) return;
            if (follow) {
                for (Level level : levels) {
                    if (!level.state.isSame(state)) continue;
                    problem = new FileSystemLoopException(at.toString());
                    return;
                }
            }
            levels.add(new Level(at, state, new Names(at, null)));
            kind = BEGIN;
        } catch (IOException e) {
            problem = e;
        }
    }

    /** False at the end of all. */
    boolean step() {
        if (levels.isEmpty()) return false;
        Level level = levels.get(levels.size() - 1);
        UnixPath next = null;
        IOException failed = null;
        try {
            if (!level.skips) next = level.names.more();
        } catch (IOException e) {
            failed = e;
        }
        if (next != null) {
            visit(next);
            return true;
        }
        levels.remove(levels.size() - 1);
        kind = END;
        path = level.path;
        state = level.state;
        problem = failed;
        return true;
    }

    /** Leaves the directory that has begun, without its end. */
    void leave() {
        if (!levels.isEmpty()) levels.remove(levels.size() - 1);
    }

    void skipRest() {
        if (!levels.isEmpty()) levels.get(levels.size() - 1).skips = true;
    }

    boolean isClosed() {
        return closed;
    }

    void close() {
        levels.clear();
        closed = true;
    }
}
