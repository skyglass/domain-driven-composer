package io.github.skyglass.ddc.storage;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * The object storage in a directory, for tests and single-instance use (ADR-155): the directory is the bucket, and a
 * key's {@code /} separates its subdirectories. A create writes the bytes to a file of its own first and then links it
 * under the key, which fails if the key exists, so of two writers exactly one wins and a reader never sees a partial
 * object.
 */
public final class FileSystemObjectStorage implements ObjectStorage {
    /** Where a create writes its bytes before it links them under the key; never a key. */
    static final String PARTIAL = ".partial";
    private final Path root;

    /** @param root the directory that is the bucket; the operator creates it */
    public FileSystemObjectStorage(final Path root) {
        this.root = Objects.requireNonNull(root, "root must not be null").toAbsolutePath().normalize();
    }

    // [impl -> dsn~object-storage-behind-one-port~1]
    @Override
    public CreateOutcome create(final String key, final byte[] content) {
        Objects.requireNonNull(content, "content must not be null");
        final Path target = resolve(key);
        try {
            final Path partials = Files.createDirectories(this.root.resolve(PARTIAL));
            final Path partial = Files.createTempFile(partials, "create-", ".tmp");
            try {
                return linkIfAbsent(target, partial, content);
            } finally {
                Files.deleteIfExists(partial);
            }
        } catch (final IOException exception) {
            throw unavailable("create", key, exception);
        }
    }

    // The link is atomic and fails when the key exists.
    private static CreateOutcome linkIfAbsent(final Path target, final Path partial, final byte[] content)
            throws IOException {
        Files.write(partial, content);
        Files.createDirectories(target.getParent());
        try {
            Files.createLink(target, partial);
            return CreateOutcome.CREATED;
        } catch (final FileAlreadyExistsException _) {
            return CreateOutcome.LOST_RACE;
        }
    }

    @Override
    public Optional<byte[]> read(final String key) {
        final Path file = resolve(key);
        try {
            return Optional.of(Files.readAllBytes(file));
        } catch (final NoSuchFileException _) {
            return Optional.empty();
        } catch (final IOException exception) {
            throw unavailable("read", key, exception);
        }
    }

    @Override
    public List<String> list(final String prefix) {
        Objects.requireNonNull(prefix, "prefix must not be null");
        if (!Files.isDirectory(this.root)) {
            throw unavailable("list", prefix, new NotDirectoryException(this.root.toString()));
        }
        try (Stream<Path> files = Files.walk(this.root)) {
            return files.filter(Files::isRegularFile).map(this.root::relativize)
                    .filter(path -> !path.getName(0).toString().equals(PARTIAL))
                    .map(path -> path.toString().replace(path.getFileSystem().getSeparator(), "/"))
                    .filter(key -> key.startsWith(prefix)).sorted().toList();
        } catch (final IOException exception) {
            throw unavailable("list", prefix, exception);
        }
    }

    @Override
    public void delete(final String key) {
        final Path file = resolve(key);
        try {
            Files.deleteIfExists(file);
        } catch (final IOException exception) {
            throw unavailable("delete", key, exception);
        }
    }

    @Override
    public BucketCheck checkBucket() {
        if (Files.isDirectory(this.root)) {
            return new BucketCheck(BucketState.READY, "directory " + this.root);
        }
        return new BucketCheck(BucketState.BUCKET_MISSING, "no directory " + this.root);
    }

    private Path resolve(final String key) {
        Objects.requireNonNull(key, "key must not be null");
        final Path path = this.root.resolve(key).normalize();
        if (key.isBlank() || key.startsWith("/") || key.endsWith("/") || key.contains("\\")
                || !path.startsWith(this.root) || path.equals(this.root)
                || this.root.relativize(path).getName(0).toString().equals(PARTIAL)) {
            throw new IllegalArgumentException(ErrorMessage.error("E-OBJ-1")
                    .message("The object key {{key}} is not a relative path inside the storage directory.", key)
                    .mitigation("Use keys of non-empty segments separated by '/', without '..', and not starting "
                            + "with '" + PARTIAL + "'.")
                    .toString());
        }
        return path;
    }

    private static ObjectStorageUnavailableException unavailable(final String call, final String key,
            final IOException exception) {
        return new ObjectStorageUnavailableException(BucketState.UNREACHABLE, ErrorMessage.error("E-OBJ-2")
                .message("The object storage directory failed to {{call|uq}} {{key}}: {{cause}}", call, key,
                        exception.toString())
                .mitigation("Check that the storage directory exists, is a directory, and that the gateway may "
                        + "write to it.")
                .toString());
    }
}
