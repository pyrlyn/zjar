package bad;

public class Outer {
    /** The class file says that it is public, and the attribute InnerClasses does not. */
    protected static class Inside implements api.Service {
        public Inside() {}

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
