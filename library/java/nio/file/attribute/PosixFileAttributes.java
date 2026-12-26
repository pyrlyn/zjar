package java.nio.file.attribute;

import java.util.Set;

/** Without the owner and the group. */
public interface PosixFileAttributes extends BasicFileAttributes {
    Set<PosixFilePermission> permissions();
}
