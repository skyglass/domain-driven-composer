package io.github.skyglass.ddc.gateway.writeintake.internal.adapter.intake;

import java.util.Optional;
import java.util.Set;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.database.spi.GatewayAnswer;
import io.github.skyglass.ddc.database.spi.SessionSearchPath;
import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.database.spi.StatementTooComplexException;
import io.github.skyglass.ddc.gateway.IntakeChecks;
import io.github.skyglass.ddc.gateway.writeintake.application.service.IntakeValidatorUseCase;
import io.github.skyglass.ddc.gateway.writeintake.domain.IntakeRefusal;

/** Serves the statement intake's checks of a buffered write with the write intake's validator. */
@PrimaryAdapter
@Component
class WriteIntakeChecks implements IntakeChecks {
    private final IntakeValidatorUseCase validator;

    WriteIntakeChecks(final IntakeValidatorUseCase validator) {
        this.validator = validator;
    }

    @Override
    public Optional<GatewayAnswer.Refused> refusal(final String reference, final StatementAnalysis analysis,
            final SessionSearchPath searchPath) {
        return this.validator.validate(reference, analysis.references(), searchPath).map(WriteIntakeChecks::answer);
    }

    @Override
    public GatewayAnswer.Refused tooComplex(final StatementTooComplexException tooComplex) {
        return answer(this.validator.tooComplex(tooComplex));
    }

    @Override
    public void structuresChanged(final String reference, final Set<String> schemas) {
        this.validator.forget(reference, schemas);
    }

    private static GatewayAnswer.Refused answer(final IntakeRefusal refusal) {
        return new GatewayAnswer.Refused(refusal.sqlState(), refusal.message());
    }
}
