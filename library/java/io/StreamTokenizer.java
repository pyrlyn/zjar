package java.io;

import java.util.Arrays;

public class StreamTokenizer {
    public static final int TT_EOF = -1;
    public static final int TT_EOL = '\n';
    public static final int TT_NUMBER = -2;
    public static final int TT_WORD = -3;
    private static final int NOTHING = -4;
    /** What `ahead` is before the first character, and after a \r. */
    private static final int UNREAD = Integer.MAX_VALUE, AFTER_CR = Integer.MAX_VALUE - 1;
    private static final byte SPACE = 1, DIGIT = 2, WORD = 4, QUOTE = 8, COMMENT = 16;

    public int ttype = NOTHING;
    public String sval;
    public double nval;
    private final Reader reader;
    private final InputStream input;
    private final byte[] kinds = new byte[256];
    /** The character after the last token. */
    private int ahead = UNREAD;
    private int line = 1;
    private boolean pushedBack;
    private boolean lowerCase;
    private boolean lineEnds;
    private boolean slashSlash;
    private boolean slashStar;

    private StreamTokenizer(Reader reader, InputStream input) {
        this.reader = reader;
        this.input = input;
        wordChars('a', 'z');
        wordChars('A', 'Z');
        wordChars(128 + 32, 255);
        whitespaceChars(0, ' ');
        commentChar('/');
        quoteChar('"');
        quoteChar('\'');
        parseNumbers();
    }

    @Deprecated
    public StreamTokenizer(InputStream is) {
        this(null, is);
        if (is == null) throw new NullPointerException();
    }

    public StreamTokenizer(Reader r) {
        this(r, null);
        if (r == null) throw new NullPointerException();
    }

    public void resetSyntax() {
        Arrays.fill(kinds, (byte) 0);
    }

    public void wordChars(int low, int hi) {
        for (int c = Math.max(low, 0); c <= hi && c < kinds.length; c++) kinds[c] |= WORD;
    }

    public void whitespaceChars(int low, int hi) {
        set(low, hi, SPACE);
    }

    public void ordinaryChars(int low, int hi) {
        set(low, hi, (byte) 0);
    }

    private void set(int low, int hi, byte kind) {
        for (int c = Math.max(low, 0); c <= hi && c < kinds.length; c++) kinds[c] = kind;
    }

    public void ordinaryChar(int ch) {
        if (ch >= 0 && ch < kinds.length) kinds[ch] = 0;
    }

    public void commentChar(int ch) {
        if (ch >= 0 && ch < kinds.length) kinds[ch] = COMMENT;
    }

    public void quoteChar(int ch) {
        if (ch >= 0 && ch < kinds.length) kinds[ch] = QUOTE;
    }

    public void parseNumbers() {
        for (int c = '0'; c <= '9'; c++) kinds[c] |= DIGIT;
        kinds['.'] |= DIGIT;
        kinds['-'] |= DIGIT;
    }

    public void eolIsSignificant(boolean flag) {
        lineEnds = flag;
    }

    public void slashStarComments(boolean flag) {
        slashStar = flag;
    }

    public void slashSlashComments(boolean flag) {
        slashSlash = flag;
    }

    public void lowerCaseMode(boolean fl) {
        lowerCase = fl;
    }

    private int read() throws IOException {
        return reader != null ? reader.read() : input.read();
    }

    /** Characters past the table are parts of words. */
    private int kind(int c) {
        return c < 0 ? 0 : c < kinds.length ? kinds[c] : WORD;
    }

    public int nextToken() throws IOException {
        if (pushedBack) {
            pushedBack = false;
            return ttype;
        }
        sval = null;
        int c = ahead;
        if (c < 0 || c == UNREAD) c = read();
        else if (c == AFTER_CR) c = afterReturn();
        ahead = UNREAD;
        while (true) {
            if (c < 0) return ttype = TT_EOF;
            int kind = kind(c);
            if ((kind & SPACE) != 0) {
                if (c == '\r') {
                    line++;
                    if (lineEnds) {
                        ahead = AFTER_CR;
                        return ttype = TT_EOL;
                    }
                    c = afterReturn();
                } else {
                    if (c == '\n') {
                        line++;
                        if (lineEnds) return ttype = TT_EOL;
                    }
                    c = read();
                }
            } else if ((kind & DIGIT) != 0) {
                return number(c);
            } else if ((kind & WORD) != 0) {
                return word(c);
            } else if ((kind & QUOTE) != 0) {
                return quoted(c);
            } else if (c == '/' && (slashSlash || slashStar)) {
                c = read();
                if (c == '*' && slashStar) {
                    c = afterStarComment();
                    if (c < 0) return ttype = TT_EOF;
                } else if (c == '/' && slashSlash) {
                    c = lineEnd();
                } else if ((kinds['/'] & COMMENT) != 0) {
                    // Also past the end of a line right after the slash.
                    c = lineEnd();
                } else {
                    ahead = c;
                    return ttype = '/';
                }
            } else if ((kind & COMMENT) != 0) {
                c = lineEnd();
            } else {
                return ttype = c;
            }
        }
    }

    private int afterReturn() throws IOException {
        int c = read();
        return c == '\n' ? read() : c;
    }

    /** What ends the line, or -1. */
    private int lineEnd() throws IOException {
        int c = read();
        while (c != '\n' && c != '\r' && c >= 0) c = read();
        return c;
    }

    private int afterStarComment() throws IOException {
        int before = 0;
        int c = read();
        while (c != '/' || before != '*') {
            if (c == '\r') {
                line++;
                c = read();
                if (c == '\n') c = read();
            } else if (c == '\n') {
                line++;
                c = read();
            }
            if (c < 0) return c;
            before = c;
            c = read();
        }
        return read();
    }

    private int number(int c) throws IOException {
        boolean negative = c == '-';
        if (negative) {
            c = read();
            if (c != '.' && (c < '0' || c > '9')) {
                ahead = c;
                return ttype = '-';
            }
        }
        double value = 0;
        int after = 0;
        boolean point = false;
        while (c == '.' && !point || c >= '0' && c <= '9') {
            if (c == '.') {
                point = true;
            } else {
                value = value * 10 + (c - '0');
                if (point) after++;
            }
            c = read();
        }
        ahead = c;
        if (after != 0) {
            double divisor = 10;
            for (int i = 1; i < after; i++) divisor *= 10;
            value /= divisor;
        }
        nval = negative ? -value : value;
        return ttype = TT_NUMBER;
    }

    private int word(int c) throws IOException {
        StringBuilder word = new StringBuilder();
        do {
            word.append((char) c);
            c = read();
        } while ((kind(c) & (WORD | DIGIT)) != 0);
        ahead = c;
        sval = lowerCase ? word.toString().toLowerCase() : word.toString();
        return ttype = TT_WORD;
    }

    private int quoted(int quote) throws IOException {
        ttype = quote;
        StringBuilder text = new StringBuilder();
        int c = read();
        while (c >= 0 && c != quote && c != '\n' && c != '\r') {
            int next;
            if (c == '\\') {
                c = read();
                if (c >= '0' && c <= '7') {
                    int most = c <= '3' ? 3 : 2;
                    int value = c - '0';
                    next = read();
                    for (int digits = 1; digits < most && next >= '0' && next <= '7'; digits++) {
                        value = value * 8 + (next - '0');
                        next = read();
                    }
                    c = value;
                } else {
                    c = switch (c) {
                        case 'a' -> 7;
                        case 'b' -> '\b';
                        case 'f' -> '\f';
                        case 'n' -> '\n';
                        case 'r' -> '\r';
                        case 't' -> '\t';
                        case 'v' -> 11;
                        default -> c;
                    };
                    next = read();
                }
            } else {
                next = read();
            }
            text.append((char) c);
            c = next;
        }
        // The end of a line ends the text too, but is not a part of it.
        ahead = c == quote ? UNREAD : c;
        sval = text.toString();
        return ttype;
    }

    public void pushBack() {
        if (ttype != NOTHING) pushedBack = true;
    }

    public int lineno() {
        return line;
    }

    public String toString() {
        String token = switch (ttype) {
            case TT_EOF -> "EOF";
            case TT_EOL -> "EOL";
            case TT_WORD -> sval;
            case TT_NUMBER -> "n=" + nval;
            case NOTHING -> "NOTHING";
            default -> (kind(ttype) & QUOTE) != 0 ? sval : "'" + (char) ttype + "'";
        };
        return "Token[" + token + "], line " + line;
    }
}
