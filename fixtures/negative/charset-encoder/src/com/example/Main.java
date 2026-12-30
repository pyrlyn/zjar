package com.example;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.StandardCharsets;

/** An encoder of the program. */
public final class Main extends CharsetEncoder {
    Main() {
        super(StandardCharsets.UTF_8, 1, 1);
    }

    @Override
    protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
        return CoderResult.UNDERFLOW;
    }

    public static void main(String[] args) {
        System.out.println(new Main());
    }
}
