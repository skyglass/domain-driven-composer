# Domain-Driven Composer 0.1.2, released ????-??-??

## Summary

* `ddc-jdbc` reads a time with a time zone in the application's time zone, as PostgreSQL's driver does.
* The transaction log's own format is proven on SeaweedFS: mixed batches of several logs are uploaded, committed in
  the instance group, and compacted into per-log objects with a chained checksum, every entry once and in order; two
  compactors racing for one position never overwrite each other (`doc/experiments/transaction-logs.md`).
* A DBA sets up the database from one page of the user guide, as SQL: the DBA without superuser, the gateway's own
  user, each client's login, schemas, and grants, and the settings of managed PostgreSQL; every test runs exactly
  those blocks, and the gateway needs no superuser and creates no role or grant.

## Features

* GH-54: Probe Transaction Logs in Object Storage
* GH-56: Return Database Administration to the DBA with Fixtures

## Bug Fixes

* `ddc-jdbc` returned a `timetz` value in its own offset instead of the application's time zone.
