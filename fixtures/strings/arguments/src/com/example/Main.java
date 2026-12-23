package com.example;

/** The arguments of main. scripts/fixtures.sh runs this one with some, too. */
public final class Main {
    static String[] kept;

    static int same(String[] a, String s) {
        for (int i = 0; i < a.length; i++) {
            if (a[i] == s) return i;
        }
        return -1;
    }

    static String first(String[] a) {
        return a.length == 0 ? "none" : a[0];
    }

    public static void main(String[] args) {
        System.out.println(args.length);
        for (String s : args) System.out.println(s);
        // The caller drops what the method returns. The array drops it below.
        System.out.println(first(args));
        // Another object than the constant, also with the same text.
        System.out.println(same(args, "one"));
        if (kept != null) return;
        kept = args;
        if (args.length > 1) {
            args[0] = args[1];
            args[1] = "replaced";
        }
        main(new String[] {"one", args.length == 0 ? null : args[0]});
        System.out.println(kept.length);
    }
}
