package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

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
}
