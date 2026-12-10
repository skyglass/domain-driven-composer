package io.github.skyglass.ddc.gateway.access.internal.adapter.identity;

import java.net.URI;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ServiceLoader;

import javax.net.ssl.SSLContext;

import org.junit.jupiter.api.Tag;

import io.github.skyglass.ddc.gateway.access.IdentityProviderContractTest;
import io.github.skyglass.ddc.identity.spi.IdentityProvider;
import io.github.skyglass.ddc.identity.spi.IdentityProviderPlugin;
import io.github.skyglass.ddc.identity.spi.IdentityProviderSettings;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;

/**
 * The real Keycloak of the test realm answers as the identity provider contract asks, through the plugin the gateway
 * loads: the token endpoint with the gateway's DPoP proof, and the realm's keys.
 */
@Tag("Slow")
@Tag("Keycloak")
class KeycloakIdentityProviderContractIT extends IdentityProviderContractTest {
    private final KeycloakFixture keycloak = KeycloakFixture.shared();

    @Override
    protected IdentityProvider provider(final Duration later) {
        final IdentityProviderPlugin plugin = ServiceLoader.load(IdentityProviderPlugin.class).stream()
                .map(ServiceLoader.Provider::get).filter(candidate -> "keycloak".equals(candidate.name()))
                .findFirst().orElseThrow();
        try {
            return plugin.open(new IdentityProviderSettings(KeycloakFixture.issuer(), URI.create(this.keycloak.realm()),
                    SSLContext.getDefault(), "ddc-database", Clock.offset(Clock.systemUTC(), later)));
        } catch (final NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Override
    protected String secret() {
        return KeycloakFixture.clientSecret(CLIENT);
    }

    @Override
    protected Instant now() {
        return Instant.now();
    }
}
