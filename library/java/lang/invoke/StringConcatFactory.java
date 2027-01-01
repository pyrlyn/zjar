package java.lang.invoke;

import java.util.Objects;

/** What {@code javac} writes for {@code +}. The compiler does most of these calls itself. */
public final class StringConcatFactory {
    private static final int MOST_SLOTS = 200;
    private static final char ARGUMENT = '\1';
    private static final char CONSTANT = '\2';

    private StringConcatFactory() {
    }

    public static CallSite makeConcat(MethodHandles.Lookup lookup, String name, MethodType concatType) throws StringConcatException {
        String recipe = String.valueOf(ARGUMENT).repeat(concatType.parameterCount());
        return makeConcatWithConstants(lookup, name, concatType, recipe);
    }

    public static CallSite makeConcatWithConstants(MethodHandles.Lookup lookup, String name, MethodType concatType, String recipe, Object... constants) throws StringConcatException {
        Objects.requireNonNull(lookup, "Lookup is null");
        Objects.requireNonNull(name, "Name is null");
        Objects.requireNonNull(concatType, "Concat type is null");
        Objects.requireNonNull(recipe, "Recipe is null");
        Objects.requireNonNull(constants, "Constants are null");
        for (Object one : constants) Objects.requireNonNull(one, "Cannot accept null constants");
        if ((lookup.lookupModes() & MethodHandles.Lookup.PRIVATE) == 0) throw new StringConcatException("Invalid caller: " + lookup.lookupClass().getName());
        Class<?> result = concatType.returnType();
        if (!result.isAssignableFrom(String.class)) throw new StringConcatException("The return type should be compatible with String, but it is " + result);
        int slots = 0;
        for (int i = 0; i < concatType.parameterCount(); i++) {
            Class<?> type = concatType.parameterType(i);
            slots += type == long.class || type == double.class ? 2 : 1;
        }
        if (slots > MOST_SLOTS) throw new StringConcatException("Too many concat argument slots: " + slots + ", can only accept " + MOST_SLOTS);
        return new ConstantCallSite(new Adapter(concatType, join(concatType, recipe, constants.clone())));
    }

    private static Adapter.Code join(MethodType type, String recipe, Object[] constants) throws StringConcatException {
        // A text, or null for an argument.
        String[] found = new String[recipe.length()];
        int parts = 0;
        int arguments = 0;
        int used = 0;
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < recipe.length(); i++) {
            char c = recipe.charAt(i);
            if (c == CONSTANT) {
                if (used == constants.length) throw constants(used, constants.length);
                text.append(constants[used++]);
            } else if (c == ARGUMENT) {
                if (!text.isEmpty()) found[parts++] = text.toString();
                text.setLength(0);
                found[parts++] = null;
                arguments++;
            } else {
                text.append(c);
            }
        }
        int count = type.parameterCount();
        if (arguments != count) throw new StringConcatException("Mismatched number of concat arguments: recipe wants " + arguments + " arguments, but signature provides " + count);
        if (used != constants.length) throw constants(used, constants.length);
        String end = text.toString();
        int length = parts;
        return args -> {
            StringBuilder all = new StringBuilder();
            int next = 0;
            for (int i = 0; i < length; i++) all.append(found[i] == null ? args[next++] : found[i]);
            return all.append(end).toString();
        };
    }

    private static StringConcatException constants(int wanted, int passed) {
        return new StringConcatException("Mismatched number of concat constants: recipe wants " + wanted + " constants, but only " + passed + " are passed");
    }
}
