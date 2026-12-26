package com.example;

import java.util.Arrays;

/** The list writes through to the array, which has the list. */
public class Main {
    public static void main(String[] args) {
        Object[] array = {"a", null};
        array[1] = Arrays.asList(array);
        System.out.println(array.length);
    }
}
