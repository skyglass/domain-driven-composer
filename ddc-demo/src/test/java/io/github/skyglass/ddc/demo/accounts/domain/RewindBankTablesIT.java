package io.github.skyglass.ddc.demo.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * Proves that the build of Rewind Bank generates the PostgreSQL migrations of its {@code account} and {@code transfer}
 * tables into its jar, one per aggregate, numbered by name.
 */
class RewindBankTablesIT {
    // [itest -> dsn~database-plugins-behind-spi~1]
    @Test
    void theBuildGeneratesTheTablesOfEveryAggregateForPostgresql() throws IOException {
        assertThat(migration("V1_1__ddc_account.sql")).contains("CREATE TABLE account_event (",
                "CREATE TABLE account_state (", "    balance numeric(12,2),", "    overdraft_limit numeric(12,2),",
                "    needs_decision boolean,", "CREATE TABLE account_outbox (");
        assertThat(migration("V1_2__ddc_transfer.sql")).contains("CREATE TABLE transfer_event (",
                "CREATE TABLE transfer_state (", "    from_account text,", "CREATE TABLE transfer_outbox (");
    }

    private static String migration(final String fileName) throws IOException {
        try (InputStream input = Account.class.getClassLoader().getResourceAsStream("db/migration/ddc/" + fileName)) {
            assertThat(input).as("db/migration/ddc/" + fileName + " on the classpath").isNotNull();
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
