package io.github.skyglass.ddc.gateway.access.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PasswordLoginsTest {
    @Test
    void readsBothKindsOfTheSetting() {
        assertThat(PasswordLogins.of("postgresql")).isEqualTo(PasswordLogins.POSTGRESQL);
        assertThat(PasswordLogins.of("client-secret")).isEqualTo(PasswordLogins.CLIENT_SECRET);
    }

    @Test
    void refusesASettingThatNamesNoKindAndNamesBoth() {
        assertThatThrownBy(() -> PasswordLogins.of("token")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("E-DDC-38").hasMessageContaining("'token'")
                .hasMessageContaining("postgresql").hasMessageContaining("client-secret");
    }
}
