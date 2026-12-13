package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.boot.task.SimpleAsyncTaskExecutorBuilder;
import org.springframework.boot.task.SimpleAsyncTaskSchedulerBuilder;

class BackgroundWorkConfigurationTest {
    private final BackgroundWorkConfiguration configuration = new BackgroundWorkConfiguration();

    // [utest -> dsn~one-scheduler-one-executor~1]
    @Test
    void theSchedulerRunsOnNamedVirtualThreads() throws Exception {
        final var scheduler = configuration.taskScheduler(new SimpleAsyncTaskSchedulerBuilder(), Duration.ofSeconds(1));
        try {
            final CompletableFuture<Thread> ran = new CompletableFuture<>();
            scheduler.schedule(() -> ran.complete(Thread.currentThread()), java.time.Instant.now());
            final Thread thread = ran.get(5, TimeUnit.SECONDS);
            assertThat(thread.isVirtual()).isTrue();
            assertThat(thread.getName()).startsWith(BackgroundWorkConfiguration.SCHEDULER_THREADS);
        } finally {
            scheduler.close();
        }
    }

    // [utest -> dsn~one-scheduler-one-executor~1]
    @Test
    void theExecutorRunsOnNamedVirtualThreads() throws Exception {
        final var executor = configuration.applicationTaskExecutor(new SimpleAsyncTaskExecutorBuilder(),
                Duration.ofSeconds(1));
        try {
            final CompletableFuture<Thread> ran = new CompletableFuture<>();
            executor.execute(() -> ran.complete(Thread.currentThread()));
            final Thread thread = ran.get(5, TimeUnit.SECONDS);
            assertThat(thread.isVirtual()).isTrue();
            assertThat(thread.getName()).startsWith(BackgroundWorkConfiguration.EXECUTOR_THREADS);
        } finally {
            executor.close();
        }
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void wiresTheRegistrarsToTheSharedSchedulerAndTheRegistry() {
        final var jobs = configuration.backgroundJobs(new SimpleMeterRegistry());
        final var scheduler = new SimpleAsyncTaskScheduler();
        final var executor = new SimpleAsyncTaskExecutor();
        final BackgroundWork background = configuration.backgroundWork(scheduler, executor, jobs);
        assertThat(background.scheduler()).isSameAs(scheduler);
        assertThat(background.executor()).isSameAs(executor);
        assertThat(background.jobs()).isSameAs(jobs);
        assertThat(configuration.sharedSchedulerJobs(background)).isInstanceOf(InstanceJobRegistrar.class);
        try (LeaderOnlyJobs leaderJobs = configuration.leaderOnlyJobs(background,
                new StaticListableBeanFactory().getBeanProvider(LeaderElection.class), new SimpleMeterRegistry())) {
            assertThat(leaderJobs).isInstanceOf(LeaderJobRegistrar.class);
        }
    }
}
