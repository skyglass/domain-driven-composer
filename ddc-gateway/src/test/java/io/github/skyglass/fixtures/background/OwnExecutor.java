package io.github.skyglass.fixtures.background;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Creates an executor of its own, which ADR-55 forbids. */
public class OwnExecutor {
    /** @return the executor */
    public ExecutorService create() {
        return Executors.newSingleThreadExecutor();
    }
}
