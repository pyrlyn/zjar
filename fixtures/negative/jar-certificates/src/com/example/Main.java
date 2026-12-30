package com.example;

import java.util.jar.JarEntry;

/** The signatures of JAR files. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(new JarEntry("a").getCertificates() == null);
    }
}
