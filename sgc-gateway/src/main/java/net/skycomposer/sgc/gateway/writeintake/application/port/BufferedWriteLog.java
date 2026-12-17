package net.skycomposer.sgc.gateway.writeintake.application.port;

import java.util.concurrent.CompletableFuture;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction;
import net.skycomposer.sgc.gateway.writeintake.domain.BufferAcceptance;

/**
 * The write log of the buffered schemas (ADR-149, GH-54's format): it gathers asynchronous transactions of any schemas
 * into a batch, writes the batch as one immutable object in object storage, and commits the batch's metadata in the
 * instance group, which gives each transaction its position in its schema's log in commit order. Intake opens no
 * connection to the database on this path.
 */
@Port
public interface BufferedWriteLog {

    /**
     * @param transaction an asynchronous transaction that passed the intake checks
     * @return completes with its acceptance once its batch is in object storage and its metadata committed in the
     *         instance group, a resend of a logged key with the first acceptance; fails when its batch was not logged,
     *         and then nothing of it is in the log
     */
    CompletableFuture<BufferAcceptance> append(AsynchronousTransaction transaction);

    /**
     * @param reference the schema's reference
     * @param schema    the schema
     * @param position  a position of the schema's log
     * @return completes once the applier committed the schema's log up to the position, as far as this instance knows
     *         from the instance group; a caller that stops waiting cancels it
     */
    CompletableFuture<Void> appliedUpTo(String reference, String schema, long position);
}
