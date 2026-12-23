package com.example;

/** Equal constants are one object in every class, and strings go wherever other objects go. */
public final class Main {
    static final String NAME = "name";
    static String kept;
    static final String[] TABLE = {"zero", "one", null, "one"};

    static class Holder {
        final String first;
        String second = "second";

        Holder(String first) {
            this.first = first;
        }

        String pick(boolean which) {
            return which ? first : second;
        }
    }

    interface Named {
        String name();
    }

    static class Fixed implements Named {
        public String name() {
            return "fixed";
        }
    }

    static class Field implements Named {
        String name = "field";

        public String name() {
            return name;
        }
    }

    static String constant() {
        return "constant";
    }

    static int same(Object a, Object b) {
        return a == b ? 1 : 0;
    }

    static String choose(int i, String a, String b, String c) {
        return i == 0 ? a : i == 1 ? b : c;
    }

    static String last(String[] of) {
        String last = "none";
        for (String s : of) {
            if (s == null) continue;
            last = s;
        }
        return last;
    }

    static int kind(Object o) {
        if (o instanceof String) return 1;
        if (o instanceof String[]) return 2;
        if (o instanceof Object[]) return 3;
        return 4;
    }

    static String cast(Object o) {
        try {
            return (String) o;
        } catch (ClassCastException e) {
            return "no string";
        }
    }

    static int store(Object[] array, Object value) {
        try {
            array[0] = value;
            return 1;
        } catch (ArrayStoreException e) {
            return 0;
        }
    }

    static String through(int i) {
        String s = "before";
        try {
            s = "in try";
            if (i == 0) throw new IllegalStateException();
            s = TABLE[i];
        } catch (IllegalStateException e) {
            s = s == "in try" ? "caught" : "wrong";
        } catch (ArrayIndexOutOfBoundsException e) {
            return s;
        } finally {
            kept = s;
        }
        return s;
    }

    public static void main(String[] args) {
        System.out.println(constant());
        System.out.println(same(constant(), Other.constant()));
        System.out.println(same(NAME, "na" + "me"));
        System.out.println(same("name", "names"));
        System.out.println(same("", Other.EMPTY));
        System.out.println(same("a", new Object()));

        for (int i = 0; i < 3; i++) System.out.println(choose(i, "x", constant(), null));
        System.out.println(last(TABLE));
        System.out.println(last(new String[2]));
        System.out.println(same(TABLE[1], TABLE[3]));

        Holder holder = new Holder("first");
        System.out.println(holder.pick(true));
        System.out.println(holder.pick(false));
        holder.second = holder.first;
        System.out.println(holder.pick(false));
        Named[] all = {new Fixed(), new Field()};
        for (Named named : all) System.out.println(named.name());

        System.out.println(kind("s"));
        System.out.println(kind(TABLE));
        System.out.println(kind(new String[1][1]));
        System.out.println(kind(holder));
        System.out.println(cast("a string"));
        System.out.println(cast(holder));
        System.out.println(cast(TABLE));
        System.out.println(cast(null));
        System.out.println(store(new String[1], "s"));
        System.out.println(store(new String[1], holder));
        System.out.println(store(new Holder[1], "s"));

        for (int i = 0; i < 5; i++) {
            System.out.println(through(i));
            System.out.println(kept);
        }
        // Each time around a constant is stored and dropped again.
        for (int i = 0; i < 100000; i++) {
            kept = "loop";
            holder.second = kept;
            TABLE[0] = holder.second;
        }
        System.out.println(TABLE[0]);
        kept = null;
        System.out.println(kept);
    }
}

class Other {
    static final String EMPTY = "";

    static String constant() {
        return "constant";
    }
}
