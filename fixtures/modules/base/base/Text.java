package base;

public record Text(String value) {
    public void run(Runnable what) {
        what.run();
    }
}
