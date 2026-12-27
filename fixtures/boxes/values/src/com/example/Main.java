package com.example;

public final class Main {
    static final class Ratio extends Number {
        private final int up;
        private final int down;

        Ratio(int up, int down) {
            this.up = up;
            this.down = down;
        }

        @Override
        public int intValue() {
            return up / down;
        }

        @Override
        public long longValue() {
            return up / down;
        }

        @Override
        public float floatValue() {
            return (float) up / down;
        }

        @Override
        public double doubleValue() {
            return (double) up / down;
        }
    }

    static Integer none;
    static Integer count = 126;
    static final Integer[] BOXES = {1, null, 300};

    static void conversions(Number number) {
        System.out.println(number + " " + number.byteValue() + " " + number.shortValue() + " " + number.intValue() + " " + number.longValue()
            + " " + number.floatValue() + " " + number.doubleValue() + " " + number.hashCode());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void compare(Object a, Object b) {
        try {
            System.out.println(a.equals(b) + " " + ((Comparable) a).compareTo(b));
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    static String kind(Object value) {
        if (value instanceof Integer) return "Integer " + ((Integer) value + 1);
        if (value instanceof Number) return "Number " + ((Number) value).intValue();
        if (value instanceof Character) return "Character " + (char) ((Character) value + 1);
        if (value instanceof Boolean) return "Boolean " + !((Boolean) value);
        return "other " + value;
    }

    /** The boxes from -128 to 127 are the same ones each time (JLS 5.1.7). */
    static void same() {
        int ints = 0;
        int longs = 0;
        int shorts = 0;
        int bytes = 0;
        int chars = 0;
        for (int i = -200; i < 200; i++) {
            Integer a = i;
            Integer b = i;
            if (a == b) ints++;
            Long c = (long) i;
            Long d = (long) i;
            if (c == d) longs++;
            Short e = (short) i;
            Short f = (short) i;
            if (e == f) shorts++;
            Byte g = (byte) i;
            Byte h = (byte) i;
            if (g == h) bytes++;
            if (i < 0) continue;
            Character j = (char) i;
            Character k = (char) i;
            if (j == k) chars++;
            if (!a.equals(b) || a != i || c != i || e != i || g != (byte) i || j != i) System.out.println("wrong " + i);
        }
        System.out.println(ints + " " + longs + " " + shorts + " " + bytes + " " + chars);
        Long far = (1L << 32) + 5;
        System.out.println(far + " " + far.intValue());
        Boolean yes = true;
        Boolean no = false;
        System.out.println((yes == Boolean.TRUE) + " " + (no == Boolean.FALSE) + " " + (yes == no) + " " + (Boolean.toString(true) == "true"));
        Double x = 1.0;
        Double y = 1.0;
        System.out.println((x == y) + " " + x.equals(y));
    }

    /** `+` takes these as they are. It calls `String.valueOf` for other objects first. */
    static void text(Byte a, Short b, Integer c, Long d, Float e, Double f, Character g, Boolean h) {
        System.out.println(a + " " + b + " " + c + " " + d + " " + e + " " + f + " " + g + " " + h);
    }

    static void arrays() {
        Number[] numbers = new Integer[3];
        numbers[0] = 5;
        numbers[2] = 1000;
        try {
            numbers[1] = 2.5;
        } catch (ArrayStoreException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(numbers[0] + " " + numbers[1] + " " + (Integer) numbers[2] + " " + (numbers instanceof Integer[]));
        Long[][] table = new Long[2][3];
        table[1][2] = 7L;
        table[0][0] = table[1][2];
        long total = 0;
        for (Long[] row : table) for (Long cell : row) total += cell == null ? 1 : cell;
        System.out.println(total);
    }

    @SuppressWarnings("removal")
    static void made() {
        Integer a = new Integer(5);
        System.out.println((a == Integer.valueOf(5)) + " " + a.equals(5) + " " + new Boolean(true) + new Character('c') + new Double(2) + new Byte((byte) 3));
    }

    public static void main(String[] args) {
        conversions((byte) -3);
        conversions((short) 300);
        conversions(70000);
        conversions(1L << 40 | 200);
        conversions(-300.75f);
        conversions(1e10);
        conversions(Double.NaN);
        Number ratio = new Ratio(1000, 3);
        System.out.println(ratio.byteValue() + " " + ratio.shortValue() + " " + ratio.doubleValue());

        Comparable<?>[] values = {1, 1L, (short) 1, (byte) 1, 1f, 1.0, 'a', true, "1", null};
        for (Object value : values) System.out.println(kind(value));
        compare(1, 2);
        compare(5, 5);
        compare(Integer.MIN_VALUE, Integer.MAX_VALUE);
        compare(3L, 1L << 50);
        compare((short) 9, (short) -9);
        compare((byte) 9, (byte) 100);
        compare('a', 'z');
        compare(true, false);
        compare(false, true);
        compare(0.0, -0.0);
        compare(Double.NaN, Double.NaN);
        compare(Double.NaN, Double.POSITIVE_INFINITY);
        compare(1f, 1.5f);
        compare(-0f, 0f);
        compare(1, 1L);
        compare('a', "a");
        compare(1, null);
        compare(true, null);
        compare(1.0, null);

        same();
        made();
        arrays();
        text((byte) -1, (short) -2, -3, -4L, -5.5f, -6.5, 'g', true);
        text(null, null, null, null, null, null, null, null);
        text(Byte.MIN_VALUE, Short.MIN_VALUE, Integer.MIN_VALUE, Long.MIN_VALUE, Float.MIN_VALUE, Double.MIN_VALUE, '\uFFFD', false);
        for (int i = 0; i < 5; i++) count++;
        System.out.println(count);
        int sum = 0;
        for (Integer box : BOXES) if (box != null) sum += box;
        System.out.println(sum);
        try {
            sum += none;
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            for (int box : BOXES) sum += box;
        } catch (NullPointerException e) {
            System.out.println(sum);
        }
        try {
            Object text = "text";
            sum = (Integer) text;
        } catch (ClassCastException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(Boolean.hashCode(true) + " " + Boolean.FALSE.hashCode() + " " + Long.hashCode(-1L << 33) + " " + Double.hashCode(1.5) + " " + Float.valueOf(1.5f).hashCode() + " " + Character.hashCode('x'));
    }
}
