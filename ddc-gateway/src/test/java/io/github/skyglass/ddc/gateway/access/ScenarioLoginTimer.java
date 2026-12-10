package io.github.skyglass.ddc.gateway.access;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import io.github.skyglass.ddc.gateway.access.application.port.LoginTimer;

/** The time of token logins in a test: it stands still until the test moves it, and then runs what has become due. */
public final class ScenarioLoginTimer implements LoginTimer {
    private Instant now;
    private final List<Task> tasks = new ArrayList<>();

    /** @param start the time the test starts at */
    public ScenarioLoginTimer(final Instant start) {
        this.now = start;
    }

    @Override
    public Instant now() {
        return this.now;
    }

    @Override
    public Runnable at(final Instant at, final Runnable task) {
        final Task scheduled = new Task(at, task);
        this.tasks.add(scheduled);
        return () -> this.tasks.remove(scheduled);
    }

    /**
     * Moves the time forward and runs each task that becomes due, in the order of its time.
     *
     * @param duration how far
     */
    public void pass(final Duration duration) {
        final Instant until = this.now.plus(duration);
        Optional<Task> due = next(until);
        while (due.isPresent()) {
            this.tasks.remove(due.get());
            this.now = due.get().at().isAfter(this.now) ? due.get().at() : this.now;
            due.get().task().run();
            due = next(until);
        }
        this.now = until;
    }

    /** @return how many tasks wait */
    public int waiting() {
        return this.tasks.size();
    }

    private Optional<Task> next(final Instant until) {
        return this.tasks.stream().filter(task -> !task.at().isAfter(until)).min(Comparator.comparing(Task::at));
    }

    private record Task(Instant at, Runnable task) {
    }
}
