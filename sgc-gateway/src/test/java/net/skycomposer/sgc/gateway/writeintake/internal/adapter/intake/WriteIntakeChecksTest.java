package net.skycomposer.sgc.gateway.writeintake.internal.adapter.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.SessionSearchPath;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementKind;
import net.skycomposer.sgc.database.spi.StatementTooComplexException;
import net.skycomposer.sgc.database.spi.StructureReferences;
import net.skycomposer.sgc.gateway.writeintake.application.service.AsynchronousWriteAcceptorUseCase;
import net.skycomposer.sgc.gateway.writeintake.application.service.IntakeValidatorUseCase;
import net.skycomposer.sgc.gateway.writeintake.domain.IntakeRefusal;

class WriteIntakeChecksTest {
    private final IntakeValidatorUseCase validator = mock(IntakeValidatorUseCase.class);
    private final AsynchronousWriteAcceptorUseCase acceptor = mock(AsynchronousWriteAcceptorUseCase.class);
    private final WriteIntakeChecks checks = new WriteIntakeChecks(this.validator, this.acceptor);

    @Test
    void answersARegistrationRefusalWithItsSqlstateAndMessage() {
        when(this.acceptor.registrationRefusal("rewind-bank", "archive")).thenReturn(Optional.of(
                new IntakeRefusal("registration", "archive", "42501", "E-SGC-98: cannot")));
        assertThat(this.checks.registrationRefusal("rewind-bank", "archive"))
                .contains(new GatewayAnswer.Refused("42501", "E-SGC-98: cannot"));
    }

    @Test
    void answersARefusalWithItsSqlstateAndMessage() {
        final SessionSearchPath path = SessionSearchPath.of("public");
        when(this.validator.validate("rewind-bank", StructureReferences.none(), path)).thenReturn(Optional.of(
                new IntakeRefusal("unknown-column", "colour", "42703", "E-SGC-86: no colour")));
        assertThat(this.checks.refusal("rewind-bank", new StatementAnalysis(StatementKind.WRITE, Set.of()), path))
                .contains(new GatewayAnswer.Refused("42703", "E-SGC-86: no colour"));
    }

    @Test
    void answersANestingTooDeepAndForgetsChangedStructures() {
        final StatementTooComplexException tooComplex = new StatementTooComplexException(201, 200);
        when(this.validator.tooComplex(tooComplex)).thenReturn(new IntakeRefusal("nesting", "limit", "54001",
                "E-SGC-89: too deep"));
        assertThat(this.checks.tooComplex(tooComplex)).isEqualTo(new GatewayAnswer.Refused("54001",
                "E-SGC-89: too deep"));
        this.checks.structuresChanged("rewind-bank", Set.of("transfers"));
        verify(this.validator).forget("rewind-bank", Set.of("transfers"));
    }
}
