package java.nio.file;

import java.io.IOException;

public class FileSystemException extends IOException {
    private static final long serialVersionUID = -3055425747967319812L;

    private final String file;
    private final String other;

    public FileSystemException(String file) {
        this(file, null, null);
    }

    public FileSystemException(String file, String other, String reason) {
        super(reason);
        this.file = file;
        this.other = other;
    }

    public String getFile() {
        return file;
    }

    public String getOtherFile() {
        return other;
    }

    public String getReason() {
        return super.getMessage();
    }

    public String getMessage() {
        if (file == null && other == null) return getReason();
        StringBuilder text = new StringBuilder();
        if (file != null) text.append(file);
        if (other != null) text.append(" -> ").append(other);
        if (getReason() != null) text.append(": ").append(getReason());
        return text.toString();
    }
}
