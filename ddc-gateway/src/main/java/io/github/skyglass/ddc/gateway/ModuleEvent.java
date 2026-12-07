package io.github.skyglass.ddc.gateway;

import java.util.UUID;

/**
 * An event between the gateway's application modules (ADR-134). Its ID is its idempotency key: a listener that receives
 * the same ID again, redelivered or resent, has its effect once (ADR-117).
 */
public interface ModuleEvent {

    /** @return the event's ID, the same for every delivery and every resend of the event */
    UUID eventId();
}
