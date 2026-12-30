package javax.net.ssl;

public class SSLParameters {
    private String[] cipherSuites;
    private String[] protocols;
    private String identification;

    public SSLParameters() {}

    public SSLParameters(String[] cipherSuites) {
        setCipherSuites(cipherSuites);
    }

    public SSLParameters(String[] cipherSuites, String[] protocols) {
        setCipherSuites(cipherSuites);
        setProtocols(protocols);
    }

    private static String[] copy(String[] names) {
        return names == null ? null : names.clone();
    }

    public String[] getCipherSuites() {
        return copy(cipherSuites);
    }

    public void setCipherSuites(String[] cipherSuites) {
        this.cipherSuites = copy(cipherSuites);
    }

    public String[] getProtocols() {
        return copy(protocols);
    }

    public void setProtocols(String[] protocols) {
        this.protocols = copy(protocols);
    }

    public String getEndpointIdentificationAlgorithm() {
        return identification;
    }

    public void setEndpointIdentificationAlgorithm(String algorithm) {
        identification = algorithm;
    }
}
