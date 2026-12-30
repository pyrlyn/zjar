package com.example;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** What other programs write, read and end with. */
public final class Main {
    private static ProcessBuilder shell(String script) {
        return new ProcessBuilder("sh", "-c", script);
    }

    private static String all(Process process) throws Exception {
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String err = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        return "[" + out.replace('\n', '|') + "] [" + err.replace('\n', '|') + "] " + process.waitFor();
    }

    private static void results() throws Exception {
        System.out.println(all(shell("echo out; echo err >&2; exit 7").start()));
        System.out.println(all(shell("echo out; echo err >&2; exit 300").redirectErrorStream(true).start()));
        System.out.println(all(shell("kill -9 $$").start()));
        // The program ignores this signal, and a new one does not.
        System.out.println(all(shell("kill -PIPE $$").start()));
        System.out.println(all(new ProcessBuilder("printf", "%s,", "a b", "", "'", "\"", "é𝄞", "$HOME").start()));
        System.out.println(all(shell("pwd").directory(new File("/usr/lib")).start()));
        // It does not get the files of the program.
        try (FileInputStream open = new FileInputStream("/etc/hosts")) {
            ProcessBuilder shell = shell("for i in 3 4 5 6 7 8 9; do (: <&$i) 2>/dev/null && echo $i; done");
            // With MallocScribble the shell itself has another file.
            shell.environment().clear();
            System.out.println(all(shell.start()));
        }
    }

    private static void streams() throws Exception {
        Process sort = new ProcessBuilder("sort", "-n").start();
        try (OutputStream to = sort.getOutputStream()) {
            for (int i = 20_000; i > 0; i--) to.write((i + "\n").getBytes(StandardCharsets.US_ASCII));
        }
        String sorted = new String(sort.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
        System.out.println(sorted.length() + " " + sorted.hashCode() + " " + sort.waitFor());

        Process echo = shell("cat; echo end >&2").start();
        try (BufferedWriter writer = echo.outputWriter()) {
            writer.write("één\ntwee");
        }
        BufferedReader reader = echo.inputReader();
        System.out.println(reader.readLine() + " " + reader.readLine() + " " + reader.readLine() + " " + echo.errorReader().readLine());
        System.out.println(reader == echo.inputReader());
        try {
            echo.inputReader(StandardCharsets.US_ASCII);
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
        }
        try {
            echo.outputWriter(StandardCharsets.US_ASCII);
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
        }
        try {
            echo.errorReader(null);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    /** What it wrote can be read after its end, and also when another program still has the pipe. */
    private static void afterEnd() throws Exception {
        Process process = shell("echo hi; echo there >&2").start();
        System.out.println(process.waitFor() + " " + process.exitValue() + " " + process.isAlive());
        InputStream in = process.getInputStream();
        OutputStream out = process.getOutputStream();
        System.out.println(in.available() + " " + (char) in.read() + in.available() + " " + in.read() + " " + in.read() + " " + in.read() + " " + in.available());
        out.write(1);
        problem(out::flush);
        problem(out::close);
        problem(() -> out.write(new byte[100_000]));
        in.close();
        problem(in::read);

        Process left = shell("sleep 3 & echo hi").start();
        System.out.println(left.waitFor() + " " + new String(left.getInputStream().readAllBytes(), StandardCharsets.US_ASCII).trim());
    }

    private interface Work {
        void run() throws Exception;
    }

    private static void problem(Work work) throws Exception {
        try {
            work.run();
            System.out.println("nothing");
        } catch (IOException e) {
            System.out.println(e);
        }
    }

    private static void ends() throws Exception {
        Process process = new ProcessBuilder("sleep", "100").start();
        String number = "pid=" + process.pid();
        System.out.println(process.toString().replace(number, "") + " " + process.isAlive() + " " + process.supportsNormalTermination());
        try {
            process.exitValue();
        } catch (IllegalThreadStateException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(process.waitFor(1, TimeUnit.MILLISECONDS) + " " + process.waitFor(-1, TimeUnit.DAYS));
        process.destroy();
        System.out.println(process.waitFor() + " " + process.waitFor(0, TimeUnit.SECONDS) + " " + process.toString().replace(number, ""));
        process.destroy();
        System.out.println(process.isAlive() + " " + process.exitValue());
        problem(() -> process.getInputStream().read());
        problem(() -> process.getErrorStream().available());

        Process other = new ProcessBuilder("sleep", "100").start();
        System.out.println((other.destroyForcibly() == other) + " " + other.waitFor());
    }

    private static void runtime() throws Exception {
        Runtime runtime = Runtime.getRuntime();
        System.out.println(all(runtime.exec("echo a 'b  c'\td")));
        System.out.println(all(runtime.exec(new String[] {"echo", "a", "b  c"})));
        System.out.println(all(runtime.exec("/usr/bin/env", new String[] {"A=1", "B", "=C", "D=x\0y", "A=3", "Z="})));
        System.out.println(all(runtime.exec("pwd", null, new File("/usr"))));
        System.out.println(all(runtime.exec(new String[] {"sh", "-c", "pwd; echo $A"}, new String[] {"A=b"}, new File("/usr"))));
    }

    private static void pipelines() throws Exception {
        List<Process> all = ProcessBuilder.startPipeline(List.of(shell("echo c; echo a; echo b; echo e >&2"), new ProcessBuilder("sort"), shell("tr a-z A-Z; exit 3")));
        System.out.println(all.size() + " " + all(all.get(2)) + " " + all(all.get(1)) + " " + all(all.get(0)));
        // The first one ends with the signal that it cannot write any more.
        List<Process> endless = ProcessBuilder.startPipeline(List.of(new ProcessBuilder("yes"), new ProcessBuilder("head", "-2")));
        System.out.println(all(endless.get(1)) + " " + endless.get(0).waitFor());
        System.out.println(ProcessBuilder.startPipeline(List.of()));
        System.out.println(all(ProcessBuilder.startPipeline(Arrays.asList(shell("echo one"))).get(0)));
    }

    public static void main(String[] args) throws Exception {
        results();
        streams();
        afterEnd();
        ends();
        runtime();
        pipelines();
        // Each has files, which are closed when it ends.
        int sum = 0;
        for (int i = 0; i < 300; i++) sum += new ProcessBuilder("sh", "-c", "exit " + i % 100).start().waitFor();
        System.out.println(sum);
    }
}
