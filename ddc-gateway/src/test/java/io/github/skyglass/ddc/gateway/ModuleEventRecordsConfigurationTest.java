package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The SQL against PostgreSQL is proven by {@code RecordPurgeIT}; this checks what each kind returns and logs. */
class ModuleEventRecordsConfigurationTest {
    private static final Instant CUTOFF = Instant.parse("2026-11-30T12:00:00Z");
    private final ModuleEventRecordsConfiguration configuration = new ModuleEventRecordsConfiguration();
    private final JdbcClient jdbc = mock(JdbcClient.class, RETURNS_DEEP_STUBS);

    // [utest -> dsn~old-records-purged-after-their-retention~1]
    @Test
    void deletesCompletedPublicationsAndProcessedMarksInOneStatementEach() {
        when(jdbc.sql(anyString()).params(any(Object[].class)).update()).thenReturn(4);
        final ExpiringRecords completed = configuration.completedModuleEventPublications(jdbc);
        final ExpiringRecords marks = configuration.moduleEventProcessedMarks(jdbc);
        assertThat(completed.name()).isEqualTo("completed module event publications");
        assertThat(marks.name()).isEqualTo("module event processed marks");
        assertThat(completed.deleteEndedBefore(CUTOFF, 10)).isEqualTo(4);
        assertThat(marks.deleteEndedBefore(CUTOFF, 10)).isEqualTo(4);
    }

    // [utest -> dsn~old-records-purged-after-their-retention~1]
    @Test
    void namesEachFailedPublicationBeforeItDeletesIt() {
        final UUID failed = UUID.randomUUID();
        when(jdbc.sql(contains("status = 'FAILED'")).params(any(Object[].class)).query(UUID.class).list())
                .thenReturn(List.of(failed));
        when(jdbc.sql(contains("SELECT listener_id")).param(failed).query(String.class).single())
                .thenReturn("replication-listener");
        final ExpiringRecords records = configuration.failedModuleEventPublications(jdbc);
        assertThat(records.name()).isEqualTo("failed module event publications");
        assertThat(records.deleteEndedBefore(CUTOFF, 10)).isEqualTo(1);
        verify(jdbc.sql("DELETE FROM ddc.event_publication WHERE id = ?").param(failed)).update();
    }
}
