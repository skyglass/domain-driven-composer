package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuildLockTest {
    @TempDir
    Path build;

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void letsOneHolderAtATimeRunItsAction() throws InterruptedException {
        final Path lock = this.build.resolve("nested/folder/test.lock");
        final AtomicInteger holders = new AtomicInteger();
        final AtomicInteger mostAtOnce = new AtomicInteger();
        final List<Thread> forks = new ArrayList<>();
        for (int fork = 0; fork < 8; fork++) {
            forks.add(Thread.ofVirtual().start(() -> BuildLock.whileHolding(lock, () -> {
                mostAtOnce.accumulateAndGet(holders.incrementAndGet(), Math::max);
                Thread.yield();
                holders.decrementAndGet();
            })));
        }
        for (final Thread fork : forks) {
            fork.join();
        }
        assertThat(mostAtOnce).hasValue(1);
        assertThat(lock).exists();
    }
}
