package lib;

public class Late extends Middle {
    @Override
    String from() {
        return new Helper().toString();
    }

    private static class Helper {
        @Override
        public String toString() {
            return "a class that only this one names";
        }
    }
}
