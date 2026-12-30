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
        t("write", () -> Files.writeString(f, "h\u00e9llo\nw\ud83d\ude00\r\nlast")); t("read", () -> Files.readString(f)); t("lines", () -> Files.readAllLines(f)); t("lines2", () -> Files.lines(f)); t("bytes", () -> Files.readAllBytes(f)); t("size", () -> Files.size(f));
        t("mk", () -> Files.createDirectory(d)); t("mk2", () -> Files.createDirectory(d)); t("mks", () -> Files.createDirectories(p("d/e/../e/f/g"))); t("mks1", () -> Files.createDirectories(d)); t("mks2", () -> Files.createDirectories(f)); t("mks3", () -> Files.createDirectories(p("f.txt/x"))); t("mks4", () -> Files.createDirectories(p("f.txt/x/y"))); t("mks5", () -> Files.createDirectories(p(""))); t("mks6", () -> Files.createDirectories(p("/"))); t("mkn", () -> Files.createDirectory(p("no/x"))); t("mke", () -> Files.createDirectory(p("")));
        t("cf", () -> Files.createFile(p("c"))); t("cf2", () -> Files.createFile(p("c"))); t("cf3", () -> Files.createFile(p("no/c"))); t("cf4", () -> Files.createFile(d));
        FileAttribute<Set<PosixFilePermission>> x = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")), y = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("r--r-----"));
        t("perm", () -> PosixFilePermissions.toString(Files.getPosixFilePermissions(Files.createFile(p("px"), x)))); t("perm2", () -> PosixFilePermissions.toString(Files.getPosixFilePermissions(Files.createDirectory(p("pd"), x, y)))); t("set", () -> Files.setPosixFilePermissions(p("px"), PosixFilePermissions.fromString("-w-------"))); t("perm3", () -> PosixFilePermissions.toString(Files.getPosixFilePermissions(p("px")))); t("rd", () -> Files.readString(p("px"))); t("isR", () -> Files.isReadable(p("px")) + " " + Files.isWritable(p("px")) + " " + Files.isExecutable(p("px")) + Files.isExecutable(d) + Files.isReadable(none)); t("perm4", () -> Files.getPosixFilePermissions(none)); t("set2", () -> Files.setPosixFilePermissions(none, new HashSet<>())); t("set3", () -> Files.setPosixFilePermissions(f, null));
        FileAttribute<String> odd = new FileAttribute<>() { public String name() { return "odd"; } public String value() { return "v"; } };
        t("odd", () -> Files.createFile(p("o"), odd)); t("odd2", () -> Files.createDirectory(p("o"), odd)); t("odd3", () -> Files.createSymbolicLink(p("o"), f, x)); t("odd4", () -> Files.createSymbolicLink(p("o"), f, odd)); t("oddn", () -> Files.createFile(p("o"), (FileAttribute<?>) null)); t("no", () -> Files.exists(p("o"), LinkOption.NOFOLLOW_LINKS));
        t("ln", () -> Files.createSymbolicLink(p("ln"), Path.of("f.txt"))); t("ln2", () -> Files.createSymbolicLink(p("ln"), Path.of("f.txt"))); t("lnd", () -> Files.createSymbolicLink(p("d/up"), Path.of(".."))); t("lnb", () -> Files.createSymbolicLink(p("broken"), Path.of("gone/x"))); t("lnl", () -> Files.createSymbolicLink(p("loop"), Path.of("loop"))); t("hard", () -> Files.createLink(p("hard"), f)); t("hard2", () -> Files.createLink(p("hard"), f)); t("hard3", () -> Files.createLink(p("h3"), none)); t("hard4", () -> Files.createLink(p("h4"), d));
        for (String l : new String[] {"ln", "d/up", "broken", "f.txt", "none", "loop", ""}) t("readlink " + l, () -> Files.readSymbolicLink(p(l)));
        for (String s : new String[] {"f.txt", "d", "ln", "d/up", "broken", "loop", "none", "f.txt/x", "", "/", "/dev/null", "px"}) {
            Path q = p(s); LinkOption n = LinkOption.NOFOLLOW_LINKS;
            t("is " + s, () -> Files.exists(q) + " " + Files.exists(q, n) + " " + Files.notExists(q) + " " + Files.notExists(q, n) + " " + Files.isDirectory(q) + " " + Files.isDirectory(q, n) + " " + Files.isRegularFile(q) + " " + Files.isRegularFile(q, n) + " " + Files.isSymbolicLink(q) + " " + Files.isHidden(q));
            t("size " + s, () -> { long z = Files.size(q); return Files.isDirectory(q) ? "dir" : z; });
            t("attr " + s, () -> { BasicFileAttributes a = Files.readAttributes(q, BasicFileAttributes.class, n); return a.isRegularFile() + " " + a.isDirectory() + a.isSymbolicLink() + a.isOther() + (a.isDirectory() ? "" : a.size()) + a.fileKey().equals(Files.readAttributes(q, PosixFileAttributes.class, n).fileKey()); });
            t("open " + s, () -> { try (InputStream in = Files.newInputStream(q)) { return s.equals("/") ? "" : in.read(); } }); t("read " + s, () -> Files.readAllBytes(q)); t("real " + s, () -> q.toRealPath().getNameCount() - p("").toRealPath().getNameCount()); t("realn " + s, () -> q.toRealPath(n).endsWith(s.isEmpty() ? q.toRealPath().getFileName() : q));
            t("list " + s, () -> { try (Stream<Path> z = Files.list(q)) { return s.startsWith("/") ? "" : sorted(z); } });
            t("walk " + s, () -> s.equals("/") ? "" : Files.walk(q)); t("walkf " + s, () -> s.equals("/") ? "" : Files.walk(q, FileVisitOption.FOLLOW_LINKS)); t("walk1 " + s, () -> s.equals("/") ? "" : Files.walk(q, 1)); t("walk0 " + s, () -> Files.walk(q, 0));
            t("find " + s, () -> s.equals("/") ? "" : Files.find(q, 9, (a, b) -> b.isRegularFile() || b.isSymbolicLink()));
        }
        t("walkn", () -> Files.walk(d, -1)); t("walkn2", () -> Files.walk(none, -1)); t("walkn3", () -> Files.find(d, 1, null)); t("walkn4", () -> Files.walk(d, (FileVisitOption) null));
        clear();
    }
}
