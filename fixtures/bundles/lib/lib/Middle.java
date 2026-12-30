package lib;

import java.util.ListResourceBundle;

/** Between a bundle and the class of Java. */
public abstract class Middle extends ListResourceBundle {
    @Override
    protected Object[][] getContents() {
        return new Object[][] {{"class", getClass().getName()}, {"from", from()}};
    }

    abstract String from();
}
