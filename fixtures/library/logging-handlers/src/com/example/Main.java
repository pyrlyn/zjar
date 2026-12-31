package com.example;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Instant;
import java.util.ListResourceBundle;
import java.util.TimeZone;
import java.util.concurrent.Callable;
import java.util.logging.ConsoleHandler;
import java.util.logging.ErrorManager;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.MemoryHandler;
import java.util.logging.SimpleFormatter;
import java.util.logging.SocketHandler;
import java.util.logging.StreamHandler;
import java.util.logging.XMLFormatter;

/** Formatters and the handlers for streams, memory and sockets. */
public class Main {
    static class Texts extends ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[][] {{"key {0}", "translated {0}"}, {"plain", "text"}};
        }
    }

    static class Short extends Formatter {
        @Override
        public String format(LogRecord record) {
            return record.getLevel() + " " + formatMessage(record) + "\n";
        }

        @Override
        public String getHead(Handler handler) {
            return "head\n";
        }

        @Override
        public String getTail(Handler handler) {
            return "tail\n";
        }
    }

    static class Fails extends OutputStream {
        @Override
        public void write(int b) throws IOException {
            throw new IOException("write");
        }

        @Override
        public void flush() throws IOException {
            throw new IOException("flush");
        }

        @Override
        public void close() throws IOException {
            throw new IOException("close");
        }
    }

    static class Tells extends ErrorManager {
        @Override
        public void error(String message, Exception e, int code) {
            System.out.println("error " + message + " " + e + " " + code);
        }
    }

    static void show(String what, Callable<?> call) {
        try {
            System.out.println(what + " -> " + call.call());
        } catch (Throwable e) {
            System.out.println(what + " !! " + e);
        }
    }

    static LogRecord record(Level level, String message, Object... parameters) {
        LogRecord record = new LogRecord(level, message);
        record.setInstant(Instant.ofEpochSecond(1700000000L, 123456789));
        record.setSequenceNumber(7);
        record.setThreadID(3);
        if (parameters.length != 0) record.setParameters(parameters);
        return record;
    }

    static void formatters() {
        LogRecord[] all = new LogRecord[8];
        all[0] = record(Level.WARNING, "a<b>&\u00e9 {0} {1}\n\"' \u0001 \ud83d\ude00", 1, null, "<x>");
        all[0].setLoggerName("logger");
        all[1] = record(Level.INFO, "key {0}", "p");
        all[1].setResourceBundle(new Texts());
        all[1].setResourceBundleName("a.b");
        all[1].setSourceClassName("C");
        all[2] = record(Level.INFO, "plain");
        all[2].setResourceBundle(new Texts());
        all[2].setSourceClassName("C<>");
        all[2].setSourceMethodName("<init>");
        all[3] = record(Level.INFO, "missing {0}", 1234567.891);
        all[3].setResourceBundle(new Texts());
        all[4] = record(Level.FINE, null);
        all[5] = record(Level.INFO, "{x} {1} it's {0}", "p");
        all[6] = record(Level.INFO, "{0", "p");
        all[7] = record(Level.SEVERE, "thrown {0");
        all[7].setThrown(new RuntimeException("bo<om", new Error()) {
            @Override
            public StackTraceElement[] getStackTrace() {
                return new StackTraceElement[] {new StackTraceElement("A<", "m&", "A.java", 5), new StackTraceElement("B", "m", null, -2)};
            }

            @Override
            public void printStackTrace(java.io.PrintWriter to) {
                to.println("trace");
            }
        });
        Formatter xml = new XMLFormatter();
        Formatter simple = new SimpleFormatter();
        for (LogRecord record : all) {
            System.out.print(xml.format(record));
            System.out.print(simple.format(record));
        }
        System.out.println("[" + simple.getHead(null) + simple.getTail(null) + "]");
        System.out.println(xml.getHead(new StreamHandler()) + xml.getTail(null));
        System.setProperty("java.util.logging.SimpleFormatter.format", "[%1$tF %2$s|%3$s|%4$s|%5$s|%6$s]%n");
        simple = new SimpleFormatter();
        System.out.print(simple.format(all[0]) + simple.format(all[7]));
        System.setProperty("java.util.logging.SimpleFormatter.format", "%q");
        System.out.print(new SimpleFormatter().format(all[2]));
        System.clearProperty("java.util.logging.SimpleFormatter.format");
    }

    static void streams() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        StreamHandler handler = new StreamHandler(bytes, new Short());
        System.out.println(handler.getLevel() + " " + handler.getEncoding() + " " + handler.getFilter() + " " + handler.isLoggable(null));
        handler.close();
        System.out.print(bytes);
        bytes.reset();
        handler = new StreamHandler(bytes, new Short());
        handler.publish(record(Level.INFO, "one"));
        handler.publish(record(Level.FINE, "not this one"));
        System.out.println("before " + bytes.size());
        handler.flush();
        System.out.println("after " + bytes.size());
        handler.setEncoding("UTF-16BE");
        handler.publish(record(Level.INFO, "\u00e9"));
        handler.close();
        handler.publish(record(Level.INFO, "closed"));
        handler.close();
        for (byte b : bytes.toByteArray()) System.out.print(b + " ");
        System.out.println();
        StreamHandler none = new StreamHandler();
        none.publish(record(Level.INFO, "x"));
        none.flush();
        System.out.println(none.getFormatter().getClass().getSimpleName() + " " + none.isLoggable(record(Level.INFO, "x")));
        show("no stream", () -> new StreamHandler(null, new Short()));
        show("no formatter", () -> new StreamHandler(bytes, null));
        StreamHandler bad = new StreamHandler(new Fails(), new Short());
        show("encoding", () -> {
            bad.setEncoding("nope");
            return 1;
        });
        show("null formatter", () -> {
            bad.setFormatter(null);
            return 1;
        });
        show("null level", () -> {
            bad.setLevel(null);
            return 1;
        });
        show("null manager", () -> {
            bad.setErrorManager(null);
            return 1;
        });
        bad.setErrorManager(new Tells());
        bad.publish(record(Level.INFO, "x"));
        bad.flush();
        bad.setFormatter(new Formatter() {
            @Override
            public String format(LogRecord record) {
                throw new IllegalStateException("format");
            }
        });
        bad.publish(record(Level.INFO, "x"));
        bad.close();
    }

    static void memory() {
        Handler target = new Handler() {
            @Override
            public void publish(LogRecord record) {
                System.out.println("target " + record.getMessage());
            }

            @Override
            public void flush() {
                System.out.println("target flush");
            }

            @Override
            public void close() {
                System.out.println("target close");
            }
        };
        MemoryHandler memory = new MemoryHandler(target, 3, Level.SEVERE);
        for (int i = 0; i < 5; i++) memory.publish(record(Level.INFO, "m" + i));
        memory.push();
        memory.push();
        memory.publish(record(Level.INFO, "before"));
        memory.publish(record(Level.SEVERE, "push"));
        System.out.println(memory.getPushLevel() + " " + memory.getLevel());
        memory.setPushLevel(Level.INFO);
        memory.publish(record(Level.INFO, "now"));
        memory.flush();
        memory.close();
        System.out.println(memory.getLevel());
        memory.publish(record(Level.INFO, "late"));
        show("size", () -> new MemoryHandler(target, 0, Level.INFO));
        show("no target", () -> new MemoryHandler(null, 1, Level.INFO));
        show("no level", () -> new MemoryHandler(target, 1, null));
        show("no configuration", () -> new MemoryHandler());
    }

    static void sockets() throws Exception {
        show("nothing", () -> new SocketHandler());
        show("port", () -> new SocketHandler("localhost", 0));
        show("host", () -> new SocketHandler(null, 9));
        show("range", () -> new SocketHandler("localhost", 70000));
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            SocketHandler handler = new SocketHandler(server.getInetAddress().getHostAddress(), server.getLocalPort());
            System.out.println(handler.getLevel() + " " + handler.getFormatter().getClass().getSimpleName());
            handler.setFormatter(new Short());
            try (Socket socket = server.accept(); InputStream in = socket.getInputStream()) {
                handler.publish(record(Level.INFO, "over the net"));
                byte[] some = new byte[100];
                System.out.print(new String(some, 0, in.readNBytes(some, 0, 23)));
                handler.close();
                System.out.print(new String(in.readAllBytes()));
            }
        }
    }

    static void console() {
        PrintStream error = System.err;
        ByteArrayOutputStream log = new ByteArrayOutputStream();
        System.setErr(new PrintStream(log, true));
        Handler handler = new ConsoleHandler();
        handler.setFormatter(new Short());
        new ErrorManager().error("message", new Exception("X") {
            @Override
            public void printStackTrace() {
                System.err.println("trace");
            }
        }, ErrorManager.CLOSE_FAILURE);
        ErrorManager once = new ErrorManager();
        once.error(null, null, 4);
        once.error("again", null, 4);
        System.setErr(error);
        handler.publish(record(Level.INFO, "x"));
        handler.publish(record(Level.CONFIG, "y"));
        handler.close();
        handler.publish(record(Level.INFO, "z"));
        System.out.print(log);
        System.out.println(handler.getLevel());
    }

    public static void main(String[] args) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"));
        formatters();
        streams();
        memory();
        sockets();
        console();
        // Closed at the end, which writes the tail.
        StreamHandler last = new StreamHandler(System.out, new Short());
        Logger.getLogger("last").addHandler(last);
        Logger.getLogger("last").setUseParentHandlers(false);
        Logger.getLogger("last").info("last");
    }
}
