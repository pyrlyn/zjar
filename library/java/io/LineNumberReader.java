package java.io;

public class LineNumberReader extends BufferedReader {
    private int lineNumber;
    /** After a \r: a \n belongs to the same end of a line. */
    private boolean skipLF;
    /** Whether the line that is being read has a character, so that the end of the text ends it. */
    private boolean inLine;
    private int markedLineNumber;
    private boolean markedSkipLF;

    public LineNumberReader(Reader in) {
        super(in);
    }

    public LineNumberReader(Reader in, int sz) {
        super(in, sz);
    }

    public void setLineNumber(int lineNumber) {
        this.lineNumber = lineNumber;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public int read() throws IOException {
        synchronized (lock) {
            int c = super.read();
            if (skipLF) {
                if (c == '\n') c = super.read();
                skipLF = false;
            }
            if (c == '\r') skipLF = true;
            if (c == '\r' || c == '\n' || c == -1 && inLine) lineNumber++;
            inLine = c != '\r' && c != '\n' && c != -1;
            return c == '\r' ? '\n' : c;
        }
    }

    public int read(char[] cbuf, int off, int len) throws IOException {
        synchronized (lock) {
            int count = super.read(cbuf, off, len);
            if (count == -1) {
                if (inLine) lineNumber++;
                inLine = false;
                return -1;
            }
            for (int i = off; i < off + count; i++) {
                char c = cbuf[i];
                boolean second = skipLF && c == '\n';
                skipLF = c == '\r';
                if (c == '\r' || c == '\n' && !second) lineNumber++;
                inLine = c != '\r' && c != '\n';
            }
            return count;
        }
    }

    public String readLine() throws IOException {
        synchronized (lock) {
            String line = super.readLine(skipLF, null);
            skipLF = false;
            if (line != null || inLine) lineNumber++;
            inLine = false;
            return line;
        }
    }

    public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("skip() value is negative");
        synchronized (lock) {
            char[] some = new char[(int) Math.min(n, 8192)];
            long left = n;
            while (left > 0) {
                int count = read(some, 0, (int) Math.min(left, some.length));
                if (count == -1) break;
                left -= count;
            }
            // Java forgets that the line has characters.
            if (left < n) inLine = false;
            return n - left;
        }
    }

    public void mark(int readAheadLimit) throws IOException {
        synchronized (lock) {
            // One more, for a \n that belongs to a \r before the mark.
            if (skipLF) readAheadLimit++;
            super.mark(readAheadLimit);
            markedLineNumber = lineNumber;
            markedSkipLF = skipLF;
        }
    }

    public void reset() throws IOException {
        synchronized (lock) {
            super.reset();
            lineNumber = markedLineNumber;
            skipLF = markedSkipLF;
        }
    }
}
