package com.example;

import java.io.Serializable;

/** Every array is Serializable, so this one can hold itself. */
public final class Main {
    public static void main(String[] args) {
        Serializable[] values = new Serializable[1];
        values[0] = values;
        System.out.println(values[0] == values);
    }
}
