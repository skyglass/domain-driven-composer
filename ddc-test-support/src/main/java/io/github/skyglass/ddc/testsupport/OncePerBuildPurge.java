package io.github.skyglass.ddc.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Purges the shared test database at most once per module build, under a {@link BuildLock} (ADR-35). Every test JVM
 * of a build starts from a purged database, and no JVM purges while another JVM's tests use it. The build is its
 * {@code target/} folder: a clean build purges again.
 */
final class OncePerBuildPurge {
    private final Path marker;
    private final Path lock;

    /** @param buildDirectory the module's build folder, which its test JVMs share */
    OncePerBuildPurge(final Path buildDirectory) {
        this.marker = buildDirectory.resolve("shared-test-database.purged");
        this.lock = buildDirectory.resolve("shared-test-database.lock");
    }

    /**
     * Runs the purge unless a JVM of this build ran it already.
     *
     * @param purge the purge
     * @return whether this call purged
     */
    // [impl -> dsn~shared-test-database-container~1]
    boolean purgeOnce(final Runnable purge) {
        return BuildLock.whileHolding(this.lock, () -> {
            if (Files.exists(this.marker)) {
                return false;
            }
            purge.run();
            try {
                Files.createFile(this.marker);
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
            return true;
        });
    }
}
