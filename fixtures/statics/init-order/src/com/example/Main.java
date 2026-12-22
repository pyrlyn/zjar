package com.example;

// JVMS 5.5: what initializes a class or an interface, in which order, and
// what code sees of a class while it is being initialized.
public class Main {
    static int trace(int v) {
        System.out.println(v);
        return v;
    }

    static {
        trace(-1);
    }

    static int early(int which) {
        // Neither branch is taken: Never stays as it is.
        if (which == 1) return Never.touched;
        if (which == 2) Never.touched = 1;
        return 0;
    }

    public static void main(String[] args) {
        trace(0);
        trace(early(0));
        trace(Derived.CONSTANT); // inlined by javac, initializes nothing
        trace(Derived.inBase); // initializes Base only, which declares it
        trace(Derived.inherited()); // so does an inherited method
        trace(Derived.narrow); // the interfaces with a default method, then Derived
        trace(Plain.VALUE); // an interface without one waits for its own field
        trace(Upper.VALUE);
        trace(Lower.VALUE); // long done
        trace(First.fromSecond); // First needs Second, which reads First half done
        trace(Second.fromFirst);
        trace(First.own);
        for (int i = 0; i < 3; i++) trace(Counter.next()); // initialized once
        Setter.value = trace(Setter.value + trace(5)); // the read comes first
        trace(Setter.value);
        trace(Late.sum(trace(70), trace(71))); // arguments, then initialization
    }
}

class Never {
    static int touched = Main.trace(-99);
}

interface Upper {
    int VALUE = Main.trace(10);
}

interface Lower extends Upper {
    int VALUE = Main.trace(11);

    default void present() {}
}

interface Plain {
    int VALUE = Main.trace(12);

    static void helper() {}

    void abstractOnly();
}

interface Hidden {
    int VALUE = Main.trace(13);

    private void counts() {}
}

class Base {
    static {
        Main.trace(1);
    }

    static final int CONSTANT = 77;
    static int inBase = Main.trace(2);

    static int inherited() {
        return inBase + 1;
    }
}

abstract class Derived extends Base implements Hidden, Plain, Lower {
    static {
        Main.trace(3);
    }

    static byte narrow = (byte) Main.trace(300);
}

class First {
    static int fromSecond = Second.fromFirst;
    static int own = 8;

    static {
        Main.trace(fromSecond);
    }
}

class Second {
    static int fromFirst = First.own + 1; // First.own is still 0

    static {
        Main.trace(fromFirst);
    }
}

class Counter {
    static int count = Main.trace(40);

    static int next() {
        return ++count;
    }
}

class Setter {
    static int value = Main.trace(60);
}

class Late {
    static final int base = Main.trace(72);

    static int sum(int a, int b) {
        return a + b + base;
    }
}
