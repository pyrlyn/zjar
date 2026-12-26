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
        FileAttribute<Set<PosixFilePermission>> x = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"));
        Path w = p("w"); Files.createDirectories(p("w/a")); Files.createDirectories(p("w/z/q")); Files.writeString(p("w/z/1"), "1"); Files.write(p("b1"), new byte[5]);
        // streams
        Files.writeString(f, "0123456789"); InputStream in = Files.newInputStream(f);
        t("in", () -> in.available() + " " + in.read() + " " + in.skip(3) + in.read() + in.skip(-2) + in.read() + in.skip(-100) + in.read() + in.skip(100) + in.read() + in.available() + in.markSupported()); t("in2", () -> in.skip(-3) + " " + in.read(new byte[5], 1, 4) + in.read(new byte[5]) + in.read(new byte[0])); t("in3", () -> in.read(new byte[2], 1, 2)); t("in4", () -> in.read(null)); t("mark", () -> { in.reset(); return 1; });
        in.close(); in.close(); t("cl", in::read); t("cl2", in::available); t("cl3", () -> in.skip(1)); t("cl4", () -> in.read(new byte[0])); t("cl5", () -> in.skip(0)); t("cl6", () -> in.readAllBytes());
        OutputStream out = Files.newOutputStream(p("out")); t("out", () -> { out.write(5); out.write(new byte[0]); out.flush(); return Files.size(p("out")); }); t("out2", () -> { out.write(new byte[2], 1, 2); return 1; }); t("out3", () -> { out.write(null); return 1; }); out.close(); out.close(); t("oc", () -> { out.write(1); return 1; }); t("oc2", () -> { out.write(new byte[0]); return 1; }); t("oc3", () -> { out.flush(); return 1; });
        // directory streams
        for (String g : new String[] {"*", "*.txt", "{b1,b2,c}", "[", "?", "d", ""}) t("ds " + g, () -> { List<String> l = new ArrayList<>(); try (DirectoryStream<Path> s = Files.newDirectoryStream(p(""), g)) { for (Path q : s) if (!q.toString().startsWith("k")) l.add(q.toString()); } Collections.sort(l); return l; });
        t("dsn", () -> Files.newDirectoryStream(none)); t("dsf", () -> Files.newDirectoryStream(f)); t("dsf2", () -> Files.newDirectoryStream(f, "*.x")); t("dsnull", () -> Files.newDirectoryStream(d, (String) null)); t("dsnull2", () -> Files.newDirectoryStream(d, (DirectoryStream.Filter<Path>) null));
        t("dsthrow", () -> { for (Path q : Files.newDirectoryStream(d, z -> { throw new IOException("bad " + z.getNameCount()); })) return q; return 0; });
        DirectoryStream<Path> s = Files.newDirectoryStream(p("w")); Iterator<Path> it = s.iterator(); t("it", s::iterator); t("it2", it::hasNext); t("itr", () -> { it.remove(); return 1; }); s.close(); s.close(); t("it3", () -> it.next() != null); t("it4", it::next); t("it5", it::hasNext); t("it6", s::iterator);
        Stream<Path> ls = Files.list(w); ls.close(); t("ls", ls::count); t("lsc", () -> { Stream<Path> q = Files.walk(w); Iterator<Path> i = q.iterator(); i.next(); q.close(); return i.next(); }); t("lsc2", () -> { Stream<Path> q = Files.list(w); Iterator<Path> i = q.iterator(); q.close(); return i.hasNext(); }); t("lines closed", () -> { Stream<String> q = Files.lines(f); Iterator<String> i = q.iterator(); q.close(); return i.hasNext(); });
        // temporary files
        t("tmp", () -> { Path q = Files.createTempFile(p("d"), "pre", ".x"); String r = q.getParent() + " " + q.getFileName().toString().startsWith("pre") + q.toString().endsWith(".x") + PosixFilePermissions.toString(Files.getPosixFilePermissions(q)) + Files.size(q); Files.delete(q); return r; }); t("tmp2", () -> { Path q = Files.createTempFile(null, null); String r = q.getParent().equals(p(System.getProperty("java.io.tmpdir"))) + " " + q.toString().endsWith(".tmp") + q.isAbsolute(); Files.delete(q); return r; }); t("tmp3", () -> { Path q = Files.createTempDirectory("x"); String r = q.getParent().equals(p(System.getProperty("java.io.tmpdir"))) + PosixFilePermissions.toString(Files.getPosixFilePermissions(q)); Files.delete(q); return r; }); t("tmp4", () -> { Path q = Files.createTempDirectory(p("d"), null, x); Files.delete(q); return q.getNameCount(); }); t("tmp5", () -> Files.createTempFile("a/b", "")); t("tmp6", () -> { try { return Files.createTempFile(none, "a", ""); } catch (NoSuchFileException e) { return e.getFile().startsWith(none + "/a"); } }); t("tmp7", () -> Files.createTempFile((Path) null, "a", "")); t("tmp8", () -> { try { return Files.createTempFile("a", "\0"); } catch (InvalidPathException e) { return e.getReason() + e.getIndex(); } }); t("tmp9", () -> Files.createTempDirectory(p("d"), "/"));
        // the rest
        t("cin", () -> Files.copy(new ByteArrayInputStream(new byte[] {1, 2}), p("ci")) + show(Files.readAllBytes(p("ci")))); t("cin2", () -> Files.copy(new ByteArrayInputStream(new byte[3]), p("ci"))); t("cin3", () -> Files.copy(new ByteArrayInputStream(new byte[3]), p("ci"), StandardCopyOption.REPLACE_EXISTING)); t("cin4", () -> Files.copy(new ByteArrayInputStream(new byte[3]), p("ci"), StandardCopyOption.COPY_ATTRIBUTES)); t("cin5", () -> Files.copy(new ByteArrayInputStream(new byte[3]), p("ci"), (CopyOption) null)); t("cin6", () -> Files.copy((InputStream) null, p("ci"))); t("cin7", () -> Files.copy(new ByteArrayInputStream(new byte[3]), p("d"), StandardCopyOption.REPLACE_EXISTING)); t("cout", () -> { ByteArrayOutputStream b = new ByteArrayOutputStream(); return Files.copy(p("ci"), b) + " " + b.size(); }); t("cout2", () -> Files.copy(none, new ByteArrayOutputStream())); t("cout3", () -> Files.copy(f, (OutputStream) null)); t("cout4", () -> Files.copy(d, new ByteArrayOutputStream()));
        t("w1", () -> Files.write(p("w1"), List.of("a", "\u00e9", ""))); t("w1r", () -> Files.readAllBytes(p("w1"))); t("w2", () -> Files.write(p("w1"), List.of("b"), StandardCharsets.UTF_16LE, StandardOpenOption.APPEND)); t("w2r", () -> Files.readAllBytes(p("w1"))); t("w3", () -> Files.write(p("w1"), (byte[]) null)); t("w4", () -> Files.write(p("w1"), Arrays.asList("a", null))); t("w4r", () -> Files.readString(p("w1"))); t("w5", () -> Files.writeString(p("w1"), null)); t("w6", () -> Files.writeString(p("w1"), new StringBuilder("sb"), StandardCharsets.UTF_16)); t("w6r", () -> Files.readString(p("w1"), StandardCharsets.UTF_16)); t("w7", () -> Files.readString(p("w1"))); t("w8", () -> Files.writeString(p("w1"), "a", (Charset) null)); t("w9", () -> Files.write(p("w1"), (Iterable<String>) null)); t("w10", () -> Files.write(p("w1"), new byte[0], StandardOpenOption.READ)); t("w11", () -> Files.writeString(p("w1"), "z", StandardOpenOption.CREATE_NEW)); t("w12", () -> Files.readString(p("w1"), null));
        t("br", () -> { try (BufferedReader r = Files.newBufferedReader(f)) { return r.readLine(); } }); t("bw", () -> { try (BufferedWriter r = Files.newBufferedWriter(p("bw"), StandardCharsets.ISO_8859_1)) { r.write("\u00e9x"); } return Files.readAllBytes(p("bw")); }); t("brn", () -> Files.newBufferedReader(none)); t("brn2", () -> Files.newBufferedReader(f, null)); t("rb", () -> Files.readString(p("bw"))); t("rbl", () -> Files.readAllLines(p("bw"))); t("rbs", () -> Files.lines(p("bw"))); t("rbd", () -> Files.readString(d)); t("rbn", () -> Files.lines(none));
        t("null", () -> Files.exists(null)); t("null2", () -> Files.size(null)); t("null3", () -> Files.copy(f, (Path) null)); t("null4", () -> Files.move(null, f)); t("null5", () -> Files.readAttributes(f, (Class<BasicFileAttributes>) null)); t("null6", () -> Files.readString(null)); t("null7", () -> Files.isDirectory(f, (LinkOption) null)); t("null8", () -> Files.createSymbolicLink(p("q"), null));
        // names that are not ASCII
        t("uni", () -> Files.writeString(p("\u00e9\u00fc.txt"), "u")); t("uni2", () -> Files.exists(p("e\u0301u\u0308.txt"))); t("uni3", () -> { List<String> l = new ArrayList<>(); try (DirectoryStream<Path> q = Files.newDirectoryStream(p(""), "*\u00fc*")) { for (Path z : q) l.add(z + " " + z.toString().length() + z.equals(p("\u00e9\u00fc.txt"))); } return l; }); t("uni4", () -> p("\u00e9\u00fc.txt").toRealPath().getFileName().toString().length()); t("uni5", () -> Files.createSymbolicLink(p("ul"), Path.of("\u00e9\u00fc.txt"))); t("uni6", () -> Files.readSymbolicLink(p("ul")).toString().length() + " " + Files.readString(p("ul"))); t("uni7", () -> Arrays.stream(new File(".").list()).filter(z -> z.endsWith("\u00fc.txt")).map(String::length).collect(Collectors.toList()));
        t("scan", () -> { try (Scanner z = new Scanner(p("f.txt"))) { return z.next(); } }); t("scan2", () -> { try (Scanner z = new Scanner(p("w1"), "UTF-16")) { return z.next(); } }); t("scan3", () -> { try (Scanner z = new Scanner(p("w1"), StandardCharsets.UTF_16)) { return z.next(); } }); t("scan4", () -> new Scanner(none)); t("scan5", () -> new Scanner(f, "x-no")); t("scan6", () -> new Scanner((Path) null)); t("file", () -> new File("d/../f.txt").toPath() + " " + new File("").toPath() + f.toFile().equals(new File("f.txt"))); t("abs", () -> Files.exists(f.toAbsolutePath())); t("doc", () -> f.toRealPath().toString().endsWith("/f.txt")); t("doe", () -> Files.deleteIfExists(p("hard")));
        clear();
    }
}
