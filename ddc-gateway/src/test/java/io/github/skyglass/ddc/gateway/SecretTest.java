package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class SecretTest {

    // [utest -> dsn~secrets-from-vault~1]
    @Test
    void showsNoValueAndWipesTheCopyItLends() {
        final Secret secret = Secret.of("s3cret");
        final AtomicReference<char[]> lent = new AtomicReference<>();
        final String used = secret.use(characters -> {
            lent.set(characters);
            return new String(characters);
        });
        assertThat(secret).hasToString("***");
        assertThat(used).isEqualTo("s3cret");
        assertThat(lent.get()).containsOnly('\0');
        assertThat(secret.<String>use(String::new)).isEqualTo("s3cret");
    }

    @Test
    void refusesABlankValue() {
        assertThatThrownBy(() -> Secret.of(" ")).hasMessageStartingWith("E-DDC-7");
        assertThatThrownBy(() -> Secret.of(null)).hasMessageStartingWith("E-DDC-7");
    }
}
