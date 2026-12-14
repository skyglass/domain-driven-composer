package io.github.skyglass.ddc.gateway.access.internal.adapter.scheduler;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.InstanceJobRegistrar;
import io.github.skyglass.ddc.gateway.access.application.service.ClientAuthorizerUseCase;
import io.github.skyglass.ddc.identity.spi.IdentityProviderUnavailableException;

/**
 * Checks the accounts of this instance's open password sessions every admission interval, on every instance, because
 * each instance holds only its own sessions (ADR-145, maintainer, 2026-12-14).
 */
@Configuration(proxyBeanMethods = false)
class PasswordSessionAdmissionJob {
    /** The job's name in the registry of background jobs. */
    static final String NAME = "password-session-admission";
    private static final Logger LOG = System.getLogger(PasswordSessionAdmissionJob.class.getName());

    @Bean(destroyMethod = "close")
    AutoCloseable passwordSessionAdmission(final InstanceJobRegistrar registrar,
            final ClientAuthorizerUseCase authorizer,
            @Value("${ddc.gateway.protocol.admission-interval:PT5M}") final Duration interval) {
        return registrar.register(NAME, interval, interval.multipliedBy(3), () -> run(authorizer));
    }

    /**
     * @param authorizer the admission of password logins
     */
    // [impl -> dsn~postgresql-authorizes-keycloak-admits~1]
    static void run(final ClientAuthorizerUseCase authorizer) {
        try {
            authorizer.endRefusedPasswordSessions();
        } catch (final IdentityProviderUnavailableException exception) {
            LOG.log(Level.WARNING, ErrorMessage.warning("W-DDC-77")
                    .message("The gateway cannot check the accounts of its open password sessions now: {{reason|uq}}",
                            exception.getMessage())
                    .mitigation("Check that the identity provider is reachable; the sessions stay open until the next "
                            + "check succeeds.")
                    .toString());
        }
    }
}
