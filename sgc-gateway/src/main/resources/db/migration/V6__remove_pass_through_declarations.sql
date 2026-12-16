-- A schema needs no declaration (ADR-173): the pass-through declarations are removed, each with its audit row; the
-- buffered registrations and the replicable declarations stay. A row an instance of the older release writes during a
-- rolling upgrade is ignored by routing and listing, and removed at the next start.
WITH removed AS (
    DELETE FROM sgc_gateway_schema WHERE mode = 'PASS_THROUGH' RETURNING schema_name, mode, reference
)
INSERT INTO sgc_gateway_schema_audit
    (schema_name, changed_by, changed_at, mode_before, reference_before, mode_after, reference_after)
SELECT schema_name, 'migration V6', now(), mode, reference, NULL, NULL FROM removed;
