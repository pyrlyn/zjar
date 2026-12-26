package com.example;

import java.io.*; import java.util.*;
public class Main {
    static final File DIR = directory();

    static File directory() {
        try {
            File made = File.createTempFile("zjar", "");
            if (!made.delete() || !made.mkdir()) throw new IOException(made.getPath());
            return made;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void remove(File file) {
        File[] all = file.listFiles();
        if (all != null) for (File one : all) remove(one);
        file.delete();
    }

    interface C { Object get() throws Exception; }
    static void t(String n, C c) { try { Object o = c.get();
            System.out.println((n + ": " + (o instanceof Object[] ? Arrays.toString((Object[]) o) : o)).replace(DIR.getPath(), "DIR")); } catch (Throwable e) { System.out.println((n + " ! " + e + " | " + e.getCause()).replace(DIR.getPath(), "DIR")); } }
    static String[] sorted(String[] s) { if (s != null) Arrays.sort(s); return s; }
    static void write(File f, String s) throws IOException { try (FileWriter w = new FileWriter(f)) { w.write(s); } }
    static String read(File f) throws IOException { try (FileReader r = new FileReader(f)) { StringBuilder b = new StringBuilder(); int c; while ((c = r.read()) >= 0) b.append((char) c); return b.toString(); } }
    public static void main(String[] a) throws Exception {
        String cwd = System.getProperty("user.dir");
        String[] names = {"", "/", "//", "///", "a", "a/", "/a", "/a/", "a//b", "a/b/", "//a//b//", ".", "..", "./a", "a/..", "a/./b", "../x", "/..", "/../a", "/.", "a b", "\u00e9", "a\0b", ".x", "a/.x", "x.", "~", "none/deep/er"};
        for (String n : names) { File f = new File(n);
            System.out.println("[" + f + "] n=" + f.getName() + " p=" + f.getParent() + " pf=" + f.getParentFile() + " abs=" + f.isAbsolute() + " " + f.getAbsolutePath().replace(cwd, "CWD") + " " + f.getAbsoluteFile().getPath().replace(cwd, "CWD") + " h=" + f.hashCode() + " hid=" + f.isHidden() + " e=" + f.exists() + f.isFile() + f.isDirectory());
            t("canon", () -> f.getCanonicalPath().replace(new File("").getCanonicalPath(), "CWD"));
            for (String m : names) { File g = new File(n, m), h = new File(f, m); if (!g.equals(h)) System.out.println("DIFF " + n + "+" + m + " " + g + " " + h);
                System.out.print(g + "|"); } System.out.println(new File((String) null, n) + " " + new File((File) null, n)); }
        t("null", () -> new File((String) null));
        t("null", () -> new File("a", null));
        t("null", () -> new File((File) null, null));
        System.out.println(File.separator + File.separatorChar + File.pathSeparator + File.pathSeparatorChar + new File("a").compareTo(new File("b")) + new File("a").equals(null) + new File("a").equals("a"));
        File d = DIR;
        System.out.println(d.delete());
        t("mk", d::mkdir);
        t("mk", d::mkdir);
        t("mks", d::mkdirs);
        File deep = new File(d, "x/y/z");
        t("mk", deep::mkdir);
        t("mks", deep::mkdirs);
        t("mks", deep::mkdirs);
        t("mks nul", () -> new File("a\0b").mkdirs());
        t("mks ..", () -> new File(d, "p/../q").mkdirs());
        File f = new File(d, "f");
        t("new", f::createNewFile);
        t("new", f::createNewFile);
        t("new none", () -> new File("none/x").createNewFile());
        t("new dir", d::createNewFile);
        t("new nul", () -> new File("a\0").createNewFile());
        t("new empty", () -> new File("").createNewFile());
        write(f, "h\u00e9llo \ud83d\ude00\n");
        System.out.println(f.length() + " " + read(f));
        t("append", () -> { try (FileWriter w = new FileWriter(f, true)) { w.write("more"); } return read(f); });
        t("mks file", () -> new File(f, "g").mkdirs());
        t("list f", f::list);
        t("list none", () -> new File("none").list());
        t("lf none", () -> new File("none").listFiles());
        t("list nul", () -> new File("\0").list());
        t("list empty", () -> new File("").list());
        for (String n : new String[] {"b.txt", "a.txt", ".hid", "\u00e9.txt", "c d"}) write(new File(d, n), n);
        t("list", () -> sorted(d.list()));
        t("list", () -> sorted(d.list((x, n) -> n.endsWith(".txt") && x == d)));
        t("list0", () -> sorted(d.list(null)));
        t("lf", () -> { File[] l = d.listFiles(); Arrays.sort(l); return l; });
        t("lf", () -> { File[] l = d.listFiles(x -> x.isDirectory()); Arrays.sort(l); return l; });
        t("lf", () -> { File[] l = d.listFiles((x, n) -> n.length() == 1); Arrays.sort(l); return l; });
        t("lf0", () -> d.listFiles((FileFilter) null).length);
        t("lf0", () -> d.listFiles((FilenameFilter) null).length);
        t("empty", () -> deep.list().length + " " + deep.listFiles().length);
        t("raw", () -> d.list().length);
        for (File x : new File[] {f, d, new File("none"), new File("/dev/null"), new File("a\0")}) System.out.println((x == d ? 0 : x.getName().length()) + " " + x.exists() + x.isFile() + x.isDirectory() + x.canRead() + x.canWrite() + x.canExecute() + (x == d ? 0 : x.length()) + " " + (x.lastModified() > 0));
        t("lm", () -> f.setLastModified(1234567890123L) + " " + f.lastModified());
        t("lm", () -> f.setLastModified(-1));
        t("lm", () -> f.setLastModified(0) + " " + f.lastModified());
        t("lm none", () -> new File("none").setLastModified(1));
        t("lm nul", () -> new File("\0").setLastModified(1));
        t("ro", () -> f.setReadOnly() + " " + f.canWrite() + f.canRead());
        t("ro", () -> new FileOutputStream(f));
        t("w", () -> f.setWritable(true) + " " + f.canWrite());
        // The programs of the fixtures may execute no other file, so this is a directory.
        t("x", () -> deep.setExecutable(false, false) + " " + deep.canExecute());
        t("x", () -> deep.setExecutable(true) + " " + deep.canExecute());
        t("r", () -> f.setReadable(false) + " " + f.canRead());
        t("r", () -> new FileInputStream(f));
        t("r", () -> f.setReadable(true, false) + " " + f.canRead());
        t("w none", () -> new File("none").setWritable(true));
        t("w nul", () -> new File("\0").setWritable(true));
        File g = new File(d, "g");
        t("ren", () -> f.renameTo(g) + " " + f.exists() + g.exists());
        t("ren", () -> f.renameTo(g));
        t("ren null", () -> f.renameTo(null));
        t("ren nul", () -> g.renameTo(new File("\0")));
        t("ren over", () -> new File(d, "a.txt").renameTo(new File(d, "b.txt")) + read(new File(d, "b.txt")));
        t("del dir", () -> new File(d, "x").delete());
        t("del", () -> deep.delete() + " " + deep.exists());
        t("del", deep::delete);
        t("del nul", () -> new File("\0").delete());
        t("tmp", () -> { File x = File.createTempFile("abc", null, d); String r = x.getParent() + x.getName().matches("abc\\d+\\.tmp") + x.length() + x.exists(); x.delete(); return r; });
        t("tmp", () -> { File x = File.createTempFile("abc", ".q"); boolean r = x.getName().matches("abc\\d+\\.q") && x.getPath().startsWith(new File(System.getProperty("java.io.tmpdir")).getPath()); x.delete(); return r; });
        t("tmp short", () -> File.createTempFile("ab", null));
        t("tmp null", () -> File.createTempFile(null, null));
        t("tmp none", () -> File.createTempFile("abc", null, new File("none")));
        t("tmp sl", () -> { File x = File.createTempFile("abc/def", null, d); String r = x.getParent() + x.getName().startsWith("def"); x.delete(); return r; });
        t("tmp nul", () -> { try { return File.createTempFile("abc", "\0", d); } catch (IOException x) { return x.getMessage().replaceAll("\\d+", "N"); } });

        t("canon link", () -> new File("/tmp").getCanonicalPath() + new File("/tmp/none/../x").getCanonicalPath() + new File("/tmp/../none/x").getCanonicalPath() + new File("/tmp/..").getCanonicalPath() + new File("/tmp/../../x").getCanonicalPath() + new File("/tmp/./none//y/").getCanonicalPath());
        FileOutputStream o = new FileOutputStream(g); FileDescriptor fd = o.getFD();
        System.out.println(fd.valid());
        FileOutputStream o2 = new FileOutputStream(fd); o.write(65); o2.write(66); fd.sync(); o.close();
        System.out.println(fd.valid() + " " + read(g));
        t("shared", () -> { o2.write(1); return 1; });
        t("sync", () -> { fd.sync(); return 1; });
        t("fd", () -> new FileOutputStream((FileDescriptor) null));
        t("fd", () -> new FileInputStream((FileDescriptor) null));
        t("fd", () -> new FileDescriptor().valid());
        t("append+", () -> { try (FileOutputStream p = new FileOutputStream(g, true);
            FileOutputStream q = new FileOutputStream(g.getPath(), true)) { p.write('x'); q.write('y'); p.write('z'); } return read(g); });
        t("buf", () -> { try (BufferedWriter w = new BufferedWriter(new FileWriter(g))) { for (int i = 0; i < 5000; i++) { w.write("line " + i); w.newLine(); } } int n = 0; long sum = 0;
            try (BufferedReader r = new BufferedReader(new FileReader(g))) { for (String s; (s = r.readLine()) != null; n++) sum += s.hashCode(); } return n + " " + sum + " " + g.length(); });
        t("ps", () -> { try (PrintStream p = new PrintStream(g)) { p.println("x"); p.printf("%d%n", 5); } try (PrintWriter p = new PrintWriter(new FileWriter(g, true))) { p.println("y"); } return read(g); });
        t("pw", () -> { try (PrintWriter p = new PrintWriter(g.getPath(), "UTF-16LE")) { p.print("ab"); } return g.length(); });
        t("fm", () -> { try (Formatter p = new Formatter(g, "UTF-8", Locale.US)) { p.format("%.2f", 1.5); } return read(g); });
        t("sc", () -> { try (Scanner s = new Scanner(g)) { return s.nextDouble(); } });
        g.deleteOnExit(); new File(d, "q").deleteOnExit();
        new FileOutputStream(FileDescriptor.out).write("direct\n".getBytes());
        System.out.print("unbuffered "); new PrintStream(new FileOutputStream(FileDescriptor.out), true).println("again"); new FileOutputStream(FileDescriptor.err).write("err\n".getBytes());
        System.setOut(new PrintStream(new FileOutputStream(new File(d, "out"))));
        System.out.println("to the file"); PrintStream e = System.err; e.println(read(new File(d, "out"))); remove(DIR); } }
