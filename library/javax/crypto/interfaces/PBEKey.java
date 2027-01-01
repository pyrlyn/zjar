package javax.crypto.interfaces;

import javax.crypto.SecretKey;

public interface PBEKey extends SecretKey {
    @Deprecated
    @SuppressWarnings("serial")
    long serialVersionUID = -1430015993304333921L;

    char[] getPassword();

    byte[] getSalt();

    int getIterationCount();
}
