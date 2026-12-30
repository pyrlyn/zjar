package java.util;

public class TooManyListenersException extends Exception {
    private static final long serialVersionUID = 1;

    public TooManyListenersException() {
    }

    public TooManyListenersException(String s) {
        super(s);
    }
}
