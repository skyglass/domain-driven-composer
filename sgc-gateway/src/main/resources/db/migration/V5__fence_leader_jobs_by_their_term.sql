-- The newest term of the instance group's leader that a leader-only job wrote with (ADR-201): a job's transaction
-- raises it to its own term, and is refused once a later term is here, so a deposed leader changes nothing.
CREATE TABLE sgc_gateway_leader_term (
    id   smallint PRIMARY KEY CHECK (id = 1),
    term bigint   NOT NULL CHECK (term >= 0)
);
INSERT INTO sgc_gateway_leader_term (id, term) VALUES (1, 0);
