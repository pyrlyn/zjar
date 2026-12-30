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
        Files.writeString(f, "h\u00e9llo"); Files.createDirectories(p("d/e/f")); Files.createSymbolicLink(p("ln"), f); Files.createSymbolicLink(p("broken"), Path.of("gone/x")); Files.createSymbolicLink(p("d/up"), Path.of("..")); Files.createSymbolicLink(p("loop"), Path.of("loop")); Files.createLink(p("hard"), f); Files.createFile(p("c"));
        Files.createDirectories(p("w/a"));
        // copy and move
        CopyOption[][] all = {{}, {StandardCopyOption.REPLACE_EXISTING}, {StandardCopyOption.COPY_ATTRIBUTES}, {StandardCopyOption.ATOMIC_MOVE}, {LinkOption.NOFOLLOW_LINKS}, {StandardCopyOption.REPLACE_EXISTING, LinkOption.NOFOLLOW_LINKS}, {null}};
        int c = 0;
        for (boolean move : new boolean[] {false, true}) for (CopyOption[] o : all) for (String from : new String[] {"file", "dir", "full", "link", "dirlink", "bad", "none"}) for (String to : new String[] {"new", "file2", "empty", "full2", "link2", "no/x", "", "file"}) {
            Path r = p("k" + c++); Files.createDirectory(r); Files.writeString(r.resolve("file"), "one"); Files.writeString(r.resolve("file2"), "two!"); Files.createDirectory(r.resolve("dir")); Files.createDirectory(r.resolve("empty")); Files.createDirectory(r.resolve("full")); Files.writeString(r.resolve("full/x"), "x"); Files.createDirectory(r.resolve("full2")); Files.writeString(r.resolve("full2/y"), "y"); Files.createSymbolicLink(r.resolve("link"), Path.of("file")); Files.createSymbolicLink(r.resolve("link2"), Path.of("file2")); Files.createSymbolicLink(r.resolve("dirlink"), Path.of("dir")); Files.createSymbolicLink(r.resolve("bad"), Path.of("gone"));
            String n = (move ? "move" : "copy") + Arrays.toString(o) + from + ">" + to;
            t(n, () -> move ? Files.move(r.resolve(from), r.resolve(to), o) : Files.copy(r.resolve(from), r.resolve(to), o));
            StringBuilder b = new StringBuilder(); try (Stream<Path> s = Files.walk(r)) { s.sorted().forEach(q -> { try { b.append(r.relativize(q)).append(Files.isSymbolicLink(q) ? "@" + Files.readSymbolicLink(q) : Files.isDirectory(q) ? "/" : "=" + Files.readString(q)).append(' '); } catch (IOException e) { b.append(e); } }); }
            System.out.println(b);
        }
        t("copyt", () -> { Files.setLastModifiedTime(f, FileTime.fromMillis(1234567890123L)); Files.setPosixFilePermissions(f, PosixFilePermissions.fromString("rw-r-x---")); Files.copy(f, p("ft"), StandardCopyOption.COPY_ATTRIBUTES); return Files.getLastModifiedTime(p("ft")) + PosixFilePermissions.toString(Files.getPosixFilePermissions(p("ft"))); });
        t("time", () -> Files.getLastModifiedTime(Files.setLastModifiedTime(f, FileTime.from(-1234567891234L, java.util.concurrent.TimeUnit.NANOSECONDS)))); t("time2", () -> Files.setLastModifiedTime(none, FileTime.fromMillis(0))); t("time3", () -> Files.getLastModifiedTime(none)); t("time4", () -> Files.setLastModifiedTime(f, null)); t("time5", () -> Files.getLastModifiedTime(Files.setLastModifiedTime(d, FileTime.fromMillis(5)))); t("time6", () -> Files.getLastModifiedTime(f).toMillis() + " " + f.toFile().lastModified()); t("times", () -> { PosixFileAttributes a = Files.readAttributes(f, PosixFileAttributes.class); return a.lastModifiedTime() + " " + a.creationTime().equals(a.lastModifiedTime()) + (a.lastAccessTime().toMillis() > 1e12) + a.permissions().size(); });
        t("del", () -> { Files.delete(p("d")); return 1; }); t("del2", () -> { Files.delete(none); return 1; }); t("del3", () -> Files.deleteIfExists(none)); t("del4", () -> Files.deleteIfExists(p("w"))); t("del5", () -> Files.deleteIfExists(p("broken"))); t("del6", () -> Files.deleteIfExists(p("f.txt/x"))); t("del7", () -> { Files.delete(p("")); return 1; });
        t("same", () -> Files.isSameFile(f, p("hard")) + " " + Files.isSameFile(f, p("./f.txt")) + Files.isSameFile(none, none) + Files.isSameFile(f, d) + Files.isSameFile(f, p("ln"))); t("same2", () -> Files.isSameFile(none, f)); t("same3", () -> Files.isSameFile(f, none)); t("same4", () -> Files.isSameFile(f, null));
        byte[] big = new byte[20000]; new Random(1).nextBytes(big); Files.write(p("b1"), big); Files.write(p("b2"), Arrays.copyOf(big, 16384)); big[9000]++; Files.write(p("b3"), big); Files.write(p("b4"), big);
        for (String a : new String[] {"b1", "b2", "b3", "b4", "c", "none", "d"}) for (String b : new String[] {"b1", "b2", "b3", "b4", "c", "none", "d"}) t("mis " + a + b, () -> Files.mismatch(p(a), p(b)));
        clear();
    }
}
