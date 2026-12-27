package bad;

public class Thrower implements api.Service {
    static class Calm implements api.Service {
        public String name() {
            return "calm";
        }
    }

    public Thrower() {
        throw new IllegalStateException("not now", new RuntimeException("why"));
    }

    public String name() {
        return "never";
    }
}
