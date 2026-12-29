package com.example;

import java.util.function.IntSupplier;

/** The lines and files that the classes of Gen.java give. */
public class Main {
    static void show(IntSupplier code) {
        try {
            System.out.println(code.getAsInt());
        } catch (ArithmeticException e) {
            e.printStackTrace(System.out);
            StackTraceElement top = e.getStackTrace()[0];
            System.out.println(top.getFileName() + " " + top.getLineNumber());
        }
    }

    public static void main(String[] args) {
        show(Ops::none);
        show(Ops::empty);
        show(Ops::before);
        show(Ops::nearest);
        show(Ops::exact);
        show(Ops::same);
        show(Ops::after);
        show(Ops::zero);
        show(Ops::zeroLater);
        show(Ops::zeroTwice);
        show(Ops::zeroAfter);
        show(Ops::again);
        show(Ops::againLater);
        show(Ops::againElsewhere);
        show(Ops::large);
        show(Ops::largest);
        show(Ops::two);
        show(Ops::twoTurned);
        show(Ops::twoSame);
        show(Ops::twoExact);
        show(Calls::special);
        show(File0::none);
        show(File0::line);
        show(File1::none);
        show(File1::line);
        show(File2::none);
        show(File2::line);
        show(File3::none);
        show(File3::line);
    }
}
