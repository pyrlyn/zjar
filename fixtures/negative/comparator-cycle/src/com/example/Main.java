package com.example;

import java.util.Collections;
import java.util.Comparator;

/** The comparator of the library holds the one of the program, which holds that one. */
public final class Main implements Comparator<String> {
    private Comparator<String> reversed;

    @Override
    public int compare(String a, String b) {
        return a.compareTo(b);
    }

    public static void main(String[] args) {
        Main main = new Main();
        main.reversed = Collections.reverseOrder(main);
        System.out.println(main.reversed.compare("a", "b"));
    }
}
