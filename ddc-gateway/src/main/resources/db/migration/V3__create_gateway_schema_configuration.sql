-- How the gateway treats each schema (ADR-173), a plain table until phase 3 moves it onto the schema-declaration
-- aggregate (ADR-77); every change is also a row of the audit, written in the same statement.
CREATE TABLE ddc_gateway_schema
(
    schema_name TEXT                     NOT NULL PRIMARY KEY,
    mode        TEXT                     NOT NULL CHECK (mode IN ('PASS_THROUGH', 'BUFFERED', 'REPLICABLE')),
    reference   TEXT                     NOT NULL,
    declared_by TEXT                     NOT NULL,
    declared_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE ddc_gateway_schema_audit
(
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    schema_name      TEXT                     NOT NULL,
    changed_by       TEXT                     NOT NULL,
    changed_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    mode_before      TEXT,
    reference_before TEXT,
    mode_after       TEXT                     NOT NULL,
    reference_after  TEXT                     NOT NULL
);
CREATE INDEX ddc_gateway_schema_audit_by_schema_idx ON ddc_gateway_schema_audit (schema_name, changed_at);
