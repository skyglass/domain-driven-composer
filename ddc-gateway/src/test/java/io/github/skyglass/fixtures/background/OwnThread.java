package io.github.skyglass.fixtures.background;

/** Starts a thread of its own, which ADR-55 forbids. */
public class OwnThread {
    /** Starts the thread. */
    public void start() {
        Thread.ofVirtual().start(() -> { });
    }
}
