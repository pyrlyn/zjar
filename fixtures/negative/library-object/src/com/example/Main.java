package com.example;

/** The class is in the JDK, and not in the JAR. */
public final class Main {
    public static void main(String[] args) throws java.net.SocketException {
        java.net.DatagramSocket b = new java.net.DatagramSocket();
        System.out.println(b == null ? 1 : 0);
    }
}
