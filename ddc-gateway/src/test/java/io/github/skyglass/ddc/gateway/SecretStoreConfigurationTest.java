package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class SecretStoreConfigurationTest {
    private final SimpleAsyncTaskScheduler scheduler = new SimpleAsyncTaskScheduler();
    private final SimpleMeterRegistry metrics = new SimpleMeterRegistry();
    private final BackgroundWork background = new BackgroundWork(scheduler, Runnable::run,
            new BackgroundJobs(Clock.systemUTC(), metrics));

    @AfterEach
    void stopTheScheduler() {
        scheduler.close();
    }

    @Test
    void readsOnlyLocallyWithoutVault() {
        final MockEnvironment environment = new MockEnvironment();
        assertThat(SecretStoreConfiguration.vaultReader(environment, background)).isEmpty();
        try (VaultSecretStore store = new SecretStoreConfiguration().secretStore(environment, background, metrics)) {
            assertThat(new SecretStoreConfiguration().secretsHealthIndicator(store).health(true).getStatus().getCode())
                    .isEqualTo("UP");
        }
    }

    // [utest -> dsn~secrets-from-vault~1]
    @Test
    void logsInWithTheAppRoleWhoseSecretIdIsAFile(@TempDir final Path folder) throws IOException {
        final Path secretId = Files.writeString(folder.resolve("secret-id"), "the-secret-id");
        final Optional<VaultSecretStore.Reader> reader = SecretStoreConfiguration.vaultReader(new MockEnvironment()
                .withProperty("ddc.gateway.vault.uri", "http://localhost:1")
                .withProperty("ddc.gateway.vault.app-role.role-id", "the-role")
                .withProperty("ddc.gateway.vault.app-role.secret-id-file", secretId.toString()), background);
        assertThat(reader).isPresent();
        reader.orElseThrow().close();
    }

    // [utest -> dsn~secrets-from-vault~1]
    @Test
    void refusesVaultWithoutTlsInProductionAndAnIncompleteAppRole(@TempDir final Path folder) throws IOException {
        final MockEnvironment production = new MockEnvironment().withProperty("ddc.gateway.vault.uri", "http://vault:8200");
        production.setActiveProfiles("production");
        assertThatThrownBy(() -> SecretStoreConfiguration.vaultReader(production, background))
                .hasMessageStartingWith("E-DDC-18");
        final MockEnvironment incomplete = new MockEnvironment().withProperty("ddc.gateway.vault.uri", "https://vault:8200")
                .withProperty("ddc.gateway.vault.app-role.role-id", "the-role");
        assertThatThrownBy(() -> SecretStoreConfiguration.vaultReader(incomplete, background))
                .hasMessageStartingWith("E-DDC-19");
        final Path shared = Files.writeString(folder.resolve("secret-id"), "the-secret-id");
        Files.setPosixFilePermissions(shared, PosixFilePermissions.fromString("rw-r--r--"));
        final MockEnvironment sharedFile = new MockEnvironment().withProperty("ddc.gateway.vault.uri", "https://vault:8200")
                .withProperty("ddc.gateway.vault.app-role.role-id", "the-role")
                .withProperty("ddc.gateway.vault.app-role.secret-id-file", shared.toString());
        sharedFile.setActiveProfiles("production");
        assertThatThrownBy(() -> SecretStoreConfiguration.vaultReader(sharedFile, background))
                .hasMessageStartingWith("E-DDC-14");
    }
}
