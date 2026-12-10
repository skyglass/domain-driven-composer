package io.github.skyglass.ddc.gateway.intake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The rules of {@link DatabaseProviderCatalog} ({@code dom~database-provider-catalog~1}), on domain objects and without
 * Spring: the glue lists what was found and the references, as the loader and the settings do.
 */
public class DatabaseProviderCatalogDomainAcceptanceTest {
    private final List<ProviderDiscovery> discoveries = new ArrayList<>();
    private final List<ReferenceDatabase> references = new ArrayList<>();
    private DatabaseProviderCatalog catalog;
    private IllegalStateException refusal;

    @Given("the providers {string} and {string} are found")
    public void theProvidersAreFound(final String first, final String second) {
        this.discoveries.add(new ProviderDiscovery.Found(first, "com.example.First in first.jar"));
        this.discoveries.add(new ProviderDiscovery.Found(second, "com.example.Second in second.jar"));
    }

    @Given("a provider cannot be loaded because {string}")
    public void aProviderCannotBeLoaded(final String reason) {
        this.discoveries.add(new ProviderDiscovery.Broken(reason));
    }

    @Given("reference {string} names provider {string}")
    public void referenceNamesProvider(final String reference, final String provider) {
        this.references.add(new ReferenceDatabase(reference, "db.bank", 5432, "bank", provider));
    }

    // [at -> scn~domain-database-provider-catalog_lists-the-providers-found~1]
    // [at -> scn~domain-database-provider-catalog_refuses-a-provider-that-cannot-be-loaded~1]
    // [at -> scn~domain-database-provider-catalog_refuses-two-providers-of-one-name~1]
    // [at -> scn~domain-database-provider-catalog_refuses-a-reference-whose-provider-is-missing~1]
    @When("the catalog decides")
    public void theCatalogDecides() {
        try {
            this.catalog = DatabaseProviderCatalog.decide(this.discoveries, this.references);
        } catch (final IllegalStateException exception) {
            this.refusal = exception;
        }
    }

    @Then("it lists the providers {string} and {string}")
    public void itListsTheProviders(final String first, final String second) {
        assertThat(this.refusal).isNull();
        assertThat(this.catalog.names()).containsExactly(first, second);
    }

    @Then("it refuses with {string} naming {string}")
    public void itRefusesWith(final String code, final String named) {
        assertThat(this.catalog).isNull();
        assertThat(this.refusal.getMessage()).startsWith(code + ":").contains(named).contains("class path");
    }
}
