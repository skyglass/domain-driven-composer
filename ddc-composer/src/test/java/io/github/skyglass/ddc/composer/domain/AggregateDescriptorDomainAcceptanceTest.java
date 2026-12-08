package io.github.skyglass.ddc.composer.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The glue of {@code aggregate_descriptor.feature}, on {@link AggregateDescriptor} itself (ADR-41). */
public class AggregateDescriptorDomainAcceptanceTest {
    private static final DomainType TEXT = new DomainType(DomainType.Kind.TEXT, 0, 0);

    private String className;
    private final List<FieldDescriptor> declared = new ArrayList<>();
    private AggregateDescriptor described;
    private DomainRuleViolation refusal;

    @Given("the class {string} declares the identity {string} and the fields {string}")
    public void aClassWithOneIdentity(final String className, final String identity, final String fields) {
        aClassWithIdentities(className, identity, fields);
    }

    @Given("the class {string} declares no identity and the fields {string}")
    public void aClassWithoutIdentity(final String className, final String fields) {
        aClassWithIdentities(className, "", fields);
    }

    @Given("the class {string} declares the identities {string} and the fields {string}")
    public void aClassWithIdentities(final String className, final String identities, final String fields) {
        this.className = className;
        names(identities).forEach(name -> this.declared.add(new FieldDescriptor(name, TEXT, true)));
        names(fields).forEach(name -> this.declared.add(new FieldDescriptor(name, TEXT, false)));
        assertThat(this.declared.stream().filter(FieldDescriptor::identity)).hasSize(names(identities).size());
    }

    // [at -> scn~domain-aggregate-descriptor_has-exactly-one-identity~1]
    // [at -> scn~domain-aggregate-descriptor_refuses-an-aggregate-without-identity~1]
    // [at -> scn~domain-aggregate-descriptor_refuses-an-aggregate-with-two-identities~1]
    @When("it is described as aggregate {string}")
    public void itIsDescribed(final String name) {
        this.refusal = catchThrowableOfType(DomainRuleViolation.class,
                () -> this.described = AggregateDescriptor.describe(this.className, name, this.declared));
    }

    @Then("aggregate {string} has the identity {string} and the fields {string}")
    public void theAggregateHasItsIdentity(final String name, final String identity, final String fields) {
        assertThat(this.refusal).isNull();
        assertThat(this.described.name()).isEqualTo(name);
        assertThat(this.described.identity().name()).isEqualTo(identity);
        assertThat(this.described.fields()).extracting(FieldDescriptor::name).containsExactlyElementsOf(names(fields));
    }

    @Then("the description is refused with error code {string} naming {string}")
    public void theDescriptionIsRefused(final String code, final String place) {
        assertThat(this.described).isNull();
        assertThat(this.refusal.error().code()).isEqualTo(code);
        assertThat(this.refusal.location()).isEqualTo(place);
        assertThat(this.refusal.getMessage()).contains(place, "@AggregateId");
    }

    private static List<String> names(final String list) {
        return list.isBlank() ? List.of() : Arrays.stream(list.split(",")).map(String::strip).toList();
    }
}
