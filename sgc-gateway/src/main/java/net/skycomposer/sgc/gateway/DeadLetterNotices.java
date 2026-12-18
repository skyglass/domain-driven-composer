package net.skycomposer.sgc.gateway;

import java.util.Collection;
import java.util.List;

import org.jmolecules.architecture.hexagonal.Port;

/**
 * The warnings of the asynchronous transactions the apply kept as dead letters, for the sessions that wrote them
 * (ADR-149). It is shared support: the log apply implements it from what every instance learns of the dead letters,
 * and the statement intake asks it for each session's notices.
 */
@Port
public interface DeadLetterNotices {
    /** The warning code of a dead letter, which its session is told and {@code SHOW GATEWAY OUTCOME} shows. */
    String WARNING_CODE = "W-SGC-97";
    /** The warning code of a dead letter whose deadline passed before its apply. */
    String DEADLINE_CODE = "W-SGC-139";
    /** The SQLSTATE of a dead letter whose deadline passed before its apply, as PostgreSQL cancels a statement. */
    String DEADLINE_SQLSTATE = "57014";

    /**
     * @param transactionIds the IDs of the asynchronous transactions a session wrote
     * @return each dead letter among them with its warning {@code W-SGC-97}, each given once
     */
    List<Notice> take(Collection<String> transactionIds);

    /**
     * A dead letter's warning for the session that wrote it.
     *
     * @param transactionId the dead letter's transaction
     * @param warning       the warning, with its code and mitigation
     */
    record Notice(String transactionId, String warning) {
    }
}
