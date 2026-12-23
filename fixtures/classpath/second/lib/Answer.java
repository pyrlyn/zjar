package lib;

public class Answer {
    public static final String WHO = new String("from second");
    static String hidden = "seen in second";
    protected final String text;

    public Answer(String text) {
        this.text = text;
    }

    public static String who() {
        return "second";
    }

    @Override
    public String toString() {
        return "answer " + text;
    }
}
