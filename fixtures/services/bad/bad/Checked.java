package bad;

import java.io.IOException;

public class Checked {
    public static final synchronized api.Service provider() throws IOException, InterruptedException {
        throw new IOException("closed");
    }
}
