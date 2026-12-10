package io.github.skyglass.ddc.gateway.access.internal.adapter.scheduler;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ScheduledFuture;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.BackgroundWork;
import io.github.skyglass.ddc.gateway.access.application.port.LoginTimer;

/**
 * The time of token logins on the instance's shared scheduler (ADR-158); the work itself, which may call the identity
 * provider, runs on the shared executor, so the scheduler's thread never waits.
 */
@SecondaryAdapter
@Component
class ScheduledLoginTimer implements LoginTimer {
    private final BackgroundWork background;
    private final Clock clock;

    @Autowired
    ScheduledLoginTimer(final BackgroundWork background) {
        this(background, Clock.systemUTC());
    }

    ScheduledLoginTimer(final BackgroundWork background, final Clock clock) {
        this.background = background;
        this.clock = clock;
    }

    @Override
    public Instant now() {
        return this.clock.instant();
    }

    @Override
    public Runnable at(final Instant at, final Runnable task) {
        final ScheduledFuture<?> scheduled = this.background.scheduler()
                .schedule(() -> this.background.executor().execute(task), at);
        return () -> scheduled.cancel(false);
    }
}
