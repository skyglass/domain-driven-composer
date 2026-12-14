package io.github.skyglass.ddc.gateway;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The gateway's secret store (ADR-137). It reads a Vault reference through the gateway's Vault, and every other
 * reference locally. A field is read again for every use, so a rotated value arrives without a restart; while Vault
 * cannot be reached, the value read last stays in use, counted in {@code ddc.gateway.secret.stale} and warned about
 * once; a reference that was never read fails and keeps the readiness check {@code secrets} down. In production it
 * refuses an environment variable and a file that others than the gateway's user may read. No message, metric, or
 * health detail shows a value or, in a metric, a path.
 */
public final class VaultSecretStore implements SecretStore, AutoCloseable {
    private static final Logger LOG = System.getLogger(VaultSecretStore.class.getName());
    private static final Set<PosixFilePermission> SHARED = EnumSet.of(PosixFilePermission.GROUP_READ,
            PosixFilePermission.OTHERS_READ);

    /** Reads one field of a KV version 2 secret. */
    @FunctionalInterface
    public interface Reader extends AutoCloseable {
        /**
         * @param mount the secrets engine's mount, for example {@code secret}
         * @param path  the secret's path below it
         * @param field the field of the secret
         * @return the field's value, empty when the secret or the field does not exist
         * @throws RuntimeException if Vault cannot be reached or refuses the read
         */
        Optional<String> read(String mount, String path, String field);

        /** Ends the session with Vault: revokes its token and stops its renewal. */
        @Override
        default void close() {
            // a reader without a session has nothing to end
        }
    }

    private final Optional<Reader> vault;
    private final boolean production;
    private final MeterRegistry metrics;
    private final Map<String, Secret> lastRead = new ConcurrentHashMap<>();
    private final Set<String> unreadable = ConcurrentHashMap.newKeySet();
    private final Set<String> stale = ConcurrentHashMap.newKeySet();

    /**
     * @param vault      the reader of the gateway's Vault, empty when none is configured
     * @param production whether the production profile is active
     * @param metrics    the registry of the secret metrics
     */
    public VaultSecretStore(final Optional<Reader> vault, final boolean production, final MeterRegistry metrics) {
        this.vault = Objects.requireNonNull(vault, "vault must not be null");
        this.production = production;
        this.metrics = Objects.requireNonNull(metrics, "metrics must not be null");
    }

    @Override
    // [impl -> dsn~secrets-from-vault~1]
    public Secret read(final SecretReference reference) {
        final String location = reference.location();
        try {
            if (this.production) {
                refuseInProduction(reference);
            }
            final Secret secret = reference instanceof final SecretReference.Vault field && this.vault.isPresent()
                    ? readVault(field)
                    : SecretStore.local().read(reference);
            this.lastRead.put(location, secret);
            this.unreadable.remove(location);
            this.stale.remove(location);
            this.metrics.counter("ddc.gateway.secret.reads", "kind", reference.kind()).increment();
            return secret;
        } catch (final VaultUnreachable failure) {
            return lastReadOrFail(reference, failure);
        } catch (final RuntimeException failure) {
            this.metrics.counter("ddc.gateway.secret.failures", "kind", reference.kind()).increment();
            if (!this.lastRead.containsKey(location)) {
                this.unreadable.add(location);
            }
            throw failure;
        }
    }

    /**
     * @param reference a reference the production profile may refuse
     * @throws IllegalStateException if it is an environment variable, or a file others than the gateway's user may read
     */
    // [impl -> dsn~secrets-from-vault~1]
    static void refuseInProduction(final SecretReference reference) {
        if (reference instanceof final SecretReference.EnvironmentVariable variable) {
            throw new IllegalStateException(ErrorMessage.error("E-DDC-13")
                    .message("The production profile refuses the secret {{location}} from the environment.",
                            variable.location())
                    .mitigation("Reference the secret in Vault (vault:...) or as a mounted file (file:...).").toString());
        }
        if (reference instanceof final SecretReference.MountedFile file && Files.exists(file.path())) {
            final Set<PosixFilePermission> permissions;
            try {
                permissions = Files.getPosixFilePermissions(file.path());
            } catch (final UnsupportedOperationException | IOException _) {
                return;
            }
            if (permissions.stream().anyMatch(SHARED::contains)) {
                throw new IllegalStateException(ErrorMessage.error("E-DDC-14")
                        .message("The production profile refuses the secret file {{location}}, which others may read.",
                                file.location())
                        .mitigation("Make the file readable by the gateway's user only, for example with chmod 400.")
                        .toString());
            }
        }
    }

    private Secret readVault(final SecretReference.Vault field) {
        final Optional<String> value;
        try {
            value = this.vault.orElseThrow().read(field.mount(), field.path(), field.field());
        } catch (final RuntimeException failure) {
            throw new VaultUnreachable(failure);
        }
        return Secret.of(value.filter(text -> !text.isBlank()).orElseThrow(() -> new IllegalStateException(
                ErrorMessage.error("E-DDC-17").message("Vault has no value for the secret {{location}}.", field.location())
                        .mitigation("Write the field to the secret's path in Vault.").toString())));
    }

    private Secret lastReadOrFail(final SecretReference reference, final VaultUnreachable failure) {
        final String location = reference.location();
        final Secret last = this.lastRead.get(location);
        if (last == null) {
            this.metrics.counter("ddc.gateway.secret.failures", "kind", reference.kind()).increment();
            this.unreadable.add(location);
            throw new IllegalStateException(ErrorMessage.error("E-DDC-16")
                    .message("The secret {{location}} cannot be read from Vault, and it was never read before.", location)
                    .mitigation("Check that Vault is reachable and that the gateway's AppRole may read the secret.")
                    .toString(), failure.getCause());
        }
        this.metrics.counter("ddc.gateway.secret.stale", "kind", reference.kind()).increment();
        if (this.stale.add(location)) {
            LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-DDC-15")
                    .message("The secret {{location}} cannot be read from Vault; the value read last stays in use.",
                            location)
                    .mitigation("Check that Vault is reachable; a rotated value arrives with the next successful read.")
                    .toString());
        }
        return last;
    }

    /** @return the references that failed and were never read, for the readiness check {@code secrets} */
    public Set<String> unreadable() {
        return new TreeSet<>(this.unreadable);
    }

    /** Ends the Vault session, if any; Spring calls it when the application stops. */
    @Override
    public void close() {
        this.vault.ifPresent(Reader::close);
    }

    /** A read that Vault did not answer or refused, which the value read last may stand in for. */
    private static final class VaultUnreachable extends RuntimeException {
        private static final long serialVersionUID = 1L;

        VaultUnreachable(final RuntimeException cause) {
            super(cause);
        }
    }
}
