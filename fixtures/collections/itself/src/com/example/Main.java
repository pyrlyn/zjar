package com.example;

import java.util.ArrayList;
import java.util.List;

/** A list that could hold itself, and does not in the end. */
public class Main {
    public static void main(String[] args) {
        List<Object> list = new ArrayList<>();
        list.add("a");
        list.add(list);
        System.out.println(list + " " + list.indexOf("b") + " " + list.size());
        list.remove(1);
        System.out.println(list);
    }
}
