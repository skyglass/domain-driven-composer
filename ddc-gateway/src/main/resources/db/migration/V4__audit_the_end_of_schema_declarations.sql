-- An ended declaration (DROP GATEWAY SCHEMA) is audited with an empty mode and reference after it (ADR-173): an
-- expansion, every existing row stays valid.
ALTER TABLE ddc_gateway_schema_audit ALTER COLUMN mode_after DROP NOT NULL;
ALTER TABLE ddc_gateway_schema_audit ALTER COLUMN reference_after DROP NOT NULL;
