package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.KeycloakFixture.Account;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * The realm file {@code config/keycloak/realm-ddc.json} against a real Keycloak of the image that
 * {@code config/keycloak/compose.yml} pins (ADR-35, ADR-61): Rewind Bank's clients and people get the roles the realm
 * gives them, and nothing more.
 */
@Tag("Keycloak")
@Tag("Slow")
class KeycloakRealmIT {
    private static final String CLIENT_CREDENTIALS = "client_credentials";
    private static final String GATEWAY = "ddc-gateway";

    private final KeycloakFixture keycloak = KeycloakFixture.shared();

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void eachServiceAccountGetsAShortLivedTokenWithItsRealmAndClientRoles() throws Exception {
        assertRoles(claims(this.keycloak.clientToken("bank-app")), List.of("schema-owner:accounts",
                "schema-owner:transfers"));
        assertRoles(claims(this.keycloak.clientToken("statement-worker")), List.of("schema-reader:accounts"));
        assertRoles(claims(this.keycloak.clientToken("reporting-job")), List.of("schema-reader:reporting"));
        final RSAKey key = new RSAKeyGenerator(2048).generate();
        final JWTClaimsSet feed = claims(KeycloakFixture.field(this.keycloak.requestToken(Map.of("grant_type",
                CLIENT_CREDENTIALS, "client_id", "payments_feed", "client_secret", KeycloakFixture.clientSecret(
                        "payments_feed")), proof(key)), "access_token"));
        assertRoles(feed, List.of("schema-writer:transfers"));
        assertThat(feed.getAudience()).contains(GATEWAY);
        // Keycloak takes the issue and the expiry time at different moments, so a second may pass between them.
        assertThat(feed.getExpirationTime().getTime() - feed.getIssueTime().getTime()).isBetween(300_000L, 301_000L);
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void aDpopBoundClientGetsOnlyTokensBoundToItsKey() throws Exception {
        final RSAKey key = new RSAKeyGenerator(2048).generate();
        final JWTClaimsSet bound = claims(KeycloakFixture.field(this.keycloak.requestToken(Map.of("grant_type",
                CLIENT_CREDENTIALS, "client_id", "payments_feed", "client_secret", KeycloakFixture.clientSecret(
                        "payments_feed")), proof(key)), "access_token"));
        final HttpResponse<String> withoutProof = this.keycloak.requestToken(Map.of("grant_type", CLIENT_CREDENTIALS,
                "client_id", "payments_feed", "client_secret", KeycloakFixture.clientSecret("payments_feed")), null);
        assertThat(bound.getJSONObjectClaim("cnf")).containsEntry("jkt",
                key.computeThumbprint().toString());
        assertThat(withoutProof.statusCode()).as(withoutProof.body()).isNotEqualTo(200);
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void aPersonWithoutARoleGetsNoRole() throws Exception {
        final JWTClaimsSet noel = claims(KeycloakFixture.field(this.keycloak.requestToken(Map.of("grant_type",
                "password", "client_id", "ddc-console", "username", "noel", "password",
                KeycloakFixture.password("noel")), null), "access_token"));
        final JWTClaimsSet ben = claims(KeycloakFixture.field(this.keycloak.requestToken(Map.of("grant_type",
                "password", "client_id", "ddc-console", "username", "ben", "password",
                KeycloakFixture.password("ben")), null), "access_token"));
        assertThat(realmRoles(noel)).doesNotContain("ddc-gateway-client").noneMatch(role -> role.startsWith("DDC_"));
        assertThat(realmRoles(ben)).contains("ddc-gateway-client");
        assertThat(ben.getAudience()).contains("ddc-gateway-protocol");
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void aPublicClientCannotUseClientCredentials() {
        final HttpResponse<String> response = this.keycloak.requestToken(Map.of("grant_type", CLIENT_CREDENTIALS,
                "client_id", "ddc-console"), null);
        assertThat(response.statusCode()).as(response.body()).isBetween(400, 401);
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void bruteForceProtectionLocksAnAccountAfterItsFailures() {
        final Account account = this.keycloak.newAccount("brute-force", "ddc-gateway-client");
        try {
            final HttpResponse<String> first = login(account.username(), account.password());
            assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
            for (int failure = 0; failure < 5; failure++) {
                final HttpResponse<String> refused = login(account.username(), "wrong-" + failure);
                assertThat(refused.statusCode()).as(refused.body()).isBetween(400, 401);
            }
            final HttpResponse<String> locked = login(account.username(), account.password());
            assertThat(locked.statusCode()).as(locked.body()).isNotEqualTo(200);
        } finally {
            this.keycloak.deleteAccount(account);
        }
    }

    private HttpResponse<String> login(final String username, final String password) {
        return this.keycloak.requestToken(Map.of("grant_type", "password", "client_id", "ddc-console", "username",
                username, "password", password), null);
    }

    private String proof(final RSAKey key) throws Exception {
        final SignedJWT proof = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256)
                .type(new JOSEObjectType("dpop+jwt")).jwk(key.toPublicJWK()).build(),
                new JWTClaimsSet.Builder().jwtID(java.util.UUID.randomUUID().toString()).claim("htm", "POST")
                        .claim("htu", this.keycloak.tokenEndpoint()).issueTime(new java.util.Date()).build());
        proof.sign(new RSASSASigner(key));
        return proof.serialize();
    }

    private static JWTClaimsSet claims(final String token) throws java.text.ParseException {
        return SignedJWT.parse(token).getJWTClaimsSet();
    }

    @SuppressWarnings("unchecked")
    private static List<String> realmRoles(final JWTClaimsSet claims) throws java.text.ParseException {
        final Map<String, Object> access = claims.getJSONObjectClaim("realm_access");
        return access == null ? List.of() : (List<String>) access.get("roles");
    }

    @SuppressWarnings("unchecked")
    private static void assertRoles(final JWTClaimsSet claims, final List<String> schemaRoles)
            throws java.text.ParseException {
        assertThat(realmRoles(claims)).contains("DDC_GATEWAY_PRODUCER");
        final Map<String, Object> resources = claims.getJSONObjectClaim("resource_access");
        assertThat((List<String>) ((Map<String, Object>) resources.get(GATEWAY)).get("roles"))
                .containsExactlyInAnyOrderElementsOf(schemaRoles);
    }
}
