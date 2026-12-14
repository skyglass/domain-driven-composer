package io.github.skyglass.ddc.gateway.access.internal.adapter.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.lang.reflect.Method;
import java.util.List;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import io.github.skyglass.ddc.database.spi.PasswordAdmission;
import io.github.skyglass.ddc.gateway.access.domain.ClientAdmission;
import io.github.skyglass.ddc.identity.spi.IdentityProviderUnavailableException;
import io.github.skyglass.ddc.gateway.SecretStore;
import io.github.skyglass.ddc.identity.spi.IdentityProvider;
import io.github.skyglass.ddc.identity.spi.IdentityProviderPlugin;
import io.github.skyglass.ddc.identity.spi.IdentityProviderSettings;
import io.github.skyglass.ddc.identity.spi.IssuedToken;
import io.github.skyglass.ddc.identity.spi.RefreshToken;
import io.github.skyglass.ddc.identity.spi.RefreshedToken;
import io.github.skyglass.ddc.identity.spi.TokenKind;
import io.github.skyglass.ddc.identity.spi.TokenRefusedException;
import io.github.skyglass.ddc.identity.spi.ValidatedToken;
import io.github.skyglass.ddc.identity.spi.AccessToken;

class IdentityProviderConfigurationTest {
    private static final Instant EXPIRY = Instant.parse("2026-12-10T12:05:00Z");
    private static final IdentityProviderSettings SETTINGS = new IdentityProviderSettings("https://realm", URI.create(
            "https://realm"), null, "ddc-database", Clock.systemUTC());

    private final IdentityProvider plugged = mock(IdentityProvider.class);
    private final IdentityProviderPlugin plugin = new IdentityProviderPlugin() {
        @Override
        public String name() {
            return "keycloak";
        }

        @Override
        public IdentityProvider open(final IdentityProviderSettings settings) {
            return IdentityProviderConfigurationTest.this.plugged;
        }
    };

    // [utest -> dsn~pluggable-openid-provider~1]
    @Test
    void usesThePluginTheSettingNamesForTheRealmOfTheIssuer() throws TokenRefusedException {
        final var provider = IdentityProviderConfiguration.open("keycloak", "https://realm", List.of(this.plugin),
                () -> SETTINGS);
        when(this.plugged.validate("token")).thenReturn(new ValidatedToken("subject", EXPIRY));
        when(this.plugged.tokenFor("payments_feed", "secret"))
                .thenReturn(new IssuedToken(AccessToken.of("token"), "subject", EXPIRY));
        assertThat(provider.validate("token").subject()).isEqualTo("subject");
        assertThat(provider.tokenFor("payments_feed", "secret").subject()).isEqualTo("subject");
        assertThat(provider.health().getStatus()).isEqualTo(Status.UP);
        assertThat(provider.health().getDetails()).containsEntry("available", true);
    }

    // [utest -> dsn~identity-provider-classifies-a-token~1]
    @Test
    void passesTheTokenKindAndTheRefreshGrantOnToThePlugin() throws TokenRefusedException {
        final var provider = IdentityProviderConfiguration.open("keycloak", "https://realm", List.of(this.plugin),
                () -> SETTINGS);
        final RefreshToken refreshToken = RefreshToken.of("refresh");
        final RefreshedToken refreshed = new RefreshedToken(new IssuedToken(AccessToken.of("token"), "aria", EXPIRY),
                refreshToken);
        when(this.plugged.kind("refresh")).thenReturn(TokenKind.REFRESH_TOKEN);
        when(this.plugged.refresh(refreshToken)).thenReturn(refreshed);
        assertThat(provider.kind("refresh")).isEqualTo(TokenKind.REFRESH_TOKEN);
        assertThat(provider.refresh(refreshToken)).isSameAs(refreshed);
        final var unconfigured = IdentityProviderConfiguration.open("keycloak", "", List.of(this.plugin),
                () -> SETTINGS);
        assertThat(unconfigured.kind("refresh")).isEqualTo(TokenKind.ACCESS_TOKEN);
        assertThatThrownBy(() -> unconfigured.refresh(refreshToken)).isInstanceOf(TokenRefusedException.class)
                .hasMessageStartingWith("E-DDC-39");
    }

    /** A method the SPI adds with a default would otherwise answer for every plugin, never reaching the plugin. */
    @Test
    void passesEveryMethodOfTheIdentityProviderOn() {
        for (final Method method : IdentityProvider.class.getMethods()) {
            assertThat(declares(method)).as(method.getName()).isTrue();
        }
    }

    private static boolean declares(final Method method) {
        try {
            IdentityProviderConfiguration.TokenLoginProvider.class.getDeclaredMethod(method.getName(),
                    method.getParameterTypes());
            return true;
        } catch (final NoSuchMethodException _) {
            return false;
        }
    }

    // [utest -> dsn~pluggable-openid-provider~1]
    @Test
    void refusesEveryTokenLoginAndReportsWhyWhenNoIssuerIsSet() {
        final var provider = IdentityProviderConfiguration.open("keycloak", "", List.of(this.plugin), () -> SETTINGS);
        final Health health = provider.health();
        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("available", false);
        assertThat((String) health.getDetails().get("reason")).startsWith("E-DDC-39")
                .contains("ddc.gateway.identity.issuer is not set").contains("database password");
        assertThatThrownBy(() -> provider.validate("token")).isInstanceOf(TokenRefusedException.class)
                .hasMessageStartingWith("E-DDC-39");
        assertThatThrownBy(() -> provider.tokenFor("payments_feed", "secret"))
                .isInstanceOf(TokenRefusedException.class).hasMessageStartingWith("E-DDC-39");
    }

    @Test
    void namesTheMissingPluginWhenNoneOnTheClassPathHasItsName() {
        final var provider = IdentityProviderConfiguration.open("other", "https://realm", List.of(this.plugin),
                () -> SETTINGS);
        assertThat((String) provider.health().getDetails().get("reason"))
                .contains("no identity provider plugin named other");
    }

    @Test
    void opensTheKeycloakPluginOfTheClassPathFromTheSettings() {
        final IdentityProviderConfiguration configuration = new IdentityProviderConfiguration();
        final var provider = configuration.tokenLoginProvider("keycloak", "https://keycloak/realms/ddc", "", "",
                "ddc-database", "ddc-gateway-admission", "env:DDC_GATEWAY_ADMISSION_SECRET", mock(SecretStore.class));
        assertThat(provider.health().getDetails()).containsEntry("available", true);
        assertThat(configuration.repeatedRefusalAlerterUseCase(new SimpleMeterRegistry())).isNotNull();
        final var authorizer = configuration.clientAuthorizerUseCase(provider, "role");
        assertThat(authorizer.admission()).isEqualTo(ClientAdmission.ROLE);
        assertThat(configuration.tokenLoginsHealthIndicator(provider, authorizer).health(true).getDetails())
                .containsEntry("admission", "role");
    }

    // [utest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void admitsEveryPasswordLoginWithoutAnIdentityProvider() throws Exception {
        final IdentityProviderConfiguration configuration = new IdentityProviderConfiguration();
        final var provider = configuration.tokenLoginProvider("keycloak", "", "", "", "ddc-database", "", "",
                mock(SecretStore.class));
        final var authorizer = configuration.clientAuthorizerUseCase(provider, "role");
        assertThat(authorizer.admission()).isEqualTo(ClientAdmission.NONE);
        assertThat(authorizer.admitPasswordLogin("ben")).isInstanceOf(PasswordAdmission.Admitted.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> provider.account("ben"))
                .isInstanceOf(IdentityProviderUnavailableException.class).hasMessageContaining("E-DDC-39");
    }
}
