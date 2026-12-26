package com.example;

import java.util.ArrayList;
import java.util.List;

/** The same list as collections/itself, without an answer. */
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
