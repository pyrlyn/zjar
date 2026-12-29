package com.example;

import java.io.PrintStream;
import java.io.PrintWriter;

/** {@code getStackTrace}, {@code setStackTrace} and the elements. */
public class Main {
    /** Its lines go to System.out one at a time. */
    static class Lines extends PrintStream {
        Lines() {
            super(System.out);
        }

        @Override
        public void println(Object line) {
            System.out.println("<" + line + ">");
        }
    }

    static class Untraced extends RuntimeException {
        Untraced() {
            super("untraced", null, true, false);
        }
    }

    /** Java keeps the trace for later, and so its elements are no leak. */
    static class Broken {
        static int value = broken();

        static int broken() {
            RuntimeException e = new RuntimeException("broken");
            e.setStackTrace(new StackTraceElement[] {new StackTraceElement("a.B", "c", "D.java", 7)});
            throw e;
        }
    }

    static class Text extends RuntimeException {
        @Override
        public String toString() {
            return null;
        }
    }

    static void print(StackTraceElement e) {
        System.out.println(e + " " + e.getClassName() + " " + e.getMethodName() + " " + e.getFileName() + " " + e.getLineNumber()
                + " " + e.getClassLoaderName() + " " + e.getModuleName() + " " + e.getModuleVersion() + " " + e.isNativeMethod() + " " + e.hashCode());
    }

    static void refuses(Runnable code) {
        try {
            code.run();
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
            e.printStackTrace(System.out);
        }
    }

    public static void main(String[] args) {
        RuntimeException e = new RuntimeException("first", new Untraced());
        StackTraceElement[] trace = e.getStackTrace();
        for (StackTraceElement element : trace) print(element);
        System.out.println((trace == e.getStackTrace()) + " " + (trace[0] == e.getStackTrace()[0]) + " " + e.getCause().getStackTrace().length);
        System.out.println(trace[0].getClassName() == "com.example.Main");
        System.out.println(trace[0].getFileName() == new Text().getStackTrace()[0].getFileName());

        StackTraceElement[] all = {
            new StackTraceElement("a.B", "c", "D.java", 7),
            new StackTraceElement("a.B", "c", "D.java", 0),
            new StackTraceElement("a.B", "c", "D.java", -1),
            new StackTraceElement("a.B", "c", "D.java", -2),
            new StackTraceElement("a.B", "c", "D.java", -3),
            new StackTraceElement("a.B", "c", null, 7),
            new StackTraceElement("a.C", "c", "D.java", 7),
            new StackTraceElement("", "", "", 7),
            new StackTraceElement("loader", "module", "version", "a.B", "c", "D.java", 7),
            new StackTraceElement("loader", "module", null, "a.B", "c", "D.java", 7),
            new StackTraceElement("loader", null, "version", "a.B", "c", "D.java", 7),
            new StackTraceElement(null, "module", "version", "a.B", "c", "D.java", 7),
            new StackTraceElement(null, null, "version", "a.B", "c", "D.java", 7),
            new StackTraceElement("", "", "version", "a.B", "c", "D.java", 7),
            new StackTraceElement("app", "module", "", "a.B", "c", "D.java", 7),
        };
        for (StackTraceElement one : all) {
            print(one);
            StringBuilder line = new StringBuilder();
            for (StackTraceElement other : all) line.append(one.equals(other) ? '=' : '.');
            StackTraceElement same = new StackTraceElement(one.getClassLoaderName(), one.getModuleName(), one.getModuleVersion(),
                    one.getClassName(), one.getMethodName(), one.getFileName(), one.getLineNumber());
            System.out.println(line + " " + one.equals(same) + " " + one.equals(null) + " " + one.equals("a.B"));
        }
        System.out.println(trace[0].equals(new StackTraceElement("com.example.Main", "main", "Main.java", trace[0].getLineNumber())));
        System.out.println(trace[0].equals(new StackTraceElement("app", null, null, "com.example.Main", "main", "Main.java", trace[0].getLineNumber())));

        e.setStackTrace(all);
        all[0] = null;
        System.out.println(e.getStackTrace().length + " " + e.getStackTrace()[0]);
        e.printStackTrace(System.out);
        e.printStackTrace(new Lines());
        e.addSuppressed(new Text());
        e.printStackTrace(new Lines());
        e.setStackTrace(new StackTraceElement[0]);
        e.printStackTrace(System.out);
        e.fillInStackTrace();
        e.printStackTrace(System.out);

        Untraced untraced = new Untraced();
        untraced.setStackTrace(trace);
        untraced.fillInStackTrace();
        untraced.printStackTrace(System.out);

        refuses(() -> e.setStackTrace(null));
        refuses(() -> e.setStackTrace(all));
        refuses(() -> untraced.setStackTrace(all));
        refuses(() -> e.printStackTrace((PrintStream) null));
        refuses(() -> e.printStackTrace((PrintWriter) null));
        refuses(() -> new StackTraceElement(null, "c", "D.java", 7));
        refuses(() -> new StackTraceElement("a.B", null, "D.java", 7));
        refuses(() -> new StackTraceElement("loader", "module", "version", null, null, "D.java", 7));

        try {
            System.out.println(Broken.value);
        } catch (ExceptionInInitializerError failed) {
            failed.getCause().printStackTrace(System.out);
        }
    }
}
