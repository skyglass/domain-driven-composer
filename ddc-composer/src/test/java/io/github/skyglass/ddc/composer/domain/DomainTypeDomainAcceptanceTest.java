package io.github.skyglass.ddc.composer.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The glue of {@code domain_type.feature}, on {@link DomainType} itself (ADR-41). */
public class DomainTypeDomainAcceptanceTest {
    private String field;
    private String javaType;
    private String declared;
    private DomainType resolved;
    private DomainRuleViolation refusal;

    @Given("the field {string} of Java type {string} declares no domain type")
    public void aFieldWithoutDeclaredType(final String field, final String javaType) {
        aFieldWithDeclaredType(field, javaType, "");
    }

    @Given("the field {string} of Java type {string} declares the domain type {string}")
    public void aFieldWithDeclaredType(final String field, final String javaType, final String declared) {
        this.field = field;
        this.javaType = javaType;
        this.declared = declared;
        assertThat(this.resolved).isNull();
    }

    // [at -> scn~domain-domain-type_is-inferred-from-its-java-type~1]
    // [at -> scn~domain-domain-type_keeps-a-declared-type-that-fits~1]
    // [at -> scn~domain-domain-type_a-decimal-names-its-precision-and-scale~1]
    // [at -> scn~domain-domain-type_refuses-an-unknown-type~1]
    // [at -> scn~domain-domain-type_refuses-a-type-that-does-not-fit~1]
    // [at -> scn~domain-domain-type_refuses-a-java-type-no-domain-type-stores~1]
    @When("its domain type is resolved")
    public void itsDomainTypeIsResolved() {
        this.refusal = catchThrowableOfType(DomainRuleViolation.class,
                () -> this.resolved = DomainType.of(this.field, this.javaType, this.declared));
    }

    @Then("its domain type is {string}")
    public void itsDomainTypeIs(final String type) {
        assertThat(this.refusal).isNull();
        assertThat(this.resolved).hasToString(type);
    }

    @Then("it is refused with error code {string} naming {string}")
    public void itIsRefused(final String code, final String place) {
        assertThat(this.resolved).isNull();
        assertThat(this.refusal.error().code()).isEqualTo(code);
        assertThat(this.refusal.location()).isEqualTo(place);
        assertThat(this.refusal.getMessage()).contains(place);
    }
}
