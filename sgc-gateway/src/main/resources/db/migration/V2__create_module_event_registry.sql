-- The event publication registry of Spring Modulith 2.1 (ADR-134), in its v2 structure: a publication commits with the
-- transaction that publishes it; its status and attempts make a FAILED publication the listener's dead letter.
CREATE TABLE event_publication
(
    id                     UUID                     NOT NULL,
    listener_id            TEXT                     NOT NULL,
    event_type             TEXT                     NOT NULL,
    serialized_event       TEXT                     NOT NULL,
    publication_date       TIMESTAMP WITH TIME ZONE NOT NULL,
    completion_date        TIMESTAMP WITH TIME ZONE,
    status                 TEXT,
    completion_attempts    INT,
    last_resubmission_date TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (id)
);
CREATE INDEX event_publication_serialized_event_hash_idx ON event_publication USING hash (serialized_event);
CREATE INDEX event_publication_by_completion_date_idx ON event_publication (completion_date);

-- The processed marks of module listeners (ADR-117, under the exception of ADR-134): a listener writes its mark in the
-- transaction of its effect, so a redelivered or resent event has its effect once.
CREATE TABLE module_event_processed
(
    listener_id  TEXT                     NOT NULL,
    event_id     UUID                     NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (listener_id, event_id)
);
