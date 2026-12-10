package io.github.skyglass.ddc.identity.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class AccessTokenTest {
    // [utest -> dsn~no-sensitive-data-in-logs~1]
    @Test
    void showsItsValueOnlyWhenAskedAndNeverInText() {
        final AccessToken token = AccessToken.of("eyJ.secret.part");
        assertThat(token.value()).isEqualTo("eyJ.secret.part");
        assertThat(token).hasToString("***");
        assertThat(new IssuedToken(token, "subject", Instant.EPOCH).toString()).doesNotContain("secret")
                .contains("subject");
    }
}
