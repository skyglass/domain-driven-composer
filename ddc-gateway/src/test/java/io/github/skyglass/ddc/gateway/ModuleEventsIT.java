package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Module events on the shared database (ADR-134): delivered once after the commit, retried by policy, kept as a FAILED
 * publication after the last attempt, resubmitted, and delivered after a restart; a redelivered or resent event has its
 * effect once (ADR-115 to ADR-118). Each test uses events of its own, so the tests share the registry.
 */
@SpringBootTest(properties = { "ddc.gateway.module-events.retry.max-retries=2",
        "ddc.gateway.module-events.retry.delay=10ms", "ddc.gateway.module-events.retry.max-delay=50ms" })
class ModuleEventsIT {
    private static final Duration DELIVERY = Duration.ofSeconds(10);

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private FailedEventPublications failedPublications;

    @Autowired
    private IncompleteEventPublications incompletePublications;

    @DynamicPropertySource
    static void configurationDatabase(final DynamicPropertyRegistry registry) {
        final var database = SharedTestDatabase.container();
        registry.add("spring.datasource.url", database::getJdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
    }

    @BeforeEach
    void effectTable() {
        jdbc.sql("CREATE TABLE IF NOT EXISTS ddc." + CountingListener.EFFECTS
                + " (event_id UUID NOT NULL, effect_id BIGSERIAL PRIMARY KEY)").update();
    }

    // [itest -> dsn~module-events-in-the-publication-registry~1]
    @Test
    void deliversAnEventOnceAfterItsTransactionCommits() {
        final var event = new TestModuleEvent(UUID.randomUUID(), 0);
        transactions.executeWithoutResult(status -> {
            events.publishEvent(event);
            assertThat(effects(event)).as("no delivery before the commit").isZero();
        });
        await().atMost(DELIVERY).until(() -> isCompleted(event));
        assertThat(effects(event)).isEqualTo(1);
        assertThat(CountingListener.THREADS).as("ADR-55: listeners run on the shared executor")
                .allMatch(thread -> thread.startsWith("ddc-task-"));
    }

    // [itest -> dsn~module-events-in-the-publication-registry~1]
    @Test
    void deliversNoEventOfARolledBackTransaction() {
        final var event = new TestModuleEvent(UUID.randomUUID(), 0);
        transactions.executeWithoutResult(status -> {
            events.publishEvent(event);
            status.setRollbackOnly();
        });
        assertThat(publications(event)).isZero();
        assertThat(effects(event)).isZero();
    }

    // [itest -> dsn~module-events-in-the-publication-registry~1]
    @Test
    void retriesAFailingListenerByItsPolicyAndSucceeds() {
        final var event = new TestModuleEvent(UUID.randomUUID(), 2);
        transactions.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(DELIVERY).until(() -> isCompleted(event));
        assertThat(CountingListener.attempts(event)).isEqualTo(3);
        assertThat(effects(event)).isEqualTo(1);
    }

    // [itest -> dsn~module-events-in-the-publication-registry~1]
    @Test
    void keepsTheEventAsAFailedPublicationAfterTheLastAttemptAndDeliversItWhenResubmitted() {
        final var event = new TestModuleEvent(UUID.randomUUID(), 3);
        transactions.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(DELIVERY).until(() -> "FAILED".equals(status(event)));
        assertThat(CountingListener.attempts(event)).isEqualTo(3);
        assertThat(effects(event)).isZero();

        failedPublications.resubmit(ResubmissionOptions.defaults().withFilter(publication -> event
                .equals(publication.getEvent())));
        await().atMost(DELIVERY).until(() -> isCompleted(event));
        assertThat(effects(event)).isEqualTo(1);
    }

    // [itest -> dsn~module-events-in-the-publication-registry~1]
    @Test
    void hasTheEffectOfAResentEventOnce() {
        final var event = new TestModuleEvent(UUID.randomUUID(), 0);
        // A resend is a new object with the same ID: Spring Modulith tracks a publication in progress by the event
        // instance, so publishing one instance twice would make the two deliveries share one registry entry.
        final var resent = new TestModuleEvent(event.eventId(), 0);
        transactions.executeWithoutResult(status -> events.publishEvent(event));
        transactions.executeWithoutResult(status -> events.publishEvent(resent));
        await().atMost(DELIVERY).until(() -> completedPublications(event) == 2);
        assertThat(effects(event)).isEqualTo(1);
    }

    // [itest -> dsn~module-events-in-the-publication-registry~1]
    @Test
    void hasTheEffectOfARedeliveredEventOnce() {
        final var event = new TestModuleEvent(UUID.randomUUID(), 0);
        transactions.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(DELIVERY).until(() -> isCompleted(event));
        // The effect committed, but the completion was lost, as when an instance stops between the two.
        jdbc.sql("UPDATE ddc.event_publication SET completion_date = NULL, status = 'PUBLISHED' "
                + "WHERE serialized_event LIKE ?").param("%" + event.eventId() + "%").update();

        incompletePublications.resubmitIncompletePublications(publication -> event.equals(publication.getEvent()));
        await().atMost(DELIVERY).until(() -> isCompleted(event));
        assertThat(CountingListener.attempts(event)).isEqualTo(2);
        assertThat(effects(event)).isEqualTo(1);
    }

    /**
     * An instance that stops before it delivers an event leaves the publication incomplete; the next instance that
     * starts delivers it. It starts a second gateway, so it is Slow.
     */
    // [itest -> dsn~module-events-in-the-publication-registry~1]
    @Tag("Slow")
    @Test
    void deliversAnEventLeftIncompleteAfterARestart() {
        final var event = new TestModuleEvent(UUID.randomUUID(), 0);
        transactions.executeWithoutResult(status -> events.publishEvent(event));
        await().atMost(DELIVERY).until(() -> isCompleted(event));
        jdbc.sql("UPDATE ddc.event_publication SET completion_date = NULL, status = 'PROCESSING' "
                + "WHERE serialized_event LIKE ?").param("%" + event.eventId() + "%").update();

        try (ConfigurableApplicationContext restarted = restartedGateway()) {
            assertThat(restarted.isActive()).isTrue();
            await().atMost(DELIVERY).until(() -> isCompleted(event));
        }
        assertThat(effects(event)).isEqualTo(1);
    }

    private ConfigurableApplicationContext restartedGateway() {
        final var database = SharedTestDatabase.container();
        final SpringApplication application = new SpringApplicationBuilder(GatewayApplication.class,
                ListenerConfiguration.class).build();
        return application.run("--server.port=0", "--spring.datasource.url=" + database.getJdbcUrl(),
                "--spring.datasource.username=" + database.getUsername(),
                "--spring.datasource.password=" + database.getPassword());
    }

    private boolean isCompleted(final TestModuleEvent event) {
        return completedPublications(event) > 0 && publications(event) == completedPublications(event);
    }

    private long publications(final TestModuleEvent event) {
        return jdbc.sql("SELECT count(*) FROM ddc.event_publication WHERE serialized_event LIKE ?")
                .param("%" + event.eventId() + "%").query(Long.class).single();
    }

    private long completedPublications(final TestModuleEvent event) {
        return jdbc.sql("SELECT count(*) FROM ddc.event_publication WHERE serialized_event LIKE ? "
                + "AND completion_date IS NOT NULL").param("%" + event.eventId() + "%").query(Long.class).single();
    }

    private String status(final TestModuleEvent event) {
        return jdbc.sql("SELECT status FROM ddc.event_publication WHERE serialized_event LIKE ?")
                .param("%" + event.eventId() + "%").query(String.class).optional().orElse(null);
    }

    private long effects(final TestModuleEvent event) {
        return jdbc.sql("SELECT count(*) FROM ddc." + CountingListener.EFFECTS + " WHERE event_id = ?")
                .param(event.eventId()).query(Long.class).single();
    }

    /**
     * @param eventId the event's ID
     * @param failures how many attempts fail before one succeeds
     */
    record TestModuleEvent(UUID eventId, int failures) implements ModuleEvent {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ListenerConfiguration {
        @Bean
        CountingListener countingListener(final ProcessedModuleEvents processed, final JdbcClient jdbc) {
            return new CountingListener(processed, jdbc);
        }
    }

    /** Fails the first attempts an event asks for, then writes its effect with its processed mark. */
    static class CountingListener {
        static final String EFFECTS = "module_events_it_effect";
        private static final Set<String> ATTEMPTS = ConcurrentHashMap.newKeySet();
        static final Set<String> THREADS = ConcurrentHashMap.newKeySet();
        private final ProcessedModuleEvents processed;
        private final JdbcClient jdbc;

        CountingListener(final ProcessedModuleEvents processed, final JdbcClient jdbc) {
            this.processed = processed;
            this.jdbc = jdbc;
        }

        static long attempts(final TestModuleEvent event) {
            return ATTEMPTS.stream().filter(attempt -> attempt.startsWith(event.eventId().toString())).count();
        }

        @ModuleEventListener
        void on(final TestModuleEvent event) {
            final long attempt = attempts(event) + 1;
            ATTEMPTS.add(event.eventId() + "/" + attempt);
            THREADS.add(Thread.currentThread().getName());
            if (attempt <= event.failures()) {
                throw new IllegalStateException("attempt " + attempt + " of " + event.eventId() + " fails");
            }
            if (processed.markProcessed("module-events-it", event)) {
                jdbc.sql("INSERT INTO ddc." + EFFECTS + " (event_id) VALUES (?)").param(event.eventId()).update();
            }
        }
    }
}
