package com.example;

/** The methods of `String` that take a regular expression. */
public final class Main {
    static final String COMMA = ",";
    static final String[] TEXTS = {
        "", ",", ",,", "a", "ab", "a,b", ",a,,b,,", " a , b;c  ", "a.b|c\\d", "aab ab b", "x\ty\nz\r\n\u000b\f", "12+3*-4/x",
        "[a]{b}", "caf\u00e9 \u00fc\u00e8", "\u20ac1 \ud83d\ude00b", "a\ude00\ud83d,\u2028\u0085", "one two  three", "c-a-b^&|(", "aaaa",
        "0 9\u0000A\u0003Z az_/:@[`{"
    };

    static void text(String s, String x) {
        for (int i = 0; i < x.length(); i++) {
            char c = x.charAt(i);
            if (c > 32 && c < 127) System.out.print(c);
            else System.out.print("<" + (int) c + ">");
        }
        // The same objects as in Java.
        System.out.println(x == s ? " same" : x == "" ? " empty" : "");
    }

    static void parts(String s, String[] parts) {
        System.out.println(parts.length);
        for (String part : parts) text(s, part);
    }

    static void first(String s, int limit) {
        System.out.println(" " + s.matches(""));
        parts(s, s.split(""));
        parts(s, s.split("", limit));
        text(s, s.replaceAll("", "<>"));
        text(s, s.replaceAll("", ""));
        text(s, s.replaceFirst("", "\u00e9"));
        System.out.println(", " + s.matches(","));
        parts(s, s.split(","));
        parts(s, s.split(",", limit));
        text(s, s.replaceAll(",", "<>"));
        text(s, s.replaceAll(",", ""));
        text(s, s.replaceFirst(",", "\u00e9"));
        System.out.println("  " + s.matches(" "));
        parts(s, s.split(" "));
        parts(s, s.split(" ", limit));
        text(s, s.replaceAll(" ", "<>"));
        text(s, s.replaceAll(" ", ""));
        text(s, s.replaceFirst(" ", "\u00e9"));
        System.out.println("/s+ " + s.matches("\\s+"));
        parts(s, s.split("\\s+"));
        parts(s, s.split("\\s+", limit));
        text(s, s.replaceAll("\\s+", "<>"));
        text(s, s.replaceAll("\\s+", ""));
        text(s, s.replaceFirst("\\s+", "\u00e9"));
        System.out.println("/s*,/s* " + s.matches("\\s*,\\s*"));
        parts(s, s.split("\\s*,\\s*"));
        parts(s, s.split("\\s*,\\s*", limit));
        text(s, s.replaceAll("\\s*,\\s*", "<>"));
        text(s, s.replaceAll("\\s*,\\s*", ""));
        text(s, s.replaceFirst("\\s*,\\s*", "\u00e9"));
        System.out.println("[,;] " + s.matches("[,;]"));
        parts(s, s.split("[,;]"));
        parts(s, s.split("[,;]", limit));
        text(s, s.replaceAll("[,;]", "<>"));
        text(s, s.replaceAll("[,;]", ""));
        text(s, s.replaceFirst("[,;]", "\u00e9"));
        System.out.println("/. " + s.matches("\\."));
        parts(s, s.split("\\."));
        parts(s, s.split("\\.", limit));
        text(s, s.replaceAll("\\.", "<>"));
        text(s, s.replaceAll("\\.", ""));
        text(s, s.replaceFirst("\\.", "\u00e9"));
        System.out.println("/| " + s.matches("\\|"));
        parts(s, s.split("\\|"));
        parts(s, s.split("\\|", limit));
        text(s, s.replaceAll("\\|", "<>"));
        text(s, s.replaceAll("\\|", ""));
        text(s, s.replaceFirst("\\|", "\u00e9"));
        System.out.println("// " + s.matches("\\\\"));
        parts(s, s.split("\\\\"));
        parts(s, s.split("\\\\", limit));
        text(s, s.replaceAll("\\\\", "<>"));
        text(s, s.replaceAll("\\\\", ""));
        text(s, s.replaceFirst("\\\\", "\u00e9"));
        System.out.println(". " + s.matches("."));
        parts(s, s.split("."));
        parts(s, s.split(".", limit));
        text(s, s.replaceAll(".", "<>"));
        text(s, s.replaceAll(".", ""));
        text(s, s.replaceFirst(".", "\u00e9"));
        System.out.println(".* " + s.matches(".*"));
        parts(s, s.split(".*"));
        parts(s, s.split(".*", limit));
        text(s, s.replaceAll(".*", "<>"));
        text(s, s.replaceAll(".*", ""));
        text(s, s.replaceFirst(".*", "\u00e9"));
        System.out.println("a*b " + s.matches("a*b"));
        parts(s, s.split("a*b"));
        parts(s, s.split("a*b", limit));
        text(s, s.replaceAll("a*b", "<>"));
        text(s, s.replaceAll("a*b", ""));
        text(s, s.replaceFirst("a*b", "\u00e9"));
        System.out.println("a?b+ " + s.matches("a?b+"));
        parts(s, s.split("a?b+"));
        parts(s, s.split("a?b+", limit));
        text(s, s.replaceAll("a?b+", "<>"));
        text(s, s.replaceAll("a?b+", ""));
        text(s, s.replaceFirst("a?b+", "\u00e9"));
        System.out.println("ab " + s.matches("ab"));
        parts(s, s.split("ab"));
        parts(s, s.split("ab", limit));
        text(s, s.replaceAll("ab", "<>"));
        text(s, s.replaceAll("ab", ""));
        text(s, s.replaceFirst("ab", "\u00e9"));
        System.out.println("/W+ " + s.matches("\\W+"));
        parts(s, s.split("\\W+"));
        parts(s, s.split("\\W+", limit));
        text(s, s.replaceAll("\\W+", "<>"));
        text(s, s.replaceAll("\\W+", ""));
        text(s, s.replaceFirst("\\W+", "\u00e9"));
        System.out.println("/d " + s.matches("\\d"));
        parts(s, s.split("\\d"));
        parts(s, s.split("\\d", limit));
        text(s, s.replaceAll("\\d", "<>"));
        text(s, s.replaceAll("\\d", ""));
        text(s, s.replaceFirst("\\d", "\u00e9"));
        System.out.println("/D+ " + s.matches("\\D+"));
        parts(s, s.split("\\D+"));
        parts(s, s.split("\\D+", limit));
        text(s, s.replaceAll("\\D+", "<>"));
        text(s, s.replaceAll("\\D+", ""));
        text(s, s.replaceFirst("\\D+", "\u00e9"));
        System.out.println("/S* " + s.matches("\\S*"));
        parts(s, s.split("\\S*"));
        parts(s, s.split("\\S*", limit));
        text(s, s.replaceAll("\\S*", "<>"));
        text(s, s.replaceAll("\\S*", ""));
        text(s, s.replaceFirst("\\S*", "\u00e9"));
    }

    static void second(String s, int limit) {
        System.out.println("[^a-z] " + s.matches("[^a-z]"));
        parts(s, s.split("[^a-z]"));
        parts(s, s.split("[^a-z]", limit));
        text(s, s.replaceAll("[^a-z]", "<>"));
        text(s, s.replaceAll("[^a-z]", ""));
        text(s, s.replaceFirst("[^a-z]", "\u00e9"));
        System.out.println("[a-c-]+ " + s.matches("[a-c-]+"));
        parts(s, s.split("[a-c-]+"));
        parts(s, s.split("[a-c-]+", limit));
        text(s, s.replaceAll("[a-c-]+", "<>"));
        text(s, s.replaceAll("[a-c-]+", ""));
        text(s, s.replaceFirst("[a-c-]+", "\u00e9"));
        System.out.println("[-+*/] " + s.matches("[-+*/]"));
        parts(s, s.split("[-+*/]"));
        parts(s, s.split("[-+*/]", limit));
        text(s, s.replaceAll("[-+*/]", "<>"));
        text(s, s.replaceAll("[-+*/]", ""));
        text(s, s.replaceFirst("[-+*/]", "\u00e9"));
        System.out.println("[/]/[] " + s.matches("[\\]\\[]"));
        parts(s, s.split("[\\]\\[]"));
        parts(s, s.split("[\\]\\[]", limit));
        text(s, s.replaceAll("[\\]\\[]", "<>"));
        text(s, s.replaceAll("[\\]\\[]", ""));
        text(s, s.replaceFirst("[\\]\\[]", "\u00e9"));
        System.out.println("[/w.-]+ " + s.matches("[\\w.-]+"));
        parts(s, s.split("[\\w.-]+"));
        parts(s, s.split("[\\w.-]+", limit));
        text(s, s.replaceAll("[\\w.-]+", "<>"));
        text(s, s.replaceAll("[\\w.-]+", ""));
        text(s, s.replaceFirst("[\\w.-]+", "\u00e9"));
        System.out.println("[^/d/s]+ " + s.matches("[^\\d\\s]+"));
        parts(s, s.split("[^\\d\\s]+"));
        parts(s, s.split("[^\\d\\s]+", limit));
        text(s, s.replaceAll("[^\\d\\s]+", "<>"));
        text(s, s.replaceAll("[^\\d\\s]+", ""));
        text(s, s.replaceFirst("[^\\d\\s]+", "\u00e9"));
        System.out.println("/t " + s.matches("\\t"));
        parts(s, s.split("\\t"));
        parts(s, s.split("\\t", limit));
        text(s, s.replaceAll("\\t", "<>"));
        text(s, s.replaceAll("\\t", ""));
        text(s, s.replaceFirst("\\t", "\u00e9"));
        System.out.println("[/t-/r] " + s.matches("[\\t-\\r]"));
        parts(s, s.split("[\\t-\\r]"));
        parts(s, s.split("[\\t-\\r]", limit));
        text(s, s.replaceAll("[\\t-\\r]", "<>"));
        text(s, s.replaceAll("[\\t-\\r]", ""));
        text(s, s.replaceFirst("[\\t-\\r]", "\u00e9"));
        System.out.println("/n/r? " + s.matches("\\n\\r?"));
        parts(s, s.split("\\n\\r?"));
        parts(s, s.split("\\n\\r?", limit));
        text(s, s.replaceAll("\\n\\r?", "<>"));
        text(s, s.replaceAll("\\n\\r?", ""));
        text(s, s.replaceFirst("\\n\\r?", "\u00e9"));
        System.out.println("/f " + s.matches("\\f"));
        parts(s, s.split("\\f"));
        parts(s, s.split("\\f", limit));
        text(s, s.replaceAll("\\f", "<>"));
        text(s, s.replaceAll("\\f", ""));
        text(s, s.replaceFirst("\\f", "\u00e9"));
        System.out.println("x* " + s.matches("x*"));
        parts(s, s.split("x*"));
        parts(s, s.split("x*", limit));
        text(s, s.replaceAll("x*", "<>"));
        text(s, s.replaceAll("x*", ""));
        text(s, s.replaceFirst("x*", "\u00e9"));
        System.out.println("/w+/s/w* " + s.matches("\\w+\\s\\w*"));
        parts(s, s.split("\\w+\\s\\w*"));
        parts(s, s.split("\\w+\\s\\w*", limit));
        text(s, s.replaceAll("\\w+\\s\\w*", "<>"));
        text(s, s.replaceAll("\\w+\\s\\w*", ""));
        text(s, s.replaceFirst("\\w+\\s\\w*", "\u00e9"));
        System.out.println("[+--] " + s.matches("[+--]"));
        parts(s, s.split("[+--]"));
        parts(s, s.split("[+--]", limit));
        text(s, s.replaceAll("[+--]", "<>"));
        text(s, s.replaceAll("[+--]", ""));
        text(s, s.replaceFirst("[+--]", "\u00e9"));
        System.out.println("[\u00e9-\u00fc]+ " + s.matches("[\u00e9-\u00fc]+"));
        parts(s, s.split("[\u00e9-\u00fc]+"));
        parts(s, s.split("[\u00e9-\u00fc]+", limit));
        text(s, s.replaceAll("[\u00e9-\u00fc]+", "<>"));
        text(s, s.replaceAll("[\u00e9-\u00fc]+", ""));
        text(s, s.replaceFirst("[\u00e9-\u00fc]+", "\u00e9"));
        System.out.println("} " + s.matches("}"));
        parts(s, s.split("}"));
        parts(s, s.split("}", limit));
        text(s, s.replaceAll("}", "<>"));
        text(s, s.replaceAll("}", ""));
        text(s, s.replaceFirst("}", "\u00e9"));
        System.out.println("] " + s.matches("]"));
        parts(s, s.split("]"));
        parts(s, s.split("]", limit));
        text(s, s.replaceAll("]", "<>"));
        text(s, s.replaceAll("]", ""));
        text(s, s.replaceFirst("]", "\u00e9"));
        System.out.println("[a^] " + s.matches("[a^]"));
        parts(s, s.split("[a^]"));
        parts(s, s.split("[a^]", limit));
        text(s, s.replaceAll("[a^]", "<>"));
        text(s, s.replaceAll("[a^]", ""));
        text(s, s.replaceFirst("[a^]", "\u00e9"));
        System.out.println("[^^] " + s.matches("[^^]"));
        parts(s, s.split("[^^]"));
        parts(s, s.split("[^^]", limit));
        text(s, s.replaceAll("[^^]", "<>"));
        text(s, s.replaceAll("[^^]", ""));
        text(s, s.replaceFirst("[^^]", "\u00e9"));
        System.out.println("[a&b|(] " + s.matches("[a&b|(]"));
        parts(s, s.split("[a&b|(]"));
        parts(s, s.split("[a&b|(]", limit));
        text(s, s.replaceAll("[a&b|(]", "<>"));
        text(s, s.replaceAll("[a&b|(]", ""));
        text(s, s.replaceFirst("[a&b|(]", "\u00e9"));
        System.out.println("[0-5] " + s.matches("[\u0000-\u0005]"));
        parts(s, s.split("[\u0000-\u0005]"));
        parts(s, s.split("[\u0000-\u0005]", limit));
        text(s, s.replaceAll("[\u0000-\u0005]", "<>"));
        text(s, s.replaceAll("[\u0000-\u0005]", ""));
        text(s, s.replaceFirst("[\u0000-\u0005]", "\u00e9"));
    }

    static int calls;

    static String next() {
        calls++;
        return calls == 1 ? "a b" : null;
    }

    public static void main(String[] args) {
        for (String s : TEXTS) {
            text(s, s);
            for (int limit = -1; limit < 4; limit++) {
                first(s, limit);
                second(s, limit);
            }
        }
        // The limit is a constant or a variable, and the pattern may be one of a field.
        parts("", "k=v=w".split("=", 2));
        parts("", "a,b".split(COMMA));
        parts("", (args.length == 0 ? "d,e" : "f").split(","));
        parts("", (args.length == 0 ? "d,e" : "f").split(",", 1));
        System.out.println("a1b22c".split("\\d+")[2]);
        // The pattern is not known before the program runs, or has groups.
        parts("", "a,b".split(args.length == 0 ? "(,)" : ","));
        parts("", "a,b".split("(,)", ",".length()));
        java.util.function.BiFunction<String, String, String[]> split = String::split;
        parts("", split.apply("a,b", COMMA));
        System.out.println("a,b".matches("(a|b),b") + "a,b".replaceAll(",", "$0$0"));

        // Each part lives without the text and the other parts.
        String kept = new StringBuilder("left right").reverse().toString().split(" ")[1];
        System.out.println(kept);
        String[] parts = "p q".split(" ");
        parts[0] = null;
        System.out.println(parts[1]);

        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 20000; i++) many.append(i).append(i % 3 == 0 ? ", " : ",");
        String[] numbers = many.toString().split(",\\s*");
        long sum = 0;
        for (String number : numbers) sum += Integer.parseInt(number);
        System.out.println(numbers.length + " " + sum + " " + many.toString().replaceAll("[^,]", "").length());

        System.out.println(next().split(" ").length);
        try {
            next().split(" ");
        } catch (NullPointerException e) {
            System.out.println(calls);
        }
    }
}
