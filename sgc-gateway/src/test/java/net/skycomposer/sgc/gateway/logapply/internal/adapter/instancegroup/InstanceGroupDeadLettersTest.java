package net.skycomposer.sgc.gateway.logapply.internal.adapter.instancegroup;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.DeadLetterNotices;
import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.logapply.domain.BufferedDeadLetter;

class InstanceGroupDeadLettersTest {
    private static final BufferedDeadLetter DEAD = new BufferedDeadLetter("rewind-bank", "transfers", 20, "tx-20",
            "23505");

    // [utest -> dsn~batched-apply-isolates-a-failing-transaction~1]
    @Test
    void everyPeerKeepsAnAnnouncedDeadLetterUntilTheSessionThatWroteItTakesItsWarning() {
        final List<String> keys = new ArrayList<>();
        final InstanceGroupDeadLetters[] peers = new InstanceGroupDeadLetters[2];
        final InstanceGroupEntries group = new InstanceGroupEntries() {
            @Override
            public String instanceId() {
                return "gw-1";
            }

            @Override
            public long term() {
                return 1;
            }

            @Override
            public CompletableFuture<Long> propose(final String kind, final String idempotencyKey,
                    final byte[] metadata) {
                keys.add(kind + " " + idempotencyKey);
                for (final InstanceGroupDeadLetters peer : peers) {
                    peer.apply(1, metadata);
                }
                return CompletableFuture.completedFuture(1L);
            }
        };
        peers[0] = new InstanceGroupDeadLetters(() -> group);
        peers[1] = new InstanceGroupDeadLetters(() -> group);

        peers[0].announce(DEAD);

        assertThat(keys).containsExactly("buffered-write-dead-letter dead-letter/tx-20");
        assertThat(peers[1].take(List.of("tx-19"))).isEmpty();
        assertThat(peers[1].take(List.of("tx-19", "tx-20"))).singleElement().satisfies(notice -> {
            assertThat(notice.transactionId()).isEqualTo("tx-20");
            assertThat(notice.warning()).startsWith("W-SGC-97").contains("tx-20", "23505");
        });
        assertThat(peers[1].take(List.of("tx-20"))).isEmpty();
        assertThat(peers[0].take(List.of("tx-20"))).hasSize(1);
    }

    // [utest -> dsn~batched-apply-isolates-a-failing-transaction~1]
    @Test
    void aRedeliveredAnnouncementWarnsTheSessionOnce() {
        final InstanceGroupDeadLetters peer = new InstanceGroupDeadLetters(() -> null);
        final byte[] entry = InstanceGroupDeadLetters.entry(DEAD);
        peer.apply(1, entry);
        peer.apply(1, entry);
        assertThat(peer.take(List.of("tx-20"))).hasSize(1);
        assertThat(peer.take(List.of("tx-20"))).isEmpty();
    }

    @Test
    void keepsItsDeadLettersInItsSnapshotAndTheNewestOnly() {
        final InstanceGroupDeadLetters alone = new InstanceGroupDeadLetters(() -> null);
        assertThat(alone.kind()).isEqualTo("buffered-write-dead-letter");
        alone.announce(DEAD);
        final InstanceGroupDeadLetters restored = new InstanceGroupDeadLetters(() -> null);
        restored.restore(alone.snapshot());
        assertThat(restored.take(List.of("tx-20"))).extracting(DeadLetterNotices.Notice::transactionId)
                .containsExactly("tx-20");
        restored.restore(new byte[0]);
        assertThat(restored.take(List.of("tx-20"))).isEmpty();

        for (int number = 0; number <= InstanceGroupDeadLetters.MAX_KEPT; ++number) {
            alone.apply(number, InstanceGroupDeadLetters.entry(new BufferedDeadLetter("r", "s", number, "t-" + number,
                    "23505")));
        }
        assertThat(alone.take(List.of("tx-20", "t-0"))).isEmpty();
        assertThat(alone.take(List.of("t-1"))).hasSize(1);
    }
}
