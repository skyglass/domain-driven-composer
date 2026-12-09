package io.github.skyglass.ddc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.RelationName;
import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.database.spi.StatementKind;
import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.domain.ClientSession;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaMode;

class StatementForwarderUseCaseTest {
    private final Map<String, SchemaConfiguration> stored = new HashMap<>(Map.of(
            "accounts", new SchemaConfiguration("accounts", SchemaMode.PASS_THROUGH, "rewind-bank"),
            "transfers", new SchemaConfiguration("transfers", SchemaMode.BUFFERED, "rewind-bank")));
    private final List<String> counted = new ArrayList<>();

    private final SchemaConfigurations configurations = new SchemaConfigurations() {
        @Override
        public Map<String, SchemaConfiguration> find(final Set<String> schemas) {
            final Map<String, SchemaConfiguration> found = new HashMap<>(StatementForwarderUseCaseTest.this.stored);
            found.keySet().retainAll(schemas);
            return found;
        }

        @Override
        public void save(final SchemaConfiguration configuration, final String changedBy) {
            StatementForwarderUseCaseTest.this.stored.put(configuration.schema(), configuration);
        }
    };

    private StatementForwarderUseCase forwarder(final String schema) {
        return new StatementForwarderUseCase(
                sql -> new StatementAnalysis(StatementKind.WRITE, Set.of(RelationName.of(schema, "row"))),
                this.configurations, (route, schemas) -> schemas.forEach(name -> this.counted.add(route + " " + name)),
                "reference");
    }

    @Test
    void aStatementOnAPassThroughSchemaOrOneWithoutConfigurationPassesOnTheSessionsReference() {
        assertThat(forwarder("accounts").admit("any", new ClientSession("rewind-bank", "public"))).isEmpty();
        assertThat(forwarder("reporting").admit("any", new ClientSession("rewind-bank", "public"))).isEmpty();
        assertThat(this.counted).containsExactly("PASS_THROUGH accounts", "PASS_THROUGH reporting");
    }

    @Test
    void aWriteToABufferedSchemaIsRefusedAndCountedUnderItsRoute() {
        assertThat(forwarder("transfers").admit("any", new ClientSession("rewind-bank", "public")))
                .hasValueSatisfying(refusal -> assertThat(refusal).startsWith("E-GW-20:"));
        assertThat(this.counted).containsExactly("BUFFER transfers");
    }

    @Test
    void aStatementOnAnotherReferenceThanTheSessionsIsRefused() {
        assertThat(forwarder("accounts").admit("any", new ClientSession("reference", "public")))
                .hasValueSatisfying(refusal -> assertThat(refusal).startsWith("E-GW-28:")
                        .contains("connected to 'reference'"));
    }
}
