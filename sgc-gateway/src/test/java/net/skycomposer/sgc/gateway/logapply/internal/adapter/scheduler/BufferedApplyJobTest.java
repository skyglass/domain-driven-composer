package net.skycomposer.sgc.gateway.logapply.internal.adapter.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.LeaderJobFailure;
import net.skycomposer.sgc.gateway.LeaderJobRegistration;
import net.skycomposer.sgc.gateway.logapply.application.service.BufferedBatchApplierUseCase;

class BufferedApplyJobTest {
    @Test
    void aRunThatCouldNotReachAReferenceFailsAsADependency() {
        final BufferedBatchApplierUseCase applier = mock(BufferedBatchApplierUseCase.class);
        when(applier.applyAll()).thenReturn(new BufferedBatchApplierUseCase.Run(1, 0, 0, false, List.of()),
                new BufferedBatchApplierUseCase.Run(0, 0, 0, false, List.of("branch")));

        assertThatCode(() -> BufferedApplyJob.run(applier)).doesNotThrowAnyException();
        assertThatThrownBy(() -> BufferedApplyJob.run(applier)).isInstanceOf(LeaderJobFailure.class)
                .hasMessageContaining("branch");
    }

    // [utest -> dsn~wake-the-apply-by-an-in-memory-commit-signal~1]
    @Test
    void aCommitWakesTheApplyUnlessItsLastRunEndedOnAConflict() {
        final List<Duration> wakes = new ArrayList<>();
        final BufferedApplyJob.Wake wake = new BufferedApplyJob.Wake(Duration.ofMillis(5));
        wake.committed("rewind-bank", "transfers");
        wake.registered(new LeaderJobRegistration() {
            @Override
            public void close() {
                // nothing to stop
            }

            @Override
            public void wake(final Duration delay) {
                wakes.add(delay);
            }
        });
        wake.committed("rewind-bank", "transfers");
        wake.ran(new BufferedBatchApplierUseCase.Run(1, 0, 1, false, List.of()));
        wake.committed("rewind-bank", "transfers");
        wake.ran(new BufferedBatchApplierUseCase.Run(1, 0, 0, true, List.of()));
        wake.committed("rewind-bank", "transfers");
        wake.ran(new BufferedBatchApplierUseCase.Run(1, 0, 0, false, List.of()));
        wake.committed("rewind-bank", "transfers");
        assertThat(wakes).containsExactly(Duration.ofMillis(5), Duration.ofMillis(5));
    }
}
