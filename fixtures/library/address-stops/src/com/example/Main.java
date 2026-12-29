package com.example;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.URL;

/** Addresses that zjar knows, but not what is there. `expected.stops` has what it says for each argument. */
public final class Main {
    public static void main(String[] args) throws IOException {
        System.out.println("before");
        if (args.length == 0) return;
        if (args[0].equals("proxy")) new Socket(new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(1080)));
        System.out.println(new URL(args[0]).openConnection().getContentLength());
        System.out.println("after");
    }
}
