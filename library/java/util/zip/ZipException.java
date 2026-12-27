package java.util.zip;

import java.io.IOException;

public class ZipException extends IOException {
    private static final long serialVersionUID = 1;

    public ZipException() {
    }

    public ZipException(String s) {
        super(s);
    }
}
