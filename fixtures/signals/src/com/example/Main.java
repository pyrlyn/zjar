package com.example;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Waits for a signal, which {@code send.pl} sends when it reads "ready". */
public class Main {
    private static final List<String> OF_JAVA = List.of("Finalizer", "Reference Handler", "Signal Dispatcher", "Common-Cleaner", "Notification Thread");

    public static void main(String[] args) throws Exception {
        String way = args[0];
        File file = new File(args[1]);
        file.createNewFile();
        file.deleteOnExit();
        Runtime runtime = Runtime.getRuntime();
        if (way.contains("hook")) runtime.addShutdownHook(new Thread(() -> {
            System.out.println("hook, the file exists: " + file.exists());
            Map<String, Thread> all = new TreeMap<>();
            for (Thread it : Thread.getAllStackTraces().keySet()) if (!OF_JAVA.contains(it.getName())) all.put(it.getName(), it);
            for (Thread it : all.values()) System.out.println(it + " " + it.isDaemon());
        }, "hook"));
        if (way.contains("slow")) runtime.addShutdownHook(new Thread(() -> {
            System.out.println("slow");
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                System.out.println(e);
            }
            System.out.println("done");
        }));
        if (way.contains("halt")) runtime.halt(3);
        if (way.contains("exit")) System.exit(4);
        System.out.println("ready");
        if (way.contains("read")) System.in.read();
        for (long i = 0; way.contains("busy"); i++) if (i < 0) System.out.println(i);
        Thread.sleep(60000);
        System.out.println("no signal");
    }
}
