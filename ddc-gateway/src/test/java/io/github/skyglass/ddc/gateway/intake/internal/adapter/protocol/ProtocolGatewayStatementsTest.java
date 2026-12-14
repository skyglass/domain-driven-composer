package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.ClientSessionAccess;
import io.github.skyglass.ddc.database.spi.ClientSessionFacts;
import io.github.skyglass.ddc.database.spi.GatewayAnswer;
import io.github.skyglass.ddc.gateway.intake.application.port.GatewayStatementParser;
import io.github.skyglass.ddc.gateway.intake.application.port.SessionAccess;
import io.github.skyglass.ddc.gateway.intake.application.service.SchemaDeclarerUseCase;
import io.github.skyglass.ddc.gateway.intake.application.service.SchemaListerUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.ClientSession;
import io.github.skyglass.ddc.gateway.intake.domain.GatewayStatement;
import io.github.skyglass.ddc.gateway.intake.domain.Refusal;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclaration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaMode;

class ProtocolGatewayStatementsTest {
    private static final ClientSession SESSION = new ClientSession("rewind-bank", "public");
    private static final GatewayStatement DECLARE = new GatewayStatement.Declare("accounts", Optional.empty(),
            Optional.empty());
    private static final GatewayStatement END = new GatewayStatement.EndDeclaration("accounts");

    private final GatewayStatementParser parser = mock(GatewayStatementParser.class);
    private final SchemaDeclarerUseCase declarer = mock(SchemaDeclarerUseCase.class);
    private final SchemaListerUseCase lister = mock(SchemaListerUseCase.class);
    private final ClientSessionAccess access = mock(ClientSessionAccess.class);
    private final ProtocolGatewayStatements statements = new ProtocolGatewayStatements(this.parser, this.declarer,
            this.lister);

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void describesTheListWithItsColumnsACommandWithoutAndAnyOtherStatementNot() {
        when(this.parser.mayBeGatewayStatement(any())).thenReturn(true);
        when(this.parser.parse("list")).thenReturn(Optional.of(new GatewayStatement.ListDeclarations()));
        when(this.parser.parse("declare")).thenReturn(Optional.of(DECLARE));
        assertThat(this.statements.describe("list")).contains(ProtocolGatewayStatements.COLUMNS);
        assertThat(this.statements.describe("declare")).contains(List.of());
        assertThat(this.statements.describe("CREATE GATEWAY nonsense")).isEmpty();
        when(this.parser.mayBeGatewayStatement("SELECT 1")).thenReturn(false);
        assertThat(this.statements.describe("SELECT 1")).isEmpty();
    }

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void answersTheListWithOneRowPerDeclaration() {
        when(this.parser.parse("list")).thenReturn(Optional.of(new GatewayStatement.ListDeclarations()));
        when(this.lister.list()).thenReturn(List.of(new SchemaDeclaration(
                new SchemaConfiguration("accounts", SchemaMode.PASS_THROUGH, "rewind-bank"), "teller",
                Instant.parse("2026-12-09T10:00:00Z"))));
        assertThat(this.statements.answer("list", SESSION, this.access)).contains(new GatewayAnswer.Rows(
                ProtocolGatewayStatements.COLUMNS,
                List.of(List.of("accounts", "PASS_THROUGH", "rewind-bank", "teller", "2026-12-09T10:00:00Z")),
                "SHOW"));
    }

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void answersADeclarationAndItsEndWithTheirCommandOrTheirRefusal() {
        when(this.parser.parse("declare")).thenReturn(Optional.of(DECLARE));
        when(this.parser.parse("end")).thenReturn(Optional.of(END));
        when(this.declarer.run(eq(DECLARE), eq(SESSION), any()))
                .thenReturn(new SchemaDeclarerUseCase.Outcome.Declared("accounts"));
        when(this.declarer.run(eq(END), eq(SESSION), any())).thenReturn(
                new SchemaDeclarerUseCase.Outcome.Ended("accounts"),
                new SchemaDeclarerUseCase.Outcome.Refused(new Refusal("3F000", "E-DDC-32: not declared")));
        assertThat(this.statements.answer("declare", SESSION, this.access))
                .contains(new GatewayAnswer.Completed("CREATE GATEWAY SCHEMA"));
        assertThat(this.statements.answer("end", SESSION, this.access))
                .contains(new GatewayAnswer.Completed("DROP GATEWAY SCHEMA"));
        assertThat(this.statements.answer("end", SESSION, this.access))
                .contains(new GatewayAnswer.Refused("3F000", "E-DDC-32: not declared"));
        assertThat(this.statements.answer("SELECT 1", SESSION, this.access)).isEmpty();
    }

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void asksTheClientsOwnSessionThroughThePlugin() {
        when(this.access.facts("accounts")).thenReturn(new ClientSessionFacts("teller", true, Optional.of(false)));
        when(this.access.createSchema("reporting")).thenReturn(Optional.of(new GatewayAnswer.Refused("42501", "no")))
                .thenReturn(Optional.empty());
        final SessionAccess session = ProtocolGatewayStatements.sessionAccess(this.access);
        assertThat(session.facts("accounts")).satisfies(facts -> {
            assertThat(facts.role()).isEqualTo("teller");
            assertThat(facts.inTransaction()).isTrue();
            assertThat(facts.administers()).contains(false);
        });
        assertThat(session.createSchema("reporting")).contains(new Refusal("42501", "no"));
        assertThat(session.createSchema("reporting")).isEmpty();
    }
}
