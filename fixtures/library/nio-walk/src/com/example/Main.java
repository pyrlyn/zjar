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
        Path w = p("w"); for (String s : new String[] {"w/a/b", "w/c", "w/z/q/r"}) Files.createDirectories(p(s)); for (String s : new String[] {"w/a/1", "w/a/b/2", "w/c/3", "w/z/q/4", "w/z/q/r/5"}) Files.writeString(p(s), s);
        for (FileVisitResult r : FileVisitResult.values()) for (String k : new String[] {"<", ">", "-"}) for (String at : new String[] {"w", "a", "b", "c", "q", "r", "1", "3", "4", "5"}) { V v = new V(at, k, r); t("visit " + r + k + at, () -> { Files.walkFileTree(w, v); return v.b; }); }
        for (int i = 0; i < 5; i++) { int n = i; V v = new V("", "", null); t("visit " + n, () -> Files.walkFileTree(w, EnumSet.of(FileVisitOption.FOLLOW_LINKS), n, v) + " " + v.b); }
        for (String s : new String[] {"d", "none", "ln", "broken", "loop"}) for (int i = 0; i < 2; i++) { boolean fo = i == 1; V v = new V("", "", null); t("tree " + s + fo, () -> { Files.walkFileTree(p(s), fo ? Set.of(FileVisitOption.FOLLOW_LINKS) : Set.of(), 5, v); return v.b; }); }
        t("vnull", () -> Files.walkFileTree(w, new V("a", "<", null))); t("vsimple", () -> Files.walkFileTree(w, new SimpleFileVisitor<Path>() {})); t("vsimple2", () -> Files.walkFileTree(none, new SimpleFileVisitor<Path>() {})); t("vneg", () -> Files.walkFileTree(w, Set.of(), -1, new SimpleFileVisitor<Path>() {})); t("vn", () -> Files.walkFileTree(w, null));
        clear();
    }
}
