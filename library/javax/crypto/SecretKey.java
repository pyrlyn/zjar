package javax.crypto;

import java.security.Key;
import javax.security.auth.Destroyable;

public interface SecretKey extends Key, Destroyable {
    @Deprecated
    @SuppressWarnings("serial")
    long serialVersionUID = -4795878709595146952L;
}
