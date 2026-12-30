package com.example;

import java.io.*; import java.util.*; import java.nio.charset.*;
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

    /** More than macOS lets a program have at first. */
    static int many(File f) throws IOException {
        FileInputStream[] all = new FileInputStream[400];
        for (int i = 0; i < all.length; i++) all[i] = new FileInputStream(f);
        int sum = 0;
        for (FileInputStream one : all) {
            sum += one.available();
            one.close();
        }
        return sum;
    }

    interface C { Object get() throws Exception; }
    static void t(String n, C c) { try { System.out.println(n + ": " + c.get()); } catch (Throwable e) { System.out.println(n + " ! " + e + " | " + e.getCause()); } }
    public static void main(String[] a) throws Exception { File d = DIR;
        File f = new File(d, "f");
        t("in null", () -> new FileInputStream((String) null));
        t("in null", () -> new FileInputStream((File) null));
        t("in nul", () -> new FileInputStream("a\0b"));
        t("in none", () -> new FileInputStream("none"));
        t("in empty", () -> new FileInputStream(""));
        t("in dir", () -> new FileInputStream("."));
        t("in sl", () -> new FileInputStream("none//x/"));
        t("out null", () -> new FileOutputStream((String) null));
        t("out null", () -> new FileOutputStream((File) null, true));
        t("out dir", () -> new FileOutputStream("."));
        t("out none", () -> new FileOutputStream("none/x"));
        t("out nul", () -> new FileOutputStream("a\0b"));
        t("out empty", () -> new FileOutputStream(""));
        t("rd null", () -> new FileReader((String) null));
        t("rd none", () -> new FileReader("none"));
        t("rd null cs", () -> new FileReader("none", null));
        t("rd null cs", () -> new FileReader(".", (Charset) null));
        t("wr", () -> new FileWriter("none/x"));
        t("wr null", () -> new FileWriter((File) null));
        t("wr null cs", () -> new FileWriter(f, (Charset) null));
        t("wr made", () -> f.exists() + " " + f.length());
        t("ps", () -> new PrintStream("none/x"));
        t("ps null", () -> new PrintStream((String) null));
        t("ps nullf", () -> new PrintStream((File) null));
        t("ps csn", () -> new PrintStream("none/x", "nope"));
        t("ps csn", () -> new PrintStream("none/x", (String) null));
        t("ps cs", () -> new PrintStream("none/x", (Charset) null));
        t("ps f csn", () -> new PrintStream(new File("none/x"), "nope"));
        t("pw", () -> new PrintWriter("none/x"));
        t("pw null", () -> new PrintWriter((String) null));
        t("pw nullf", () -> new PrintWriter((File) null));
        t("pw csn", () -> new PrintWriter("none/x", "nope"));
        t("pw csn", () -> new PrintWriter("none/x", (String) null));
        t("pw cs", () -> new PrintWriter("none/x", (Charset) null));
        t("fm", () -> new Formatter("none/x"));
        t("fm null", () -> new Formatter((String) null));
        t("fm nullf", () -> new Formatter((File) null));
        t("fm csn", () -> new Formatter("none/x", "nope"));
        t("fm csn", () -> new Formatter("none/x", (String) null));
        t("fm cs", () -> new Formatter("none/x", (Charset) null, null));
        t("fm l", () -> new Formatter(new File("none/x"), "nope", null));
        t("sc", () -> new Scanner(new File("none")));
        t("sc null", () -> new Scanner((File) null));
        t("sc csn", () -> new Scanner(new File("none"), "nope"));
        t("sc csn", () -> new Scanner(new File("none"), (String) null));
        t("sc cs", () -> new Scanner(new File("none"), (Charset) null));
        t("sc dir", () -> { Scanner s = new Scanner(new File(".")); return s.hasNext() + " " + s.ioException(); });
        t("sc str", () -> new Scanner(new File("no\nne").getPath()).nextLine());
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(new byte[100]);
            t("o null", () -> { o.write(null); return 1; });
            t("o null", () -> { o.write(null, 0, 1); return 1; });
            t("o null0", () -> { o.write(null, 0, 0); return 1; });
            t("o rng", () -> { o.write(new byte[3], 2, 2); return 1; });
            t("o rng", () -> { o.write(new byte[3], -1, 0); return 1; });
            t("o rng", () -> { o.write(new byte[3], 3, 0); return 1; });
            t("o rng", () -> { o.write(new byte[3], 0, -1); return 1; });
            o.close(); o.close();
            t("o closed", () -> { o.write(1); return 1; });
            t("o closed0", () -> { o.write(new byte[0]); return 1; });
            t("o closed rng", () -> { o.write(new byte[0], 1, 1); return 1; });
            t("o closed null", () -> { o.write(null); return 1; }); o.flush(); }
        try (FileInputStream i = new FileInputStream(f)) { byte[] b = new byte[10];
            t("i null", () -> i.read(null));
            t("i null", () -> i.read(null, 0, 0));
            t("i rng", () -> i.read(b, 5, 6));
            t("i rng", () -> i.read(b, 10, 0));
            t("i rng", () -> i.read(b, 10, 1));
            t("i rng", () -> i.read(b, -1, 1));
            t("i 0", () -> i.read(new byte[0]));
            t("i av", () -> i.available());
            t("i skip", () -> i.skip(10));
            t("i skip", () -> i.skip(-5));
            t("i skip", () -> i.skip(-500));
            t("i av", () -> i.available());
            t("i skip", () -> i.skip(1000));
            t("i av", () -> i.available());
            t("i rd", () -> i.read());
            t("i rd", () -> i.read(b));
            t("i rd0", () -> i.read(b, 0, 0));
            t("i all", () -> i.readAllBytes().length);
            t("i skip", () -> i.skip(-1000));
            t("i all", () -> i.readAllBytes().length);
            t("i n", () -> i.readNBytes(-1));
            t("i n", () -> i.readNBytes(0).length);
            t("i n", () -> i.readNBytes(3).length);
            t("mark", () -> i.markSupported());
            t("reset", () -> { i.reset(); return 1; });
            t("i n3", () -> i.readNBytes(b, 0, 4));
            t("i xfer", () -> i.transferTo(new ByteArrayOutputStream()));
            t("skn", () -> { i.skipNBytes(5000); return 1; });
            i.close(); i.close();
            t("c rd", () -> i.read());
            t("c rd", () -> i.read(b));
            t("c rd0", () -> i.read(b, 0, 0));
            t("c rd rng", () -> i.read(b, 0, 11));
            t("c av", () -> i.available());
            t("c sk", () -> i.skip(1));
            t("c sk", () -> i.skip(0));
            t("c all", () -> i.readAllBytes());
            t("c n", () -> i.readNBytes(0).length); }
        t("many", () -> many(f));
        remove(DIR);
    } }
