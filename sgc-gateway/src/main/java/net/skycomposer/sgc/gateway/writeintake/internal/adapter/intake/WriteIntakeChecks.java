package net.skycomposer.sgc.gateway.writeintake.internal.adapter.intake;

import java.util.Optional;
import java.util.Set;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.stereotype.Component;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.SessionSearchPath;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementTooComplexException;
import net.skycomposer.sgc.gateway.IntakeChecks;
import net.skycomposer.sgc.gateway.writeintake.application.service.AsynchronousWriteAcceptorUseCase;
import net.skycomposer.sgc.gateway.writeintake.application.service.IntakeValidatorUseCase;
import net.skycomposer.sgc.gateway.writeintake.domain.IntakeRefusal;

/** Serves the statement intake's checks of a buffered write with the write intake's validator. */
@PrimaryAdapter
@Component
class WriteIntakeChecks implements IntakeChecks {
    private final IntakeValidatorUseCase validator;
    private final AsynchronousWriteAcceptorUseCase acceptor;

    WriteIntakeChecks(final IntakeValidatorUseCase validator, final AsynchronousWriteAcceptorUseCase acceptor) {
        this.validator = validator;
        this.acceptor = acceptor;
    }

    @Override
    public Optional<GatewayAnswer.Refused> registrationRefusal(final String reference, final String schema) {
        return this.acceptor.registrationRefusal(reference, schema).map(WriteIntakeChecks::answer);
    }

    @Override
    public Optional<GatewayAnswer.Refused> refusal(final String reference, final StatementAnalysis analysis,
            final SessionSearchPath searchPath) {
        return this.validator.validate(reference, analysis.references(), searchPath)
                .or(() -> this.acceptor.formRefusal(analysis)).map(WriteIntakeChecks::answer);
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
