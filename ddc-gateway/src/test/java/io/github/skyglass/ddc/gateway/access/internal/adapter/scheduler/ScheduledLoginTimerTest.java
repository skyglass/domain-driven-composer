package io.github.skyglass.ddc.gateway.access.internal.adapter.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

import io.github.skyglass.ddc.gateway.BackgroundJobs;
import io.github.skyglass.ddc.gateway.BackgroundWork;

class ScheduledLoginTimerTest {
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

    @Test
    void runsTheTaskOnTheSharedExecutorAtItsTimeAndCancelsIt() {
        final TaskScheduler scheduler = mock(TaskScheduler.class);
        final ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(scheduler).schedule(any(Runnable.class), eq(NOW.plusSeconds(5)));
        final List<String> ran = new ArrayList<>();
        final ScheduledLoginTimer timer = new ScheduledLoginTimer(new BackgroundWork(scheduler, Runnable::run,
                mock(BackgroundJobs.class)), Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(timer.now()).isEqualTo(NOW);
        final Runnable cancel = timer.at(NOW.plusSeconds(5), () -> ran.add("expired"));
        final ArgumentCaptor<Runnable> scheduled = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).schedule(scheduled.capture(), eq(NOW.plusSeconds(5)));
        scheduled.getValue().run();
        assertThat(ran).containsExactly("expired");
        cancel.run();
        verify(future).cancel(false);
    }

    @Test
    void tellsTheTimeOfTheSystemClockInSpring() {
        final Instant before = Instant.now();
        final ScheduledLoginTimer timer = new ScheduledLoginTimer(new BackgroundWork(mock(TaskScheduler.class),
                Runnable::run, mock(BackgroundJobs.class)));
        assertThat(timer.now()).isBetween(before, Instant.now());
    }
}
