package net.skycomposer.sgc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import net.skycomposer.sgc.testsupport.Canary;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class BackgroundJobsTest {
    private static final Instant START = Instant.parse("2026-12-07T12:00:00Z");
    private final MutableClock clock = new MutableClock(START);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final BackgroundJobs jobs = new BackgroundJobs(clock, registry);

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void reportsAJobsRunsAndCountsThem() {
        final BackgroundJobs.Job job = jobs.register("cleanup", BackgroundJobs.Kind.INSTANCE, Duration.ofMinutes(1),
                Duration.ofMinutes(3));
        job.started();
        clock.advance(Duration.ofSeconds(1));
        job.succeeded();
        final BackgroundJobs.Snapshot snapshot = jobs.snapshot("cleanup").orElseThrow();
        assertThat(snapshot.lastStart()).contains(START);
        assertThat(snapshot.lastSuccess()).contains(START.plusSeconds(1));
        assertThat(snapshot.nextDue()).isEqualTo(START.plusSeconds(60));
        assertThat(snapshot.overdue()).isFalse();
        assertThat(registry.get("sgc.gateway.job.runs").tag("job", "cleanup").counter().count()).isEqualTo(1);
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void marksAJobOverdueAfterItsLimitWithoutSuccess() {
        jobs.register("cleanup", BackgroundJobs.Kind.LEADER, Duration.ofMinutes(1), Duration.ofMinutes(3));
        clock.advance(Duration.ofMinutes(4));
        assertThat(jobs.snapshot()).singleElement().satisfies(job -> assertThat(job.overdue()).isTrue());
        assertThat(registry.get("sgc.gateway.job.overdue").tag("job", "cleanup").gauge().value()).isEqualTo(1);
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void keepsOnlyTheTypeOfAFailureNeverItsMessage() {
        try (Canary canary = Canary.watch()) {
            final BackgroundJobs.Job job = jobs.register("cleanup", BackgroundJobs.Kind.INSTANCE,
                    Duration.ofMinutes(1), Duration.ofMinutes(3));
            job.failed(new IllegalStateException("password " + Canary.VALUE));
            final BackgroundJobs.Snapshot snapshot = jobs.snapshot("cleanup").orElseThrow();
            assertThat(snapshot.lastFailure()).contains(START);
            assertThat(snapshot.lastFailureType()).contains(IllegalStateException.class.getName());
            canary.assertAbsent(snapshot, new BackgroundJobsMonitoringConfiguration.JobsEndpoint(jobs).jobs());
            assertThat(registry.get("sgc.gateway.job.failures").tag("job", "cleanup").counter().count()).isEqualTo(1);
        }
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void forgetsAClosedJob() {
        jobs.register("cleanup", BackgroundJobs.Kind.INSTANCE, Duration.ofMinutes(1), Duration.ofMinutes(3)).close();
        assertThat(jobs.snapshot()).isEmpty();
        assertThat(jobs.snapshot("cleanup")).isEmpty();
        assertThat(registry.find("sgc.gateway.job.overdue").tag("job", "cleanup").gauge()).isNull();

        jobs.register("cleanup", BackgroundJobs.Kind.INSTANCE, Duration.ofMinutes(1), Duration.ofMinutes(3));
        assertThat(registry.get("sgc.gateway.job.overdue").tag("job", "cleanup").gauge().value()).isZero();
    }
}
