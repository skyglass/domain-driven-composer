package io.github.skyglass.ddc.gateway;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executor;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.task.SimpleAsyncTaskExecutorBuilder;
import org.springframework.boot.task.SimpleAsyncTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

/**
 * The one scheduler and the one executor of all background work of the gateway (ADR-55): every job, retry, delay, and
 * asynchronous task, the module listeners of Spring Modulith included, runs on them, on virtual threads with the names
 * below. A stopping application waits for running work up to {@code ddc.gateway.background.shutdown-timeout}. Nothing
 * else creates a thread, an executor, a scheduler, or a timer; {@code BackgroundWorkArchitectureTest} enforces it.
 * Jetty's request threads are configured by {@link RequestThreadsConfiguration}, not created here.
 */
@Configuration(proxyBeanMethods = false)
public class BackgroundWorkConfiguration {
    /** The name prefix of the scheduler's threads. */
    public static final String SCHEDULER_THREADS = "ddc-scheduling-";
    /** The name prefix of the executor's threads. */
    public static final String EXECUTOR_THREADS = "ddc-task-";

    /**
     * @param builder         Spring Boot's builder of the scheduler
     * @param shutdownTimeout how long a stopping application waits for running scheduled work
     * @return the scheduler of every timed task: jobs, retries, delays
     */
    // [impl -> dsn~one-scheduler-one-executor~1]
    @Bean(name = "taskScheduler")
    public SimpleAsyncTaskScheduler taskScheduler(final SimpleAsyncTaskSchedulerBuilder builder,
            @Value("${ddc.gateway.background.shutdown-timeout:30s}") final Duration shutdownTimeout) {
        return builder.threadNamePrefix(SCHEDULER_THREADS).virtualThreads(true).taskTerminationTimeout(shutdownTimeout)
                .build();
    }

    /**
     * @param builder         Spring Boot's builder of the executor
     * @param shutdownTimeout how long a stopping application waits for running tasks
     * @return the executor of every asynchronous task
     */
    // [impl -> dsn~one-scheduler-one-executor~1]
    // "taskExecutor" is the name @Async looks up when more than one executor exists, so module listeners run here too.
    @Bean(name = { "applicationTaskExecutor", "taskExecutor" })
    public SimpleAsyncTaskExecutor applicationTaskExecutor(final SimpleAsyncTaskExecutorBuilder builder,
            @Value("${ddc.gateway.background.shutdown-timeout:30s}") final Duration shutdownTimeout) {
        return builder.threadNamePrefix(EXECUTOR_THREADS).virtualThreads(true).taskTerminationTimeout(shutdownTimeout)
                .build();
    }

    /**
     * @param registry where each job's metrics are registered
     * @return the registry of every periodic job of this instance
     */
    // [impl -> dsn~background-jobs-through-registrars~1]
    @Bean
    public BackgroundJobs backgroundJobs(final MeterRegistry registry) {
        return new BackgroundJobs(Clock.systemUTC(), registry);
    }

    /**
     * @param scheduler the shared scheduler
     * @param executor the shared executor
     * @param jobs the registry of jobs
     * @return the handle on all background work
     */
    @Bean
    public BackgroundWork backgroundWork(@Qualifier("taskScheduler") final TaskScheduler scheduler,
            @Qualifier("applicationTaskExecutor") final Executor executor, final BackgroundJobs jobs) {
        return new BackgroundWork(scheduler, executor, jobs);
    }

    /**
     * @param background the shared scheduler and the registry of jobs
     * @return both registrars of periodic jobs
     */
    // [impl -> dsn~background-jobs-through-registrars~1]
    @Bean
    public SharedSchedulerJobs sharedSchedulerJobs(final BackgroundWork background) {
        return new SharedSchedulerJobs(background);
    }

    /**
     * @param background the shared scheduler, executor, and registry of jobs
     * @param election   the instance group's leadership; without a group the instance leads alone
     * @param registry   where the jobs' alerts are counted
     * @return the registrar of leader jobs
     */
    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    @Bean(destroyMethod = "close")
    public LeaderOnlyJobs leaderOnlyJobs(final BackgroundWork background, final ObjectProvider<LeaderElection> election,
            final MeterRegistry registry) {
        return new LeaderOnlyJobs(background, election.getIfAvailable(LeaderElection::alone), Clock.systemUTC(),
                registry);
    }
}
