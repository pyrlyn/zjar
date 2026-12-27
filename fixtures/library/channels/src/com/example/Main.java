package com.example;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.*;

/** Random calls on channels of files, on those of streams, and on the streams of channels. */
public class Main {
    interface Act { Object run() throws Exception; }

    static final Random random = new Random(23);
    static Path directory;

    static void show(String name, Act act) {
        try {
            System.out.println(name + " " + act.run());
        } catch (Exception e) {
            System.out.println(name + " " + clean(e.toString()));
        }
    }

    static String clean(String text) {
        return text.replace(directory.toString(), "DIR");
    }

    static ByteBuffer buffer() {
        byte[] bytes = new byte[random.nextInt(12)];
        random.nextBytes(bytes);
        ByteBuffer b = random.nextInt(4) == 0 ? ByteBuffer.allocateDirect(bytes.length).put(bytes).flip() : ByteBuffer.wrap(bytes);
        b.position(random.nextInt(bytes.length + 1));
        return random.nextInt(9) == 0 ? b.asReadOnlyBuffer() : random.nextInt(4) == 0 ? b.slice() : b;
    }

    static String shown(ByteBuffer... all) {
        StringBuilder text = new StringBuilder();
        for (ByteBuffer b : all) {
            text.append(b.position()).append('/').append(b.limit()).append('[');
            for (int i = 0; i < b.limit(); i++) text.append(b.get(i)).append(',');
            text.append(']');
        }
        return text.toString();
    }

    static long place() {
        return random.nextInt(15) == 0 ? -1 : random.nextInt(60);
    }

    static Object step(FileChannel c, FileChannel other) throws IOException {
        ByteBuffer b = buffer();
        ByteBuffer[] some = {b, buffer(), buffer()};
        long at = place(), count = place();
        switch (random.nextInt(16)) {
            case 0: case 1: return c.read(b) + shown(b);
            case 2: case 3: case 4: return c.write(b) + shown(b);
            case 5: return c.read(b, at) + shown(b);
            case 6: return c.write(b, at) + shown(b);
            case 7: return c.read(some) + shown(some);
            case 8: return c.write(some) + shown(some);
            case 9: return c.write(some, random.nextInt(4), random.nextInt(4)) + shown(some);
            case 10: return c.position(at) == c;
            case 11: return c.position() + " " + c.size();
            case 12: return c.truncate(at) == c;
            case 13: return c.transferTo(at, count, other) + " " + other.position();
            case 14: return c.transferFrom(other, at, count) + " " + other.position();
            default: c.force(true); return c.isOpen();
        }
    }

    static void random() throws IOException {
        int all = 0;
        for (int round = 0; round < 60; round++) {
            Path a = directory.resolve("a" + round), b = directory.resolve("b" + round);
            Files.write(b, new byte[random.nextInt(30)]);
            FileChannel[] its = {
                FileChannel.open(a, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE),
                new RandomAccessFile(b.toFile(), "rw").getChannel(),
                new FileOutputStream(a.toFile(), true).getChannel(),
                new FileInputStream(b.toFile()).getChannel(),
                new RandomAccessFile(a.toFile(), "r").getChannel(),
                (FileChannel) Files.newByteChannel(a, StandardOpenOption.APPEND),
            };
            StringBuilder log = new StringBuilder();
            for (int i = 0; i < 60; i++) {
                int which = random.nextInt(its.length);
                Object result;
                try {
                    // A file that is copied to itself may do so in other parts.
                    result = step(its[which], its[which == 1 || which == 3 ? 0 : 1 + 2 * random.nextInt(2)]);
                } catch (IllegalArgumentException | IllegalStateException | IndexOutOfBoundsException | IOException e) {
                    result = e;
                }
                log.append(which).append(' ').append(result).append('\n');
                if (random.nextInt(100) == 0) its[which].close();
            }
            for (FileChannel c : its) c.close();
            log.append(Arrays.toString(Files.readAllBytes(a))).append(Arrays.toString(Files.readAllBytes(b)));
            all = all * 31 + clean(log.toString()).hashCode();
            if (round < 2) System.out.println(clean(log.toString()));
        }
        System.out.println(all);
    }

    static void options() {
        Path there = directory.resolve("there"), none = directory.resolve("none");
        StandardOpenOption[] all = StandardOpenOption.values();
        for (int set = 0; set < 1 << 7; set++) {
            // The last three are SPARSE, SYNC and DSYNC.
            List<OpenOption> options = new ArrayList<>();
            for (int i = 0; i < 7; i++) if ((set >> i & 1) != 0) options.add(all[i]);
            for (Path path : new Path[] {there, none}) {
                show(options + " " + path.getFileName(), () -> {
                    Files.write(there, new byte[] {1, 2, 3});
                    Files.deleteIfExists(none);
                    try (SeekableByteChannel c = Files.newByteChannel(path, new HashSet<>(options))) {
                        String text = c.size() + " " + c.position();
                        try {
                            text += c.write(ByteBuffer.wrap(new byte[] {4, 5}));
                        } catch (NonWritableChannelException e) {
                            text += e;
                        }
                        try {
                            text += c.position(1).read(ByteBuffer.allocate(4));
                        } catch (NonReadableChannelException e) {
                            text += e;
                        }
                        return text;
                    }
                });
            }
        }
        show("null", () -> Files.newByteChannel(there, (OpenOption) null));
        show("mode", () -> {
            Files.newByteChannel(none, Set.of(StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))).close();
            return PosixFilePermissions.toString(Files.getPosixFilePermissions(none));
        });
        show("directory", () -> FileChannel.open(directory).size() >= 0);
        show("directory to write", () -> FileChannel.open(directory, StandardOpenOption.WRITE));
    }

    static void streams() throws IOException {
        Path file = directory.resolve("streams");
        Files.writeString(file, "first line\nsecond \u20AC line\n");
        FileInputStream in = new FileInputStream(file.toFile());
        FileChannel its = in.getChannel();
        System.out.println(its == in.getChannel());
        System.out.println(in.read() + " " + its.position());
        its.position(6);
        System.out.println(in.read() + " " + in.available());
        show("no write", () -> its.write(ByteBuffer.allocate(1)));
        its.close();
        show("closed", in::read);
        show("closed", its::size);
        show("closed", () -> in.getChannel().isOpen());
        RandomAccessFile both = new RandomAccessFile(file.toFile(), "rw");
        FileChannel same = both.getChannel();
        both.close();
        System.out.println(same.isOpen());
        show("closed", same::position);
        show("late", () -> both.getChannel().isOpen());
        show("late", () -> both.getChannel().position());

        try (BufferedReader reader = new BufferedReader(Channels.newReader(FileChannel.open(file), StandardCharsets.UTF_8))) {
            System.out.println(reader.readLine() + "|" + reader.readLine() + "|" + reader.readLine());
        }
        InputStream over = Channels.newInputStream(FileChannel.open(file));
        System.out.println(over.available() + " " + over.skip(5) + " " + over.read() + " " + over.skip(-3) + " " + over.skip(100) + " " + over.read() + over.available());
        System.out.println(over.skip(-100));
        System.out.println(new String(over.readAllBytes(), StandardCharsets.UTF_8));
        over.close();
        show("closed", over::read);
        show("closed", over::available);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        WritableByteChannel out = Channels.newChannel(bytes);
        System.out.println(out.write(StandardCharsets.UTF_8.encode("some text")) + " " + bytes);
        try (Writer writer = Channels.newWriter(out, "UTF-16")) {
            writer.write("more");
        }
        System.out.println(Arrays.toString(bytes.toByteArray()) + out.isOpen());
        show("closed", () -> out.write(ByteBuffer.allocate(1)));
        ReadableByteChannel from = Channels.newChannel(new ByteArrayInputStream(new byte[20000]));
        ByteBuffer large = ByteBuffer.allocate(30000);
        System.out.println(from.read(large) + " " + from.read(large) + " " + large);
        show("read only", () -> from.read(ByteBuffer.allocate(1).asReadOnlyBuffer()));
        try (FileChannel to = FileChannel.open(file, StandardOpenOption.WRITE, StandardOpenOption.READ)) {
            System.out.println(to.transferFrom(Channels.newChannel(new ByteArrayInputStream(new byte[20000])), 3, 50000) + " " + to.size() + " " + to.position());
            ByteArrayOutputStream copy = new ByteArrayOutputStream();
            System.out.println(to.transferTo(1, Long.MAX_VALUE, Channels.newChannel(copy)) + " " + copy.size());
        }
        System.out.println(Channels.newChannel(new FileInputStream(file.toFile())) instanceof FileChannel);
        System.out.println(Channels.newChannel(new FileOutputStream(file.toFile())) instanceof FileChannel);
        show("null", () -> Channels.newInputStream((ReadableByteChannel) null));
        show("null", () -> Channels.newReader(from, (String) null));
        OutputStream printed = Channels.newOutputStream(Channels.newChannel(System.out));
        printed.write("printed\n".getBytes());
        FileChannel error = new FileOutputStream(FileDescriptor.out).getChannel();
        error.write(ByteBuffer.wrap("written\n".getBytes()));
    }

    static void interrupted() throws IOException {
        Path file = directory.resolve("interrupted");
        Files.write(file, new byte[5]);
        FileChannel c = FileChannel.open(file);
        Thread.currentThread().interrupt();
        show("interrupted", () -> c.read(ByteBuffer.allocate(2)));
        System.out.println(c.isOpen() + " " + Thread.interrupted());
        show("closed", c::size);
    }

    public static void main(String[] args) throws IOException {
        directory = Files.createTempDirectory("channels");
        try {
            options();
            random();
            streams();
            interrupted();
        } finally {
            try (DirectoryStream<Path> all = Files.newDirectoryStream(directory)) {
                for (Path path : all) Files.delete(path);
            }
            Files.delete(directory);
        }
    }
}
