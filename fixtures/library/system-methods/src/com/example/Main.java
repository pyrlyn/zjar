package com.example;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.Arrays;
import java.util.concurrent.Callable;

/** Old constructors and small methods of java.lang and java.io. */
@SuppressWarnings({"removal", "deprecation"})
public class Main {
    static void t(String n, Callable<?> c) {
        try {
            System.out.println(n + " " + c.call());
        } catch (Throwable e) {
            System.out.println(n + " ! " + e);
        }
    }

    public static void main(String[] args) throws Exception {
        t("I", () -> new Integer("12"));
        t("I", () -> new Integer("x"));
        t("L", () -> new Long("12"));
        t("L", () -> new Long(""));
        t("S", () -> new Short("12"));
        t("S", () -> new Short("99999"));
        t("B", () -> new Byte("12"));
        t("B", () -> new Byte("999"));
        t("F", () -> new Float("1.5"));
        t("F", () -> new Float(1.5d));
        t("F", () -> new Float("q"));
        t("D", () -> new Double("1.5"));
        t("D", () -> new Double(null));
        t("Z", () -> new Boolean("TRUE"));
        t("Z", () -> new Boolean((String) null));
        t("C", () -> new Character('x'));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(200);
        o.write(65);
        t("hi", () -> o.toString(1).chars().boxed().toList());
        t("lib", () -> System.mapLibraryName("foo"));
        t("lib", () -> System.mapLibraryName(null));
        t("rf", () -> {
            System.runFinalization();
            Runtime.getRuntime().runFinalization();
            return 1;
        });
        t("con", () -> System.console() == null);
        t("inh", () -> System.inheritedChannel());
        t("roots", () -> Arrays.toString(File.listRoots()));
        File f = new File("/");
        t("sp", () -> f.getTotalSpace() > 0 && f.getFreeSpace() > 0 && f.getUsableSpace() > 0 && f.getUsableSpace() <= f.getFreeSpace() && f.getFreeSpace() <= f.getTotalSpace());
        File g = new File("/nope/x");
        t("sp", () -> g.getTotalSpace() + " " + g.getFreeSpace() + " " + g.getUsableSpace());
        t("url", () -> new File("/tmp/a b%c").toURL());
        t("url", () -> new File("/usr").toURL());
        t("fw", () -> {
            FileWriter w = new FileWriter(FileDescriptor.out);
            w.write("direct\n");
            w.flush();
            return w.getEncoding();
        });
        t("fr", () -> new FileReader(FileDescriptor.in).getEncoding());
        t("csf", () -> new Thread(() -> {
        }).countStackFrames());
    }
}
