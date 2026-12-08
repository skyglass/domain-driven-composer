package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;

/**
 * The one shared Keycloak of the machine's tests (ADR-35): every test JVM finds the same container by its name and
 * configuration, and its tokens are signed with the pinned key and name the issuer of the test network.
 */
@Tag("Keycloak")
class KeycloakFixtureIT {

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void twoJvmsThatNeedKeycloakShareOneContainer() {
        KeycloakFixture.shared();
        final var containers = DockerClientFactory.instance().client().listContainersCmd()
                .withNameFilter(List.of(KeycloakFixture.CONTAINER_NAME)).exec();
        assertThat(containers).hasSize(1);
        assertThat(containers.getFirst().getLabels()).containsKey(KeycloakFixture.CONFIGURATION_LABEL);
        assertThat(containers.getFirst().getState()).isEqualTo("running");
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void aServiceAccountGetsATokenSignedWithThePinnedKey() throws Exception {
        final SignedJWT token = SignedJWT.parse(KeycloakFixture.shared().clientToken("bank-app"));
        assertThat(token.verify(new RSASSAVerifier(KeycloakFixture.shared().signingKey()))).isTrue();
        assertThat(token.getJWTClaimsSet().getIssuer()).isEqualTo(KeycloakFixture.issuer());
        assertThat(token.getJWTClaimsSet().getSubject()).isEqualTo(KeycloakFixture.shared()
                .subjectOf("service-account-bank-app"));
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void aPersonApprovesADeviceCodeAndTheConsoleGetsATokenForTheDatabase() throws Exception {
        final KeycloakFixture keycloak = KeycloakFixture.shared();
        final HttpResponse<String> device = HttpClient.newHttpClient().send(HttpRequest
                .newBuilder(URI.create(keycloak.realm() + "/protocol/openid-connect/auth/device"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("client_id=ddc-console&scope=ddc-database")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(device.statusCode()).as(device.body()).isEqualTo(200);
        final String page = keycloak.approveDevice(KeycloakFixture.field(device, "user_code"), "ben");
        final HttpResponse<String> token = keycloak.requestToken(Map.of("grant_type",
                "urn:ietf:params:oauth:grant-type:device_code", "client_id", "ddc-console", "device_code",
                KeycloakFixture.field(device, "device_code")), null);
        assertThat(token.statusCode()).as(page + " / " + token.body()).isEqualTo(200);
        final SignedJWT access = SignedJWT.parse(KeycloakFixture.field(token, "access_token"));
        assertThat(access.getJWTClaimsSet().getSubject()).isEqualTo(keycloak.subjectOf("ben"));
        assertThat(access.getJWTClaimsSet().getStringClaim("scope")).contains("ddc-database");
    }
}
