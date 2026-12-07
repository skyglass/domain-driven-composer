# Domain-Driven Composer

Turn a domain specification into an event-sourced application on the relational database you already have, with no
hand-written SQL and no object-relational mapper.

* **Specify, then generate.** Describe aggregates, commands, events, and channels in the domain model and as Gherkin
  scenarios. The build generates the annotated aggregate model (command handlers and event-sourcing handlers), the
  domain repositories, and the DDL, in the dialect of your database.
* **Strict event sourcing in plain SQL.** Every save appends immutable events to a time-series event table and writes
  the derived state in the same transaction. Read everything with your database's own SQL, travel back in time,
  replay, and correct a wrong event by replaying everything after it.
* **A SQL gateway in front of your database.** Clients keep their drivers and change only the host. The gateway
  forwards each client's own login, passes SQL through, and translates event-sourcing messages. It replicates
  schemas to subscriber databases through its own transaction log, with a checksum chained over every transaction.
* **Any database, PostgreSQL first.** Everything database-specific is a plugin behind database-neutral ports.

The demo, **Rewind Bank**, moves money between customers' accounts. It replicates every transaction to a second
database, shows any balance as it was at any time, and corrects a wrong deposit by replaying every later event.

## Further Information

* [System requirements](doc/system_requirements.md) and [design](doc/design_index.md)
* [Plan](PLAN.md) and [backlog](doc/backlog/)
* [Developer guide](doc/developer_guide.md) and [user guide](doc/user-guide/README.md)
* [Changelog](doc/changes/changelog.md)
