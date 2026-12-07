package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OncePerBuildPurgeTest {
    @TempDir
    Path build;

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void purgesOnlyForTheFirstJvmOfABuild() {
        final AtomicInteger purges = new AtomicInteger();
        final boolean first = new OncePerBuildPurge(this.build).purgeOnce(purges::incrementAndGet);
        final boolean second = new OncePerBuildPurge(this.build).purgeOnce(purges::incrementAndGet);
        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(purges).hasValue(1);
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void purgesOnceWhenStartedAtTheSameTime() throws InterruptedException {
        final AtomicInteger purges = new AtomicInteger();
        final List<Thread> forks = new ArrayList<>();
        for (int fork = 0; fork < 8; fork++) {
            forks.add(Thread.ofVirtual()
                    .start(() -> new OncePerBuildPurge(this.build).purgeOnce(purges::incrementAndGet)));
        }
        for (final Thread fork : forks) {
            fork.join();
        }
        assertThat(purges).hasValue(1);
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void purgesAgainAfterACleanBuild() throws Exception {
        final AtomicInteger purges = new AtomicInteger();
        new OncePerBuildPurge(this.build).purgeOnce(purges::incrementAndGet);
        Files.delete(this.build.resolve("shared-test-database.purged"));
        new OncePerBuildPurge(this.build).purgeOnce(purges::incrementAndGet);
        assertThat(purges).hasValue(2);
    }

    @Test
    void keepsNoMarkerWhenThePurgeFails() {
        final OncePerBuildPurge purge = new OncePerBuildPurge(this.build);
        assertThatThrownBy(() -> purge.purgeOnce(() -> {
            throw new IllegalStateException("purge failed");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(this.build.resolve("shared-test-database.purged")).doesNotExist();
    }

    @Test
    void reportsABuildFolderItCannotUse() throws Exception {
        final Path file = Files.writeString(this.build.resolve("not-a-folder"), "x");
        final OncePerBuildPurge purge = new OncePerBuildPurge(file);
        assertThatThrownBy(() -> purge.purgeOnce(() -> {
        })).isInstanceOf(UncheckedIOException.class);
    }
}
