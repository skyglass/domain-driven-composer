package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What the shared Keycloak is made of: the same configuration hash in every JVM and run, and test-only values for
 * every placeholder of the realm file (ADR-35).
 */
class KeycloakFixtureTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Z_]+)}");

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void everyJvmComputesTheSameConfigurationAndAChangeMakesANewOne() {
        final byte[] realm = "{}".getBytes(StandardCharsets.UTF_8);
        final String first = KeycloakFixture.configurationHash("keycloak:1", realm, KeycloakFixture.environment());
        final Map<String, String> changed = new HashMap<>(KeycloakFixture.environment());
        changed.put("BEN_PASSWORD", "other");
        assertThat(KeycloakFixture.configurationHash("keycloak:1", realm, KeycloakFixture.environment()))
                .isEqualTo(first).hasSize(16);
        assertThat(KeycloakFixture.configurationHash("keycloak:2", realm, KeycloakFixture.environment()))
                .isNotEqualTo(first);
        assertThat(KeycloakFixture.configurationHash("keycloak:1", "{ }".getBytes(StandardCharsets.UTF_8),
                KeycloakFixture.environment())).isNotEqualTo(first);
        assertThat(KeycloakFixture.configurationHash("keycloak:1", realm, changed)).isNotEqualTo(first);
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void givesEveryPlaceholderOfTheRealmFileATestOnlyValue() throws IOException {
        final String realm = Files.readString(KeycloakFixture.CONFIG.resolve("realm-ddc.json"));
        final var placeholders = PLACEHOLDER.matcher(realm).results().map(match -> match.group(1))
                .collect(Collectors.toSet());
        assertThat(KeycloakFixture.environment()).containsKeys(placeholders.toArray(String[]::new));
        assertThat(KeycloakFixture.environment()).containsEntry("KC_HOSTNAME", "https://keycloak:8443");
        assertThat(KeycloakFixture.environment()).containsEntry("BANK_APP_SECRET", KeycloakFixture.clientSecret("bank-app"))
                .containsEntry("BEN_PASSWORD", KeycloakFixture.password("ben"))
                .containsEntry("DDC_GATEWAY_ADMISSION_SECRET", KeycloakFixture.clientSecret("ddc-gateway-admission"));
        assertThat(KeycloakFixture.clientSecret("bank-app")).isNotEqualTo(KeycloakFixture.clientSecret("payments-feed"));
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void derivesTheSameSigningKeyInEveryRun() {
        assertThat(KeycloakFixture.pinnedKeyPair().getPublic()).isEqualTo(KeycloakFixture.pinnedKeyPair().getPublic());
    }

    @Test
    void readsTheImageThatComposePins(@TempDir final Path folder) throws IOException {
        assertThat(KeycloakImage.name()).matches("quay\\.io/keycloak/keycloak:\\d+\\.\\d+\\.\\d+");
        final Path compose = Files.writeString(folder.resolve("compose.yml"), "services: {}\n");
        assertThatThrownBy(() -> KeycloakImage.name(compose)).hasMessageContaining("names no Keycloak image");
        assertThatThrownBy(() -> KeycloakImage.name(folder.resolve("missing.yml")))
                .isInstanceOf(java.io.UncheckedIOException.class);
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void aContainerWhosePortDoesNotAnswerIsNotReused() throws IOException {
        final int closed;
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            closed = socket.getLocalPort();
        }
        assertThat(new KeycloakFixture("localhost", closed).answers()).isFalse();
    }
}
