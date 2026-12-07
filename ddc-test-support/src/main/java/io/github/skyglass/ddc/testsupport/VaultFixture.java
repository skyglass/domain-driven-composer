package io.github.skyglass.ddc.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.vault.authentication.TokenAuthentication;
import org.springframework.vault.client.VaultEndpoint;
import org.springframework.vault.core.VaultTemplate;
import org.springframework.vault.support.VaultMount;
import org.testcontainers.vault.VaultContainer;

/**
 * A Vault container of a test's own with KV version 2 at {@code secret}, an AppRole login, and one policy that lets
 * the role read {@code secret/data/<path prefix>/*} (ADR-137). A test that uses it starts a container of its own, so it
 * is tagged {@code Slow} and {@code ReverseProxy} (ADR-35).
 */
public final class VaultFixture implements AutoCloseable {

    /** The pinned Vault image (maintainer, 2026-12-07). */
    public static final String IMAGE = "hashicorp/vault:1.18.5";

    private static final String ROOT_TOKEN = "root-token-of-this-test";
    private static final String ROLE = "auth/approle/role/ddc-gateway";

    private final VaultContainer<?> container;
    private final VaultTemplate root;
    private final String roleId;
    private final Path secretIdFile;

    private VaultFixture(final VaultContainer<?> container, final VaultTemplate root, final String roleId,
            final Path secretIdFile) {
        this.container = container;
        this.root = root;
        this.roleId = roleId;
        this.secretIdFile = secretIdFile;
    }

    /**
     * Starts Vault, mounts AppRole, and writes the role, its policy, and a first secret ID to a file.
     *
     * @param folder       where the secret ID file is written
     * @param pathPrefix   the KV path below {@code secret} that the role may read
     * @param roleSettings further settings of the role, for example {@code token_ttl}
     * @return the started fixture
     */
    @SuppressWarnings("resource") // closed by close()
    public static VaultFixture start(final Path folder, final String pathPrefix, final Map<String, String> roleSettings) {
        final VaultContainer<?> container = new VaultContainer<>(IMAGE).withVaultToken(ROOT_TOKEN)
                .withEnv("CHECKPOINT_DISABLE", "1") // no usage report (constr~no-internal-telemetry~1)
                // beside Keycloak, under a name of its own: the test JVMs may run several at once (ADR-35)
                .withNetwork(TestNetwork.shared())
                .withNetworkAliases("vault-" + UUID.randomUUID().toString().substring(0, 8));
        container.start();
        final VaultTemplate root = new VaultTemplate(VaultEndpoint.from(container.getHttpHostAddress()),
                new TokenAuthentication(ROOT_TOKEN));
        root.opsForSys().authMount("approle", VaultMount.create("approle"));
        root.write("sys/policies/acl/ddc-gateway",
                Map.of("policy", "path \"secret/data/" + pathPrefix + "/*\" { capabilities = [\"read\"] }"));
        final Map<String, String> role = new HashMap<>(roleSettings);
        role.put("token_policies", "ddc-gateway");
        root.write(ROLE, role);
        final String roleId = String.valueOf(Objects.requireNonNull(root.read(ROLE + "/role-id"), "no role ID")
                .getRequiredData().get("role_id"));
        final VaultFixture fixture = new VaultFixture(container, root, roleId, folder.resolve("secret-id"));
        fixture.writeSecretIdFile(fixture.newSecretId());
        return fixture;
    }

    /** @return Vault's address for containers on {@link TestNetwork} */
    public String networkUri() {
        return "http://" + this.container.getNetworkAliases().stream().filter(alias -> alias.startsWith("vault-"))
                .findFirst().orElseThrow() + ":8200";
    }

    /** @return Vault's address */
    public String uri() {
        return this.container.getHttpHostAddress();
    }

    /** @return the AppRole's role ID */
    public String roleId() {
        return this.roleId;
    }

    /** @return the file that holds the current secret ID */
    public Path secretIdFile() {
        return this.secretIdFile;
    }

    /**
     * @param path   the KV path below {@code secret}
     * @param fields the secret's fields
     */
    public void put(final String path, final Map<String, String> fields) {
        this.root.opsForVersionedKeyValue("secret").put(path, fields);
    }

    /** @return a new secret ID of the role */
    public String newSecretId() {
        return String.valueOf(Objects.requireNonNull(this.root.write(ROLE + "/secret-id", Map.of()), "no secret ID")
                .getRequiredData().get("secret_id"));
    }

    /** @param secretId a secret ID Vault forgets */
    public void destroySecretId(final String secretId) {
        this.root.write(ROLE + "/secret-id/destroy", Map.of("secret_id", secretId));
    }

    /** @param secretId the secret ID the gateway reads at its next login */
    public void writeSecretIdFile(final String secretId) {
        try {
            Files.writeString(this.secretIdFile, secretId);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Stops Vault, as an outage. */
    public void stop() {
        this.container.stop();
    }

    @Override
    public void close() {
        this.container.close();
    }
}
