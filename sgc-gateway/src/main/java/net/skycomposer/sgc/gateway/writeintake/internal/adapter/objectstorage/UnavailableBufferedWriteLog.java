package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import java.util.concurrent.CompletableFuture;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.writeintake.application.port.BufferedWriteLog;
import net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction;
import net.skycomposer.sgc.gateway.writeintake.domain.BufferAcceptance;

/**
 * The buffered write log of a gateway without an instance group or without object storage: it logs nothing and refuses
 * every asynchronous transaction, because a log kept only in memory would lose a transaction the client was answered
 * for when the instance stops (ADR-149).
 */
@SecondaryAdapter
public final class UnavailableBufferedWriteLog implements BufferedWriteLog {
    private final String missing;

    /** @param missing the setting that is missing, for the mitigation */
    public UnavailableBufferedWriteLog(final String missing) {
        this.missing = missing;
    }

    @Override
    public CompletableFuture<BufferAcceptance> append(final AsynchronousTransaction transaction) {
        return CompletableFuture.failedFuture(new IllegalStateException(ErrorMessage.error("E-SGC-107")
                .message("The gateway takes no asynchronous writes: it runs without {{missing}}.", this.missing)
                .mitigation("Write synchronously, or ask the operator to set sgc.gateway.instance-group.instance-id "
                        + "and sgc.gateway.object-storage.endpoint, or sgc.gateway.object-storage.directory for one "
                        + "instance.")
                .toString()));
    }

    @Override
    public CompletableFuture<Void> appliedUpTo(final String reference, final String schema, final long position) {
        // a log that takes nothing has nothing left to apply
        return CompletableFuture.completedFuture(null);
    }
}
