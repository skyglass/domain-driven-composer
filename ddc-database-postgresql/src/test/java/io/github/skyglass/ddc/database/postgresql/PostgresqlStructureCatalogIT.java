package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.OptionalInt;
import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.skyglass.ddc.database.spi.JdbcProviderSession;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.StructureCatalog.ColumnType;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;
import io.github.skyglass.ddc.database.spi.StructureCatalog.TypeAssignments;
import io.github.skyglass.ddc.database.spi.StructureCatalog.TypeCategory;
import io.github.skyglass.ddc.testsupport.FreshDatabaseSetup;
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
        execute("CREATE DOMAIN " + this.schema + ".amount AS numeric(12, 2) CHECK (VALUE >= 0)");
        execute("CREATE DOMAIN " + this.schema + ".code AS varchar(3)");
        execute("CREATE DOMAIN " + this.schema + ".short_code AS " + this.schema + ".code");
        execute("CREATE TABLE " + this.schema + ".card (id bigint, iban char(4), fee " + this.schema
                + ".amount, code " + this.schema + ".code, short " + this.schema + ".short_code, active boolean, "
                + "opened timestamptz, currency " + this.schema + ".currency)");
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
                            java.util.Set.of("payee"), java.util.Map.of(
                                    "id", builtIn("int4", TypeCategory.NUMERIC, OptionalInt.empty()),
                                    "amount", builtIn("numeric", TypeCategory.NUMERIC, OptionalInt.empty()),
                                    "payee", new ColumnType(this.schema, "party", TypeCategory.OTHER,
                                            OptionalInt.empty()))));
            assertThat(this.catalog.relation(session, this.schema, "transfr")).isEmpty();
            assertThat(this.catalog.functions(session, this.schema, "fee")).containsExactly(new FunctionArity(2, 1,
                    false));
            assertThat(this.catalog.functions(session, this.schema, "total")).containsExactly(new FunctionArity(1, 0,
                    true));
            assertThat(this.catalog.functions(session, "pg_catalog", "round")).isNotEmpty();
            assertThat(this.catalog.functions(session, this.schema, "roundd")).isEmpty();
            assertThat(this.catalog.typeExists(session, this.schema, "currency")).isTrue();
            assertThat(this.catalog.typeExists(session, this.schema, "colour")).isFalse();
            assertThat(this.catalog.relation(session, this.schema, "card")).hasValueSatisfying(card -> assertThat(
                    card.types()).containsExactlyInAnyOrderEntriesOf(java.util.Map.of(
                    "id", builtIn("int8", TypeCategory.NUMERIC, OptionalInt.empty()),
                    "iban", builtIn("bpchar", TypeCategory.STRING, OptionalInt.of(4)),
                    "fee", builtIn("numeric", TypeCategory.NUMERIC, OptionalInt.empty()),
                    "code", builtIn("varchar", TypeCategory.STRING, OptionalInt.of(3)),
                    "active", builtIn("bool", TypeCategory.BOOLEAN, OptionalInt.empty()),
                    "opened", builtIn("timestamptz", TypeCategory.DATETIME, OptionalInt.empty()),
                    "currency", new ColumnType(this.schema, "currency", TypeCategory.OTHER, OptionalInt.empty()))));
            assertThat(this.catalog.assignments(session)).hasValueSatisfying(rules -> {
                assertThat(rules.casts()).contains(new TypeAssignments.Cast("pg_catalog.int4", "pg_catalog.numeric"),
                        new TypeAssignments.Cast("pg_catalog.timestamptz", "pg_catalog.date"));
                assertThat(rules.casts()).doesNotContain(new TypeAssignments.Cast("pg_catalog.bool",
                        "pg_catalog.int4"));
                assertThat(rules.numericTypes()).contains("pg_catalog.int2", "pg_catalog.numeric",
                        "pg_catalog.float8");
            });
            try (Statement statement = connection.createStatement()) {
                assertThatThrownBy(() -> statement.executeQuery("SELECT * FROM " + this.schema + ".transfer"))
                        .isInstanceOf(SQLException.class).hasMessageContaining("permission denied");
            }
        }
    }

    private static ColumnType builtIn(final String name, final TypeCategory category, final OptionalInt length) {
        return new ColumnType("pg_catalog", name, category, length);
    }

    @Test
    void theCatalogLoginSeesWhetherTheApplyLoginMayWriteASchema() throws Exception {
        final String applyLogin = "apply_" + this.suffix;
        SharedTestDatabase.applySetup("apply-login", java.util.Map.of("ROLE", applyLogin, "PASSWORD", this.password));
        try (Connection connection = connect(this.catalogLogin, this.password);
                ProviderSession session = new JdbcProviderSession(connection)) {
            assertThat(this.catalog.mayWrite(session, applyLogin, this.schema)).isFalse();
            FreshDatabaseSetup.guide().apply(this.dba, "apply-login-grants", java.util.Map.of("SCHEMA", this.schema,
                    "ROLE", applyLogin));
            assertThat(this.catalog.mayWrite(session, applyLogin, this.schema)).isTrue();
            execute("CREATE TABLE " + this.schema + ".late (id integer)");
            assertThat(this.catalog.mayWrite(session, applyLogin, this.schema)).isFalse();
            assertThat(this.catalog.mayWrite(session, "no_such_login", this.schema)).isFalse();
            assertThat(this.catalog.mayWrite(session, applyLogin, "no_such_schema")).isFalse();
        } finally {
            execute("DROP OWNED BY " + applyLogin);
            execute("DROP ROLE " + applyLogin);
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
