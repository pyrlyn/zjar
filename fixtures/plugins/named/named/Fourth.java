package named;

import api.Plugin;

/** Only the file of --reflect names its package. */
public class Fourth implements Plugin {
    @Override
    public String name() {
        return "fourth";
    }
}
