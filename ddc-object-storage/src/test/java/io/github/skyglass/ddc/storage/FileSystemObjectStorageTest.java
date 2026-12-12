package io.github.skyglass.ddc.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.skyglass.ddc.storage.ObjectStorage.BucketState;

/** The contract of the object storage against a directory, and what only a directory can get wrong. */
class FileSystemObjectStorageTest extends ObjectStorageContractTest {
    @TempDir
    Path directory;

    @Override
    protected ObjectStorage emptyStorage(final String test) throws IOException {
        return new FileSystemObjectStorage(Files.createDirectory(this.directory.resolve(test)));
    }

    @Test
    void aMissingDirectoryIsAMissingBucket() {
        assertThat(new FileSystemObjectStorage(this.directory.resolve("missing")).checkBucket().state())
                .isEqualTo(BucketState.BUCKET_MISSING);
    }

    @ParameterizedTest
    @ValueSource(strings = { "", " ", "/chunk", "chunk/", "../chunk", "a/../../chunk", "a\\b", ".partial/x", "." })
    void refusesAKeyOutsideTheDirectory(final String key) {
        final ObjectStorage storage = new FileSystemObjectStorage(this.directory);
        assertThatThrownBy(() -> storage.read(key)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("E-OBJ-1");
    }

    @Test
    void writesNoPartialFileThatAListingShows() throws IOException {
        final ObjectStorage storage = new FileSystemObjectStorage(this.directory);
        storage.create("chunk/1", new byte[] { 1 });
        storage.create("chunk/1", new byte[] { 2 });
        assertThat(storage.list("")).containsExactly("chunk/1");
        assertThat(listFiles(this.directory.resolve(FileSystemObjectStorage.PARTIAL))).isEmpty();
    }

    @Test
    void aFileInsteadOfTheDirectoryMakesEveryCallUnavailable() throws IOException {
        final ObjectStorage storage = new FileSystemObjectStorage(
                Files.writeString(this.directory.resolve("file"), "x"));
        assertUnavailable(() -> storage.create("chunk/1", new byte[] { 1 }));
        assertUnavailable(() -> storage.read("chunk/1"));
        assertUnavailable(() -> storage.list(""));
        assertUnavailable(() -> storage.delete("chunk/1"));
        assertThat(storage.checkBucket().state()).isEqualTo(BucketState.BUCKET_MISSING);
    }

    private static void assertUnavailable(final ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ObjectStorageUnavailableException.class,
                exception -> assertThat(exception.reason()).isEqualTo(BucketState.UNREACHABLE))
                .hasMessageStartingWith("E-OBJ-2");
    }

    private static List<Path> listFiles(final Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.toList();
        }
    }
}
