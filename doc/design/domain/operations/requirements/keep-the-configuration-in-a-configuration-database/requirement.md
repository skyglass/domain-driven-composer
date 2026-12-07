# Keep the Configuration in a Configuration Database

`req~keep-the-configuration-in-a-configuration-database~1`

Every instance must keep its shared settings in the configuration database and migrate it with Flyway at startup; several instances starting at once must migrate it exactly once.

Status: proposed

Covers:
- `feat~operations~1`

Needs: scn
