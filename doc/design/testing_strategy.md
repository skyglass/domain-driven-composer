# Testing Strategy

How the product, and every application built with it, proves what it promises. Rewind Bank
(`doc/demo/rewind-bank/`) is the driving example: every pattern here is shown on it first.

## The chain from need to proof

```mermaid
flowchart LR
    feat --> req --> scn
    dom --> scn
    scn -- "[at -> scn~...]" --> at["Cucumber acceptance test"]
    dsn -- "[utest -> dsn~...]" --> ut["unit or ArchUnit test"]
    dsn -- "[itest -> dsn~...]" --> it["integration test"]
    dsn -- "[impl -> dsn~...]" --> code
```

* A requirement is proven by scenarios only. A business rule of a domain class is a `dom` item with one scenario per
  rule (ADR-41). A technical decision is proven by a unit, ArchUnit, or integration test, never by a scenario.
* OpenFastTrace fails the build for an uncovered need or an orphaned tag (ADR-8). `@pending` keeps a scenario visible
  and traced, but out of the run, until its issue implements it.

## Test levels (ADR-97)

| Level | Tag | Proves | Runs on | Speed | Example |
|---|---|---|---|---|---|
| Unit acceptance | `@domain` | the rules of an aggregate, given events, when a command, then events (ADR-96) | memory | ms | `account-never-goes-below-zero` |
| Integration acceptance | `@integration` | a use case through generated repositories and SQL | shared PostgreSQL (ADR-35) | < 1 s | `shows-the-balance-before-tuesdays-transfer-with-sql` |
| Component acceptance | `@component` | behavior across the gateway: wire protocol, logins, routing, replication | gateway, reference and subscriber databases | seconds | `replicates-a-transfer-with-its-checksum` |
| End to end | process | a persona's story across contexts | Docker Compose | `Slow` | E2E-1, OS-1 |
| Technical | none | a decision or an algorithm | memory or PostgreSQL | ms | `StatelessInstanceArchitectureTest` |

* **Same words, several levels.** A scenario tagged `@domain @integration` runs twice: once with glue that drives
  `AggregateScenario`, once with glue that drives the generated repository through the gateway. The words stay; only
  the glue changes. A Cucumber runner per level selects its tag.
* **Glue only translates.** A step definition turns Gherkin into one call to a fixture, a use case, a repository, or a
  SQL statement, and asserts. Logic in glue is a finding.
* **Red first.** A new scenario fails before its code exists, locally only (`reconcile-acceptance-tests`).

## Event-sourcing patterns every test follows

* **Test data is events.** Arrange with `given(events)`, never by inserting state rows; the state is derived.
* **Every aggregate:** back in time, replay, correction, and, where it can fail, dead letter
  (`write-integration-and-end-to-end-tests`, "Prove time travel and replay").
* **Determinism on generated histories:** property-based tests compare replay, `replay(id, upTo)`, rebuild, and
  correction on random valid histories (ADR-99). A shrunk counterexample becomes a scenario.
* **Concurrency:** every lifecycle has a two-instance test: two writers with the same expected version, two
  processors claiming segments, two gateways reading the same configuration events (ADR-52, ADR-100).
* **No table locks:** parallel-save tests probe `pg_locks` while 50 sessions save different aggregates and assert
  that none waits and no relation-level lock stronger than `ROW EXCLUSIVE` exists (ADR-104). A read-in-commit-order
  test holds a long transaction open while short ones commit.
* **Nodes:** the demo's multi-node tests start several `bank-app` nodes, kill one mid-run, and assert each event once
  per consumer group and unchanged totals (ADR-103).
* **Actors:** a test sends many commands for one aggregate from several nodes and asserts consecutive versions
  without stale-version retries; it kills the owning node, crashes between a message and its answer, fills a
  mailbox, and makes a handler fail, and asserts recovery, a single effect, the refusal, and the dead letter
  (ADR-111 to ADR-114). A deadline test restarts the owner just before the deadline is due.
* **Reliability:** every handler test redelivers its event and every producer test resends with the same key, and
  asserts one effect; a retry test fails a handler a set number of times; a dead-letter test retries a dead letter
  twice and skips another, and checks the order of the stream's waiting events; a chaos test ends with a
  reconciliation that finds no unaccounted event (ADR-115 to ADR-118).
* **A save is all or nothing:** a test injects a failure in the middle of each kind of write and finds nothing
  partial: a command with several events whose last insert fails leaves no event, no change of state or version, no
  outbox row, and no idempotency key, and its retry with the same key takes effect once; a save of several aggregates
  that fails on the second leaves the first unchanged; a rolled-back save sends nothing to a channel; a handler that
  fails after writing its effect leaves neither effect nor processed mark and takes effect once on redelivery; and two
  saves that commit out of order are seen by a processor in order, never before both are visible, never when one rolls
  back, and never skipped when one commits late (ADR-43, ADR-78, ADR-104, ADR-117; maintainer, 2026-12-08).
* **Snapshots:** every replay property runs with and without snapshots and must give the same state (ADR-110).
* **Tamper evidence:** a test changes a row behind the product's back and expects the guard, the hashdiff, or the
  checksum to catch it.

## Stateless and scalable by construction (ADR-100)

* Instances keep no state that is not rebuilt from events; any instance serves any request.
* Writes carry the expected version; repeated requests an idempotency key; processor work is claimed by segment.
* Reads scale out to caught-up subscribers, writes go to the reference, and connections are pooled per login identity
  (ADR-84, ADR-85, ADR-86).

## Database plugins (ADR-98)

Every plugin passes `DatabasePluginCompatibilityKit`. Nothing outside a plugin is tested against database-specific
behavior.

## Where each test lives

| Test | Module | Runner |
|---|---|---|
| Rewind Bank, `@domain` | `ddc-demo` | `RewindBankDomainAcceptanceTest` (Surefire) |
| Rewind Bank, `@integration`, `@component` | `ddc-demo` | `RewindBankCucumberIT`, `RewindBankComponentIT` (Failsafe) |
| Composer use cases | `ddc-composer` | `ComposerCucumberIT` |
| Gateway use cases | `ddc-gateway` | `GatewayCucumberIT` (Failsafe, `run-cucumber-suites`) |
| Gateway domain classes | `ddc-gateway` | `DomainClassCucumberTest` (Surefire), glue `<DomainClass>DomainAcceptanceTest` |
| Plugin contract | `ddc-database-postgresql` | `PostgresqlCompatibilityIT` |
| Processes | `ddc-gateway` | `EndToEndScenariosIT` |
