package com.example;

/** Uses the generated Full, Bare, Open and Other. */
public final class Main {
    private Main() {
    }

    static void show(Record one, Record same, Record other) {
        System.out.println(one + " " + one.hashCode());
        System.out.println(one.equals(same) + " " + one.equals(other) + " " + one.getClass().isRecord());
    }

    public static void main(String[] args) {
        show(new Full(1, 2), new Full(3, 2), new Full(1, 3));
        show(new Bare(1, 2), new Bare(3, 2), new Bare(1, 3));
        show(new Open(1, 2), new Open(3, 2), new Open(1, 3));
        System.out.println(new Full(1, 2).equals(new Bare(1, 2)));
        System.out.println(Other.class.isRecord());
    }
}
