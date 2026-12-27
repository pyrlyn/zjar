package one;

public class Another extends api.Other {
    public static class Nested extends api.Other {
        public String toString() {
            return "nested";
        }
    }

    public String toString() {
        return "another";
    }
}
