package java.net;

import java.io.IOException;

/** What a selector asks a channel. */
interface Selectable {
    int file() throws IOException;

    /** Which operations it is ready for if there is something to read, or room to write. */
    int ready(boolean input, boolean output);
}
