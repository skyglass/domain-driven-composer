# SQL Gateway Composer

A scalable SQL gateway for the relational database you already have: a load balancer in front of a group of gateway
instances, high write throughput through buffered asynchronous writes, and databases replicated through the gateway's
own transaction log. Event sourcing and generated persistence are composed on top.

* **A load-balanced gateway in front of your database.** Traefik spreads the clients over several gateway instances
  on Jetty with HTTP/2; the instances elect a leader and agree on one order of their entries, so any instance serves
  any client, and none is the only source of truth.
* **Your clients, your logins.** Java, Python, and Go clients keep their PostgreSQL drivers and change only the host,
  or use `sgc-jdbc`, the gateway's own JDBC driver. Each client logs in with its own password or Keycloak token, the
  gateway forwards that login, and the database's grants decide.
* **High write throughput.** A write marked `/* sgc: async */` is answered as soon as it is durable in object storage,
  and the gateway applies the buffered writes to the database in batches, one commit per batch instead of one per
  client transaction. A resend with the same idempotency key takes effect once. Synchronous writes keep the database's
  own answer.
* **Replicable databases.** The gateway writes replicable schemas through its own transaction log in object storage,
  with a checksum chained over every transaction, and replicates them to subscriber databases.
* **Event sourcing, composed on top.** Describe aggregates, commands, and events as annotated Java; the build
  generates the domain repositories and the DDL in your database's dialect. Every save appends immutable events to a
  time-series event table, so any state can be read as of any time and rebuilt by replay.
* **Any database, PostgreSQL first.** Everything database-specific is a plugin behind database-neutral ports.

The demo, **Rewind Bank**, moves money between customers' accounts through the gateway. It writes transfers
asynchronously at high throughput, replicates every transaction to a second database, shows any balance as it was at
any time, and corrects a wrong deposit by replaying every later event.

## Further Information

* [System requirements](doc/system_requirements.md) and [design](doc/design_index.md)
* [Plan](PLAN.md) and [backlog](doc/backlog/)
* [Developer guide](doc/developer_guide.md) and [user guide](doc/user-guide/README.md)
* [Changelog](doc/changes/changelog.md)
