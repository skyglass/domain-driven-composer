package io.github.skyglass.ddc.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The one PostgreSQL container that the integration tests of a build share (ADR-35). It is started on first use and
 * reused between runs when Testcontainers reuse is enabled ({@code scripts/testcontainers-env.sh}). Making it safe
 * across several test JVMs is the work of {@code share-one-postgresql-container-across-test-jvms}.
 */
public final class SharedTestDatabase {

    /** The PostgreSQL image of the supported version (ADR-79). */
    public static final String IMAGE = "postgres:18";

    private SharedTestDatabase() {
    }

    /**
     * Returns the running shared container, starting it on first use.
     *
     * @return the container
     */
    public static PostgreSQLContainer container() {
        return Holder.CONTAINER;
    }

    /**
     * Writes the shared container's password to a file of the build that only its owner may read, for a secret
     * reference (ADR-137).
     *
     * @return the reference, {@code file:<path>}
     */
    public static String passwordReference() {
        final Path file = Path.of("target", "shared-test-database.password").toAbsolutePath();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, container().getPassword());
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final UnsupportedOperationException _) {
            // a file system without POSIX permissions keeps its defaults
        }
        return "file:" + file;
    }

    private static final class Holder {
        private static final PostgreSQLContainer CONTAINER = start();

        /**
         * Starts the container and never closes it: every test JVM of a build, and the next build, reuses this one
         * container (ADR-35). Testcontainers reuse keeps it, and the manage-test-docker skill removes it. The
         * suppressed resource rule was agreed with the maintainer on 2026-12-07.
         *
         * @return the started container
         */
        @SuppressWarnings("java:S2095")
        private static PostgreSQLContainer start() {
            final PostgreSQLContainer container = new PostgreSQLContainer(IMAGE)
                    .withDatabaseName("ddc")
                    .withLabel("io.github.skyglass.ddc.shared-test-database", "true")
                    .withReuse(true);
            container.start();
            return container;
        }
    }
}
