package com.example;

// Each exception that the machine throws by itself, caught as its class, as a
// superclass and by none that does not match.
public class Main {
    static class Node {
        int value = 3;
        Square other;
        static int[] shared;

        int get() {
            return value;
        }
    }

    interface Shape {
        int sides();
    }

    static class Square implements Shape {
        public int sides() {
            return 4;
        }
    }

    static int action(int which, Node node, int[] ints, Object object, Object[] objects, Square[] squares, Shape shape, int n) {
        switch (which) {
            case 0: return node.value;
            case 1: node.value = n; return 1;
            case 2: return node.get();
            case 3: return shape.sides();
            case 4: return ints[n];
            case 5: ints[n] = 2; return 2;
            case 6: return ints.length;
            case 7: return ((Square) object).sides();
            case 8: return ((int[]) object).length;
            case 9: return ((Shape) object).sides();
            case 10: objects[n] = object; return 3;
            case 11: return new int[n].length;
            case 12: return new long[2][n].length;
            case 13: return 7 / n;
            case 14: return (int) (7L % n);
            case 15: node.other = squares[n]; return 4;
            case 16: return new Node[n].length;
            case 17: return Node.shared[n];
            default: return -1;
        }
    }

    static int name(int which, Node node, int[] ints, Object object, Object[] objects, Square[] squares, Shape shape, int n) {
        try {
            try {
                return action(which, node, ints, object, objects, squares, shape, n);
            } catch (IllegalStateException | Error e) {
                return -99;
            }
        } catch (NullPointerException e) {
            return 1001;
        } catch (ArrayIndexOutOfBoundsException e) {
            return 1002;
        } catch (ClassCastException e) {
            return 1003;
        } catch (ArrayStoreException e) {
            return 1004;
        } catch (NegativeArraySizeException e) {
            return 1005;
        } catch (ArithmeticException e) {
            return 1006;
        }
    }

    static int any(int which) {
        try {
            return action(which, null, null, new Node(), null, null, null, -1);
        } catch (RuntimeException e) {
            return e instanceof NullPointerException ? 1 : e instanceof IndexOutOfBoundsException ? 2 : 3;
        }
    }

    // The same checks where the handler is in the method itself.
    static int here(int[] ints, Object object, Object[] objects, int n) {
        int[] fresh = {5};
        int caught = 0;
        try {
            caught += ints[n];
        } catch (NullPointerException | ArrayIndexOutOfBoundsException e) {
            caught += 10;
        }
        try {
            objects[0] = object;
        } catch (NullPointerException | ArrayStoreException e) {
            caught += 100;
        }
        try {
            fresh = (int[]) object;
        } catch (ClassCastException e) {
            caught += 1000;
        }
        try {
            fresh = new int[n];
        } catch (NegativeArraySizeException e) {
            caught += 10000;
        }
        return caught + (fresh == null ? 7 : fresh.length);
    }

    public static void main(String[] args) {
        Node node = new Node();
        Square[] squares = new Square[2];
        for (int i = 0; i < 19; i++) {
            System.out.println(name(i, node, new int[3], new Square(), squares, squares, new Square(), 1));
            System.out.println(name(i, null, null, null, null, null, null, 1));
            System.out.println(name(i, node, new int[3], node, squares, squares, new Square(), -1));
            System.out.println(name(i, node, new int[0], new int[4], squares, squares, new Square(), 0));
            System.out.println(any(i));
        }
        System.out.println(here(new int[] {1, 2}, new Square(), squares, 1));
        System.out.println(here(null, node, squares, 2));
        System.out.println(here(new int[1], null, squares, -1));
        System.out.println(here(new int[1], new int[6], null, 0));
    }
}
