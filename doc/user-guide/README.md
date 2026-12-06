# User Guide

The user guide grows with each issue and gets a ten-minute path per persona with Rewind Bank
(`run-the-first-orientation-scenario-with-rewind-bank`).

* **Developers:** annotate or specify your aggregates, add `ddc-composer` as an annotation processor with
  `-Addc.database=postgresql`, and use the generated repositories.
* **DBAs:** the setup SQL of roles, grants, and subject mappings for the gateway and its clients.
* **Analysts:** connect any PostgreSQL tool to the gateway's host. Read `<aggregate>_event` and `<aggregate>_state`,
  and use `WHERE valid @> timestamptz '...'` for the state as of a time.
* **Administrators:** the admin REST API, health, and the audit.
