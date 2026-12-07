package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * The realm file and the demo's Compose file hold no secret: only Keycloak's placeholders, which Compose fills from
 * its environment and refuses to leave empty.
 */
class KeycloakRealmFileTest {
    private static final Pattern SECRET_VALUE = Pattern.compile("\"(secret|value|privateKey)\"\\s*:\\s*\"([^\"]*)\"");

    static List<String> secretsThatAreNoPlaceholders(final String realm) {
        return SECRET_VALUE.matcher(realm).results().map(match -> match.group(2))
                .filter(value -> !value.matches("\\$\\{[A-Z_]+}")).toList();
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void theRealmHoldsOnlyPlaceholdersForSecrets() throws IOException {
        final String realm = Files.readString(KeycloakFixture.CONFIG.resolve("realm-ddc.json"));
        assertThat(secretsThatAreNoPlaceholders(realm)).isEmpty();
        assertThat(realm).contains("${BANK_APP_SECRET}", "${ADA_PASSWORD}");
    }

    @Test
    void theCheckFindsASecretInTheFile() {
        assertThat(secretsThatAreNoPlaceholders("{\"secret\": \"hunter2\"}")).containsExactly("hunter2");
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void composeFailsOnAMissingSecretAndKeepsNoDatabase() throws IOException {
        final String compose = Files.readString(KeycloakFixture.CONFIG.resolve("compose.yml"));
        final String realm = Files.readString(KeycloakFixture.CONFIG.resolve("realm-ddc.json"));
        Pattern.compile("\\$\\{([A-Z_]+)}").matcher(realm).results().map(match -> match.group(1)).distinct()
                .forEach(name -> assertThat(compose).contains(name + ": ${" + name + ":?}"));
        assertThat(compose).contains("start-dev", "--import-realm").doesNotContain("KC_DB", ":latest");
    }
}
