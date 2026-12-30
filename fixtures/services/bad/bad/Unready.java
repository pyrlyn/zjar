package bad;

public class Unready implements api.Service {
    static final int NUMBER = Integer.parseInt("none");

    public String name() {
        return "never";
    }
}
