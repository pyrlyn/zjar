package com.example;

import java.text.Collator;

/** There are no rules for the order of texts in a language. */
public class Main {
    public static void main(String[] args) {
        System.out.println(Collator.getInstance().compare("a", "B"));
    }
}
