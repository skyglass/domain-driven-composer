package io.github.skyglass.ddc.database.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import javax.net.ssl.SSLContext;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.identity.spi.AccessToken;

/** A login never shows its secret, and keeps its own copy of a password (ADR-136). */
class LoginCredentialsTest {
    @Test
    void neverShowsThePassword() {
        final char[] secret = "s3cret".toCharArray();
        final LoginCredentials.Password login = new LoginCredentials.Password("ben", secret);
        secret[0] = 'x';
        assertThat(login.password().value()).containsExactly("s3cret".toCharArray());
        login.password().value()[0] = 'y';
        assertThat(login.password().value()).containsExactly("s3cret".toCharArray());
        assertThat(login).hasToString("Password[user=ben, password=***]")
                .isEqualTo(new LoginCredentials.Password("ben", "s3cret".toCharArray()))
                .hasSameHashCodeAs(new LoginCredentials.Password("ben", "s3cret".toCharArray()))
                .isNotEqualTo(new LoginCredentials.Password("ben", "other".toCharArray()))
                .isNotEqualTo(new LoginCredentials.Password("ada", "s3cret".toCharArray()))
                .isNotEqualTo("ben");
        assertThat(login.user()).isEqualTo("ben");
    }

    @Test
    void neverShowsTheToken() throws Exception {
        final LoginCredentials login = new LoginCredentials.Token("bank_app", AccessToken.of("eyJ.secret"));
        assertThat(login.toString()).doesNotContain("eyJ").contains("***");
        assertThat(login.user()).isEqualTo("bank_app");
        assertThat(new ProviderEndpoint(new ReferenceEndpoint("bank", "db", 5432, "bank"), SSLContext.getDefault(),
                Duration.ofSeconds(1)).reference().name()).isEqualTo("bank");
        assertThat(new ProviderException(null, "refused", null).sqlState()).isEmpty();
    }
}
