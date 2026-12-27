package com.example;

/** The copy of an object counts as the object, so this one could refer to itself. */
public class Main implements Cloneable {
    Object other;

    public static void main(String[] args) throws CloneNotSupportedException {
        Main first = new Main();
        Main second = (Main) first.clone();
        first.other = second;
        System.out.println(second.other == null);
    }
}
