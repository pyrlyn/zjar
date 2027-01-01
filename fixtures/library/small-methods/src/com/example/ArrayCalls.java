package com.example;

import java.io.*;
import java.util.*;
import java.util.function.*;

/** Arrays compared with comparators, prefixes and the rest of the calls on arrays. */
final class ArrayCalls {
    interface T {
        Object get() throws Throwable;
    }

    static void p(String w, T t) {
        String r;
        try {
            Object o = t.get();
            r = o instanceof Object[] x ? o.getClass().getName()
                    + Arrays.toString(x) : o instanceof int[] i ? Arrays.toString(i) : o instanceof long[] l ? Arrays.toString(l) : o instanceof double[] d ? Arrays.toString(d) : String.valueOf(o);
        } catch (Throwable e) {
            r = e.toString();
        }
        System.out.println(w + " = " + r.replace("\n","\\n").replace("\r","\\r").replace("\t","\\t"));
    }

    static String[] s(String... a) {
        return a;
    }

    static void main(String[] a) {
        String[][] ab = {
            s(), s("a"), s("b"), s("a","b"), s("a",null), s(null,"b"), null, s("a","b","c")
        };
        Comparator<String> bad = (x,y) -> {
            System.out.print("<" + x + y + ">");
            return String.valueOf(x).compareToIgnoreCase(String.valueOf(y));
        };
        for (String[] x : ab) for (String[] y : ab) {
            String n = Arrays.toString(x) + Arrays.toString(y);
            p("compare " + n, () -> Arrays.compare(x, y));
            p("compareC " + n, () -> Arrays.compare(x, y, bad));
            p("mismatch " + n, () -> Arrays.mismatch(x, y));
            p("mismatchC " + n, () -> Arrays.mismatch(x, y, bad));
            p("equalsC " + n, () -> Arrays.equals(x, y, bad));
        }
        String[] u = s("a","B","c","D"), v = s("x","a","b","c");
        for (int[] r : new int[][]{{0,2,1,3},{0,4,0,4},{1,1,2,2},{2,1,0,1},{-1,1,0,1},{0,5,0,1},{0,1,0,5},{0,1,3,2},{0,1,-1,2},{0,1,1,4}}) {
            String n = Arrays.toString(r);
            p("r compare " + n, () -> Arrays.compare(u, r[0], r[1], v, r[2], r[3]));
            p("r compareC " + n, () -> Arrays.compare(u, r[0], r[1], v, r[2], r[3], bad));
            p("r mismatch " + n, () -> Arrays.mismatch(u, r[0], r[1], v, r[2], r[3]));
            p("r mismatchC " + n, () -> Arrays.mismatch(u, r[0], r[1], v, r[2], r[3], bad));
            p("r equalsC " + n, () -> Arrays.equals(u, r[0], r[1], v, r[2], r[3], bad));
        }
        p("null cmp1", () -> Arrays.compare(u, v, null));
        p("null cmp2", () -> Arrays.mismatch(u, v, null));
        p("null cmp3", () -> Arrays.equals(u, v, null));
        p("null cmp4", () -> Arrays.compare(u,0,1,v,0,1,null));
        p("null cmp5", () -> Arrays.mismatch(u,0,1,v,0,1,null));
        p("null cmp6", () -> Arrays.equals(u,0,1,v,0,1,null));
        p("null cmp7", () -> Arrays.equals((String[])null,(String[])null,null));
        p("null cmp8", () -> Arrays.compare((String[])null,(String[])null,null));
        p("null arr", () -> Arrays.compare((String[])null,0,1,v,0,1));
        p("null arr2", () -> Arrays.mismatch(u,0,1,null,0,1));
        p("null arr3", () -> Arrays.compare(u,0,1,null,0,1,null));
        p("same", () -> Arrays.compare(u, u, bad));
        p("sameM", () -> Arrays.mismatch(u, u, bad));
        p("sameE", () -> Arrays.equals(u, u, bad));
        for (int[] r : new int[][]{{0,5},{1,4},{2,2},{3,2},{-1,2},{0,6},{1,3}}) {
            String n = Arrays.toString(r);
            p("pp int " + n, () -> {
                int[] q = {
                    1,2,3,4,5
                };
                Arrays.parallelPrefix(q, r[0], r[1], (x,y)->x*10+y);
                return q;
            });
            p("pp long " + n, () -> {
                long[] q = {
                    1,2,3,4,5
                };
                Arrays.parallelPrefix(q, r[0], r[1], (x,y)->x*10+y);
                return q;
            });
            p("pp dbl " + n, () -> {
                double[] q = {
                    1,2,3,4,5
                };
                Arrays.parallelPrefix(q, r[0], r[1], (x,y)->x*10+y);
                return q;
            });
            p("pp obj " + n, () -> {
                String[] q = {
                    "a","b","c","d","e"
                };
                Arrays.parallelPrefix(q, r[0], r[1], (x,y)->x+y);
                return q;
            });
        }
        p("pp all", () -> {
            int[] q = {
                1,2,3
            };
            Arrays.parallelPrefix(q, Integer::sum);
            return q;
        });
        p("pp empty", () -> {
            int[] q = {
            };
            Arrays.parallelPrefix(q, Integer::sum);
            return q;
        });
        p("pp null", () -> {
            Arrays.parallelPrefix(new int[3], null);
            return 1;
        });
        p("pp null2", () -> {
            Arrays.parallelPrefix((int[]) null, Integer::sum);
            return 1;
        });
        p("pp null3", () -> {
            Arrays.parallelPrefix((String[]) null, 0, 1, String::concat);
            return 1;
        });
        p("pp null4", () -> {
            Arrays.parallelPrefix((int[]) null, null);
            return 1;
        });
        p("pp null5", () -> {
            Arrays.parallelPrefix((int[]) null, 0, 1, null);
            return 1;
        });
        p("pp null6", () -> {
            Arrays.parallelPrefix(new int[2], 3, 1, null);
            return 1;
        });
        p("pp store", () -> {
            Object[] q = new String[]{"a","b"};
            Arrays.parallelPrefix(q, (x,y)->1);
            return q;
        });
        p("pp throw", () -> {
            int[] q = {
                1,0,3
            };
            Arrays.parallelPrefix(q, (x,y)->x/y);
            return q;
        });
        p("copyOf", () -> Arrays.copyOf(new Object[]{"a","b"}, 3, String[].class));
        p("copyOf2", () -> Arrays.copyOf(new Object[]{"a",1}, 2, String[].class));
        p("copyOf3", () -> Arrays.copyOf(new String[]{"a"}, 1, Object[].class));
        p("copyOf4", () -> Arrays.copyOf(new String[]{"a"}, -1, Object[].class));
        p("copyOf5", () -> Arrays.copyOf(new String[]{"a"}, 1, null));
        p("copyOf6", () -> Arrays.copyOf((String[])null, 1, Object[].class));
        p("copyOf7", () -> Arrays.copyOf((String[])null, -1, Object[].class));
        p("range", () -> Arrays.copyOfRange(new Object[]{"a","b","c"}, 1, 5, String[].class));
        p("range2", () -> Arrays.copyOfRange(new Object[]{"a",1,"c"}, 1, 2, String[].class));
        p("range3", () -> Arrays.copyOfRange(new Object[]{"a"}, 2, 3, String[].class));
        p("range4", () -> Arrays.copyOfRange(new Object[]{"a"}, 2, 1, String[].class));
        p("range5", () -> Arrays.copyOfRange(new Object[]{"a"}, -1, 1, String[].class));
        p("range6", () -> Arrays.copyOfRange((Object[])null, 2, 1, String[].class));
        p("range7", () -> Arrays.copyOfRange((Object[])null, 0, 1, String[].class));
        p("range8", () -> Arrays.copyOfRange(new Object[]{"a"}, 0, 1, null));
    }
}
