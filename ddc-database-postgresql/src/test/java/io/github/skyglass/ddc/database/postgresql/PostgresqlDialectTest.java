package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.ServiceLoader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.skyglass.ddc.database.spi.AggregateTables;
import io.github.skyglass.ddc.database.spi.Column;
import io.github.skyglass.ddc.database.spi.SqlDialect;
import io.github.skyglass.ddc.database.spi.ValueKind;

class PostgresqlDialectTest {
    private final PostgresqlDialect dialect = new PostgresqlDialect();

    @Test
    void isFoundByItsNameWithTheServiceLoader() {
        assertThat(ServiceLoader.load(SqlDialect.class).stream().map(provider -> provider.get().name()))
                .containsExactly("postgresql");
    }

    // [utest -> dsn~database-plugins-behind-spi~1]
    @ParameterizedTest
    @CsvSource({ "TEXT,0,0,text", "INTEGER,0,0,bigint", "DECIMAL,12,2,'numeric(12,2)'", "BOOLEAN,0,0,boolean",
            "TIMESTAMP,0,0,timestamptz", "UUID,0,0,uuid", "JSON,0,0,jsonb" })
    void mapsEveryKindOfValueToAColumnType(final ValueKind kind, final int precision, final int scale,
            final String type) {
        assertThat(PostgresqlDialect.columnType(new Column("value", kind, precision, scale))).isEqualTo(type);
    }

    // [utest -> dsn~event-table-layout~1]
    @Test
    void namesTheTablesAndColumnsInSnakeCase() {
        final String sql = this.dialect.createTables(new AggregateTables("bankAccount",
                new Column("accountId", ValueKind.UUID, 0, 0), List.of(new Column("overdraftLimit", ValueKind.DECIMAL,
                        12, 2))));

        assertThat(sql).contains("CREATE TABLE bank_account_event (", "    stream_id uuid NOT NULL,",
                "CREATE TABLE bank_account_state (", "    account_id uuid NOT NULL,",
                "    overdraft_limit numeric(12,2),", "EXCLUDE USING gist (account_id WITH =, valid WITH &&)",
                "FOR month IN 0..11 LOOP");
    }

    @Test
    void refusesAMissingBtreeGistWithTheStatementForTheDba() {
        final String sql = this.dialect.createTables(new AggregateTables("account",
                new Column("id", ValueKind.TEXT, 0, 0), List.of()));

        assertThat(sql).contains("RAISE EXCEPTION USING MESSAGE = 'E-PG-1: ")
                .contains("Ask the DBA to run ''CREATE EXTENSION btree_gist''");
    }
}
