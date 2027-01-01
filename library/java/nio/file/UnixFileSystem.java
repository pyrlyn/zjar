package java.nio.file;

import java.nio.file.attribute.UserPrincipalLookupService;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** The files of the computer. */
final class UnixFileSystem extends FileSystem {
    public void close() {
        throw new UnsupportedOperationException();
    }

    public boolean isOpen() {
        return true;
    }

    public boolean isReadOnly() {
        return false;
    }

    public String getSeparator() {
        return "/";
    }

    public Iterable<Path> getRootDirectories() {
        return List.of(UnixPath.ROOT);
    }

    public Iterable<FileStore> getFileStores() {
        return SystemStore.all();
    }

    public UserPrincipalLookupService getUserPrincipalLookupService() {
        return Owners.ALL;
    }

    public Set<String> supportedFileAttributeViews() {
        return Set.of("basic", "posix", "unix", "owner", "user");
    }

    public Path getPath(String first, String... more) {
        if (first == null) throw new NullPointerException();
        if (more.length == 0) return UnixPath.of(first);
        StringBuilder text = new StringBuilder(first);
        for (String segment : more) {
            if (segment.isEmpty()) continue;
            if (text.length() > 0) text.append('/');
            text.append(segment);
        }
        return UnixPath.of(text.toString());
    }

    public PathMatcher getPathMatcher(String syntaxAndInput) {
        int end = syntaxAndInput.indexOf(':');
        if (end <= 0) throw new IllegalArgumentException();
        String syntax = syntaxAndInput.substring(0, end), input = syntaxAndInput.substring(end + 1);
        String regex;
        if (syntax.equalsIgnoreCase("glob")) regex = Glob.regex(input);
        else if (syntax.equalsIgnoreCase("regex")) regex = input;
        else throw new UnsupportedOperationException("Syntax '" + syntax + "' not recognized");
        Pattern pattern = Pattern.compile(regex);
        return path -> pattern.matcher(path.toString()).matches();
    }
}
