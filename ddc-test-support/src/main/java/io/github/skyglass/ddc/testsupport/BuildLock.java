package io.github.skyglass.ddc.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.function.Supplier;

/**
 * A lock that the test JVMs of one build share through a file, so that only one of them at a time sets up something
 * they all use, such as purging the shared database or starting a reused container (ADR-35). Within one JVM, one
 * thread at a time holds it.
 */
public final class BuildLock {

    private BuildLock() {
    }

    /**
     * @param lockFile the lock's file, in a folder that the JVMs share, for example {@code target/...lock}
     * @param action   what only one JVM at a time may do
     * @param <T>      the action's result
     * @return the action's result
     */
    // [impl -> dsn~shared-test-database-container~1]
    public static synchronized <T> T whileHolding(final Path lockFile, final Supplier<T> action) {
        try {
            if (lockFile.getParent() != null) {
                Files.createDirectories(lockFile.getParent());
            }
            try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    var _ = channel.lock()) {
                return action.get();
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param lockFile the lock's file, in a folder that the JVMs share
     * @param action   what only one JVM at a time may do
     */
    public static void whileHolding(final Path lockFile, final Runnable action) {
        whileHolding(lockFile, () -> {
            action.run();
            return null;
        });
    }
}
