package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SecretTest {
    @Test
    void showsItsValueOnlyToTheLogin() {
        final Secret secret = Secret.of("s3cr3t");
        assertThat(secret).hasToString("***");
        assertThat(secret.reveal()).isEqualTo("s3cr3t");
        assertThat(secret.isBlank()).isFalse();
        assertThat(Secret.of(null).isBlank()).isTrue();
    }
}
