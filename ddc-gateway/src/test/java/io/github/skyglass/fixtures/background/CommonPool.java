package io.github.skyglass.fixtures.background;

import java.util.concurrent.CompletableFuture;

/** Runs work on the JDK's common pool, which ADR-55 forbids. */
public class CommonPool {
    /** @return the running work */
    public CompletableFuture<Void> run() {
        return CompletableFuture.runAsync(() -> { });
    }
}
