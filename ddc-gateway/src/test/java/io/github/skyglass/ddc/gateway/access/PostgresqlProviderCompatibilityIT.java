package io.github.skyglass.ddc.gateway.access;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Map;
import java.util.ServiceLoader;

import javax.net.ssl.SSLContext;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.database.spi.ReferenceEndpoint;
import io.github.skyglass.ddc.gateway.Secret;
import io.github.skyglass.ddc.gateway.TrustedCertificates;
import io.github.skyglass.ddc.identity.spi.AccessToken;
import io.github.skyglass.ddc.testsupport.DatabaseProviderCompatibilityKit;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.SharingReferenceProvider;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * The PostgreSQL provider, found as the gateway finds it, passes the compatibility kit on PostgreSQL 18 with its
 * OpenID validator (ADR-151, ADR-164): with Ben's password, with the token Keycloak issued to Rewind Bank's app, and
 * with the kit's reference provider sharing one session of a login between transactions.
 */
@Tag("Slow")
@Tag("Keycloak")
class PostgresqlProviderCompatibilityIT {
    private static final DatabaseProvider POSTGRESQL = ServiceLoader.load(DatabaseProvider.class).stream()
            .map(ServiceLoader.Provider::get).filter(provider -> "postgresql".equals(provider.name())).findFirst()
            .orElseThrow();

    private static ProviderEndpoint tokensDatabase() {
        final PostgreSQLContainer database = OpenidReferenceDatabase.Holder.DATABASE;
        try {
            final SSLContext tls = TrustedCertificates.context(Secret.of(Files.readString(TestCertificateAuthority
                    .shared().caCertificate())), "the test authority");
            return new ProviderEndpoint(new ReferenceEndpoint(OpenidReferenceDatabase.REFERENCE, "localhost",
                    database.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT), database.getDatabaseName()), tls,
                    Duration.ofSeconds(10));
        } catch (final IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static LoginCredentials ben() {
        return new LoginCredentials.Password("ben", OpenidReferenceDatabase.BEN_PASSWORD.toCharArray());
    }

    private abstract static class OnPostgresql extends DatabaseProviderCompatibilityKit {
        private final ProviderEndpoint endpoint = tokensDatabase();

        @Override
        protected DatabaseProvider provider() {
            return POSTGRESQL;
        }

        @Override
        protected ProviderEndpoint endpoint() {
            return this.endpoint;
        }

        @Override
        protected String currentRoleQuery() {
            return "SELECT current_user";
        }

        @Override
        protected String longStatement() {
            return "SELECT pg_sleep(30)";
        }

        @Override
        protected String connectionQuery() {
            return "SELECT pg_backend_pid()";
        }
    }

    /** Ben logs in with his password, which the provider passes on and PostgreSQL checks with SCRAM. */
    // [itest -> dsn~pluggable-database-providers~1]
    @Nested
    class WithAPassword extends OnPostgresql {
        @Override
        protected LoginCredentials login() {
            return ben();
        }

        @Override
        protected LoginCredentials wrongLogin() {
            return new LoginCredentials.Password("ben", "not-bens-password".toCharArray());
        }
    }

    /** Rewind Bank's app logs in with its Keycloak token, which the login shim forwards through OAUTHBEARER (DB-8). */
    // [itest -> dsn~pluggable-database-providers~1]
    @Nested
    class WithAToken extends OnPostgresql {
        private final LoginCredentials login = new LoginCredentials.Token("bank_app", AccessToken.of(token()));

        @Override
        protected LoginCredentials login() {
            return this.login;
        }

        @Override
        protected LoginCredentials wrongLogin() {
            return new LoginCredentials.Token("bank_app", AccessToken.of("not.a.token"));
        }

        private static String token() {
            return KeycloakFixture.field(KeycloakFixture.shared().requestToken(Map.of("grant_type",
                    "client_credentials", "client_id", "bank-app", "client_secret",
                    KeycloakFixture.clientSecret("bank-app"), "scope", OpenidReferenceDatabase.DATABASE_SCOPE), null),
                    "access_token");
        }
    }

    /** The kit's reference provider shares one PostgreSQL session of Ben's between his sessions' transactions. */
    // [itest -> dsn~pluggable-database-providers~1]
    @Nested
    class SharingSessionsOfOneLogin extends OnPostgresql {
        private final DatabaseProvider sharing = new SharingReferenceProvider(POSTGRESQL);

        @Override
        protected DatabaseProvider provider() {
            return this.sharing;
        }

        @Override
        protected LoginCredentials login() {
            return ben();
        }

        @Override
        protected LoginCredentials wrongLogin() {
            return new LoginCredentials.Password("ben", "not-bens-password".toCharArray());
        }
    }
}
