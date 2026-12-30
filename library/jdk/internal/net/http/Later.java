package jdk.internal.net.http;

import java.util.concurrent.CompletableFuture;

/** What comes of an exchange. To cancel it, or what is made of it, stops the exchange. */
final class Later<T> extends CompletableFuture<T> {
    private final Control control;

    Later(Control control) {
        this.control = control;
    }

    @Override
    public <U> CompletableFuture<U> newIncompleteFuture() {
        return new Later<U>(control);
    }

    @Override
    public boolean cancel(boolean mayInterruptIfRunning) {
        boolean open = !isDone();
        boolean result = super.cancel(mayInterruptIfRunning);
        if (open && mayInterruptIfRunning) control.stop(new java.util.concurrent.CancellationException());
        return result;
    }
}
