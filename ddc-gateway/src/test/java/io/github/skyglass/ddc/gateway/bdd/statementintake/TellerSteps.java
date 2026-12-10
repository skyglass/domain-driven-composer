package io.github.skyglass.ddc.gateway.bdd.statementintake;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;

/**
 * The teller's role with a password, which the scenarios of {@code client-session-opener} and
 * {@code protocol-session-keeper} share, and which is dropped afterwards.
 */
public class TellerSteps {
    private final TellerDatabase teller = new TellerDatabase();
    private boolean created;

    /** @return the teller's database of this scenario */
    public TellerDatabase teller() {
        return this.teller;
    }

    @Given("the DBA created role {string} with a password")
    public void theDbaCreatedTheTellersRole(final String role) {
        assertThat(role).isEqualTo(TellerDatabase.ROLE);
        this.created = true;
        this.teller.createRole();
    }

    @After(order = 0)
    public void dropTheTellersRole() {
        if (this.created) {
            this.teller.dropAll();
        }
    }
}
