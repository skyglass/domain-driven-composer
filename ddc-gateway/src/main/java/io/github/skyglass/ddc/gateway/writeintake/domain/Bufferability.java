package io.github.skyglass.ddc.gateway.writeintake.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/** What the reference's catalog shows of a schema that is to take asynchronous writes (ADR-149). */
@ValueObject
public enum Bufferability {
    /** the schema exists, and the gateway's apply login may write its tables */
    BUFFERABLE,
    /** the schema does not exist, or the apply login may not write it */
    NOT_BUFFERABLE,
    /** the catalog could not answer */
    UNKNOWN
}
