package com.example;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Path;

/** A file is not mapped to memory. */
public final class Main {
    public static void main(String[] args) throws IOException {
        System.out.println(FileChannel.open(Path.of("x")).map(FileChannel.MapMode.READ_ONLY, 0, 1));
    }
}
