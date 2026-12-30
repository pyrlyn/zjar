package one;

/** The method wins over the constructor. */
public class Made implements api.Service {
    private final int number;

    public Made() {
        number = 0;
    }

    private Made(int number) {
        this.number = number;
    }

    public static Made provider() {
        return new Made(7);
    }

    public String name() {
        return "made " + number;
    }
}
