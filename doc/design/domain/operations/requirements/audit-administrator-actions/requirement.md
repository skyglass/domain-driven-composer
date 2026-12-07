# Audit Administrator Actions

`req~audit-administrator-actions~1`

Every change made through the admin REST API must be recorded, as an event of the changed aggregate, with the administrator's name, the time, the change, and its outcome, and an auditor must be able to list the record, through the admin REST API and with SQL.

Status: proposed

Covers:
- `feat~operations~1`

Needs: scn
