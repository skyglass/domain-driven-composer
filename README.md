# SQL Gateway Composer (`sql-gateway-composer`)

A scalable SQL gateway behind a load balancer, with high write throughput with buffered asynchronous writes and
databases replicated with its own transaction log. Event sourcing and domain-driven design are composed on top with
[Semantic Graph Composer](https://github.com/skyglass/semantic-graph-composer), its client-side library.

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
* **Event sourcing, composed on top.** Describe aggregates, entities, value objects, and domain events as annotated
  Java with Semantic Graph Composer; its build generates the SQL, the schema, and the Flyway migrations, and sends every
  statement through the gateway. Every save records its domain events in the same transaction, so the gateway's
  transaction log holds every fact, any state can be read as of any time, and every state can be rebuilt by replay.
* **Any database, PostgreSQL first.** Everything database-specific is a plugin behind database-neutral ports.

The demo, **Rewind Bank**, moves money between customers' accounts through the gateway. It writes transfers
asynchronously at high throughput, replicates every transaction to a second database, shows any balance as it was at
any time, and corrects a wrong deposit by replaying every later event. Its aggregates and events are annotated with
Semantic Graph Composer.

## Relation to Semantic Graph Composer

[Semantic Graph Composer](https://github.com/skyglass/semantic-graph-composer) is the client-side library of this
project. An application marks its domain-driven design classes with its annotations (`@Aggregate`, `@DomainEntity`,
`@ValueObject`, `@DomainEvent`, `@AsynchronousWrites`, and more); the library turns them into a semantic model, a
relational schema and a property graph, and generates the SQL and openCypher statements, which go through the gateway's
instances. The gateway keeps the database replicable and replayable: it buffers asynchronous writes, orders them in its
instance group, and keeps every transaction in its log in object storage, from which an analytical database is rebuilt
from event-sourcing checkpoints. The demos of this project use the library's annotations for their aggregates and
events.

## Further Information

* [System requirements](doc/system_requirements.md) and [design](doc/design_index.md)
* [Plan](PLAN.md) and [backlog](doc/backlog/)
* [Developer guide](doc/developer_guide.md) and [user guide](doc/user-guide/README.md)
* [Changelog](doc/changes/changelog.md)
