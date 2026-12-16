import com.sun.jdi.Bootstrap;
import com.sun.jdi.IncompatibleThreadStateException;
import com.sun.jdi.IntegerValue;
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
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/** Require a Java 17 interpreter hit at each requested javap offset in the fixture JAR. */
public final class Trace {
    record Probe(String method, String opcode, int offset, String operand) {
        String selector() {
            if (opcode.equals("goto_w")) {
                // javap prints an absolute target. JVM displacements start at the opcode.
                int delta = Integer.parseInt(operand) - offset;
                if (delta > Short.MAX_VALUE) return "goto_w:far-forward";
                if (delta < Short.MIN_VALUE) return "goto_w:far-backward";
            }
            return opcode + ":" + operand;
        }

        public String toString() {
            return "method=" + method + " instruction=" + opcode + " offset=" + offset
                    + (operand.isEmpty() ? "" : " operand=" + operand);
        }
    }

    private final Set<Probe> probes = new LinkedHashSet<>();
    private final Map<String, Set<Integer>> inputs = new LinkedHashMap<>();

    // An opcode names its first occurrence. A star requires every instruction
    // in a short method, including the separate arms of nested branches.
    Trace(Path plan, Path listing) throws IOException {
        var required = readPlan(plan);
        readOffsets(listing, required);
        required.forEach((key, ops) -> {
            ops.remove("*");
            if (!ops.isEmpty()) throw new AssertionError("missing method=" + key + " instruction=" + ops);
            if (probes.stream().noneMatch(p -> p.method.equals(key))) {
                throw new AssertionError("no instructions for " + key);
            }
        });
        if (probes.isEmpty()) throw new AssertionError("empty coverage plan: " + plan);
    }

    private Map<String, Set<String>> readPlan(Path plan) throws IOException {
        Map<String, Set<String>> required = new LinkedHashMap<>();
        for (String row : Files.readAllLines(plan)) {
            String[] fields = row.strip().split("\\s+");
            if (fields.length < 2) throw new AssertionError("bad coverage row: " + row);
            var ops = required.computeIfAbsent(fields[0], k -> new LinkedHashSet<>());
            for (int i = 1; i < fields.length; i++) {
                if (fields[i].startsWith("arg=")) {
                    inputs.computeIfAbsent(fields[0], k -> new LinkedHashSet<>())
                            .add(Integer.parseInt(fields[i].substring(4)));
                } else {
                    ops.add(fields[i]);
                }
            }
        }

        return required;
    }

    private void readOffsets(Path listing, Map<String, Set<String>> required) throws IOException {
        Pattern owner = Pattern.compile(".* class com[.]example[.](\\w+) .*");
        Pattern header = Pattern.compile("  .*?static \\w+ (\\w+)\\(.*");
        Pattern instruction = Pattern.compile("\\s+(\\d+): ([a-z][a-z0-9_]*)(.*)");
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
            } else if (required.containsKey(method) && insn.matches()) {
                // Numeric switch keys in javap are not instructions.
                int offset = Integer.parseInt(insn.group(1));
                String opcode = insn.group(2);
                var ops = required.get(method);
                String operand = insn.group(3).split("//", 2)[0].replace(" ", "");
                Probe probe = new Probe(method, opcode, offset, operand);
                boolean named = ops.remove(opcode);
                boolean qualified = ops.remove(probe.selector());
                if (named || qualified || ops.contains("*") || (offset == 0 && inputs.containsKey(method))) {
                    probes.add(probe);
                }
            }
        }
    }

    private void install(ReferenceType type) {
        var requests = type.virtualMachine().eventRequestManager();
        String owner = type.name().substring("com.example.".length());
        for (var method : type.methods()) {
            String key = owner + "." + method.name() + ":" + method.signature();
            probes.forEach(probe -> {
                if (!probe.method().equals(key)) return;
                var request = requests.createBreakpointRequest(method.locationOfCodeIndex(probe.offset));
                request.putProperty("probe", probe);
                if (probe.offset != 0 || !inputs.containsKey(key)) request.addCountFilter(1);
                request.enable();
            });
        }
    }

    // Zero and one iteration can produce identical results. Keep the entry
    // breakpoint until the interpreter has seen each required int argument.
    private void recordHit(BreakpointEvent hit) throws IncompatibleThreadStateException {
        Probe probe = (Probe) hit.request().getProperty("probe");
        if (probes.remove(probe)) System.out.println(probe);
        if (probe.offset == 0 && inputs.containsKey(probe.method)) {
            int value = ((IntegerValue) hit.thread().frame(0).getArgumentValues().get(0)).value();
            var pending = inputs.get(probe.method);
            if (pending.remove(value)) System.out.println("method=" + probe.method + " arg=" + value);
            if (pending.isEmpty()) {
                inputs.remove(probe.method);
                hit.request().disable();
            }
        }
    }

    private void trace(VirtualMachine vm) throws Exception {
        var prepare = vm.eventRequestManager().createClassPrepareRequest();
        prepare.addClassFilter("com.example.*");
        prepare.enable();
        while (true) {
            var events = vm.eventQueue().remove();
            for (var event : events) {
                if (event instanceof ClassPrepareEvent ready) install(ready.referenceType());
                if (event instanceof BreakpointEvent hit) recordHit(hit);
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
        var plan = new Trace(Path.of(args[0]), work.resolve("javap.txt"));
        var connector = Bootstrap.virtualMachineManager().defaultConnector();
        var options = connector.defaultArguments();
        options.get("options").setValue("-Xint");
        options.get("main").setValue("-jar \"" + args[2] + "\"");
        VirtualMachine vm = connector.launch(options);
        var child = vm.process();
        try {
            var stdout = capture(child.getInputStream());
            var stderr = capture(child.getErrorStream());
            plan.trace(vm);
            if (child.waitFor() != 0) throw new AssertionError("traced JVM failed: " + new String(stderr.get()));
            if (!Arrays.equals(stdout.get(), Files.readAllBytes(work.resolve("oracle.stdout"))) ||
                !Arrays.equals(stderr.get(), Files.readAllBytes(work.resolve("oracle.stderr")))) {
                throw new AssertionError("traced output differs from the Java oracle");
            }
            if (!plan.probes.isEmpty()) throw new AssertionError("never executed: " + plan.probes);
            if (!plan.inputs.isEmpty()) throw new AssertionError("missing entry arguments: " + plan.inputs);
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
    }
}
