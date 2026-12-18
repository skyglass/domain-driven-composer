package net.skycomposer.sgc.gateway.access.internal.adapter.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.gateway.LeaderJob;
import net.skycomposer.sgc.gateway.LeaderJobFailure;
import net.skycomposer.sgc.gateway.LeaderJobFailureScope;
import net.skycomposer.sgc.gateway.LeaderJobRegistrar;
import net.skycomposer.sgc.gateway.LeaderJobRegistration;
import net.skycomposer.sgc.gateway.LeaderJobSettings;
import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.access.application.service.GrantSnapshotRefresherUseCase;

class GrantSnapshotRefreshJobTest {
    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void registersTheRefreshAsALeaderJobThatFailsWhenACatalogCannotBeRead() throws Exception {
        final GrantCatalog catalog = mock(GrantCatalog.class);
        when(catalog.bufferedSchemas()).thenReturn(Map.of("rewind-bank", Set.of("bank")));
        when(catalog.read(any(), anySet())).thenThrow(new ProviderException("08006", "gone", null));
        final GrantSnapshotRefreshJob configuration = new GrantSnapshotRefreshJob();
        final GrantSnapshotRefresherUseCase refresher = configuration.grantSnapshotRefresherUseCase(catalog,
                mock(GrantSnapshots.class), Duration.ofSeconds(5), Duration.ofSeconds(1));
        final LeaderJobRegistrar registrar = mock(LeaderJobRegistrar.class);
        final AtomicReference<LeaderJobSettings> settings = new AtomicReference<>();
        final AtomicReference<LeaderJob> job = new AtomicReference<>();
        when(registrar.register(any(), any())).thenAnswer(call -> {
            settings.set(call.getArgument(0));
            job.set(call.getArgument(1));
            return (LeaderJobRegistration) () -> {
                // nothing to stop
            };
        });

        configuration.grantSnapshotRefresh(registrar, refresher, Duration.ofSeconds(1), Duration.ofSeconds(5));

        assertThat(settings.get().kind()).isEqualTo(GrantSnapshotRefreshJob.NAME);
        assertThat(settings.get().interval()).isEqualTo(Duration.ofSeconds(1));
        assertThat(settings.get().overdueLimit()).isEqualTo(Duration.ofSeconds(5));
        assertThatThrownBy(job.get()::run).isInstanceOfSatisfying(LeaderJobFailure.class,
                failure -> assertThat(failure.scope()).isEqualTo(LeaderJobFailureScope.DEPENDENCY))
                .hasMessageContaining("rewind-bank");
    }

    @Test
    void aRefreshThatReadEveryCatalogSucceeds() throws Exception {
        final GrantCatalog catalog = mock(GrantCatalog.class);
        when(catalog.bufferedSchemas()).thenReturn(Map.of());
        assertThat(GrantSnapshotRefreshJob.run(new GrantSnapshotRefreshJob().grantSnapshotRefresherUseCase(catalog,
                mock(GrantSnapshots.class), Duration.ofSeconds(5), Duration.ofSeconds(1)))).isEqualTo(List.of());
    }
}
