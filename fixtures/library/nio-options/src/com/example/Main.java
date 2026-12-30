package com.example;

import java.io.*; import java.nio.charset.*; import java.nio.file.*; import java.nio.file.attribute.*; import java.util.*; import java.util.stream.*;

public class Main {
    interface C { Object get() throws Exception; }
    static String show(Object o) { return o instanceof byte[] ? Arrays.toString((byte[]) o) : o instanceof Stream ? sorted((Stream<?>) o) : String.valueOf(o); }
    static String sorted(Stream<?> s) { try (Stream<?> t = s) { return t.map(String::valueOf).sorted().collect(Collectors.joining(",", "{", "}")); } }
    static void t(String n, C c) { try { System.out.println(own(n + ": " + show(c.get()))); } catch (Throwable e) { System.out.println(own(n + " ! " + e + " / " + e.getCause())); } }
    static class V implements FileVisitor<Path> {
        final StringBuilder b = new StringBuilder(); final String at, what; final FileVisitResult r;
        V(String at, String what, FileVisitResult r) { this.at = at; this.what = what; this.r = r; }
        FileVisitResult say(String k, Path p, Object x) { b.append(k).append(p).append(x == null ? "" : "(" + x + ")").append(' '); return k.equals(what) && p.endsWith(at) ? r : FileVisitResult.CONTINUE; }
        public FileVisitResult preVisitDirectory(Path p, BasicFileAttributes a) { return say("<", p, a.isDirectory() ? null : "no"); }
        public FileVisitResult postVisitDirectory(Path p, IOException e) { return say(">", p, e); }
        public FileVisitResult visitFile(Path p, BasicFileAttributes a) { return say("-", p, a.isSymbolicLink() ? "link" : a.isDirectory() ? "dir" : a.size()); }
        public FileVisitResult visitFileFailed(Path p, IOException e) { return say("!", p, e); }
    }
    static final Path DIR = directory();
    static Path directory() {
        try { return Files.createTempDirectory("zjar"); } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    static void clear() throws IOException {
        Files.walkFileTree(DIR, new SimpleFileVisitor<Path>() {
            public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException { Files.delete(f); return FileVisitResult.CONTINUE; }
            public FileVisitResult postVisitDirectory(Path f, IOException e) throws IOException { Files.delete(f); return FileVisitResult.CONTINUE; }
        });
    }
    /** In a new directory, which is not in what is printed. */
    static Path p(String s) { return s.startsWith("/") ? Path.of(s) : DIR.resolve(s); }
    static String own(String s) { return s.replace("/private" + DIR, "DIR").replace(DIR.toString(), "DIR"); }
    public static void main(String[] args) throws Exception {
        Path f = p("f.txt"), none = p("none"), d = p("d");
        Files.writeString(f, "x"); Files.createDirectory(d); Files.createFile(p("px")); Files.setPosixFilePermissions(p("px"), new HashSet<>()); Files.createSymbolicLink(p("loop"), Path.of("loop"));
        // options
        OpenOption[] ops = {StandardOpenOption.READ, StandardOpenOption.WRITE, StandardOpenOption.APPEND, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.CREATE, StandardOpenOption.CREATE_NEW, StandardOpenOption.DELETE_ON_CLOSE, StandardOpenOption.SPARSE, StandardOpenOption.SYNC, StandardOpenOption.DSYNC, LinkOption.NOFOLLOW_LINKS, null, new OpenOption() { public String toString() { return "mine"; } }};
        for (int i = -1; i < ops.length; i++) for (int j = i; j < ops.length; j++) for (String s : new String[] {"o1", "o2", "o3"}) {
            OpenOption[] o = j < 0 ? new OpenOption[0] : i < 0 ? new OpenOption[] {ops[j]} : new OpenOption[] {ops[i], ops[j]};
            Files.deleteIfExists(p("o1")); Files.deleteIfExists(p("o2")); Files.writeString(p("o1"), "12345"); Files.deleteIfExists(p("o3")); Files.createSymbolicLink(p("o3"), Path.of("o1"));
            t("in" + Arrays.toString(o) + s, () -> { try (InputStream in = Files.newInputStream(p(s), o)) { return in.readAllBytes(); } });
            t("left", () -> Files.exists(p(s)) ? Files.readString(p(s)) : "gone"); if (!Files.exists(p("o1"))) Files.writeString(p("o1"), "12345");
            t("out" + Arrays.toString(o) + s, () -> { try (OutputStream out = Files.newOutputStream(p(s), o)) { out.write('a'); out.write(new byte[] {66, 67, 68}, 1, 2); } return 1; });
            t("left", () -> Files.exists(p(s)) ? Files.readString(p(s)) : "gone");
        }
        for (String s : new String[] {"none/x", "d", "px", "loop", ""}) t("out " + s, () -> { try (OutputStream o = Files.newOutputStream(p(s))) { return "ok"; } });
        t("inrepl", () -> Files.newInputStream(f, StandardOpenOption.WRITE)); 
        clear();
    }
}
