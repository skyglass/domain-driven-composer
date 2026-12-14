package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.skyglass.ddc.testsupport.Canary;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class VaultSecretStoreTest {
    private static final SecretReference PASSWORD = SecretReference.parse("vault:secret/ddc/db#password");

    private final Map<String, String> fields = new HashMap<>();
    private final AtomicBoolean down = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final SimpleMeterRegistry metrics = new SimpleMeterRegistry();
    private final VaultSecretStore.Reader vault = new VaultSecretStore.Reader() {
        @Override
        public Optional<String> read(final String mount, final String path, final String field) {
            if (down.get()) {
                throw new IllegalStateException("connection refused");
            }
            return Optional.ofNullable(fields.get(mount + "/" + path + "#" + field));
        }

        @Override
        public void close() {
            closed.set(true);
        }
    };

    // [utest -> dsn~secrets-from-vault~1]
    @Test
    void readsARotatedValueAndKeepsTheLastOneWhileVaultIsDown() {
        try (Canary canary = Canary.watch(); VaultSecretStore store = store(false)) {
            fields.put("secret/ddc/db#password", Canary.VALUE + "-1");
            final String first = store.read(PASSWORD).use(String::new);
            fields.put("secret/ddc/db#password", Canary.VALUE + "-2");
            final String rotated = store.read(PASSWORD).use(String::new);
            down.set(true);
            final String whileDown = store.read(PASSWORD).use(String::new);
            store.read(PASSWORD);
            assertThat(first).isEqualTo(Canary.VALUE + "-1");
            assertThat(rotated).isEqualTo(Canary.VALUE + "-2");
            assertThat(whileDown).isEqualTo(rotated);
            assertThat(count("ddc.gateway.secret.reads")).isEqualTo(2);
            assertThat(count("ddc.gateway.secret.stale")).isEqualTo(2);
            assertThat(store.unreadable()).isEmpty();
            canary.assertAbsent(store.unreadable(), metrics.getMetersAsString());
        }
        assertThat(closed).isTrue();
    }

    // [utest -> dsn~secrets-from-vault~1]
    @Test
    void reportsAReferenceNeverReadUntilItIsRead() {
        final VaultSecretStore store = store(false);
        down.set(true);
        assertThatThrownBy(() -> store.read(PASSWORD)).hasMessageStartingWith("E-DDC-16")
                .hasMessageNotContaining("connection refused");
        assertThat(store.unreadable()).containsExactly("vault:secret/ddc/db#password");
        assertThat(SecretStoreConfiguration.health(store).getStatus().getCode()).isEqualTo("DOWN");
        down.set(false);
        fields.put("secret/ddc/db#password", "value");
        store.read(PASSWORD);
        assertThat(store.unreadable()).isEmpty();
        assertThat(SecretStoreConfiguration.health(store).getStatus().getCode()).isEqualTo("UP");
        assertThat(count("ddc.gateway.secret.failures")).isEqualTo(1);
    }

    @Test
    void refusesAFieldVaultHasNoValueFor() {
        final VaultSecretStore store = store(false);
        assertThatThrownBy(() -> store.read(PASSWORD)).hasMessageStartingWith("E-DDC-17");
        assertThat(store.unreadable()).containsExactly("vault:secret/ddc/db#password");
    }

    @Test
    void readsLocalReferencesAndRefusesVaultWithoutOne(@TempDir final Path folder) throws IOException {
        final Path file = Files.writeString(folder.resolve("password"), " from-file \n");
        final VaultSecretStore store = new VaultSecretStore(Optional.empty(), false, metrics);
        assertThat(store.read(SecretReference.parse("file:" + file)).<String>use(String::new)).isEqualTo("from-file");
        assertThatThrownBy(() -> store.read(PASSWORD)).hasMessageStartingWith("E-DDC-12");
        assertThatThrownBy(() -> store.read(SecretReference.parse("env:DDC_NO_SUCH_VARIABLE_7d41")))
                .hasMessageStartingWith("E-DDC-11");
        assertThatThrownBy(() -> store.read(SecretReference.parse("file:" + folder.resolve("missing"))))
                .hasMessageStartingWith("E-DDC-11");
    }

    // [utest -> dsn~secrets-from-vault~1]
    @Test
    void productionRefusesTheEnvironmentAndAFileOthersMayRead(@TempDir final Path folder) throws IOException {
        final VaultSecretStore store = store(true);
        final Path shared = Files.writeString(folder.resolve("shared"), "value");
        Files.setPosixFilePermissions(shared, PosixFilePermissions.fromString("rw-r--r--"));
        final Path own = Files.writeString(folder.resolve("own"), "value");
        Files.setPosixFilePermissions(own, PosixFilePermissions.fromString("r--------"));
        assertThatThrownBy(() -> store.read(SecretReference.parse("env:PATH"))).hasMessageStartingWith("E-DDC-13");
        assertThatThrownBy(() -> store.read(SecretReference.parse("file:" + shared))).hasMessageStartingWith("E-DDC-14");
        assertThat(store.read(SecretReference.parse("file:" + own)).<String>use(String::new)).isEqualTo("value");
    }

    private VaultSecretStore store(final boolean production) {
        return new VaultSecretStore(Optional.of(vault), production, metrics);
    }

    private double count(final String name) {
        return metrics.find(name).counters().stream().mapToDouble(Counter::count).sum();
    }
}
