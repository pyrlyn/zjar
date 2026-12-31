package com.example;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** What cannot start, or is no command, file or variable. */
public final class Main {
    private interface Work {
        Object run() throws Exception;
    }

    private static void show(Work work) {
        try {
            System.out.println(work.run());
        } catch (Exception e) {
            System.out.println(e + (e.getCause() == null ? "" : " because of " + e.getCause()));
        }
    }

    private static ProcessBuilder echo() {
        return new ProcessBuilder("echo");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Map<Object, Object> anything() {
        return (Map) echo().environment();
    }

    /** One that is not from here. */
    private static final class Own extends Process {
        private int asked;

        public OutputStream getOutputStream() {
            return null;
        }

        public InputStream getInputStream() {
            return null;
        }

        public InputStream getErrorStream() {
            return null;
        }

        public int waitFor() {
            return 1;
        }

        public int exitValue() {
            if (asked++ < 2) throw new IllegalThreadStateException();
            return 4;
        }

        public void destroy() {
            System.out.println("destroyed");
        }
    }

    public static void main(String[] args) {
        show(() -> new ProcessBuilder("no-such-program").start());
        show(() -> new ProcessBuilder("./no-such-program", "x").start());
        show(() -> new ProcessBuilder("ls").directory(new File("/no-such-place")).start());
        show(() -> new ProcessBuilder("/tmp").start());
        show(() -> new ProcessBuilder("/etc/hosts").start());
        show(() -> new ProcessBuilder("").start());
        show(() -> new ProcessBuilder().start());
        show(() -> new ProcessBuilder("a", null).start());
        show(() -> new ProcessBuilder((String[]) null));
        show(() -> new ProcessBuilder((List<String>) null));
        show(() -> new ProcessBuilder("a\0b").start());
        show(() -> new ProcessBuilder("ls", "a\0b").start());
        show(() -> echo().redirectInput(new File("/no-such-place")).start());
        show(() -> echo().redirectOutput(new File("/no-such-place/x")).start());
        show(() -> echo().redirectError(Redirect.appendTo(new File("/usr"))).start());
        show(() -> echo().redirectInput(new File("a\0b")).start());
        show(() -> echo().redirectInput(Redirect.to(new File("x"))));
        show(() -> echo().redirectInput(Redirect.DISCARD));
        show(() -> echo().redirectOutput(Redirect.from(new File("x"))));
        show(() -> echo().redirectError(Redirect.from(new File("x"))));
        show(() -> echo().redirectInput((Redirect) null));
        show(() -> Redirect.from(null));

        show(() -> echo().environment().put("a=b", "c"));
        show(() -> echo().environment().put("=b", "c"));
        show(() -> echo().environment().put("a\0", "c"));
        show(() -> echo().environment().put("a", "c\0"));
        show(() -> echo().environment().put("a", null));
        show(() -> echo().environment().put(null, "a"));
        show(() -> echo().environment().get(null));
        show(() -> anything().get(1));
        show(() -> anything().containsKey(1));
        show(() -> anything().containsValue(1));
        show(() -> anything().remove(1));
        show(() -> anything().entrySet().contains(1));

        Runtime runtime = Runtime.getRuntime();
        show(() -> runtime.exec(""));
        show(() -> runtime.exec(" \t "));
        show(() -> runtime.exec((String) null));
        show(() -> runtime.exec((String[]) null));
        show(() -> runtime.exec("no-such-program a", null, new File("/")));
        show(() -> runtime.exec("ls", new String[] {null}));

        File file = new File("/tmp/x");
        show(() -> ProcessBuilder.startPipeline(List.of(echo().redirectOutput(file), echo())));
        show(() -> ProcessBuilder.startPipeline(List.of(echo(), echo().redirectInput(file))));
        show(() -> ProcessBuilder.startPipeline(List.of(echo(), new ProcessBuilder("no-such-program"))));
        show(() -> ProcessBuilder.startPipeline(Arrays.asList(echo(), null)));

        Own own = new Own();
        show(own::isAlive);
        show(() -> own.waitFor(5, TimeUnit.SECONDS));
        show(() -> own.destroyForcibly() == own);
        show(() -> own.onExit().get() == own);
        show(own::supportsNormalTermination);
        show(own::toHandle);
        show(own::pid);
        show(own::info);
        show(own::children);
        show(own::descendants);
        show(own::inputReader);
        show(own::outputWriter);
    }
}
