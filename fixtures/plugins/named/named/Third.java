package named;

import api.Plugin;

/** Only the file of --reflect names it. */
public class Third implements Plugin {
    @Override
    public String name() {
        return "third";
    }
}
