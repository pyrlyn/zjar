package com.example;

/** There is no policy to ask. `expected.stops` has what zjar says for each argument. */
@SuppressWarnings("removal")
public final class Main extends SecurityManager {
    public static void main(String[] args) {
        System.out.println("before");
        if (args.length == 0) return;
        Main manager = new Main();
        switch (args[0]) {
            case "exit" -> manager.checkExit(1);
            case "read" -> manager.checkRead("file");
            default -> System.out.println(manager.getClassContext().length);
        }
        System.out.println("after");
    }
}
