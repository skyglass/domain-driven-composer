package io.github.skyglass.ddc.gateway.access.application.service;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.access.domain.RepeatedRefusals;

/**
 * Alerts once when one client is refused again and again within a minute, as a guessed password or a disabled
 * client that keeps retrying would be: the operator learns which client, the client learns nothing more.
 */
@ApplicationService
public class RepeatedRefusalAlerterUseCase {
    /** How many refusals of one client within {@link #WINDOW} raise the alert. */
    public static final int THRESHOLD = 20;
    /** How long a refusal counts. */
    public static final Duration WINDOW = Duration.ofMinutes(1);

    private final RepeatedRefusals refusals = new RepeatedRefusals(THRESHOLD, WINDOW);
    private final Clock clock;
    private final Counter alerts;
    private final Logger log;

    /**
     * @param clock    the clock of the refusals
     * @param registry where the alert is counted
     * @param log      where the alert is written
     */
    public RepeatedRefusalAlerterUseCase(final Clock clock, final MeterRegistry registry, final Logger log) {
        this.clock = clock;
        this.alerts = Counter.builder("ddc.gateway.login.repeated-refusals")
                .description("Clients refused at least " + THRESHOLD + " times within a minute").register(registry);
        this.log = log;
    }

    /** @param client the client the gateway refused */
    // [impl -> dsn~postgresql-authorizes-keycloak-admits~1]
    public void refused(final String client) {
        if (this.refusals.refused(client, this.clock.instant())) {
            this.alerts.increment();
            this.log.log(Level.WARNING, ErrorMessage.warning("W-DDC-78")
                    .message("The gateway refused client {{client}} {{count}} times within a minute.", client,
                            THRESHOLD)
                    .mitigation("Check whether the client's password or secret is wrong, or whether its account was "
                            + "disabled or lost ddc-gateway-client, and whether someone guesses its password.")
                    .toString());
        }
    }
}
