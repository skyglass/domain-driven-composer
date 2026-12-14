package io.github.skyglass.ddc.gateway.bdd.access.clientauthorization.repeatedrefusalalerter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import io.cucumber.java.en.Then;
import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.cucumber.java.en.When;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import io.github.skyglass.ddc.gateway.access.RecordingLog;
import io.github.skyglass.ddc.gateway.access.ScenarioLoginTimer;
import io.github.skyglass.ddc.gateway.access.StandInIdentityProvider;
import io.github.skyglass.ddc.gateway.access.application.service.RepeatedRefusalAlerterUseCase;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;
import io.github.skyglass.ddc.gateway.access.domain.ClientAdmission;
import io.github.skyglass.ddc.gateway.access.domain.PasswordLogins;

/**
 * The glue of {@code repeated-refusal-alerter}: the real token admission refuses a client without the gateway's client
 * role again and again, and the real alerter counts the refusals on a fixed clock.
 */
public class RepeatedRefusalAlerterUseCaseAcceptanceTest {
    private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");

    private final ScenarioLoginTimer timer = new ScenarioLoginTimer(NOW);
    private final StandInIdentityProvider realm = new StandInIdentityProvider(this.timer::now);
    private final List<String> operatorLog = new ArrayList<>();
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final RepeatedRefusalAlerterUseCase alerter = new RepeatedRefusalAlerterUseCase(
            Clock.fixed(NOW, ZoneOffset.UTC), this.registry, new RecordingLog(this.operatorLog));

    // [at -> scn~access.repeated-refusal-alerter-alerts-once-on-repeated-refusals~1]
    @When("client {string} is refused {int} times within a minute")
    public void isRefusedTimesWithinAMinute(final String client, final int times) {
        final TokenLoginAdmitterUseCase admitter = new TokenLoginAdmitterUseCase(this.realm, this.realm,
                PasswordLogins.POSTGRESQL, this.timer, new RecordingLog(new ArrayList<>()), ClientAdmission.ROLE);
        for (int attempt = 0; attempt < times; ++attempt) {
            // as the protocol's inbound adapter does with every refused login (ProtocolTokenLoginsTest)
            if (admitter.admitAccessToken(client, this.realm.accessToken(client,
                    Set.of(StandInIdentityProvider.DATABASE_SCOPE))) instanceof TokenAdmission.Refused) {
                this.alerter.refused(client);
            }
        }
    }

    @Then("the gateway warns once with an error code that names client {string}")
    public void theGatewayWarnsOnce(final String client) {
        assertThat(this.operatorLog).filteredOn(entry -> entry.contains("W-DDC-78")).singleElement().asString()
                .contains(client);
    }

    @Then("the counter {string} is {int}")
    public void theCounterIs(final String name, final int count) {
        assertThat(this.registry.get(name).counter().count()).isEqualTo(count);
    }
}
