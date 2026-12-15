package net.skycomposer.sgc.gateway.intake.internal.adapter.plugin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;

import net.skycomposer.sgc.database.spi.DatabaseProvider;
import net.skycomposer.sgc.database.spi.LogApplier;
import net.skycomposer.sgc.database.spi.LoginCredentials;
import net.skycomposer.sgc.database.spi.ProviderEndpoint;
import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.gateway.Secret;
import net.skycomposer.sgc.gateway.intake.application.port.DatabaseProviderLoader;
import net.skycomposer.sgc.gateway.intake.application.port.ProviderEndpoints;
import net.skycomposer.sgc.gateway.intake.application.port.ReferenceDatabases;
import net.skycomposer.sgc.gateway.intake.domain.ReferenceDatabase;

class ProviderReferenceLogAppliersTest {
    private final ReferenceDatabase rewindBank = new ReferenceDatabase("rewind-bank", "db", 5432, "bank", "postgresql");
    private final ReferenceDatabases databases = mock(ReferenceDatabases.class);
    private final ProviderEndpoints endpoints = mock(ProviderEndpoints.class);
    private final DatabaseProviderLoader providers = mock(DatabaseProviderLoader.class);
    private final DatabaseProvider provider = mock(DatabaseProvider.class);
    private final LogApplier applier = mock(LogApplier.class);
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("sgc.gateway.references.rewind-bank.apply-user", "sgc_apply")
            .withProperty("sgc.gateway.references.rewind-bank.apply-password", "env:SGC_APPLY_PASSWORD");
    private final ProviderReferenceLogAppliers appliers = new ProviderReferenceLogAppliers(this.databases,
            this.endpoints, this.providers, reference -> Secret.of("apply-secret"), this.environment);

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void opensAnApplySessionWithTheApplyLoginOnTheApplySchema() throws ProviderException {
        final ProviderEndpoint endpoint = mock(ProviderEndpoint.class);
        final LogApplier.ApplySession session = mock(LogApplier.ApplySession.class);
        when(this.databases.find("rewind-bank")).thenReturn(Optional.of(this.rewindBank));
        when(this.providers.provider("postgresql")).thenReturn(Optional.of(this.provider));
        when(this.provider.logApplier()).thenReturn(Optional.of(this.applier));
        when(this.endpoints.endpoint(this.rewindBank)).thenReturn(endpoint);
        final ArgumentCaptor<LoginCredentials> login = ArgumentCaptor.forClass(LoginCredentials.class);
        when(this.applier.open(eq(endpoint), login.capture(), eq("sgc_apply"))).thenReturn(session);

        assertThat(this.appliers.open("rewind-bank")).contains(session);
        assertThat(login.getValue().user()).isEqualTo("sgc_apply");
    }

    @Test
    void aReferenceWithoutAnApplyLoginOrALogApplierOpensNothing() throws ProviderException {
        when(this.databases.find(any())).thenReturn(Optional.of(this.rewindBank));
        assertThat(this.appliers.open("archive")).isEmpty();
        when(this.providers.provider("postgresql")).thenReturn(Optional.of(this.provider));
        when(this.provider.logApplier()).thenReturn(Optional.empty());
        assertThat(this.appliers.open("rewind-bank")).isEmpty();
    }
}
