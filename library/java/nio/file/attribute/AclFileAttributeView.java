package java.nio.file.attribute;

import java.io.IOException;
import java.util.List;

/** No file has it here, as in Java. */
public interface AclFileAttributeView extends FileOwnerAttributeView {
    String name();

    List<AclEntry> getAcl() throws IOException;

    void setAcl(List<AclEntry> acl) throws IOException;
}
