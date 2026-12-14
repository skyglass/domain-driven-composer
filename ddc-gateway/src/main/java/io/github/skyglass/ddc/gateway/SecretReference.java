package io.github.skyglass.ddc.gateway;

import java.nio.file.Path;
import java.util.Objects;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Where a secret lives, configured instead of its value (ADR-137): {@code vault:<mount>/<path>#<field>} for a field of
 * a Vault KV version 2 secret, {@code env:<NAME>} for an environment variable, {@code file:<path>} or a plain path for a
 * mounted file. A {@link SecretStore} reads it at the moment of use.
 */
public sealed interface SecretReference
        permits SecretReference.EnvironmentVariable, SecretReference.MountedFile, SecretReference.Vault {

    /**
     * @param text a configured reference
     * @return the reference the text names
     * @throws IllegalArgumentException if the text is blank, or names no variable or no complete Vault field
     */
    // [impl -> dsn~secrets-from-vault~1]
    static SecretReference parse(final String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-8").message("A secret reference is blank.")
                    .mitigation("Configure vault:<mount>/<path>#<field>, env:<NAME>, file:<path>, or the path of a "
                            + "mounted file.")
                    .toString());
        }
        final String reference = text.strip();
        if (reference.startsWith(Vault.PREFIX)) {
            return Vault.of(reference.substring(Vault.PREFIX.length()));
        }
        if (reference.startsWith(EnvironmentVariable.PREFIX)) {
            return new EnvironmentVariable(reference.substring(EnvironmentVariable.PREFIX.length()));
        }
        return new MountedFile(Path.of(reference.startsWith(MountedFile.PREFIX)
                ? reference.substring(MountedFile.PREFIX.length())
                : reference));
    }

    /** @return where the secret is, without its value, for a message */
    String location();

    /** @return the kind of store, {@code env}, {@code file}, or {@code vault}, for a metric's tag */
    String kind();

    /**
     * An environment variable.
     *
     * @param name the variable's name
     */
    record EnvironmentVariable(String name) implements SecretReference {
        static final String PREFIX = "env:";

        /** Validates the name. */
        public EnvironmentVariable {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException(ErrorMessage.error("E-DDC-9")
                        .message("A secret reference names no environment variable.")
                        .mitigation("Write env:<NAME>, for example env:DDC_CONFIGURATION_DATABASE_PASSWORD.").toString());
            }
        }

        @Override
        public String location() {
            return PREFIX + this.name;
        }

        @Override
        public String kind() {
            return "env";
        }
    }

    /**
     * A file the deployment mounts as a secret.
     *
     * @param path the file
     */
    record MountedFile(Path path) implements SecretReference {
        static final String PREFIX = "file:";

        /** Validates the path. */
        public MountedFile {
            Objects.requireNonNull(path, "path must not be null");
        }

        @Override
        public String location() {
            return PREFIX + this.path;
        }

        @Override
        public String kind() {
            return "file";
        }
    }

    /**
     * A field of a Vault KV version 2 secret.
     *
     * @param mount the secrets engine's mount
     * @param path  the secret's path below the mount
     * @param field the field
     */
    record Vault(String mount, String path, String field) implements SecretReference {
        static final String PREFIX = "vault:";

        /** Validates the parts. */
        public Vault {
            if (mount.isBlank() || path.isBlank() || field.isBlank()) {
                throw new IllegalArgumentException(ErrorMessage.error("E-DDC-10")
                        .message("A Vault secret reference needs a mount, a path, and a field.")
                        .mitigation("Write vault:<mount>/<path>#<field>, for example "
                                + "vault:secret/ddc-gateway/configuration-database#password.")
                        .toString());
            }
        }

        static Vault of(final String text) {
            final int slash = text.indexOf('/');
            final int hash = text.lastIndexOf('#');
            if (slash <= 0 || hash < slash) {
                return new Vault("", "", "");
            }
            return new Vault(text.substring(0, slash), text.substring(slash + 1, hash), text.substring(hash + 1));
        }

        @Override
        public String location() {
            return PREFIX + this.mount + "/" + this.path + "#" + this.field;
        }

        @Override
        public String kind() {
            return "vault";
        }
    }
}
