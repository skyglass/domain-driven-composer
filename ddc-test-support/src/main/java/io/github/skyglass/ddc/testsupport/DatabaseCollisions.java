package io.github.skyglass.ddc.testsupport;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Set;

/**
 * Runs a test's statements on the shared PostgreSQL and repeats one that collided with another test JVM's change of
 * roles, grants, or schemas (ADR-35): PostgreSQL refuses it with {@code tuple concurrently updated}, a serialization
 * failure, or a deadlock, and a repetition resolves it.
 */
public final class DatabaseCollisions {
    private static final int ATTEMPTS = 20;
    private static final Duration PAUSE_STEP = Duration.ofMillis(50);
    private static final Duration LONGEST_PAUSE = Duration.ofSeconds(1);
    private static final Set<String> COLLISION_STATES = Set.of("40001", "40P01");

    private DatabaseCollisions() {
    }

    /**
     * @param connection a connection with autocommit on
     * @param statements the statements, each its own transaction
     * @throws SQLException if a statement fails for another reason, or still collides after every attempt
     */
    // [impl -> dsn~shared-test-database-container~1]
    public static void execute(final Connection connection, final String... statements) throws SQLException {
        execute(connection, PAUSE_STEP, statements);
    }

    static void execute(final Connection connection, final Duration pauseStep, final String... statements)
            throws SQLException {
        try (Statement statement = connection.createStatement()) {
            for (final String sql : statements) {
                for (int attempt = 1;; ++attempt) {
                    try {
                        statement.execute(sql);
                        break;
                    } catch (final SQLException exception) {
                        if (!isCollision(exception) || attempt == ATTEMPTS) {
                            throw exception;
                        }
                        pause(pauseStep.multipliedBy(attempt));
                    }
                }
            }
        }
    }

    /**
     * @param exception a failure
     * @return whether the statement collided with another transaction's change of the catalog
     */
    public static boolean isCollision(final SQLException exception) {
        return COLLISION_STATES.contains(exception.getSQLState())
                || String.valueOf(exception.getMessage()).contains("tuple concurrently updated");
    }

    private static void pause(final Duration pause) throws SQLException {
        try {
            Thread.sleep(pause.compareTo(LONGEST_PAUSE) < 0 ? pause : LONGEST_PAUSE);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SQLException("Interrupted while repeating a collided statement.", exception);
        }
    }
}
