package java.util.logging;

import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UnsupportedEncodingException;
import java.io.Writer;
import java.util.Objects;

public class StreamHandler extends Handler {
    private OutputStream output;
    private boolean begun;
    private volatile Writer writer;

    public StreamHandler() {
        configure(Level.INFO, new SimpleFormatter(), null);
    }

    public StreamHandler(OutputStream out, Formatter formatter) {
        configure(Level.INFO, null, Objects.requireNonNull(formatter));
        change(out);
    }

    /** For one below that begins with other values. */
    StreamHandler(Level level, Formatter usual) {
        configure(level, usual, null);
    }

    protected synchronized void setOutputStream(OutputStream out) throws SecurityException {
        change(out);
    }

    private void change(OutputStream out) {
        if (out == null) throw new NullPointerException();
        end();
        output = out;
        begun = false;
        String encoding = getEncoding();
        try {
            writer = encoding == null ? new OutputStreamWriter(output) : new OutputStreamWriter(output, encoding);
        } catch (UnsupportedEncodingException e) {
            throw new Error("Unexpected exception " + e);
        }
    }

    @Override
    public synchronized void setEncoding(String encoding) throws SecurityException, UnsupportedEncodingException {
        super.setEncoding(encoding);
        if (output == null) return;
        flush();
        writer = encoding == null ? new OutputStreamWriter(output) : new OutputStreamWriter(output, encoding);
    }

    @Override
    public synchronized void publish(LogRecord record) {
        if (!isLoggable(record)) return;
        String text;
        try {
            text = getFormatter().format(record);
        } catch (Exception e) {
            reportError(null, e, ErrorManager.FORMAT_FAILURE);
            return;
        }
        try {
            begin();
            writer.write(text);
        } catch (Exception e) {
            reportError(null, e, ErrorManager.WRITE_FAILURE);
        }
    }

    private void begin() throws Exception {
        if (begun) return;
        writer.write(getFormatter().getHead(this));
        begun = true;
    }

    @Override
    public boolean isLoggable(LogRecord record) {
        return writer != null && record != null && super.isLoggable(record);
    }

    @Override
    public synchronized void flush() {
        Writer to = writer;
        if (to == null) return;
        try {
            to.flush();
        } catch (Exception e) {
            reportError(null, e, ErrorManager.FLUSH_FAILURE);
        }
    }

    private void end() {
        Writer to = writer;
        if (to == null) return;
        try {
            begin();
            to.write(getFormatter().getTail(this));
            to.flush();
            to.close();
        } catch (Exception e) {
            reportError(null, e, ErrorManager.CLOSE_FAILURE);
        }
        writer = null;
        output = null;
    }

    @Override
    public synchronized void close() throws SecurityException {
        end();
    }
}
