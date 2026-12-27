package java.io;

public class InterruptedIOException extends IOException {
    private static final long serialVersionUID = 1;
    public int bytesTransferred = 0;

    public InterruptedIOException() {
    }

    public InterruptedIOException(String s) {
        super(s);
    }
}
