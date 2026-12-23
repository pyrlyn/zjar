package com.example;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.Serializable;

/** An object can be Serializable, but nothing writes it. */
public final class Main {
    public static void main(String[] args) throws IOException {
        Runnable action = (Runnable & Serializable) () -> System.out.println(1);
        ObjectOutputStream out = new ObjectOutputStream(new ByteArrayOutputStream());
        out.writeObject(action);
    }
}
