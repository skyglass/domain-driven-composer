package io.github.skyglass.ddc.gateway.access;

import java.time.Duration;
import java.time.Instant;

import io.github.skyglass.ddc.identity.spi.IdentityProvider;

/** The stand-in of the scenarios answers as the identity provider contract asks. */
class StandInIdentityProviderContractTest extends IdentityProviderContractTest {
    private static final Instant START = Instant.parse("2026-12-10T12:00:00Z");
    private Duration ahead = Duration.ZERO;
    private final StandInIdentityProvider realm = new StandInIdentityProvider(() -> START.plus(this.ahead));

    @Override
    protected IdentityProvider provider(final Duration later) {
        this.ahead = later;
        return this.realm;
    }

    @Override
    protected String secret() {
        return this.realm.secretOf(CLIENT);
    }

    @Override
    protected Instant now() {
        return START;
    }

    @Override
    protected String refreshToken() {
        this.realm.grant("ben", "ddc-gateway-client");
        return this.realm.refreshToken("ben");
    }
}
