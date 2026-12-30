package com.example;

import java.io.*; import java.nio.file.*; import java.util.*;
/** Paths without files. */
public class Main {
    interface C { Object get() throws Exception; }
    static void t(String n, C c) { try { System.out.println(n + ": " + c.get()); } catch (Throwable e) { System.out.println(n + " ! " + e); } }
    static String all(Path p) { StringBuilder b = new StringBuilder(); for (Path q : p) b.append('<').append(q).append('>'); return b.toString(); }
    public static void main(String[] a) {
        String[] texts = {"", "/", "a", "/a", "a/b", "/a/b", "a/b/c", "/a/b/c", ".", "..", "./a", "../a", "a/..", "a/../b", "/..", "/../a", "/a/..", "/a/../..", "a/./b", "a/../..", "../..", "../../a", "a//b/", "//", "///a//", "a/b/../../c", "/a/./b/.", ".a", "a.b", "b", "/b", "\u00e9", "/\u00e9/x", "e\u0301", "\u212b", "x\ud83d\ude00y", "\uac00", "\u0080", "a b", "a\nb"};
        Path[] paths = new Path[texts.length];
        for (int i = 0; i < texts.length; i++) {
            Path p = paths[i] = Path.of(texts[i]);
            System.out.println("[" + texts[i] + "] " + p + " " + p.isAbsolute() + " " + p.getRoot() + " " + p.getFileName() + " " + p.getParent() + " " + p.getNameCount() + " " + all(p) + " " + p.normalize() + " " + p.hashCode() + " " + p.toString().length() + " " + p.toFile() + " " + p.toFile().toPath().equals(p));
            for (int j = -1; j < 5; j++) { int k = j; t(" name " + j, () -> p.getName(k)); for (int m = -1; m < 5; m++) { int n = m; t(" sub " + j + " " + m, () -> p.subpath(k, n)); } }
        }
        for (Path p : paths) for (Path q : paths) {
            System.out.println("[" + p + "] [" + q + "] " + p.startsWith(q) + p.endsWith(q) + " " + p.resolve(q) + " " + p.resolveSibling(q) + " " + Integer.signum(p.compareTo(q)) + p.compareTo(q) + " " + p.equals(q) + " " + p.startsWith(q.toString()) + p.endsWith(q.toString()) + " " + p.resolve(q.toString()) + " " + p.resolveSibling(q.toString()));
            t(" rel", () -> p.relativize(q));
        }
        Random r = new Random(5);
        String[] parts = {"a", "b", "..", ".", "c", "/", "", "a"};
        for (int i = 0; i < 1000; i++) {
            StringBuilder x = new StringBuilder(r.nextInt(3) == 0 ? "/" : ""), y = new StringBuilder(r.nextInt(3) == 0 ? "/" : "");
            for (int n = r.nextInt(6); n > 0; n--) x.append(parts[r.nextInt(8)]).append(r.nextInt(6) == 0 ? "" : "/");
            for (int n = r.nextInt(6); n > 0; n--) y.append(parts[r.nextInt(8)]).append(r.nextInt(6) == 0 ? "" : "/");
            Path p = Path.of(x.toString()), q = Path.of(y.toString());
            System.out.println(p + " | " + q + " | " + p.normalize() + " | " + p.startsWith(q) + p.endsWith(q));
            t(" rel", () -> p.relativize(q));
        }
        Path p = Path.of("/a/b"); Path none = null; String no = null; String[] nos = null;
        t("nul", () -> Path.of("a\0b")); t("half", () -> Path.of("a\ud800b")); t("half2", () -> Path.of("\udc00")); t("nul2", () -> Path.of("\u00e9//\0"));
        t("null", () -> Path.of((String) null)); t("null2", () -> Path.of("a", no)); t("null3", () -> Path.of("a", nos)); t("get", () -> Paths.get("x", "", "y/", "/z")); t("get2", () -> Paths.get("", "x")); t("get3", () -> Paths.get("", "", "")); t("get4", () -> Paths.get("/", "x"));
        t("res", () -> p.resolve(none)); t("res2", () -> p.resolve(no)); t("sib", () -> p.resolveSibling(none)); t("sib2", () -> p.resolveSibling(no)); t("rel", () -> p.relativize(none)); t("sw", () -> p.startsWith(none)); t("ew", () -> p.endsWith(none)); t("sw2", () -> p.startsWith(no)); t("cmp", () -> p.compareTo(none)); t("eq", () -> p.equals(none)); t("eq2", () -> p.equals("/a/b"));
        t("abs", () -> Path.of("x/../y").toAbsolutePath().endsWith("x/../y")); t("abs2", () -> Path.of("").toAbsolutePath().equals(Path.of(System.getProperty("user.dir")))); t("abs3", () -> p.toAbsolutePath() == p);
        Iterator<Path> it = p.iterator(); it.next(); it.next(); t("it", it::next); t("rm", () -> { it.remove(); return 1; });
        FileSystem f = FileSystems.getDefault(); t("fs", () -> f.getSeparator() + f.isOpen() + f.isReadOnly() + f.getRootDirectories().iterator().next() + (f == p.getFileSystem()) + new TreeSet<>(f.supportedFileAttributeViews())); t("close", () -> { f.close(); return 1; });
        String[] globs = {"*", "**", "*.java", "*.{java,class}", "a?c", "[a-c]x", "[!a-c]x", "[^a]x", "[-a]x", "[!-a]x", "a\\*b", "{a,b,}", "{a", "a}", "[", "[a", "[a-", "[a-]", "[c-a]", "[--a]", "[a-c-e]", "[/]", "[a/b]", "\\", "a\\", "{a,{b}}", "", "/a/**", "**/b", "/a/*/c", "*b*", "[*]", "[\\]", "[\\]]", "[[]", "[]a]", "[a&&b]", "[&&]", "(a|b)+$^.", "\u00e9*", "a,b", "!a", "[!]", "{}", "{,}", "[a-b", "[]", "[!/]", "[.]a", ".*", "*.*", "{*.a,b?}", "a{b,c}d{e,f}", "[a-z]*[0-9]", "@%~#=+", "\\\\", "\\a", "x\\{"};
        String[] names = {"", "a", "b", "ab", "abc", "a/c", "/a/b", "/a/b/c", "/a/b/b/c", "x.java", "d/x.java", "x.class", "ax", "dx", "^x", "-x", "a*b", "a}", "{a", "*", "\\", "[", "]", "&", "a,b", "\u00e9t", "!a", "!", ".a", "a.b", "x.a", "abde", "acdf", "q7", "@%~#=+", "(a|b)+$^.", "\n", "a\nb", "-", "x{", "/", "a]", "]a]", "&&]", "b]"};
        for (String g : globs) for (String kind : new String[] {"glob:", "GLOB:", "regex:"}) t(kind + g, () -> { PathMatcher m = f.getPathMatcher(kind + g); StringBuilder b = new StringBuilder(); for (String n : names) if (m.matches(Path.of(n))) b.append('<').append(n).append('>'); return b; });
        for (String s : new String[] {"", ":", "x", "x:y", ":a", "glob:", "regex:", "regex"}) t("matcher " + s, () -> f.getPathMatcher(s).matches(Path.of("")));
        for (Exception e : new Exception[] {new FileSystemException("a"), new FileSystemException("a", "b", "c"), new FileSystemException(null, "b", null), new FileSystemException(null, null, "c"), new FileSystemException(null), new FileSystemException("a", null, "c"), new NoSuchFileException("a", "b", "c"), new InvalidPathException("a", "b", 3), new InvalidPathException("a", "b"), new NotLinkException("x"), new AtomicMoveNotSupportedException("a", "b", "c"), new DirectoryNotEmptyException("d"), new FileSystemLoopException("l"), new DirectoryIteratorException(new IOException("x")), new ProviderMismatchException("m"), new ClosedDirectoryStreamException()}) System.out.println(e + " " + e.getCause());
        t("inv", () -> new InvalidPathException(null, "b")); t("inv2", () -> new InvalidPathException("a", null)); t("inv3", () -> new InvalidPathException("a", "b", -2)); t("dir", () -> new DirectoryIteratorException(null));
    }
}
