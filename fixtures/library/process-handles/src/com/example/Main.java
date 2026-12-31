package com.example;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** What the system says of processes. */
public final class Main {
    private static void stops(Runnable work) {
        try {
            work.run();
            System.out.println("nothing");
        } catch (IllegalStateException | NullPointerException e) {
            System.out.println(e);
        }
    }

    private static void ofThisProgram() {
        ProcessHandle self = ProcessHandle.current();
        System.out.println((self == ProcessHandle.current()) + " " + ProcessHandle.of(self.pid()).equals(Optional.of(self)) + " " + self.isAlive() + " " + self.supportsNormalTermination());
        System.out.println(self.toString().equals(Long.toString(self.pid())) + " " + (self.hashCode() == Long.hashCode(self.pid())) + " " + self.parent().isPresent());
        ProcessHandle.Info info = self.info();
        System.out.println(info.user().equals(Optional.of(System.getProperty("user.name"))) + " " + info.command().isPresent() + " " + info.commandLine().isPresent());
        System.out.println(info.totalCpuDuration().get().compareTo(Duration.ZERO) > 0);
        System.out.println(!info.startInstant().get().isAfter(Instant.now()));
        stops(self::destroy);
        stops(self::destroyForcibly);
        stops(self::onExit);
        stops(() -> self.compareTo(null));
    }

    private static void ofAnother() throws Exception {
        Instant before = Instant.now().minusSeconds(1);
        Process process = new ProcessBuilder("/bin/sleep", "100").start();
        ProcessHandle handle = process.toHandle(), self = ProcessHandle.current();
        System.out.println((handle.pid() == process.pid()) + " " + (handle == process.toHandle()) + " " + handle.equals(process) + " " + handle.equals(self) + " " + handle.parent().equals(Optional.of(self)));
        System.out.println(self.children().anyMatch(handle::equals) + " " + self.descendants().anyMatch(handle::equals) + " " + ProcessHandle.allProcesses().anyMatch(handle::equals) + " " + ProcessHandle.of(process.pid()).equals(Optional.of(handle)));
        ProcessHandle.Info info = process.info();
        System.out.println(info.command() + " " + info.commandLine() + " " + info.arguments().map(Arrays::toString) + " " + info.totalCpuDuration() + " " + info.startInstant().get().isAfter(before));
        System.out.println(info.toString().replace("[user: Optional[" + System.getProperty("user.name") + "]", "").replace(info.startInstant().toString(), ""));
        System.out.println(process.children().count() + " " + process.descendants().count());
        System.out.println(Integer.signum(handle.compareTo(self)) == Long.signum(handle.pid() - self.pid()));
        System.out.println(handle.isAlive() + " " + handle.destroy() + " " + process.waitFor() + " " + handle.isAlive() + " " + handle.destroy() + " " + handle.destroyForcibly());
        System.out.println(ProcessHandle.of(process.pid()) + " " + handle.info() + " " + handle.parent() + " " + handle.children().count() + " " + process.info().command());
    }

    private static void family() throws Exception {
        Process process = new ProcessBuilder("/bin/sh", "-c", "/bin/sh -c '/bin/sleep 99; true' & /bin/sleep 98 & echo; wait").start();
        process.getInputStream().read();
        List<ProcessHandle> all = List.of();
        // The new ones first are what they come from.
        for (int i = 0; i < 1000; i++) {
            all = process.descendants().collect(Collectors.toList());
            if (all.stream().filter(one -> one.info().command().equals(Optional.of("/bin/sleep"))).count() == 2) break;
            Thread.sleep(10);
        }
        System.out.println(process.children().count() + " " + all.size());
        System.out.println(all.stream().map(one -> one.info().arguments().map(Arrays::toString).orElse("")).filter(one -> one.startsWith("[9")).sorted().collect(Collectors.toList()));
        for (ProcessHandle one : all) one.destroyForcibly();
        System.out.println(process.waitFor());
    }

    public static void main(String[] args) throws Exception {
        ofThisProgram();
        ofAnother();
        family();
        System.out.println(ProcessHandle.of(999_999_999) + " " + ProcessHandle.of(-1) + " " + ProcessHandle.of(1).get());
        ProcessHandle first = ProcessHandle.of(1).get();
        System.out.println(first.isAlive() + " " + first.parent() + " " + first.info().user() + " " + first.info().command());
    }
}
