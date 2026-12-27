package lib;

public class Answer {
    public static final String WHO = new String("from first");
    static String hidden = "seen in first";
    protected final String text;

    public Answer(String text) {
        this.text = text;
    }

    public static String who() {
        return "first";
    }

    @Override
    public String toString() {
        return "answer " + text;
    }
}
