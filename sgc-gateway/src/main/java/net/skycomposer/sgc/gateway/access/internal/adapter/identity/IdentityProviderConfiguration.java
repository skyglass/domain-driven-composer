package net.skycomposer.sgc.gateway.access.internal.adapter.identity;

import java.net.URI;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Optional;
import java.util.ServiceLoader;

import javax.net.ssl.SSLContext;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.SecretReference;
import net.skycomposer.sgc.gateway.SecretStore;
import net.skycomposer.sgc.gateway.TrustedCertificates;
import net.skycomposer.sgc.gateway.access.application.service.ClientAuthorizerUseCase;
import net.skycomposer.sgc.gateway.access.application.service.RepeatedRefusalAlerterUseCase;
import net.skycomposer.sgc.gateway.access.domain.ClientAdmission;
import net.skycomposer.sgc.identity.spi.ClientAccount;
import net.skycomposer.sgc.identity.spi.IdentityProvider;
import net.skycomposer.sgc.identity.spi.IdentityProviderPlugin;
import net.skycomposer.sgc.identity.spi.IdentityProviderSettings;
import net.skycomposer.sgc.identity.spi.IdentityProviderSettings.AdmissionClient;
import net.skycomposer.sgc.identity.spi.IdentityProviderUnavailableException;
import net.skycomposer.sgc.identity.spi.IssuedToken;
import net.skycomposer.sgc.identity.spi.RefreshToken;
import net.skycomposer.sgc.identity.spi.RefreshedToken;
import net.skycomposer.sgc.identity.spi.TokenKind;
import net.skycomposer.sgc.identity.spi.TokenRefusedException;
import net.skycomposer.sgc.identity.spi.ValidatedToken;

/**
 * The identity provider of token logins (ADR-61): the plugin that {@code sgc.gateway.identity.provider} names, for the
 * realm of {@code sgc.gateway.identity.issuer}. Without the plugin or the issuer, the gateway refuses every token login
 * and readiness reports token logins as unavailable, while password logins go on.
 */
@Configuration
class IdentityProviderConfiguration {
    /**
     * @param provider the name of the identity provider plugin
     * @param issuer   the realm's issuer, which every token names; empty when token logins are not configured
     * @param realm    the realm's URL, where the gateway reads its keys and asks for client tokens; the issuer by default
     * @param trust    a secret reference to the CA certificates of the realm's TLS; the JVM's CAs by default
     * @param scope    the scope that a client's token needs to log into the database (ADR-164)
     * @param secrets  the secret store
     * @return the identity provider
     */
    @Bean
    @SuppressWarnings("java:S107") // one setting each, as Spring injects them
    TokenLoginProvider tokenLoginProvider(@Value("${sgc.gateway.identity.provider:keycloak}") final String provider,
            @Value("${sgc.gateway.identity.issuer:}") final String issuer,
            @Value("${sgc.gateway.identity.realm-url:}") final String realm,
            @Value("${sgc.gateway.identity.trust:}") final String trust,
            @Value("${sgc.gateway.identity.database-scope:sgc-database}") final String scope,
            @Value("${sgc.gateway.identity.admission-client:}") final String admissionClient,
            @Value("${sgc.gateway.identity.admission-secret:}") final String admissionSecret,
            final SecretStore secrets) {
        return open(provider, issuer, ServiceLoader.load(IdentityProviderPlugin.class),
                () -> new IdentityProviderSettings(issuer, URI.create(realm.isBlank() ? issuer : realm),
                        trust.isBlank() ? defaultTls()
                                : TrustedCertificates.context(secrets.read(SecretReference.parse(trust)),
                                        "sgc.gateway.identity.trust"),
                        scope, Clock.systemUTC(), admissionClient.isBlank() ? AdmissionClient.NONE
                                : new AdmissionClient(admissionClient, () -> secrets
                                        .read(SecretReference.parse(admissionSecret)).use(String::new))));
    }

    // [impl -> dsn~pluggable-openid-provider~1]
    static TokenLoginProvider open(final String provider, final String issuer,
            final Iterable<IdentityProviderPlugin> plugins,
            final java.util.function.Supplier<IdentityProviderSettings> settings) {
        if (issuer.isBlank()) {
            return new TokenLoginProvider(null, "sgc.gateway.identity.issuer is not set.");
        }
        for (final IdentityProviderPlugin plugin : plugins) {
            if (plugin.name().equals(provider)) {
                return new TokenLoginProvider(plugin.open(settings.get()), null);
            }
        }
        return new TokenLoginProvider(null, "no identity provider plugin named " + provider + " is on the class path.");
    }

    /**
     * @param provider the identity provider
     * @return whether token logins are available, which readiness reports without leaving traffic: an installation
     *         without token logins still serves password logins
     */
    @Bean
    HealthIndicator tokenLoginsHealthIndicator(final TokenLoginProvider provider,
            final ClientAuthorizerUseCase authorizer) {
        return () -> Health.status(provider.health().getStatus()).withDetails(provider.health().getDetails())
                .withDetail("admission", authorizer.admission().setting()).build();
    }

    @Bean
    RepeatedRefusalAlerterUseCase repeatedRefusalAlerterUseCase(final MeterRegistry registry) {
        return new RepeatedRefusalAlerterUseCase(Clock.systemUTC(), registry,
                System.getLogger(RepeatedRefusalAlerterUseCase.class.getName()));
    }

    /**
     * The admission of password logins: without an identity provider there is no account to check, so every login
     * the database accepts is admitted, and readiness names the admission {@code none}.
     */
    @Bean
    ClientAuthorizerUseCase clientAuthorizerUseCase(final TokenLoginProvider provider,
            @Value("${sgc.gateway.protocol.admission:role}") final String admission) {
        final ClientAdmission configured = ClientAdmission.of(admission);
        return new ClientAuthorizerUseCase(provider, provider.available() ? configured : ClientAdmission.NONE,
                System.getLogger(ClientAuthorizerUseCase.class.getName()));
    }

    private static SSLContext defaultTls() {
        try {
            return SSLContext.getDefault();
        } catch (final NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** The configured identity provider, or one that refuses every token login and says why. */
    static final class TokenLoginProvider implements IdentityProvider {
        private final IdentityProvider provider;
        private final String unavailable;

        /**
         * @param provider    the configured provider, or {@code null}
         * @param unavailable why there is none, or {@code null}
         */
        TokenLoginProvider(final IdentityProvider provider, final String unavailable) {
            this.provider = provider;
            this.unavailable = unavailable;
        }

        Health health() {
            return this.provider != null ? Health.up().withDetail("available", true).build()
                    : Health.up().withDetail("available", false).withDetail("reason", unavailable()).build();
        }

        @Override
        public ValidatedToken validate(final String token) throws TokenRefusedException {
            return configured().validate(token);
        }

        @Override
        public IssuedToken tokenFor(final String clientId, final String secret) throws TokenRefusedException {
            return configured().tokenFor(clientId, secret);
        }

        @Override
        public TokenKind kind(final String password) {
            return this.provider == null ? TokenKind.ACCESS_TOKEN : this.provider.kind(password);
        }

        @Override
        public RefreshedToken refresh(final RefreshToken refreshToken) throws TokenRefusedException {
            return configured().refresh(refreshToken);
        }

        @Override
        public Optional<ClientAccount> account(final String name) throws IdentityProviderUnavailableException {
            if (this.provider == null) {
                throw new IdentityProviderUnavailableException(unavailable(), null);
            }
            return this.provider.account(name);
        }

        /** @return whether an identity provider is configured */
        boolean available() {
            return this.provider != null;
        }

        private IdentityProvider configured() throws TokenRefusedException {
            if (this.provider == null) {
                throw new TokenRefusedException(unavailable());
            }
            return this.provider;
        }

        private String unavailable() {
            return ErrorMessage.error("E-SGC-39").message("Token logins are unavailable: {{reason|uq}}", this.unavailable)
                    .mitigation("Put an identity provider plugin such as sgc-identity-keycloak on the class path and set "
                            + "sgc.gateway.identity.issuer to its realm's issuer, or log in with the role's database "
                            + "password.")
                    .toString();
        }
    }
}
