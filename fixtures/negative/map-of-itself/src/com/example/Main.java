package com.example;

import java.util.HashMap;
import java.util.Map;

/** The map is a value of its own entry. */
public class Main {
    public static void main(String[] args) {
        Map<String, Object> map = new HashMap<>();
        map.put("self", map);
        System.out.println(map);
    }
}
