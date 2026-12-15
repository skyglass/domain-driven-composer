package net.skycomposer.sgc.gateway.access.internal.adapter.identity;


import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ServiceLoader;

import javax.net.ssl.SSLContext;

import org.junit.jupiter.api.Tag;

import net.skycomposer.sgc.gateway.access.IdentityProviderContractTest;
import net.skycomposer.sgc.identity.spi.IdentityProvider;
import net.skycomposer.sgc.identity.spi.IdentityProviderPlugin;
import net.skycomposer.sgc.identity.spi.IdentityProviderSettings;
import net.skycomposer.sgc.testsupport.KeycloakFixture;
import net.skycomposer.sgc.identity.spi.TokenRefusedException;
import net.skycomposer.sgc.identity.spi.RefreshedToken;
import net.skycomposer.sgc.identity.spi.RefreshToken;
import org.junit.jupiter.api.Test;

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
                    SSLContext.getDefault(), "sgc-database", Clock.offset(Clock.systemUTC(), later)));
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

    @Override
    protected String refreshToken() {
        return this.keycloak.refreshToken("ben", KeycloakFixture.password("ben"));
    }

    // [itest -> dsn~identity-provider-classifies-a-token~1]
    @Test
    void returnsTheNewestRefreshTokenWhenTheRealmRotatesThem() throws TokenRefusedException {
        this.keycloak.rotateRefreshTokens(true);
        try {
            final String first = refreshToken();
            final RefreshedToken refreshed = provider(Duration.ZERO).refresh(RefreshToken.of(first));
            assertThat(refreshed.refreshToken().value()).isNotEqualTo(first);
            final RefreshedToken next = provider(Duration.ZERO).refresh(refreshed.refreshToken());
            assertThat(next.issued().subject()).isEqualTo(refreshed.issued().subject());
            assertThat(next.refreshToken().value()).isNotEqualTo(refreshed.refreshToken().value()).isNotEqualTo(first);
        } finally {
            this.keycloak.rotateRefreshTokens(false);
        }
    }
}
