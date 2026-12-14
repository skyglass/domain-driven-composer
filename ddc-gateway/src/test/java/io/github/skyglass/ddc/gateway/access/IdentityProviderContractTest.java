package io.github.skyglass.ddc.gateway.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.identity.spi.IdentityProvider;
import io.github.skyglass.ddc.identity.spi.IssuedToken;
import io.github.skyglass.ddc.identity.spi.RefreshToken;
import io.github.skyglass.ddc.identity.spi.RefreshedToken;
import io.github.skyglass.ddc.identity.spi.TokenKind;
import io.github.skyglass.ddc.identity.spi.TokenRefusedException;
import io.github.skyglass.ddc.identity.spi.ValidatedToken;

/**
 * The interactions of the gateway with its identity provider, which the stand-in of the scenarios and the real Keycloak
 * answer alike: a client's token for its secret, the check of that token, and the refusals.
 */
public abstract class IdentityProviderContractTest {
    /** The client that logs in with its client secret in the scenarios. */
    protected static final String CLIENT = "payments_feed";

    /**
     * @param later how far the provider's clock is ahead of the realm's
     * @return the provider under test
     */
    protected abstract IdentityProvider provider(Duration later);

    /** @return the client's secret */
    protected abstract String secret();

    /** @return the time now, as the realm sees it */
    protected abstract Instant now();

    /** @return a new refresh token of a person who may log in, with the database scope */
    protected abstract String refreshToken();

    // [utest -> dsn~identity-provider-classifies-a-token~1]
    @Test
    void exchangesARefreshTokenForAnAccessTokenThatTheCheckAccepts() throws TokenRefusedException {
        final String refreshToken = refreshToken();
        assertThat(provider(Duration.ZERO).kind(refreshToken)).isEqualTo(TokenKind.REFRESH_TOKEN);
        final RefreshedToken refreshed = provider(Duration.ZERO).refresh(RefreshToken.of(refreshToken));
        final ValidatedToken validated = provider(Duration.ZERO).validate(refreshed.issued().token().value());
        assertThat(validated.subject()).isEqualTo(refreshed.issued().subject()).isNotBlank();
        assertThat(provider(Duration.ZERO).kind(refreshed.issued().token().value())).isEqualTo(TokenKind.ACCESS_TOKEN);
        assertThat(refreshed.toString()).doesNotContain(refreshToken).doesNotContain(refreshed.refreshToken().value());
    }

    @Test
    void refusesARefreshTokenItDoesNotKnow() {
        assertThatThrownBy(() -> provider(Duration.ZERO).refresh(RefreshToken.of("not-a-refresh-token")))
                .isInstanceOf(TokenRefusedException.class);
    }

    // [utest -> dsn~pluggable-openid-provider~1]
    @Test
    void issuesAClientsTokenForItsSecretThatTheCheckAccepts() throws TokenRefusedException {
        final IssuedToken issued = provider(Duration.ZERO).tokenFor(CLIENT, secret());
        final ValidatedToken validated = provider(Duration.ZERO).validate(issued.token().value());
        assertThat(validated.subject()).isEqualTo(issued.subject()).isNotBlank();
        assertThat(validated.expiry()).isEqualTo(issued.expiry()).isAfter(now());
        assertThat(issued.toString()).doesNotContain(issued.token().value());
    }

    @Test
    void refusesAWrongSecret() {
        assertThatThrownBy(() -> provider(Duration.ZERO).tokenFor(CLIENT, "not-" + secret()))
                .isInstanceOf(TokenRefusedException.class);
    }

    @Test
    void refusesAPasswordThatIsNoToken() {
        assertThatThrownBy(() -> provider(Duration.ZERO).validate("not-a-token"))
                .isInstanceOf(TokenRefusedException.class);
    }

    @Test
    void refusesATokenAfterItsExpiry() throws TokenRefusedException {
        final IssuedToken issued = provider(Duration.ZERO).tokenFor(CLIENT, secret());
        assertThatThrownBy(() -> provider(Duration.ofHours(1)).validate(issued.token().value()))
                .isInstanceOf(TokenRefusedException.class);
    }
}
