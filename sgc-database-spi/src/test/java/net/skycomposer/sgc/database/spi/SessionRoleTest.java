package net.skycomposer.sgc.database.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

class SessionRoleTest {
    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void isChangedWhenTheSessionOrTheCurrentUserIsNotTheLogin() {
        assertThat(SessionRole.of("teller", "teller", "teller")).isEqualTo(SessionRole.of("teller"));
        assertThat(SessionRole.of("teller", "teller", "transfer_writers").changed()).isTrue();
        assertThat(SessionRole.of("teller", "auditor", "auditor").changed()).isTrue();
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void keepsItsLoginWhenItBecomesUncertain() {
        assertThat(SessionRole.of("teller").uncertain()).isEqualTo(new SessionRole("teller", true));
        assertThatNullPointerException().isThrownBy(() -> new SessionRole(null, false));
    }
}
