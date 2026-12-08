package io.github.skyglass.ddc.composer.bdd.composition.describeaggregateswithannotations.domainschemacompiler;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The glue of {@code domain-schema-compiler}: the developer's annotated sources are built with the composer's
 * annotation processor, which compiles them through {@code DomainSchemaCompilerUseCase}.
 */
public class DomainSchemaCompilerUseCaseAcceptanceTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final DomainSchemaCompilerUseCaseFixture fixture = new DomainSchemaCompilerUseCaseFixture();

    @Given("the class {string} is annotated as aggregate {string} with identity {string} and field {string} of type {string}")
    public void anAnnotatedAggregate(final String className, final String name, final String identity,
            final String field, final String type) {
        this.fixture.aggregate(className, name, "    @AggregateId String " + identity + ";\n    @Field(type = \""
                + type + "\") " + DomainSchemaCompilerUseCaseFixture.javaType(type) + " " + field + ";\n");
    }

    @Given("the record {string} is annotated as domain event {string} version {int} of aggregate {string} on channel {string}")
    public void anAnnotatedEvent(final String className, final String name, final int version, final String aggregate,
            final String channel) {
        this.fixture.event(className, name, version, aggregate, channel);
    }

    @Given("the class {string} is annotated as aggregate {string} without an identity")
    public void anAggregateWithoutIdentity(final String className, final String name) {
        this.fixture.aggregate(className, name, "    @Field String owner;\n");
    }

    @Given("the aggregate {string} has field {string} of a Java type the dialect cannot map")
    public void aFieldOfAnUnsupportedType(final String name, final String field) {
        this.fixture.aggregate(DomainSchemaCompilerUseCaseFixture.className(name), name,
                "    @AggregateId String id;\n    @Field StringBuilder " + field + ";\n");
    }

    // [at -> scn~composition.domain-schema-compiler-compiles-an-annotated-aggregate-into-a-domain-schema~1]
    // [at -> scn~composition.domain-schema-compiler-refuses-an-aggregate-without-identity~1]
    // [at -> scn~composition.domain-schema-compiler-refuses-an-unsupported-field-type~1]
    @When("the developer builds the application")
    public void theDeveloperBuildsTheApplication() {
        this.fixture.build();
    }

    @Then("the domain schema describes aggregate {string} with identity {string} and field {string} of type {string}")
    public void theSchemaDescribesTheAggregate(final String name, final String identity, final String field,
            final String type) {
        assertThat(this.fixture.compilation().errors()).isEmpty();
        final JsonNode aggregate = schema().get("aggregates").get(0);
        assertThat(aggregate.get("name").asString()).isEqualTo(name);
        assertThat(aggregate.get("identity").get("name").asString()).isEqualTo(identity);
        assertThat(aggregate.get("identity").get("type").asString()).isEqualTo("TEXT");
        assertThat(aggregate.get("fields")).hasSize(1);
        assertThat(aggregate.get("fields").get(0).get("name").asString()).isEqualTo(field);
        assertThat(aggregate.get("fields").get(0).get("type").asString()).isEqualTo(type);
    }

    @Then("it describes event {string} version {int} on channel {string}")
    public void itDescribesTheEvent(final String name, final int version, final String channel) {
        final JsonNode event = schema().get("events").get(0);
        assertThat(event.get("name").asString()).isEqualTo(name);
        assertThat(event.get("version").asInt()).isEqualTo(version);
        assertThat(event.get("channels").get(0).asString()).isEqualTo(channel);
        assertThat(schema().get("channels").get(0).asString()).isEqualTo(channel);
    }

    @Then("the build fails with an error that names {string} and asks for one field annotated as identity")
    public void theBuildFailsForTheMissingIdentity(final String className) {
        assertThat(this.fixture.compilation().succeeded()).isFalse();
        assertThat(this.fixture.compilation().schema()).isEmpty();
        assertThat(this.fixture.compilation().errors()).singleElement().asString().startsWith("E-COMP-1: ")
                .contains(className, "exactly one field", "@AggregateId");
    }

    @Then("the build fails with an error that names {string}, its type, and the supported domain types")
    public void theBuildFailsForTheUnsupportedType(final String field) {
        assertThat(this.fixture.compilation().succeeded()).isFalse();
        assertThat(this.fixture.compilation().schema()).isEmpty();
        assertThat(this.fixture.compilation().errors()).singleElement().asString().startsWith("E-COMP-2: ")
                .contains(field, "java.lang.StringBuilder", "TEXT, INTEGER, DECIMAL(p,s), BOOLEAN, TIMESTAMP, UUID, JSON");
    }

    private JsonNode schema() {
        return JSON.readTree(this.fixture.compilation().schema().orElseThrow());
    }
}
