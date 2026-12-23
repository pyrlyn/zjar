package lib;

public class More extends Answer implements Named {
    More() {
        super("more");
    }

    @Override
    public String name() {
        return text;
    }
}
