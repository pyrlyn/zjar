package other;

import api.Plugin;

public class Second implements Plugin {
    static {
        System.out.println("second starts");
    }

    @Override
    public String name() {
        return "second " + Helper.text();
    }
}
