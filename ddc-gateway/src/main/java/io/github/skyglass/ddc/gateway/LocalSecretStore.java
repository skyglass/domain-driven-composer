package io.github.skyglass.ddc.gateway;

import java.io.IOException;
import java.nio.file.Files;

import io.github.skyglass.ddc.errors.ErrorMessage;

/** Reads environment variables and mounted files; a Vault reference needs the {@link VaultSecretStore}. */
enum LocalSecretStore implements SecretStore {
    /** The only instance. */
    INSTANCE;

    @Override
    // [impl -> dsn~secrets-from-vault~1]
    public Secret read(final SecretReference reference) {
        return switch (reference) {
        case final SecretReference.EnvironmentVariable variable -> {
            final String value = System.getenv(variable.name());
            if (value == null || value.isBlank()) {
                throw unavailable(variable, null);
            }
            yield Secret.of(value);
        }
        case final SecretReference.MountedFile file -> {
            try {
                yield Secret.of(Files.readString(file.path()).strip());
            } catch (final IOException | IllegalArgumentException exception) {
                throw unavailable(file, exception);
            }
        }
        case final SecretReference.Vault vault -> throw new IllegalStateException(ErrorMessage.error("E-DDC-12")
                .message("The secret {{location}} is in Vault, but no Vault is configured.", vault.location())
                .mitigation("Set ddc.gateway.vault.uri, ddc.gateway.vault.app-role.role-id, and "
                        + "ddc.gateway.vault.app-role.secret-id-file.")
                .toString());
        };
    }

    private static IllegalStateException unavailable(final SecretReference reference, final Exception cause) {
        return new IllegalStateException(ErrorMessage.error("E-DDC-11")
                .message("The secret {{location}} is unavailable or blank.", reference.location())
                .mitigation("Write the secret's value where its reference points, readable by the gateway's user.")
                .toString(), cause);
    }
}
