package net.skycomposer.sgc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.intake.application.port.SessionAccess;
import net.skycomposer.sgc.gateway.intake.domain.ClientSession;
import net.skycomposer.sgc.gateway.intake.domain.GatewayStatement;
import net.skycomposer.sgc.gateway.intake.domain.ListedSchema;
import net.skycomposer.sgc.gateway.intake.domain.SchemaConfiguration;
import net.skycomposer.sgc.gateway.intake.domain.SchemaListing;
import net.skycomposer.sgc.gateway.intake.domain.SchemaMode;
import net.skycomposer.sgc.gateway.intake.domain.SessionFacts;

/**
 * The coordination of {@link SchemaDeclarerUseCase} and {@link SchemaListerUseCase}; their rules are the domain
 * service's scenarios.
 */
class SchemaDeclarerUseCaseTest {
    private static final ClientSession SESSION = new ClientSession("rewind-bank", "public");

    private final InMemorySchemaConfigurations configurations = new InMemorySchemaConfigurations();
    private final List<Set<String>> asked = new ArrayList<>();
    private final SessionAccess access = schemas -> {
        this.asked.add(schemas);
        return new SessionFacts("teller", false, Set.of("accounts"));
    };

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void refusesARemovedDeclarationAndChangesNothing() {
        assertThat(new SchemaDeclarerUseCase().run(new GatewayStatement.Removed("DROP GATEWAY SCHEMA")))
                .satisfies(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("0A000");
                    assertThat(refusal.message()).startsWith("E-SGC-118: 'DROP GATEWAY SCHEMA' was removed");
                });
        assertThat(this.configurations.all()).isEmpty();
    }

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void asksTheClientsSessionOnlyAboutTheCandidatesOfItsReference() {
        this.configurations.declare(new SchemaConfiguration("accounts", SchemaMode.BUFFERED, "rewind-bank"), "teller");
        this.configurations.declare(new SchemaConfiguration("ledger", SchemaMode.REPLICABLE, "rewind-bank"), "dba");
        this.configurations.declare(new SchemaConfiguration("warehouse", SchemaMode.REPLICABLE, "reference"), "dba");
        assertThat(new SchemaListerUseCase(this.configurations).list(SESSION, this.access))
                .isEqualTo(new SchemaListing.Listed(List.of(new ListedSchema(
                        new SchemaConfiguration("accounts", SchemaMode.BUFFERED, "rewind-bank"),
                        java.util.Optional.of("teller"), Instant.EPOCH))));
        assertThat(this.asked).containsExactly(Set.of("accounts", "ledger"));
    }
}
