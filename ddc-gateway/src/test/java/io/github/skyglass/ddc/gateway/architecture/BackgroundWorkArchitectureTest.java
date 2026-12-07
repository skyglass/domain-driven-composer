package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;

import io.github.skyglass.ddc.gateway.BackgroundWorkConfiguration;
import io.github.skyglass.fixtures.background.CommonPool;
import io.github.skyglass.fixtures.background.OwnExecutor;
import io.github.skyglass.fixtures.background.OwnAsync;
import io.github.skyglass.fixtures.background.OwnScheduling;
import io.github.skyglass.fixtures.background.OwnThread;

/**
 * All background work runs on the one scheduler and executor of {@link BackgroundWorkConfiguration} (ADR-55). No other
 * production class creates a thread, an executor, a scheduler, or a timer, starts work on the JDK's common pool, or
 * schedules with Spring's annotations. Jetty's request threads are configured, not created as background work.
 */
class BackgroundWorkArchitectureTest {
    private static final Set<String> THREAD_STARTERS = Set.of("ofPlatform", "ofVirtual", "startVirtualThread");
    private static final Set<String> COMMON_POOL_METHODS = Set.of("runAsync", "supplyAsync", "delayedExecutor");
    private static final Set<String> FORBIDDEN_CONSTRUCTED = Set.of("java.lang.Thread", "java.util.Timer",
            "java.util.concurrent.ThreadPoolExecutor", "java.util.concurrent.ScheduledThreadPoolExecutor",
            "java.util.concurrent.ForkJoinPool", "org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler",
            "org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor",
            "org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler",
            "org.springframework.core.task.SimpleAsyncTaskExecutor");

    private static final DescribedPredicate<JavaAccess<?>> CREATES_BACKGROUND_WORK = DescribedPredicate.describe(
            "creates a thread, an executor, a scheduler, or a timer, or uses the common pool", access -> {
                final String owner = access.getTargetOwner().getFullName();
                final String name = access.getName();
                return "java.util.concurrent.Executors".equals(owner)
                        || "java.lang.Thread".equals(owner) && THREAD_STARTERS.contains(name)
                        || "<init>".equals(name) && FORBIDDEN_CONSTRUCTED.contains(owner)
                        || "java.util.concurrent.CompletableFuture".equals(owner) && COMMON_POOL_METHODS.contains(name)
                                && !access.getTarget().getDescription().contains("Executor");
            });

    static final ArchRule NO_OWN_BACKGROUND_WORK = CompositeArchRule
            .of(noClasses().that().doNotBelongToAnyOf(BackgroundWorkConfiguration.class).should()
                    .accessTargetWhere(CREATES_BACKGROUND_WORK)
                    .because("ADR-55: all background work runs on the shared scheduler and executor"))
            .and(noMethods().should().beAnnotatedWith("org.springframework.scheduling.annotation.Scheduled")
                    .orShould().beAnnotatedWith("org.springframework.scheduling.annotation.Async")
                    .because("ADR-55: recurring work is a job on the shared scheduler (ADR-29)"))
            .and(noClasses().should().beAnnotatedWith("org.springframework.scheduling.annotation.EnableScheduling")
                    .orShould().beAnnotatedWith("org.springframework.scheduling.annotation.EnableAsync"))
            .allowEmptyShould(true);

    // [utest -> dsn~one-scheduler-one-executor~1]
    @Test
    void noProductionClassCreatesBackgroundWorkOfItsOwn() {
        NO_OWN_BACKGROUND_WORK.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~one-scheduler-one-executor~1]
    @Test
    void detectsEachForbiddenConstruct() {
        for (final Class<?> type : new Class<?>[] { OwnThread.class, OwnExecutor.class, CommonPool.class,
                OwnScheduling.class,
                OwnAsync.class }) {
            final var classes = new ClassFileImporter().importClasses(type);
            assertThatThrownBy(() -> NO_OWN_BACKGROUND_WORK.check(classes))
                    .as(type.getSimpleName()).isInstanceOf(AssertionError.class);
        }
    }
}
