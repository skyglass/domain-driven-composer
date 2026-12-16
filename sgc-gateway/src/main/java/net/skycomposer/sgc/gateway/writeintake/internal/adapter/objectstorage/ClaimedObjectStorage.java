package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import net.skycomposer.sgc.storage.ObjectStorage;

/**
 * The write log's object storage (ADR-149): every key under the installation's prefix,
 * {@code sgc.gateway.object-storage.prefix}, and no call before the installation claimed it, so two installations
 * that share a bucket never read, write, or remove each other's objects.
 */
@SecondaryAdapter
final class ClaimedObjectStorage implements ObjectStorage {
    private final ObjectStorage storage;
    private final String prefix;
    private final WriteLogInstallation installation;

    /**
     * @param storage      the bucket's storage
     * @param prefix       the installation's prefix, empty for the bucket's root; a missing {@code /} at its end is
     *                     added
     * @param installation the installation that claims the prefix
     */
    ClaimedObjectStorage(final ObjectStorage storage, final String prefix, final WriteLogInstallation installation) {
        this.storage = Objects.requireNonNull(storage, "storage must not be null");
        this.prefix = prefix.isEmpty() || prefix.endsWith("/") ? prefix : prefix + "/";
        this.installation = Objects.requireNonNull(installation, "installation must not be null");
    }

    private String claimed(final String key) {
        this.installation.claim(this.storage, this.prefix + WriteLogInstallation.MARKER);
        return this.prefix + key;
    }

    @Override
    public CreateOutcome create(final String key, final byte[] content) {
        return this.storage.create(claimed(key), content);
    }

    @Override
    public Optional<byte[]> read(final String key) {
        return this.storage.read(claimed(key));
    }

    @Override
    public List<String> list(final String keyPrefix) {
        return this.storage.list(claimed(keyPrefix)).stream().map(key -> key.substring(this.prefix.length())).toList();
    }

    @Override
    public void delete(final String key) {
        this.storage.delete(claimed(key));
    }

    @Override
    public BucketCheck checkBucket() {
        return this.storage.checkBucket();
    }
}
