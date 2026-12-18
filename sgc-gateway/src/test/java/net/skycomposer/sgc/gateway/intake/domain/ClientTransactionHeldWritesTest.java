package net.skycomposer.sgc.gateway.intake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.SessionSearchPath;

class ClientTransactionHeldWritesTest {
    private static final SessionSearchPath PATH = new SessionSearchPath("transfers", List.of("transfers"));

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void keepsTheProducerAndTheDeadlineOfTheFirstMarkerThatGivesThem() {
        final WriteModeMarker first = WriteModeMarker.read("/* sgc: async */ INSERT INTO t (id) VALUES (1)").marker()
                .orElseThrow();
        final WriteModeMarker second = WriteModeMarker.read("/* sgc: async producer='feed' epoch='1' seq='2' "
                + "deadline='250 ms' */ INSERT INTO t (id) VALUES (2)").marker().orElseThrow();
        final WriteModeMarker third = WriteModeMarker.read("/* sgc: async producer='other' epoch='1' seq='9' "
                + "deadline='2 min' */ INSERT INTO t (id) VALUES (3)").marker().orElseThrow();
        ClientTransaction transaction = ClientTransaction.none();
        for (final WriteModeMarker marker : List.of(first, second, third)) {
            transaction = transaction.hold("rewind-bank", "transfers", PATH, Optional.empty(), Optional.of(marker),
                    new ClientTransaction.HeldWrite("INSERT INTO t (id) VALUES (1)", List.of())).transaction();
        }
        final ClientTransaction.HeldWrites held = transaction.held().orElseThrow();
        assertThat(held.writes()).hasSize(3);
        assertThat(held.producer()).contains(new WriteModeMarker.Producer("feed", 1, 2));
        assertThat(held.deadline()).contains(Duration.ofMillis(250));
        assertThat(third.deadline()).contains(Duration.ofMinutes(2));
    }

    @Test
    void holdsWritesWithoutAMarkerAsBefore() {
        final ClientTransaction.HeldWrites held = ClientTransaction.none().hold("rewind-bank", "transfers", PATH,
                Optional.of("pay-1"), new ClientTransaction.HeldWrite("INSERT INTO t (id) VALUES (1)", List.of()))
                .transaction().held().orElseThrow();
        assertThat(held).isEqualTo(new ClientTransaction.HeldWrites("rewind-bank", "transfers", PATH,
                Optional.of("pay-1"), List.of(new ClientTransaction.HeldWrite("INSERT INTO t (id) VALUES (1)",
                        List.of()))));
    }
}
