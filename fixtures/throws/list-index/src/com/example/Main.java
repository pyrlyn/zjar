package com.example;

import java.util.ArrayList;
import java.util.List;

public class Main {
    static String last(List<String> list) {
        return list.get(list.size());
    }

    public static void main(String[] args) {
        List<String> list = new ArrayList<>();
        list.add("a");
        System.out.println(last(list));
    }
}
