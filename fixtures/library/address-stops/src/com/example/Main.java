package com.example;

import java.io.IOException;
import java.net.URL;

/** Addresses that zjar knows, but not what is there. `expected.stops` has what it says for each argument. */
public final class Main {
    public static void main(String[] args) throws IOException {
        System.out.println("before");
        if (args.length == 0) return;
        System.out.println(new URL(args[0]).openConnection().getContentLength());
        System.out.println("after");
    }
}
