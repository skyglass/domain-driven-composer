package io.github.skyglass.ddc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.gateway.intake.application.port.SessionAccess;
import io.github.skyglass.ddc.gateway.intake.domain.ClientSession;
import io.github.skyglass.ddc.gateway.intake.domain.GatewayStatement;
import io.github.skyglass.ddc.gateway.intake.domain.Refusal;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaMode;
import io.github.skyglass.ddc.gateway.intake.domain.SessionFacts;

/** The coordination of {@link SchemaDeclarerUseCase}; its rules are the domain service's scenarios. */
class SchemaDeclarerUseCaseTest {
    private static final ClientSession SESSION = new ClientSession("rewind-bank", "public");

    private final InMemorySchemaConfigurations configurations = new InMemorySchemaConfigurations();
    private final List<String> created = new ArrayList<>();
    private Optional<Boolean> administers = Optional.of(true);
    private Optional<Refusal> createRefusal = Optional.empty();

    private final SessionAccess access = new SessionAccess() {
        @Override
        public SessionFacts facts(final String schema) {
            return new SessionFacts("teller", false, SchemaDeclarerUseCaseTest.this.administers);
        }

        @Override
        public Optional<Refusal> createSchema(final String schema) {
            SchemaDeclarerUseCaseTest.this.created.add(schema);
            return SchemaDeclarerUseCaseTest.this.createRefusal;
        }
    };

    private final SchemaDeclarerUseCase declarer = new SchemaDeclarerUseCase(this.configurations, "postgresql");

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void declaresAndEndsWithTheirAuditByTheSessionsRole() {
        assertThat(this.declarer.run(declare("accounts"), SESSION, this.access))
                .isEqualTo(new SchemaDeclarerUseCase.Outcome.Declared("accounts"));
        assertThat(this.declarer.run(new GatewayStatement.EndDeclaration("accounts"), SESSION, this.access))
                .isEqualTo(new SchemaDeclarerUseCase.Outcome.Ended("accounts"));
        assertThat(this.configurations.audit).containsExactly("teller declared accounts", "teller ended accounts");
        assertThat(this.created).isEmpty();
    }

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void createsAMissingSchemaFirstAndWritesNothingWhenTheDatabaseRefuses() {
        this.administers = Optional.empty();
        assertThat(this.declarer.run(declare("reporting"), SESSION, this.access))
                .isEqualTo(new SchemaDeclarerUseCase.Outcome.Declared("reporting"));
        this.createRefusal = Optional.of(new Refusal("42501", "permission denied for database"));
        assertThat(this.declarer.run(declare("forbidden"), SESSION, this.access))
                .isEqualTo(new SchemaDeclarerUseCase.Outcome.Refused(this.createRefusal.get()));
        assertThat(this.created).containsExactly("reporting", "forbidden");
        assertThat(this.configurations.all()).extracting(declaration -> declaration.configuration().schema())
                .containsExactly("reporting");
    }

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void refusesWithTheDomainServicesRefusal() {
        this.administers = Optional.of(false);
        assertThat(this.declarer.run(declare("accounts"), SESSION, this.access))
                .isInstanceOfSatisfying(SchemaDeclarerUseCase.Outcome.Refused.class,
                        refused -> assertThat(refused.refusal().sqlState()).isEqualTo("42501"));
        assertThat(this.configurations.audit).isEmpty();
    }

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void refusesWhatAnotherInstanceDeclaredOrEndedMeanwhile() {
        final InMemorySchemaConfigurations racing = new InMemorySchemaConfigurations() {
            @Override
            public boolean declare(final SchemaConfiguration configuration, final String declaredBy) {
                return false;
            }

            @Override
            public boolean end(final String schema, final String endedBy) {
                return false;
            }
        };
        racing.save(new SchemaConfiguration("ledger", SchemaMode.PASS_THROUGH, "rewind-bank"), "dba");
        final SchemaDeclarerUseCase raced = new SchemaDeclarerUseCase(racing, "postgresql");
        assertThat(raced.run(declare("accounts"), SESSION, this.access)).isInstanceOfSatisfying(
                SchemaDeclarerUseCase.Outcome.Refused.class, refused -> assertThat(refused.refusal().message())
                        .startsWith("E-DDC-31:"));
        assertThat(raced.run(new GatewayStatement.EndDeclaration("ledger"), SESSION, this.access))
                .isInstanceOfSatisfying(SchemaDeclarerUseCase.Outcome.Refused.class,
                        refused -> assertThat(refused.refusal().message()).startsWith("E-DDC-32:"));
    }

    @Test
    void leavesTheListToTheSchemaLister() {
        final GatewayStatement list = new GatewayStatement.ListDeclarations();
        assertThatThrownBy(() -> this.declarer.run(list, SESSION, this.access))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new SchemaListerUseCase(this.configurations).list()).isEmpty();
    }

    private static GatewayStatement declare(final String schema) {
        return new GatewayStatement.Declare(schema, Optional.empty(), Optional.empty());
    }
}
