package net.skycomposer.sgc.gateway.intake.internal.adapter.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import net.skycomposer.sgc.gateway.intake.domain.SchemaConfiguration;
import net.skycomposer.sgc.gateway.intake.domain.SchemaMode;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;

/**
 * Two gateway instances register the same schema at its first asynchronous write at the same time (ADR-149, ADR-173):
 * the configuration database keeps it once, with one audit entry, and tells exactly one of them that it registered it.
 */
class JdbcSchemaConfigurationsIT {
    private static final int SCHEMAS = 20;

    private final String database = "race_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12)
            .toLowerCase(Locale.ROOT);
    private final String prefix = "transfers_";

    /** A configuration database of its own, with the migrations of the schema configuration only. */
    @BeforeEach
    void configurationDatabaseOfItsOwn() throws SQLException, IOException {
        try (Connection server = DriverManager.getConnection(SharedTestDatabase.container().getJdbcUrl(), user(),
                password()); Statement statement = server.createStatement()) {
            statement.execute("CREATE DATABASE " + this.database);
        }
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.execute(migration("V1__create_configuration_schema.sql"));
            statement.execute("SET search_path = sgc");
            statement.execute(migration("V3__create_gateway_schema_configuration.sql"));
        }
    }

    @AfterEach
    void dropTheDatabase() throws SQLException {
        try (Connection server = DriverManager.getConnection(SharedTestDatabase.container().getJdbcUrl(), user(),
                password()); Statement statement = server.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + this.database + " WITH (FORCE)");
        }
    }

    // [itest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void twoInstancesRegisteringOneSchemaAtOnceKeepItOnceAndOnlyOneOfThemRegisteredIt() throws Exception {
        final List<JdbcSchemaConfigurations> instances = List.of(instance(), instance());
        for (int number = 0; number < SCHEMAS; ++number) {
            final SchemaConfiguration schema = new SchemaConfiguration(this.prefix + number, SchemaMode.BUFFERED,
                    "rewind-bank");
            final CyclicBarrier together = new CyclicBarrier(instances.size());
            final List<CompletableFuture<Boolean>> registered = new ArrayList<>();
            for (final JdbcSchemaConfigurations instance : instances) {
                registered.add(CompletableFuture.supplyAsync(() -> {
                    await(together);
                    return instance.declare(schema, "sgc-gateway");
                }, task -> Thread.ofVirtual().start(task)));
            }
            assertThat(registered.stream().map(answer -> answer.orTimeout(30, TimeUnit.SECONDS).join()))
                    .as("which instance registered %s", schema.schema()).containsExactlyInAnyOrder(true, false);
        }
        assertThat(count("sgc.sgc_gateway_schema")).isEqualTo(SCHEMAS);
        assertThat(count("sgc.sgc_gateway_schema_audit")).isEqualTo(SCHEMAS);
    }

    private JdbcSchemaConfigurations instance() {
        return new JdbcSchemaConfigurations(JdbcClient.create(new DriverManagerDataSource(url(), user(), password())),
                Duration.ofSeconds(5));
    }

    private long count(final String table) throws SQLException {
        try (Connection connection = connection();
                PreparedStatement rows = connection.prepareStatement(
                        "SELECT count(*) FROM " + table + " WHERE schema_name LIKE ?")) {
            rows.setString(1, this.prefix + "%");
            try (ResultSet result = rows.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }

    private static void await(final CyclicBarrier barrier) {
        try {
            barrier.await(30, TimeUnit.SECONDS);
        } catch (final Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String migration(final String name) throws IOException {
        try (InputStream script = JdbcSchemaConfigurationsIT.class.getResourceAsStream("/db/migration/" + name)) {
            if (script == null) {
                throw new IllegalStateException("missing migration " + name);
            }
            return new String(script.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String url() {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        return container.getJdbcUrl().replace("/" + container.getDatabaseName(), "/" + this.database);
    }

    private static String user() {
        return SharedTestDatabase.container().getUsername();
    }

    private static String password() {
        return SharedTestDatabase.container().getPassword();
    }

    private Connection connection() throws SQLException {
        return DriverManager.getConnection(url(), user(), password());
    }
}
