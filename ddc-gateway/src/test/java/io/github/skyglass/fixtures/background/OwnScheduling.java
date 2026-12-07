package io.github.skyglass.fixtures.background;

import org.springframework.scheduling.annotation.Scheduled;

/** Schedules work with Spring's annotation, which ADR-55 forbids. */
public class OwnScheduling {
    /** Runs every minute. */
    @Scheduled(fixedRate = 60_000)
    public void everyMinute() {
        // the fixture only needs the annotation
    }
}
