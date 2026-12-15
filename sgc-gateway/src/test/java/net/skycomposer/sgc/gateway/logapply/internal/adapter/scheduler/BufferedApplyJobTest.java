package net.skycomposer.sgc.gateway.logapply.internal.adapter.scheduler;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.LeaderJobFailure;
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
}
