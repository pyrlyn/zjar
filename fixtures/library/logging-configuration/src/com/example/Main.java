package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.Logger;

/** What a configuration can say, from a file at the start and from streams later. */
public class Main {
    static void show(String what, Callable<?> call) {
        try {
            System.out.println(what + " -> " + call.call());
        } catch (Throwable e) {
            System.out.println(what + " !! " + e);
        }
    }

    static void read(String text) throws IOException {
        LogManager.getLogManager().readConfiguration(new ByteArrayInputStream(text.getBytes(StandardCharsets.ISO_8859_1)));
    }

    static void loggers(String... names) {
        for (String name : names) {
            Logger logger = Logger.getLogger(name);
            System.out.print("[" + name + "] " + logger.getLevel() + " " + logger.getUseParentHandlers());
            for (Handler handler : logger.getHandlers()) {
                System.out.print(" " + handler.getClass().getSimpleName() + " " + handler.getLevel() + " " + handler.getEncoding() + " " + handler.getFilter() + " " + (handler.getFormatter() == null ? null : handler.getFormatter().getClass().getSimpleName()));
            }
            System.out.println();
        }
    }

    public static void main(String[] args) throws Exception {
        PrintStream error = System.err;
        ByteArrayOutputStream log = new ByteArrayOutputStream();
        Path file = Files.createTempFile("zjar-logging", ".properties");
        Files.writeString(file, "handlers = java.util.logging.ConsoleHandler\n.level = CONFIG\nx.level = FINE\njava.util.logging.ConsoleHandler.level = ALL\n"
            + "java.util.logging.SimpleFormatter.format = %4$s %3$s %2$s: %5$s%6$s%n\n");
        System.setProperty("java.util.logging.config.file", file.toString());
        Logger early = Logger.getLogger("x.y");
        // The handlers of the root take the stream that is there when they are needed first.
        System.setErr(new PrintStream(log, true));
        early.fine("one");
        early.finer("two");
        Logger.getLogger("z").config("three");
        Logger.getLogger("z").fine("four");
        early.log(Level.WARNING, "five", new IllegalStateException("why"));
        System.setErr(error);
        System.out.print(log.toString().replaceAll("(?m)^\tat java\\..*\n", ""));
        loggers("", "x", "x.y", "z");

        Files.delete(file);
        LogManager manager = LogManager.getLogManager();
        show("file that is gone", () -> {
            try {
                manager.readConfiguration();
                return 1;
            } catch (IOException e) {
                return e.getClass();
            }
        });
        loggers("", "x");
        show("no stream", () -> {
            manager.readConfiguration(null);
            return 1;
        });
        loggers("", "x");
        show("bad escape", () -> {
            read("a=\\uXYZ1");
            return 1;
        });

        log.reset();
        System.setErr(new PrintStream(log, true));
        read("handlers=java.util.logging.Nope,java.util.logging.ConsoleHandler , java.util.logging.StreamHandler\n.level=BAD\nx.level=FINE\nx.y.level=bad2\nq.r.level=FINEST\n"
            + "x.y.useParentHandlers=false\nw.useParentHandlers=0\n.handlers=java.util.logging.ConsoleHandler\nq.handlers=java.util.logging.ConsoleHandler java.util.logging.ConsoleHandler\n"
            + "java.util.logging.ConsoleHandler.level=FINER\njava.util.logging.ConsoleHandler.encoding=bad\njava.util.logging.ConsoleHandler.formatter=java.util.logging.XMLFormatter\n"
            + "java.util.logging.StreamHandler.encoding=UTF-8\njava.util.logging.StreamHandler.level=nope\n");
        loggers("", "x", "x.y", "w");
        loggers("q.r.s.t");
        System.out.println(Logger.getLogger("q.r.s.t").getParent().getName() + " " + new TreeSet<>(Collections.list(manager.getLoggerNames())));
        loggers("q");
        System.setErr(error);
        TreeSet<String> lines = new TreeSet<>();
        for (String line : log.toString().split("\n")) if (!line.startsWith("\tat ")) lines.add(line);
        System.out.println(lines);

        Runnable listener = () -> System.out.println("listener");
        manager.addConfigurationListener(listener).addConfigurationListener(listener);
        Runnable fails = () -> {
            throw new IllegalStateException("L");
        };
        manager.addConfigurationListener(fails);
        show("no listener", () -> manager.addConfigurationListener(null));
        show("listeners", () -> {
            read("");
            return 1;
        });
        loggers("", "x");
        manager.removeConfigurationListener(fails);
        read(".level=SEVERE\nx.level= 850 \n");
        loggers("", "x", "x.y");
        manager.removeConfigurationListener(listener);
        manager.reset();
        System.out.println(manager.getProperty(".level"));
        loggers("", "x", "x.y");
    }
}
