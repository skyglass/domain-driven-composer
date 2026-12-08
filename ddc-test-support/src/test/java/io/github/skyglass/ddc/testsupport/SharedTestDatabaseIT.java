package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.github.dockerjava.api.DockerClient;

/**
 * The one shared PostgreSQL container of the machine (ADR-35): both test JVMs of a build and every module reuse it, so
 * Docker runs one container of its reuse hash.
 */
class SharedTestDatabaseIT {

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void theTestJvmsOfABuildUseOneContainer() {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        final DockerClient docker = DockerClientFactory.instance().client();
        final String hash = docker.inspectContainerCmd(container.getContainerId()).exec().getConfig().getLabels()
                .get("org.testcontainers.hash");
        assertThat(hash).isNotBlank();
        assertThat(docker.listContainersCmd().withLabelFilter(Map.of("org.testcontainers.hash", hash)).exec())
                .hasSize(1);
        assertThat(container.getNetworkAliases()).contains(SharedTestDatabase.NETWORK_ALIAS);
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void twoJvmsChangingGrantsAtOnceBothSucceed() throws Exception {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        final String role = "collision_" + UUID.randomUUID().toString().substring(0, 8);
        try (Connection connection = connect(container)) {
            DatabaseCollisions.execute(connection, "CREATE ROLE " + role, "CREATE SCHEMA " + role);
        }
        final List<CompletableFuture<Void>> grants = List.of(grantAndRevoke(container, role),
                grantAndRevoke(container, role));
        CompletableFuture.allOf(grants.toArray(CompletableFuture[]::new)).join();
        try (Connection connection = connect(container)) {
            DatabaseCollisions.execute(connection, "DROP SCHEMA " + role + " CASCADE", "DROP ROLE " + role);
            try (Statement statement = connection.createStatement();
                    ResultSet rows = statement.executeQuery(
                            "SELECT count(*) FROM pg_roles WHERE rolname = '" + role + "'")) {
                rows.next();
                assertThat(rows.getInt(1)).isZero();
            }
        }
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void aClientVerifiesTheContainerWithVerifyFull() throws SQLException {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        try (Connection connection = DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(),
                container.getUsername(), container.getPassword());
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT ssl FROM pg_stat_ssl WHERE pid = pg_backend_pid()")) {
            rows.next();
            assertThat(rows.getBoolean(1)).isTrue();
        }
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void aPlainTextConnectionIsRefused() {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        assertThatThrownBy(() -> openAndClose(container, container.getJdbcUrl() + "&sslmode=disable"))
                .isInstanceOf(SQLException.class).hasMessageContaining("no encryption");
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void aCertificateOfAnotherAuthorityIsRefused(@TempDir final Path folder) {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        final String url = SharedTestDatabase.verifiedJdbcUrl().replaceFirst("sslrootcert=.*",
                "sslrootcert=" + TestCertificateAuthority.untrusted(folder));
        assertThatThrownBy(() -> openAndClose(container, url)).isInstanceOf(SQLException.class);
    }

    private static void openAndClose(final PostgreSQLContainer container, final String url) throws SQLException {
        try (Connection connection = DriverManager.getConnection(url, container.getUsername(),
                container.getPassword())) {
            assertThat(connection.isValid(1)).isTrue();
        }
    }

    private static CompletableFuture<Void> grantAndRevoke(final PostgreSQLContainer container, final String role) {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = connect(container)) {
                for (int round = 0; round < 20; round++) {
                    DatabaseCollisions.execute(connection, "GRANT USAGE ON SCHEMA " + role + " TO " + role,
                            "REVOKE USAGE ON SCHEMA " + role + " FROM " + role);
                }
            } catch (final java.sql.SQLException exception) {
                throw new IllegalStateException(exception);
            }
        });
    }

    private static Connection connect(final PostgreSQLContainer container) throws java.sql.SQLException {
        return DriverManager.getConnection(container.getJdbcUrl(), container.getUsername(), container.getPassword());
    }
}
