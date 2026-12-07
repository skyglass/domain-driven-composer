package io.github.skyglass.ddc.gateway;

import java.time.Instant;

/**
 * Records a module keeps for a while and the record purge deletes after their retention (ADR-159). A module offers one
 * bean per kind of record; the purge needs nothing else.
 */
public interface ExpiringRecords {

    /** @return what the records are, for the log and the purge's result */
    String name();

    /**
     * @param cutoff records that ended before it are deleted
     * @param limit most records to delete at once
     * @return how many records were deleted; fewer than the limit means none is left
     */
    int deleteEndedBefore(Instant cutoff, int limit);
}
