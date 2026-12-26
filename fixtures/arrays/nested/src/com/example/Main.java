package com.example;

/**
 * Arrays of arrays: rows that several arrays share, that replace each other,
 * and that outlive the array they were in. As with the arrays in ownership,
 * one that is never freed is reported and one that is freed too early prints
 * other numbers.
 */
public final class Main {
    static int[][] kept;
    static final long[][] table = {{1, 2}, null, {}, {3}};
    static byte[][][] cube = new byte[2][3][];

    private Main() {
    }

    static int[] range(int n) {
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = i + 1;
        return a;
    }

    static int sum(int[][] rows) {
        int s = 0;
        for (int[] row : rows) {
            if (row == null) {
                s = s * 31 - 1;
                continue;
            }
            for (int x : row) s = s * 31 + x;
        }
        return s;
    }

    static int[][] triangle(int n) {
        int[][] rows = new int[n][];
        for (int i = 0; i < n; i++) {
            rows[i] = new int[i + 1];
            rows[i][0] = rows[i][i] = 1;
            for (int j = 1; j < i; j++) rows[i][j] = rows[i - 1][j - 1] + rows[i - 1][j];
        }
        return rows;
    }

    static long[][] product(long[][] a, long[][] b) {
        long[][] c = new long[a.length][b[0].length];
        for (int i = 0; i < c.length; i++)
            for (int j = 0; j < c[i].length; j++)
                for (int k = 0; k < b.length; k++) c[i][j] += a[i][k] * b[k][j];
        return c;
    }

    // Only the row lives on.
    static int[] row(int n) {
        return triangle(n)[n - 1];
    }

    // The store drops the last reference to what the element held, also when
    // that is the array on the stack.
    static int replaced() {
        int[][] rows = {range(2), range(3)};
        int[] old = rows[0];
        rows[0] = rows[1];
        rows[1] = null;
        rows[0] = rows[0];
        int before = sum(rows) * 7 + old[1];
        return before + (rows[0] = range(4))[3] + rows[0].length;
    }

    static int shared() {
        int[] one = range(3);
        int[][] rows = {one, one, one};
        rows[1][1] = 9;
        rows[0] = null;
        one = null;
        return sum(rows);
    }

    static void swap(int[][] rows, int i, int j) {
        int[] row = rows[i];
        rows[i] = rows[j];
        rows[j] = row;
    }

    static int swapped() {
        int[][] rows = triangle(5);
        for (int i = 0, j = 4; i < j; i++, j--) swap(rows, i, j);
        return sum(rows);
    }

    static int dropWhileRead(int[][] rows) {
        return rows[1][index(rows = null)] + (rows == null ? 100 : 0);
    }

    static int index(int[][] ignored) {
        return 1;
    }

    static int fields() {
        kept = new int[][] {range(2), range(1)};
        int[][] old = kept;
        kept[1] = range(5);
        kept = new int[][] {old[1], old[0], kept[0]};
        old[0] = null;
        return sum(kept) + sum(old);
    }

    static int depth3(int n) {
        int[][][] a = new int[n][n + 1][n + 2];
        int k = 0;
        for (int[][] b : a) for (int[] c : b) for (int i = 0; i < c.length; i++) c[i] = k++;
        int[][] middle = a[n - 1];
        a = null;
        int[] last = middle[n];
        middle = null;
        return last[n + 1];
    }

    static int sizes() {
        int[][][] none = new int[0][5][7];
        int[][][] open = new int[2][3][];
        char[][] empty = new char[4][0];
        return none.length * 1000 + open[1].length * 100 + (open[1][2] == null ? 10 : 0) + empty[3].length;
    }

    // One of several rows, or none, reaches the end.
    static int[] choose(int[][] rows, int n) {
        int[] found = null;
        for (int[] row : rows) {
            if (row == null) continue;
            if (row.length > n) return row;
            if (row.length == n) found = row;
        }
        return n > 8 ? rows[0] : found;
    }

    static boolean life() {
        boolean[][] cells = new boolean[6][6];
        cells[1][2] = cells[2][3] = cells[3][1] = cells[3][2] = cells[3][3] = true;
        for (int round = 0; round < 4; round++) {
            boolean[][] next = new boolean[6][6];
            for (int y = 1; y < 5; y++) {
                for (int x = 1; x < 5; x++) {
                    int n = 0;
                    for (int d = 0; d < 9; d++) if (d != 4 && cells[y + d / 3 - 1][x + d % 3 - 1]) n++;
                    next[y][x] = n == 3 || n == 2 && cells[y][x];
                }
            }
            cells = next;
        }
        return cells[4][4] && cells[4][3] && !cells[1][2];
    }

    static void print(int[] a) {
        System.out.println(a == null ? -1 : a.length);
    }

    public static void main(String[] args) {
        System.out.println(sum(triangle(7)));
        long[][] f = {{1, 1}, {1, 0}};
        long[][] p = {{1, 0}, {0, 1}};
        for (int i = 0; i < 50; i++) p = product(p, f);
        System.out.println(p[0][1]);
        System.out.println(row(6)[2]);
        System.out.println(replaced());
        System.out.println(shared());
        System.out.println(swapped());
        System.out.println(dropWhileRead(triangle(3)));
        System.out.println(fields());
        System.out.println(depth3(3));
        System.out.println(sizes());
        for (int n = 0; n < 10; n += 3) print(choose(new int[][] {null, range(3), range(5)}, n));
        System.out.println(life() ? 1 : 0);
        for (long[] row : table) System.out.println(row == null ? -1 : row.length);
        cube[1][2] = new byte[] {7};
        cube[0] = cube[1];
        cube[1] = null;
        System.out.println(cube[0][2][0]);
        double[][] d = {{0.5}, {0.25, 2}};
        System.out.println(d[1][0] * d[1][1] + d[0][0]);
        float[][][][] deep = new float[1][2][3][4];
        System.out.println(deep[0][1][2][3]);
        short[][] s = {{1}, {-2}};
        s[0][0] -= s[1][0];
        System.out.println(s[0][0]);
        triangle(4);
    }
}
