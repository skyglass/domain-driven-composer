package net.skycomposer.sgc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.TreeSet;

import org.junit.jupiter.api.Test;

class ProducerSessionsTest {
    private static ProducerSessions.Id id(final String producer) {
        return new ProducerSessions.Id("teller", producer, "rewind-bank", "transfers");
    }

    private static void take(final ProducerSessions sessions, final String producer, final long sequence,
            final long position) {
        final ProducerMark mark = new ProducerMark(producer, 1, sequence);
        assertThat(sessions.refusal(id(producer), mark)).isEmpty();
        sessions.took(id(producer), mark, position);
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void forgetsTheOldestSessionWithNothingInFlightBeyondItsLimit() {
        final ProducerSessions sessions = new ProducerSessions(10, 2);
        take(sessions, "feed-a", 1, 1);
        take(sessions, "feed-b", 1, 2);
        sessions.applied("rewind-bank", "transfers", 2);
        take(sessions, "feed-a", 2, 3);
        take(sessions, "feed-c", 1, 4);

        assertThat(sessions.sessions()).containsOnlyKeys(id("feed-a"), id("feed-c"));
        assertThat(sessions.refusal(id("feed-b"), new ProducerMark("feed-b", 1, 2))).hasValueSatisfying(
                refusal -> assertThat(refusal.message()).startsWith("E-SGC-135")
                        .contains("the expected sequence number is 1"));
    }

    @Test
    void keepsASessionWithTransactionsInFlightBeyondItsLimit() {
        final ProducerSessions sessions = new ProducerSessions(10, 1);
        take(sessions, "feed-a", 1, 1);
        take(sessions, "feed-b", 1, 2);
        assertThat(sessions.sessions()).containsOnlyKeys(id("feed-a"), id("feed-b"));
    }

    @Test
    void freesOnlyTheAppliedPositionsOfItsOwnSchema() {
        final ProducerSessions sessions = new ProducerSessions(10);
        take(sessions, "feed-a", 1, 1);
        take(sessions, "feed-a", 2, 2);
        sessions.applied("rewind-bank", "accounts", 2);
        sessions.applied("other", "transfers", 2);
        sessions.applied("rewind-bank", "transfers", 1);
        assertThat(sessions.sessions().get(id("feed-a")).inFlight()).containsExactly(2L);
    }

    @Test
    void restoresAndClearsItsSessions() {
        final ProducerSessions sessions = new ProducerSessions(10);
        sessions.restore(id("feed-a"), new ProducerSessions.Session(2, 5, new TreeSet<>(java.util.List.of(7L))));
        assertThat(sessions.refusal(id("feed-a"), new ProducerMark("feed-a", 2, 6))).isEmpty();
        sessions.clear();
        assertThat(sessions.sessions()).isEmpty();
    }

    @Test
    void refusesALimitBelowOneAndAMarkWithoutANameOrBelowOne() {
        assertThatThrownBy(() -> new ProducerSessions(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProducerSessions(1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProducerMark(" ", 1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProducerMark("feed", 0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProducerMark("feed", 1, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
