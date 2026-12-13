package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.zaxxer.hikari.HikariDataSource;

import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * The configuration database's password rotated during traffic (ADR-137): the operator writes the new password where
 * its reference points and changes it in PostgreSQL; the pool's next connection reads it and logs in, and a connection
 * opened before keeps working. The login role is the test's own, so the other test JVMs keep theirs (ADR-35).
 */
class PasswordRotationIT {
    private final String role = "rotation_" + UUID.randomUUID().toString().substring(0, 8).toLowerCase(Locale.ROOT);

    // [itest -> dsn~secrets-from-vault~1]
    @Test
    void theNextConnectionUsesTheRotatedPasswordAndAnOpenOneKeepsWorking(@TempDir final Path folder) throws Exception {
        final var database = SharedTestDatabase.container();
        final Path passwordFile = Files.writeString(folder.resolve("password"), "Before-Rotation-1");
        try (Connection dba = SharedTestDatabase.asDba()) {
            SharedTestDatabase.applySetup("gateway-user", Map.of("GATEWAY_USER", role, "PASSWORD", "Before-Rotation-1",
                    "CONFIGURATION_SCHEMA", role));
            try (HikariDataSource pool = new ConfigurationDatabaseConfiguration().dataSource(database.getJdbcUrl(), role,
                    "file:" + passwordFile, new VaultSecretStore(Optional.empty(), false, new SimpleMeterRegistry()))) {
                pool.setMaximumPoolSize(2);
                try (Connection opened = pool.getConnection()) {
                    Files.writeString(passwordFile, "After-Rotation-2");
                    SharedTestDatabase.applySetup("rotate-password", Map.of("ROLE", role, "PASSWORD",
                            "After-Rotation-2"));
                    try (Connection next = pool.getConnection()) {
                        assertThat(currentUser(next)).as("the next connection logs in").isEqualTo(role);
                        assertThat(currentUser(opened)).as("the open connection keeps working").isEqualTo(role);
                    }
                }
            } finally {
                SharedTestDatabase.dropSchemas(role);
                execute(dba, "DROP ROLE IF EXISTS " + role);
            }
        }
    }

    private static void execute(final Connection connection, final String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static String currentUser(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT current_user")) {
            rows.next();
            return rows.getString(1);
        }
    }
}
