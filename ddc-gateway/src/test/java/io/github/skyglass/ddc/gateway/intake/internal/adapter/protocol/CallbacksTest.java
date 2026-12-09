package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;

import org.eclipse.jetty.util.FutureCallback;
import org.junit.jupiter.api.Test;

class CallbacksTest {
    @Test
    void returnsWhenTheCallbackSucceeded() {
        assertThatNoException().isThrownBy(() -> Callbacks.await(FutureCallback.SUCCEEDED));
    }

    @Test
    void throwsTheIoFailureOfTheCallback() {
        final FutureCallback failed = new FutureCallback();
        failed.failed(new EOFException("closed"));
        assertThatExceptionOfType(EOFException.class).isThrownBy(() -> Callbacks.await(failed));
        final FutureCallback timedOut = new FutureCallback();
        timedOut.failed(new java.util.concurrent.TimeoutException("idle"));
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> Callbacks.await(timedOut))
                .withCauseInstanceOf(java.util.concurrent.TimeoutException.class);
    }

    @Test
    void keepsTheInterruptOfAnInterruptedWait() {
        Thread.currentThread().interrupt();
        assertThatExceptionOfType(InterruptedIOException.class).isThrownBy(() -> Callbacks.await(new FutureCallback()));
        assertThat(Thread.interrupted()).isTrue();
    }
}
