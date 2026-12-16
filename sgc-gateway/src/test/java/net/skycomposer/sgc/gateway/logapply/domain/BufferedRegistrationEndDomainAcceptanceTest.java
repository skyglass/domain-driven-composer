package net.skycomposer.sgc.gateway.logapply.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The rules of {@link BufferedRegistrationEnd} ({@code dom~buffered-registration-end~1}), on domain objects and
 * without Spring.
 */
public class BufferedRegistrationEndDomainAcceptanceTest {
    private String reference;
    private String schema;
    private boolean usable;
    private Optional<BufferedRegistrationEnd> end;

    @Given("the apply login cannot use schema {string} of reference {string}")
    public void theApplyLoginCannotUse(final String schema, final String reference) {
        this.schema = schema;
        this.reference = reference;
        this.usable = false;
    }

    @Given("the apply login may use schema {string} of reference {string}")
    public void theApplyLoginMayUse(final String schema, final String reference) {
        this.schema = schema;
        this.reference = reference;
        this.usable = true;
    }

    // [at -> scn~domain-buffered-registration-end_ends-once-the-log-of-an-unusable-schema-is-applied~1]
    // [at -> scn~domain-buffered-registration-end_waits-for-unapplied-transactions~1]
    // [at -> scn~domain-buffered-registration-end_keeps-a-usable-schema~1]
    @When("its applied position is {long} and its log's last position is {long}")
    public void itsPositions(final long applied, final long last) {
        this.end = BufferedRegistrationEnd.decide(this.reference, this.schema, this.usable, applied, last);
    }

    @Then("its registration ends with warning code {string} naming {string} and {string}")
    public void itsRegistrationEnds(final String code, final String schema, final String reference) {
        assertThat(this.end).contains(new BufferedRegistrationEnd(reference, schema));
        assertThat(this.end.orElseThrow().warning()).startsWith(code + ":").contains("'" + schema + "'",
                "'" + reference + "'");
    }

    @Then("its registration stays")
    public void itsRegistrationStays() {
        assertThat(this.end).isEmpty();
    }
}
