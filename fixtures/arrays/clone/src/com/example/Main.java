package com.example;

public final class Main {
    static final class Point {
        final int x;

        Point(int x) {
            this.x = x;
        }
    }

    static int[] none;
    static Point[][] deep;

    static Point[] points() {
        Point[] points = {new Point(1), null, new Point(3)};
        return points.clone();
    }

    public static void main(String[] args) {
        boolean[] z = {true, false};
        byte[] b = {1, -2, 3};
        char[] c = {'a', '\u20ac'};
        short[] s = {-7, 300};
        int[] i = {5, Integer.MIN_VALUE};
        long[] j = {1L << 40, -1};
        float[] f = {1.5f, -0f};
        double[] d = {0.1, -0.0, 1e300};
        System.out.println(z.clone()[0] + " " + b.clone()[1] + " " + c.clone()[1] + " " + s.clone()[1] + " " + i.clone()[1] + " " + j.clone()[0] + " " + f.clone()[1] + " " + d.clone()[2]);
        System.out.println(z.clone().length + b.clone().length + c.clone().length + s.clone().length + i.clone().length + j.clone().length + f.clone().length + d.clone().length);
        System.out.println(new long[0].clone().length);

        int[] copy = i.clone();
        copy[0] = 9;
        System.out.println(i[0] + " " + copy[0] + " " + (i == copy));

        // Only the outer array is copied.
        int[][] rows = {{1, 2}, null, {3}};
        int[][] same = rows.clone();
        same[0][1] = 8;
        same[2] = new int[] {4};
        System.out.println(rows[0][1] + " " + rows[2][0] + " " + (rows[0] == same[0]) + " " + same[1]);

        Point[] points = points();
        Point[] more = points.clone();
        points[0] = null;
        points = null;
        System.out.println(more[0].x + more[2].x + " " + more[1]);

        // The copy has the type of the array, not of the variable.
        Object[] objects = new String[] {"one", "two"};
        Object[] copied = objects.clone();
        System.out.println((copied instanceof String[]) + " " + copied[1]);
        try {
            copied[0] = new Point(1);
        } catch (ArrayStoreException e) {
            System.out.println(e);
        }
        String[] arguments = args.clone();
        System.out.println(arguments.length);

        i.clone();
        for (int n = 0; n < 2; n++) {
            try {
                if (n == 0) none.clone(); else deep.clone();
            } catch (NullPointerException e) {
                System.out.println(e.getMessage());
            }
        }
    }
}
