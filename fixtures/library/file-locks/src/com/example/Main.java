package com.example;

import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.Callable;

/** Locks of parts of files, what overlaps, and what ends a lock. */
public class Main {
    static void show(String what, Callable<?> call) {
        try {
            System.out.println(what + " -> " + call.call());
        } catch (Throwable e) {
            System.out.println(what + " !! " + e);
        }
    }

    static class Own extends FileLock {
        Own(FileChannel channel, long position, long size) {
            super(channel, position, size, true);
        }

        @Override
        public boolean isValid() {
            return true;
        }

        @Override
        public void release() {
            System.out.println("released");
        }
    }

    static void overlaps(FileLock lock, long[][] parts) {
        for (long[] part : parts) System.out.print(lock.overlaps(part[0], part[1]) + " ");
        System.out.println();
    }

    static FileChannel open(Path file, StandardOpenOption... how) throws Exception {
        return FileChannel.open(file, how);
    }

    public static void main(String[] args) throws Exception {
        Path file = Files.createTempFile("zjar-locks", "");
        FileChannel both = open(file, StandardOpenOption.READ, StandardOpenOption.WRITE);
        FileChannel reads = open(file, StandardOpenOption.READ);
        FileChannel writes = open(file, StandardOpenOption.WRITE);
        FileLock whole = both.tryLock();
        System.out.println(whole + " " + whole.position() + " " + whole.size() + " " + whole.isShared() + " " + whole.isValid() + " " + (whole.channel() == both) + " " + (whole.acquiredBy() == both));
        show("again", () -> both.tryLock());
        show("other channel", () -> writes.tryLock(0, 1, false));
        show("exclusive without writing", () -> reads.tryLock());
        show("shared without reading", () -> writes.tryLock(0, 1, true));
        show("position", () -> both.tryLock(-1, 1, false));
        show("size", () -> both.tryLock(0, -1, false));
        show("sum", () -> both.tryLock(Long.MAX_VALUE, 1, false));
        show("order", () -> reads.lock(-1, 1, false));
        overlaps(whole, new long[][] {{0, 0}, {5, 1}, {Long.MAX_VALUE, 0}, {-1, 1}, {-1, 2}, {0, -1}});
        whole.release();
        System.out.println(whole);
        whole.release();
        whole.close();

        FileLock part = both.lock(10, 5, true);
        System.out.println(part);
        overlaps(part, new long[][] {{0, 10}, {0, 11}, {15, 1}, {14, 1}, {12, 0}, {10, 0}, {0, 0}, {15, 0}, {-1, 20}, {-5, 3}});
        show("empty inside", () -> both.tryLock(12, 0, true));
        show("behind", () -> both.tryLock(15, 1, true));
        show("behind that", () -> writes.tryLock(16, 4, false));
        show("before", () -> reads.tryLock(9, 1, true));
        show("over the start", () -> reads.tryLock(8, 2, true));
        both.close();
        System.out.println(part);
        show("release", () -> {
            part.release();
            return "done";
        });
        show("closed", () -> both.tryLock());
        show("closed and wrong", () -> both.lock(-1, 1, true));
        reads.close();
        System.out.println(writes.tryLock(30, 1, false));
        writes.close();

        try (FileChannel interrupted = open(file, StandardOpenOption.WRITE)) {
            Thread.currentThread().interrupt();
            show("interrupted", () -> interrupted.lock());
            System.out.println(interrupted.isOpen() + " " + Thread.interrupted());
        }
        try (FileChannel interrupted = open(file, StandardOpenOption.WRITE)) {
            Thread.currentThread().interrupt();
            show("interrupted", () -> interrupted.tryLock());
            System.out.println(interrupted.isOpen() + " " + Thread.interrupted());
        }

        try (FileChannel channel = open(file, StandardOpenOption.READ)) {
            show("no channel", () -> new Own(null, 0, 1));
            show("own", () -> {
                Own own = new Own(channel, 2, 3);
                own.close();
                return own.toString().replaceAll(".*\\[", "[");
            });
            show("own position", () -> new Own(channel, -2, 3));
            show("own overlap", () -> new Own(channel, 2, 0).overlaps(0, 3));
        }

        try (RandomAccessFile random = new RandomAccessFile(file.toFile(), "rw"); FileLock lock = random.getChannel().lock()) {
            System.out.println(lock);
        }
        Path link = file.resolveSibling(file.getFileName() + ".link");
        Files.createLink(link, file);
        try (FileChannel one = open(file, StandardOpenOption.WRITE); FileChannel other = open(link, StandardOpenOption.WRITE)) {
            FileLock lock = one.lock();
            show("other name", () -> other.lock());
            System.out.println(lock.isValid());
        }
        Files.delete(link);
        Files.delete(file);
    }
}
