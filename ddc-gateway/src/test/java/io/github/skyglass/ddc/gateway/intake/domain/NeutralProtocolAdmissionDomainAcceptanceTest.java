package io.github.skyglass.ddc.gateway.intake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The rules of {@link NeutralProtocolAdmission} ({@code dom~neutral-protocol-admission~1}), on domain objects and
 * without Spring.
 */
public class NeutralProtocolAdmissionDomainAcceptanceTest {
    private final Set<Integer> servedVersions = new TreeSet<>();
    private final Set<String> allowedOrigins = new HashSet<>();
    private Optional<Refusal> refusal;

    @Given("the gateway serves the protocol version {int}")
    public void theGatewayServesTheVersion(final int version) {
        this.servedVersions.add(version);
    }

    @Given("the installation allows the browser origin {string}")
    public void theInstallationAllows(final String origin) {
        this.allowedOrigins.add(origin);
    }

    // [at -> scn~domain-neutral-protocol-admission_admits-a-handshake-without-an-origin~1]
    // [utest -> dsn~websocket-handshake-refuses-browser-origins~1]
    @When("a handshake without an origin is admitted")
    public void aHandshakeWithoutAnOrigin() {
        this.refusal = admission().handshake(Optional.empty());
    }

    // [at -> scn~domain-neutral-protocol-admission_admits-an-allowed-origin~1]
    // [at -> scn~domain-neutral-protocol-admission_refuses-another-origin~1]
    @When("a handshake from {string} is admitted")
    public void aHandshakeFrom(final String origin) {
        this.refusal = admission().handshake(Optional.of(origin));
    }

    // [at -> scn~domain-neutral-protocol-admission_admits-a-served-version~1]
    // [at -> scn~domain-neutral-protocol-admission_refuses-an-unknown-version~1]
    // [utest -> dsn~database-neutral-protocol-over-websocket~1]
    @When("a login with the protocol version {int} is admitted")
    public void aLoginWithTheVersion(final int version) {
        this.refusal = admission().login(version);
    }

    // [at -> scn~domain-neutral-protocol-admission_refuses-a-command-before-the-login~1]
    // [at -> scn~domain-neutral-protocol-admission_admits-the-login-first~1]
    @When("the first message {string} of a session is admitted")
    public void theFirstMessage(final String command) {
        this.refusal = admission().firstMessage(command);
    }

    @Then("the gateway lets it in")
    public void theGatewayLetsItIn() {
        assertThat(this.refusal).isEmpty();
    }

    @Then("it is refused with the error code {string}, whose mitigation names {string}")
    public void itIsRefused(final String code, final String named) {
        assertThat(this.refusal).hasValueSatisfying(refused -> assertThat(refused.message()).startsWith(code + ":")
                .contains(named));
    }

    @Then("it is refused with the error code {string}, whose mitigation names the versions {string}")
    public void itIsRefusedNamingTheVersions(final String code, final String versions) {
        assertThat(this.refusal).hasValueSatisfying(refused -> assertThat(refused.message()).startsWith(code + ":")
                .contains("protocol versions " + versions));
    }

    private NeutralProtocolAdmission admission() {
        return new NeutralProtocolAdmission(this.allowedOrigins, new TreeSet<>(this.servedVersions));
    }
}
