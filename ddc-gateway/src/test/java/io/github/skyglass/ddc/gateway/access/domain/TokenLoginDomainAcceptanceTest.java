package io.github.skyglass.ddc.gateway.access.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The rules of {@link TokenLogin} ({@code dom~token-login~1}), on domain objects and without Spring. */
public class TokenLoginDomainAcceptanceTest {
    private TokenLogin login;
    private Instant now;

    @Given("a client-secret login of role {string} whose token expires at {word}")
    public void aClientSecretLogin(final String role, final String expiry) {
        this.login = new TokenLogin("subject-of-" + role, role, at(expiry), true);
    }

    // [at -> scn~domain-token-login_renews-thirty-seconds-before-the-expiry~1]
    // [at -> scn~domain-token-login_renews-a-short-token-halfway-to-its-expiry~1]
    // [at -> scn~domain-token-login_renews-an-expired-token-now~1]
    @When("it is {word}")
    public void itIs(final String time) {
        this.now = at(time);
    }

    @Then("the gateway renews the token at {word}")
    public void theGatewayRenewsTheTokenAt(final String time) {
        assertThat(this.login.renewalAt(this.now)).isEqualTo(at(time));
    }

    private static Instant at(final String time) {
        return LocalTime.parse(time).atDate(java.time.LocalDate.of(2026, 12, 10)).toInstant(ZoneOffset.UTC);
    }
}
