package com.example;

import java.util.*;
import java.util.stream.*;

/** The methods on the stack, and the classes that call. */
public class Main {
    static void t(String n, java.util.concurrent.Callable<?> c) {
        try {
            System.out.println(n + " " + c.call());
        } catch (Throwable e) {
            System.out.println(n + " ! " + e);
        }
    }

    static void p(Object o) {
        System.out.println(o);
    }
    static final StackWalker K = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE), P = StackWalker.getInstance();

    static class In {
        static Class<?> who() {
            return K.getCallerClass();
        }
        Class<?> me() {
            return who();
        }
        In() {
            System.out.println("init " + P.walk(s -> s.map(f -> f.getMethodName()).collect(Collectors.toList())));
        }

        static {
            System.out.println("clinit " + P.walk(s -> s.map(f -> f.getClassName() + "." + f.getMethodName()).collect(Collectors.toList())));
        }
    }

    interface Df {
        default Class<?> d() {
            return In.who();
        }
    }

    static List<String> deep(int n) {
        return n == 0 ? P.walk(s -> s.map(StackWalker.StackFrame::toString).collect(Collectors.toList())) : deep(n - 1);
    }

    static long count(int n) {
        return n == 0 ? P.walk(s -> s.count()) : count(n - 1);
    }
    static Stream<StackWalker.StackFrame> kept;
    static StackWalker.StackFrame frame;

    public static void main(String[] a) throws Exception {
        System.out.println(In.who());
        System.out.println(new In().me());
        System.out.println(new Df() {
        }
        .d());
        System.out.println(deep(3));
        t("first", () -> P.walk(s -> s.findFirst().get()).toString());
        t("main", () -> 1);
        Runnable r = () -> System.out.println(In.who());
        r.run();
        p(P.walk(s -> {
            frame = s.skip(0).findFirst().get();
            kept = s2(s);
            return frame.getLineNumber();
        }));
        System.out.println(frame + " " + frame.getClassName() + " " + frame.getMethodName() + " " + frame.getFileName() + " " + frame.getLineNumber() + " "
                + frame.isNativeMethod() + " " + frame.toStackTraceElement() + " " + frame.toStackTraceElement().equals(frame.toStackTraceElement()));
        t("dc", () -> frame.getDeclaringClass());
        t("cc", () -> P.getCallerClass());
        t("kept", () -> kept.count());
        t("null", () -> P.walk(null));
        t("null", () -> {
            P.forEach(null);
            return 1;
        });
        t("null", () -> StackWalker.getInstance((StackWalker.Option) null));
        t("null", () -> StackWalker.getInstance((Set<StackWalker.Option>) null));
        t("null", () -> StackWalker.getInstance(new HashSet<>(Arrays.asList((StackWalker.Option) null))));
        t("depth", () -> StackWalker.getInstance(Set.of(), 0));
        t("depth", () -> StackWalker.getInstance(Set.of(), -5));
        t("ok", () -> StackWalker.getInstance(Set.of(), 1) == P);
        t("ok", () -> StackWalker.getInstance(Set.of()) == P);
        t("same", () -> StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE) == K);
        System.out.println(Arrays.toString(StackWalker.Option.values()));
        K.forEach(f -> System.out.println(f.getDeclaringClass() + " " + f));
        t("throw", () -> P.walk(s -> {
            throw new IllegalStateException("x");
        }));
        System.out.println(P.walk(s -> null) + "");
        StackWalker.Option[] o = {
            StackWalker.Option.SHOW_HIDDEN_FRAMES, StackWalker.Option.SHOW_REFLECT_FRAMES
        };
        p(StackWalker.getInstance(Set.of(o)).walk(s -> s.map(f -> f.getMethodName()).collect(Collectors.toList())));
        System.out.println(count(500));
        System.out.println(count(3000));
        t("gcc", () -> K.getCallerClass() != null);
        p(K.walk(s -> s.map(f -> f.getDeclaringClass()).collect(Collectors.toList())));
        Stream<StackWalker.StackFrame>[] q = new Stream[1];
        P.walk(s -> {
            q[0] = s;
            return 1;
        });
        t("late", () -> q[0].count());
        P.walk(s -> {
            q[0] = s.filter(f -> true);
            return 1;
        });
        t("late", () -> q[0].findFirst());
        t("it", () -> {
            Iterator<StackWalker.StackFrame>[] i = new Iterator[1];
            P.walk(s -> {
                i[0] = s.iterator();
                return 1;
            });
            return i[0].next();
        });
        t("it", () -> {
            Iterator<StackWalker.StackFrame>[] i = new Iterator[1];
            P.walk(s -> {
                i[0] = s.iterator();
                i[0].next();
                return 1;
            });
            return i[0].hasNext();
        });
        t("par", () -> P.walk(s -> s.isParallel() + " " + s.parallel().count()));
        t("ch", () -> P.walk(s -> s.spliterator().characteristics()));
        Thread other = new Thread(() -> System.out.println(K.getCallerClass() + " " + In.who()));
        other.start();
        other.join();
        t("method", () -> In.class.getDeclaredMethod("who").invoke(null));
        t("more", () -> {
            List<Class<?>> l = new ArrayList<>();
            List.of(1, 2).forEach(i -> l.add(In.who()));
            return l;
        });
    }

    static Stream<StackWalker.StackFrame> s2(Stream<StackWalker.StackFrame> s) {
        return s;
    }
}
