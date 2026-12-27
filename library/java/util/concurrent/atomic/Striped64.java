package java.util.concurrent.atomic;

/** What the four classes for sums have in common. One number is enough, as one thread at a time runs code of the program. */
abstract class Striped64 extends Number {
    private static final long serialVersionUID = 1;

    Striped64() {}
}
