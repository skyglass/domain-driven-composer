package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class SecretReferenceTest {

    // [utest -> dsn~secrets-from-vault~1]
    @Test
    void parsesEachKindOfReference() {
        assertThat(SecretReference.parse(" vault:secret/ddc/db#password "))
                .isEqualTo(new SecretReference.Vault("secret", "ddc/db", "password"))
                .satisfies(reference -> assertThat(reference.location()).isEqualTo("vault:secret/ddc/db#password"))
                .satisfies(reference -> assertThat(reference.kind()).isEqualTo("vault"));
        assertThat(SecretReference.parse("env:DB_PASSWORD")).isEqualTo(new SecretReference.EnvironmentVariable("DB_PASSWORD"))
                .satisfies(reference -> assertThat(reference.location()).isEqualTo("env:DB_PASSWORD"))
                .satisfies(reference -> assertThat(reference.kind()).isEqualTo("env"));
        assertThat(SecretReference.parse("file:/run/secrets/db")).isEqualTo(new SecretReference.MountedFile(Path.of("/run/secrets/db")))
                .satisfies(reference -> assertThat(reference.location()).isEqualTo("file:/run/secrets/db"))
                .satisfies(reference -> assertThat(reference.kind()).isEqualTo("file"));
        assertThat(SecretReference.parse("/run/secrets/db")).isEqualTo(new SecretReference.MountedFile(Path.of("/run/secrets/db")));
    }

    @Test
    void refusesAnIncompleteReference() {
        assertThatThrownBy(() -> SecretReference.parse(" ")).hasMessageStartingWith("E-DDC-8");
        assertThatThrownBy(() -> SecretReference.parse(null)).hasMessageStartingWith("E-DDC-8");
        assertThatThrownBy(() -> SecretReference.parse("env:")).hasMessageStartingWith("E-DDC-9");
        assertThatThrownBy(() -> SecretReference.parse("vault:secret#password")).hasMessageStartingWith("E-DDC-10");
        assertThatThrownBy(() -> SecretReference.parse("vault:secret/db")).hasMessageStartingWith("E-DDC-10");
        assertThatThrownBy(() -> SecretReference.parse("vault:secret/db#")).hasMessageStartingWith("E-DDC-10");
    }
}
