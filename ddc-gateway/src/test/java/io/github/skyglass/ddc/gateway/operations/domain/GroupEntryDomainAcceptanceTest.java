package io.github.skyglass.ddc.gateway.operations.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;

/** The rules of {@link GroupEntry} ({@code dom~group-entry~1}), on domain objects and without Spring. */
public class GroupEntryDomainAcceptanceTest {
    private String kind;
    private String key;
    private byte[] metadata;

    @Given("an entry of kind {string} with key {string} and {int} bytes of metadata")
    public void anEntry(final String kind, final String key, final int size) {
        this.kind = kind;
        this.key = key;
        this.metadata = new byte[size];
    }

    // [at -> scn~domain-group-entry_takes-metadata-up-to-64-kib~1]
    @Then("the entry is taken with its {int} bytes of metadata")
    public void theEntryIsTaken(final int size) {
        assertThat(new GroupEntry(this.kind, this.key, this.metadata).metadata()).hasSize(size);
    }

    // [at -> scn~domain-group-entry_refuses-more-than-64-kib~1]
    @Then("the entry is refused with {string} and a mitigation naming object storage")
    public void theEntryIsRefused(final String code) {
        assertThatThrownBy(() -> new GroupEntry(this.kind, this.key, this.metadata))
                .isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith(code + ":")
                .hasMessageContaining("object storage");
    }
}
