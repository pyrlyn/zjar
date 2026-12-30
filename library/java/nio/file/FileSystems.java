package java.nio.file;

public final class FileSystems {
    private static final FileSystem system = new UnixFileSystem();

    private FileSystems() {}

    public static FileSystem getDefault() {
        return system;
    }
}
