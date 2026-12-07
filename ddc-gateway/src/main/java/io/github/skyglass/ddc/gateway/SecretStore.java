package io.github.skyglass.ddc.gateway;

/**
 * Reads the value a secret reference names, at the moment of use (ADR-137). It is shared support of every module,
 * which gets it injected.
 */
@FunctionalInterface
public interface SecretStore {

    /**
     * @param reference where the secret is
     * @return its value, which shows {@code ***} everywhere
     * @throws IllegalStateException if the secret cannot be read; the message names the reference, never a value
     */
    Secret read(SecretReference reference);

    /** @return the store of environment variables and mounted files, without Vault */
    static SecretStore local() {
        return LocalSecretStore.INSTANCE;
    }
}
