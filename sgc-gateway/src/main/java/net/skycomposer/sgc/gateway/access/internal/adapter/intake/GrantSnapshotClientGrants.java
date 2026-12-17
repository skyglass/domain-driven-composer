package net.skycomposer.sgc.gateway.access.internal.adapter.intake;

import java.util.Optional;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.stereotype.Component;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.SessionRole;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.gateway.ClientGrants;
import net.skycomposer.sgc.gateway.access.application.service.GrantSnapshotRefresherUseCase;

/** Serves the statement intake's check of a client's grants with the grant snapshots (ADR-146). */
@PrimaryAdapter
@Component
class GrantSnapshotClientGrants implements ClientGrants {
    private final GrantSnapshotRefresherUseCase refresher;

    GrantSnapshotClientGrants(final GrantSnapshotRefresherUseCase refresher) {
        this.refresher = refresher;
    }

    @Override
    public Optional<GatewayAnswer.Refused> refusal(final String reference, final String schema,
            final SessionRole role, final String sql, final StatementAnalysis analysis) {
        return this.refresher.refusal(reference, schema, role, sql, analysis)
                .map(refused -> new GatewayAnswer.Refused(refused.sqlState(), refused.message()));
    }
}
