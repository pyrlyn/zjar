package com.example;

/** What an interface call selects in the classes that Gen.java writes, and `super` for default methods. */
public final class Main {
    static int name(Top top) {
        return top.name();
    }

    static int size(Top top) {
        return top.size();
    }

    static void show(Top top) {
        System.out.println(name(top));
        System.out.println(size(top));
    }

    public static void main(String[] args) {
        show(new Hidden());
        show(new Skip());
        show(new OfSub());
        show(new Mixed());
        show(new Chain());
        Ops ops = new Ops();
        show(ops);
        System.out.println(Ops.above(ops));
        System.out.println(Ops.direct(ops));
        System.out.println(Ops.inherited(ops));
        System.out.println(Ops.own(ops));
    }
}
