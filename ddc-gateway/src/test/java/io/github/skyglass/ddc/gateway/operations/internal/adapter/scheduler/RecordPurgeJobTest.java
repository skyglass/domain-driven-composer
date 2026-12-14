package io.github.skyglass.ddc.gateway.operations.internal.adapter.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import io.github.skyglass.ddc.gateway.ExpiringRecords;
import io.github.skyglass.ddc.gateway.LeaderJobRegistrar;
import io.github.skyglass.ddc.gateway.LeaderJob;
import io.github.skyglass.ddc.gateway.LeaderJobFailure;
import io.github.skyglass.ddc.gateway.LeaderJobFailureScope;
import io.github.skyglass.ddc.gateway.LeaderJobSettings;
import io.github.skyglass.ddc.gateway.operations.application.service.OldRecordPurgerUseCase;
import org.springframework.dao.DataAccessResourceFailureException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RecordPurgeJobTest {
    private final RecordPurgeJob configuration = new RecordPurgeJob();

    // [utest -> dsn~old-records-purged-after-their-retention~1]
    @Test
    void registersThePurgeAsALeaderJobThatRunsTheUseCase() throws Exception {
        final ExpiringRecords records = mock(ExpiringRecords.class);
        when(records.name()).thenReturn("marks");
        final var purge = configuration.oldRecordPurgerUseCase(List.of(records), Duration.ofDays(7), 50, () -> { });
        final LeaderJobRegistrar registrar = mock(LeaderJobRegistrar.class);
        configuration.recordPurge(registrar, purge, Duration.ofHours(1));

        final ArgumentCaptor<LeaderJobSettings> settings = ArgumentCaptor.forClass(LeaderJobSettings.class);
        final ArgumentCaptor<LeaderJob> job = ArgumentCaptor.forClass(LeaderJob.class);
        verify(registrar).register(settings.capture(), job.capture());
        assertThat(settings.getValue().kind()).isEqualTo(RecordPurgeJob.NAME);
        assertThat(settings.getValue().interval()).isEqualTo(Duration.ofHours(1));
        assertThat(settings.getValue().overdueLimit()).isEqualTo(Duration.ofHours(3));
        job.getValue().run();
        verify(records).deleteEndedBefore(any(Instant.class), org.mockito.ArgumentMatchers.eq(50));
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void reportsAnUnavailableConfigurationDatabaseAsADependencysFailure() {
        final OldRecordPurgerUseCase down = mock(OldRecordPurgerUseCase.class);
        when(down.purge()).thenThrow(new DataAccessResourceFailureException("connection refused"));
        final OldRecordPurgerUseCase broken = mock(OldRecordPurgerUseCase.class);
        when(broken.purge()).thenThrow(new IllegalStateException("E-DDC-65"));
        assertThatThrownBy(() -> RecordPurgeJob.run(down)).isInstanceOfSatisfying(LeaderJobFailure.class,
                failure -> assertThat(failure.scope()).isEqualTo(LeaderJobFailureScope.DEPENDENCY));
        assertThatThrownBy(() -> RecordPurgeJob.run(broken)).isInstanceOf(IllegalStateException.class);
    }
}
