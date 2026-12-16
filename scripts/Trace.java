import com.sun.jdi.Bootstrap;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.ClassPrepareEvent;
import com.sun.jdi.event.VMDeathEvent;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/** Require a Java 17 interpreter hit at each requested javap offset in the fixture JAR. */
public final class Trace {
    record Probe(String method, String opcode) {
        public String toString() {
            return "method=" + method + " instruction=" + opcode;
        }
    }

    // Match class, method and JVM descriptor. Pin the first occurrence of each
    // mnemonic so a second, unrelated instruction cannot rescue a skipped one.
    static Map<Probe, Integer> offsets(Path plan, Path listing) throws Exception {
        Map<Probe, Integer> probes = new LinkedHashMap<>();
        for (String row : Files.readAllLines(plan)) {
            String[] fields = row.strip().split("\\s+");
            if (fields.length < 2) throw new AssertionError("bad coverage row: " + row);
            for (int i = 1; i < fields.length; i++) probes.put(new Probe(fields[0], fields[i]), null);
        }
        if (probes.isEmpty()) throw new AssertionError("empty coverage plan: " + plan);

        Pattern owner = Pattern.compile(".* class com[.]example[.](\\w+) .*");
        Pattern header = Pattern.compile("  .*?static \\w+ (\\w+)\\(.*");
        Pattern instruction = Pattern.compile("\\s+(\\d+): (\\w+).*");
        String type = "", method = "";
        for (String line : Files.readAllLines(listing)) {
            var cls = owner.matcher(line);
            var declaration = header.matcher(line);
            var insn = instruction.matcher(line);
            if (cls.matches()) {
                type = cls.group(1);
            } else if (declaration.matches()) {
                method = type + "." + declaration.group(1);
            } else if (line.startsWith("    descriptor: ")) {
                method += ":" + line.substring("    descriptor: ".length());
            } else if (insn.matches()) {
                probes.replace(new Probe(method, insn.group(2)), null, Integer.valueOf(insn.group(1)));
            }
        }
        probes.forEach((probe, offset) -> {
            if (offset == null) throw new AssertionError("missing " + probe);
        });
        return probes;
    }

    static void install(ReferenceType type, Map<Probe, Integer> probes) {
        var requests = type.virtualMachine().eventRequestManager();
        String owner = type.name().substring("com.example.".length());
        for (var method : type.methods()) {
            String key = owner + "." + method.name() + ":" + method.signature();
            probes.forEach((probe, offset) -> {
                if (!probe.method().equals(key)) return;
                var request = requests.createBreakpointRequest(method.locationOfCodeIndex(offset));
                request.putProperty("probe", probe);
                request.addCountFilter(1);
                request.enable();
            });
        }
    }

    static void trace(VirtualMachine vm, Map<Probe, Integer> probes) throws Exception {
        var prepare = vm.eventRequestManager().createClassPrepareRequest();
        prepare.addClassFilter("com.example.*");
        prepare.enable();
        while (true) {
            var events = vm.eventQueue().remove();
            for (var event : events) {
                if (event instanceof ClassPrepareEvent ready) install(ready.referenceType(), probes);
                if (event instanceof BreakpointEvent hit) {
                    Probe probe = (Probe) hit.request().getProperty("probe");
                    probes.remove(probe);
                    System.out.println(probe + " offset=" + hit.location().codeIndex());
                }
                if (event instanceof VMDeathEvent) return;
            }
            events.resume();
        }
    }

    // Drain both pipes while the debugger processes events.
    static CompletableFuture<byte[]> capture(InputStream stream) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return stream.readAllBytes();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    public static void main(String[] args) throws Exception {
        Path work = Path.of(args[1]);
        var probes = offsets(Path.of(args[0]), work.resolve("javap.txt"));
        var connector = Bootstrap.virtualMachineManager().defaultConnector();
        var options = connector.defaultArguments();
        options.get("options").setValue("-Xint");
        options.get("main").setValue("-jar \"" + args[2] + "\"");
        VirtualMachine vm = connector.launch(options);
        var child = vm.process();
        try {
            var stdout = capture(child.getInputStream());
            var stderr = capture(child.getErrorStream());
            trace(vm, probes);
            if (child.waitFor() != 0) throw new AssertionError("traced JVM failed: " + new String(stderr.get()));
            if (!Arrays.equals(stdout.get(), Files.readAllBytes(work.resolve("oracle.stdout"))) ||
                !Arrays.equals(stderr.get(), Files.readAllBytes(work.resolve("oracle.stderr")))) {
                throw new AssertionError("traced output differs from the Java oracle");
            }
            if (!probes.isEmpty()) throw new AssertionError("never executed: " + probes.keySet());
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
    }
}
