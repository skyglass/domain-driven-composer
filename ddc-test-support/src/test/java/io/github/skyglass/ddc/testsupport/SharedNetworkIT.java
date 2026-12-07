package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;

class SharedNetworkIT {

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void twoJvmsCreatingTheNetworkAtOnceBothSucceed() {
        final String name = "ddc_test_network_race_" + UUID.randomUUID().toString().substring(0, 8);
        final CountDownLatch start = new CountDownLatch(1);
        final List<CompletableFuture<String>> creators = List.of(created(name, start), created(name, start));
        start.countDown();
        try {
            final List<String> ids = creators.stream().map(CompletableFuture::join).toList();
            assertThat(ids.getFirst()).isNotBlank().isEqualTo(ids.getLast());
        } finally {
            DockerClientFactory.instance().client().removeNetworkCmd(name).exec();
        }
    }

    // [itest -> dsn~shared-test-database-container~1]
    @Test
    void theSharedNetworkHasItsFixedNameAndOutlivesClose() {
        final var network = TestNetwork.shared();
        network.close();
        assertThat(DockerClientFactory.instance().client().inspectNetworkCmd().withNetworkId(network.getId()).exec()
                .getName()).isEqualTo(TestNetwork.NAME);
        assertThat(TestNetwork.shared()).isSameAs(network);
    }

    private static CompletableFuture<String> created(final String name, final CountDownLatch start) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                start.await();
            } catch (final InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(exception);
            }
            return TestNetwork.existingOrCreated(name);
        });
    }
}
