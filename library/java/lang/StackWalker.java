package java.lang;

import java.lang.reflect.Callers;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/** The methods that run now, without those of java.base, which a stack trace leaves out too. */
public final class StackWalker {
    public interface StackFrame {
        String getClassName();

        String getMethodName();

        Class<?> getDeclaringClass();

        String getFileName();

        int getLineNumber();

        boolean isNativeMethod();

        StackTraceElement toStackTraceElement();
    }

    public enum Option {
        RETAIN_CLASS_REFERENCE, SHOW_REFLECT_FRAMES, SHOW_HIDDEN_FRAMES;
    }

    private static final StackWalker plain = new StackWalker(false);

    private final boolean hasClasses;

    private StackWalker(boolean hasClasses) {
        this.hasClasses = hasClasses;
    }

    public static StackWalker getInstance() {
        return plain;
    }

    public static StackWalker getInstance(Option option) {
        return new StackWalker(Objects.requireNonNull(option) == Option.RETAIN_CLASS_REFERENCE);
    }

    public static StackWalker getInstance(Set<Option> options) {
        return options.isEmpty() ? plain : new StackWalker(hasClasses(options));
    }

    public static StackWalker getInstance(Set<Option> options, int estimateDepth) {
        if (estimateDepth <= 0) throw new IllegalArgumentException("estimateDepth must be > 0");
        return new StackWalker(hasClasses(options));
    }

    private static boolean hasClasses(Set<Option> options) {
        return !options.isEmpty() && EnumSet.copyOf(options).contains(Option.RETAIN_CLASS_REFERENCE);
    }

    /** Gives whether this is the first thread. */
    private static native boolean fill(Throwable holder);

    private static StackTraceElement[] now() {
        Throwable holder = new Throwable(null, null, false, true);
        fill(holder);
        return holder.getStackTrace();
    }

    public <T> T walk(Function<? super Stream<StackFrame>, ? extends T> function) {
        Objects.requireNonNull(function);
        Frames frames = new Frames(now(), hasClasses);
        try {
            return function.apply(StreamSupport.stream(frames, false));
        } finally {
            frames.isOver = true;
        }
    }

    public void forEach(Consumer<? super StackFrame> action) {
        Objects.requireNonNull(action);
        for (StackTraceElement it : now()) action.accept(new Frame(it, hasClasses));
    }

    public Class<?> getCallerClass() {
        if (!hasClasses) throw new UnsupportedOperationException("This stack walker does not have RETAIN_CLASS_REFERENCE access");
        Throwable holder = new Throwable(null, null, false, true);
        boolean isFirst = fill(holder);
        StackTraceElement[] all = holder.getStackTrace();
        if (all.length > 1) return Callers.classOf(all[1]);
        // Thread.run calls the first method of any other thread.
        if (!isFirst) return Thread.class;
        throw new IllegalCallerException("no caller frame");
    }

    private static final class Frame implements StackFrame {
        private final StackTraceElement it;
        private final boolean hasClasses;

        Frame(StackTraceElement it, boolean hasClasses) {
            this.it = it;
            this.hasClasses = hasClasses;
        }

        public String getClassName() {
            return it.getClassName();
        }

        public String getMethodName() {
            return it.getMethodName();
        }

        public Class<?> getDeclaringClass() {
            if (!hasClasses) throw new UnsupportedOperationException("No access to RETAIN_CLASS_REFERENCE");
            return Callers.classOf(it);
        }

        public String getFileName() {
            return it.getFileName();
        }

        public int getLineNumber() {
            return it.getLineNumber();
        }

        public boolean isNativeMethod() {
            return it.isNativeMethod();
        }

        public StackTraceElement toStackTraceElement() {
            return it;
        }

        @Override
        public String toString() {
            return it.toString();
        }
    }

    private static final class Frames implements Spliterator<StackFrame> {
        private final StackTraceElement[] all;
        private final boolean hasClasses;
        private int at;
        boolean isOver;

        Frames(StackTraceElement[] all, boolean hasClasses) {
            this.all = all;
            this.hasClasses = hasClasses;
        }

        public boolean tryAdvance(Consumer<? super StackFrame> action) {
            if (isOver) throw new IllegalStateException("This stack stream is not valid for walking.");
            if (at == all.length) return false;
            action.accept(new Frame(all[at++], hasClasses));
            return true;
        }

        public Spliterator<StackFrame> trySplit() {
            return null;
        }

        public long estimateSize() {
            return Long.MAX_VALUE;
        }

        public int characteristics() {
            return ORDERED | IMMUTABLE;
        }
    }
}
