package java.lang.invoke;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** {@link MethodHandles#loop} as its documentation describes it. */
final class Loops {
    private Loops() {
    }

    private static List<MethodHandle> column(List<MethodHandle[]> clauses, int part) {
        List<MethodHandle> all = new ArrayList<>();
        for (MethodHandle[] clause : clauses) all.add(clause[part]);
        return all;
    }

    private static List<MethodHandle> present(List<MethodHandle> parts) {
        List<MethodHandle> all = new ArrayList<>();
        for (MethodHandle part : parts) if (part != null) all.add(part);
        return all;
    }

    private static boolean arePrefixes(List<MethodHandle> parts, Class<?>[] of) {
        for (MethodHandle part : parts) if (part != null && !MethodHandles.isPrefix(part.type().parameterArray(), of)) return false;
        return true;
    }

    /** The longest list of parameters after the first {@code skip}. */
    private static Class<?>[] longest(List<MethodHandle> parts, int skip, Class<?>[] known) {
        for (MethodHandle part : parts) {
            if (part == null || part.type().parameterCount() <= skip + known.length) continue;
            Class<?>[] own = part.type().parameterArray();
            known = Arrays.copyOfRange(own, skip, own.length);
        }
        return known;
    }

    static MethodHandle loop(MethodHandle[][] given) {
        if (given == null || given.length == 0) throw new IllegalArgumentException("null or no clauses passed");
        for (MethodHandle[] clause : given) if (clause == null) throw new IllegalArgumentException("null clauses are not allowed");
        for (MethodHandle[] clause : given) if (clause.length > 4) throw new IllegalArgumentException("All loop clauses must be represented as MethodHandle arrays with at most 4 elements.");
        List<MethodHandle[]> clauses = new ArrayList<>();
        for (MethodHandle[] clause : given) {
            MethodHandle[] whole = Arrays.copyOf(clause, 4);
            if (whole[0] != null || whole[1] != null || whole[2] != null || whole[3] != null) clauses.add(whole);
        }
        List<MethodHandle> inits = column(clauses, 0), steps = column(clauses, 1), preds = column(clauses, 2), finis = column(clauses, 3);
        int count = clauses.size();

        Class<?>[] types = new Class<?>[count];
        // Where each clause has its value among those that are not void.
        int[] places = new int[count];
        List<Class<?>> values = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            MethodHandle init = inits.get(i), step = steps.get(i);
            if (init != null && step != null && init.type().returnType() != step.type().returnType())
                throw new IllegalArgumentException("clause " + i + ": init and step return types must match: " + init.type().returnType() + " != " + step.type().returnType());
            types[i] = init != null ? init.type().returnType() : step != null ? step.type().returnType() : void.class;
            places[i] = values.size();
            if (types[i] != void.class) values.add(types[i]);
        }

        List<MethodHandle> results = present(finis);
        Class<?> result = results.isEmpty() ? void.class : results.get(0).type().returnType();
        for (MethodHandle one : results) if (one.type().returnType() != result) throw new IllegalArgumentException("found non-identical finalizer return types: " + finis + " (return type: " + result + ")");
        List<MethodHandle> asked = present(preds);
        if (asked.isEmpty()) throw new IllegalArgumentException("no predicate found: " + preds);
        for (MethodHandle one : asked) if (one.type().returnType() != boolean.class) throw new IllegalArgumentException("predicates must have boolean return type: " + asked);

        int first = values.size();
        Class<?>[] outer = longest(steps, first, new Class<?>[0]);
        outer = longest(preds, first, outer);
        outer = longest(finis, first, outer);
        outer = longest(inits, 0, outer);
        Class<?>[] all = Arrays.copyOf(values.toArray(new Class<?>[0]), first + outer.length);
        System.arraycopy(outer, 0, all, first, outer.length);
        if (!arePrefixes(inits, outer)) throw new IllegalArgumentException("found non-effectively identical init parameter type lists: " + inits + " (common suffix: " + Arrays.asList(outer) + ")");
        if (!arePrefixes(steps, all) || !arePrefixes(preds, all) || !arePrefixes(finis, all))
            throw new IllegalArgumentException("found non-effectively identical parameter type lists:\nstep: " + steps + "\npred: " + preds + "\nfini: " + finis + " (common parameter sequence: " + Arrays.asList(all) + ")");
        // Java counts the clauses without a value here too, so it refuses some loops
        // and gives others the wrong value.
        for (int i = 0; i < count; i++) {
            if (steps.get(i) != null) continue;
            MethodHandle same = types[i] == void.class ? MethodHandles.empty(MethodType.methodType(void.class)) : MethodHandles.identity(types[i]);
            MethodHandle step = MethodHandles.dropArgumentsToMatch(same, 0, Arrays.asList(all), i);
            if (i != places[i]) steps.set(i, step);
        }

        return new Adapter(MethodType.methodType(result, outer), args -> {
            Object[] held = new Object[first + args.length];
            System.arraycopy(args, 0, held, first, args.length);
            for (int i = 0; i < count; i++) {
                MethodHandle init = inits.get(i);
                Object value = init == null ? Boxes.zero(types[i]) : init.call(Arrays.copyOf(args, init.type().parameterCount()));
                if (types[i] != void.class) held[places[i]] = value;
            }
            for (;;) {
                for (int i = 0; i < count; i++) {
                    MethodHandle step = steps.get(i), pred = preds.get(i), fini = finis.get(i);
                    if (step != null) {
                        Object value = part(step, held);
                        if (types[i] != void.class) held[places[i]] = value;
                    }
                    if (pred != null && !(boolean) part(pred, held)) return fini == null ? Boxes.zero(result) : part(fini, held);
                }
            }
        });
    }

    private static Object part(MethodHandle part, Object[] held) throws Throwable {
        return part.call(Arrays.copyOf(held, part.type().parameterCount()));
    }
}
