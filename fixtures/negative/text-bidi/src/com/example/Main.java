package com.example;

import java.text.Bidi;

/** Texts in two directions are not there. */
public class Main {
    public static void main(String[] args) {
        System.out.println(new Bidi("abc", Bidi.DIRECTION_LEFT_TO_RIGHT).isLeftToRight());
    }
}
