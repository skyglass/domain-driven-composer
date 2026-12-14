package io.github.skyglass.ddc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.JdbcProviderSession;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.SessionSearchPath;
import io.github.skyglass.ddc.database.spi.StatementAnalyzer;
import io.github.skyglass.ddc.database.spi.StructureCatalog;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * Compares the intake validation with PostgreSQL itself (ADR-208): every write it refuses, PostgreSQL refuses with the
 * same SQLSTATE, and every write it passes, PostgreSQL runs or refuses for a reason no intake check claims.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IntakeValidationComparisonIT {
    private final String schema = "intake_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12)
            .toLowerCase(Locale.ROOT);
    private Connection dba;
    private ProviderSession session;
    private StructureCatalog catalog;
    private StatementAnalyzer grammar;
    private SessionSearchPath searchPath;

    @BeforeAll
    void theDbaCreatesRewindBanksTables() throws SQLException {
        this.dba = SharedTestDatabase.asDba();
        execute("CREATE SCHEMA " + this.schema,
                "CREATE TABLE " + this.schema + ".transfer (id integer PRIMARY KEY, amount numeric NOT NULL)",
                "CREATE TABLE " + this.schema + ".fee (id integer, amount numeric, rate numeric)",
                "CREATE TABLE " + this.schema + ".note (id integer, text text)",
                "SET search_path TO " + this.schema + ", public");
        this.session = new JdbcProviderSession(this.dba);
        this.catalog = ServiceLoader.load(DatabaseProvider.class).stream().map(ServiceLoader.Provider::get)
                .filter(provider -> provider.name().equals("postgresql")).findFirst().orElseThrow()
                .structureCatalog().orElseThrow();
        this.grammar = ServiceLoader.load(StatementAnalyzer.class).stream().map(ServiceLoader.Provider::get)
                .filter(analyzer -> analyzer.name().equals("postgresql")).findFirst().orElseThrow();
        try (Statement statement = this.dba.createStatement(); ResultSet path = statement.executeQuery(
                "SELECT current_schema(), array_to_string(current_schemas(true), ',')")) {
            path.next();
            this.searchPath = new SessionSearchPath(path.getString(1), List.of(path.getString(2).split(",")));
        }
    }

    @AfterAll
    void theDbaDropsThem() throws SQLException {
        execute("DROP SCHEMA " + this.schema + " CASCADE");
        this.dba.close();
    }

    // [itest -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', quoteCharacter = '~', nullValues = "passes", textBlock = """
            INSERT INTO S.transfr (id) VALUES (7)                                                  | 42P01
            DELETE FROM nosuch WHERE id = 7                                                         | 42P01
            UPDATE S.transfer SET amount = 1 FROM fees WHERE transfer.id = 7                        | 42P01
            INSERT INTO S.transfer (id, colour) VALUES (7, 'red')                                   | 42703
            UPDATE S.transfer SET amount = 1 WHERE colour = 'red'                                   | 42703
            UPDATE S.transfer t SET amount = 1 WHERE t.rate = 2                                     | 42703
            DELETE FROM S.transfer RETURNING S.transfer.colour                                      | 42703
            UPDATE S.transfer SET amount = 1 FROM S.fee WHERE id = 7                                | 42702
            UPDATE S.transfer SET amount = roundd(amount) WHERE id = 7                              | 42883
            UPDATE S.transfer SET amount = round(amount, 2, 3) WHERE id = 7                         | 42883
            UPDATE S.transfer SET amount = pg_catalog.roundd(1, 2) WHERE id = 7                     | 42883
            DELETE FROM transfer WHERE id = 7                                                       | passes
            INSERT INTO S.transfer (id, amount) VALUES (7, round(1.5))                              | passes
            UPDATE S.transfer SET amount = f.amount FROM S.fee f WHERE transfer.id = f.id           | passes
            UPDATE S.note SET text = 'x' FROM S.fee JOIN S.transfer USING (id, amount) WHERE amount > 0 | passes
            UPDATE S.transfer SET amount = int4(amount) WHERE current_user IS NOT NULL AND transfer IS NOT NULL | passes
            UPDATE S.transfer SET amount = coalesce(amount, 0) + abs(amount) WHERE id = 7 RETURNING id | passes
            WITH late AS (SELECT 7 AS colour) UPDATE S.transfer SET amount = 1 WHERE id IN (SELECT colour FROM late) | passes
            DELETE FROM S.transfer USING S.fee f WHERE f.id = transfer.id AND f.rate > 0            | passes
            INSERT INTO S.transfer (id, amount) VALUES (8, 1) ON CONFLICT (id) DO UPDATE SET amount = excluded.amount | passes
            UPDATE S.transfer SET amount = extract(year FROM now()) WHERE id = 7                    | passes
            UPDATE S.transfer SET amount = format('%s', 1, 2, 3)::numeric WHERE id = 7              | passes
            """)
    void refusesExactlyWhatPostgresqlRefuses(final String write, final String sqlState) throws SQLException {
        final String sql = write.replace("S.", this.schema + ".");
        final Optional<IntakeRefusal> refusal = new IntakeValidationDomainService().check(
                this.grammar.analyze(sql).references(), this.searchPath, new Catalog());
        assertThat(refusal.map(IntakeRefusal::sqlState).orElse(null)).as("the intake's answer to %s", sql)
                .isEqualTo(sqlState);
        assertThat(onPostgresql(sql)).as("PostgreSQL's answer to %s", sql).isEqualTo(sqlState);
    }

    private String onPostgresql(final String sql) throws SQLException {
        this.dba.setAutoCommit(false);
        try (Statement statement = this.dba.createStatement()) {
            statement.execute(sql);
            return null;
        } catch (final SQLException exception) {
            return exception.getSQLState();
        } finally {
            this.dba.rollback();
            this.dba.setAutoCommit(true);
        }
    }

    private void execute(final String... statements) throws SQLException {
        try (Statement statement = this.dba.createStatement()) {
            for (final String sql : statements) {
                statement.execute(sql);
            }
        }
    }

    /** The catalog of the shared database, read with no cache. */
    private final class Catalog implements StructureView {
        @Override
        public StructureLookup<RelationStructure> relation(final String schema, final String name) {
            return read(() -> IntakeValidationComparisonIT.this.catalog.relation(IntakeValidationComparisonIT.this.session,
                    schema, name).<StructureLookup<RelationStructure>>map(StructureLookup::found)
                    .orElseGet(StructureLookup::missing));
        }

        @Override
        public StructureLookup<List<FunctionArity>> functions(final String schema, final String name) {
            return read(() -> {
                final List<FunctionArity> arities = IntakeValidationComparisonIT.this.catalog.functions(
                        IntakeValidationComparisonIT.this.session, schema, name);
                return arities.isEmpty() ? StructureLookup.missing() : StructureLookup.found(arities);
            });
        }

        @Override
        public StructureLookup<Boolean> type(final String schema, final String name) {
            return read(() -> IntakeValidationComparisonIT.this.catalog.typeExists(
                    IntakeValidationComparisonIT.this.session, schema, name) ? StructureLookup.found(Boolean.TRUE)
                            : StructureLookup.missing());
        }

        private <T> StructureLookup<T> read(final Read<T> read) {
            try {
                return read.run();
            } catch (final ProviderException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }

    @FunctionalInterface
    private interface Read<T> {
        StructureLookup<T> run() throws ProviderException;
    }
}
