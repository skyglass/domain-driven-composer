package net.skycomposer.sgc.gateway.logapply.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import net.skycomposer.sgc.gateway.DeadLetterNotices;

/**
 * The rules of {@link WriteDeadline} ({@code dom~write-deadline~1}), on domain objects and without Spring.
 */
public class WriteDeadlineDomainAcceptanceTest {
    private static final Instant DAY = Instant.parse("2026-12-18T00:00:00Z");

    private Instant accepted;
    private Optional<Duration> duration;
    private Optional<String> deadLetter;

    @Given("a write accepted at {word} with the deadline {string}")
    public void aWriteAcceptedAt(final String time, final String deadline) {
        this.accepted = at(time);
        this.duration = deadline.isBlank() ? Optional.empty()
                : Optional.of(Duration.ofSeconds(Long.parseLong(deadline.replace(" s", "").strip())));
    }

    // [at -> scn~domain-write-deadline_passes-after-the-acceptance-time-plus-the-duration~1]
    @When("the apply starts at {word}")
    public void theApplyStartsAt(final String time) {
        this.deadLetter = new WriteDeadline("t-1", this.duration.map(this.accepted::plus)).passed(at(time));
    }

    @Then("the write is applied")
    public void theWriteIsApplied() {
        assertThat(this.deadLetter).isEmpty();
    }

    @Then("the write is kept as a dead letter with SQLSTATE {string} and error code {string}")
    public void theWriteIsKeptAsADeadLetter(final String sqlState, final String code) {
        assertThat(sqlState).isEqualTo(DeadLetterNotices.DEADLINE_SQLSTATE);
        assertThat(this.deadLetter).hasValueSatisfying(message -> assertThat(message).startsWith(code)
                .contains("t-1"));
    }

    private static Instant at(final String time) {
        return LocalTime.parse(time).atDate(DAY.atOffset(ZoneOffset.UTC).toLocalDate()).toInstant(ZoneOffset.UTC);
    }
}
