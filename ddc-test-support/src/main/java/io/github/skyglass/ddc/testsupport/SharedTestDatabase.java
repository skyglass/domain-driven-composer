package io.github.skyglass.ddc.testsupport;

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
