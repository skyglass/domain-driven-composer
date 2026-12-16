package net.skycomposer.sgc.gateway.intake.internal.adapter.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import net.skycomposer.sgc.gateway.intake.domain.SchemaConfiguration;
import net.skycomposer.sgc.gateway.intake.domain.SchemaMode;

// [utest -> dsn~route-by-a-snapshot-of-the-schema-configurations~1]
class JdbcSchemaConfigurationsTest {
    private static final String READ = "SELECT schema_name, mode, reference";

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec statement = mock(JdbcClient.StatementSpec.class);
    private JdbcSchemaConfigurations configurations;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void database() throws SQLException {
        final ResultSet row = mock(ResultSet.class);
        when(row.getString("schema_name")).thenReturn("accounts");
        when(row.getString("mode")).thenReturn(SchemaMode.BUFFERED.name());
        when(row.getString("reference")).thenReturn("reference");
        when(this.jdbc.sql(anyString())).thenReturn(this.statement);
        when(this.statement.param(anyString(), any())).thenReturn(this.statement);
        when(this.statement.update()).thenReturn(1);
        final JdbcClient.MappedQuerySpec<SchemaConfiguration> rows = mock(JdbcClient.MappedQuerySpec.class);
        final java.util.concurrent.atomic.AtomicReference<RowMapper<SchemaConfiguration>> mapper =
                new java.util.concurrent.atomic.AtomicReference<>();
        when(this.statement.query(any(RowMapper.class))).thenAnswer(invocation -> {
            mapper.set(invocation.getArgument(0));
            return rows;
        });
        when(rows.list()).thenAnswer(invocation -> List.of(mapper.get().mapRow(row, 1)));
        this.configurations = new JdbcSchemaConfigurations(this.jdbc, Duration.ofHours(1));
    }

    @Test
    void routesFromOneReadUntilThisInstanceChangesAConfiguration() {
        assertThat(this.configurations.find(Set.of("accounts", "ledger"))).containsOnlyKeys("accounts");
        assertThat(this.configurations.find(Set.of("accounts")).get("accounts").mode()).isEqualTo(SchemaMode.BUFFERED);
        verify(this.jdbc, times(1)).sql(startsWith(READ));
        verify(this.jdbc).sql(org.mockito.ArgumentMatchers.endsWith("WHERE mode <> 'PASS_THROUGH'"));
        final SchemaConfiguration ledger = new SchemaConfiguration("ledger", SchemaMode.REPLICABLE, "reference");
        assertThat(this.configurations.declare(ledger, "dba")).isTrue();
        this.configurations.find(Set.of("accounts"));
        this.configurations.save(ledger, "dba");
        this.configurations.find(Set.of("accounts"));
        assertThat(this.configurations.removePassThroughDeclarations("gateway start")).isEqualTo(1);
        this.configurations.find(Set.of("accounts"));
        verify(this.jdbc, times(4)).sql(startsWith(READ));
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void listsTheBufferedRegistrationsByReferenceAndEndsOneWithItsAuditRow() {
        assertThat(this.configurations.registered()).containsExactly(java.util.Map.entry("reference",
                Set.of("accounts")));
        assertThat(this.configurations.end("reference", "accounts", "gateway apply")).isTrue();
        verify(this.jdbc).sql(org.mockito.ArgumentMatchers.contains(
                "WHERE schema_name = :schema AND reference = :reference AND mode = 'BUFFERED'"));
        verify(this.statement).param("endedBy", "gateway apply");
        this.configurations.registered();
        verify(this.jdbc, times(2)).sql(startsWith(READ));
    }
}
