package com.example;

/** `CharSequence` and `Comparable`, of strings and of classes of the program. */
public final class Main {
    /** Every second character. */
    static class Half implements CharSequence, Comparable<Half> {
        final String of;

        Half(String of) {
            this.of = of;
        }

        @Override
        public int length() {
            return of.length() / 2;
        }

        @Override
        public char charAt(int index) {
            return of.charAt(index * 2);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new Half(of.substring(start * 2, end * 2));
        }

        @Override
        public String toString() {
            if (of.isEmpty()) return null;
            String all = "";
            for (int i = 0; i < length(); i++) all += charAt(i);
            return all;
        }

        @Override
        public int compareTo(Half other) {
            return length() - other.length();
        }
    }

    static <T extends Comparable<T>> T largest(T[] all) {
        T best = all[0];
        for (T t : all) {
            if (t.compareTo(best) > 0) best = t;
        }
        return best;
    }

    static void show(CharSequence s) {
        System.out.println(s.length() + " " + s.isEmpty() + " " + s + " " + (s instanceof String) + (s instanceof Comparable));
        try {
            System.out.println(s.charAt(1) + "" + s.subSequence(1, 2));
        } catch (StringIndexOutOfBoundsException e) {
            System.out.println(e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    static void compare(Object a, Object b) {
        try {
            System.out.println(((Comparable<Object>) a).compareTo(b));
        } catch (ClassCastException | NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    static void joined(CharSequence by, CharSequence... elements) {
        try {
            System.out.println(String.join(by, elements));
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    public static void main(String[] args) {
        show("text");
        show("");
        show("\u0416");
        show(new Half("t-e-x-t-"));
        show(new Half(""));
        System.out.println("a text".contains(new Half("t-e-x-t-")));
        System.out.println("a text".replace(new Half("t-e-"), new Half("T.E.")));
        System.out.println(String.join(new Half("+ "), "a", new Half("b-c-"), "d"));
        try {
            System.out.println("a".contains(new Half("")));
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        for (int i = 0; i < 3; i++) {
            try {
                System.out.println(i == 0 ? "a".replace(new Half(""), "b") : i == 1 ? "a".replace("b", new Half("")) : String.join("", "a", new Half("")));
            } catch (NullPointerException e) {
                System.out.println(e.getMessage());
            }
        }
        joined(new Half(""), "a");
        joined(new Half(""), "a", "b");
        joined(new Half(""), new Half(""), "b");
        joined("-", new Half(""), "b");
        System.out.println(largest(new String[] {"b", "abc", "ba", "az"}));
        System.out.println(largest(new Half[] {new Half("a-"), new Half("b-c-"), new Half("d-")}));
        compare("a", "b");
        compare("a", null);
        compare("a", new Half("a-"));
        compare(new Half("a-"), "a");
        CharSequence[] all = {"a", new Half("b-")};
        Object[] objects = all;
        System.out.println(objects.length + all[1].toString() + (objects instanceof CharSequence[]) + (objects instanceof Comparable[]));
    }
}
