package io.github.skyglass.ddc.gateway.access.application.port;

import java.time.Instant;

import org.jmolecules.architecture.hexagonal.Port;

/**
 * The time of token logins: the time now, and the work that runs at a token's expiry or renewal while its session is
 * open. A session runs on one instance, so its timers are that instance's (ADR-52).
 */
@Port
public interface LoginTimer {
    /** @return the time now */
    Instant now();

    /**
     * @param at   when to run the task
     * @param task what to run
     * @return what cancels the task, when its session ended first
     */
    Runnable at(Instant at, Runnable task);
}
