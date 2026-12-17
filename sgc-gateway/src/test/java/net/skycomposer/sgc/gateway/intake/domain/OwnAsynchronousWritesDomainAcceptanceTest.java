package net.skycomposer.sgc.gateway.intake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.database.spi.StatementKind;

/**
 * The rules of {@link OwnAsynchronousWrites} ({@code dom~own-asynchronous-writes~1}), on domain objects and without
 * Spring.
 */
public class OwnAsynchronousWritesDomainAcceptanceTest {
    private static final String REFERENCE = "rewind-bank";

    private OwnAsynchronousWrites writes = OwnAsynchronousWrites.none();
    private List<OwnAsynchronousWrites.Awaited> awaited;
    private OwnAsynchronousWrites.LateAnswer answer;

    @Given("a session whose asynchronous writes went to {string} at positions {long} and {long} and to {string} at position {long}")
    public void aSessionWhoseWritesWent(final String schema, final long first, final long second, final String other,
            final long position) {
        this.writes = this.writes.committed(awaited(schema, second)).committed(awaited(schema, first))
                .committed(awaited(other, position));
    }

    // [at -> scn~domain-own-asynchronous-writes_a-statement-waits-only-for-the-schemas-it-names~1]
    @When("a statement names the schemas {string}")
    public void aStatementNamesTheSchemas(final String schemas) {
        this.awaited = this.writes.awaitedBy(REFERENCE, Arrays.stream(schemas.split(",")).map(String::trim).toList());
    }

    // [at -> scn~domain-own-asynchronous-writes_forgets-an-applied-schema~1]
    @When("the session saw {string} applied up to position {long}")
    public void theSessionSawItApplied(final String schema, final long position) {
        assertThat(this.writes.applied(awaited(schema, position - 1))).isEqualTo(this.writes);
        this.writes = this.writes.applied(awaited(schema, position));
    }

    // [at -> scn~domain-own-asynchronous-writes_answers-a-late-statement-by-its-kind~1]
    @When("a {string} statement waited too long for {string}")
    public void aStatementWaitedTooLong(final String kind, final String schema) {
        this.answer = OwnAsynchronousWrites.late(StatementKind.valueOf(kind), List.of(awaited(schema, 1)));
    }

    @Then("it waits for {string} up to position {long} only")
    public void itWaitsFor(final String schema, final long position) {
        assertThat(this.awaited).containsExactly(awaited(schema, position));
    }

    @Then("a statement that names {string} waits for nothing")
    public void aStatementWaitsForNothing(final String schema) {
        assertThat(this.writes.awaitedBy(REFERENCE, List.of(schema))).isEmpty();
        assertThat(this.writes.awaitedBy(REFERENCE, List.of("audit"))).hasSize(1);
    }

    @Then("it is answered with {string}")
    public void itIsAnsweredWith(final String expected) {
        final String[] parts = expected.split(" ");
        if ("warning".equals(parts[0])) {
            assertThat(this.answer.refusal()).isEmpty();
            assertThat(this.answer.warning()).hasValueSatisfying(warning -> assertThat(warning).startsWith(parts[1])
                    .contains("transfers"));
        } else {
            assertThat(this.answer.warning()).isEmpty();
            assertThat(this.answer.refusal()).hasValueSatisfying(refusal -> {
                assertThat(refusal.sqlState()).isEqualTo(parts[1]);
                assertThat(refusal.message()).startsWith(parts[2]).contains("transfers");
            });
        }
    }

    private static OwnAsynchronousWrites.Awaited awaited(final String schema, final long position) {
        return new OwnAsynchronousWrites.Awaited(new OwnAsynchronousWrites.Awaited.Log(REFERENCE, schema), position);
    }
}
