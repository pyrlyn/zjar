package com.example;

/** The constructor of a string in an argument changes none of the variables. */
public final class Main {
    static final class Box {
        Object value;
    }

    static Object shared;

    static void print(int number, Object first, String text) {
        System.out.println(number + text + (first == null));
    }

    public static void main(String[] args) {
        char[] chars = {'a', 'b'};
        Box second = new Box();
        shared = second;
        Box box = new Box();
        print(1, null, new String(chars));
        box.value = second;
        second.value = box;
        System.out.println(box.value == second);
    }
}
