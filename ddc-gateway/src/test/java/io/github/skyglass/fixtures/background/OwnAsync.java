package io.github.skyglass.fixtures.background;

import org.springframework.scheduling.annotation.Async;

/** Runs work with Spring's own asynchronous annotation, which ADR-55 forbids outside module listeners. */
public class OwnAsync {
    /** Runs on Spring's executor. */
    @Async
    public void later() {
        // the fixture only needs the annotation
    }
}
