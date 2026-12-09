package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.ExecutionException;

import org.eclipse.jetty.util.FutureCallback;

/** Waits on a virtual thread for Jetty's callbacks, so the plugin's sessions read and write with blocking streams. */
final class Callbacks {
    private Callbacks() {
    }

    /**
     * @param callback the callback of a read or write that Jetty completes
     * @throws IOException if it failed, or the wait was interrupted
     */
    static void await(final FutureCallback callback) throws IOException {
        try {
            callback.get();
        } catch (final ExecutionException exception) {
            throw exception.getCause() instanceof final IOException io ? io : new IOException(exception.getCause());
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        }
    }
}
