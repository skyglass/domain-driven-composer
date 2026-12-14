package io.github.skyglass.ddc.gateway;

import java.util.Map;
import java.util.Optional;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.vault.authentication.AppRoleAuthentication;
import org.springframework.vault.authentication.AppRoleAuthenticationOptions;
import org.springframework.vault.authentication.AppRoleAuthenticationOptions.RoleId;
import org.springframework.vault.authentication.AppRoleAuthenticationOptions.SecretId;
import org.springframework.vault.authentication.ClientAuthentication;
import org.springframework.vault.authentication.LifecycleAwareSessionManager;
import org.springframework.vault.client.VaultClient;
import org.springframework.vault.client.VaultEndpoint;
import org.springframework.vault.core.VaultTemplate;
import org.springframework.vault.support.Versioned;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The gateway's secret store (ADR-137) and the readiness check {@code secrets}. Without {@code ddc.gateway.vault.uri},
 * the store reads environment variables and mounted files only; otherwise it logs in to Vault with the gateway's
 * AppRole, whose secret ID is a mounted file, and its session renews the token on the shared scheduler (ADR-158).
 */
@Configuration(proxyBeanMethods = false)
public class SecretStoreConfiguration {
    private static final Profiles PRODUCTION = Profiles.of("production");

    /**
     * @param environment the configuration
     * @param background  the shared background work, whose scheduler renews Vault's token
     * @param metrics     the registry of the secret metrics
     * @return the secret store every connection reads its password from
     */
    @Bean
    public VaultSecretStore secretStore(final Environment environment, final BackgroundWork background,
            final MeterRegistry metrics) {
        return new VaultSecretStore(vaultReader(environment, background), environment.acceptsProfiles(PRODUCTION),
                metrics);
    }

    /**
     * @param store the secret store
     * @return the health indicator {@code secrets}: down while a referenced secret failed and was never read
     */
    @Bean
    public HealthIndicator secretsHealthIndicator(final VaultSecretStore store) {
        return () -> health(store);
    }

    // [impl -> dsn~secrets-from-vault~1]
    static Health health(final VaultSecretStore store) {
        return store.unreadable().isEmpty() ? Health.up().build()
                : Health.down().withDetail("unreadable", store.unreadable()).build();
    }

    /**
     * @param environment the configuration
     * @param background  the shared background work, whose scheduler renews Vault's token
     * @return the reader of the configured Vault, empty when none is configured
     * @throws IllegalArgumentException if production reaches Vault without TLS, or the AppRole is incomplete
     */
    // [impl -> dsn~secrets-from-vault~1]
    static Optional<VaultSecretStore.Reader> vaultReader(final Environment environment,
            final BackgroundWork background) {
        final String uri = environment.getProperty("ddc.gateway.vault.uri", "").strip();
        if (uri.isEmpty()) {
            return Optional.empty();
        }
        final boolean production = environment.acceptsProfiles(PRODUCTION);
        if (production && !uri.startsWith("https://")) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-18")
                    .message("Vault must be reached over TLS in production, but ddc.gateway.vault.uri is {{uri}}.", uri)
                    .mitigation("Use an https:// address for Vault.").toString());
        }
        final String roleId = environment.getProperty("ddc.gateway.vault.app-role.role-id", "").strip();
        final String secretIdFile = environment.getProperty("ddc.gateway.vault.app-role.secret-id-file", "").strip();
        if (roleId.isEmpty() || secretIdFile.isEmpty()) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-19")
                    .message("Vault is configured without its AppRole.")
                    .mitigation("Set ddc.gateway.vault.app-role.role-id and ddc.gateway.vault.app-role.secret-id-file.")
                    .toString());
        }
        final SecretReference secretId = SecretReference.parse(secretIdFile);
        if (production) {
            VaultSecretStore.refuseInProduction(secretId);
        }
        SecretStore.local().read(secretId).use(value -> value.length);
        final VaultClient client = VaultClient.create(VaultEndpoint.from(uri));
        final LifecycleAwareSessionManager session = new LifecycleAwareSessionManager(
                appRoleLogin(roleId, secretId, client), background.scheduler(), client);
        final VaultTemplate vault = new VaultTemplate(client, session);
        return Optional.of(new VaultSecretStore.Reader() {
            @Override
            public Optional<String> read(final String mount, final String path, final String field) {
                return Optional.ofNullable(vault.opsForVersionedKeyValue(mount).get(path)).map(Versioned::getData)
                        .map((final Map<String, Object> data) -> data.get(field)).map(String::valueOf);
            }

            @Override
            public void close() {
                // The shared scheduler belongs to the application and stops with it.
                session.destroy();
            }
        });
    }

    /**
     * The AppRole login, which reads the secret ID file again for every login, so a rotated secret ID is used at the
     * next login. The session renews the token before it expires and logs in again when it can no longer renew it.
     *
     * @param roleId   the role ID
     * @param secretId the reference of the secret ID file
     * @param client   the Vault client
     * @return the login
     */
    // [impl -> dsn~secrets-from-vault~1]
    static ClientAuthentication appRoleLogin(final String roleId, final SecretReference secretId,
            final VaultClient client) {
        return () -> new AppRoleAuthentication(AppRoleAuthenticationOptions.builder().roleId(RoleId.provided(roleId))
                .secretId(SecretId.provided(SecretStore.local().read(secretId).use(String::new))).build(), client)
                .login();
    }
}
