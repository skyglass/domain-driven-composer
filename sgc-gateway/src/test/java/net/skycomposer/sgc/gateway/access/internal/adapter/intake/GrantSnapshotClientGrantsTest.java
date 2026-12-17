package net.skycomposer.sgc.gateway.access.internal.adapter.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.SessionRole;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.gateway.access.application.service.GrantSnapshotRefresherUseCase;
import net.skycomposer.sgc.gateway.access.domain.GrantRefusal;

class GrantSnapshotClientGrantsTest {
    @Test
    void answersTheIntakeWithTheRefusalOfTheSnapshot() {
        final GrantSnapshotRefresherUseCase refresher = mock(GrantSnapshotRefresherUseCase.class);
        final StatementAnalysis analysis = StatementAnalysis.unrecognized();
        final SessionRole teller = SessionRole.of("teller");
        when(refresher.refusal("rewind-bank", "bank", teller, "sql", analysis))
                .thenReturn(Optional.of(new GrantRefusal("42501", "E-SGC-122: lacks INSERT")));
        assertThat(new GrantSnapshotClientGrants(refresher).refusal("rewind-bank", "bank", teller, "sql", analysis))
                .contains(new GatewayAnswer.Refused("42501", "E-SGC-122: lacks INSERT"));
    }
}
