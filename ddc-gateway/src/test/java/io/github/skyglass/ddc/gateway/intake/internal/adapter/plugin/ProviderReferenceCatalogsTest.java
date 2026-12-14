package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.StructureCatalog;
import io.github.skyglass.ddc.gateway.ReferenceCatalogs.CatalogSession;
import io.github.skyglass.ddc.gateway.Secret;
import io.github.skyglass.ddc.gateway.intake.application.port.DatabaseProviderLoader;
import io.github.skyglass.ddc.gateway.intake.application.port.ProviderEndpoints;
import io.github.skyglass.ddc.gateway.intake.application.port.ReferenceDatabases;
import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;

class ProviderReferenceCatalogsTest {
    private final ReferenceDatabase rewindBank = new ReferenceDatabase("rewind-bank", "db", 5432, "bank", "postgresql");
    private final ReferenceDatabase archive = new ReferenceDatabase("archive", "db", 5432, "archive", "postgresql");
    private final ReferenceDatabases databases = mock(ReferenceDatabases.class);
    private final ProviderEndpoints endpoints = mock(ProviderEndpoints.class);
    private final DatabaseProviderLoader providers = mock(DatabaseProviderLoader.class);
    private final DatabaseProvider provider = mock(DatabaseProvider.class);
    private final StructureCatalog catalog = mock(StructureCatalog.class);
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("ddc.gateway.references.rewind-bank.catalog-user", "ddc_catalog")
            .withProperty("ddc.gateway.references.rewind-bank.catalog-password", "env:DDC_CATALOG_PASSWORD");
    private final ProviderReferenceCatalogs catalogs = new ProviderReferenceCatalogs(this.databases, this.endpoints,
            this.providers, reference -> Secret.of("catalog-secret"), this.environment);

    @Test
    void opensASessionWithTheCatalogLoginOfAReference() throws ProviderException {
        final ProviderEndpoint endpoint = mock(ProviderEndpoint.class);
        final ProviderSession session = mock(ProviderSession.class);
        when(this.databases.find("rewind-bank")).thenReturn(Optional.of(this.rewindBank));
        when(this.providers.provider("postgresql")).thenReturn(Optional.of(this.provider));
        when(this.provider.structureCatalog()).thenReturn(Optional.of(this.catalog));
        when(this.endpoints.endpoint(this.rewindBank)).thenReturn(endpoint);
        final ArgumentCaptor<LoginCredentials> login = ArgumentCaptor.forClass(LoginCredentials.class);
        when(this.provider.open(eq(endpoint), login.capture())).thenReturn(session);
        assertThat(this.catalogs.open("rewind-bank")).contains(new CatalogSession(this.catalog, session));
        assertThat(login.getValue()).isInstanceOfSatisfying(LoginCredentials.Password.class,
                password -> assertThat(password.user()).isEqualTo("ddc_catalog"));
    }

    @Test
    void aReferenceWithoutACatalogLoginOrACatalogReaderOpensNothing() throws ProviderException {
        when(this.databases.find(any())).thenReturn(Optional.of(this.archive));
        assertThat(this.catalogs.open("archive")).isEmpty();
        when(this.databases.find("rewind-bank")).thenReturn(Optional.of(this.rewindBank));
        when(this.providers.provider("postgresql")).thenReturn(Optional.of(this.provider));
        when(this.provider.structureCatalog()).thenReturn(Optional.empty());
        assertThat(this.catalogs.open("rewind-bank")).isEmpty();
        when(this.databases.find("unknown")).thenReturn(Optional.empty());
        assertThat(this.catalogs.open("unknown")).isEmpty();
    }

    @Test
    void listsOnlyTheReferencesWithACatalogLogin() {
        when(this.databases.all()).thenReturn(List.of(this.rewindBank, this.archive));
        assertThat(this.catalogs.references()).containsExactly("rewind-bank");
    }
}
