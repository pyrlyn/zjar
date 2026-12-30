package other;

public class Open {
    public int open = 1;
    protected int guarded = 2;
    int near = 3;
    private int own = 4;
    protected static int shared = 5;
    private static final String NAME = new String("name");

    public Open() {}

    protected Open(int own) {
        this.own = own;
    }

    Open(long own) {
        this.own = (int) own;
    }

    private Open(String text) {
        own = text.length();
    }

    public String open() {
        return "open";
    }

    protected String guarded() {
        return "guarded " + own;
    }

    String near() {
        return "near";
    }

    private String own() {
        return "own " + own;
    }

    protected static String shared() {
        return "shared";
    }

    public static Object hidden() {
        return new Hidden();
    }

    public static Object shown() {
        return new Shown();
    }

    public static class Shown extends Hidden {}

    protected static class Inner {
        public String inner() {
            return "inner";
        }
    }

    public static Object inner() {
        return new Inner();
    }
}

class Hidden {
    public int field = 6;

    public Hidden() {}

    public String hidden() {
        return "hidden";
    }
}
