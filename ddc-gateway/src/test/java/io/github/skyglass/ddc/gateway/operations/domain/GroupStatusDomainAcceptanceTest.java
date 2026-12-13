package io.github.skyglass.ddc.gateway.operations.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;

/** The rules of {@link GroupStatus} ({@code dom~group-status~1}), on domain objects and without Spring. */
public class GroupStatusDomainAcceptanceTest {
    private static final List<String> PEERS = List.of("gw-1", "gw-2", "gw-3");
    private GroupStatus status;

    @Given("instance {string} is a {string} that knows leader {string} in term {long}")
    public void anInstanceThatKnowsALeader(final String peer, final String role, final String leader, final long term) {
        this.status = new GroupStatus(peer, leader, term, PEERS, PeerRole.valueOf(role));
    }

    @Given("instance {string} is a {string} that knows no leader in term {long}")
    public void anInstanceThatKnowsNoLeader(final String peer, final String role, final long term) {
        this.status = new GroupStatus(peer, null, term, PEERS, PeerRole.valueOf(role));
    }

    // [at -> scn~domain-group-status_is-ready-while-it-knows-a-leader~1]
    // [at -> scn~domain-group-status_leads-when-it-is-the-leader~1]
    @Then("the instance is ready")
    public void theInstanceIsReady() {
        assertThat(this.status.ready()).isTrue();
    }

    // [at -> scn~domain-group-status_is-not-ready-without-a-leader~1]
    // [at -> scn~domain-group-status_a-stopped-peer-is-not-ready~1]
    @Then("the instance is not ready")
    public void theInstanceIsNotReady() {
        assertThat(this.status.ready()).isFalse();
    }

    @Then("the instance leads")
    public void theInstanceLeads() {
        assertThat(this.status.leads()).isTrue();
    }

    @Then("the instance does not lead")
    public void theInstanceDoesNotLead() {
        assertThat(this.status.leads()).isFalse();
    }
}
