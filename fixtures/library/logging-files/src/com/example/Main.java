package com.example;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.logging.FileHandler;
import java.util.logging.Formatter;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** Patterns, locks, rotation and appending of `FileHandler`. */
public class Main {
    static class Short extends Formatter {
        @Override
        public String format(LogRecord record) {
            return record.getMessage() + "\n";
        }

        @Override
        public String getHead(java.util.logging.Handler handler) {
            return "head\n";
        }

        @Override
        public String getTail(java.util.logging.Handler handler) {
            return "tail\n";
        }
    }

    static Path place;

    static void show(String what, Callable<?> call) {
        try {
            System.out.println(what + " -> " + call.call());
        } catch (Throwable e) {
            System.out.println(what + " !! " + e.toString().replace(place.toString(), "PLACE"));
        }
    }

    static void list(String when) throws IOException {
        TreeMap<String, String> all = new TreeMap<>();
        for (File file : place.toFile().listFiles()) if (file.isFile()) all.put(file.getName(), Files.readString(file.toPath()).replace("\n", "|"));
        System.out.println(when + ": " + all);
        for (String name : all.keySet()) Files.delete(place.resolve(name));
    }

    static FileHandler shorter(FileHandler handler) {
        handler.setFormatter(new Short());
        return handler;
    }

    static void write(FileHandler handler, String... messages) {
        for (String message : messages) handler.publish(new LogRecord(Level.FINE, message));
    }

    public static void main(String[] args) throws Exception {
        place = Files.createTempDirectory("zjar-files").toRealPath();
        String at = place + "/";
        show("empty", () -> new FileHandler(""));
        show("limit", () -> new FileHandler("x", -1, 1));
        show("count", () -> new FileHandler("x", 1, 0));
        show("null", () -> new FileHandler(null));
        show("no directory", () -> new FileHandler(at + "nope/x"));
        Files.createDirectory(place.resolve("dir"));
        show("directory", () -> new FileHandler(at + "dir"));
        list("nothing");

        FileHandler first = shorter(new FileHandler(at + "a%u%%.log"));
        FileHandler second = shorter(new FileHandler(at + "a%u%%.log"));
        System.out.println(first.getLevel() + " " + first.getEncoding() + " " + new FileHandler(at + "f").getFormatter().getClass().getSimpleName());
        write(first, "one");
        write(second, "two");
        first.close();
        first.close();
        write(first, "closed");
        list("two at once");
        second.close();
        list("both closed");

        FileHandler plain = shorter(new FileHandler(at + "p"));
        FileHandler numbered = shorter(new FileHandler(at + "p"));
        plain.close();
        numbered.close();
        list("without %u");

        FileHandler rotated = shorter(new FileHandler(at + "r%g", 20, 3));
        write(rotated, "0123456789", "a", "b", "0123456789", "c", "a message longer than the limit", "d");
        rotated.close();
        list("rotated");
        FileHandler suffix = shorter(new FileHandler(at + "s.log", 5, 2));
        write(suffix, "123456", "x");
        suffix.close();
        list("without %g");

        Files.writeString(place.resolve("old"), "old\n");
        FileHandler added = shorter(new FileHandler(at + "old", true));
        write(added, "new");
        added.close();
        Files.writeString(place.resolve("gone"), "old\n");
        FileHandler replaced = shorter(new FileHandler(at + "gone", false));
        write(replaced, "new");
        replaced.close();
        Files.writeString(place.resolve("full"), "0123456789");
        FileHandler full = shorter(new FileHandler(at + "full", 12L, 1, true));
        write(full, "a", "b");
        full.close();
        list("append");

        System.setProperty("user.home", place.toString());
        FileHandler home = shorter(new FileHandler("%h/h"));
        home.close();
        FileHandler near = shorter(new FileHandler("nope/%hx%q%"));
        near.close();
        System.setProperty("java.io.tmpdir", place.toString());
        FileHandler temporary = shorter(new FileHandler("%h/x/%t//%T/t/"));
        temporary.close();
        list("places");

        // A program that ended without closing its handler leaves the file of the lock.
        Files.writeString(place.resolve("left.lck"), "");
        FileHandler left = shorter(new FileHandler(at + "left"));
        write(left, "x");
        left.close();
        list("old lock");
        try (FileChannel channel = FileChannel.open(place.resolve("held.lck"), StandardOpenOption.CREATE, StandardOpenOption.WRITE); FileLock lock = channel.lock()) {
            FileHandler other = shorter(new FileHandler(at + "held"));
            other.close();
            System.out.println(lock.isValid());
        }
        list("held lock");
        Files.createDirectory(place.resolve("taken.lck"));
        FileHandler taken = shorter(new FileHandler(at + "taken"));
        taken.close();
        list("directory as lock");

        LogManager.getLogManager().readConfiguration(new ByteArrayInputStream(("handlers=java.util.logging.FileHandler\njava.util.logging.FileHandler.pattern=%h/conf%g.log\n"
            + "java.util.logging.FileHandler.limit=30\njava.util.logging.FileHandler.count=2\njava.util.logging.FileHandler.append=true\njava.util.logging.FileHandler.level=WARNING\n"
            + "java.util.logging.FileHandler.maxLocks=1\njava.util.logging.FileHandler.encoding=UTF-16BE\njava.util.logging.FileHandler.formatter=java.util.logging.SimpleFormatter\n"
            + "java.util.logging.SimpleFormatter.format=%4$s %5$s%n\n").getBytes(StandardCharsets.ISO_8859_1)));
        Logger logger = Logger.getLogger("x");
        logger.info("not this one");
        logger.warning("w1");
        logger.warning("w2");
        show("second", () -> {
            FileHandler more = new FileHandler();
            more.close();
            return 1;
        });
        show("third", () -> {
            FileHandler more = new FileHandler(), third = new FileHandler();
            return 1;
        });
        LogManager.getLogManager().reset();
        TreeMap<String, Long> sizes = new TreeMap<>();
        for (File file : place.toFile().listFiles()) if (file.isFile()) sizes.put(file.getName(), file.length());
        System.out.println(sizes);
        for (File file : place.toFile().listFiles()) if (file.isFile()) file.delete();
        Files.delete(place.resolve("dir"));
        Files.delete(place.resolve("taken.lck"));
        Files.delete(place);
    }
}
