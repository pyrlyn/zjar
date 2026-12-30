package bad;

public class Outer {
    public static class Inside implements api.Service {
        public String name() {
            return "inside";
        }
    }

    public interface Face {
        static api.Service provider() {
            return new Thrower.Calm();
        }
    }
}
