package com.example;

/** Only arrays can be cloned. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        System.out.println(new Main().copy() == null);
    }

    Object copy() {
        try {
            return clone();
        } catch (CloneNotSupportedException e) {
            return null;
        }
    }
}
