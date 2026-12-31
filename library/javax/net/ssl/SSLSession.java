package javax.net.ssl;

public interface SSLSession {
    byte[] getId();

    long getCreationTime();

    long getLastAccessedTime();

    void invalidate();

    boolean isValid();

    void putValue(String name, Object value);

    Object getValue(String name);

    void removeValue(String name);

    String[] getValueNames();

    String getCipherSuite();

    String getProtocol();

    String getPeerHost();

    int getPeerPort();

    int getPacketBufferSize();

    int getApplicationBufferSize();
}
