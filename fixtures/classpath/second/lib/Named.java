package lib;

public interface Named {
    String name();

    default String greet() {
        return "hello " + name();
    }
}
