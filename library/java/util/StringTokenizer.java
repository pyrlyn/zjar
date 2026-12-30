package java.util;

/** The parts of a text between delimiters. */
public class StringTokenizer implements Enumeration<Object> {
    private final String text;
    private String delimiters;
    private final boolean returned;
    private int at;

    public StringTokenizer(String str, String delim, boolean returnDelims) {
        // Java finds a missing text here, and missing delimiters only when it needs them.
        str.length();
        text = str;
        delimiters = delim;
        returned = returnDelims;
    }

    public StringTokenizer(String str, String delim) {
        this(str, delim, false);
    }

    public StringTokenizer(String str) {
        this(str, " \t\n\r\f", false);
    }

    private boolean delimits(int index) {
        return delimiters.indexOf(text.codePointAt(index)) >= 0;
    }

    private int next(int index) {
        return index + Character.charCount(text.codePointAt(index));
    }

    /** Where the next part starts. */
    private int skip(int from) {
        if (delimiters == null) throw new NullPointerException();
        while (!returned && from < text.length() && delimits(from)) from = next(from);
        return from;
    }

    /** Where the part that starts here ends. */
    private int scan(int from) {
        int to = from;
        while (to < text.length() && !delimits(to)) to = next(to);
        return returned && to == from && to < text.length() ? next(to) : to;
    }

    public boolean hasMoreTokens() {
        return skip(at) < text.length();
    }

    public String nextToken() {
        at = skip(at);
        if (at >= text.length()) throw new NoSuchElementException();
        int start = at;
        at = scan(start);
        return text.substring(start, at);
    }

    public String nextToken(String delim) {
        delimiters = delim;
        return nextToken();
    }

    public boolean hasMoreElements() {
        return hasMoreTokens();
    }

    public Object nextElement() {
        return nextToken();
    }

    public int countTokens() {
        int count = 0;
        for (int from = skip(at); from < text.length(); from = skip(scan(from))) count++;
        return count;
    }
}
