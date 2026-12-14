package io.github.skyglass.ddc.gateway.access.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The rules of {@link ClientAdmission}, on the domain class alone (ADR-41). */
public class ClientAdmissionDomainAcceptanceTest {
    private ClientAdmission admission;
    private boolean admitted;
    private Throwable refusal;

    @Given("the admission {string}")
    public void theAdmission(final String setting) {
        this.admission = ClientAdmission.of(setting);
    }

    // [at -> scn~domain-client-admission_admits-an-enabled-account-with-the-role~1]
    // [at -> scn~domain-client-admission_refuses-an-account-without-the-role~1]
    // [at -> scn~domain-client-admission_refuses-a-disabled-account~1]
    // [at -> scn~domain-client-admission_admits-everyone-without-admission~1]
    @When("an/a {word} account with the roles {string} logs in")
    public void anAccountLogsIn(final String state, final String roles) {
        final Set<String> names = Arrays.stream(roles.split(",")).map(String::strip).filter(role -> !role.isEmpty())
                .collect(Collectors.toSet());
        this.admitted = this.admission.admits("enabled".equals(state), names);
    }

    @Then("the account is admitted")
    public void theAccountIsAdmitted() {
        assertThat(this.admitted).isTrue();
    }

    @Then("the account is refused")
    public void theAccountIsRefused() {
        assertThat(this.admitted).isFalse();
    }

    // [at -> scn~domain-client-admission_refuses-an-unknown-setting~1]
    @When("the admission is configured as {string}")
    public void theAdmissionIsConfiguredAs(final String setting) {
        this.refusal = catchThrowable(() -> ClientAdmission.of(setting));
    }

    @Then("the setting is refused with the error code {string}")
    public void theSettingIsRefused(final String code) {
        assertThat(this.refusal).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(code);
    }
}
