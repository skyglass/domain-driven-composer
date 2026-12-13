# Rerunnable Jobs

`req~rerunnable-jobs~1`

Work that recurs must be a job with a stored configuration and an optional schedule. An administrator must be able
to configure a job, and an operator to run it at once without parameters, which answers with an operation. A
scheduled run must happen exactly once per slot, also across a failover; a slot that falls in a running execution or
an outage must be recorded as skipped, with at most one catch-up run.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: scn

