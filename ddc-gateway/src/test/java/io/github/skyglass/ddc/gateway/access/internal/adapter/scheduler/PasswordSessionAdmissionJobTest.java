package io.github.skyglass.ddc.gateway.access.internal.adapter.scheduler;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import io.github.skyglass.ddc.gateway.InstanceJobRegistrar;
import io.github.skyglass.ddc.gateway.access.application.service.ClientAuthorizerUseCase;
import io.github.skyglass.ddc.identity.spi.IdentityProviderUnavailableException;

class PasswordSessionAdmissionJobTest {
    // [utest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void registersTheSweepOnEachInstanceAndKeepsSessionsOpenWhenTheIdentityProviderIsDown() throws Exception {
        final InstanceJobRegistrar registrar = mock(InstanceJobRegistrar.class);
        final ClientAuthorizerUseCase authorizer = mock(ClientAuthorizerUseCase.class);
        when(authorizer.endRefusedPasswordSessions()).thenThrow(new IdentityProviderUnavailableException("down", null));
        new PasswordSessionAdmissionJob().passwordSessionAdmission(registrar, authorizer, Duration.ofMinutes(5));
        final ArgumentCaptor<Runnable> job = ArgumentCaptor.forClass(Runnable.class);
        verify(registrar).register(eq(PasswordSessionAdmissionJob.NAME), eq(Duration.ofMinutes(5)),
                eq(Duration.ofMinutes(15)), job.capture());
        assertThatCode(job.getValue()::run).doesNotThrowAnyException();
        verify(authorizer).endRefusedPasswordSessions();
    }
}
