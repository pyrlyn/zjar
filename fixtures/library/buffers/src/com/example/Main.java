package com.example;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Random calls on buffers that share their storage. Each line has a hash of what the calls gave and left. */
public class Main {
    interface Act { Object run() throws Exception; }

    static final Random random = new Random(17);

    static String shown(Buffer b) {
        return b.position() + "/" + b.limit() + "/" + b.capacity() + (b.isReadOnly() ? "r" : "") + (b.isDirect() ? "d" : "") + (b.hasArray() ? "a" + b.arrayOffset() : "");
    }

    static String shown(Object o) {
        if (o instanceof CharBuffer c) return "chars " + shown((Buffer) c) + c.order() + c;
        if (o instanceof ByteBuffer c) return c + shown((Buffer) c) + c.order();
        if (o instanceof ShortBuffer c) return c + shown((Buffer) c) + c.order();
        if (o instanceof IntBuffer c) return c + shown((Buffer) c) + c.order();
        if (o instanceof LongBuffer c) return c + shown((Buffer) c) + c.order();
        if (o instanceof FloatBuffer c) return c + shown((Buffer) c) + c.order();
        if (o instanceof DoubleBuffer c) return c + shown((Buffer) c) + c.order();
        return String.valueOf(o);
    }

    static int number() {
        return switch (random.nextInt(12)) {
            case 0 -> -1;
            case 1 -> 0;
            case 2 -> random.nextInt(60);
            case 3 -> Integer.MAX_VALUE;
            case 4 -> Integer.MIN_VALUE;
            default -> random.nextInt(9);
        };
    }

    static Buffer common(Buffer b) {
        return switch (random.nextInt(10)) {
            case 0 -> b.position(number());
            case 1 -> b.limit(number());
            case 2 -> b.mark();
            case 3 -> b.reset();
            case 4 -> b.clear();
            case 5 -> b.flip();
            case 6 -> b.rewind();
            case 7 -> b.slice();
            case 8 -> b.slice(number(), number());
            default -> b.duplicate();
        };
    }

    static Object typed(ByteBuffer b, ByteBuffer other) {
        int i = number(), j = number(), k = number();
        byte[] some = new byte[random.nextInt(6)];
        for (int n = 0; n < some.length; n++) some[n] = (byte) random.nextInt(5);
        switch (random.nextInt(22)) {
            case 0: return b.get();
            case 1: return b.put((byte) random.nextInt(5));
            case 2: return b.get(i);
            case 3: return b.put(i, (byte) random.nextInt(5));
            case 4: return shown(b.get(some)) + Arrays.toString(some);
            case 5: return shown(b.get(some, i, j)) + Arrays.toString(some);
            case 6: return shown(b.get(i, some)) + Arrays.toString(some);
            case 7: return shown(b.get(i, some, j, k)) + Arrays.toString(some);
            case 8: return b.put(some);
            case 9: return b.put(some, i, j);
            case 10: return b.put(i, some);
            case 11: return b.put(i, some, j, k);
            case 12: return b.put(other);
            case 13: return b.put(i, other, j, k);
            case 14: return b.compact();
            case 15: return b.equals(other) + " " + b.compareTo(other) + " " + b.mismatch(other);
            case 16: return b.hashCode();
            case 17: return b.array().length;
            case 18: return b.arrayOffset();
            case 19: return b.asReadOnlyBuffer();
            case 20: return b.put(b);
            default: return b.equals("") + " " + b.duplicate().equals(b) + b.hasRemaining() + b.remaining();
        }
    }

    static Object typed(CharBuffer b, CharBuffer other) {
        int i = number(), j = number(), k = number();
        char[] some = new char[random.nextInt(6)];
        for (int n = 0; n < some.length; n++) some[n] = (char) ('a' + random.nextInt(5));
        switch (random.nextInt(22)) {
            case 0: return b.get();
            case 1: return b.put((char) ('a' + random.nextInt(5)));
            case 2: return b.get(i);
            case 3: return b.put(i, (char) ('a' + random.nextInt(5)));
            case 4: return shown(b.get(some)) + Arrays.toString(some);
            case 5: return shown(b.get(some, i, j)) + Arrays.toString(some);
            case 6: return shown(b.get(i, some)) + Arrays.toString(some);
            case 7: return shown(b.get(i, some, j, k)) + Arrays.toString(some);
            case 8: return b.put(some);
            case 9: return b.put(some, i, j);
            case 10: return b.put(i, some);
            case 11: return b.put(i, some, j, k);
            case 12: return b.put(other);
            case 13: return b.put(i, other, j, k);
            case 14: return b.compact();
            case 15: return b.equals(other) + " " + b.compareTo(other) + " " + b.mismatch(other);
            case 16: return b.hashCode();
            case 17: return b.array().length;
            case 18: return b.arrayOffset();
            case 19: return b.asReadOnlyBuffer();
            case 20: return b.put(b);
            default: return b.equals("") + " " + b.duplicate().equals(b) + b.hasRemaining() + b.remaining();
        }
    }

    static Object typed(ShortBuffer b, ShortBuffer other) {
        int i = number(), j = number(), k = number();
        short[] some = new short[random.nextInt(6)];
        for (int n = 0; n < some.length; n++) some[n] = (short) random.nextInt(5);
        switch (random.nextInt(22)) {
            case 0: return b.get();
            case 1: return b.put((short) random.nextInt(5));
            case 2: return b.get(i);
            case 3: return b.put(i, (short) random.nextInt(5));
            case 4: return shown(b.get(some)) + Arrays.toString(some);
            case 5: return shown(b.get(some, i, j)) + Arrays.toString(some);
            case 6: return shown(b.get(i, some)) + Arrays.toString(some);
            case 7: return shown(b.get(i, some, j, k)) + Arrays.toString(some);
            case 8: return b.put(some);
            case 9: return b.put(some, i, j);
            case 10: return b.put(i, some);
            case 11: return b.put(i, some, j, k);
            case 12: return b.put(other);
            case 13: return b.put(i, other, j, k);
            case 14: return b.compact();
            case 15: return b.equals(other) + " " + b.compareTo(other) + " " + b.mismatch(other);
            case 16: return b.hashCode();
            case 17: return b.array().length;
            case 18: return b.arrayOffset();
            case 19: return b.asReadOnlyBuffer();
            case 20: return b.put(b);
            default: return b.equals("") + " " + b.duplicate().equals(b) + b.hasRemaining() + b.remaining();
        }
    }

    static Object typed(IntBuffer b, IntBuffer other) {
        int i = number(), j = number(), k = number();
        int[] some = new int[random.nextInt(6)];
        for (int n = 0; n < some.length; n++) some[n] = random.nextInt(5);
        switch (random.nextInt(22)) {
            case 0: return b.get();
            case 1: return b.put(random.nextInt(5));
            case 2: return b.get(i);
            case 3: return b.put(i, random.nextInt(5));
            case 4: return shown(b.get(some)) + Arrays.toString(some);
            case 5: return shown(b.get(some, i, j)) + Arrays.toString(some);
            case 6: return shown(b.get(i, some)) + Arrays.toString(some);
            case 7: return shown(b.get(i, some, j, k)) + Arrays.toString(some);
            case 8: return b.put(some);
            case 9: return b.put(some, i, j);
            case 10: return b.put(i, some);
            case 11: return b.put(i, some, j, k);
            case 12: return b.put(other);
            case 13: return b.put(i, other, j, k);
            case 14: return b.compact();
            case 15: return b.equals(other) + " " + b.compareTo(other) + " " + b.mismatch(other);
            case 16: return b.hashCode();
            case 17: return b.array().length;
            case 18: return b.arrayOffset();
            case 19: return b.asReadOnlyBuffer();
            case 20: return b.put(b);
            default: return b.equals("") + " " + b.duplicate().equals(b) + b.hasRemaining() + b.remaining();
        }
    }

    static Object typed(LongBuffer b, LongBuffer other) {
        int i = number(), j = number(), k = number();
        long[] some = new long[random.nextInt(6)];
        for (int n = 0; n < some.length; n++) some[n] = random.nextLong();
        switch (random.nextInt(22)) {
            case 0: return b.get();
            case 1: return b.put(random.nextLong());
            case 2: return b.get(i);
            case 3: return b.put(i, random.nextLong());
            case 4: return shown(b.get(some)) + Arrays.toString(some);
            case 5: return shown(b.get(some, i, j)) + Arrays.toString(some);
            case 6: return shown(b.get(i, some)) + Arrays.toString(some);
            case 7: return shown(b.get(i, some, j, k)) + Arrays.toString(some);
            case 8: return b.put(some);
            case 9: return b.put(some, i, j);
            case 10: return b.put(i, some);
            case 11: return b.put(i, some, j, k);
            case 12: return b.put(other);
            case 13: return b.put(i, other, j, k);
            case 14: return b.compact();
            case 15: return b.equals(other) + " " + b.compareTo(other) + " " + b.mismatch(other);
            case 16: return b.hashCode();
            case 17: return b.array().length;
            case 18: return b.arrayOffset();
            case 19: return b.asReadOnlyBuffer();
            case 20: return b.put(b);
            default: return b.equals("") + " " + b.duplicate().equals(b) + b.hasRemaining() + b.remaining();
        }
    }

    static Object typed(FloatBuffer b, FloatBuffer other) {
        int i = number(), j = number(), k = number();
        float[] some = new float[random.nextInt(6)];
        for (int n = 0; n < some.length; n++) some[n] = random.nextInt(4) / 2f;
        switch (random.nextInt(22)) {
            case 0: return b.get();
            case 1: return b.put(random.nextInt(4) / 2f);
            case 2: return b.get(i);
            case 3: return b.put(i, random.nextInt(4) / 2f);
            case 4: return shown(b.get(some)) + Arrays.toString(some);
            case 5: return shown(b.get(some, i, j)) + Arrays.toString(some);
            case 6: return shown(b.get(i, some)) + Arrays.toString(some);
            case 7: return shown(b.get(i, some, j, k)) + Arrays.toString(some);
            case 8: return b.put(some);
            case 9: return b.put(some, i, j);
            case 10: return b.put(i, some);
            case 11: return b.put(i, some, j, k);
            case 12: return b.put(other);
            case 13: return b.put(i, other, j, k);
            case 14: return b.compact();
            case 15: return b.equals(other) + " " + b.compareTo(other) + " " + b.mismatch(other);
            case 16: return b.hashCode();
            case 17: return b.array().length;
            case 18: return b.arrayOffset();
            case 19: return b.asReadOnlyBuffer();
            case 20: return b.put(b);
            default: return b.equals("") + " " + b.duplicate().equals(b) + b.hasRemaining() + b.remaining();
        }
    }

    static Object typed(DoubleBuffer b, DoubleBuffer other) {
        int i = number(), j = number(), k = number();
        double[] some = new double[random.nextInt(6)];
        for (int n = 0; n < some.length; n++) some[n] = random.nextInt(4) / 4.0;
        switch (random.nextInt(22)) {
            case 0: return b.get();
            case 1: return b.put(random.nextInt(4) / 4.0);
            case 2: return b.get(i);
            case 3: return b.put(i, random.nextInt(4) / 4.0);
            case 4: return shown(b.get(some)) + Arrays.toString(some);
            case 5: return shown(b.get(some, i, j)) + Arrays.toString(some);
            case 6: return shown(b.get(i, some)) + Arrays.toString(some);
            case 7: return shown(b.get(i, some, j, k)) + Arrays.toString(some);
            case 8: return b.put(some);
            case 9: return b.put(some, i, j);
            case 10: return b.put(i, some);
            case 11: return b.put(i, some, j, k);
            case 12: return b.put(other);
            case 13: return b.put(i, other, j, k);
            case 14: return b.compact();
            case 15: return b.equals(other) + " " + b.compareTo(other) + " " + b.mismatch(other);
            case 16: return b.hashCode();
            case 17: return b.array().length;
            case 18: return b.arrayOffset();
            case 19: return b.asReadOnlyBuffer();
            case 20: return b.put(b);
            default: return b.equals("") + " " + b.duplicate().equals(b) + b.hasRemaining() + b.remaining();
        }
    }

    static Object bytes(ByteBuffer b, ByteBuffer other) {
        int i = number();
        switch (random.nextInt(24)) {
            case 0: return b.getChar() + 0;
            case 1: return b.getChar(i) + 0;
            case 2: return b.putChar((char) random.nextInt());
            case 3: return b.putChar(i, (char) random.nextInt());
            case 4: return b.getShort();
            case 5: return b.getShort(i);
            case 6: return b.putShort((short) random.nextInt());
            case 7: return b.putShort(i, (short) random.nextInt());
            case 8: return b.getInt();
            case 9: return b.getInt(i);
            case 10: return b.putInt(random.nextInt());
            case 11: return b.putInt(i, random.nextInt());
            case 12: return b.getLong();
            case 13: return b.getLong(i);
            case 14: return b.putLong(random.nextLong());
            case 15: return b.putLong(i, random.nextLong());
            case 16: return b.getFloat();
            case 17: return b.getFloat(i);
            case 18: return b.putFloat(random.nextFloat());
            case 19: return b.putDouble(random.nextDouble());
            case 20: return b.putDouble(i, random.nextDouble()).getDouble(i);
            case 21: return b.order(random.nextBoolean() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
            case 22: return b.isDirect() ? "" : b.alignmentOffset(i, number());
            default: return b.isDirect() ? "" : b.alignedSlice(1 << random.nextInt(5));
        }
    }

    static Object chars(CharBuffer b, CharBuffer other) throws IOException {
        int i = number(), j = number();
        String text = "text \u20AC".substring(random.nextInt(4));
        switch (random.nextInt(16)) {
            case 0: return b.length() + b.toString() + b.isEmpty();
            case 1: return b.charAt(i);
            case 2: return b.subSequence(i, j);
            case 3: return b.append(random.nextInt(5) == 0 ? null : text);
            case 4: return b.append(text, i, j);
            case 5: return b.append('c');
            case 6: return b.put(text);
            case 7: return b.put(text, i, j);
            case 8: return b.read(other) + shown(other);
            case 9: return b.chars().sum();
            case 10: return new StringBuilder().append(b).append(b, 0, Math.min(1, b.length())).toString();
            case 11: return String.join("-", b, other);
            case 12: return CharBuffer.wrap(text, i, j);
            case 13: return CharBuffer.wrap(b);
            case 14: return CharBuffer.wrap(text);
            default: return b.codePoints().count();
        }
    }

    static Object view(ByteBuffer b) {
        return switch (random.nextInt(6)) {
            case 0 -> b.asCharBuffer();
            case 1 -> b.asShortBuffer();
            case 2 -> b.asIntBuffer();
            case 3 -> b.asLongBuffer();
            case 4 -> b.asFloatBuffer();
            default -> b.asDoubleBuffer();
        };
    }

    public static void main(String[] args) {
        int all = 0;
        int failed = 0;
        for (int round = 0; round < 3000; round++) {
            byte[] bytes = new byte[random.nextInt(50)];
            random.nextBytes(bytes);
            Buffer[] kept = new Buffer[10];
            kept[0] = random.nextBoolean() ? ByteBuffer.wrap(bytes) : ByteBuffer.allocateDirect(bytes.length).put(bytes).rewind();
            kept[1] = ((ByteBuffer) kept[0]).asReadOnlyBuffer();
            kept[2] = CharBuffer.wrap("some characters \u00E9\uD83D\uDE00".toCharArray(), random.nextInt(5), random.nextInt(10));
            for (int i = 3; i < 8; i++) kept[i] = heap(random.nextInt(8), random.nextInt(9));
            kept[8] = (Buffer) view((ByteBuffer) kept[0]);
            kept[9] = (Buffer) view(((ByteBuffer) kept[1]).order(ByteOrder.LITTLE_ENDIAN));
            StringBuilder log = new StringBuilder();
            for (int step = 0; step < 40; step++) {
                int at = random.nextInt(kept.length);
                Object result;
                try {
                    result = step(kept[at], kept[random.nextInt(kept.length)]);
                } catch (IllegalArgumentException | IllegalStateException | IndexOutOfBoundsException | UnsupportedOperationException | BufferUnderflowException | BufferOverflowException | IOException e) {
                    result = e;
                    failed++;
                }
                log.append(at).append(' ').append(shown(result)).append(' ').append(shown(kept[at])).append('\n');
                if (result instanceof Buffer b && random.nextInt(3) == 0 && b != kept[at]) kept[at] = b;
            }
            for (Buffer b : kept) log.append(b.hashCode()).append(' ');
            log.append(Arrays.toString(bytes));
            all = all * 31 + log.toString().hashCode();
            if (round < 3) System.out.println(log);
            if (round % 100 == 0) System.out.println(round + " " + all + " " + failed);
        }
        System.out.println(all + " " + failed);
    }

    static Object step(Buffer b, Buffer other) throws IOException {
        if (random.nextInt(4) == 0) return common(b);
        if (b instanceof ByteBuffer x) {
            ByteBuffer y = other instanceof ByteBuffer o ? o : x.duplicate();
            return switch (random.nextInt(4)) {
                case 0 -> view(x);
                case 1, 2 -> bytes(x, y);
                default -> typed(x, y);
            };
        }
        if (b instanceof CharBuffer x) {
            CharBuffer y = other instanceof CharBuffer o ? o : x.duplicate();
            return random.nextBoolean() ? chars(x, y) : typed(x, y);
        }
        if (b instanceof ShortBuffer x) return typed(x, other instanceof ShortBuffer o ? o : x.duplicate());
        if (b instanceof IntBuffer x) return typed(x, other instanceof IntBuffer o ? o : x.duplicate());
        if (b instanceof LongBuffer x) return typed(x, other instanceof LongBuffer o ? o : x.duplicate());
        if (b instanceof FloatBuffer x) return typed(x, other instanceof FloatBuffer o ? o : x.duplicate());
        return typed((DoubleBuffer) b, other instanceof DoubleBuffer o ? o : ((DoubleBuffer) b).duplicate());
    }

    static Buffer heap(int type, int size) {
        return switch (type) {
            case 0 -> ByteBuffer.allocate(size);
            case 1 -> CharBuffer.allocate(size);
            case 2 -> ShortBuffer.wrap(new short[size + 2], 1, size);
            case 3 -> IntBuffer.allocate(size);
            case 4 -> LongBuffer.allocate(size);
            case 5 -> FloatBuffer.wrap(new float[] {0f, -0f, Float.NaN, 1.5f});
            case 6 -> DoubleBuffer.wrap(new double[] {-0.0, 0.0, Double.NaN, Double.POSITIVE_INFINITY});
            default -> CharBuffer.wrap("a text of a string");
        };
    }
}
