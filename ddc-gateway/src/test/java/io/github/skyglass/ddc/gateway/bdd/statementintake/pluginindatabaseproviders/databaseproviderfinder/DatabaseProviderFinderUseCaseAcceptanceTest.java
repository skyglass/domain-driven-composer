package io.github.skyglass.ddc.gateway.bdd.statementintake.pluginindatabaseproviders.databaseproviderfinder;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin.InstalledProviders;

/**
 * The glue of {@code database-provider-finder}: providers are installed beside an instance as jars of their own, and
 * the instance starts with them and its references, as an operator would install and start it.
 */
public class DatabaseProviderFinderUseCaseAcceptanceTest {
    private final Map<String, ReferenceDatabase> references = new TreeMap<>();
    private InstalledProviders installed;
    private InstalledProviders.Instance instance;
    private IllegalStateException refusal;

    private InstalledProviders installed() throws java.io.IOException {
        if (this.installed == null) {
            this.installed = new InstalledProviders();
            this.references.put("rewind-bank", new ReferenceDatabase("rewind-bank", "db.bank", 5432, "bank",
                    "postgresql"));
        }
        return this.installed;
    }

    @After
    public void removeTheJars() throws Exception {
        if (this.installed != null) {
            this.installed.close();
        }
    }

    @Given("the providers {string} and {string} are installed")
    public void theProvidersAreInstalled(final String postgresql, final String test) throws java.io.IOException {
        assertThat(List.of(postgresql, test)).containsExactly("postgresql", "test");
        installed().installTheTestProvider();
    }

    @Given("the provider {string} is installed")
    public void theProviderIsInstalled(final String postgresql) {
        assertThat(postgresql).isEqualTo("postgresql");
    }

    @Given("reference {string} is at {string}")
    public void referenceIsAt(final String reference, final String url) {
        final URI address = URI.create(url);
        this.references.put(reference, new ReferenceDatabase(reference, address.getHost(), 5432,
                address.getPath().substring(1), address.getScheme()));
    }

    @Given("two installed providers are both named {string}")
    public void twoInstalledProvidersAreBothNamed(final String postgresql) throws java.io.IOException {
        assertThat(postgresql).isEqualTo("postgresql");
        installed().installASecondPostgresqlProvider();
    }

    @Given("an installed provider fails to load")
    public void anInstalledProviderFailsToLoad() throws java.io.IOException {
        installed().installABrokenProvider();
    }

    // [at -> scn~statement-intake.database-provider-finder-shows-the-providers-in-readiness~1]
    // [at -> scn~statement-intake.database-provider-finder-refuses-a-reference-whose-provider-is-missing~1]
    // [at -> scn~statement-intake.database-provider-finder-refuses-two-providers-of-one-name~1]
    // [at -> scn~statement-intake.database-provider-finder-refuses-a-provider-that-cannot-be-loaded~1]
    @When("the instance starts")
    public void theInstanceStarts() throws java.io.IOException {
        try {
            this.instance = installed().start(this.references);
        } catch (final IllegalStateException exception) {
            this.refusal = exception;
        }
    }

    @Then("its readiness lists the providers {string} and {string}")
    public void itsReadinessListsTheProviders(final String first, final String second) {
        assertThat(this.refusal).isNull();
        assertThat(this.instance.readiness()).containsEntry("providers", List.of(first, second));
    }

    @Then("it refuses to start with an error code naming reference {string} and provider {string}, and a mitigation "
            + "to install the provider or correct the address")
    public void itRefusesAMissingProvider(final String reference, final String provider) {
        assertRefused("E-DDC-49").contains("'" + reference + "'", "'" + provider + "'",
                "Put the provider's jar on the gateway's class path", "ddc.gateway.references." + reference + ".url");
    }

    @Then("it refuses to start with an error code naming provider {string} and both providers, and a mitigation to "
            + "remove one of them")
    public void itRefusesTwoProvidersOfOneName(final String provider) {
        assertRefused("E-DDC-48").contains("'" + provider + "'", "PostgresqlDatabaseProvider", "SecondPostgresql",
                "second-postgresql-provider.jar", "Remove one of them");
    }

    @Then("it refuses to start with an error code naming the provider's reason, and a mitigation to replace its jar")
    public void itRefusesAProviderThatCannotBeLoaded() {
        assertRefused("E-DDC-47").contains("com.example.MissingDatabaseProvider", "Replace the provider's jar");
    }

    private org.assertj.core.api.AbstractStringAssert<?> assertRefused(final String code) {
        assertThat(this.instance).isNull();
        return assertThat(this.refusal.getMessage()).startsWith(code + ":");
    }
}
