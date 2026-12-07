package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SharedTestDatabaseTest {
    private static final String PASSWORD = "a-password-long-enough-to-be-written-in-pieces-".repeat(200);

    @TempDir
    Path build;

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void aJvmThatStartsSecondNeverPurges() {
        final List<String> purgedBy = new ArrayList<>();
        new OncePerBuildPurge(this.build).purgeOnce(() -> purgedBy.add("first JVM"));
        final boolean second = new OncePerBuildPurge(this.build).purgeOnce(() -> purgedBy.add("second JVM"));
        assertThat(second).isFalse();
        assertThat(purgedBy).containsExactly("first JVM");
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void twoWritersNeverLeaveThePasswordFileHalfWritten() throws Exception {
        final String reference = SharedTestDatabase.passwordReference(this.build, PASSWORD);
        final Path file = Path.of(reference.substring("file:".length()));
        final AtomicBoolean writing = new AtomicBoolean(true);
        final Set<Integer> lengthsRead = ConcurrentHashMap.newKeySet();
        final List<Thread> writers = new ArrayList<>();
        for (int writer = 0; writer < 2; writer++) {
            writers.add(Thread.ofVirtual().start(() -> {
                for (int round = 0; round < 50; round++) {
                    SharedTestDatabase.passwordReference(this.build, PASSWORD);
                }
            }));
        }
        final Thread reader = Thread.ofVirtual().start(() -> {
            while (writing.get()) {
                try {
                    lengthsRead.add(Files.readString(file).length());
                } catch (final java.io.IOException _) {
                    lengthsRead.add(-1);
                }
            }
        });
        for (final Thread writer : writers) {
            writer.join();
        }
        writing.set(false);
        reader.join();
        assertThat(lengthsRead).containsOnly(PASSWORD.length());
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
        assertThat(reference).isEqualTo("file:" + this.build.resolve("shared-test-database.password"));
    }
}
