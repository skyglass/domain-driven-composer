package io.github.skyglass.ddc.gateway.writeintake.internal.adapter.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.GatewayAnswer;
import io.github.skyglass.ddc.database.spi.SessionSearchPath;
import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.database.spi.StatementKind;
import io.github.skyglass.ddc.database.spi.StatementTooComplexException;
import io.github.skyglass.ddc.database.spi.StructureReferences;
import io.github.skyglass.ddc.gateway.writeintake.application.service.AsynchronousWriteAcceptorUseCase;
import io.github.skyglass.ddc.gateway.writeintake.application.service.IntakeValidatorUseCase;
import io.github.skyglass.ddc.gateway.writeintake.domain.IntakeRefusal;

class WriteIntakeChecksTest {
    private final IntakeValidatorUseCase validator = mock(IntakeValidatorUseCase.class);
    private final AsynchronousWriteAcceptorUseCase acceptor = mock(AsynchronousWriteAcceptorUseCase.class);
    private final WriteIntakeChecks checks = new WriteIntakeChecks(this.validator, this.acceptor);

    @Test
    void answersARegistrationRefusalWithItsSqlstateAndMessage() {
        when(this.acceptor.registrationRefusal("rewind-bank", "archive")).thenReturn(Optional.of(
                new IntakeRefusal("registration", "archive", "42501", "E-DDC-98: cannot")));
        assertThat(this.checks.registrationRefusal("rewind-bank", "archive"))
                .contains(new GatewayAnswer.Refused("42501", "E-DDC-98: cannot"));
    }

    @Test
    void answersARefusalWithItsSqlstateAndMessage() {
        final SessionSearchPath path = SessionSearchPath.of("public");
        when(this.validator.validate("rewind-bank", StructureReferences.none(), path)).thenReturn(Optional.of(
                new IntakeRefusal("unknown-column", "colour", "42703", "E-DDC-86: no colour")));
        assertThat(this.checks.refusal("rewind-bank", new StatementAnalysis(StatementKind.WRITE, Set.of()), path))
                .contains(new GatewayAnswer.Refused("42703", "E-DDC-86: no colour"));
    }

    @Test
    void answersANestingTooDeepAndForgetsChangedStructures() {
        final StatementTooComplexException tooComplex = new StatementTooComplexException(201, 200);
        when(this.validator.tooComplex(tooComplex)).thenReturn(new IntakeRefusal("nesting", "limit", "54001",
                "E-DDC-89: too deep"));
        assertThat(this.checks.tooComplex(tooComplex)).isEqualTo(new GatewayAnswer.Refused("54001",
                "E-DDC-89: too deep"));
        this.checks.structuresChanged("rewind-bank", Set.of("transfers"));
        verify(this.validator).forget("rewind-bank", Set.of("transfers"));
    }
}
