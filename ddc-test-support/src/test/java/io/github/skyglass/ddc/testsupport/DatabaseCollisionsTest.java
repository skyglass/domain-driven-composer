package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import org.junit.jupiter.api.Test;

class DatabaseCollisionsTest {
    private final List<String> executed = new ArrayList<>();

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void repeatsAStatementThatCollidedWithAnotherJvmsGrant() throws SQLException {
        final Connection connection = connection(attempt -> attempt < 3
                ? new SQLException("ERROR: tuple concurrently updated", "XX000")
                : null);
        DatabaseCollisions.execute(connection, "GRANT USAGE ON SCHEMA s TO r");
        assertThat(this.executed).containsExactly("GRANT USAGE ON SCHEMA s TO r", "GRANT USAGE ON SCHEMA s TO r",
                "GRANT USAGE ON SCHEMA s TO r");
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void repeatsASerializationFailureAndADeadlock() throws SQLException {
        final Connection connection = connection(attempt -> switch (attempt) {
            case 1 -> new SQLException("could not serialize access", "40001");
            case 2 -> new SQLException("deadlock detected", "40P01");
            default -> null;
        });
        DatabaseCollisions.execute(connection, Duration.ZERO, "DROP ROLE r");
        assertThat(this.executed).hasSize(3);
    }

    @Test
    void failsAtOnceForAnotherFailure() {
        final Connection connection = connection(_ -> new SQLException("syntax error", "42601"));
        assertThatThrownBy(() -> DatabaseCollisions.execute(connection, Duration.ZERO, "GRAND")).hasMessage("syntax error");
        assertThat(this.executed).hasSize(1);
    }

    @Test
    void givesUpAfterItsLastAttempt() {
        final Connection connection = connection(_ -> new SQLException("deadlock detected", "40P01"));
        assertThatThrownBy(() -> DatabaseCollisions.execute(connection, Duration.ZERO, "DROP ROLE r"))
                .hasMessage("deadlock detected");
        assertThat(this.executed).hasSize(20);
    }

    @Test
    void stopsWhenInterruptedWhileWaiting() {
        final Connection connection = connection(_ -> new SQLException("deadlock detected", "40P01"));
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> DatabaseCollisions.execute(connection, "DROP ROLE r"))
                    .hasMessageContaining("Interrupted");
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    private Connection connection(final IntFunction<SQLException> failureOfAttempt) {
        final Statement statement = (Statement) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { Statement.class }, (_, method, arguments) -> {
                    if ("execute".equals(method.getName())) {
                        this.executed.add((String) arguments[0]);
                        final SQLException failure = failureOfAttempt.apply(this.executed.size());
                        if (failure != null) {
                            throw failure;
                        }
                        return false;
                    }
                    return null;
                });
        return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Connection.class },
                (_, method, _) -> "createStatement".equals(method.getName()) ? statement : null);
    }
}
