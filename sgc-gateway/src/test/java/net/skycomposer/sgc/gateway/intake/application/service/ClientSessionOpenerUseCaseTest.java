package net.skycomposer.sgc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.intake.application.port.ReferenceDatabases;
import net.skycomposer.sgc.gateway.intake.domain.ReferenceDatabase;

class ClientSessionOpenerUseCaseTest {
    private static final ReferenceDatabase BANK = new ReferenceDatabase("rewind-bank", "db", 5432, "bank", "postgresql");
    private static final ReferenceDatabase DEFAULT = new ReferenceDatabase("reference", "db", 5432, "postgres", "postgresql");

    private static ReferenceDatabases of(final ReferenceDatabase... references) {
        final Map<String, ReferenceDatabase> byName = new java.util.TreeMap<>();
        for (final ReferenceDatabase reference : references) {
            byName.put(reference.name(), reference);
        }
        return new ReferenceDatabases() {
            @Override
            public Optional<ReferenceDatabase> find(final String name) {
                return Optional.ofNullable(byName.get(name));
            }

            @Override
            public List<ReferenceDatabase> all() {
                return List.copyOf(byName.values());
            }
        };
    }

    @Test
    void aLoginsDatabaseNamesItsReferenceOtherwiseTheDefaultOneServesIt() {
        final ClientSessionOpenerUseCase opener = new ClientSessionOpenerUseCase(of(BANK, DEFAULT), "reference");

        assertThat(opener.open("rewind-bank")).isEqualTo(BANK);
        assertThat(opener.open("analytics")).isEqualTo(DEFAULT);
        assertThat(opener.references()).containsExactly(DEFAULT, BANK);
    }

    @Test
    void aLoginIsRefusedWhenNeitherItsReferenceNorTheDefaultOneIsConfigured() {
        final ClientSessionOpenerUseCase opener = new ClientSessionOpenerUseCase(of(BANK), "reference");

        assertThatIllegalArgumentException().isThrownBy(() -> opener.open("analytics"))
                .withMessageStartingWith("E-SGC-23: No reference database serves the database 'analytics'")
                .withMessageContaining("sgc.gateway.references.reference.url");
    }
}
