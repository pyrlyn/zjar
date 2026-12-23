package com.example;

/** `invokespecial` of methods, and methods that only look overridden, in the classes that Gen.java writes. */
public final class Main {
    static final class Last extends Ops {
        @Override
        public int name() {
            return 9;
        }

        @Override
        public int size() {
            return 10;
        }
    }

    static void run(Ops ops) {
        System.out.println(ops.own());
        System.out.println(ops.exact());
        System.out.println(ops.above());
        System.out.println(ops.inherited());
        System.out.println(ops.ownInherited());
        System.out.println(Ops.own(ops));
        System.out.println(Ops.exact(ops));
        System.out.println(Ops.above(ops));
        System.out.println(Ops.inherited(ops));
        System.out.println(Ops.ownInherited(ops));
        System.out.println(ops.name());
        System.out.println(ops.size());
    }

    public static void main(String[] args) {
        run(new Ops());
        run(new Last());
        Top top = new Hiding();
        System.out.println(top.name());
        System.out.println(top.size());
        top = new Strong();
        System.out.println(top.name());
    }
}
