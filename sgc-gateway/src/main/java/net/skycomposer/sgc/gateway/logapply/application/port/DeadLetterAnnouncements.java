package net.skycomposer.sgc.gateway.logapply.application.port;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.gateway.logapply.domain.BufferedDeadLetter;

/** Tells every instance of a dead letter the apply kept, so that the session that wrote it gets its warning. */
@Port
public interface DeadLetterAnnouncements {
    /** @param deadLetter a dead letter the database committed */
    void announce(BufferedDeadLetter deadLetter);
}
