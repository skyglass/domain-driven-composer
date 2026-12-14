package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.skyglass.ddc.database.spi.JdbcProviderSession;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * Reads the structures of a schema with a catalog login that has no data rights (ADR-206), as the intake checks do
 * (ADR-208).
 */
class PostgresqlStructureCatalogIT {
    private final String suffix = UUID.randomUUID().toString().replace("-", "").toLowerCase(Locale.ROOT);
    private final String schema = "catalog_" + this.suffix;
    private final String catalogLogin = "catalog_reader_" + this.suffix;
    private final String password = UUID.randomUUID().toString();
    private final PostgresqlStructureCatalog catalog = new PostgresqlStructureCatalog();
    private Connection dba;

    @BeforeEach
    void theDbaCreatesASchemaAndACatalogLogin() throws SQLException {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        this.dba = connect(container.getUsername(), container.getPassword());
        execute("CREATE SCHEMA " + this.schema);
        execute("CREATE TYPE " + this.schema + ".party AS (name text, iban text)");
        execute("CREATE TABLE " + this.schema + ".transfer (id integer PRIMARY KEY, amount numeric NOT NULL, payee "
                + this.schema + ".party)");
        execute("INSERT INTO " + this.schema + ".transfer VALUES (7, 10, NULL)");
        execute("CREATE FUNCTION " + this.schema + ".fee(amount numeric, rate numeric DEFAULT 0.01) RETURNS numeric "
                + "LANGUAGE sql AS 'SELECT amount * rate'");
        execute("CREATE FUNCTION " + this.schema + ".total(VARIADIC amounts numeric[]) RETURNS numeric "
                + "LANGUAGE sql AS 'SELECT sum(a) FROM unnest(amounts) a'");
        execute("CREATE TYPE " + this.schema + ".currency AS ENUM ('EUR', 'USD')");
        SharedTestDatabase.applySetup("catalog-login", java.util.Map.of("ROLE", this.catalogLogin, "PASSWORD",
                this.password));
    }

    @AfterEach
    void theDbaDropsThem() throws SQLException {
        execute("DROP SCHEMA " + this.schema + " CASCADE");
        execute("DROP OWNED BY " + this.catalogLogin);
        execute("DROP ROLE " + this.catalogLogin);
        this.dba.close();
    }

    // [itest -> dsn~catalog-login-without-data-rights~1]
    // [itest -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    @Test
    void theCatalogLoginReadsStructuresButNoRow() throws Exception {
        try (Connection connection = connect(this.catalogLogin, this.password);
                ProviderSession session = new JdbcProviderSession(connection)) {
            assertThat(this.catalog.schemaExists(session, this.schema)).isTrue();
            assertThat(this.catalog.schemaExists(session, "no_such_schema")).isFalse();
            assertThat(this.catalog.relation(session, this.schema, "transfer"))
                    .contains(new RelationStructure(this.schema, "transfer", java.util.Set.of("id", "amount", "payee"),
                            java.util.Set.of("payee")));
            assertThat(this.catalog.relation(session, this.schema, "transfr")).isEmpty();
            assertThat(this.catalog.functions(session, this.schema, "fee")).containsExactly(new FunctionArity(2, 1,
                    false));
            assertThat(this.catalog.functions(session, this.schema, "total")).containsExactly(new FunctionArity(1, 0,
                    true));
            assertThat(this.catalog.functions(session, "pg_catalog", "round")).isNotEmpty();
            assertThat(this.catalog.functions(session, this.schema, "roundd")).isEmpty();
            assertThat(this.catalog.typeExists(session, this.schema, "currency")).isTrue();
            assertThat(this.catalog.typeExists(session, this.schema, "colour")).isFalse();
            try (Statement statement = connection.createStatement()) {
                assertThatThrownBy(() -> statement.executeQuery("SELECT * FROM " + this.schema + ".transfer"))
                        .isInstanceOf(SQLException.class).hasMessageContaining("permission denied");
            }
        }
    }

    private static Connection connect(final String user, final String password) throws SQLException {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        return DriverManager.getConnection("jdbc:postgresql://localhost:"
                + container.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT) + "/" + container.getDatabaseName()
                + "?sslmode=require", user, password);
    }

    private void execute(final String sql) throws SQLException {
        try (Statement statement = this.dba.createStatement()) {
            statement.execute(sql);
        }
    }
}
