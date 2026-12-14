package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.gateway.intake.domain.ProviderDiscovery;
import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;

/** The providers on the class path and in jars put beside the gateway, as the instance finds them at startup. */
class ServiceLoaderDatabaseProvidersTest {
    private static final Map<String, ReferenceDatabase> BANK = Map.of("rewind-bank",
            new ReferenceDatabase("rewind-bank", "db", 5432, "bank", "postgresql"));

    @Test
    void findsThePostgresqlProviderOnTheClassPath() {
        assertThat(new ServiceLoaderDatabaseProviders().discover()).singleElement()
                .isInstanceOfSatisfying(ProviderDiscovery.Found.class, found -> {
                    assertThat(found.name()).isEqualTo("postgresql");
                    assertThat(found.source()).contains("PostgresqlDatabaseProvider");
                });
    }

    // [utest -> dsn~pluggable-database-providers~1]
    @Test
    void findsAnInstalledProviderByItsNameAndKeepsIt() {
        final ServiceLoaderDatabaseProviders providers = new ServiceLoaderDatabaseProviders();
        assertThat(providers.provider("postgresql")).hasValueSatisfying(provider ->
                assertThat(provider.name()).isEqualTo("postgresql"));
        assertThat(providers.provider("postgresql").orElseThrow()).isSameAs(providers.provider("postgresql")
                .orElseThrow());
        assertThat(providers.provider("iceberg")).isEmpty();
    }

    @Test
    void findsAProviderInAJarOfItsOwnAndShowsItInReadiness() throws Exception {
        try (InstalledProviders installed = new InstalledProviders()) {
            installed.installTheTestProvider();
            final InstalledProviders.Instance instance = installed.start(BANK);
            assertThat(instance.finder().providers().names()).containsExactly("postgresql", "test");
            assertThat(instance.readiness()).containsEntry("providers", List.of("postgresql", "test"));
        }
    }

    @Test
    void reportsAJarThatFailsToLoadWithItsReason() throws Exception {
        try (InstalledProviders installed = new InstalledProviders()) {
            installed.installABrokenProvider();
            assertThat(catchThrowableOfType(IllegalStateException.class, () -> installed.start(BANK)))
                    .hasMessageStartingWith("E-DDC-47").hasMessageContaining("com.example.MissingDatabaseProvider");
        }
    }

    @Test
    void reportsTheCauseOfAProviderThatCannotBeCreated() throws Exception {
        try (InstalledProviders installed = new InstalledProviders()) {
            installed.installAFailingProvider();
            assertThat(catchThrowableOfType(IllegalStateException.class, () -> installed.start(BANK)))
                    .hasMessageStartingWith("E-DDC-47").hasMessageContaining("because")
                    .hasMessageContaining("the provider's configuration is missing");
        }
    }
}
