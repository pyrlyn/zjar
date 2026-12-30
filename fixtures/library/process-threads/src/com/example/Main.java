package com.example;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Threads that wait for processes, and other ones that go on meanwhile. */
public final class Main {
    private static Process shell(String script) throws Exception {
        return new ProcessBuilder("sh", "-c", script).start();
    }

    private static void interrupts() throws Exception {
        Process process = new ProcessBuilder("sleep", "100").start();
        Thread self = Thread.currentThread();
        self.interrupt();
        try {
            process.waitFor();
        } catch (InterruptedException e) {
            System.out.println(e + " " + self.isInterrupted());
        }
        for (boolean timed : new boolean[] {false, true}) {
            Thread other = new Thread(() -> {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    System.out.println(e);
                }
                self.interrupt();
            });
            other.start();
            try {
                if (timed) process.waitFor(100, TimeUnit.SECONDS);
                else process.waitFor();
                System.out.println("ended");
            } catch (InterruptedException e) {
                System.out.println(e + " " + self.isInterrupted() + " " + process.isAlive());
            }
            other.join();
        }
        // It may come before the wait begins.
        int interrupted = 0;
        for (int i = 0; i < 1000; i++) {
            Thread other = new Thread(self::interrupt);
            other.start();
            try {
                process.waitFor();
            } catch (InterruptedException e) {
                interrupted++;
            }
            other.join();
        }
        System.out.println(interrupted);
        process.destroy();
        System.out.println(process.waitFor());
        // What has ended needs no wait.
        self.interrupt();
        System.out.println(process.waitFor() + " " + process.waitFor(1, TimeUnit.SECONDS) + " " + Thread.interrupted());
    }

    private static void ends() throws Exception {
        Process process = shell("read x; exit 3");
        CompletableFuture<Process> end = process.onExit();
        CompletableFuture<String> then = end.thenApply(ended -> "ended with " + ended.exitValue());
        CompletableFuture<ProcessHandle> handle = process.toHandle().onExit();
        System.out.println(end.isDone() + " " + then.isDone() + " " + handle.isDone());
        process.getOutputStream().close();
        System.out.println(then.get() + " " + (end.get() == process) + " " + handle.get().equals(process.toHandle()));
        System.out.println(process.onExit().get() == process);
        System.out.println(process.toHandle().onExit().get().isAlive());
    }

    private static void many() throws Exception {
        List<Thread> threads = new ArrayList<>();
        AtomicLong sum = new AtomicLong();
        for (int i = 0; i < 8; i++) {
            int number = i;
            Thread thread = new Thread(() -> {
                try {
                    for (int j = 0; j < 10; j++) {
                        Process process = shell("cat; exit " + number);
                        process.getOutputStream().write(("" + (number * 100 + j)).getBytes());
                        process.getOutputStream().close();
                        sum.addAndGet(Integer.parseInt(new String(process.getInputStream().readAllBytes())));
                        sum.addAndGet(10_000L * process.waitFor());
                    }
                } catch (Exception e) {
                    System.out.println(e);
                }
            });
            threads.add(thread);
            thread.start();
        }
        for (Thread thread : threads) thread.join();
        System.out.println(sum);
        // All wait for one.
        Process one = shell("read x; exit 5");
        threads.clear();
        sum.set(0);
        for (int i = 0; i < 6; i++) {
            Thread thread = new Thread(() -> {
                try {
                    sum.addAndGet(one.waitFor());
                } catch (InterruptedException e) {
                    System.out.println(e);
                }
            });
            threads.add(thread);
            thread.start();
        }
        one.getOutputStream().close();
        for (Thread thread : threads) thread.join();
        System.out.println(sum);
    }

    /** A thread reads what a process writes while it runs, and until it is stopped. */
    private static void readsMeanwhile() throws Exception {
        Process process = shell("echo first; exec sleep 100");
        List<String> lines = new ArrayList<>();
        Thread reader = new Thread(() -> process.inputReader().lines().forEach(line -> {
            synchronized (lines) {
                lines.add(line);
                lines.notifyAll();
            }
        }));
        reader.start();
        synchronized (lines) {
            while (lines.isEmpty()) lines.wait();
        }
        System.out.println(lines + " " + reader.isAlive());
        process.toHandle().destroy();
        reader.join();
        System.out.println(process.waitFor() + " " + lines);
    }

    public static void main(String[] args) throws Exception {
        interrupts();
        ends();
        many();
        readsMeanwhile();
    }
}
