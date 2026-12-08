package io.github.skyglass.ddc.demo.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/** Proves that the build of Rewind Bank compiles its annotated {@code Account} into the domain schema in its jar. */
class RewindBankDomainSchemaIT {
    // [itest -> dsn~build-time-repository-generation~1]
    @Test
    void theBuildCompilesTheAnnotatedAccountIntoTheDomainSchema() throws IOException {
        final String schema;
        try (InputStream input = Account.class.getClassLoader().getResourceAsStream("META-INF/ddc/domain-schema.json")) {
            assertThat(input).as("META-INF/ddc/domain-schema.json on the classpath").isNotNull();
            schema = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(schema).contains("\"name\" : \"account\"", "\"accountId\"", "\"owner\"", "\"DECIMAL(12,2)\"",
                "\"overdraftLimit\"", "\"needsDecision\"", "\"BOOLEAN\"", "\"AccountOpened\"", "\"MoneyDeposited\"",
                "\"ledger\"");
    }
}
