package net.skycomposer.sgc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.RelationName;
import net.skycomposer.sgc.database.spi.SessionSearchPath;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementKind;
import net.skycomposer.sgc.database.spi.StatementTooComplexException;
import net.skycomposer.sgc.gateway.IntakeChecks;
import net.skycomposer.sgc.gateway.intake.domain.ClientSession;
import net.skycomposer.sgc.gateway.intake.domain.SchemaConfiguration;
import net.skycomposer.sgc.gateway.intake.domain.SchemaMode;

class StatementForwarderUseCaseTest {
    private final InMemorySchemaConfigurations configurations = new InMemorySchemaConfigurations(
            new SchemaConfiguration("accounts", SchemaMode.PASS_THROUGH, "rewind-bank"),
            new SchemaConfiguration("transfers", SchemaMode.BUFFERED, "rewind-bank"));
    private static final SessionSearchPath PUBLIC = SessionSearchPath.of("public");
    private final List<String> counted = new ArrayList<>();
    private final List<String> checked = new ArrayList<>();
    private Optional<GatewayAnswer.Refused> checkRefusal = Optional.empty();

    private final IntakeChecks checks = new IntakeChecks() {
        @Override
        public Optional<GatewayAnswer.Refused> refusal(final String reference, final StatementAnalysis analysis,
                final SessionSearchPath searchPath) {
            StatementForwarderUseCaseTest.this.checked.add("checked on " + reference);
            return StatementForwarderUseCaseTest.this.checkRefusal;
        }

        @Override
        public GatewayAnswer.Refused tooComplex(final StatementTooComplexException tooComplex) {
            return new GatewayAnswer.Refused("54001", "E-SGC-89: deeper than " + tooComplex.limit());
        }

        @Override
        public void structuresChanged(final String reference, final Set<String> schemas) {
            StatementForwarderUseCaseTest.this.checked.add("forgot " + schemas + " on " + reference);
        }
    };

    private StatementForwarderUseCase forwarder(final String schema) {
        return forwarder(StatementKind.WRITE, schema);
    }

    private StatementForwarderUseCase forwarder(final StatementKind kind, final String schema) {
        return new StatementForwarderUseCase(
                sql -> new StatementAnalysis(kind, Set.of(RelationName.of(schema, "row"))),
                this.configurations, (route, schemas) -> schemas.forEach(name -> this.counted.add(route + " " + name)),
                this.checks, "reference");
    }

    @Test
    void aStatementOnAPassThroughSchemaOrOneWithoutConfigurationPassesOnTheSessionsReference() {
        assertThat(forwarder("accounts").admit("any", new ClientSession("rewind-bank", "public"), PUBLIC)).isEmpty();
        assertThat(forwarder("reporting").admit("any", new ClientSession("rewind-bank", "public"), PUBLIC)).isEmpty();
        assertThat(this.counted).containsExactly("PASS_THROUGH accounts", "PASS_THROUGH reporting");
    }

    @Test
    void aWriteToABufferedSchemaIsRefusedAndCountedUnderItsRoute() {
        assertThat(forwarder("transfers").admit("any", new ClientSession("rewind-bank", "public"), PUBLIC))
                .hasValueSatisfying(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("0A000");
                    assertThat(refusal.message()).startsWith("E-SGC-20:");
                });
        assertThat(this.counted).containsExactly("BUFFER transfers");
        assertThat(this.checked).containsExactly("checked on rewind-bank");
    }

    @Test
    void aBufferedWriteThatTheIntakeChecksRefuseGetsTheirAnswer() {
        this.checkRefusal = Optional.of(new GatewayAnswer.Refused("42703", "E-SGC-86: no column"));
        assertThat(forwarder("transfers").admit("any", new ClientSession("rewind-bank", "public"), PUBLIC))
                .contains(new GatewayAnswer.Refused("42703", "E-SGC-86: no column"));
    }

    @Test
    void aWriteOfAPassThroughSchemaIsNotChecked() {
        this.checkRefusal = Optional.of(new GatewayAnswer.Refused("42703", "E-SGC-86: no column"));
        assertThat(forwarder("accounts").admit("any", new ClientSession("rewind-bank", "public"), PUBLIC)).isEmpty();
        assertThat(this.checked).isEmpty();
    }

    // [utest -> dsn~statement-nesting-limit-before-parsing~1]
    @Test
    void aStatementNestedTooDeeplyIsRefusedBeforeItIsRouted() {
        final StatementForwarderUseCase forwarder = new StatementForwarderUseCase(sql -> {
            throw new StatementTooComplexException(201, 200);
        }, this.configurations, (route, schemas) -> this.counted.add(route.name()), this.checks, "reference");
        assertThat(forwarder.admit("any", new ClientSession("rewind-bank", "public"), PUBLIC))
                .contains(new GatewayAnswer.Refused("54001", "E-SGC-89: deeper than 200"));
        assertThat(this.counted).isEmpty();
    }

    @Test
    void aStructureChangeForgetsTheCachedStructuresOfItsSchemas() {
        assertThat(forwarder(StatementKind.DDL, "accounts").admit("any", new ClientSession("rewind-bank", "public"),
                PUBLIC)).isEmpty();
        assertThat(this.checked).containsExactly("forgot [accounts] on rewind-bank");
    }

    @Test
    void aStatementOnAnotherReferenceThanTheSessionsIsRefused() {
        assertThat(forwarder("accounts").admit("any", new ClientSession("reference", "public"), PUBLIC))
                .hasValueSatisfying(refusal -> assertThat(refusal.message()).startsWith("E-SGC-28:")
                        .contains("connected to 'reference'"));
    }
}
