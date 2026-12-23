package com.example;

import lib.Answer;
import lib.Holder;
import lib.Inside;
import lib.Named;

public class Main {
    static void show(Answer a) {
        System.out.println(a);
    }

    public static void main(String[] args) {
        System.out.println(Answer.WHO + " " + Answer.who());
        // The class that make() returns is named only in its descriptor.
        show(Holder.make());
        System.out.println(Inside.hidden());
        // Three classes that no other constant names.
        System.out.println(Holder.field == null);
        System.out.println(Holder.count(null, null));
        System.out.println(Holder.rows());
        Named own = () -> "app";
        System.out.println(own.greet() + ", " + Holder.make().greet());
        System.out.println(Holder.twice(new Answer("own") {
            @Override
            public String toString() {
                return "sub " + text;
            }
        }));
        try {
            Holder.fail();
        } catch (Holder.Failure e) {
            System.out.println(e.getMessage() + " " + e.getClass().getName());
        }
    }
}
