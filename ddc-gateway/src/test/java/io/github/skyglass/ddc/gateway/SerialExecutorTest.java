package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;

import org.junit.jupiter.api.Test;

class SerialExecutorTest {
    /** The shared executor, run by hand, so a test sees what waits. */
    private final ArrayDeque<Runnable> shared = new ArrayDeque<>();
    private final SerialExecutor serial = new SerialExecutor("test tasks", shared::add, 2);

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void runsTasksInOrderAndGoesOnAfterAFailure() {
        final List<String> done = new ArrayList<>();
        serial.execute(() -> done.add("first"));
        serial.execute(() -> {
            throw new IllegalStateException("the second fails");
        });
        assertThat(serial.waiting()).isEqualTo(2);
        assertThat(shared).as("one drain for both tasks").hasSize(1);
        shared.poll().run();
        serial.execute(() -> done.add("third"));
        shared.poll().run();
        assertThat(done).containsExactly("first", "third");
        assertThat(serial.waiting()).isZero();
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void refusesATaskBeyondItsCapacityAndAfterItCloses() {
        assertThat(serial.offer(() -> { })).isTrue();
        assertThat(serial.offer(() -> { })).isTrue();
        assertThat(serial.offer(() -> { })).isFalse();
        assertThatThrownBy(() -> serial.execute(() -> { })).isInstanceOf(RejectedExecutionException.class);
        shared.poll().run();
        serial.close();
        assertThat(serial.offer(() -> { })).isFalse();
    }

    @Test
    void needsACapacityOfAtLeastOne() {
        assertThatThrownBy(() -> new SerialExecutor("test tasks", Runnable::run, 0))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at least 1");
    }
}
