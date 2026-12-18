package net.skycomposer.sgc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The rules of {@link ProducerSessions} ({@code dom~producer-sessions~1}), on domain objects and without Spring: each
 * taken write gets the next position of its schema's log, as the instance group gives it.
 */
public class ProducerSessionsDomainAcceptanceTest {
    private static final String REFERENCE = "rewind-bank";

    private ProducerSessions sessions;
    private long position;
    private final List<Long> taken = new ArrayList<>();
    private final List<Optional<IntakeRefusal>> answers = new ArrayList<>();

    @Given("producers may have {int} transactions in flight")
    public void producersMayHave(final int limit) {
        this.sessions = new ProducerSessions(limit);
        assertThat(this.sessions.sessions()).isEmpty();
    }

    @Given("^the producer \"([^\"]*)\" of the teller took the sequence numbers ([0-9, ]+) of epoch (\\d+) in \"([^\"]*)\"$")
    public void theProducerTook(final String producer, final String numbers, final long epoch, final String schema) {
        for (final String number : Arrays.stream(numbers.split(",")).map(String::strip).toList()) {
            assertThat(offer(producer, "teller", Long.parseLong(number), epoch, schema)).isEmpty();
        }
        this.answers.clear();
    }

    // [at -> scn~domain-producer-sessions_takes-the-next-sequence-number~1]
    // [at -> scn~domain-producer-sessions_refuses-a-number-out-of-sequence~1]
    // [at -> scn~domain-producer-sessions_fences-an-older-epoch~1]
    // [at -> scn~domain-producer-sessions_starts-a-higher-epoch-at-one~1]
    // [at -> scn~domain-producer-sessions_bounds-the-writes-in-flight~1]
    // [at -> scn~domain-producer-sessions_keeps-each-schema-and-role-apart~1]
    @When("the producer {string} of the {word} writes the sequence number {long} of epoch {long} into {string}")
    public void theProducerWrites(final String producer, final String role, final long sequence, final long epoch,
            final String schema) {
        this.answers.add(offer(producer, role, sequence, epoch, schema));
    }

    @Then("the write is taken")
    public void theWriteIsTaken() {
        assertThat(this.answers).singleElement().satisfies(answer -> assertThat(answer).isEmpty());
    }

    @Then("both writes are taken")
    public void bothWritesAreTaken() {
        assertThat(this.answers).hasSize(2).allSatisfy(answer -> assertThat(answer).isEmpty());
    }

    @Then("the write is refused with SQLSTATE {string} and error code {string}, naming the expected number {long}")
    public void theWriteIsRefusedNaming(final String sqlState, final String code, final long expected) {
        theWriteIsRefused(sqlState, code);
        assertThat(this.answers.getLast().orElseThrow().message())
                .contains("the expected sequence number is " + expected);
    }

    @Then("the write is refused with SQLSTATE {string} and error code {string}")
    public void theWriteIsRefused(final String sqlState, final String code) {
        final int before = this.taken.size();
        assertThat(this.answers).singleElement().satisfies(answer -> assertThat(answer).hasValueSatisfying(refusal -> {
            assertThat(refusal.sqlState()).isEqualTo(sqlState);
            assertThat(refusal.message()).startsWith(code);
        }));
        assertThat(this.taken).hasSize(before);
    }

    @Then("the sequence number {long} of epoch {long} is refused with SQLSTATE {string} and error code {string}")
    public void theSequenceNumberIsRefused(final long sequence, final long epoch, final String sqlState,
            final String code) {
        assertThat(offer("feed", "teller", sequence, epoch, "transfers")).hasValueSatisfying(refusal -> {
            assertThat(refusal.sqlState()).isEqualTo(sqlState);
            assertThat(refusal.message()).startsWith(code);
        });
    }

    @Then("after the apply of the first of them, the sequence number {long} of epoch {long} is taken")
    public void afterTheApplyItIsTaken(final long sequence, final long epoch) {
        this.sessions.applied(REFERENCE, "transfers", this.taken.getFirst());
        assertThat(offer("feed", "teller", sequence, epoch, "transfers")).isEmpty();
    }

    private Optional<IntakeRefusal> offer(final String producer, final String role, final long sequence,
            final long epoch, final String schema) {
        final ProducerSessions.Id id = new ProducerSessions.Id(role, producer, REFERENCE, schema);
        final ProducerMark mark = new ProducerMark(producer, epoch, sequence);
        final Optional<IntakeRefusal> refusal = this.sessions.refusal(id, mark);
        if (refusal.isEmpty()) {
            this.taken.add(++this.position);
            this.sessions.took(id, mark, this.position);
        }
        return refusal;
    }
}
