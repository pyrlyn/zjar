import com.sun.jdi.Bootstrap;
import com.sun.jdi.IncompatibleThreadStateException;
import com.sun.jdi.IntegerValue;
import com.sun.jdi.Method;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.ThreadReference;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.ClassPrepareEvent;
import com.sun.jdi.event.MethodEntryEvent;
import com.sun.jdi.event.VMDeathEvent;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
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

    // Arguments apply only to the selectors on their own row. An empty
    // argument set accepts any call, including for aggregate branch coverage.
    record Row(Set<String> selectors, Set<Integer> arguments) {
        boolean matches(Probe probe) {
            boolean named = selectors.remove(probe.opcode);
            boolean qualified = selectors.remove(probe.selector());
            return named || qualified || selectors.contains("*");
        }
    }

    private final Map<Probe, Set<Integer>> pending = new LinkedHashMap<>();
    private final Set<Method> tracked = new LinkedHashSet<>();

    // A loop can revisit offset zero after changing slot zero. Only a real
    // method entry replaces the argument at this depth, also across recursion.
    record Frame(ThreadReference thread, int depth) {
        static Frame current(ThreadReference thread) throws IncompatibleThreadStateException {
            return new Frame(thread, thread.frameCount());
        }
    }
    private final Map<Frame, Integer> entries = new LinkedHashMap<>();

    Trace(Path plan, Path listing) throws IOException {
        var required = readPlan(plan);
        readOffsets(listing, required);
        required.forEach((key, rows) -> {
            for (Row row : rows) {
                row.selectors.remove("*");
                if (!row.selectors.isEmpty()) {
                    throw new AssertionError("missing method=" + key + " instruction=" + row.selectors);
                }
            }
            if (pending.keySet().stream().noneMatch(p -> p.method.equals(key))) {
                throw new AssertionError("no instructions for " + key);
            }
        });
        if (pending.isEmpty()) throw new AssertionError("empty coverage plan: " + plan);
    }

    private Map<String, List<Row>> readPlan(Path plan) throws IOException {
        Map<String, List<Row>> required = new LinkedHashMap<>();
        for (String line : Files.readAllLines(plan)) {
            String[] fields = line.strip().split("\\s+");
            Row row = new Row(new LinkedHashSet<>(), new LinkedHashSet<>());
            for (int i = 1; i < fields.length; i++) {
                if (fields[i].startsWith("arg=")) {
                    row.arguments.add(Integer.parseInt(fields[i].substring(4)));
                } else {
                    row.selectors.add(fields[i]);
                }
            }
            if (row.selectors.isEmpty()) throw new AssertionError("missing instruction in row: " + line);
            required.computeIfAbsent(fields[0], k -> new ArrayList<>()).add(row);
        }
        return required;
    }

    private void readOffsets(Path listing, Map<String, List<Row>> required) throws IOException {
        Pattern owner = Pattern.compile(".* class com[.]example[.](\\w+) .*");
        Pattern header = Pattern.compile("  .*?static [\\w.$]+(?:\\[\\])* (\\w+)\\(.*");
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
                String operand = insn.group(3).split("//", 2)[0].replace(" ", "");
                Probe probe = new Probe(method, opcode, offset, operand);
                for (Row row : required.get(method)) {
                    if (row.matches(probe)) {
                        pending.computeIfAbsent(probe, k -> new LinkedHashSet<>()).addAll(row.arguments);
                    }
                }
            }
        }
    }

    private void install(ReferenceType type) {
        var requests = type.virtualMachine().eventRequestManager();
        String owner = type.name().substring("com.example.".length());
        boolean needsEntries = false;
        for (var method : type.methods()) {
            String key = owner + "." + method.name() + ":" + method.signature();
            for (var probe : pending.keySet()) {
                if (!probe.method.equals(key)) continue;
                var request = requests.createBreakpointRequest(method.locationOfCodeIndex(probe.offset));
                request.putProperty("probe", probe);
                if (pending.get(probe).isEmpty()) {
                    request.addCountFilter(1);
                } else {
                    tracked.add(method);
                    needsEntries = true;
                }
                request.enable();
            }
        }
        if (needsEntries) {
            var entry = requests.createMethodEntryRequest();
            entry.addClassFilter(type);
            entry.enable();
        }
    }

    private void recordEntry(MethodEntryEvent entry) throws IncompatibleThreadStateException {
        if (!tracked.contains(entry.method())) return;
        var argument = (IntegerValue) entry.thread().frame(0).getArgumentValues().get(0);
        entries.put(Frame.current(entry.thread()), argument.value());
    }

    private void recordHit(BreakpointEvent hit) throws IncompatibleThreadStateException {
        Probe probe = (Probe) hit.request().getProperty("probe");
        var arguments = pending.get(probe);
        if (arguments.isEmpty()) {
            System.out.println(probe);
        } else {
            Integer value = entries.get(Frame.current(hit.thread()));
            if (value == null) throw new AssertionError("missing method entry: " + probe);
            if (!arguments.remove(value)) return;
            System.out.println(probe + " arg=" + value);
            if (!arguments.isEmpty()) return;
            hit.request().disable();
        }
        pending.remove(probe);
    }

    private void trace(VirtualMachine vm) throws Exception {
        var prepare = vm.eventRequestManager().createClassPrepareRequest();
        prepare.addClassFilter("com.example.*");
        prepare.enable();
        while (true) {
            var events = vm.eventQueue().remove();
            // Entry and the first breakpoint may arrive in the same event set.
            for (var event : events) {
                if (event instanceof MethodEntryEvent entry) recordEntry(entry);
            }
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
            if (!plan.pending.isEmpty()) {
                var missing = new StringBuilder();
                plan.pending.forEach((probe, argsLeft) -> {
                    if (argsLeft.isEmpty()) missing.append("\nnever executed: ").append(probe);
                    for (int value : argsLeft) {
                        missing.append("\nnever executed: ").append(probe).append(" arg=").append(value);
                    }
                });
                throw new AssertionError(missing);
            }
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
    }
}
