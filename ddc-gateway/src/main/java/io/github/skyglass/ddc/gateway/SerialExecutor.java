package io.github.skyglass.ddc.gateway;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayDeque;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Runs tasks one at a time, in the order they came, on the shared executor, without a thread of its own (ADR-158). A
 * task that throws is logged and the next one still runs. The queue is bounded: a task beyond its capacity is refused,
 * so a slow consumer never fills the memory; the caller decides what a refusal means.
 */
public final class SerialExecutor implements Executor {
    private static final Logger LOG = System.getLogger(SerialExecutor.class.getName());
    private final String name;
    private final Executor shared;
    private final int capacity;
    private final ArrayDeque<Runnable> queue = new ArrayDeque<>();
    private boolean draining;
    private boolean closed;

    /**
     * @param name what the tasks are, for the log
     * @param shared the shared executor the tasks run on
     * @param capacity most tasks that may wait
     */
    public SerialExecutor(final String name, final Executor shared, final int capacity) {
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.shared = Objects.requireNonNull(shared, "shared must not be null");
        if (capacity < 1) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-2")
                    .message("The queue of {{name}} needs a capacity of at least 1, but has {{capacity}}.", name, capacity)
                    .mitigation("Give the queue a capacity of 1 or more.").toString());
        }
        this.capacity = capacity;
    }

    /**
     * @param task the task
     * @return whether the task was queued; {@code false} when the queue is full or the executor was closed
     */
    // [impl -> dsn~background-jobs-through-registrars~1]
    public boolean offer(final Runnable task) {
        Objects.requireNonNull(task, "task must not be null");
        synchronized (this) {
            if (closed || queue.size() >= capacity) {
                return false;
            }
            queue.add(task);
            if (draining) {
                return true;
            }
            draining = true;
        }
        shared.execute(this::drain);
        return true;
    }

    /**
     * @param task the task
     * @throws RejectedExecutionException if the queue is full or the executor was closed
     */
    @Override
    public void execute(final Runnable task) {
        if (!offer(task)) {
            throw new RejectedExecutionException("The queue of " + name + " is full or closed; the task was not run.");
        }
    }

    /** Refuses new tasks; queued tasks still run. */
    public synchronized void close() {
        closed = true;
    }

    /** @return how many tasks wait */
    public synchronized int waiting() {
        return queue.size();
    }

    private void drain() {
        while (true) {
            final Runnable next;
            synchronized (this) {
                next = queue.poll();
                if (next == null) {
                    draining = false;
                    return;
                }
            }
            try {
                next.run();
            } catch (final RuntimeException exception) {
                LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-DDC-5")
                        .message("A task of {{name}} failed with {{failure}}; the next tasks still run.", name,
                                exception.getClass().getName())
                        .mitigation("Look at the task's own log entries for the cause.").toString());
            }
        }
    }
}
