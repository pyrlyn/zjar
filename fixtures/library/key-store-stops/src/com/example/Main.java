package com.example;

import java.io.ByteArrayInputStream;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.Base64;
import javax.net.ssl.SSLContext;

/** What zjar does not do with key stores. `expected.stops` has what it says for each argument. */
public final class Main {
    /** Both have one certificate, which is encrypted with RC4, and with DES and MD5. */
    private static final String RC4 = """
            MIIC2wIBAzCCAoYGCSqGSIb3DQEHAaCCAncEggJzMIICbzCCAmsGCSqGSIb3DQEHBqCCAlwwggJY
            AgEAMIICUQYJKoZIhvcNAQcBMCcGCiqGSIb3DQEMAQEwGQQUi/RMqVSPXNButfR5366Ke0yrNnkC
            ATKAggIZ4MRlo4S4OjaLMTQruj75wC0skAktFOwa3C87HH6KwER3iy5PVhX50Yulj5SliHvEZ/Zh
            6jvYWNBhsn58hdRc2PnDBXs0zfQnYhcSYAHcXpk5yeVv+ABLsaE3Bu2cI1Lkm+dQvwN8Qc+dCyHv
            kXok7Lv/gppKanaNw44LPUC2e2y5nUIUNW0+CiCga2lBPAxKcfw/b63X5VLQjlz3WU0/pl6IN1q8
            Y1OO5DDK9KX6LpevO3Nhmwqrh4ifegRBITtWdZCqYrkjaGvqc+jKSNQpkQwKVMVxY9FQJofenMp2
            dQBnomR9dGlGFHmHtcCqGJuu02TX0VUH0WkeiVnfAA+kPX2a2TUoXGyCD8+dMdepx3ktN0OW1rkG
            clt73/pSSOhwnxDepV5em5PJdHBsxMkjOm72to9JCeGE99BCe0oVYYJ4PkgYKXlilpk+aDGX4NZi
            EwE4DjumfaRDFabUj+6Y7HgpuTdPct1qspDZsJGyBygkJ6Y6Cz7sY8NTxadB50lUCf/LAWPlDCop
            LaG3btc0fsm5B5/mvsmsbJTDSBpYU0EzmOtmxwPz0NKcXhMn0uLna6zBIVX18lkPG4LsaIe9m4/I
            bqM2X2aKEL+KNcPvSSggnZwP0VzmgV7yJ5NC1fwtFrlSFiNS5NZWe0wyFBuYlhQuiEnjSr7T7d1u
            ODmoiuTvoq3/6EtN29j4jj7j3lCXbDuFHhIG7KxtMEwwMTANBglghkgBZQMEAgEFAAQgrda2SkxH
            7u4MhAdOIj1P/eiCmgunAW+q42aQiRFU628EFJB7l56o7DJ7hDj3ODkY0gkDxbDzAgEy
            """;
    private static final String DES = """
            MIIC1QIBAzCCAoAGCSqGSIb3DQEHAaCCAnEEggJtMIICaTCCAmUGCSqGSIb3DQEHBqCCAlYwggJS
            AgEAMIICSwYJKoZIhvcNAQcBMBoGCSqGSIb3DQEFAzANBAi1dmSTTNjUFgIBMoCCAiADKLcAW2NE
            okm/WGLMDzZzdiClH8dVFyqeq7SMjoiWFVQsy9XQgqu6IV81PIUTUSzE3XXkqQsvjmqmXVGzwZZy
            uLhMuuGxuv1whIKXxhfzFziPxqgedCx2uA0aKG+g3CtysK9Til6Mp7ig1Xw59Z/1w6cl4l1fxV5H
            MFr07TiSaSCYIlsvapTrG9M9nGfZKnKu9usBrVp5NCFkt0Z9JLcXQfuq+iyYqcjenJ+hSFzUGsMx
            PPvHrNpxWSUDG+S0N6v8HhWR3Ac37R5ghaT8kW/njZl/XVZU0LtBiyBu905yEfmgtWpA8i3gezuO
            2W7Mc696mbAMmXodnHKFFW6WPyDRBJMdZzipTCLWoparKEWpOmyyzzcDpIF/QjIR+1R+/rEAcM70
            SvhkFCixcBQFZjY/tQnh5iR6NPURjW6+xo8XIYmBB2uPejyoEF57pQDX4MH6GuFuhOHsqzk3UPtT
            PvXU2a2Rl+Sj/SqLQGhYs4beZW5xxeFNrEurpi1kgpjxdTcMm4HKH4pDYzMWU5Pd28gGFtWP9zL6
            VY/hmLYLMbnLSbrpOigopP7GAuWM5HZjezv6cfLvcABV/Z7eG6nfdbIZkNu96bLDqk+lXybrq3WV
            PY882jNNO+cPKXlGDx9SeOdY3D6HpsD2ToDaWtnviU0GdquYwVMCkYsq03z6h+eKPFWE+uu3uoX7
            42wDwMiLvc8Iwsy5jQSZyYYykPd9ay+hMEwwMTANBglghkgBZQMEAgEFAAQg8ZzPX0rtTYSNn/sF
            LHm4rd2qdQiXjKZjN48S+kjyDnAEFM6Z7l7Tfff6dtfbnKs0e0s2VYpzAgEy
            """;
    private static final char[] WORD = "changeit".toCharArray();

    /** One of a key that nobody has any more. */
    private static final String CERTIFICATE = """
            MIIBMzCB2qADAgECAgkAhzyPbeXyXY4wCgYIKoZIzj0EAwIwDjEMMAoGA1UEAxMDb25lMB4XDTI2MTIz
            MTE1MzUyOVoXDTI3MDEzMDE1MzUyOVowDjEMMAoGA1UEAxMDb25lMFkwEwYHKoZIzj0CAQYIKoZIzj0D
            AQcDQgAE+qEPwlGssM6JwkT0y7bc77oOPJAyD6SnyBcCV0xd7FttYgsMfzLzLr+1nBDdoD1+GVKV0TTp
            e64fIP8zED+OPqMhMB8wHQYDVR0OBBYEFJ6lCPgJJp1fj7fndzJxg2iSN+fUMAoGCCqGSM49BAMCA0gA
            MEUCIFFcVVpKfDQ8ETUaIC/+7+EA6j1f444G8HnTzJFyuZJbAiEA6EpBoUToYQj2yAWgCR5dbvr5k+ZA
            VYGlNc9LhtlPOok=
            """;

    private Main() {}

    private static int size(String store) throws Exception {
        KeyStore all = KeyStore.getInstance("PKCS12");
        all.load(new ByteArrayInputStream(Base64.getMimeDecoder().decode(store)), WORD);
        return all.size();
    }

    public static void main(String[] args) throws Exception {
        System.out.println("before");
        if (args.length == 0) return;
        switch (args[0]) {
            case "type" -> KeyStore.getInstance("JCEKS");
            case "rc4" -> size(RC4);
            case "des" -> size(DES);
            case "attributes" -> {
                KeyStore all = KeyStore.getInstance("PKCS12");
                all.load(null, null);
                all.setCertificateEntry("one", CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(Base64.getMimeDecoder().decode(CERTIFICATE))));
                all.getEntry("one", null).getAttributes();
            }
            case "factory" -> KeyFactory.getInstance("DSA");
            case "provider" -> {
                System.setProperty("javax.net.ssl.keyStoreProvider", "SUN");
                SSLContext.getDefault();
            }
            case "trust-provider" -> {
                System.setProperty("javax.net.ssl.trustStoreProvider", "SUN");
                SSLContext.getDefault();
            }
            default -> System.out.println("unknown");
        }
        System.out.println("after");
    }
}
